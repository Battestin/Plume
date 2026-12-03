package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color

/**
 * A drawing document: a fixed-size canvas with an ordered stack of layers.
 * layers[0] is the bottom layer.
 */
class Document(val width: Int, val height: Int) {
    val layers = mutableListOf<Layer>()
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

    fun createBlankBitmap(): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    fun createLayer(name: String): Layer = Layer(newId(), name, createBlankBitmap())

    fun layerById(id: Long): Layer? = layers.firstOrNull { it.id == id }

    fun indexOf(id: Long): Int = layers.indexOfFirst { it.id == id }

    /** First "Layer N" name not used yet; [format] turns N into the translated name. */
    fun nextLayerName(format: (Int) -> String): String {
        var n = layers.size
        while (layers.any { it.name == format(n) }) n++
        return format(n)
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
