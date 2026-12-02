package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect

/** One undoable change. [bytes] is its approximate memory cost. */
sealed interface HistoryEntry {
    val bytes: Long
    fun undo(doc: Document, ctx: HistoryContext)
    fun redo(doc: Document, ctx: HistoryContext)
}

/** Lets entries touch editor state that lives outside the document (the selection). */
interface HistoryContext {
    var selection: Selection?
}

private val replacePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }

fun cropOf(src: Bitmap, r: Rect): Bitmap = Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())

private fun writeRegion(layer: Layer, r: Rect, pixels: Bitmap) {
    Canvas(layer.bitmap).drawBitmap(pixels, r.left.toFloat(), r.top.toFloat(), replacePaint)
    layer.contentVersion++
}

class PixelEntry(val layerId: Long, val rect: Rect, val before: Bitmap, val after: Bitmap) : HistoryEntry {
    override val bytes: Long get() = before.byteCount.toLong() + after.byteCount
    override fun undo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeRegion(it, rect, before) } }
    override fun redo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeRegion(it, rect, after) } }
}

class LayerAddEntry(val layer: Layer, val index: Int, val prevActive: Long) : HistoryEntry {
    override val bytes: Long get() = layer.bitmap.byteCount.toLong()
    override fun undo(doc: Document, ctx: HistoryContext) {
        doc.layers.removeAll { it.id == layer.id }
        doc.activeLayerId = prevActive
    }
    override fun redo(doc: Document, ctx: HistoryContext) {
        doc.layers.add(index.coerceIn(0, doc.layers.size), layer)
        doc.activeLayerId = layer.id
    }
}

class LayerRemoveEntry(val layer: Layer, val index: Int, val nextActive: Long) : HistoryEntry {
    override val bytes: Long get() = layer.bitmap.byteCount.toLong()
    override fun undo(doc: Document, ctx: HistoryContext) {
        doc.layers.add(index.coerceIn(0, doc.layers.size), layer)
        doc.activeLayerId = layer.id
    }
    override fun redo(doc: Document, ctx: HistoryContext) {
        doc.layers.removeAll { it.id == layer.id }
        doc.activeLayerId = nextActive
    }
}

class LayerMoveEntry(val layerId: Long, val from: Int, val to: Int) : HistoryEntry {
    override val bytes: Long get() = 64
    private fun move(doc: Document, a: Int, b: Int) {
        val i = doc.indexOf(layerId)
        if (i < 0 || i != a) return
        val l = doc.layers.removeAt(i)
        doc.layers.add(b.coerceIn(0, doc.layers.size), l)
    }
    override fun undo(doc: Document, ctx: HistoryContext) = move(doc, to, from)
    override fun redo(doc: Document, ctx: HistoryContext) = move(doc, from, to)
}

class LayerPropsEntry(val layerId: Long, val before: LayerProps, val after: LayerProps) : HistoryEntry {
    override val bytes: Long get() = 128
    override fun undo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.props = before }
    override fun redo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.props = after }
}

class SelectionEntry(val before: Selection?, val after: Selection?) : HistoryEntry {
    override val bytes: Long get() = (before?.mask?.byteCount ?: 0).toLong() + (after?.mask?.byteCount ?: 0)
    override fun undo(doc: Document, ctx: HistoryContext) { ctx.selection = before?.copy() }
    override fun redo(doc: Document, ctx: HistoryContext) { ctx.selection = after?.copy() }
}

/** Several entries that undo and redo together. */
class GroupEntry(val entries: List<HistoryEntry>) : HistoryEntry {
    override val bytes: Long get() = entries.sumOf { it.bytes }
    override fun undo(doc: Document, ctx: HistoryContext) { entries.asReversed().forEach { it.undo(doc, ctx) } }
    override fun redo(doc: Document, ctx: HistoryContext) { entries.forEach { it.redo(doc, ctx) } }
}

/**
 * Undo/redo stack with a memory budget. Oldest steps are dropped first.
 */
class History(private val budgetBytes: Long = 256L * 1024 * 1024, private val maxSteps: Int = 100) {
    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(entry: HistoryEntry) {
        undoStack.addLast(entry)
        redoStack.clear()
        trim()
    }

    fun undo(doc: Document, ctx: HistoryContext): Boolean {
        val e = undoStack.removeLastOrNull() ?: return false
        e.undo(doc, ctx)
        redoStack.addLast(e)
        return true
    }

    fun redo(doc: Document, ctx: HistoryContext): Boolean {
        val e = redoStack.removeLastOrNull() ?: return false
        e.redo(doc, ctx)
        undoStack.addLast(e)
        return true
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    private fun trim() {
        var total = undoStack.sumOf { it.bytes } + redoStack.sumOf { it.bytes }
        while ((undoStack.size > maxSteps || total > budgetBytes) && undoStack.size > 1) {
            total -= undoStack.removeFirst().bytes
        }
    }
}
