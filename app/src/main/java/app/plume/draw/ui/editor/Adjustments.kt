package app.plume.draw.ui.editor

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import app.plume.draw.R
import app.plume.draw.engine.PixelEntry
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Values of the Adjustments panel. Neutral values leave the image unchanged. */
data class AdjustValues(
    val hue: Float = 0f,          // -180..180 degrees
    val saturation: Float = 1f,   // 0..2
    val brightness: Float = 0f,   // -1..1
    val contrast: Float = 1f,     // 0..2
    val blur: Float = 0f,         // 0..40 px
)

/** Original pixels of the layer being adjusted, kept until Apply or Cancel. */
internal class AdjustSession(val layerId: Long, val original: Bitmap)

internal var adjustSession: AdjustSession? = null

internal fun EditorController.beginAdjust(): Boolean {
    val layer = editableLayer() ?: return false
    adjustSession?.let { cancelAdjust() }
    adjustSession = AdjustSession(layer.id, layer.bitmap.copy(Bitmap.Config.ARGB_8888, false))
    return true
}

/** Live preview: redraws the layer from the original with the values applied. */
internal fun EditorController.previewAdjust(v: AdjustValues) {
    val s = adjustSession ?: return
    val layer = doc.layerById(s.layerId) ?: return
    val src = if (v.blur > 0.5f) blurred(s.original, v.blur) else s.original
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrixFor(v)) }
    val c = Canvas(layer.bitmap)
    val sel = selection
    if (sel == null) {
        paint.blendMode = BlendMode.SRC
        c.drawBitmap(src, 0f, 0f, paint)
    } else {
        // Outside the selection stays original; inside gets the adjusted pixels.
        c.drawBitmap(s.original, 0f, 0f, Paint().apply { blendMode = BlendMode.SRC })
        c.drawBitmap(sel.mask, 0f, 0f, Paint().apply { blendMode = BlendMode.DST_OUT })
        val temp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val tc = Canvas(temp)
        tc.drawBitmap(src, 0f, 0f, paint)
        tc.drawBitmap(sel.mask, 0f, 0f, Paint().apply { blendMode = BlendMode.DST_IN })
        c.drawBitmap(temp, 0f, 0f, null)
        temp.recycle()
    }
    if (src !== s.original) src.recycle()
    layer.contentVersion++
    render(null)
}

internal fun EditorController.applyAdjust() {
    val s = adjustSession ?: return
    adjustSession = null
    val layer = doc.layerById(s.layerId) ?: return
    val full = Rect(0, 0, doc.width, doc.height)
    push(PixelEntry(layer.id, full, s.original, layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)))
    showHud(HudKind.DONE, R.string.hud_adjust_applied)
    render(null)
}

internal fun EditorController.cancelAdjust() {
    val s = adjustSession ?: return
    adjustSession = null
    val layer = doc.layerById(s.layerId) ?: return
    Canvas(layer.bitmap).drawBitmap(s.original, 0f, 0f, Paint().apply { blendMode = BlendMode.SRC })
    s.original.recycle()
    layer.contentVersion++
    render(null)
}

private fun blurred(src: Bitmap, radius: Float): Bitmap {
    val f = 1f / (1f + radius * 0.35f)
    val small = Bitmap.createScaledBitmap(src, max(1, (src.width * f).toInt()), max(1, (src.height * f).toInt()), true)
    val out = Bitmap.createScaledBitmap(small, src.width, src.height, true)
    small.recycle()
    return out
}

private fun matrixFor(v: AdjustValues): ColorMatrix {
    val m = ColorMatrix()
    m.postConcat(hueMatrix(v.hue))
    m.postConcat(ColorMatrix().apply { setSaturation(v.saturation) })
    val c = v.contrast
    val t = (1f - c) * 127.5f + v.brightness * 127.5f
    m.postConcat(
        ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    return m
}

/** Rotates hue around the gray axis, keeping brightness. */
private fun hueMatrix(degrees: Float): ColorMatrix {
    val a = Math.toRadians(degrees.toDouble())
    val cosA = cos(a).toFloat()
    val sinA = sin(a).toFloat()
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    return ColorMatrix(
        floatArrayOf(
            lr + cosA * (1 - lr) + sinA * (-lr), lg + cosA * (-lg) + sinA * (-lg), lb + cosA * (-lb) + sinA * (1 - lb), 0f, 0f,
            lr + cosA * (-lr) + sinA * 0.143f, lg + cosA * (1 - lg) + sinA * 0.140f, lb + cosA * (-lb) + sinA * (-0.283f), 0f, 0f,
            lr + cosA * (-lr) + sinA * (-(1 - lr)), lg + cosA * (-lg) + sinA * lg, lb + cosA * (1 - lb) + sinA * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}
