package app.plume.draw.ui.atelier

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** What a tap in the studio reaches. */
enum class StudioTarget { TABLE, BRUSHES, EASEL, CRATE, GLASS, NONE }

private val paintColors = longArrayOf(
    0xFFE4572E, 0xFFF3A712, 0xFFF6D55C, 0xFF7BC67B, 0xFF2E9E8F, 0xFF3B7DD8, 0xFF6C4AB6, 0xFFD94F8A,
    0xFFE98A5F, 0xFF55A3E0, 0xFF9C6644, 0xFF2D3142, 0xFFF4F1EA, 0xFFB5D99C, 0xFFE6B8D8, 0xFF1F6F6B,
)

private fun paint(i: Int) = Color(paintColors[((i % paintColors.size) + paintColors.size) % paintColors.size])

private fun mix(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** A closed polygon. (Offset is a value class, so it cannot be a vararg.) */
private fun polygon(pts: List<Offset>) = Path().apply {
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    close()
}

private fun polygon(a: Offset, b: Offset, c: Offset) = polygon(listOf(a, b, c))
private fun polygon(a: Offset, b: Offset, c: Offset, d: Offset) = polygon(listOf(a, b, c, d))
private fun polygon(a: Offset, b: Offset, c: Offset, d: Offset, e: Offset) = polygon(listOf(a, b, c, d, e))
private fun polygon(a: Offset, b: Offset, c: Offset, d: Offset, e: Offset, f: Offset) = polygon(listOf(a, b, c, d, e, f))

private fun inside(o: Offset, pts: List<Offset>): Boolean {
    var c = false
    var j = pts.size - 1
    for (i in pts.indices) {
        val a = pts[i]
        val b = pts[j]
        if ((a.y > o.y) != (b.y > o.y) && o.x < (b.x - a.x) * (o.y - a.y) / (b.y - a.y) + a.x) c = !c
        j = i
    }
    return c
}

private fun segmentDistance(o: Offset, a: Offset, b: Offset): Float {
    val d = b - a
    val len2 = d.x * d.x + d.y * d.y
    val t = if (len2 == 0f) 0f else (((o.x - a.x) * d.x + (o.y - a.y) * d.y) / len2).coerceIn(0f, 1f)
    return (o - (a + d * t)).getDistance()
}

/**
 * The glass studio seen from the chair at the work table: a simple perspective camera
 * (eye at the origin, y pointing down, z into the room). The room is laid out below [top]
 * (where the title bar sits); above it only the glass roof continues.
 */
class StudioLayout(val w: Float, val h: Float, val top: Float) {
    val portrait = h > w
    private val sh = (h - top).coerceAtLeast(1f)
    private val eyeY = top + sh * (if (portrait) 0.32f else 0.34f)
    private val vx = w * 0.47f
    private val k = sh * (if (portrait) 0.75f else 1f)

    // The world, in units of the eye's height above the floor (roughly): table, floor, roof.
    // An adult seated at the table: the table top a little below the eye, the floor below it.
    val tableY = 0.72f
    val floorY = 1.2f
    val roofY = -1.6f
    val wallZ = 6f
    val tableNear = 1.9f
    val tableFar = 3.7f
    val tableThick = 0.05f
    val rightX = 1.9f * (if (portrait) 1.2f else w / sh)
    val tableHalf = 0.92f * (if (portrait) 1.05f else w / sh)

    fun p(x: Float, y: Float, z: Float) = Offset(vx + x * k / z, eyeY + y * k / z)
    fun scale(z: Float) = k / z
    fun depth(d: Float) = tableNear + (tableFar - tableNear) * d
    fun scaleAt(d: Float) = scale(depth(d))
    /** A point on the table: [u] across (-1..1), [d] in depth (0 near you, 1 at the far edge). */
    fun table(u: Float, d: Float) = p(u * tableHalf, tableY, depth(d))
    /** The table point at depth [d] that shows at [xf] (0..1) across the screen. */
    fun at(xf: Float, d: Float): Offset {
        val z = depth(d)
        return p((xf * w - vx) * z / k, tableY, z)
    }

    val wallTop = p(0f, roofY, wallZ).y
    val wallBottom = p(0f, floorY, wallZ).y
    val cornerX = p(rightX, 0f, wallZ).x
    val tableArea = listOf(
        table(-1f, 1f), table(1f, 1f), table(1f, 0f),
        p(tableHalf, tableY + tableThick, tableNear), p(-tableHalf, tableY + tableThick, tableNear), table(-1f, 0f),
    )
    val tableFarY = table(0f, 1f).y

    // The easel stands beyond the table, in front of the glass.
    val easelZ = 4.6f
    val easelXw = if (portrait) -0.35f else -0.55f

    /** The canvas on the easel, shaped like the artwork on it ([aspect] = width / height). */
    fun canvasRect(aspect: Float): Rect {
        val a = aspect.coerceIn(0.25f, 4f)
        val hMax = 1.25f
        val ch = if (a < 1.25f) hMax else hMax * 1.25f / a
        val cw = if (a < 1.25f) hMax * a else hMax * 1.25f
        val bottom = 0.35f
        val tl = p(easelXw - cw / 2f, bottom - ch, easelZ)
        val br = p(easelXw + cw / 2f, bottom, easelZ)
        return Rect(tl, br)
    }

    // The crate of artworks, on the floor under the table.
    val crateZ = tableNear + 0.05f
    val crateBase = p(-tableHalf * 0.42f, floorY, crateZ)
    val crateScale = scale(crateZ)
    val crate = Rect(crateBase.x - crateScale * 0.275f, crateBase.y - crateScale * 0.30f, crateBase.x + crateScale * 0.275f, crateBase.y)

    // The paper in front of you (a new canvas).
    val paper = listOf(at(0.32f, 0.53f), at(0.62f, 0.53f), at(0.62f, 0.05f), at(0.32f, 0.05f))

    /** The palette, the jars of brushes and the paint tubes on the right of the table. */
    val tools: List<Rect> = run {
        val list = ArrayList<Rect>()
        val pc = at(0.84f, 0.28f)
        val ps = scaleAt(0.28f)
        list += Rect(pc.x - ps * 0.24f, pc.y - ps * 0.08f, pc.x + ps * 0.24f, pc.y + ps * 0.07f)
        for ((xf, d) in listOf(0.90f to 0.62f, 0.70f to 0.78f)) {
            val b = at(xf, d)
            val s = scaleAt(d)
            list += Rect(b.x - s * 0.32f, b.y - s * 0.17f - s * 0.33f, b.x + s * 0.32f, b.y + s * 0.02f)
        }
        val ts = scaleAt(0.08f)
        val a = at(0.765f, 0.06f)
        val b = at(0.955f, 0.12f)
        list += Rect(min(a.x, b.x) - ts * 0.05f, min(a.y, b.y) - ts * 0.06f, max(a.x, b.x) + ts * 0.05f, max(a.y, b.y) + ts * 0.06f)
        list
    }

    /** The shelves on the right wall, from the corner to the edge of the screen. */
    val shelfArea = listOf(p(rightX, -1.3f, wallZ - 0.05f), p(rightX, -1.3f, 1.15f), p(rightX, 0.3f, 1.15f), p(rightX, 0.3f, wallZ - 0.05f))

    /** Where the discreet labels sit. */
    fun labelFor(t: StudioTarget, canvas: Rect): Offset = when (t) {
        // A paper tag tucked under the near edge of the sheet, off to the right.
        StudioTarget.TABLE -> mix(paper[3], paper[2], 0.8f) + Offset(0f, scaleAt(0f) * 0.03f)
        // A brass label on the front edge of the lowest shelf.
        StudioTarget.BRUSHES -> {
            val z = ((rightX - 0.3f) * k / (w * 0.86f - vx)).coerceIn(wallZ * 0.5f, wallZ - 0.3f)
            p(rightX - 0.3f, 0.24f + 0.03f, z)
        }
        // A small plaque on the easel's tray, just under the canvas.
        StudioTarget.EASEL -> Offset(canvas.center.x, p(easelXw, 0.38f, easelZ).y + scale(easelZ) * 0.07f)
        // Burned into the front of the crate.
        StudioTarget.CRATE -> Offset(crate.center.x, crate.center.y + crate.height * 0.15f)
        else -> Offset.Zero
    }

    /** Only the things themselves react: the table, the paints and brushes, the easel, the crate, the glass. */
    fun hit(o: Offset, canvas: Rect): StudioTarget {
        val crateZone = Rect(crate.left, crate.top - crate.height * 0.7f, crate.right, crate.bottom)
        val es = scale(easelZ)
        val peak = p(easelXw, 0.35f - (canvas.height / es) - 0.25f, easelZ)
        val onEasel = canvas.inflate(es * 0.05f).contains(o) ||
            segmentDistance(o, peak, p(easelXw - 0.4f, floorY, easelZ - 0.2f)) < es * 0.08f ||
            segmentDistance(o, peak, p(easelXw + 0.4f, floorY, easelZ - 0.2f)) < es * 0.08f
        return when {
            crateZone.contains(o) -> StudioTarget.CRATE
            tools.any { it.contains(o) } -> StudioTarget.BRUSHES
            onEasel && o.y < tableFarY -> StudioTarget.EASEL
            inside(o, tableArea) -> StudioTarget.TABLE
            inside(o, shelfArea) -> StudioTarget.BRUSHES
            o.x < cornerX && o.y < wallBottom && o.y < tableFarY -> StudioTarget.GLASS
            else -> StudioTarget.NONE
        }
    }
}

/** A soft oval shadow, darkest in the middle. */
internal fun DrawScope.softShadow(center: Offset, rx: Float, ry: Float, alpha: Float) {
    if (rx <= 0f || ry <= 0f) return
    withTransform({ scale(1f, ry / rx, center) }) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = alpha), Color.Black.copy(alpha = alpha * 0.45f), Color.Transparent), center, rx),
            rx, center,
        )
    }
}

private fun DrawScope.glow(c: Offset, r: Float, col: Color) {
    if (r <= 0f) return
    drawCircle(Brush.radialGradient(listOf(col, Color.Transparent), c, r), r, c)
}


// ---------------------------------------------------------------- outside (behind the glass)

/** The garden through the glass: sky, rows of trees growing hazier with distance, blossoms, the lawn. */
fun DrawScope.drawStudioOutside(p: AtelierPalette, L: StudioLayout) {
    val w = L.w
    val tw = L.wallTop
    val fw = L.wallBottom
    val sc = L.scale(L.wallZ)
    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyBottom), 0f, fw), size = Size(w, fw))
    val rnd = Random(5)
    if (p.night) {
        repeat(110) {
            drawCircle(
                Color.White.copy(alpha = 0.3f + rnd.nextFloat() * 0.6f), sc * (0.006f + rnd.nextFloat() * 0.01f),
                Offset(rnd.nextFloat() * w, rnd.nextFloat() * (tw + (fw - tw) * 0.4f)),
            )
        }
    }
    val orb = Offset(w * 0.74f, tw + (fw - tw) * 0.18f)
    glow(orb, sc * 1.4f, p.orbGlow)
    drawCircle(p.orb, sc * 0.16f, orb)
    val haze = p.skyBottom
    val rows = listOf(
        Triple(lerp(p.hillFar, haze, 0.45f), 0.62f, 0.9f),
        Triple(lerp(p.leafDark, haze, 0.2f), 0.48f, 1.0f),
        Triple(p.leafDark, 0.36f, 1.1f),
        Triple(p.leaf, 0.24f, 1.2f),
    )
    val light = Color.White.copy(alpha = 0.07f)
    for ((i, row) in rows.withIndex()) {
        val (col, height, size) = row
        val base = fw - (fw - tw) * height
        for (kk in 0 until 16) {
            val x = w * (kk / 15f) + (rnd.nextFloat() - 0.5f) * sc * 0.4f
            val r = sc * (0.45f + 0.3f * rnd.nextFloat()) * size
            val y = base - rnd.nextFloat() * sc * 0.3f
            if (p.bareTrees && i >= 2) {
                // Winter: bare branches in front.
                drawLine(p.branch, Offset(x, base), Offset(x, y - r * 1.2f), sc * 0.03f, StrokeCap.Round)
                drawLine(p.branch, Offset(x, y - r * 0.4f), Offset(x - r * 0.5f, y - r), sc * 0.02f, StrokeCap.Round)
                drawLine(p.branch, Offset(x, y - r * 0.6f), Offset(x + r * 0.5f, y - r * 1.1f), sc * 0.02f, StrokeCap.Round)
                rnd.nextFloat()
            } else {
                drawCircle(col, r, Offset(x, y))
                drawCircle(light, r * 0.55f, Offset(x - r * 0.25f, base - rnd.nextFloat() * sc * 0.3f - r * 0.3f))
            }
        }
        drawRect(col, Offset(0f, base), Size(w, fw - base))
    }
    if (!p.bareTrees) {
        val bloom = p.bloom.copy(alpha = 0.85f)
        repeat(80) {
            drawCircle(bloom, sc * (0.025f + rnd.nextFloat() * 0.025f), Offset(rnd.nextFloat() * w, fw - (fw - tw) * (0.05f + rnd.nextFloat() * 0.35f)))
        }
    }
    val lawn = fw - (fw - tw) * 0.08f
    drawRect(Brush.verticalGradient(listOf(p.hillNear, p.ground), lawn, fw), Offset(0f, lawn), Size(w, fw - lawn))
}

/** Petals, leaves or snow falling, and fireflies at night, seen only through the glass. */
fun DrawScope.drawStudioDrift(p: AtelierPalette, L: StudioLayout, t: Float) {
    if (p.drift == Drift.NONE) return
    val right = L.cornerX
    val bottom = min(L.wallBottom, L.tableFarY)
    val sc = L.scale(L.wallZ)
    clipRect(0f, 0f, right, bottom) {
        val rnd = Random(77)
        val count = when (p.drift) { Drift.SNOW -> 70; Drift.FIREFLIES -> 26; Drift.PETALS -> 22; else -> 16 }
        repeat(count) {
            val sx = rnd.nextFloat()
            val sy = rnd.nextFloat()
            val speed = 0.02f + rnd.nextFloat() * 0.04f
            val phase = rnd.nextFloat()
            val size = sc * (0.03f + rnd.nextFloat() * 0.04f)
            when (p.drift) {
                Drift.FIREFLIES -> {
                    val f = Offset(
                        right * (sx + 0.04f * sin(t * 0.4f + phase * 9f)),
                        L.wallTop + (bottom - L.wallTop) * (0.3f + 0.65f * sy) + sc * 0.15f * cos(t * 0.5f + phase * 7f),
                    )
                    val pulse = (0.5f + 0.5f * sin(t * 2f + phase * 20f)).coerceIn(0f, 1f)
                    glow(f, size * 4f, p.driftColor.copy(alpha = 0.55f * pulse))
                    drawCircle(p.driftColor.copy(alpha = 0.4f + 0.6f * pulse), size * 0.6f, f)
                }
                Drift.SNOW -> {
                    val fy = ((t * speed + phase) % 1f) * (bottom + size * 4f) - size * 2f
                    drawCircle(p.driftColor.copy(alpha = 0.9f), size * 0.5f, Offset(right * (sx + 0.015f * sin(t * 0.8f + phase * 12f)), fy))
                }
                else -> {
                    val prog = (t * speed + phase) % 1f
                    val f = Offset(right * (sx + 0.04f * sin(t * 0.8f + phase * 12f)) + right * 0.1f * prog, prog * (bottom + size * 4f) - size * 2f)
                    val big = if (p.drift == Drift.LEAVES) 1.6f else 1f
                    withTransform({ rotate((t * 60f + phase * 360f) % 360f, f) }) {
                        drawOval(p.driftColor, Offset(f.x - size * big, f.y - size * 0.45f * big), Size(size * 2f * big, size * 0.9f * big))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the room (in front of the glass)

private fun DrawScope.drawRoom(p: AtelierPalette, L: StudioLayout) {
    val z = L.wallZ
    val tw = L.wallTop
    val fw = L.wallBottom
    val sc = L.scale(z)
    val cx = L.cornerX
    // The glass roof, its rafters running toward you.
    for (i in -6..8) {
        val xw = i * 0.75f
        drawLine(p.steel, L.p(xw, L.roofY, z), L.p(xw, L.roofY, 1.2f), max(2f, sc * 0.05f))
    }
    drawLine(p.steel, Offset(0f, tw), Offset(cx, tw), sc * 0.09f)
    // The back wall of glass: mullions, a transom, the sill.
    for (i in -8..8) {
        val x = L.p(i * 0.7f, 0f, z).x
        if (x > cx) continue
        drawLine(p.steel, Offset(x, tw), Offset(x, fw), sc * 0.05f)
        drawLine(p.steelHi.copy(alpha = 0.7f), Offset(x + sc * 0.018f, tw), Offset(x + sc * 0.018f, fw), max(1f, sc * 0.012f))
    }
    val transom = tw + (fw - tw) * 0.18f
    drawLine(p.steel, Offset(0f, transom), Offset(cx, transom), sc * 0.04f)
    drawRect(p.steel, Offset(0f, fw - sc * 0.09f), Size(cx, sc * 0.09f))
    // A cool sheen on the glass, stronger toward the top, and soft reflections.
    drawRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (p.night) 0.05f else 0.12f), Color.White.copy(alpha = 0.02f)), tw, fw),
        Offset(0f, tw), Size(cx, fw - tw),
    )
    val reflection = Color.White.copy(alpha = 0.045f)
    for (i in 0 until 6) {
        val x0 = cx * (i + 0.2f) / 6f
        drawPath(polygon(Offset(x0, fw), Offset(x0 + sc * 0.25f, fw), Offset(x0 + sc * 0.7f, tw), Offset(x0 + sc * 0.45f, tw)), reflection)
    }
    drawPath(polygon(Offset(0f, 0f), Offset(cx * 1.2f, 0f), Offset(cx, tw), Offset(0f, tw)), Color.White.copy(alpha = if (p.night) 0.03f else 0.08f))
    // The plaster wall on the right, from the corner toward you.
    val a = L.p(L.rightX, L.roofY, z)
    val b = L.p(L.rightX, L.roofY, 1.15f)
    val c = L.p(L.rightX, L.floorY, 1.15f)
    val d = L.p(L.rightX, L.floorY, z)
    drawPath(polygon(a, b, c, d), Brush.horizontalGradient(listOf(lerp(p.plasterShade, Color.Black, 0.05f), p.plaster), a.x, L.w))
    drawLine(p.steel, a, d, sc * 0.07f)
    // The concrete floor, warmer toward you.
    drawRect(Brush.verticalGradient(listOf(p.concreteB, lerp(p.concreteA, p.oak, 0.12f)), fw, L.h), Offset(0f, fw), Size(L.w, L.h - fw))
}

/** A woven rug under the table. */
private fun DrawScope.drawStudioRug(p: AtelierPalette, L: StudioLayout) {
    val a = L.p(-L.tableHalf * 1.25f, L.floorY, 3.3f)
    val b = L.p(L.tableHalf * 1.25f, L.floorY, 3.3f)
    val c = L.p(L.tableHalf * 1.25f, L.floorY, 1.45f)
    val d = L.p(-L.tableHalf * 1.25f, L.floorY, 1.45f)
    drawPath(polygon(a, b, c, d), p.rugA)
    val sw = max(1f, L.scale(2f) * 0.006f)
    for (k in 1 until 14) {
        val t = k / 14f
        drawLine((if (k % 3 != 0) p.rugB else p.rugC).copy(alpha = 0.5f), mix(a, b, t), mix(d, c, t), sw)
    }
    drawPath(polygon(a, b, c, d), p.rugB.copy(alpha = 0.6f), style = Stroke(sw * 2f))
}

/** A low oak cabinet with drawers along the right wall, under the shelves. */
private fun DrawScope.drawCabinet(p: AtelierPalette, L: StudioLayout) {
    val xf = L.rightX - 0.45f
    val yTop = L.floorY - 0.72f
    val z1 = L.wallZ - 0.25f
    val z2 = 1.3f
    val front = listOf(L.p(xf, yTop, z1), L.p(xf, yTop, z2), L.p(xf, L.floorY, z2), L.p(xf, L.floorY, z1))
    drawPath(polygon(L.p(xf, yTop, z1), L.p(L.rightX, yTop, z1), L.p(L.rightX, yTop, z2), L.p(xf, yTop, z2)), lerp(p.oak, Color.White, 0.12f))
    drawPath(polygon(front), Brush.horizontalGradient(listOf(lerp(p.oak, Color.Black, 0.15f), p.oak), front[0].x, front[1].x))
    val line = p.oakDark
    for (k in 1..2) {
        val y = yTop + (L.floorY - yTop) * k / 3f
        drawLine(line, L.p(xf, y, z1), L.p(xf, y, z2), max(1f, L.scale(2f) * 0.004f))
    }
    var z = z1
    while (z > z2 + 0.3f) {
        z -= 0.9f
        drawLine(line, L.p(xf, yTop, z), L.p(xf, L.floorY, z), max(1f, L.scale(z) * 0.006f))
        for (k in 0..2) {
            val y = yTop + (L.floorY - yTop) * (k + 0.5f) / 3f
            drawCircle(p.brass, L.scale(z) * 0.012f, L.p(xf, y, z + 0.45f))
        }
    }
}

/** Beneath the table: its shadow, the steel legs, and the crate of artworks on the floor. */
private fun DrawScope.drawUnderTable(p: AtelierPalette, L: StudioLayout, works: List<ImageBitmap?>) {
    val th = L.tableY + L.tableThick
    drawPath(
        polygon(
            L.p(-L.tableHalf, L.floorY, L.tableFar), L.p(L.tableHalf, L.floorY, L.tableFar),
            L.p(L.tableHalf * 1.05f, L.floorY, L.tableNear), L.p(-L.tableHalf * 1.05f, L.floorY, L.tableNear),
        ),
        Color.Black.copy(alpha = 0.18f),
    )
    val lx = L.tableHalf * 0.88f
    val farZ = L.tableFar - 0.15f
    for (x in floatArrayOf(-lx, lx)) drawLine(p.steel, L.p(x, th, farZ), L.p(x, L.floorY, farZ), L.scale(farZ) * 0.035f)
    drawLine(p.steel, L.p(-lx, L.floorY - 0.12f, farZ), L.p(lx, L.floorY - 0.12f, farZ), L.scale(farZ) * 0.025f)
    drawCrate(p, L, works)
    val nearZ = L.tableNear + 0.1f
    for (x in floatArrayOf(-lx, lx)) {
        val foot = L.p(x, L.floorY, nearZ)
        drawLine(p.steel, L.p(x, th, nearZ), foot, L.scale(nearZ) * 0.04f)
        softShadow(foot, L.scale(nearZ) * 0.06f, L.scale(nearZ) * 0.015f, 0.3f)
    }
}

/** Oak shelves along the right wall, full of paint bottles and jars of brushes. */
private fun DrawScope.drawShelves(p: AtelierPalette, L: StudioLayout) {
    val rnd = Random(7)
    val zs = L.wallZ - 0.15f
    val ze = 1.5f
    val jar = Color(0xFFD8E2E0).copy(alpha = 0.85f)
    val capDark = Color(0xFF2A2A2A)
    val capLight = Color(0xFFEDE7DC)
    val shine = Color.White.copy(alpha = 0.35f)
    for (lvl in floatArrayOf(-1.05f, -0.62f, -0.19f, 0.24f)) {
        var zz = zs
        while (zz > ze) {
            val sc = L.scale(zz)
            val hgt = 0.13f + 0.07f * rnd.nextFloat()
            val wid = 0.05f + 0.025f * rnd.nextFloat()
            val kind = rnd.nextFloat()
            val ci = rnd.nextInt(paintColors.size)
            val capR = rnd.nextFloat()
            val base = L.p(L.rightX - 0.17f, lvl, zz)
            val hh = hgt * sc
            val ww = wid * sc
            if (kind < 0.1f) {
                for (k in 0 until 5) {
                    val ang = (k - 2) * 0.16f
                    drawLine(p.oakDark, Offset(base.x, base.y - hh * 0.3f), Offset(base.x + sin(ang) * hh, base.y - hh * 1.4f), max(1f, sc * 0.008f))
                }
                drawRoundRect(jar, Offset(base.x - ww * 0.75f, base.y - hh * 0.6f), Size(ww * 1.5f, hh * 0.6f), CornerRadius(ww * 0.2f))
            } else {
                val col = paint(ci)
                drawRoundRect(lerp(col, Color.Black, 0.18f), Offset(base.x - ww / 2f, base.y - hh), Size(ww, hh), CornerRadius(ww * 0.3f))
                drawRoundRect(col, Offset(base.x - ww / 2f, base.y - hh), Size(ww * 0.72f, hh), CornerRadius(ww * 0.3f))
                drawRect(shine, Offset(base.x - ww * 0.32f, base.y - hh * 0.85f), Size(ww * 0.12f, hh * 0.6f))
                drawRoundRect(if (capR < 0.6f) capDark else capLight, Offset(base.x - ww * 0.33f, base.y - hh - ww * 0.45f), Size(ww * 0.66f, ww * 0.5f), CornerRadius(ww * 0.1f))
            }
            zz -= wid * 1.25f + 0.02f
        }
        val a = L.p(L.rightX, lvl, zs + 0.1f)
        val b = L.p(L.rightX, lvl, 1.15f)
        val c = L.p(L.rightX - 0.3f, lvl, 1.15f)
        val d = L.p(L.rightX - 0.3f, lvl, zs + 0.1f)
        drawPath(polygon(a, b, c, d), p.oak)
        val a2 = L.p(L.rightX - 0.3f, lvl + 0.035f, zs + 0.1f)
        val b2 = L.p(L.rightX - 0.3f, lvl + 0.035f, 1.15f)
        drawPath(polygon(d, c, b2, a2), p.oakDark)
    }
}

/** The easel beyond the table, holding the latest artwork (or a fresh canvas). */
private fun DrawScope.drawEasel(p: AtelierPalette, L: StudioLayout, canvas: Rect, work: ImageBitmap?) {
    val z = L.easelZ
    val sc = L.scale(z)
    val chWorld = canvas.height / sc
    val peak = L.p(L.easelXw, 0.35f - chWorld - 0.25f, z)
    val footL = L.p(L.easelXw - 0.4f, L.floorY, z - 0.2f)
    val footR = L.p(L.easelXw + 0.4f, L.floorY, z - 0.2f)
    val footC = L.p(L.easelXw, L.floorY, z + 0.5f)
    val lw = sc * 0.045f
    drawLine(p.oakDark, peak, footC, lw * 0.9f)
    drawLine(p.oak, peak, footL, lw)
    drawLine(p.oak, peak, footR, lw)
    val tray = L.p(L.easelXw, 0.38f, z).y
    drawLine(p.oak, Offset(canvas.left - sc * 0.1f, tray), Offset(canvas.right + sc * 0.1f, tray), lw * 1.2f)
    softShadow(Offset(canvas.center.x + sc * 0.06f, canvas.center.y + sc * 0.06f), canvas.width * 0.56f, canvas.height * 0.56f, 0.22f)
    drawRect(p.canvas, canvas.topLeft, canvas.size)
    if (work != null) {
        drawImage(
            work,
            dstOffset = IntOffset(canvas.left.roundToInt(), canvas.top.roundToInt()),
            dstSize = IntSize(canvas.width.roundToInt().coerceAtLeast(1), canvas.height.roundToInt().coerceAtLeast(1)),
        )
    }
    drawRect(Color.Black.copy(alpha = 0.12f), Offset(canvas.right - sc * 0.025f, canvas.top), Size(sc * 0.025f, canvas.height))
    drawLine(p.oakDark, Offset(canvas.left, canvas.top - sc * 0.03f), Offset(canvas.right, canvas.top - sc * 0.03f), lw)
}

/** The table you sit at: light wood, its planks running toward the glass. */
private fun DrawScope.drawTable(p: AtelierPalette, L: StudioLayout) {
    val top = lerp(p.tableTop, Color(0xFFD9B98F), 0.35f)
    val area = L.tableArea
    val nearL = L.table(-1f, 0f)
    val nearR = L.table(1f, 0f)
    drawPath(
        polygon(area[0], area[1], nearR, nearL),
        Brush.verticalGradient(listOf(lerp(top, Color.Black, 0.06f), lerp(top, Color.White, 0.12f)), area[0].y, nearL.y),
    )
    val seam = p.oakDark.copy(alpha = 0.22f)
    val seamW = max(1f, L.scale(2f) * 0.006f)
    for (i in -9..9) {
        val u = i / 9f
        drawLine(seam, L.table(u, 1f), L.table(u, 0f), seamW)
    }
    val rnd = Random(2)
    val grain = p.oakDark.copy(alpha = 0.07f)
    repeat(160) {
        val u = rnd.nextFloat() * 2f - 1f
        val d0 = rnd.nextFloat()
        drawLine(grain, L.table(u, d0), L.table(u + (rnd.nextFloat() - 0.5f) * 0.02f, d0 - 0.08f - rnd.nextFloat() * 0.15f), 1f)
    }
    // The front edge of the top, facing you.
    val frontL = L.p(-L.tableHalf, L.tableY + L.tableThick, L.tableNear)
    val frontR = L.p(L.tableHalf, L.tableY + L.tableThick, L.tableNear)
    drawPath(polygon(nearL, nearR, frontR, frontL), lerp(top, Color.Black, 0.22f))
    drawLine(Color.White.copy(alpha = 0.35f), nearL, nearR, max(1f, L.scale(L.tableNear) * 0.004f))
    val lip = L.scale(L.tableFar) * 0.05f * 0.3f
    drawPath(polygon(area[0], area[1], Offset(area[1].x, area[1].y - lip), Offset(area[0].x, area[0].y - lip)), lerp(top, Color.White, 0.3f))
}

/** Day: sunlight through the roof in slanted panes. Night: the warm pool of the desk lamp. */
private fun DrawScope.drawTableLight(p: AtelierPalette, L: StudioLayout) {
    if (p.night) {
        val c = L.at(0.55f, 0.65f)
        val r = L.w * 0.5f
        drawCircle(Brush.radialGradient(listOf(Color(0x77FFC27A), Color(0x26FFC27A), Color.Transparent), c, r), r, c)
        return
    }
    val pane = Color(0xFFFFF1D0).copy(alpha = 0.30f)
    for (i in 0 until 4) {
        val u0 = -0.9f + i * 0.5f
        drawPath(polygon(L.table(u0, 0.95f), L.table(u0 + 0.2f, 0.95f), L.table(u0 + 0.05f, 0f), L.table(u0 - 0.15f, 0f)), pane)
    }
}

private fun DrawScope.contactShadow(L: StudioLayout, xf: Float, d: Float, rx: Float, ry: Float, a: Float) {
    val c = L.at(xf, d)
    val sc = L.scaleAt(d)
    softShadow(Offset(c.x, c.y + ry * sc * 0.3f), rx * sc, ry * sc, a)
}

/** A pot plant on the far left of the table. */
private fun DrawScope.drawTablePlant(p: AtelierPalette, L: StudioLayout) {
    val d0 = 0.85f
    val sc = L.scaleAt(d0)
    val base = L.at(0.04f, d0)
    contactShadow(L, 0.04f, d0, 0.12f, 0.03f, 0.25f)
    val rnd = Random(8)
    val hgt = sc * 0.6f
    val stem = max(1f, sc * 0.008f)
    for (k in 0 until 22) {
        val ang = -1.1f + rnd.nextFloat() * 2.2f
        val ln = hgt * (0.5f + rnd.nextFloat() * 0.6f)
        val tip = Offset(base.x + sin(ang) * ln * 0.8f, base.y - hgt * 0.3f - cos(ang) * ln)
        drawLine(p.stems, Offset(base.x, base.y - hgt * 0.28f), tip, stem)
        withTransform({ rotate(ang * 180f / PI.toFloat() - 90f, tip) }) {
            drawOval(if (k % 2 == 1) p.leaf else p.leafDark, Offset(tip.x - hgt * 0.08f, tip.y - hgt * 0.03f), Size(hgt * 0.16f, hgt * 0.06f))
        }
    }
    val pw = hgt * 0.36f
    drawPath(
        polygon(Offset(base.x - pw / 2f, base.y - hgt * 0.3f), Offset(base.x + pw / 2f, base.y - hgt * 0.3f), Offset(base.x + pw * 0.38f, base.y), Offset(base.x - pw * 0.38f, base.y)),
        Brush.horizontalGradient(listOf(p.terracotta, lerp(p.terracotta, Color.Black, 0.2f)), base.x - pw / 2f, base.x + pw / 2f),
    )
}

/** The crate of artworks on the floor under the table: the gallery. */
private fun DrawScope.drawCrate(p: AtelierPalette, L: StudioLayout, works: List<ImageBitmap?>) {
    val c = L.crate
    val sc = L.crateScale
    softShadow(Offset(c.center.x, c.bottom), c.width * 0.6f, sc * 0.03f, 0.35f)
    val fallback = listOf(Color(0xFF7BC67B), Color(0xFF55A3E0), Color(0xFFE98AA5), Color(0xFFF3A712))
    for (k in 0 until 4) {
        val cw = c.width * 0.24f
        val x = c.left + c.width * (0.08f + k * 0.22f)
        val cardTop = c.top - c.height * (0.7f - 0.08f * (k % 2))
        val card = Rect(x, cardTop, x + cw, c.bottom - c.height * 0.2f)
        withTransform({ rotate((k - 1.5f) * 3f, Offset(x + cw / 2f, c.bottom)) }) {
            drawRect(Color(0xFFFFFDF8), card.topLeft, card.size)
            val inner = Rect(card.left + cw * 0.07f, card.top + cw * 0.07f, card.right - cw * 0.07f, card.top + card.height * 0.55f)
            val img = works.getOrNull(k)
            if (img != null) {
                drawImage(
                    img,
                    dstOffset = IntOffset(inner.left.roundToInt(), inner.top.roundToInt()),
                    dstSize = IntSize(inner.width.roundToInt().coerceAtLeast(1), inner.height.roundToInt().coerceAtLeast(1)),
                )
            } else {
                drawRect(fallback[k].copy(alpha = 0.6f), inner.topLeft, inner.size)
            }
        }
    }
    drawRect(Brush.verticalGradient(listOf(p.crate, lerp(p.crate, Color.Black, 0.2f)), c.top, c.bottom), c.topLeft, c.size)
    val board = max(1f, sc * 0.006f)
    for (k in 1..2) {
        val y = c.top + c.height * k / 3f
        drawLine(p.crateDark.copy(alpha = 0.8f), Offset(c.left, y), Offset(c.right, y), board)
    }
    drawRect(Color.White.copy(alpha = 0.15f), c.topLeft, Size(c.width, max(1f, sc * 0.01f)))
}

/** On the right: a palette with paint, jars of brushes in water and paint tubes. */
private fun DrawScope.drawTools(p: AtelierPalette, L: StudioLayout) {
    contactShadow(L, 0.84f, 0.28f, 0.22f, 0.05f, 0.22f)
    val pc = L.at(0.84f, 0.28f)
    val ps = L.scaleAt(0.28f)
    drawOval(Color(0xFFF6F1E8), Offset(pc.x - ps * 0.22f, pc.y - ps * 0.06f), Size(ps * 0.44f, ps * 0.12f))
    for (k in 0 until 7) {
        val a = PI.toFloat() * (1.1f + k * 0.12f)
        val q = Offset(pc.x + cos(a) * ps * 0.16f, pc.y + sin(a) * ps * 0.04f + ps * 0.01f)
        drawOval(paint(k * 2), Offset(q.x - ps * 0.022f, q.y - ps * 0.009f), Size(ps * 0.044f, ps * 0.018f))
    }
    val ferrule = Color(0xFFC9B79C)
    val handleDark = Color(0xFF2D3142)
    for ((xf, d0, glass) in listOf(Triple(0.90f, 0.62f, Color(0xFFB9CFD3)), Triple(0.70f, 0.78f, Color(0xFF8FA3A6)))) {
        val sc = L.scaleAt(d0)
        val base = L.at(xf, d0)
        contactShadow(L, xf, d0, 0.09f, 0.025f, 0.25f)
        val jw = sc * 0.13f
        val jh = sc * 0.17f
        for (k in 0 until 6) {
            val ang = (k - 2.5f) * 0.11f
            val tip = Offset(base.x + sin(ang) * sc * 0.3f, base.y - jh - sc * 0.28f * cos(ang))
            drawLine(if (k % 2 == 1) p.oakDark else handleDark, Offset(base.x + (k - 2.5f) * sc * 0.012f, base.y - jh * 0.4f), tip, max(1f, sc * 0.012f))
            drawLine(ferrule, tip, Offset(tip.x + sin(ang) * sc * 0.04f, tip.y - sc * 0.05f), max(1f, sc * 0.02f))
        }
        drawRoundRect(glass.copy(alpha = 0.75f), Offset(base.x - jw / 2f, base.y - jh), Size(jw, jh), CornerRadius(sc * 0.02f))
        drawRect(Color.White.copy(alpha = 0.35f), Offset(base.x - jw * 0.32f, base.y - jh * 0.9f), Size(jw * 0.1f, jh * 0.75f))
    }
    // Paint tubes lying down: a flat crimped end, a rounded metal body with a colored label, a cap.
    val metal = Color(0xFFE3DED4)
    val metalShade = Color(0xFFB9B3A8)
    val cap = Color(0xFF2A2A2A)
    for ((k, pos) in listOf(0.81f to 0.07f, 0.87f to 0.05f, 0.93f to 0.08f).withIndex()) {
        val (xf, d0) = pos
        val a = L.at(xf - 0.04f, d0)
        val b = L.at(xf + 0.035f, d0 + 0.035f)
        val sc = L.scaleAt(d0)
        contactShadow(L, xf, d0 + 0.02f, 0.06f, 0.012f, 0.22f)
        val dv = b - a
        val ln = dv.getDistance().takeIf { it > 0f } ?: 1f
        val dir = dv / ln
        val nrm = Offset(-dir.y, dir.x)
        val w = sc * 0.024f
        val crimp = a + dir * (ln * 0.08f)
        val neck = a + dir * (ln * 0.86f)
        drawPath(polygon(a - nrm * (w * 1.05f), a + nrm * (w * 1.05f), crimp + nrm * (w * 1.0f), crimp - nrm * (w * 1.0f)), metalShade)
        drawPath(polygon(crimp - nrm * w, crimp + nrm * w, neck + nrm * (w * 0.85f), neck - nrm * (w * 0.85f)), metal)
        val l0 = a + dir * (ln * 0.25f)
        val l1 = a + dir * (ln * 0.70f)
        drawPath(polygon(l0 - nrm * (w * 0.98f), l0 + nrm * (w * 0.98f), l1 + nrm * (w * 0.9f), l1 - nrm * (w * 0.9f)), paint(k * 5 + 1))
        drawLine(Color.White.copy(alpha = 0.45f), crimp - nrm * (w * 0.45f), neck - nrm * (w * 0.4f), max(1f, w * 0.18f))
        drawPath(polygon(neck - nrm * (w * 0.55f), neck + nrm * (w * 0.55f), b + nrm * (w * 0.55f), b - nrm * (w * 0.55f)), cap)
    }
}

/** A mug of coffee within reach. */
private fun DrawScope.drawMug(L: StudioLayout) {
    val d0 = 0.10f
    val sc = L.scaleAt(d0)
    val base = L.at(0.16f, d0)
    contactShadow(L, 0.16f, d0, 0.09f, 0.025f, 0.28f)
    val mw = sc * 0.14f
    val mh = sc * 0.15f
    drawOval(Color(0xFFE9E3D8), Offset(base.x + mw * 0.35f, base.y - mh * 0.8f), Size(mw * 0.45f, mh * 0.5f), style = Stroke(sc * 0.02f))
    drawRoundRect(
        Brush.horizontalGradient(listOf(Color(0xFFEFE9DE), Color(0xFFCFC6B6)), base.x - mw / 2f, base.x + mw / 2f),
        Offset(base.x - mw / 2f, base.y - mh), Size(mw, mh), CornerRadius(sc * 0.02f),
    )
    drawOval(Color(0xFF5B3A26), Offset(base.x - mw * 0.45f, base.y - mh - sc * 0.015f), Size(mw * 0.9f, sc * 0.03f))
}

/**
 * In front of you: a cutting mat, a fresh sheet of paper taped to it at the corners (a new
 * canvas) and a pencil beside it.
 */
private fun DrawScope.drawPaper(L: StudioLayout) {
    // A self-healing cutting mat with its fine grid.
    val mat = listOf(L.at(0.25f, 0.64f), L.at(0.70f, 0.64f), L.at(0.70f, 0.0f), L.at(0.25f, 0.0f))
    val matCol = Color(0xFF2F4A44)
    val sc0 = L.scaleAt(0.3f)
    contactShadow(L, 0.475f, 0.32f, 0.5f, 0.06f, 0.18f)
    drawPath(polygon(mat), Brush.verticalGradient(listOf(lerp(matCol, Color.Black, 0.12f), matCol), mat[0].y, mat[3].y))
    val gridLine = Color(0xFFB9D3C6).copy(alpha = 0.22f)
    val thin = max(1f, sc0 * 0.0025f)
    for (k in 1 until 12) {
        val t = k / 12f
        drawLine(gridLine, mix(mat[0], mat[1], t), mix(mat[3], mat[2], t), thin)
        drawLine(gridLine, mix(mat[0], mat[3], t), mix(mat[1], mat[2], t), thin)
    }
    drawPath(polygon(mat), Color(0xFFB9D3C6).copy(alpha = 0.35f), style = Stroke(thin * 1.5f))
    // The sheet, a little brighter toward you, with a soft shadow on the mat.
    val top = L.paper
    val off = Offset(L.scale(2f) * 0.004f, L.scale(2f) * 0.006f)
    drawPath(polygon(top.map { it + off }), Color.Black.copy(alpha = 0.22f))
    drawPath(polygon(top), Brush.verticalGradient(listOf(Color(0xFFF4EFE6), Color(0xFFFFFDF8)), top[0].y, top[3].y))
    // Masking tape across each corner.
    val tape = Color(0xFFE9DDBF).copy(alpha = 0.88f)
    val centre = mix(top[0], top[2], 0.5f)
    for (corner in top) {
        val d = centre - corner
        val len = d.getDistance().takeIf { it > 0f } ?: 1f
        val dir = d / len
        val nrm = Offset(-dir.y, dir.x)
        val l = len * 0.16f
        val wd = l * 0.42f
        val cpt = corner + dir * (l * 0.12f)
        drawPath(polygon(cpt - nrm * l + dir * (wd * 0.5f), cpt + nrm * l + dir * (wd * 0.5f), cpt + nrm * l - dir * (wd * 0.5f), cpt - nrm * l - dir * (wd * 0.5f)), tape)
    }
    // A pencil lying to the right of the sheet: eraser, ferrule, yellow body, sharpened tip.
    val a = L.at(0.735f, 0.08f)
    val b = L.at(0.775f, 0.40f)
    contactShadow(L, 0.755f, 0.24f, 0.10f, 0.018f, 0.25f)
    val ps = L.scaleAt(0.24f)
    val w = ps * 0.020f
    val dv = b - a
    val ln = dv.getDistance().takeIf { it > 0f } ?: 1f
    val dir = dv / ln
    val nrm = Offset(-dir.y, dir.x)
    val eraserEnd = a + dir * (ln * 0.06f)
    val ferruleEnd = a + dir * (ln * 0.11f)
    val bodyEnd = a + dir * (ln * 0.86f)
    fun band(p0: Offset, p1: Offset, half0: Float, half1: Float, col: Color) =
        drawPath(polygon(p0 - nrm * half0, p0 + nrm * half0, p1 + nrm * half1, p1 - nrm * half1), col)
    band(a, eraserEnd, w * 0.48f, w * 0.48f, Color(0xFFE59A9A))
    band(eraserEnd, ferruleEnd, w * 0.52f, w * 0.52f, Color(0xFFB8B4AA))
    band(ferruleEnd, bodyEnd, w * 0.5f, w * 0.5f, Color(0xFFF0B93A))
    // One darker face of the hexagonal body.
    drawLine(Color(0xFFD99A1E), ferruleEnd + nrm * (w * 0.28f), bodyEnd + nrm * (w * 0.28f), w * 0.3f)
    drawPath(polygon(bodyEnd - nrm * (w * 0.5f), bodyEnd + nrm * (w * 0.5f), b), Color(0xFFE8CFA6))
    val lead = bodyEnd + dir * ((b - bodyEnd).getDistance() * 0.62f)
    drawPath(polygon(lead - nrm * (w * 0.19f), lead + nrm * (w * 0.19f), b), Color(0xFF3A3632))
}

/** At night: a string of lights along the roof beam and a desk lamp at the far edge of the table. */
private fun DrawScope.drawNightLights(p: AtelierPalette, L: StudioLayout) {
    if (!p.night) return
    val scw = L.scale(L.wallZ)
    val n = 18
    for (i in 0..n) {
        val x = L.cornerX * i / n
        val sag = sin(PI.toFloat() * ((i % 3) / 3f)) * scw * 0.12f
        val c = Offset(x, L.wallTop + scw * 0.06f + sag)
        glow(c, scw * 0.25f, Color(0x88FFC77A))
        drawCircle(Color(0xFFFFE2A8), scw * 0.035f, c)
    }
    val base = L.at(0.62f, 0.92f)
    val sc = L.scaleAt(0.92f)
    val elbow = Offset(base.x + sc * 0.10f, base.y - sc * 0.55f)
    val head = Offset(base.x - sc * 0.12f, base.y - sc * 0.75f)
    drawOval(p.steel, Offset(base.x - sc * 0.1f, base.y - sc * 0.02f), Size(sc * 0.2f, sc * 0.05f))
    drawLine(p.steel, base, elbow, sc * 0.025f)
    drawLine(p.steel, elbow, head, sc * 0.022f)
    glow(Offset(head.x - sc * 0.05f, head.y + sc * 0.2f), sc * 0.9f, Color(0x99FFD9A0))
    drawPath(
        polygon(Offset(head.x - sc * 0.05f, head.y - sc * 0.06f), Offset(head.x + sc * 0.05f, head.y - sc * 0.04f), Offset(head.x + sc * 0.02f, head.y + sc * 0.14f), Offset(head.x - sc * 0.2f, head.y + sc * 0.09f)),
        p.steel,
    )
    drawOval(Color(0xFFFFE9C2), Offset(head.x - sc * 0.19f, head.y + sc * 0.08f), Size(sc * 0.21f, sc * 0.06f))
}

private fun DrawScope.drawVignette(p: AtelierPalette, L: StudioLayout) {
    val c = Offset(L.w / 2f, L.h * 0.45f)
    val r = max(L.w, L.h) * 0.85f
    drawRect(Brush.radialGradient(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = if (p.night) 0.28f else 0.16f), center = c, radius = r))
}

/** Everything in the room, in front of the glass (the garden is drawn behind it). */
fun DrawScope.drawStudio(p: AtelierPalette, L: StudioLayout, canvas: Rect, work: ImageBitmap?, crateWorks: List<ImageBitmap?>) {
    drawRoom(p, L)
    drawCabinet(p, L)
    drawShelves(p, L)
    drawStudioRug(p, L)
    drawEasel(p, L, canvas, work)
    drawUnderTable(p, L, crateWorks)
    drawTable(p, L)
    drawTableLight(p, L)
    drawTablePlant(p, L)
    drawTools(p, L)
    drawMug(L)
    drawPaper(L)
    drawNightLights(p, L)
    drawVignette(p, L)
}

/** Behind the gallery: the studio's plaster wall in soft light, with an oak rail along the top. */
fun DrawScope.drawStudioGalleryWall(p: AtelierPalette) {
    val w = size.width
    val h = size.height
    val unit = min(w, h)
    drawRect(Brush.verticalGradient(listOf(p.plaster, p.plasterShade)))
    val rail = unit * 0.03f
    drawRect(p.oak, size = Size(w, rail))
    drawRect(p.oakDark, Offset(0f, rail), Size(w, max(1f, unit * 0.004f)))
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent), rail, rail * 2.2f), Offset(0f, rail), Size(w, rail * 1.2f))
    val wash = if (p.night) Color(0x33FFC98A) else Color(0x40FFFFFF)
    drawRect(Brush.verticalGradient(listOf(wash, Color.Transparent), rail, h * 0.5f), Offset(0f, rail), Size(w, h * 0.5f))
}
