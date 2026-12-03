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

internal fun writeRegion(layer: Layer, r: Rect, pixels: Bitmap) {
    Canvas(layer.bitmap).drawBitmap(pixels, r.left.toFloat(), r.top.toFloat(), replacePaint)
    layer.contentVersion++
}

internal fun writeMaskRegion(layer: Layer, r: Rect, pixels: Bitmap) {
    val m = layer.mask ?: return
    Canvas(m).drawBitmap(pixels, r.left.toFloat(), r.top.toFloat(), replacePaint)
    layer.contentVersion++
}

/** Pixels changed on a layer's mask (the layer's own pixels are untouched). */
class MaskPixelEntry(val layerId: Long, val rect: Rect, val before: Bitmap, val after: Bitmap) : HistoryEntry {
    override val bytes: Long get() = before.byteCount.toLong() + after.byteCount
    override fun undo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeMaskRegion(it, rect, before) } }
    override fun redo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeMaskRegion(it, rect, after) } }
}

/** A mask added, removed, or switched on or off. Keeps the mask bitmap itself, not a copy. */
class MaskEntry(
    val layerId: Long,
    val before: Bitmap?,
    val after: Bitmap?,
    val enabledBefore: Boolean,
    val enabledAfter: Boolean,
) : HistoryEntry {
    override val bytes: Long get() = if (before === after) 64L else maxOf(before?.byteCount ?: 0, after?.byteCount ?: 0).toLong()
    private fun set(doc: Document, m: Bitmap?, on: Boolean) {
        val l = doc.layerById(layerId) ?: return
        l.mask = m
        l.maskEnabled = on
        l.contentVersion++
    }
    override fun undo(doc: Document, ctx: HistoryContext) = set(doc, before, enabledBefore)
    override fun redo(doc: Document, ctx: HistoryContext) = set(doc, after, enabledAfter)
}

open class PixelEntry(val layerId: Long, val rect: Rect, val before: Bitmap, val after: Bitmap) : HistoryEntry {
    override val bytes: Long get() = before.byteCount.toLong() + after.byteCount
    override fun undo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeRegion(it, rect, before) } }
    override fun redo(doc: Document, ctx: HistoryContext) { doc.layerById(layerId)?.let { writeRegion(it, rect, after) } }
}

/** A brush stroke: pixels plus its editable stroke record. */
class StrokeEntry(layerId: Long, rect: Rect, before: Bitmap, after: Bitmap, val record: StrokeRecord) :
    PixelEntry(layerId, rect, before, after) {
    override val bytes: Long get() = super.bytes + record.pixels.byteCount
    override fun undo(doc: Document, ctx: HistoryContext) {
        super.undo(doc, ctx)
        doc.layerById(layerId)?.strokes?.remove(record)
    }
    override fun redo(doc: Document, ctx: HistoryContext) {
        super.redo(doc, ctx)
        val l = doc.layerById(layerId) ?: return
        // Only while the layer still has its stroke base; otherwise the stroke is plain pixels.
        if (l.base != null && record !in l.strokes) l.strokes.add(record)
    }
}

/** Whole strokes removed by the stroke eraser. */
class StrokeEraseEntry(
    layerId: Long,
    rect: Rect,
    before: Bitmap,
    after: Bitmap,
    val removed: List<Pair<Int, StrokeRecord>>,
) : PixelEntry(layerId, rect, before, after) {
    override fun undo(doc: Document, ctx: HistoryContext) {
        super.undo(doc, ctx)
        val l = doc.layerById(layerId) ?: return
        if (l.base == null) return
        removed.sortedBy { it.first }.forEach { (i, r) -> l.strokes.add(i.coerceIn(0, l.strokes.size), r) }
    }
    override fun redo(doc: Document, ctx: HistoryContext) {
        super.redo(doc, ctx)
        doc.layerById(layerId)?.strokes?.removeAll(removed.map { it.second }.toSet())
    }
}

/** Snapshot of layer order, folder membership and folders, for folder operations. */
data class Structure(val order: List<Long>, val folderOf: Map<Long, Long>, val folders: List<Folder>, val active: Long)

fun Document.structure() = Structure(layers.map { it.id }, layers.associate { it.id to it.folderId }, folders.toList(), activeLayerId)

fun Document.restore(s: Structure) {
    val byId = layers.associateBy { it.id }
    val ordered = s.order.mapNotNull { byId[it] }
    if (ordered.size == layers.size) { layers.clear(); layers.addAll(ordered) }
    layers.forEach { it.folderId = s.folderOf[it.id] ?: 0L }
    folders.clear(); folders.addAll(s.folders)
    if (layerById(s.active) != null) activeLayerId = s.active
}

class StructureEntry(val before: Structure, val after: Structure) : HistoryEntry {
    override val bytes: Long get() = 256
    override fun undo(doc: Document, ctx: HistoryContext) = doc.restore(before)
    override fun redo(doc: Document, ctx: HistoryContext) = doc.restore(after)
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

/** Which layer is active, restored on undo (used with multi-layer changes). */
class ActiveLayerEntry(val before: Long, val after: Long) : HistoryEntry {
    override val bytes: Long get() = 16
    override fun undo(doc: Document, ctx: HistoryContext) { doc.activeLayerId = before }
    override fun redo(doc: Document, ctx: HistoryContext) { doc.activeLayerId = after }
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

    fun undo(doc: Document, ctx: HistoryContext): HistoryEntry? {
        val e = undoStack.removeLastOrNull() ?: return null
        e.undo(doc, ctx)
        redoStack.addLast(e)
        return e
    }

    fun redo(doc: Document, ctx: HistoryContext): HistoryEntry? {
        val e = redoStack.removeLastOrNull() ?: return null
        e.redo(doc, ctx)
        undoStack.addLast(e)
        return e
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
