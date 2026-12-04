package app.plume.draw.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Where the signature goes on an exported image: its center and width, as fractions of the image. */
data class SignatureStamp(val x: Float, val y: Float, val width: Float)

/**
 * The user's signature: a PNG kept privately in the app's own storage (never shared until
 * the user exports an image with it). It is placed on exported images only when the user
 * turns that on and chooses where.
 */
object Signature {
    private const val FILE = "signature.png"
    private const val MAX_SIDE = 1600

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun exists(context: Context) = file(context).exists()

    fun load(context: Context): Bitmap? =
        runCatching { BitmapFactory.decodeFile(file(context).path) }.getOrNull()

    /**
     * Copies the chosen image as the signature. With [clearLight], a photo of a signature on
     * paper becomes ink on transparency: light pixels fade out, dark ones stay.
     * Returns false when the image could not be read.
     */
    fun import(context: Context, uri: Uri, clearLight: Boolean): Boolean = runCatching {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val big = max(info.size.width, info.size.height)
            if (big > MAX_SIDE) {
                val s = MAX_SIDE / big.toFloat()
                decoder.setTargetSize((info.size.width * s).roundToInt().coerceAtLeast(1), (info.size.height * s).roundToInt().coerceAtLeast(1))
            }
        }
        val bmp = if (decoded.config == Bitmap.Config.ARGB_8888) decoded else decoded.copy(Bitmap.Config.ARGB_8888, true).also { decoded.recycle() }
        if (clearLight) clearLightBackground(bmp)
        val trimmed = trim(bmp)
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.outputStream().use { trimmed.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (trimmed !== bmp) trimmed.recycle()
        bmp.recycle()
        tmp.renameTo(file(context))
    }.getOrDefault(false)

    /** Saves a signature drawn in the app (already on a transparent background). */
    fun save(context: Context, drawn: Bitmap): Boolean = runCatching {
        val trimmed = trim(drawn)
        if (trimmed === drawn && isEmpty(drawn)) return false
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.outputStream().use { trimmed.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (trimmed !== drawn) trimmed.recycle()
        tmp.renameTo(file(context))
    }.getOrDefault(false)

    private fun isEmpty(bmp: Bitmap): Boolean {
        val row = IntArray(bmp.width)
        for (y in 0 until bmp.height) {
            bmp.getPixels(row, 0, bmp.width, 0, y, bmp.width, 1)
            if (row.any { (it ushr 24) > 8 }) return false
        }
        return true
    }

    fun remove(context: Context) {
        file(context).delete()
    }

    /** Turns light paper into transparency, keeping the ink's own color. */
    private fun clearLightBackground(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val c = row[x]
                val a = c ushr 24
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 299 + g * 587 + b * 114) / 1000
                // Paper (light) becomes clear; ink (dark) stays solid, with a soft edge between.
                val ink = ((235 - lum) * 255 / 135).coerceIn(0, 255)
                row[x] = ((a * ink / 255) shl 24) or (c and 0xFFFFFF)
            }
            bmp.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    /** Crops away the empty (transparent) margins, so the signature's box hugs the ink. */
    private fun trim(bmp: Bitmap): Bitmap {
        val w = bmp.width
        val h = bmp.height
        var l = w
        var t = h
        var r = -1
        var b = -1
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if ((row[x] ushr 24) > 8) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
        }
        if (r < l || b < t) return bmp
        val pad = 4
        val left = (l - pad).coerceAtLeast(0)
        val top = (t - pad).coerceAtLeast(0)
        val right = (r + pad).coerceAtMost(w - 1)
        val bottom = (b + pad).coerceAtMost(h - 1)
        if (left == 0 && top == 0 && right == w - 1 && bottom == h - 1) return bmp
        return Bitmap.createBitmap(bmp, left, top, right - left + 1, bottom - top + 1)
    }

    /** Draws [sig] onto [art] at [s]. Returns [art] itself when it can be drawn on, or a copy. */
    fun stamp(art: Bitmap, sig: Bitmap, s: SignatureStamp): Bitmap {
        val out = if (art.isMutable) art else art.copy(Bitmap.Config.ARGB_8888, true)
        val w = art.width * s.width
        val h = w * sig.height / sig.width.toFloat().coerceAtLeast(1f)
        val cx = art.width * s.x
        val cy = art.height * s.y
        Canvas(out).drawBitmap(sig, null, RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}
