package app.plume.draw.ui.atelier

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The two cats who live in the garden. */
enum class GardenCat { HARU, INDI, NONE }

/**
 * Where everything sits in the garden behind the French doors, for one screen size.
 * Sizes are in "u", a unit that keeps both cats on screen in any orientation.
 * Haru sits on the left, Indi Maria on the right, close enough to touch.
 */
class GardenLayout(val w: Float, val h: Float) {
    val portrait = h > w
    val u = min(h * 1.3f, w * 0.95f)
    val horizon = h * (if (portrait) 0.50f else 0.47f)
    val groundTop = horizon + h * 0.07f
    val groundY = h * (if (portrait) 0.74f else 0.84f)
    val haru = Offset(w / 2f - 0.115f * u, groundY)
    val indi = Offset(w / 2f + 0.115f * u, groundY)

    /** Each cat's outline, roughly, for taps and the name tags. */
    val haruArea = Rect(haru.x - 0.26f * u, haru.y - 0.37f * u, haru.x + 0.1f * u, haru.y + 0.02f * u)
    val indiArea = Rect(indi.x - 0.1f * u, indi.y - 0.37f * u, indi.x + 0.26f * u, indi.y + 0.02f * u)

    fun hit(o: Offset): GardenCat = when {
        haruArea.contains(o) && o.x <= w / 2f -> GardenCat.HARU
        indiArea.contains(o) -> GardenCat.INDI
        haruArea.contains(o) -> GardenCat.HARU
        else -> GardenCat.NONE
    }
}

// ---------- the little story, repeated every PERIOD seconds ----------

private const val PERIOD = 11f

private fun ease(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/** 0 before [a], rises to 1 by [b], holds until [c], back to 0 by [d]. */
private fun window(t: Float, a: Float, b: Float, c: Float, d: Float): Float = when {
    t <= a || t >= d -> 0f
    t < b -> ease((t - a) / (b - a))
    t <= c -> 1f
    else -> 1f - ease((t - c) / (d - c))
}

/** They look at each other; Indi reaches out and pats Haru's cheek; then they lean in and nuzzle. */
private class Pose(t: Float) {
    val s = ((t % PERIOD) + PERIOD) % PERIOD
    val paw = window(s, 1.4f, 2.3f, 4.6f, 5.4f)
    val pat = sin(s * 7f) * 0.5f * window(s, 2.3f, 2.6f, 4.4f, 4.6f)
    val nuzzle = window(s, 5.6f, 6.6f, 9.2f, 10.2f)
    val haruClosed = max(window(s, 2.6f, 2.9f, 4.8f, 5.1f), window(s, 6.2f, 6.5f, 9.4f, 9.7f))
    val indiClosed = max(window(s, 6.3f, 6.6f, 9.3f, 9.6f), if (s % 4.3f < 0.14f) 1f else 0f)
    val rub = sin(s * 2.4f) * nuzzle
}

// ---------- drawing helpers ----------

/** At night the cats take on the cool tone of the moonlight (a little, so they stay clear). */
private fun moonlit(c: Color, night: Boolean) =
    if (!night) c else Color(c.red * 0.8f, c.green * 0.82f, c.blue * 0.92f, c.alpha)

private fun tri(a: Offset, b: Offset, c: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    close()
}

private fun turn(p: Offset, deg: Float, pivot: Offset): Offset {
    val a = deg * PI.toFloat() / 180f
    val ca = cos(a)
    val sa = sin(a)
    val dx = p.x - pivot.x
    val dy = p.y - pivot.y
    return Offset(pivot.x + dx * ca - dy * sa, pivot.y + dx * sa + dy * ca)
}

/**
 * One sitting cat. Points are given in "u" around the spot where it sits; [d] is 1 when it
 * faces right and -1 when it faces left. The upper body leans by [leanDeg] toward the other
 * cat and the head tilts a further [tiltDeg].
 */
private class SittingCat(val s: DrawScope, val base: Offset, val d: Float, val u: Float, leanDeg: Float, tiltDeg: Float) {
    val lean = leanDeg * d
    val tilt = tiltDeg * d
    val hip = raw(0f, -0.04f)
    val neck = turn(raw(0f, -0.19f), lean, hip)

    fun raw(x: Float, y: Float) = Offset(base.x + x * d * u, base.y + y * u)
    fun low(x: Float, y: Float) = raw(x, y)
    fun up(x: Float, y: Float) = turn(raw(x, y), lean, hip)
    fun hd(x: Float, y: Float) = turn(up(x, y - 0.255f), tilt, neck)

    fun oval(col: Color, c: Offset, rx: Float, ry: Float, deg: Float = 0f) {
        val a = deg * d
        val tl = Offset(c.x - rx * u, c.y - ry * u)
        val sz = Size(rx * 2f * u, ry * 2f * u)
        if (a == 0f) s.drawOval(col, tl, sz) else s.withTransform({ rotate(a, c) }) { drawOval(col, tl, sz) }
    }

    /** An oval that turns with the leaning body (or the head). */
    fun upOval(col: Color, c: Offset, rx: Float, ry: Float, deg: Float = 0f) = oval(col, c, rx, ry, deg + lean * d)
    fun headOval(col: Color, c: Offset, rx: Float, ry: Float) = oval(col, c, rx, ry, (lean + tilt) * d)

    fun circ(col: Color, c: Offset, r: Float) = s.drawCircle(col, r * u, c)

    fun limb(col: Color, a: Offset, b: Offset, w: Float, fluff: Color? = null) {
        s.drawLine(col, a, b, w * u, StrokeCap.Round)
        if (fluff != null) {
            for (f in floatArrayOf(0.3f, 0.6f)) s.drawCircle(fluff, w * u * 0.56f, Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f))
        }
    }

    fun tri(col: Color, a: Offset, b: Offset, c: Offset) = s.drawPath(app.plume.draw.ui.atelier.tri(a, b, c), col)

    fun tail(col: Color, ring: Color, tip: Color?, sway: Float, w: Float, ringsEvery: Int) {
        val p0 = low(-0.06f, -0.02f)
        val c1 = low(-0.15f, 0f)
        val c2 = low(-0.23f, -0.005f)
        val p1 = low(-0.25f + sway, -0.05f + abs(sway) * 0.5f)
        val n = 24
        val pts = List(n + 1) { i ->
            val t = i / n.toFloat()
            val mt = 1f - t
            p0 * (mt * mt * mt) + c1 * (3f * mt * mt * t) + c2 * (3f * mt * t * t) + p1 * (t * t * t)
        }
        for (i in 0 until n) {
            val ww = w * u * (1f - 0.3f * i / n)
            s.drawLine(if (tip != null && i > n - 4) tip else col, pts[i], pts[i + 1], ww, StrokeCap.Round)
        }
        var i = 3
        while (i < n) {
            val dx = pts[i + 1].x - pts[i].x
            val dy = pts[i + 1].y - pts[i].y
            val len = hypot(dx, dy).takeIf { it > 0f } ?: 1f
            val nrm = Offset(-dy / len, dx / len)
            val half = w * u * (1f - 0.3f * i / n) * 0.45f
            s.drawLine(ring, pts[i] - nrm * half, pts[i] + nrm * half, w * u * 0.26f, StrokeCap.Round)
            i += ringsEvery
        }
    }

    fun eye(iris: Color, lid: Color, c: Offset, closed: Float) {
        val rx = 0.013f
        val ry = 0.015f
        if (closed > 0.5f) {
            // A content, closed eye: a soft downward curve.
            val p = Path().apply {
                moveTo(c.x - rx * u, c.y)
                cubicTo(c.x - rx * u * 0.4f, c.y + ry * u * 0.8f, c.x + rx * u * 0.4f, c.y + ry * u * 0.8f, c.x + rx * u, c.y)
            }
            s.drawPath(p, lid, style = Stroke(0.0045f * u, cap = StrokeCap.Round))
            return
        }
        val open = max(ry * (1f - closed * 1.6f), 0.003f)
        headOval(iris, c, rx, open)
        headOval(Color(0xFF1C1915), Offset(c.x + 0.002f * d * u, c.y), rx * 0.5f, max(open * 0.85f, 0.002f))
        circ(Color.White, Offset(c.x + 0.004f * u, c.y - 0.005f * u), 0.0035f)
    }

    fun ears(fur: Color, inner: Color) {
        for (sg in floatArrayOf(-1f, 1f)) {
            val a = hd(sg * 0.072f, -0.012f)
            val b = hd(sg * 0.066f, -0.098f)
            val c = hd(sg * 0.018f, -0.058f)
            tri(fur, a, b, c)
            val m = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f + 0.006f * u)
            fun inside(p: Offset) = Offset(m.x + (p.x - m.x) * 0.55f, m.y + (p.y - m.y) * 0.55f)
            tri(inner, inside(a), inside(b), inside(c))
        }
    }

    fun face(iris: Color, lid: Color, pink: Color, closed: Float) {
        val f = 0.008f // features turned a little toward the other cat
        for (ex in floatArrayOf(-0.029f, 0.029f)) eye(iris, lid, hd(ex + f, -0.004f), closed)
        tri(pink, hd(-0.009f + f, 0.014f), hd(0.009f + f, 0.014f), hd(f, 0.024f))
        val a = hd(f, 0.024f)
        val l1 = hd(-0.006f + f, 0.036f)
        val l2 = hd(f - 0.001f, 0.033f)
        val l0 = hd(-0.012f + f, 0.032f)
        val r1 = hd(f + 0.001f, 0.033f)
        val r2 = hd(0.006f + f, 0.036f)
        val r0 = hd(0.012f + f, 0.032f)
        val mouth = Path().apply {
            moveTo(l0.x, l0.y)
            cubicTo(l1.x, l1.y, l2.x, l2.y, a.x, a.y)
            cubicTo(r1.x, r1.y, r2.x, r2.y, r0.x, r0.y)
        }
        s.drawPath(mouth, lid, style = Stroke(0.0028f * u, cap = StrokeCap.Round))
        val wcol = Color.White.copy(alpha = 0.8f)
        val ww = max(1f, 0.0018f * u)
        for (sg in floatArrayOf(-1f, 1f)) {
            for (j in 0 until 3) s.drawLine(wcol, hd(f + sg * 0.03f, 0.022f + j * 0.006f), hd(f + sg * 0.085f, 0.012f + j * 0.014f), ww, StrokeCap.Round)
        }
    }

    fun frontLegs(legs: Color, paws: Color, skipNear: Boolean) {
        for ((i, x) in floatArrayOf(-0.012f, 0.036f).withIndex()) {
            if (skipNear && i == 1) continue
            limb(legs, up(x, -0.13f), up(x, -0.014f), 0.03f)
            upOval(paws, up(x, -0.01f), 0.021f, 0.012f)
        }
    }

    /** The near front leg reaching out to [target] (screen space), [e] of the way. */
    fun reach(legs: Color, paws: Color, pads: Color, target: Offset, e: Float, pat: Float) {
        val sh = up(0.036f, -0.15f)
        val rest = up(0.036f, -0.014f)
        val tgt = Offset(target.x, target.y + pat * 0.01f * u)
        val end = rest + (tgt - rest) * e
        limb(legs, sh, end, 0.03f, legs)
        circ(paws, end, 0.019f)
        if (e > 0.5f) circ(pads.copy(alpha = pads.alpha * (e - 0.5f) * 2f), end, 0.007f)
    }
}

/**
 * Haru: a fluffy orange longhair with a cream chin, chest and paws, faint stripes on his
 * forehead and haunch, and yellow-green eyes.
 */
private fun DrawScope.drawHaru(L: GardenLayout, t: Float, pose: Pose, night: Boolean): SittingCat {
    val base = moonlit(Color(0xFFE8A25A), night)
    val dark = moonlit(Color(0xFFC47A37), night)
    val cream = moonlit(Color(0xFFF9E6C8), night)
    val pink = moonlit(Color(0xFFE9A0A0), night)
    val iris = if (night) Color(0xFFE8DE7A) else Color(0xFFD8CC5A)
    val cat = SittingCat(this, L.haru, 1f, L.u, 7f * pose.nuzzle + 3f * pose.paw, 6f * pose.nuzzle + 10f * pose.paw + 3f * pose.rub)
    softShadow(cat.low(0f, 0f), 0.17f * L.u, 0.025f * L.u, 0.32f)
    cat.tail(base, dark, null, sin(t * 1.3f) * 0.02f, 0.034f, 4)
    val haunch = cat.low(-0.03f, -0.062f)
    cat.oval(base, haunch, 0.088f, 0.066f, -6f)
    for (i in 0 until 4) {
        val a = (200f + i * 22f) * PI.toFloat() / 180f
        cat.limb(
            dark,
            Offset(haunch.x + cos(a) * 0.06f * L.u, haunch.y + sin(a) * 0.048f * L.u),
            Offset(haunch.x + cos(a) * 0.085f * L.u, haunch.y + sin(a) * 0.064f * L.u),
            0.008f,
        )
    }
    cat.oval(cream, cat.low(0.045f, -0.01f), 0.03f, 0.012f)
    cat.upOval(base, cat.up(0.004f, -0.125f), 0.066f, 0.1f, 6f)
    cat.upOval(cream, cat.up(0.01f, -0.15f), 0.05f, 0.06f, 6f)
    for (i in 0 until 5) cat.circ(cream, cat.up(-0.026f + i * 0.016f, -0.1f + (i % 2) * 0.006f), 0.016f)
    cat.frontLegs(base, cream, skipNear = false)
    cat.ears(base, pink)
    for (i in 0 until 9) {
        val a = PI.toFloat() * (0.1f + 0.8f * i / 8f)
        cat.circ(if (i == 0 || i == 8) base else cream, cat.hd(cos(a) * 0.07f, 0.02f + sin(a) * 0.045f), 0.022f)
    }
    cat.headOval(base, cat.hd(0f, 0f), 0.08f, 0.07f)
    for (i in 0 until 3) cat.limb(dark, cat.hd(-0.008f + i * 0.014f, -0.066f), cat.hd(-0.006f + i * 0.012f, -0.042f), 0.006f)
    for (sg in floatArrayOf(-1f, 1f)) cat.limb(dark, cat.hd(sg * 0.06f + 0.006f, -0.012f), cat.hd(sg * 0.078f + 0.006f, -0.006f), 0.005f)
    cat.circ(cream, cat.hd(-0.004f, 0.026f), 0.021f)
    cat.circ(cream, cat.hd(0.022f, 0.026f), 0.021f)
    cat.circ(cream, cat.hd(0.008f, 0.042f), 0.016f)
    cat.face(iris, moonlit(Color(0xFF6B4226), night), pink, pose.haruClosed)
    return cat
}

/**
 * Indi Maria: white chest, belly, legs and paws, a white blaze and muzzle, a white spot on
 * her hip; brown tabby on her back, haunch, head and ears; a ringed tail with a dark tip.
 */
private fun DrawScope.drawIndi(L: GardenLayout, t: Float, pose: Pose, night: Boolean, cheek: Offset) {
    val tab = moonlit(Color(0xFF8A7B69), night)
    val dark = moonlit(Color(0xFF3F362E), night)
    val white = moonlit(Color(0xFFF6F3EE), night)
    val pink = moonlit(Color(0xFFE3A39B), night)
    val iris = if (night) Color(0xFFCDE38C) else Color(0xFFA9C46A)
    val cat = SittingCat(this, L.indi, -1f, L.u, 7f * pose.nuzzle + 4f * pose.paw, 6f * pose.nuzzle - 3f * pose.rub + 4f * pose.paw)
    softShadow(cat.low(0f, 0f), 0.17f * L.u, 0.025f * L.u, 0.32f)
    cat.tail(tab, dark, dark, sin(t * 1.6f + 1f) * 0.025f, 0.026f, 3)
    val haunch = cat.low(-0.03f, -0.062f)
    cat.oval(tab, haunch, 0.088f, 0.066f, -6f)
    cat.oval(white, cat.low(0f, -0.03f), 0.07f, 0.034f)
    cat.oval(white, cat.low(-0.05f, -0.085f), 0.026f, 0.017f, -10f) // the spot on her hip
    for (i in 0 until 3) {
        val a = (215f + i * 25f) * PI.toFloat() / 180f
        cat.limb(
            dark,
            Offset(haunch.x + cos(a) * 0.058f * L.u * cat.d, haunch.y + sin(a) * 0.045f * L.u),
            Offset(haunch.x + cos(a) * 0.082f * L.u * cat.d, haunch.y + sin(a) * 0.062f * L.u),
            0.008f,
        )
    }
    cat.oval(white, cat.low(0.045f, -0.01f), 0.03f, 0.012f)
    cat.upOval(tab, cat.up(-0.02f, -0.14f), 0.05f, 0.085f, 10f)
    cat.upOval(white, cat.up(0.008f, -0.125f), 0.06f, 0.1f, 6f)
    val reaching = pose.paw > 0.02f
    cat.frontLegs(white, white, skipNear = reaching)
    cat.ears(tab, pink)
    for (i in 0 until 7) {
        val a = PI.toFloat() * (0.15f + 0.7f * i / 6f)
        cat.circ(white, cat.hd(cos(a) * 0.066f, 0.022f + sin(a) * 0.04f), 0.02f)
    }
    cat.headOval(tab, cat.hd(0f, 0f), 0.079f, 0.069f)
    cat.tri(white, cat.hd(0.006f, -0.068f), cat.hd(-0.03f, 0.03f), cat.hd(0.044f, 0.03f)) // blaze
    cat.headOval(white, cat.hd(0.008f, 0.03f), 0.05f, 0.032f)
    for (i in 0 until 3) {
        cat.limb(dark, cat.hd(-0.04f + i * 0.01f, -0.06f + i * 0.004f), cat.hd(-0.034f + i * 0.01f, -0.04f + i * 0.004f), 0.005f)
        cat.limb(dark, cat.hd(0.05f - i * 0.01f, -0.058f + i * 0.004f), cat.hd(0.044f - i * 0.01f, -0.04f + i * 0.004f), 0.005f)
    }
    cat.face(iris, dark, pink, pose.indiClosed)
    if (reaching) cat.reach(white, white, pink, cheek, pose.paw, pose.pat)
}

/** Fireflies at night (motes of light by day), and a swirl of them around the two heads while they nuzzle. */
private fun DrawScope.drawLights(p: AtelierPalette, L: GardenLayout, t: Float, nuzzle: Float) {
    val rnd = Random(11)
    val col = if (p.night) Color(0xFFFFE58A) else Color(0xFFFFF4D0)
    val u = L.u
    repeat(26) {
        val ph = rnd.nextFloat() * 6.28f
        val sx = rnd.nextFloat()
        val sy = rnd.nextFloat()
        val grow = rnd.nextFloat()
        val c = Offset(L.w * (sx + 0.03f * sin(t * 0.4f + ph)), L.h * (0.2f + 0.6f * sy) + u * 0.02f * cos(t * 0.5f + ph))
        val pulse = 0.5f + 0.5f * sin(t * 2f + ph * 3f)
        val r = u * 0.004f * (0.6f + grow)
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.45f * pulse), Color.Transparent), c, r * 4f), r * 4f, c)
        drawCircle(col.copy(alpha = 0.4f + 0.6f * pulse), r * 0.7f, c)
    }
    if (nuzzle <= 0.01f) return
    val centre = Offset(L.w / 2f, L.groundY - 0.27f * u)
    for (i in 0 until 14) {
        val a = t * 1.3f + i * 2f * PI.toFloat() / 14f
        val rr = u * (0.16f + 0.03f * sin(i * 1.7f + t))
        for (k in 0 until 5) { // a short trail behind each light
            val a2 = a - k * 0.06f
            drawCircle(
                col.copy(alpha = nuzzle * 0.5f * (1f - k / 5f)), u * 0.003f * (1f - k / 6f),
                Offset(centre.x + cos(a2) * rr * 1.25f, centre.y + sin(a2) * rr * 0.55f),
            )
        }
        val c = Offset(centre.x + cos(a) * rr * 1.25f, centre.y + sin(a) * rr * 0.55f)
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.55f * nuzzle), Color.Transparent), c, u * 0.016f), u * 0.016f, c)
    }
}

/** The whole garden: sky, hills, bushes in bloom, the lawn, the two cats and the lights. */
fun DrawScope.drawGarden(p: AtelierPalette, L: GardenLayout, t: Float) {
    val w = L.w
    val h = L.h
    val u = L.u
    val horizon = L.horizon
    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyBottom), 0f, horizon * 1.1f), size = Size(w, horizon * 1.1f))
    val rnd = Random(3)
    if (p.night) {
        repeat(120) {
            drawCircle(
                Color.White.copy(alpha = 0.25f + rnd.nextFloat() * 0.6f), u * (0.001f + rnd.nextFloat() * 0.0022f),
                Offset(rnd.nextFloat() * w, rnd.nextFloat() * horizon * 0.85f),
            )
        }
    }
    val orb = Offset(w * 0.8f, h * 0.15f)
    drawCircle(Brush.radialGradient(listOf(p.orbGlow, Color.Transparent), orb, u * 0.3f), u * 0.3f, orb)
    drawCircle(p.orb, u * 0.05f, orb)
    // Two rows of soft hills.
    for (layer in 0 until 2) {
        val col = if (layer == 0) p.hillFar else p.hillNear
        val amp = if (layer == 0) 0.07f else 0.045f
        val y0 = horizon + h * (if (layer == 0) 0f else 0.03f)
        val hills = Path().apply {
            moveTo(0f, y0)
            for (i in 0 until 5) {
                val x0 = w * i / 5f
                val peak = y0 - h * amp * (if ((i + layer) % 2 == 0) 1f else 0.45f)
                cubicTo(x0 + w / 15f, peak, x0 + w / 7.5f, peak, x0 + w / 5f, y0)
            }
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(hills, col)
    }
    drawRect(Brush.verticalGradient(listOf(p.hillNear, p.ground), L.groundTop, h), Offset(0f, L.groundTop), Size(w, h - L.groundTop))
    // Round bushes in bloom along the back of the lawn.
    for (i in 0 until 9) {
        val x = w * (i + 0.5f) / 9f + (rnd.nextFloat() - 0.5f) * w * 0.03f
        val r = u * (0.07f + 0.025f * rnd.nextFloat())
        val y = L.groundTop + r * 0.15f
        drawCircle(p.leafDark, r, Offset(x, y))
        drawCircle(p.leaf.copy(alpha = 0.55f), r * 0.72f, Offset(x - r * 0.22f, y - r * 0.24f))
        if (p.season == Season.WINTER) {
            drawCircle(Color.White.copy(alpha = 0.85f), r * 0.6f, Offset(x, y - r * 0.5f))
        } else {
            repeat(9) {
                val a = rnd.nextFloat() * 6.28f
                val dd = rnd.nextFloat() * r * 0.8f
                drawCircle(p.bloom.copy(alpha = 0.85f), u * (0.007f + rnd.nextFloat() * 0.006f), Offset(x + cos(a) * dd, y + sin(a) * dd * 0.8f - r * 0.1f))
            }
        }
    }
    // Blades of grass.
    val blade = max(1f, u * 0.002f)
    repeat(140) {
        val x = rnd.nextFloat() * w
        val y = L.groundTop + h * 0.04f + rnd.nextFloat() * (h - L.groundTop)
        drawLine(p.leafDark.copy(alpha = 0.45f), Offset(x, y), Offset(x + u * 0.003f, y - u * 0.016f), blade)
    }
    val pose = Pose(t)
    val haru = drawHaru(L, t, pose, p.night)
    drawIndi(L, t, pose, p.night, haru.hd(0.06f, 0.015f))
    drawLights(p, L, t, pose.nuzzle)
    // A few taller blades in front.
    val front = max(1f, u * 0.003f)
    repeat(60) {
        val x = rnd.nextFloat() * w
        val y = h - rnd.nextFloat() * h * 0.06f
        drawLine(p.leafDark.copy(alpha = 0.7f), Offset(x, y), Offset(x + u * 0.004f, y - u * 0.025f), front)
    }
}
