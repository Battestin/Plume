package app.plume.draw.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ProjectInfo(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val modified: Long,
    val thumbnail: File,
)

/**
 * Projects live in app storage, one folder each:
 * manifest.json + one PNG per layer (and per mask) + thumb.png.
 */
object ProjectIO {
    private const val MANIFEST = "manifest.json"
    private const val THUMB = "thumb.png"
    private const val REFERENCE = "reference.png"
    const val MAX_SIDE = 4096

    private fun root(context: Context) = File(context.filesDir, "projects").apply { mkdirs() }
    private fun dir(context: Context, id: String) = File(root(context), id)

    fun newId(): String = UUID.randomUUID().toString()

    private val idPattern = Regex("[A-Za-z0-9-]{1,64}")

    fun list(context: Context): List<ProjectInfo> =
        root(context).listFiles()
            // Half-written folders (".tmp", ".import") never show up in the gallery.
            ?.filter { it.isDirectory && it.name.matches(idPattern) && File(it, MANIFEST).exists() }
            ?.mapNotNull { d ->
                runCatching {
                    val m = JSONObject(File(d, MANIFEST).readText())
                    ProjectInfo(
                        id = d.name,
                        name = m.optString("name", "Untitled"),
                        width = m.getInt("width"),
                        height = m.getInt("height"),
                        modified = File(d, MANIFEST).lastModified(),
                        thumbnail = File(d, THUMB),
                    )
                }.getOrNull()
            }
            ?.sortedByDescending { it.modified }
            ?: emptyList()

    /**
     * Writes the artwork. [doc] should be a snapshot (see [Document.snapshot]) so the
     * user can keep drawing while this runs in the background.
     */
    fun save(context: Context, id: String, name: String, doc: Document, composite: Bitmap, reference: Bitmap? = null) {
        val target = dir(context, id)
        val tmp = File(root(context), "$id.tmp").apply { deleteRecursively(); mkdirs() }

        val layersJson = JSONArray()
        doc.layers.forEachIndexed { i, layer ->
            val file = "layer_$i.png"
            File(tmp, file).outputStream().use { layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val maskFile = layer.mask?.let { m ->
                "mask_$i.png".also { name -> File(tmp, name).outputStream().use { m.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
            layersJson.put(JSONObject().apply {
                if (maskFile != null) {
                    put("mask", maskFile)
                    put("maskEnabled", layer.maskEnabled)
                }
                put("id", layer.id)
                put("name", layer.name)
                put("visible", layer.visible)
                put("opacity", layer.opacity.toDouble())
                put("blend", layer.blendMode.name)
                put("locked", layer.locked)
                put("alphaLocked", layer.alphaLocked)
                put("clipping", layer.clipping)
                put("folder", layer.folderId)
                put("file", file)
            })
        }
        val manifest = JSONObject().apply {
            put("version", 1)
            put("name", name)
            put("width", doc.width)
            put("height", doc.height)
            put("wideColor", doc.wideColor)
            put("timelapse", doc.recordTimelapse)
            put("active", doc.activeIndex)
            put("layers", layersJson)
            put("folders", JSONArray().apply {
                doc.folders.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id); put("name", f.name); put("visible", f.visible)
                        put("opacity", f.opacity.toDouble()); put("collapsed", f.collapsed)
                    })
                }
            })
        }
        reference?.let { ref -> File(tmp, REFERENCE).outputStream().use { ref.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        File(tmp, MANIFEST).writeText(manifest.toString())

        val scale = 512f / maxOf(doc.width, doc.height)
        val thumb = Bitmap.createScaledBitmap(
            composite,
            (doc.width * scale).toInt().coerceAtLeast(1),
            (doc.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        File(tmp, THUMB).outputStream().use { thumb.compress(Bitmap.CompressFormat.PNG, 90, it) }
        thumb.recycle()

        target.deleteRecursively()
        if (!tmp.renameTo(target)) {
            tmp.copyRecursively(target, overwrite = true)
            tmp.deleteRecursively()
        }
    }

    /** Only plain layer file names written by [save] are accepted (no paths). */
    private val layerFileName = Regex("layer_\\d{1,4}\\.png")
    private val maskFileName = Regex("mask_\\d{1,4}\\.png")
    private const val MAX_LAYERS = 300
    private const val MAX_IMPORT_SIDE = 30_000

    fun load(context: Context, id: String): Pair<String, Document> {
        require(id.matches(idPattern)) { "bad id" }
        val d = dir(context, id)
        val m = JSONObject(File(d, MANIFEST).readText())
        val width = m.getInt("width")
        val height = m.getInt("height")
        // A damaged or tampered file must never crash the app or exhaust memory.
        require(width in 1..MAX_SIDE && height in 1..MAX_SIDE) { "bad size" }
        val doc = Document(width, height, m.optBoolean("wideColor", false))
        doc.recordTimelapse = m.optBoolean("timelapse", true)
        val arr = m.getJSONArray("layers")
        require(arr.length() <= MAX_LAYERS) { "too many layers" }
        val opts = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPreferredColorSpace = doc.colorSpace
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id2 = o.optLong("id", doc.newId())
            doc.reserveId(id2)
            val fileName = o.getString("file")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val file = File(d, fileName)
            if (fileName.matches(layerFileName)) BitmapFactory.decodeFile(file.path, bounds)
            val sizeOk = bounds.outWidth == doc.width && bounds.outHeight == doc.height
            val bmp = (if (sizeOk) BitmapFactory.decodeFile(file.path, opts) else null)
                ?.takeIf { it.width == doc.width && it.height == doc.height }
                ?: doc.createBlankBitmap()
            val layer = Layer(id2, o.optString("name", "Layer ${i + 1}"), bmp)
            layer.visible = o.optBoolean("visible", true)
            layer.opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f)
            layer.blendMode = runCatching { LayerBlendMode.valueOf(o.optString("blend")) }.getOrDefault(LayerBlendMode.NORMAL)
            layer.locked = o.optBoolean("locked", false)
            layer.alphaLocked = o.optBoolean("alphaLocked", false)
            layer.clipping = o.optBoolean("clipping", false)
            layer.folderId = o.optLong("folder", 0L)
            // A mask is used only when its file is one of ours and has the canvas size.
            val maskName = o.optString("mask", "")
            if (maskName.matches(maskFileName)) {
                val maskPath = File(d, maskName).path
                val mb = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(maskPath, mb)
                if (mb.outWidth == doc.width && mb.outHeight == doc.height) {
                    layer.mask = BitmapFactory.decodeFile(maskPath, opts)?.takeIf { it.width == doc.width && it.height == doc.height }
                    layer.maskEnabled = o.optBoolean("maskEnabled", true)
                }
            }
            doc.layers.add(layer)
        }
        m.optJSONArray("folders")?.let { fs ->
            for (i in 0 until fs.length()) {
                val f = fs.getJSONObject(i)
                val fid = f.getLong("id")
                doc.reserveId(fid)
                doc.folders.add(
                    Folder(fid, f.optString("name"), f.optBoolean("visible", true), f.optDouble("opacity", 1.0).toFloat(), f.optBoolean("collapsed", false)),
                )
            }
        }
        if (doc.layers.isEmpty()) doc.layers.add(doc.createLayer("Layer 1"))
        val active = m.optInt("active", doc.layers.lastIndex).coerceIn(0, doc.layers.lastIndex)
        doc.activeLayerId = doc.layers[active].id
        return m.optString("name", "Untitled") to doc
    }

    // ---------- Project files (.plume) ----------

    /** Every file that may be in a project folder; anything else is never exported or imported. */
    private val projectFileName = Regex("manifest\\.json|thumb\\.png|reference\\.png|layer_\\d{1,4}\\.png|mask_\\d{1,4}\\.png")
    private const val MAX_IMPORT_BYTES = 1_536L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 192L * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 4L * 1024 * 1024

    /**
     * Writes the whole artwork (layers, masks, folders, reference) as one zip file, so it
     * can be kept in Drive or Files and opened again later, here or on another device.
     */
    fun exportProjectFile(context: Context, id: String, out: OutputStream) {
        require(id.matches(idPattern)) { "bad id" }
        val files = dir(context, id).listFiles()?.filter { it.isFile && it.name.matches(projectFileName) }.orEmpty()
        require(files.any { it.name == MANIFEST }) { "no manifest" }
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            files.sortedBy { it.name }.forEach { f ->
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a .plume file into a new project and returns its id. The file is treated as
     * untrusted: only known flat file names are accepted (no folders, so nothing can be
     * written outside the project), real byte counts are capped (zip bombs), and the
     * manifest must describe a valid canvas before the project appears in the gallery.
     * Layer pictures are checked again by [load] when the artwork is opened.
     */
    fun importProjectFile(context: Context, input: InputStream): String {
        val id = newId()
        val tmp = File(root(context), "$id.import").apply { deleteRecursively(); mkdirs() }
        try {
            var total = 0L
            var count = 0
            val seen = HashSet<String>()
            val buf = ByteArray(64 * 1024)
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    count++
                    require(count <= MAX_LAYERS * 2 + 3) { "too many files" }
                    val name = e.name
                    require(!e.isDirectory && name.matches(projectFileName) && seen.add(name)) { "unexpected file" }
                    var entryBytes = 0L
                    File(tmp, name).outputStream().use { o ->
                        while (true) {
                            val n = zip.read(buf)
                            if (n < 0) break
                            entryBytes += n
                            total += n
                            require(entryBytes <= MAX_ENTRY_BYTES && total <= MAX_IMPORT_BYTES) { "too large" }
                            o.write(buf, 0, n)
                        }
                    }
                }
            }
            val manifest = File(tmp, MANIFEST)
            require(manifest.exists() && manifest.length() <= MAX_MANIFEST_BYTES) { "no manifest" }
            val m = JSONObject(manifest.readText())
            require(m.getInt("width") in 1..MAX_SIDE && m.getInt("height") in 1..MAX_SIDE) { "bad size" }
            require(m.getJSONArray("layers").length() in 1..MAX_LAYERS) { "bad layers" }
            val target = dir(context, id)
            if (!tmp.renameTo(target)) {
                tmp.copyRecursively(target, overwrite = true)
                tmp.deleteRecursively()
            }
            return id
        } catch (t: Throwable) {
            tmp.deleteRecursively()
            throw t
        }
    }

    fun rename(context: Context, id: String, name: String) {
        val f = File(dir(context, id), MANIFEST)
        val m = JSONObject(f.readText())
        m.put("name", name)
        f.writeText(m.toString())
    }

    fun delete(context: Context, id: String) {
        dir(context, id).deleteRecursively()
        Timelapse.delete(context, id)
    }

    /** The reference image saved with an artwork, if any. */
    fun loadReference(context: Context, id: String): Bitmap? {
        val f = File(dir(context, id), REFERENCE)
        if (!f.exists()) return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        if (b.outWidth !in 1..4096 || b.outHeight !in 1..4096) return null
        return BitmapFactory.decodeFile(f.path)
    }

    enum class ImageFormat(val mime: String, val ext: String) { PNG("image/png", "png"), JPG("image/jpeg", "jpg") }

    /** JPG has no transparency, so it gets a white background. */
    private fun encodable(bitmap: Bitmap, format: ImageFormat): Bitmap {
        if (format == ImageFormat.PNG) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(android.graphics.Color.WHITE)
        c.drawBitmap(bitmap, 0f, 0f, null)
        return out
    }

    fun exportImage(context: Context, bitmap: Bitmap, displayName: String, format: ImageFormat): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.${format.ext}")
            put(MediaStore.Images.Media.MIME_TYPE, format.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Plume")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val img = encodable(bitmap, format)
            resolver.openOutputStream(uri)?.use {
                img.compress(if (format == ImageFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it)
            }
            if (img !== bitmap) img.recycle()
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Writes a temporary file for the share sheet; returns a content:// link other apps can read. */
    fun shareFile(context: Context, bitmap: Bitmap, displayName: String, format: ImageFormat): Uri {
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val safe = displayName.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "artwork" }
        val f = File(dir, "$safe.${format.ext}")
        val img = encodable(bitmap, format)
        f.outputStream().use {
            img.compress(if (format == ImageFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it)
        }
        if (img !== bitmap) img.recycle()
        return androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
    }

    /** Saves a PNG to Pictures/Plume through MediaStore. No storage permission needed on Android 10+. */
    fun exportPng(context: Context, bitmap: Bitmap, displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Plume")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Reads only the size of a picked image (no pixels are decoded); null if it is not a usable image. */
    fun imageSize(context: Context, uri: Uri): Pair<Int, Int>? {
        var size: Pair<Int, Int>? = null
        try {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { _, info, _ ->
                if (info.mimeType.startsWith("image/")) size = info.size.width to info.size.height
                throw HeaderOnly()
            }
        } catch (_: HeaderOnly) {
        } catch (_: Exception) {
            return null
        }
        return size?.takeIf { (w, h) -> w in 1..MAX_IMPORT_SIDE && h in 1..MAX_IMPORT_SIDE }
    }

    private class HeaderOnly : RuntimeException()

    /** Decodes an image the user picked, scaled down to fit inside maxW x maxH. */
    fun decodeImport(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            // Only still images, and never absurd sizes ("decompression bombs").
            require(info.mimeType.startsWith("image/")) { "not an image" }
            val w = info.size.width
            val h = info.size.height
            require(w in 1..MAX_IMPORT_SIDE && h in 1..MAX_IMPORT_SIDE) { "image too large" }
            val scale = minOf(1f, maxW.toFloat() / w, maxH.toFloat() / h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
        return if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
    }
}
