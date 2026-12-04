package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * How the lifted piece can be shaped, as in other drawing apps:
 * FREE moves, scales and rotates it; DISTORT moves each corner on its own (perspective);
 * MESH bends it with a grid of points (warp).
 */
enum class TransformMode(val labelRes: Int, val hintRes: Int) {
    FREE(app.plume.draw.R.string.transform_free, app.plume.draw.R.string.transform_free_hint),
    DISTORT(app.plume.draw.R.string.transform_distort, app.plume.draw.R.string.transform_distort_hint),
    MESH(app.plume.draw.R.string.transform_mesh, app.plume.draw.R.string.transform_mesh_hint),
}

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
    /** Maps the piece to the document in FREE and DISTORT modes (a perspective matrix in DISTORT). */
    val matrix = Matrix().apply { setTranslate(originalBounds.left.toFloat(), originalBounds.top.toFloat()) }

    var mode = TransformMode.FREE
        private set

    /** DISTORT: the four corners in document space (top-left, top-right, bottom-right, bottom-left). */
    private val quad = FloatArray(8)

    /** MESH: (cells + 1)² points in document space, row by row. */
    var mesh: FloatArray? = null
        private set

    private val pts = FloatArray(8)
    private val w get() = pixels.width.toFloat()
    private val h get() = pixels.height.toFloat()

    /** Corners in document space: top-left, top-right, bottom-right, bottom-left. */
    fun corners(): FloatArray {
        val m = mesh
        if (mode == TransformMode.MESH && m != null) {
            val n = MESH_CELLS
            fun at(i: Int, j: Int) = (j * (n + 1) + i) * 2
            return floatArrayOf(
                m[at(0, 0)], m[at(0, 0) + 1], m[at(n, 0)], m[at(n, 0) + 1],
                m[at(n, n)], m[at(n, n) + 1], m[at(0, n)], m[at(0, n) + 1],
            )
        }
        pts[0] = 0f; pts[1] = 0f; pts[2] = w; pts[3] = 0f
        pts[4] = w; pts[5] = h; pts[6] = 0f; pts[7] = h
        matrix.mapPoints(pts)
        return pts.copyOf()
    }

    fun center(): PointF {
        val m = mesh
        if (mode == TransformMode.MESH && m != null) {
            var sx = 0f
            var sy = 0f
            for (i in m.indices step 2) { sx += m[i]; sy += m[i + 1] }
            val n = m.size / 2
            return PointF(sx / n, sy / n)
        }
        val c = floatArrayOf(w / 2f, h / 2f)
        matrix.mapPoints(c)
        return PointF(c[0], c[1])
    }

    fun mappedBounds(): Rect {
        val r = RectF()
        val m = mesh
        if (mode == TransformMode.MESH && m != null) {
            r.set(m[0], m[1], m[0], m[1])
            for (i in m.indices step 2) r.union(m[i], m[i + 1])
        } else {
            val k = corners()
            r.set(k[0], k[1], k[0], k[1])
            for (i in 0 until 4) r.union(k[i * 2], k[i * 2 + 1])
        }
        val out = Rect()
        r.roundOut(out)
        out.inset(-2, -2)
        return out
    }

    /** Is (x, y) inside the transformed piece? */
    fun contains(x: Float, y: Float): Boolean {
        if (mode == TransformMode.MESH) return mappedBounds().contains(x.toInt(), y.toInt())
        val inv = Matrix()
        if (!matrix.invert(inv)) return false
        val p = floatArrayOf(x, y)
        inv.mapPoints(p)
        return p[0] >= 0 && p[1] >= 0 && p[0] <= w && p[1] <= h
    }

    /** Draws [src] (the piece, or anything the same size) the way the piece is shaped now. */
    fun drawShaped(canvas: android.graphics.Canvas, src: android.graphics.Bitmap, paint: android.graphics.Paint?) {
        val m = mesh
        if (mode == TransformMode.MESH && m != null) {
            canvas.drawBitmapMesh(src, MESH_CELLS, MESH_CELLS, m, 0, null, 0, paint)
        } else {
            canvas.drawBitmap(src, matrix, paint)
        }
    }

    /** DISTORT starts from the current shape; MESH starts as an even grid over it. */
    fun switchTo(next: TransformMode) {
        if (next == mode) return
        when (next) {
            TransformMode.FREE -> Unit // a perspective matrix keeps working for moving, scaling and rotating
            TransformMode.DISTORT -> corners().copyInto(quad)
            TransformMode.MESH -> {
                val n = MESH_CELLS
                val v = FloatArray((n + 1) * (n + 1) * 2)
                for (j in 0..n) for (i in 0..n) {
                    val k = (j * (n + 1) + i) * 2
                    v[k] = w * i / n
                    v[k + 1] = h * j / n
                }
                matrix.mapPoints(v)
                mesh = v
            }
        }
        mode = next
    }

    /** DISTORT: moves one corner (0..3). */
    fun moveCorner(index: Int, dx: Float, dy: Float) {
        quad[index * 2] += dx
        quad[index * 2 + 1] += dy
        updateFromQuad()
    }

    /** MESH: moves one grid point. */
    fun moveMeshPoint(index: Int, dx: Float, dy: Float) {
        val m = mesh ?: return
        m[index * 2] += dx
        m[index * 2 + 1] += dy
    }

    /** Index of the corner (DISTORT) or grid point (MESH) within [radius] of (x, y), or -1. */
    fun handleAt(x: Float, y: Float, radius: Float): Int {
        val p = if (mode == TransformMode.MESH) mesh ?: return -1 else if (mode == TransformMode.DISTORT) quad else return -1
        var best = -1
        var bestD = radius
        for (i in 0 until p.size / 2) {
            val d = distance(x, y, p[i * 2], p[i * 2 + 1])
            if (d <= bestD) { bestD = d; best = i }
        }
        return best
    }

    private fun updateFromQuad() {
        val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        matrix.setPolyToPoly(src, 0, quad, 0, 4)
    }

    /** Applies a move, scale, rotation or flip in document space, whatever the mode. */
    private fun post(m: Matrix) {
        when (mode) {
            TransformMode.FREE -> matrix.postConcat(m)
            TransformMode.DISTORT -> { m.mapPoints(quad); updateFromQuad() }
            TransformMode.MESH -> mesh?.let { m.mapPoints(it) }
        }
    }

    fun translate(dx: Float, dy: Float) = post(Matrix().apply { setTranslate(dx, dy) })

    fun scaleAboutCenter(factor: Float) {
        val c = center()
        post(Matrix().apply { setScale(factor, factor, c.x, c.y) })
    }

    fun rotateAboutCenter(degrees: Float) {
        val c = center()
        post(Matrix().apply { setRotate(degrees, c.x, c.y) })
    }

    fun flipHorizontal() {
        val c = center()
        post(Matrix().apply { setScale(-1f, 1f, c.x, c.y) })
    }

    fun flipVertical() {
        val c = center()
        post(Matrix().apply { setScale(1f, -1f, c.x, c.y) })
    }

    companion object {
        const val MESH_CELLS = 4

        fun angle(cx: Float, cy: Float, x: Float, y: Float): Float =
            Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()

        fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float = hypot(bx - ax, by - ay)
    }
}
