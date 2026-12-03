package app.plume.draw.ui.editor

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import app.plume.draw.R
import app.plume.draw.engine.Layer
import app.plume.draw.engine.StrokeEraseEntry
import app.plume.draw.engine.StrokeRecord
import app.plume.draw.engine.cropOf
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * Stroke eraser: touching a stroke removes the whole stroke, like erasing a
 * vector line. The layer is rebuilt from its base plus the strokes that remain.
 */

private val replacePaint = Paint().apply { blendMode = BlendMode.SRC }
private val strokeErasedThisGesture = ArrayList<Pair<Int, StrokeRecord>>()
private val strokeEraseRect = Rect()
private var strokeEraseBefore: Bitmap? = null

internal fun EditorController.startStrokeErase(x: Float, y: Float): Boolean {
    val layer = editableLayer() ?: return false
    if (layer.strokes.isEmpty() || layer.base == null) {
        toast(R.string.msg_no_strokes_to_erase)
        return false
    }
    strokeErasing = true
    strokeErasedThisGesture.clear()
    strokeEraseRect.setEmpty()
    strokeEraseBefore = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
    strokeEraseAt(x, y)
    return true
}

internal fun EditorController.strokeEraseAt(x: Float, y: Float) {
    val layer = doc.activeLayer ?: return
    val radius = max(eraserSize / 2f, 6f)
    var i = layer.strokes.size - 1
    while (i >= 0) {
        val rec = layer.strokes[i]
        if (hits(rec, x, y, radius)) {
            layer.strokes.removeAt(i)
            strokeErasedThisGesture.add(i to rec)
            rebuildRegion(layer, rec.bounds)
            strokeEraseRect.union(rec.bounds)
            layer.contentVersion++
            render(rec.bounds)
        }
        i--
    }
}

internal fun EditorController.finishStrokeErase() {
    strokeErasing = false
    val layer = doc.activeLayer
    val before = strokeEraseBefore
    strokeEraseBefore = null
    if (layer == null || before == null || strokeErasedThisGesture.isEmpty()) {
        before?.recycle()
        return
    }
    val r = Rect(strokeEraseRect)
    if (!r.intersect(0, 0, doc.width, doc.height)) { before.recycle(); return }
    val entry = StrokeEraseEntry(layer.id, r, cropOf(before, r), cropOf(layer.bitmap, r), strokeErasedThisGesture.toList())
    before.recycle()
    push(entry)
    showHud(HudKind.DONE, R.string.hud_strokes_erased, strokeErasedThisGesture.size)
    strokeErasedThisGesture.clear()
}

/** Does the stroke have paint within [radius] of (x, y)? */
private fun hits(rec: StrokeRecord, x: Float, y: Float, radius: Float): Boolean {
    val b = rec.bounds
    if (x < b.left - radius || x > b.right + radius || y < b.top - radius || y > b.bottom + radius) return false
    fun alphaAt(px: Float, py: Float): Int {
        val ix = (px - b.left).toInt()
        val iy = (py - b.top).toInt()
        if (ix < 0 || iy < 0 || ix >= rec.pixels.width || iy >= rec.pixels.height) return 0
        return Color.alpha(rec.pixels.getPixel(ix, iy))
    }
    if (alphaAt(x, y) > 20) return true
    for (ring in listOf(0.5f, 1f)) {
        for (k in 0 until 8) {
            val a = (k / 8.0 * 2 * Math.PI).toFloat()
            if (alphaAt(x + cos(a) * radius * ring, y + sin(a) * radius * ring) > 20) return true
        }
    }
    return false
}

/** Redraws [rect] of the layer from its base and the strokes that remain. */
internal fun rebuildRegion(layer: Layer, rect: Rect) {
    val base = layer.base ?: return
    val c = Canvas(layer.bitmap)
    c.save()
    c.clipRect(rect)
    c.drawBitmap(base, 0f, 0f, replacePaint)
    val p = Paint()
    for (s in layer.strokes) {
        if (!Rect.intersects(s.bounds, rect)) continue
        p.alpha = s.alpha
        p.blendMode = if (s.alphaLocked) BlendMode.SRC_ATOP else BlendMode.SRC_OVER
        c.drawBitmap(s.pixels, s.bounds.left.toFloat(), s.bounds.top.toFloat(), p)
    }
    c.restore()
}

/** Keeps stroke memory in check by flattening the oldest strokes into the base. */
internal fun trimStrokes(layer: Layer, budget: Long = 96L * 1024 * 1024) {
    val base = layer.base ?: return
    val c = Canvas(base)
    val p = Paint()
    while (layer.strokeBytes > budget && layer.strokes.size > 1) {
        val s = layer.strokes.removeAt(0)
        p.alpha = s.alpha
        p.blendMode = if (s.alphaLocked) BlendMode.SRC_ATOP else BlendMode.SRC_OVER
        c.drawBitmap(s.pixels, s.bounds.left.toFloat(), s.bounds.top.toFloat(), p)
    }
}
