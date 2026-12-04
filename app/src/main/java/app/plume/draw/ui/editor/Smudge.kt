package app.plume.draw.ui.editor

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import app.plume.draw.engine.BrushLibrary
import app.plume.draw.engine.Layer
import app.plume.draw.engine.PixelEntry
import app.plume.draw.engine.StampCache
import app.plume.draw.engine.cropOf
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** One smudge or blur gesture, working directly on the layer's pixels. */
internal class SmudgeSession(
    val layer: Layer,
    val before: Bitmap,
    var pickup: Bitmap?,
    var lastX: Float,
    var lastY: Float,
    val bounds: Rect = Rect(),
)

private val softStamp by lazy { StampCache.stampFor(BrushLibrary.defaults.first { it.id == "soft-round" }.copy(hardness = 0.2f)) }
private val dstIn = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.DST_IN }

internal fun EditorController.startSmudge(x: Float, y: Float): Boolean {
    val layer = editableLayer() ?: return false
    val s = smudgeSize.roundToInt().coerceAtLeast(4)
    val pickup = if (smudgeMode == SmudgeMode.SMUDGE) squareAround(layer.bitmap, x, y, s) else null
    smudgeSession = SmudgeSession(layer, layer.bitmap.copy(Bitmap.Config.ARGB_8888, false), pickup, x, y)
    dab(x, y)
    return true
}

internal fun EditorController.smudgeTo(x: Float, y: Float) {
    val s = smudgeSession ?: return
    val step = max(1f, smudgeSize * 0.15f)
    val dist = hypot(x - s.lastX, y - s.lastY)
    if (dist < step) return
    val n = (dist / step).toInt()
    for (i in 1..n) {
        val t = i / n.toFloat()
        dab(s.lastX + (x - s.lastX) * t, s.lastY + (y - s.lastY) * t)
    }
    s.lastX = x
    s.lastY = y
}

internal fun EditorController.finishSmudge() {
    val s = smudgeSession ?: return
    smudgeSession = null
    s.pickup?.recycle()
    val r = Rect(s.bounds)
    if (r.isEmpty || !r.intersect(0, 0, doc.width, doc.height)) { s.before.recycle(); return }
    s.layer.contentVersion++
    push(PixelEntry(s.layer.id, r, cropOf(s.before, r), cropOf(s.layer.bitmap, r)))
    s.before.recycle()
}

/** A size × size copy of the layer centred on (x, y); outside the canvas stays transparent. */
private fun squareAround(src: Bitmap, x: Float, y: Float, size: Int): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(src, -(x - size / 2f), -(y - size / 2f), null)
    return out
}

private fun EditorController.dab(x: Float, y: Float) {
    val s = smudgeSession ?: return
    val layer = s.layer
    val size = smudgeSize.roundToInt().coerceAtLeast(4)
    val left = x - size / 2f
    val top = y - size / 2f
    val strength = smudgeStrength.coerceIn(0.05f, 1f)

    val piece: Bitmap = when (smudgeMode) {
        SmudgeMode.SMUDGE -> (s.pickup ?: return).copy(Bitmap.Config.ARGB_8888, true)
        SmudgeMode.BLUR -> {
            val under = squareAround(layer.bitmap, x, y, size)
            val small = Bitmap.createScaledBitmap(under, max(1, size / 6), max(1, size / 6), true)
            val blurred = Bitmap.createScaledBitmap(small, size, size, true).copy(Bitmap.Config.ARGB_8888, true)
            under.recycle(); small.recycle()
            blurred
        }
    }
    // Soft round edge, then keep inside the selection.
    val pc = Canvas(piece)
    pc.drawBitmap(softStamp, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), dstIn)
    selection?.let { pc.drawBitmap(it.mask, -left, -top, dstIn) }

    val p = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        alpha = (strength * 255).toInt()
        blendMode = if (layer.alphaLocked) BlendMode.SRC_ATOP else BlendMode.SRC_OVER
    }
    Canvas(layer.bitmap).drawBitmap(piece, left, top, p)
    piece.recycle()

    // Smudge carries paint: mix what is under the brush into the pickup.
    s.pickup?.let { pickup ->
        val under = squareAround(layer.bitmap, x, y, size)
        val mix = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = ((1f - strength) * 255).toInt().coerceIn(10, 245) }
        Canvas(pickup).drawBitmap(under, 0f, 0f, mix)
        under.recycle()
    }

    val r = Rect(left.toInt() - 1, top.toInt() - 1, (left + size).toInt() + 2, (top + size).toInt() + 2)
    s.bounds.union(r)
    renderSoon(r)
}
