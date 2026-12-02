package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max

/** Result of a flood: which pixels were reached, and their bounding box. */
class FloodRegion(val width: Int, val height: Int, val filled: BooleanArray, val bounds: Rect)

object FloodFill {

    /**
     * Scanline flood fill from (sx, sy) over [source].
     * @param tolerance 0..255, maximum per-channel difference from the start color.
     * @param expand grows the region by this many pixels to cover anti-aliased edges.
     * @param limit when not null, the region is clipped to this selection.
     */
    fun region(
        source: Bitmap,
        sx: Int,
        sy: Int,
        tolerance: Int,
        expand: Int,
        limit: Selection?,
    ): FloodRegion? {
        val w = source.width
        val h = source.height
        if (sx !in 0 until w || sy !in 0 until h) return null
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val allowed: BooleanArray? = limit?.let { sel ->
            val m = IntArray(w * h)
            sel.mask.getPixels(m, 0, w, 0, 0, w, h)
            BooleanArray(w * h) { Color.alpha(m[it]) > 127 }
        }
        if (allowed != null && !allowed[sy * w + sx]) return null

        val target = px[sy * w + sx]
        val filled = BooleanArray(w * h)
        var minX = sx; var maxX = sx; var minY = sy; var maxY = sy

        fun ok(i: Int): Boolean =
            !filled[i] && (allowed == null || allowed[i]) && similar(px[i], target, tolerance)

        val stack = IntStack()
        stack.push(sy * w + sx)
        while (stack.isNotEmpty()) {
            val idx = stack.pop()
            if (!ok(idx)) continue
            val y = idx / w
            val row = y * w
            var x1 = idx - row
            var x2 = x1
            while (x1 > 0 && ok(row + x1 - 1)) x1--
            while (x2 < w - 1 && ok(row + x2 + 1)) x2++
            var upOpen = false
            var downOpen = false
            for (x in x1..x2) {
                filled[row + x] = true
                if (y > 0) {
                    val up = row - w + x
                    if (ok(up)) { if (!upOpen) { stack.push(up); upOpen = true } } else upOpen = false
                }
                if (y < h - 1) {
                    val dn = row + w + x
                    if (ok(dn)) { if (!downOpen) { stack.push(dn); downOpen = true } } else downOpen = false
                }
            }
            if (x1 < minX) minX = x1
            if (x2 > maxX) maxX = x2
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }

        val bounds = Rect(minX, minY, maxX + 1, maxY + 1)
        repeat(expand.coerceIn(0, 4)) { dilate(filled, w, h, bounds, allowed) }
        return FloodRegion(w, h, filled, bounds)
    }

    private fun similar(a: Int, b: Int, tol: Int): Boolean {
        if (a == b) return true
        val aa = Color.alpha(a); val ba = Color.alpha(b)
        // Fully transparent pixels match each other whatever their stored RGB.
        if (aa == 0 && ba == 0) return true
        val d = max(
            max(abs(aa - ba), abs(Color.red(a) - Color.red(b))),
            max(abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))),
        )
        return d <= tol
    }

    private fun dilate(f: BooleanArray, w: Int, h: Int, bounds: Rect, allowed: BooleanArray?) {
        val l = max(0, bounds.left - 1)
        val t = max(0, bounds.top - 1)
        val r = minOf(w, bounds.right + 1)
        val b = minOf(h, bounds.bottom + 1)
        val add = ArrayList<Int>()
        for (y in t until b) for (x in l until r) {
            val i = y * w + x
            if (f[i]) continue
            if (allowed != null && !allowed[i]) continue
            if ((x > 0 && f[i - 1]) || (x < w - 1 && f[i + 1]) || (y > 0 && f[i - w]) || (y < h - 1 && f[i + w])) add.add(i)
        }
        for (i in add) f[i] = true
        bounds.set(l, t, r, b)
    }

    /** Opaque-pixel bounding box of a bitmap, or null when it is empty. */
    fun contentBounds(bmp: Bitmap): Rect? {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) != 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (maxX < 0) null else Rect(minX, minY, maxX + 1, maxY + 1)
    }
}

private class IntStack {
    private var data = IntArray(1024)
    private var size = 0
    fun push(v: Int) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
    }
    fun pop(): Int = data[--size]
    fun isNotEmpty() = size > 0
}
