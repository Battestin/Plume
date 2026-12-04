package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import app.plume.draw.R

enum class SelectionMode(val labelRes: Int) {
    REPLACE(R.string.sel_new), ADD(R.string.sel_add), SUBTRACT(R.string.sel_subtract)
}

/**
 * A pixel selection stored as an alpha mask the size of the document.
 * Opaque mask pixels are selected. [bounds] is a conservative bounding box.
 */
class Selection private constructor(val mask: Bitmap, val bounds: Rect) {

    /**
     * The edge of the selection as a shape, in document pixels, when it is known (lasso
     * selections and their combinations). Drawn as a dashed line so the edge is exact on screen.
     */
    var outline: Path? = null
        internal set

    fun copy(): Selection = Selection(mask.copy(Bitmap.Config.ALPHA_8, true), Rect(bounds)).also { c ->
        c.outline = outline?.let { Path(it) }
    }

    /** A copy of [outline] moved by [m] (for selections that move with transformed pixels). */
    fun outlineMoved(m: android.graphics.Matrix): Path? = outline?.let { Path(it).apply { transform(m) } }

    /** Wraps [mask] with a known outline. */
    fun withOutline(p: Path?): Selection = also { outline = p }

    val isEmpty: Boolean get() = bounds.isEmpty

    fun contains(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0 || x >= mask.width || y >= mask.height) return false
        return Color.alpha(mask.getPixel(x, y)) > 127
    }

    companion object {
        private fun emptyMask(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)

        /** Wraps an existing ALPHA_8 mask. */
        fun fromMask(mask: Bitmap, bounds: Rect): Selection = Selection(mask, Rect(bounds))

        fun all(w: Int, h: Int): Selection {
            val m = emptyMask(w, h)
            Canvas(m).drawColor(Color.BLACK)
            return Selection(m, Rect(0, 0, w, h))
        }

        fun fromPath(w: Int, h: Int, path: Path): Selection {
            val m = emptyMask(w, h)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
            Canvas(m).drawPath(path, p)
            val rf = RectF()
            path.computeBounds(rf, true)
            val r = Rect()
            rf.roundOut(r)
            r.inset(-1, -1)
            if (!r.intersect(0, 0, w, h)) r.setEmpty()
            return Selection(m, r).also { it.outline = Path(path) }
        }

        /** Builds a selection from a boolean pixel mask (used by the magic wand). */
        fun fromPixels(w: Int, h: Int, selected: BooleanArray, bounds: Rect): Selection {
            val px = IntArray(w * h)
            for (i in px.indices) if (selected[i]) px[i] = Color.BLACK
            val argb = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            val m = emptyMask(w, h)
            Canvas(m).drawBitmap(argb, 0f, 0f, null)
            argb.recycle()
            return Selection(m, Rect(bounds))
        }

        /** Combines [current] with [incoming] according to [mode]. Returns null when nothing is selected. */
        fun combine(current: Selection?, incoming: Selection, mode: SelectionMode): Selection? {
            if (current == null || mode == SelectionMode.REPLACE) {
                return if (incoming.isEmpty) null else incoming
            }
            val result = current.copy()
            val c = Canvas(result.mask)
            when (mode) {
                SelectionMode.ADD -> {
                    c.drawBitmap(incoming.mask, 0f, 0f, null)
                    result.bounds.union(incoming.bounds)
                }
                SelectionMode.SUBTRACT -> {
                    val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
                    c.drawBitmap(incoming.mask, 0f, 0f, p)
                }
                SelectionMode.REPLACE -> Unit
            }
            // The edge follows when both shapes are known; otherwise only the tint shows the area.
            val a = current.outline
            val b = incoming.outline
            result.outline = if (a != null && b != null) {
                Path().apply { op(a, b, if (mode == SelectionMode.SUBTRACT) Path.Op.DIFFERENCE else Path.Op.UNION) }
            } else null
            return if (result.isEmpty) null else result
        }

        fun invert(current: Selection?, w: Int, h: Int): Selection? {
            if (current == null) return all(w, h)
            val m = emptyMask(w, h)
            val c = Canvas(m)
            c.drawColor(Color.BLACK)
            val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            c.drawBitmap(current.mask, 0f, 0f, p)
            return Selection(m, Rect(0, 0, w, h)).also { it.outline = current.outline?.let { o -> Path(o) } }
        }
    }
}
