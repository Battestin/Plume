package app.plume.draw.ui.atelier

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The two cats who live in the garden. */
enum class GardenCat { HARU, INDI, NONE }

/**
 * Where everything sits in the garden behind the French doors, for one screen size.
 * Sizes are in "u", a unit that keeps both cats on screen in any orientation.
 */
class GardenLayout(val w: Float, val h: Float) {
    val portrait = h > w
    val u = min(h * 1.2f, w * 0.95f)
    val horizon = h * (if (portrait) 0.50f else 0.46f)
    val groundY = h * (if (portrait) 0.74f else 0.80f)
    val indi = Offset(w / 2f - 0.2f * u, groundY)
    val haru = Offset(w / 2f + 0.2f * u, groundY + u * 0.01f)

    /** Each cat's outline, roughly, for taps and the name tags. */
    val indiArea = Rect(indi.x - 0.25f * u, indi.y - 0.29f * u, indi.x + 0.17f * u, indi.y + 0.01f * u)
    val haruArea = Rect(haru.x - 0.21f * u, haru.y - 0.23f * u, haru.x + 0.27f * u, haru.y + 0.01f * u)

    fun hit(o: Offset): GardenCat = when {
        indiArea.contains(o) -> GardenCat.INDI
        haruArea.contains(o) -> GardenCat.HARU
        else -> GardenCat.NONE
    }
}

/** At night everything outside takes on the cool, darker tone of moonlight. */
private fun moonlit(c: Color, night: Boolean) =
    if (!night) c else Color(c.red * 0.6f, c.green * 0.62f, c.blue * 0.7f, c.alpha)

private fun tri(a: Offset, b: Offset, c: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    close()
}

private fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    lineTo(d.x, d.y)
    close()
}

/** [p] turned by [deg] degrees (clockwise on screen) around [pivot]. */
private fun turn(p: Offset, deg: Float, pivot: Offset): Offset {
    val a = deg * PI.toFloat() / 180f
    val ca = cos(a)
    val sa = sin(a)
    val dx = p.x - pivot.x
    val dy = p.y - pivot.y
    return Offset(pivot.x + dx * ca - dy * sa, pivot.y + dx * sa + dy * ca)
}

private fun DrawScope.oval(col: Color, c: Offset, rx: Float, ry: Float, deg: Float = 0f) {
    if (deg == 0f) {
        drawOval(col, Offset(c.x - rx, c.y - ry), Size(rx * 2f, ry * 2f))
    } else {
        withTransform({ rotate(deg, c) }) { drawOval(col, Offset(c.x - rx, c.y - ry), Size(rx * 2f, ry * 2f)) }
    }
}

/** A leg or a stripe: a round-capped stroke, optionally with a fluffy outline. */
private fun DrawScope.limb(col: Color, a: Offset, b: Offset, w: Float, fluff: Color? = null) {
    drawLine(col, a, b, w, StrokeCap.Round)
    if (fluff != null) {
        for (f in floatArrayOf(0.25f, 0.5f, 0.75f)) {
            drawCircle(fluff, w * 0.58f, Offset(a.x + (b.x - a.x) * f + w * 0.12f, a.y + (b.y - a.y) * f))
        }
    }
}

/** A tapering tail along a curve, with darker rings across it. */
private fun DrawScope.tail(col: Color, ring: Color, p0: Offset, c1: Offset, c2: Offset, p1: Offset, w: Float, tufts: Boolean) {
    val n = 24
    val pts = List(n + 1) { i ->
        val t = i / n.toFloat()
        val mt = 1f - t
        p0 * (mt * mt * mt) + c1 * (3f * mt * mt * t) + c2 * (3f * mt * t * t) + p1 * (t * t * t)
    }
    for (i in 0 until n) {
        val ww = w * (1f - 0.35f * i / n)
        drawLine(col, pts[i], pts[i + 1], ww, StrokeCap.Round)
        if (tufts && i % 3 == 0) drawCircle(col, ww * 0.62f, pts[i])
    }
    var i = 3
    while (i < n) {
        val d = pts[i + 1] - pts[i]
        val len = d.getDistance().takeIf { it > 0f } ?: 1f
        val nrm = Offset(-d.y / len, d.x / len)
        val half = w * (1f - 0.35f * i / n) * 0.42f
        drawLine(ring, pts[i] - nrm * half, pts[i] + nrm * half, w * 0.22f, StrokeCap.Round)
        i += 4
    }
}

/** A triangular ear with a pink inside. */
private fun DrawScope.ear(fur: Color, inside: Color, a: Offset, b: Offset, c: Offset, innerScale: Float, lift: Float) {
    drawPath(tri(a, b, c), fur)
    val m = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f)
    fun inner(p: Offset) = Offset(m.x + (p.x - m.x) * innerScale, m.y + (p.y - m.y) * innerScale + lift)
    drawPath(tri(inner(a), inner(b), inner(c)), inside)
}

private fun DrawScope.eye(iris: Color, lid: Color, c: Offset, rx: Float, ry: Float, pupilShift: Offset, closed: Boolean) {
    if (closed) {
        drawLine(lid, Offset(c.x - rx, c.y), Offset(c.x + rx, c.y), ry * 0.45f, StrokeCap.Round)
        return
    }
    oval(iris, c, rx, ry)
    oval(Color(0xFF1C1915), c + pupilShift, rx * 0.58f, ry * 0.88f)
    drawCircle(Color.White, rx * 0.23f, Offset(c.x + rx * 0.3f, c.y - ry * 0.35f))
}

/** A short blink now and then, at a different moment for each cat. */
private fun blinking(t: Float, phase: Float) = ((t + phase) % 4.3f) < 0.14f

/**
 * Indi Maria: a brown tabby with a white chest, blaze, muzzle and paws and a white spot on
 * her hip, crouched low and ready to pounce, the tip of her tail curling.
 */
private fun DrawScope.drawIndi(c: Offset, u: Float, t: Float, night: Boolean) {
    fun k(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    val base = moonlit(Color(0xFF7E6E5C), night)
    val dark = moonlit(Color(0xFF3E342B), night)
    val white = moonlit(Color(0xFFF4F0E9), night)
    val pink = moonlit(Color(0xFFDE958C), night)
    val iris = if (night) Color(0xFFCFE08A) else Color(0xFFB4C76E)
    val wig = sin(t * 9f) * 0.004f // the little wiggle before a pounce
    val sway = sin(t * 2.2f) * 0.03f
    softShadow(k(0f, 0f), 0.17f * u, 0.02f * u, 0.3f)
    tail(base, dark, k(-0.11f + wig, -0.08f), k(-0.19f, -0.10f), k(-0.22f, -0.20f + sway), k(-0.16f + sway, -0.27f), 0.024f * u, false)
    oval(moonlit(Color(0xFF5E5244), night), k(-0.06f, -0.022f), 0.035f * u, 0.018f * u)
    drawCircle(base, 0.056f * u, k(-0.085f + wig, -0.066f))
    oval(base, k(-0.015f, -0.058f), 0.088f * u, 0.042f * u, 14f)
    for (i in 0 until 7) {
        val x = -0.12f + i * 0.026f
        limb(dark, k(x + wig * (1f - i / 7f), -0.115f + i * 0.006f), k(x + 0.012f, -0.075f + i * 0.006f), 0.008f * u)
    }
    // White belly, flank and haunch: the tabby coat is only on her back, head and tail.
    oval(white, k(-0.02f, -0.034f), 0.085f * u, 0.026f * u, 10f)
    oval(white, k(-0.075f + wig, -0.045f), 0.042f * u, 0.026f * u, -5f)
    oval(white, k(-0.03f, -0.058f), 0.05f * u, 0.022f * u, 12f)
    oval(white, k(-0.092f + wig, -0.092f), 0.019f * u, 0.012f * u, -10f) // the spot on her hip
    oval(white, k(0.035f, -0.036f), 0.042f * u, 0.03f * u, 10f) // chest
    limb(moonlit(Color(0xFFDCD6CC), night), k(0.035f, -0.035f), k(0.085f, -0.006f), 0.02f * u)
    limb(white, k(0.045f, -0.032f), k(0.105f, -0.008f), 0.022f * u)
    oval(white, k(0.112f, -0.007f), 0.016f * u, 0.009f * u)
    // Head, turned toward Haru.
    ear(base, pink, k(0.074f, -0.094f), k(0.078f, -0.140f), k(0.103f, -0.108f), 0.55f, 0.004f * u)
    ear(base, pink, k(0.110f, -0.110f), k(0.134f, -0.142f), k(0.139f, -0.096f), 0.55f, 0.004f * u)
    drawCircle(base, 0.045f * u, k(0.105f, -0.072f))
    for (i in 0 until 3) limb(dark, k(0.088f + i * 0.009f, -0.112f), k(0.091f + i * 0.008f, -0.094f), 0.005f * u)
    drawPath(quad(k(0.104f, -0.112f), k(0.112f, -0.112f), k(0.128f, -0.06f), k(0.094f, -0.06f)), white) // blaze
    drawCircle(white, 0.016f * u, k(0.103f, -0.052f))
    drawCircle(white, 0.016f * u, k(0.121f, -0.052f))
    drawCircle(white, 0.013f * u, k(0.112f, -0.042f))
    val closed = blinking(t, 0f)
    for (ex in floatArrayOf(0.094f, 0.124f)) {
        eye(iris, dark, k(ex, -0.077f), 0.0095f * u, 0.0085f * u, Offset(0.001f * u, 0f), closed)
    }
    drawPath(tri(k(0.106f, -0.064f), k(0.118f, -0.064f), k(0.112f, -0.057f)), pink)
    whiskers(k(0.112f, -0.052f), u, 0.05f, 0.8f)
}

/**
 * Haru: a fluffy orange longhair with a cream chin and belly, rolling on his back and
 * batting a paw at whatever flutters past.
 */
private fun DrawScope.drawHaru(c: Offset, u: Float, t: Float, night: Boolean) {
    fun k(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
    val base = moonlit(Color(0xFFE5A25E), night)
    val dark = moonlit(Color(0xFFC27B3B), night)
    val cream = moonlit(Color(0xFFF8E7CD), night)
    val pink = moonlit(Color(0xFFE9A6A0), night)
    val iris = if (night) Color(0xFFE0D878) else Color(0xFFC9C063)
    val sway = sin(t * 1.7f) * 0.025f
    softShadow(k(0.02f, 0f), 0.21f * u, 0.022f * u, 0.3f)
    tail(base, dark, k(0.11f, -0.035f), k(0.18f, -0.015f), k(0.24f, -0.04f + sway), k(0.25f + sway, -0.10f), 0.036f * u, true)
    // Far hind leg, up in the air.
    limb(dark, k(0.075f, -0.07f), k(0.14f, -0.15f), 0.036f * u, dark)
    oval(cream, k(0.145f, -0.158f), 0.02f * u, 0.015f * u, -40f)
    // Body on its back, with a fluffy edge.
    oval(base, k(0f, -0.055f), 0.12f * u, 0.055f * u)
    for (i in 0 until 14) {
        val a = PI.toFloat() * (0.05f + 0.9f * i / 13f)
        drawCircle(base, 0.014f * u, k(cos(a) * 0.115f, -0.055f + sin(a) * 0.05f))
    }
    for (i in 0 until 6) {
        val x = -0.07f + i * 0.03f
        limb(dark, k(x, -0.03f), k(x + 0.01f, -0.006f), 0.009f * u)
    }
    oval(cream, k(0.005f, -0.088f), 0.088f * u, 0.03f * u)
    for (i in 0 until 9) drawCircle(cream, 0.012f * u, k(-0.075f + i * 0.019f, -0.104f + (i % 2) * 0.004f))
    // Near hind leg, bent up.
    limb(base, k(0.06f, -0.075f), k(0.11f, -0.13f), 0.042f * u, base)
    limb(base, k(0.11f, -0.13f), k(0.085f, -0.19f), 0.034f * u, base)
    oval(cream, k(0.083f, -0.198f), 0.021f * u, 0.016f * u, -10f)
    drawCircle(pink, 0.006f * u, k(0.083f, -0.205f))
    // A front leg resting on his chest.
    limb(base, k(-0.06f, -0.09f), k(-0.03f, -0.13f), 0.026f * u)
    limb(base, k(-0.03f, -0.13f), k(-0.005f, -0.115f), 0.022f * u)
    drawCircle(cream, 0.012f * u, k(-0.003f, -0.114f))
    // The other one batting at the butterfly.
    val bat = sin(t * 3f) * 14f
    val shoulder = k(-0.085f, -0.085f)
    val tip = turn(k(-0.06f, -0.215f), bat, shoulder)
    limb(base, shoulder, tip, 0.034f * u, base)
    for (j in 0 until 3) {
        limb(
            dark,
            turn(k(-0.075f + 0.005f * j, -0.12f - 0.03f * j), bat, shoulder),
            turn(k(-0.062f + 0.005f * j, -0.122f - 0.03f * j), bat, shoulder),
            0.007f * u,
        )
    }
    drawCircle(cream, 0.021f * u, tip)
    drawCircle(pink, 0.008f * u, tip)
    // Head with a full ruff, looking at Indi.
    val hc = k(-0.135f, -0.075f)
    for (i in 0 until 11) {
        val a = PI.toFloat() * (0.25f + 1.3f * i / 10f)
        drawCircle(if (i > 5) cream else base, 0.016f * u, Offset(hc.x + cos(a) * 0.05f * u, hc.y + sin(a) * 0.046f * u))
    }
    ear(base, pink, k(-0.178f, -0.088f), k(-0.196f, -0.136f), k(-0.156f, -0.115f), 0.5f, 0.004f * u)
    ear(base, pink, k(-0.142f, -0.118f), k(-0.130f, -0.165f), k(-0.108f, -0.112f), 0.5f, 0.004f * u)
    drawCircle(base, 0.05f * u, hc)
    for (i in 0 until 3) limb(dark, k(-0.15f + i * 0.01f, -0.118f), k(-0.147f + i * 0.009f, -0.1f), 0.005f * u)
    drawCircle(cream, 0.017f * u, k(-0.162f, -0.058f))
    drawCircle(cream, 0.017f * u, k(-0.143f, -0.058f))
    drawCircle(cream, 0.015f * u, k(-0.152f, -0.045f))
    val closed = blinking(t, 2.1f)
    for (ex in floatArrayOf(-0.168f, -0.137f)) {
        eye(iris, dark, k(ex, -0.083f), 0.0105f * u, 0.0085f * u, Offset(-0.0015f * u, -0.002f * u), closed)
    }
    drawPath(tri(k(-0.158f, -0.069f), k(-0.146f, -0.069f), k(-0.152f, -0.062f)), pink)
    whiskers(k(-0.152f, -0.056f), u, 0.055f, 0.85f)
}

private fun DrawScope.whiskers(root: Offset, u: Float, reach: Float, alpha: Float) {
    val col = Color.White.copy(alpha = alpha)
    val sw = max(1f, 0.0018f * u)
    for (s in intArrayOf(-1, 1)) {
        for (j in 0 until 2) {
            drawLine(
                col,
                Offset(root.x + s * 0.012f * u, root.y + j * 0.006f * u),
                Offset(root.x + s * reach * u, root.y + (-0.006f + j * 0.012f) * u),
                sw, StrokeCap.Round,
            )
        }
    }
}

/** What Haru is after: a butterfly by day, a firefly at night, a snowflake in winter. */
private fun DrawScope.drawPlaything(p: AtelierPalette, c: Offset, u: Float, t: Float) {
    when {
        p.night -> {
            val pulse = 0.65f + 0.35f * sin(t * 2.4f)
            val r = 0.03f * u
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE58A).copy(alpha = 0.6f * pulse), Color.Transparent), c, r), r, c)
            drawCircle(Color(0xFFFFE58A), 0.006f * u, c)
        }
        p.season == Season.WINTER -> {
            drawCircle(Color.White.copy(alpha = 0.9f), 0.008f * u, c)
            for (i in 0 until 3) {
                val a = PI.toFloat() * i / 3f + t * 0.5f
                val d = Offset(cos(a), sin(a)) * (0.014f * u)
                drawLine(Color.White.copy(alpha = 0.85f), c - d, c + d, max(1f, 0.0025f * u), StrokeCap.Round)
            }
        }
        else -> {
            val f = abs(sin(t * 14f))
            val open = 0.3f + 0.7f * f
            for (s in intArrayOf(-1, 1)) {
                oval(Color(0xFFF6E7A0), Offset(c.x + s * 0.018f * u * f, c.y - 0.006f * u), 0.02f * u * open, 0.016f * u, s * 20f)
                oval(Color(0xFFF0C86A), Offset(c.x + s * 0.013f * u * f, c.y + 0.01f * u), 0.012f * u * open, 0.01f * u, -s * 20f)
            }
            drawLine(Color(0xFF4A3B2C), Offset(c.x, c.y - 0.008f * u), Offset(c.x, c.y + 0.01f * u), 0.003f * u, StrokeCap.Round)
        }
    }
}

/** The whole garden: sky, hills, a flowering hedge, a tree, the lawn and the two cats. */
fun DrawScope.drawGarden(p: AtelierPalette, L: GardenLayout, t: Float) {
    val w = L.w
    val h = L.h
    val u = L.u
    val horizon = L.horizon
    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyBottom), 0f, horizon), size = Size(w, horizon))
    val rnd = Random(3)
    if (p.night) {
        repeat(80) {
            drawCircle(
                Color.White.copy(alpha = 0.3f + rnd.nextFloat() * 0.6f), u * (0.001f + rnd.nextFloat() * 0.002f),
                Offset(rnd.nextFloat() * w, rnd.nextFloat() * horizon * 0.8f),
            )
        }
    }
    val orb = if (p.night) Offset(w * 0.78f, h * 0.16f) else Offset(w * 0.8f, h * 0.18f)
    drawCircle(Brush.radialGradient(listOf(p.orbGlow, Color.Transparent), orb, u * 0.22f), u * 0.22f, orb)
    drawCircle(p.orb, u * 0.045f, orb)
    // Rolling hills.
    val hills = Path().apply {
        moveTo(0f, horizon)
        for (i in 0 until 6) {
            val x0 = w * i / 6f
            val peak = horizon - h * (if (i % 2 == 0) 0.07f else 0.03f)
            cubicTo(x0 + w / 18f, peak, x0 + w / 9f, peak, x0 + w / 6f, horizon - h * 0.01f)
        }
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hills, p.hillFar)
    drawRect(Brush.verticalGradient(listOf(p.hillNear, p.ground), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
    // A hedge in bloom along the back of the lawn.
    val hedgeY = horizon + h * 0.02f
    for (i in 0 until 14) {
        val x = w * (i + 0.5f) / 14f
        val r = u * (0.05f + 0.01f * (i % 3))
        drawCircle(p.leafDark, r, Offset(x, hedgeY))
        drawCircle(p.leaf.copy(alpha = 0.7f), r * 0.6f, Offset(x - r * 0.3f, hedgeY - r * 0.2f))
        if (p.season == Season.WINTER) {
            drawCircle(Color.White.copy(alpha = 0.85f), r * 0.55f, Offset(x, hedgeY - r * 0.55f))
        } else {
            repeat(4) {
                drawCircle(p.bloom, u * 0.006f, Offset(x + (rnd.nextFloat() - 0.5f) * r * 1.4f, hedgeY + (rnd.nextFloat() - 0.6f) * r))
            }
        }
    }
    drawGardenTree(
        p,
        Offset(w * (if (L.portrait) 0.12f else 0.1f), horizon + h * (if (L.portrait) 0.05f else 0.12f)),
        h * (if (L.portrait) 0.34f else 0.6f),
    )
    // Blades of grass.
    val blade = max(1f, u * 0.002f)
    repeat(90) {
        val x = rnd.nextFloat() * w
        val y = horizon + h * 0.06f + rnd.nextFloat() * (h - horizon)
        drawLine(p.leafDark.copy(alpha = 0.5f), Offset(x, y), Offset(x + u * 0.004f, y - u * 0.014f), blade)
    }
    drawIndi(L.indi, u, t, p.night)
    drawHaru(L.haru, u, t, p.night)
    val bx = w / 2f + sin(t * 0.9f) * u * 0.04f
    val by = L.groundY - u * 0.24f + sin(t * 1.7f) * u * 0.02f
    drawPlaything(p, Offset(bx, by), u, t)
    drawGardenDrift(p, L, t)
}

/** A few fireflies at night, petals or leaves by day, snow in winter. */
private fun DrawScope.drawGardenDrift(p: AtelierPalette, L: GardenLayout, t: Float) {
    if (p.drift == Drift.NONE) return
    val rnd = Random(21)
    val count = when (p.drift) { Drift.SNOW -> 40; Drift.FIREFLIES -> 10; else -> 12 }
    repeat(count) {
        val sx = rnd.nextFloat()
        val sy = rnd.nextFloat()
        val speed = 0.02f + rnd.nextFloat() * 0.03f
        val phase = rnd.nextFloat()
        val size = L.u * (0.004f + rnd.nextFloat() * 0.005f)
        when (p.drift) {
            Drift.FIREFLIES -> {
                val f = Offset(
                    L.w * (sx + 0.03f * sin(t * 0.4f + phase * 9f)),
                    L.horizon + (L.h - L.horizon) * (0.05f + 0.8f * sy) + L.u * 0.02f * cos(t * 0.5f + phase * 7f),
                )
                val pulse = (0.5f + 0.5f * sin(t * 2f + phase * 20f)).coerceIn(0f, 1f)
                drawCircle(Brush.radialGradient(listOf(p.driftColor.copy(alpha = 0.5f * pulse), Color.Transparent), f, size * 4f), size * 4f, f)
                drawCircle(p.driftColor.copy(alpha = 0.4f + 0.6f * pulse), size * 0.6f, f)
            }
            Drift.SNOW -> {
                val y = ((t * speed + phase) % 1f) * (L.h + size * 4f) - size * 2f
                drawCircle(p.driftColor.copy(alpha = 0.9f), size * 0.5f, Offset(L.w * (sx + 0.015f * sin(t * 0.8f + phase * 12f)), y))
            }
            else -> {
                val prog = (t * speed + phase) % 1f
                val f = Offset(L.w * (sx + 0.04f * sin(t * 0.8f + phase * 12f)) + L.w * 0.12f * prog, prog * (L.h + size * 4f) - size * 2f)
                val big = if (p.drift == Drift.LEAVES) 1.6f else 1f
                withTransform({ rotate((t * 60f + phase * 360f) % 360f, f) }) {
                    drawOval(p.driftColor, Offset(f.x - size * big, f.y - size * 0.45f * big), Size(size * 2f * big, size * 0.9f * big))
                }
            }
        }
    }
}
