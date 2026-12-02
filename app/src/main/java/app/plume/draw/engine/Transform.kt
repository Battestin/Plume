package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Pixels lifted off a layer while the Transform tool is active.
 * [matrix] maps the floating bitmap's own coordinates to document coordinates.
 */
class FloatingTransform(
    val layerId: Long,
    val pixels: Bitmap,
    val originalBounds: Rect,
    /** Full copy of the layer before anything was lifted, for cancel and undo. */
    val layerBefore: Bitmap,
    /** Selection before the transform, when the lift came from a selection. */
    val selectionBefore: Selection?,
) {
    val matrix = Matrix().apply { setTranslate(originalBounds.left.toFloat(), originalBounds.top.toFloat()) }

    private val pts = FloatArray(8)

    /** Corners in document space: top-left, top-right, bottom-right, bottom-left. */
    fun corners(): FloatArray {
        val w = pixels.width.toFloat()
        val h = pixels.height.toFloat()
        pts[0] = 0f; pts[1] = 0f; pts[2] = w; pts[3] = 0f
        pts[4] = w; pts[5] = h; pts[6] = 0f; pts[7] = h
        matrix.mapPoints(pts)
        return pts.copyOf()
    }

    fun center(): PointF {
        val c = floatArrayOf(pixels.width / 2f, pixels.height / 2f)
        matrix.mapPoints(c)
        return PointF(c[0], c[1])
    }

    fun mappedBounds(): Rect {
        val r = RectF(0f, 0f, pixels.width.toFloat(), pixels.height.toFloat())
        matrix.mapRect(r)
        val out = Rect()
        r.roundOut(out)
        out.inset(-2, -2)
        return out
    }

    /** Is (x, y) inside the transformed box? */
    fun contains(x: Float, y: Float): Boolean {
        val inv = Matrix()
        if (!matrix.invert(inv)) return false
        val p = floatArrayOf(x, y)
        inv.mapPoints(p)
        return p[0] >= 0 && p[1] >= 0 && p[0] <= pixels.width && p[1] <= pixels.height
    }

    fun translate(dx: Float, dy: Float) { matrix.postTranslate(dx, dy) }

    fun scaleAboutCenter(factor: Float) {
        val c = center()
        matrix.postScale(factor, factor, c.x, c.y)
    }

    fun rotateAboutCenter(degrees: Float) {
        val c = center()
        matrix.postRotate(degrees, c.x, c.y)
    }

    fun flipHorizontal() {
        val c = center()
        matrix.postScale(-1f, 1f, c.x, c.y)
    }

    fun flipVertical() {
        val c = center()
        matrix.postScale(1f, -1f, c.x, c.y)
    }

    companion object {
        fun angle(cx: Float, cy: Float, x: Float, y: Float): Float =
            Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()

        fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float = hypot(bx - ax, by - ay)
    }
}
