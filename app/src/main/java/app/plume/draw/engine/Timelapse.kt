package app.plume.draw.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Time-lapse frames are small JPEGs saved after each change, in app storage
 * (filesDir/timelapse/<artwork id>/). Exporting turns them into an MP4 video.
 */
object Timelapse {
    private const val MAX_SIDE = 1280
    const val FRAME_SIDE = MAX_SIDE
    private const val FPS = 30

    fun dir(context: Context, id: String) = File(context.filesDir, "timelapse/$id")

    fun frameCount(context: Context, id: String): Int = dir(context, id).listFiles()?.size ?: 0

    fun delete(context: Context, id: String) { dir(context, id).deleteRecursively() }

    /** Saves one frame. Call off the main thread with a copy of the composite. */
    fun capture(context: Context, id: String, composite: Bitmap) {
        val d = dir(context, id).apply { mkdirs() }
        val n = (d.listFiles()?.size ?: 0) + 1
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(composite.width, composite.height))
        val w = (composite.width * scale).toInt().coerceAtLeast(16)
        val h = (composite.height * scale).toInt().coerceAtLeast(16)
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        c.drawColor(Color.WHITE)
        val scaled = if (composite.width == w && composite.height == h) composite else Bitmap.createScaledBitmap(composite, w, h, true)
        c.drawBitmap(scaled, 0f, 0f, null)
        if (scaled !== composite) scaled.recycle()
        File(d, "f_%06d.jpg".format(n)).outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        frame.recycle()
    }

    /**
     * Encodes the frames as H.264 at 30 fps (the last frame is held for 2 seconds)
     * and saves it to Movies/Plume. [progress] receives 0..1. Runs for a while: call off the main thread.
     */
    fun export(context: Context, id: String, name: String, progress: (Float) -> Unit): Uri? {
        val tmp = File(context.cacheDir, "timelapse_$id.mp4")
        if (!encode(context, id, tmp, progress)) { tmp.delete(); return null }
        return saveToMovies(context, tmp, name).also { tmp.delete() }
    }

    /** Makes the video in the share folder and returns a link the share sheet can read. */
    fun shareFile(context: Context, id: String, name: String, progress: (Float) -> Unit): Uri? {
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val safe = name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "artwork" }
        val out = File(dir, "$safe timelapse.mp4")
        if (!encode(context, id, out, progress)) return null
        return androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", out)
    }

    private fun encode(context: Context, id: String, tmp: File, progress: (Float) -> Unit): Boolean {
        val frames = dir(context, id).listFiles()?.sortedBy { it.name } ?: return false
        if (frames.isEmpty()) return false
        val first = BitmapFactory.decodeFile(frames.first().path) ?: return false
        // Encoders want even sizes, many prefer multiples of 16.
        val w = (first.width / 16) * 16
        val h = (first.height / 16) * 16
        first.recycle()
        if (w < 16 || h < 16) return false

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 8_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(tmp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxing = false
        val info = MediaCodec.BufferInfo()
        val holdFrames = FPS * 2
        val total = frames.size + holdFrames
        var frameIndex = 0
        var inputDone = false
        var outputDone = false
        var current: Bitmap? = null
        val argb = IntArray(w * h)

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        if (frameIndex >= total) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            if (frameIndex < frames.size) {
                                current?.recycle()
                                val decoded = BitmapFactory.decodeFile(frames[frameIndex].path)
                                current = decoded?.let { Bitmap.createScaledBitmap(it, w, h, true) }
                                decoded?.recycle()
                                current?.getPixels(argb, 0, w, 0, 0, w, h)
                            }
                            val image = codec.getInputImage(inIndex)
                            if (image != null) writeYuv(image, argb, w, h)
                            val pts = frameIndex * 1_000_000L / FPS
                            codec.queueInputBuffer(inIndex, 0, w * h * 3 / 2, pts, 0)
                            frameIndex++
                            progress(frameIndex / total.toFloat())
                        }
                    }
                }
                var outIndex = codec.dequeueOutputBuffer(info, 10_000)
                while (outIndex != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxing = true
                    } else if (outIndex >= 0) {
                        val buf = codec.getOutputBuffer(outIndex)
                        if (buf != null && info.size > 0 && muxing && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { outputDone = true; break }
                    }
                    outIndex = codec.dequeueOutputBuffer(info, 0)
                }
            }
        } finally {
            current?.recycle()
            runCatching { codec.stop() }
            codec.release()
            if (muxing) runCatching { muxer.stop() }
            muxer.release()
        }
        return muxing && tmp.length() > 0
    }

    /** RGB to YUV 4:2:0 into whatever plane layout the encoder gave us. */
    private fun writeYuv(image: android.media.Image, argb: IntArray, w: Int, h: Int) {
        val planes = image.planes
        val y = planes[0]; val u = planes[1]; val v = planes[2]
        val yb = y.buffer; val ub = u.buffer; val vb = v.buffer
        for (row in 0 until h) {
            for (col in 0 until w) {
                val c = argb[row * w + col]
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yb.put(row * y.rowStride + col * y.pixelStride, yy.coerceIn(0, 255).toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    val uu = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vv = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val ui = (row / 2) * u.rowStride + (col / 2) * u.pixelStride
                    val vi = (row / 2) * v.rowStride + (col / 2) * v.pixelStride
                    if (ui < ub.capacity()) ub.put(ui, uu.coerceIn(0, 255).toByte())
                    if (vi < vb.capacity()) vb.put(vi, vv.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun saveToMovies(context: Context, file: File, name: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name timelapse.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Plume")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }
}
