package app.plume.draw.ui.editor

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.plume.draw.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private fun hueColor(h: Float) = android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f))

/** Saturation (x) and brightness (y) for the current hue. The sliders below are the accessible equivalent. */
@Composable
fun SaturationValueSquare(hue: Float, sat: Float, value: Float, onChange: (Float, Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val hc = Color(hueColor(hue))
    val description = stringResource(R.string.color_square_desc)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.6f)
            .clip(RoundedCornerShape(14.dp))
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun emit(o: Offset) = change(
                        (o.x / size.width).coerceIn(0f, 1f),
                        (1f - o.y / size.height).coerceIn(0f, 1f),
                    )
                    emit(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val p = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!p.pressed) break
                        emit(p.position)
                        p.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hc)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val o = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.White, 11.dp.toPx(), o, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.6f), 12.5.dp.toPx(), o, style = Stroke(1.dp.toPx()))
        }
    }
}

/** Geometry shared by drawing and touch handling of the hue ring + triangle picker. */
private class TriangleGeometry(size: Size, ringWidthPx: Float, gapPx: Float) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outer = min(size.width, size.height) / 2f - 2f
    val ringWidth = ringWidthPx
    val inner = outer - ringWidth
    private val tr = inner - gapPx

    // Hue at the top, white at bottom-left, black at bottom-right.
    val hue = vertex(-90f)
    val white = vertex(150f)
    val black = vertex(30f)

    private fun vertex(deg: Float): Offset {
        val a = deg * PI.toFloat() / 180f
        return Offset(cx + cos(a) * tr, cy + sin(a) * tr)
    }

    fun pointFor(s: Float, v: Float): Offset {
        val wh = s * v
        val ww = v * (1f - s)
        val wb = 1f - v
        return Offset(hue.x * wh + white.x * ww + black.x * wb, hue.y * wh + white.y * ww + black.y * wb)
    }

    /** Saturation and brightness of a point, clamped into the triangle. */
    fun satValAt(p: Offset): Pair<Float, Float> {
        val v0 = white - hue
        val v1 = black - hue
        val v2 = p - hue
        val d00 = v0.x * v0.x + v0.y * v0.y
        val d01 = v0.x * v1.x + v0.y * v1.y
        val d11 = v1.x * v1.x + v1.y * v1.y
        val d20 = v2.x * v0.x + v2.y * v0.y
        val d21 = v2.x * v1.x + v2.y * v1.y
        val den = d00 * d11 - d01 * d01
        var ww = (d11 * d20 - d01 * d21) / den
        var wb = (d00 * d21 - d01 * d20) / den
        var wh = 1f - ww - wb
        wh = wh.coerceAtLeast(0f); ww = ww.coerceAtLeast(0f); wb = wb.coerceAtLeast(0f)
        val sum = (wh + ww + wb).coerceAtLeast(1e-6f)
        wh /= sum; ww /= sum
        val v = (wh + ww).coerceIn(0f, 1f)
        val s = if (v > 0f) (wh / v).coerceIn(0f, 1f) else 0f
        return s to v
    }

    fun hueAt(p: Offset): Float {
        val deg = Math.toDegrees(atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())).toFloat()
        return (deg + 360f) % 360f
    }

    fun onRing(p: Offset): Boolean = hypot(p.x - cx, p.y - cy) >= inner - 4f
}

/**
 * Hue ring with a saturation/brightness triangle inside. Drag on the ring to change hue,
 * inside the triangle to change saturation and brightness.
 */
@Composable
fun HueTriangle(
    hue: Float,
    sat: Float,
    value: Float,
    onHue: (Float) -> Unit,
    onSatVal: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hueChange by rememberUpdatedState(onHue)
    val svChange by rememberUpdatedState(onSatVal)
    val description = stringResource(R.string.color_triangle_desc)
    val triPaint = androidx.compose.runtime.remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }

    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    val ring = 26.dp.toPx()
                    val gap = 8.dp.toPx()
                    awaitEachGesture {
                        val g = TriangleGeometry(Size(size.width.toFloat(), size.height.toFloat()), ring, gap)
                        val down = awaitFirstDown()
                        val ringDrag = g.onRing(down.position)
                        fun emit(p: Offset) {
                            if (ringDrag) hueChange(g.hueAt(p)) else {
                                val (s, v) = g.satValAt(p)
                                svChange(s, v)
                            }
                        }
                        emit(down.position)
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val p = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!p.pressed) break
                            emit(p.position)
                            p.consume()
                        }
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val g = TriangleGeometry(size, 26.dp.toPx(), 8.dp.toPx())
                val c = Offset(g.cx, g.cy)
                // Hue ring
                val hues = (0..6).map { Color(hueColor(it * 60f % 360f)) }
                drawCircle(Brush.sweepGradient(hues, c), radius = g.outer - g.ringWidth / 2f, center = c, style = Stroke(g.ringWidth))
                // Triangle: each corner gets its color and Android blends between them.
                drawIntoCanvas { canvas ->
                    val verts = floatArrayOf(g.hue.x, g.hue.y, g.white.x, g.white.y, g.black.x, g.black.y)
                    val colors = intArrayOf(hueColor(hue), android.graphics.Color.WHITE, android.graphics.Color.BLACK)
                    canvas.nativeCanvas.drawVertices(
                        AndroidCanvas.VertexMode.TRIANGLES, verts.size, verts, 0, null, 0,
                        colors, 0, null, 0, 0, triPaint,
                    )
                }
                // Hue marker
                val a = hue * PI.toFloat() / 180f
                val rm = g.outer - g.ringWidth / 2f
                val hm = Offset(g.cx + cos(a) * rm, g.cy + sin(a) * rm)
                drawCircle(Color.White, g.ringWidth / 2f - 1f, hm, style = Stroke(3.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.5f), g.ringWidth / 2f + 1f, hm, style = Stroke(1.dp.toPx()))
                // Saturation/brightness marker
                val p = g.pointFor(sat, value)
                drawCircle(Color.White, 9.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.6f), 10.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
            }
        }
    }
}
