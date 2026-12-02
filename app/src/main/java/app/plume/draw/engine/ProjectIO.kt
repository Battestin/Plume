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
import java.io.File
import java.util.UUID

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
 * manifest.json + one PNG per layer + thumb.png.
 */
object ProjectIO {
    private const val MANIFEST = "manifest.json"
    private const val THUMB = "thumb.png"
    const val MAX_SIDE = 4096

    private fun root(context: Context) = File(context.filesDir, "projects").apply { mkdirs() }
    private fun dir(context: Context, id: String) = File(root(context), id)

    fun newId(): String = UUID.randomUUID().toString()

    fun list(context: Context): List<ProjectInfo> =
        root(context).listFiles()
            ?.filter { it.isDirectory && File(it, MANIFEST).exists() }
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

    fun save(context: Context, id: String, name: String, doc: Document, composite: Bitmap) {
        val target = dir(context, id)
        val tmp = File(root(context), "$id.tmp").apply { deleteRecursively(); mkdirs() }

        val layersJson = JSONArray()
        doc.layers.forEachIndexed { i, layer ->
            val file = "layer_$i.png"
            File(tmp, file).outputStream().use { layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            layersJson.put(JSONObject().apply {
                put("id", layer.id)
                put("name", layer.name)
                put("visible", layer.visible)
                put("opacity", layer.opacity.toDouble())
                put("blend", layer.blendMode.name)
                put("locked", layer.locked)
                put("alphaLocked", layer.alphaLocked)
                put("clipping", layer.clipping)
                put("file", file)
            })
        }
        val manifest = JSONObject().apply {
            put("version", 1)
            put("name", name)
            put("width", doc.width)
            put("height", doc.height)
            put("active", doc.activeIndex)
            put("layers", layersJson)
        }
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

    fun load(context: Context, id: String): Pair<String, Document> {
        val d = dir(context, id)
        val m = JSONObject(File(d, MANIFEST).readText())
        val doc = Document(m.getInt("width"), m.getInt("height"))
        val arr = m.getJSONArray("layers")
        val opts = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id2 = o.optLong("id", doc.newId())
            doc.reserveId(id2)
            val bmp = BitmapFactory.decodeFile(File(d, o.getString("file")).path, opts)
                ?.takeIf { it.width == doc.width && it.height == doc.height }
                ?: doc.createBlankBitmap()
            val layer = Layer(id2, o.optString("name", "Layer ${i + 1}"), bmp)
            layer.visible = o.optBoolean("visible", true)
            layer.opacity = o.optDouble("opacity", 1.0).toFloat()
            layer.blendMode = runCatching { LayerBlendMode.valueOf(o.optString("blend")) }.getOrDefault(LayerBlendMode.NORMAL)
            layer.locked = o.optBoolean("locked", false)
            layer.alphaLocked = o.optBoolean("alphaLocked", false)
            layer.clipping = o.optBoolean("clipping", false)
            doc.layers.add(layer)
        }
        if (doc.layers.isEmpty()) doc.layers.add(doc.createLayer("Layer 1"))
        val active = m.optInt("active", doc.layers.lastIndex).coerceIn(0, doc.layers.lastIndex)
        doc.activeLayerId = doc.layers[active].id
        return m.optString("name", "Untitled") to doc
    }

    fun rename(context: Context, id: String, name: String) {
        val f = File(dir(context, id), MANIFEST)
        val m = JSONObject(f.readText())
        m.put("name", name)
        f.writeText(m.toString())
    }

    fun delete(context: Context, id: String) {
        dir(context, id).deleteRecursively()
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

    /** Decodes an image the user picked, scaled down to fit inside maxW x maxH. */
    fun decodeImport(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap {
        val src = ImageDecoder.createSource(context.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val w = info.size.width
            val h = info.size.height
            val scale = minOf(1f, maxW.toFloat() / w, maxH.toFloat() / h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
        return if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
    }
}
