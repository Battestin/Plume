package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import app.plume.draw.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class InputPoint(val x: Float, val y: Float, val pressure: Float)

enum class SymmetryMode(val labelRes: Int) {
    OFF(R.string.off), LEFT_RIGHT(R.string.sym_left_right), TOP_BOTTOM(R.string.sym_top_bottom),
    FOUR_WAY(R.string.sym_four_way), RADIAL(R.string.sym_radial)
}

enum class RulerMode(val labelRes: Int) {
    OFF(R.string.off), LINE(R.string.ruler_line), PARALLEL(R.string.ruler_parallel), PERSPECTIVE(R.string.ruler_perspective)
}

/**
 * Turns pointer samples into brush dabs on a stroke buffer.
 * The buffer is composited onto the layer only when the stroke ends,
 * so a stroke never darkens past the brush opacity.
 */
class StrokeRenderer(private val buffer: Bitmap) {
    private val canvas = Canvas(buffer)

    var brush: Brush = BrushLibrary.defaults.first()
    var size: Float = brush.size
    var color: Int = 0xFF000000.toInt()

    var symmetry: SymmetryMode = SymmetryMode.OFF
    var radialCount: Int = 6
    var centerX: Float = buffer.width / 2f
    var centerY: Float = buffer.height / 2f

    var ruler: RulerMode = RulerMode.OFF
    var rulerAngleDeg: Float = 0f
    var snapLineAngle: Boolean = false

    /**
     * Vanishing points for the perspective ruler. A stroke follows the line toward the
     * point (or the vertical) that best matches the direction it starts moving in.
     */
    var perspectivePoints: List<android.graphics.PointF> = emptyList()
    private var perspectiveAngle: Float? = null

    /** 0 = off, 10 = strongest smoothing. */
    var stabilizer: Int = 0

    /** Everything this stroke has touched so far. */
    val bounds = Rect()
    /** What the last call touched. Reused between calls. */
    private val dirty = Rect()
    private val lineBounds = Rect()

    private var start = InputPoint(0f, 0f, 1f)
    private var last = InputPoint(0f, 0f, 1f)
    private var lastRaw = InputPoint(0f, 0f, 1f)
    private var smoothX = 0f
    private var smoothY = 0f
    private var smoothP = 1f
    private var nextDab = 0f

    private val dabPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pixelPaint = Paint()
    private val dst = RectF()
    private val positions = FloatArray(64)
    private val rnd = Random(7)
    private var filterColor = 0
    private var filter: PorterDuffColorFilter? = null

    fun begin(p: InputPoint): Rect {
        bounds.setEmpty()
        dirty.setEmpty()
        lineBounds.setEmpty()
        start = p
        last = p
        lastRaw = p
        smoothX = p.x; smoothY = p.y; smoothP = p.pressure
        perspectiveAngle = null
        prepareFilter()
        if (ruler == RulerMode.LINE) {
            renderLine(p)
        } else {
            dab(p.x, p.y, p.pressure)
            nextDab = spacingAt(p.pressure)
        }
        return dirty
    }

    fun move(raw: InputPoint): Rect {
        dirty.setEmpty()
        lastRaw = raw
        when (ruler) {
            RulerMode.LINE -> {
                renderLine(raw)
                return dirty
            }
            RulerMode.PARALLEL -> {
                val target = projectParallel(raw)
                val s = stabilize(target)
                segment(last, s)
                last = s
            }
            RulerMode.PERSPECTIVE -> {
                if (perspectiveAngle == null) {
                    if (hypot(raw.x - start.x, raw.y - start.y) < 10f) return dirty
                    perspectiveAngle = choosePerspectiveAngle(raw)
                }
                val target = projectAlong(raw, perspectiveAngle ?: 0f)
                val s = stabilize(target)
                segment(last, s)
                last = s
            }
            RulerMode.OFF -> {
                val s = stabilize(raw)
                segment(last, s)
                last = s
            }
        }
        return dirty
    }

    /** Catches the stabilized point up with the pen so the stroke ends where the pen lifted. */
    fun end(): Rect {
        dirty.setEmpty()
        if (ruler == RulerMode.OFF && stabilizer > 0) {
            segment(last, lastRaw)
        } else if (ruler == RulerMode.PARALLEL && stabilizer > 0) {
            segment(last, projectParallel(lastRaw))
        } else if (ruler == RulerMode.PERSPECTIVE && stabilizer > 0) {
            perspectiveAngle?.let { segment(last, projectAlong(lastRaw, it)) }
        }
        return dirty
    }

    fun clear(rect: Rect) {
        canvas.save()
        canvas.clipRect(rect)
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        canvas.restore()
    }

    // --- internals ---

    private fun prepareFilter() {
        if (filter == null || filterColor != color) {
            filterColor = color
            filter = PorterDuffColorFilter(color or 0xFF000000.toInt(), PorterDuff.Mode.SRC_IN)
        }
        dabPaint.colorFilter = filter
        pixelPaint.color = color or 0xFF000000.toInt()
    }

    private fun stabilize(p: InputPoint): InputPoint {
        if (stabilizer <= 0) return p
        val k = 1f / (1f + stabilizer * 0.6f)
        smoothX += (p.x - smoothX) * k
        smoothY += (p.y - smoothY) * k
        smoothP += (p.pressure - smoothP) * k
        return InputPoint(smoothX, smoothY, smoothP)
    }

    private fun choosePerspectiveAngle(p: InputPoint): Float {
        val moved = atan2(p.y - start.y, p.x - start.x) * 180f / PI.toFloat()
        val candidates = perspectivePoints.map { vp -> atan2(vp.y - start.y, vp.x - start.x) * 180f / PI.toFloat() } +
            listOf(90f, 0f)
        fun diff(a: Float, b: Float): Float {
            var d = ((a - b) % 180f + 180f) % 180f
            if (d > 90f) d = 180f - d
            return d
        }
        return candidates.minByOrNull { diff(it, moved) } ?: moved
    }

    private fun projectAlong(p: InputPoint, deg: Float): InputPoint {
        val a = deg * PI.toFloat() / 180f
        val dx = cos(a)
        val dy = sin(a)
        val t = (p.x - start.x) * dx + (p.y - start.y) * dy
        return InputPoint(start.x + dx * t, start.y + dy * t, p.pressure)
    }

    private fun projectParallel(p: InputPoint): InputPoint {
        val a = rulerAngleDeg * PI.toFloat() / 180f
        val dx = cos(a)
        val dy = sin(a)
        val t = (p.x - start.x) * dx + (p.y - start.y) * dy
        return InputPoint(start.x + dx * t, start.y + dy * t, p.pressure)
    }

    private fun renderLine(to: InputPoint) {
        if (!lineBounds.isEmpty) {
            clear(lineBounds)
            dirty.union(lineBounds)
            lineBounds.setEmpty()
        }
        var end = to
        if (snapLineAngle) {
            val len = hypot(to.x - start.x, to.y - start.y)
            val step = PI.toFloat() / 12f // 15 degrees
            val ang = (atan2(to.y - start.y, to.x - start.x) / step).roundToInt() * step
            end = InputPoint(start.x + cos(ang) * len, start.y + sin(ang) * len, to.pressure)
        }
        val before = Rect(dirty)
        dirty.setEmpty()
        dab(start.x, start.y, start.pressure)
        nextDab = spacingAt(start.pressure)
        segment(start, end)
        lineBounds.set(dirty)
        dirty.union(before)
    }

    private fun sizeAt(pressure: Float): Float {
        val s = if (brush.pressureSize) size * (brush.minSizeRatio + (1f - brush.minSizeRatio) * pressure) else size
        return s.coerceAtLeast(0.5f)
    }

    private fun alphaAt(pressure: Float): Float {
        val a = if (brush.pressureOpacity) brush.flow * (0.15f + 0.85f * pressure) else brush.flow
        return a.coerceIn(0f, 1f)
    }

    private fun spacingAt(pressure: Float): Float =
        max(0.5f, sizeAt(pressure) * brush.spacing)

    private fun segment(a: InputPoint, b: InputPoint) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dist = hypot(dx, dy)
        if (dist <= 0f) return
        var d = nextDab
        while (d <= dist) {
            val t = d / dist
            val pr = a.pressure + (b.pressure - a.pressure) * t
            dab(a.x + dx * t, a.y + dy * t, pr)
            d += spacingAt(pr)
        }
        nextDab = d - dist
    }

    private fun dab(x0: Float, y0: Float, pressure: Float) {
        val s = sizeAt(pressure)
        var x = x0
        var y = y0
        if (brush.scatter > 0f) {
            val j = s * brush.scatter * 4f
            x += (rnd.nextFloat() - 0.5f) * j
            y += (rnd.nextFloat() - 0.5f) * j
        }
        val n = symmetricPositions(x, y)
        val alpha = (alphaAt(pressure) * 255f).roundToInt().coerceIn(1, 255)
        for (i in 0 until n) {
            drawDab(positions[i * 2], positions[i * 2 + 1], s, alpha)
        }
    }

    private fun drawDab(x: Float, y: Float, s: Float, alpha: Int) {
        if (!brush.antialias) {
            val side = max(1, s.roundToInt())
            val left = floor(x - side / 2f + 0.5f).toInt()
            val top = floor(y - side / 2f + 0.5f).toInt()
            pixelPaint.alpha = alpha
            canvas.drawRect(left.toFloat(), top.toFloat(), (left + side).toFloat(), (top + side).toFloat(), pixelPaint)
            dirty.union(left - 1, top - 1, left + side + 1, top + side + 1)
            bounds.union(left - 1, top - 1, left + side + 1, top + side + 1)
            return
        }
        val r = s / 2f
        dst.set(x - r, y - r, x + r, y + r)
        dabPaint.alpha = alpha
        val stamp = StampCache.stampFor(brush)
        if (brush.tip == BrushTip.GRAIN) {
            canvas.save()
            canvas.rotate(rnd.nextFloat() * 360f, x, y)
            canvas.drawBitmap(stamp, null, dst, dabPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(stamp, null, dst, dabPaint)
        }
        val pad = r * 0.42f + 2f // covers rotated square corners
        val l = floor(x - r - pad).toInt()
        val t = floor(y - r - pad).toInt()
        val rr = (x + r + pad).toInt() + 1
        val b = (y + r + pad).toInt() + 1
        dirty.union(l, t, rr, b)
        bounds.union(l, t, rr, b)
    }

    /** Fills [positions] with the mirrored copies of (x, y) and returns how many there are. */
    private fun symmetricPositions(x: Float, y: Float): Int {
        val cx = centerX
        val cy = centerY
        fun put(i: Int, px: Float, py: Float) { positions[i * 2] = px; positions[i * 2 + 1] = py }
        return when (symmetry) {
            SymmetryMode.OFF -> { put(0, x, y); 1 }
            SymmetryMode.LEFT_RIGHT -> { put(0, x, y); put(1, 2 * cx - x, y); 2 }
            SymmetryMode.TOP_BOTTOM -> { put(0, x, y); put(1, x, 2 * cy - y); 2 }
            SymmetryMode.FOUR_WAY -> {
                put(0, x, y); put(1, 2 * cx - x, y); put(2, x, 2 * cy - y); put(3, 2 * cx - x, 2 * cy - y); 4
            }
            SymmetryMode.RADIAL -> {
                val n = radialCount.coerceIn(2, 32)
                val dx = x - cx
                val dy = y - cy
                for (k in 0 until n) {
                    val a = (2.0 * PI * k / n).toFloat()
                    val c = cos(a)
                    val s = sin(a)
                    put(k, cx + dx * c - dy * s, cy + dx * s + dy * c)
                }
                n
            }
        }
    }
}
