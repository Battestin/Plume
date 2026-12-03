package app.plume.draw.ui.editor

import android.graphics.Color
import app.plume.draw.R
import app.plume.draw.engine.InputPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/*
 * Hold-to-shape: holding the pen still at the end of a stroke replaces the stroke
 * with a clean straight line, circle or ellipse. Hold-to-pick: holding still right
 * after touching the canvas picks a color instead of drawing.
 */

/** Called by the canvas after the pen has rested for a moment mid-stroke. Returns true if snapped. */
internal fun EditorController.trySnapShape(): Boolean {
    if (!strokeActive || shapeLocked || strokeKind != StrokeKind.BRUSH) return false
    val pts = strokePoints
    if (pts.size < 6) return false
    var length = 0f
    for (i in 1 until pts.size) length += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
    if (length < 24f) return false

    val s = pts.first()
    val e = pts.last()
    val chord = hypot(e.x - s.x, e.y - s.y)
    val pressure = pts.map { it.pressure }.sorted()[pts.size / 2]

    val shape: List<InputPoint>
    val label: Int
    if (chord > 0.85f * length && maxDeviation(pts, s, e) < max(6f, chord * 0.07f)) {
        shape = listOf(InputPoint(s.x, s.y, pressure), InputPoint(e.x, e.y, pressure))
        label = R.string.shape_line
    } else if (chord < 0.2f * length) {
        val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
        val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
        val cx = (minX + maxX) / 2f; val cy = (minY + maxY) / 2f
        var rx = (maxX - minX) / 2f; var ry = (maxY - minY) / 2f
        if (rx < 4f || ry < 4f) return false
        // Reject scribbles: points must sit near the ellipse outline.
        val err = pts.map { abs(hypot((it.x - cx) / rx, (it.y - cy) / ry) - 1f) }.average()
        if (err > 0.22) return false
        val circle = abs(rx - ry) / max(rx, ry) < 0.15f
        if (circle) { val r = (rx + ry) / 2f; rx = r; ry = r }
        label = if (circle) R.string.shape_circle else R.string.shape_ellipse
        val n = 96
        shape = (0..n).map { k ->
            val a = (k / n.toDouble() * 2 * Math.PI).toFloat()
            InputPoint(cx + cos(a) * rx, cy + sin(a) * ry, pressure)
        }
    } else {
        return false
    }

    // Replace the drawn stroke with the clean shape (no stabilizer, so it is exact).
    stroke.clear(strokeBounds)
    render(strokeBounds)
    strokeBounds.setEmpty()
    val stab = stroke.stabilizer
    stroke.stabilizer = 0
    afterStrokeDraw(stroke.begin(shape.first()))
    for (i in 1 until shape.size) afterStrokeDraw(stroke.move(shape[i]))
    stroke.stabilizer = stab
    shapeLocked = true
    showHud(HudKind.DONE, label)
    return true
}

private fun maxDeviation(pts: List<InputPoint>, a: InputPoint, b: InputPoint): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(0.001f)
    return pts.maxOf { abs((it.x - a.x) * dy - (it.y - a.y) * dx) / len }
}

/** Hold-to-pick started: drop the stroke and sample the color under the pen. */
internal fun EditorController.beginHoldPick(x: Float, y: Float) {
    pointerCancel()
    holdPickAt(x, y)
}

internal fun EditorController.holdPickAt(x: Float, y: Float) {
    val ix = x.toInt()
    val iy = y.toInt()
    if (ix !in 0 until doc.width || iy !in 0 until doc.height) return
    val c = compositor.output.getPixel(ix, iy)
    if (Color.alpha(c) == 0) return
    primaryColor = c or 0xFF000000.toInt()
    holdPickColor = primaryColor
}

internal fun EditorController.endHoldPick() {
    if (holdPickColor != null) {
        rememberColor(primaryColor)
        showHud(HudKind.DONE, R.string.hud_color_picked, "#" + hex(primaryColor))
    }
    holdPickColor = null
}
