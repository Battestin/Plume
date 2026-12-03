package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace

/**
 * A drawing document: a fixed-size canvas with an ordered stack of layers.
 * layers[0] is the bottom layer.
 */
class Document(val width: Int, val height: Int, val wideColor: Boolean = false) {
    /** sRGB, or Display P3 for artworks created with wide color. */
    val colorSpace: ColorSpace
        get() = ColorSpace.get(if (wideColor) ColorSpace.Named.DISPLAY_P3 else ColorSpace.Named.SRGB)

    /** Whether this artwork records time-lapse frames (chosen when it was created). */
    var recordTimelapse: Boolean = true

    val layers = mutableListOf<Layer>()
    val folders = mutableListOf<Folder>()
    var activeLayerId: Long = -1L
    private var nextId = 1L

    val activeLayer: Layer?
        get() = layers.firstOrNull { it.id == activeLayerId }

    val activeIndex: Int
        get() = layers.indexOfFirst { it.id == activeLayerId }

    fun newId(): Long = nextId++

    /** Keeps the id counter ahead of ids loaded from disk. */
    fun reserveId(id: Long) {
        if (id >= nextId) nextId = id + 1
    }

    fun createBlankBitmap(): Bitmap = newBitmap(width, height)

    /** A transparent bitmap in this artwork's color space. */
    fun newBitmap(w: Int, h: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888, true, colorSpace)

    fun createLayer(name: String): Layer = Layer(newId(), name, createBlankBitmap())

    fun layerById(id: Long): Layer? = layers.firstOrNull { it.id == id }

    fun indexOf(id: Long): Int = layers.indexOfFirst { it.id == id }

    fun folderById(id: Long): Folder? = if (id == 0L) null else folders.firstOrNull { it.id == id }

    /** Visible on screen: the layer and its folder are both visible. */
    fun shown(layer: Layer): Boolean = layer.visible && (folderById(layer.folderId)?.visible ?: true)

    fun effectiveOpacity(layer: Layer): Float = layer.opacity * (folderById(layer.folderId)?.opacity ?: 1f)

    /** First "Layer N" name not used yet; [format] turns N into the translated name. */
    fun nextLayerName(format: (Int) -> String): String {
        var n = layers.size
        while (layers.any { it.name == format(n) }) n++
        return format(n)
    }

    /** Independent copy of all layers and folders, for saving in the background. */
    fun snapshot(): Document {
        val d = Document(width, height, wideColor)
        d.recordTimelapse = recordTimelapse
        layers.forEach { l ->
            val c = Layer(l.id, l.name, l.bitmap.copy(Bitmap.Config.ARGB_8888, false))
            c.props = l.props
            c.folderId = l.folderId
            c.mask = l.mask?.copy(Bitmap.Config.ARGB_8888, false)
            c.maskEnabled = l.maskEnabled
            d.layers.add(c)
            d.reserveId(l.id)
        }
        d.folders.addAll(folders)
        d.activeLayerId = activeLayerId
        return d
    }

    companion object {
        /** New document with a white paper layer and one empty drawing layer. */
        fun blank(width: Int, height: Int, paperName: String, firstLayerName: String): Document {
            val doc = Document(width, height)
            val paper = doc.createLayer(paperName)
            Canvas(paper.bitmap).drawColor(Color.WHITE)
            doc.layers.add(paper)
            val first = doc.createLayer(firstLayerName)
            doc.layers.add(first)
            doc.activeLayerId = first.id
            return doc
        }
    }
}
