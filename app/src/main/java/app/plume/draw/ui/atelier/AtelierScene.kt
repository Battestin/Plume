package app.plume.draw.ui.atelier

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Where everything sits in the atelier, for one screen size. The drawing, the tap areas
 * and the accessibility targets all read from here, so they always line up.
 *
 * The floor is drawn in true perspective: a floor point at depth z (world units, the
 * back wall is at z = [focal]) lands on screen at y = horizon + eye * focal / z.
 */
class SceneLayout(val w: Float, val h: Float) {
    val portrait = h > w
    val floorY = h * (if (portrait) 0.70f else 0.75f)
    val horizonY = h * (if (portrait) 0.44f else 0.42f)
    val crownH = min(h * 0.035f, w * 0.06f)
    val baseH = min(h * 0.03f, w * 0.05f)
    val railY = floorY - (floorY - crownH) * 0.30f

    // Perspective of the floor.
    val cx = w / 2f
    val focal = h * 1.25f
    val eye = floorY - horizonY
    val nearZ = focal * eye / (h - horizonY)
    fun project(x: Float, z: Float) = Offset(cx + x * focal / z, horizonY + eye * focal / z)

    /** The opening of the French doors (rectangle part plus a round arch on top). */
    val door: Rect
    val archR: Float
    val frames: List<Rect>
    val console: Rect
    val easel: Rect
    val easelCanvas: Rect
    val oliveBase: Offset
    val oliveH: Float
    val unit: Float

    init {
        if (!portrait) {
            unit = h
            val top = h * 0.13f
            val dw = min(w * 0.23f, (floorY - top) * 0.6f)
            door = Rect(w * 0.065f, top, w * 0.065f + dw, floorY)
            val mcx = w * (if (w / h < 1.5f) 0.60f else 0.58f)
            val fh = h * 0.27f
            val fw = fh * 0.78f
            val main = Rect(mcx - fw / 2f, h * 0.15f, mcx + fw / 2f, h * 0.15f + fh)
            val sh = h * 0.15f
            val sw = sh * 0.8f
            val gap = h * 0.035f
            val cy = main.center.y
            frames = listOf(
                main,
                Rect(main.left - gap - sw, cy - sh / 2f, main.left - gap, cy + sh / 2f),
                Rect(main.right + gap, cy - sh / 2f, main.right + gap + sw, cy + sh / 2f),
            )
            console = Rect(mcx - h * 0.30f, floorY - h * 0.165f, mcx + h * 0.30f, floorY)
            val eh = h * 0.60f
            val ew = eh * 0.55f
            val ecx = min(w * 0.86f, w - ew * 0.55f)
            val baseY = floorY + (h - floorY) * 0.62f
            easel = Rect(ecx - ew / 2f, baseY - eh, ecx + ew / 2f, baseY)
            oliveBase = Offset(
                ((door.right + console.left) / 2f).coerceIn(door.right + h * 0.04f, door.right + h * 0.16f),
                floorY + (h - floorY) * 0.22f,
            )
            oliveH = h * 0.40f
        } else {
            unit = w
            val top = h * 0.17f
            val dw = min(w * 0.40f, (floorY - top) * 0.6f)
            door = Rect(w * 0.07f, top, w * 0.07f + dw, floorY)
            val mcx = w * 0.74f
            val fw = w * 0.22f
            val fh = fw * 1.28f
            val main = Rect(mcx - fw / 2f, h * 0.18f, mcx + fw / 2f, h * 0.18f + fh)
            val sw = w * 0.085f
            val sh = sw * 1.25f
            val gap = w * 0.02f
            val cy = main.center.y
            frames = listOf(
                main,
                Rect(main.left - gap - sw, cy - sh / 2f, main.left - gap, cy + sh / 2f),
                Rect(main.right + gap, cy - sh / 2f, main.right + gap + sw, cy + sh / 2f),
            )
            console = Rect(w * 0.53f, floorY - h * 0.10f, w * 0.96f, floorY)
            val eh = h * 0.40f
            val ew = min(eh * 0.55f, w * 0.50f)
            val baseY = h * 0.965f
            easel = Rect(w * 0.68f - ew / 2f, baseY - eh, w * 0.68f + ew / 2f, baseY)
            oliveBase = Offset(w * 0.17f, h * 0.955f)
            oliveH = h * 0.30f
        }
        archR = door.width / 2f
        val cw = easel.width * 0.66f
        val ch = easel.height * 0.42f
        val shelf = easel.top + easel.height * 0.56f
        easelCanvas = Rect(easel.center.x - cw / 2f, shelf - ch, easel.center.x + cw / 2f, shelf)
    }

    /** The wall art, slightly enlarged: tapping here opens the gallery. */
    val galleryArea: Rect
        get() {
            val l = frames.minOf { it.left }
            val t = frames.minOf { it.top }
            val r = frames.maxOf { it.right }
            val b = frames.maxOf { it.bottom }
            val m = unit * 0.03f
            return Rect(l - m, t - m, r + m, b + m)
        }

    fun doorPath(inset: Float = 0f): Path = Path().apply {
        val l = door.left + inset
        val r = door.right - inset
        val t = door.top + inset
        val rr = (r - l) / 2f
        moveTo(l, door.bottom)
        lineTo(l, t + rr)
        arcTo(Rect(l, t, r, t + rr * 2f), 180f, 180f, false)
        lineTo(r, door.bottom)
        close()
    }
}

/** A closed polygon. (Offset is a value class, so it cannot be a vararg.) */
private fun polyOf(p: List<Offset>) = Path().apply {
    moveTo(p[0].x, p[0].y)
    for (i in 1 until p.size) lineTo(p[i].x, p[i].y)
    close()
}

private fun poly(a: Offset, b: Offset, c: Offset, d: Offset) = polyOf(listOf(a, b, c, d))

/** Floor boards in perspective, built once per size. */
class FloorBoards(val paths: List<Path>, val tones: List<Float>)

fun buildHerringbone(L: SceneLayout): FloorBoards {
    val bw = L.unit * 0.034f // board width at the wall, in world units
    val bl = bw * 4.5f
    val zFar = L.focal
    val zNear = L.nearZ * 0.95f
    val xMax = L.w / 2f + bl
    val paths = ArrayList<Path>()
    val tones = ArrayList<Float>()
    val s = (1f / sqrt(2f))
    // Pattern coordinates (a, b) are rotated 45° onto the floor, so the chevrons point at the wall.
    fun toFloor(a: Float, b: Float) = Pair((a - b) * s, zFar - (a + b) * s)
    val depth = zFar - zNear
    val span = xMax * 2f + depth * 2f
    val kMax = ((span + depth * 2f) / (2f * bw)).toInt() + 4
    val mMax = (span / (2f * bl)).toInt() + 4
    val rnd = Random(42)
    for (k in -7..kMax) for (m in -mMax..mMax) {
        val ox = k * bw + m * bl
        val oy = k * bw - m * bl
        // Horizontal board and the vertical board that it butts against.
        val rects = listOf(
            floatArrayOf(ox, oy, ox + bl, oy + bw),
            floatArrayOf(ox + bl, oy + bw - bl, ox + bl + bw, oy + bw),
        )
        for (r in rects) {
            val c = listOf(toFloor(r[0], r[1]), toFloor(r[2], r[1]), toFloor(r[2], r[3]), toFloor(r[0], r[3]))
            if (c.all { it.second > zFar } || c.all { it.second < zNear }) continue
            if (c.all { it.first > xMax } || c.all { it.first < -xMax }) continue
            val pts = c.map { (x, z) -> L.project(x, z.coerceIn(zNear * 0.6f, zFar * 1.6f)) }
            paths.add(polyOf(pts))
            tones.add(rnd.nextFloat())
        }
    }
    return FloorBoards(paths, tones)
}

/**
 * The scene is drawn in two still layers with the drifting petals or fireflies between
 * them: the back (wall, light on the wall, the garden) and the front (doors and glass,
 * floor, furniture). So whatever floats outside stays behind the door frames.
 * Both layers are drawn once and kept, so the detail costs nothing while the screen is open.
 */
fun DrawScope.drawAtelierBack(p: AtelierPalette, L: SceneLayout) {
    drawWall(p, L)
    drawWallLight(p, L)
    drawGardenView(p, L)
}

fun DrawScope.drawAtelierFront(p: AtelierPalette, L: SceneLayout, floor: FloorBoards, works: List<ImageBitmap?>) {
    drawDoors(p, L)
    drawFloor(p, L, floor)
    drawFloorReflection(p, L)
    drawLight(p, L)
    drawLightShaft(p, L)
    drawCurtains(p, L)
    drawRug(p, L)
    drawWallArt(p, L, works)
    drawConsole(p, L)
    drawOlive(p, L)
    drawEasel(p, L)
    drawNightGlow(p, L)
    drawVignette(p, L)
}

/** What a tap lands on. Only the shapes themselves count, not the space around them. */
enum class SceneTarget { WALL, EASEL, WINDOW, NONE }

fun SceneLayout.hit(o: Offset): SceneTarget {
    if (o.y < 0f || o.y >= floorY) return if (onEasel(o)) SceneTarget.EASEL else SceneTarget.NONE
    if (onEasel(o)) return SceneTarget.EASEL
    // Furniture and the plant stand in front of the wall.
    val objTop = console.top - unit * 0.15f
    if (o.x in console.left..console.right && o.y >= objTop) return SceneTarget.NONE
    val oh = oliveH
    if (o.x in (oliveBase.x - oh * 0.24f)..(oliveBase.x + oh * 0.24f) && o.y >= oliveBase.y - oh * 0.95f) return SceneTarget.NONE
    // Curtains and the door casing belong to neither the wall nor the window.
    val case = unit * 0.022f
    val reach = door.width * 0.22f
    val panelW = reach + door.width * 0.07f
    val rodL = door.left - case - reach
    val rodR = door.right + case + reach
    val rodY = door.top - case - unit * 0.025f - unit * 0.015f
    val inCurtain = o.y >= rodY && (o.x in rodL..(rodL + panelW) || o.x in (rodR - panelW)..rodR)
    if (inCurtain) return SceneTarget.NONE
    if (insideOpening(o, 0f)) return SceneTarget.WINDOW
    if (insideOpening(o, -case)) return SceneTarget.NONE
    return SceneTarget.WALL
}

/** Inside the door opening, grown by -[inset] (a negative inset includes the casing). */
private fun SceneLayout.insideOpening(o: Offset, inset: Float): Boolean {
    val l = door.left + inset
    val r = door.right - inset
    val t = door.top + inset
    if (o.x < l || o.x > r || o.y < t || o.y > door.bottom) return false
    val rr = (r - l) / 2f
    val cy = t + rr
    if (o.y >= cy) return true
    val dx = o.x - (l + r) / 2f
    val dy = o.y - cy
    return dx * dx + dy * dy <= rr * rr
}

/** On the easel itself: the canvas, the mast or a leg. */
private fun SceneLayout.onEasel(o: Offset): Boolean {
    val e = easel
    val c = easelCanvas
    val pad = e.width * 0.03f
    if (o.x in (c.left - pad)..(c.right + pad) && o.y in (c.top - pad)..(c.bottom + pad * 2)) return true
    val tol = e.width * 0.07f
    val top = Offset(e.center.x, e.top)
    return nearSegment(o, top, Offset(e.left + e.width * 0.04f, e.bottom), tol) ||
        nearSegment(o, top, Offset(e.right - e.width * 0.04f, e.bottom), tol) ||
        nearSegment(o, top, Offset(e.center.x, e.bottom), tol)
}

private fun nearSegment(p: Offset, a: Offset, b: Offset, tol: Float): Boolean {
    val ab = b - a
    val len2 = ab.x * ab.x + ab.y * ab.y
    if (len2 <= 0f) return (p - a).getDistance() <= tol
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance() <= tol
}

/** The ceiling band at the top, where the title and buttons sit (above the scene). */
fun DrawScope.drawCeiling(p: AtelierPalette, w: Float, height: Float) {
    if (height <= 0f) return
    val ceil = lerp(p.wallTop, if (p.night) Color.Black else Color.White, if (p.night) 0.18f else 0.35f)
    drawRect(Brush.verticalGradient(listOf(lerp(ceil, Color.Black, 0.08f), ceil), 0f, height), size = Size(w, height))
    // Soft shadow where ceiling meets the crown.
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, p.moldDark.copy(alpha = 0.35f)), height * 0.7f, height),
        Offset(0f, height * 0.7f), Size(w, height * 0.3f),
    )
}

// ---------------------------------------------------------------- Light

/** An elliptical shadow that fades out at the edge (light, cheap, and soft like a real one). */
internal fun DrawScope.softShadow(center: Offset, rx: Float, ry: Float, alpha: Float) {
    if (rx <= 0f || ry <= 0f) return
    withTransform({ scale(1f, ry / rx, center) }) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = alpha), Color.Black.copy(alpha = alpha * 0.45f), Color.Transparent), center, rx),
            rx, center,
        )
    }
}

/** Day: warm sunlight spilling from the doors onto the wall. Night: the room falls off into shade. */
private fun DrawScope.drawWallLight(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    if (!p.night) {
        val c = Offset(d.right + d.width * 0.4f, d.center.y)
        val r = L.unit * 0.75f
        drawRect(
            Brush.radialGradient(listOf(Color(0x2EFFE6B0), Color(0x10FFE6B0), Color.Transparent), c, r),
            size = Size(L.w, L.floorY),
        )
    }
    // Ambient falloff toward the far side and the top corners.
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = if (p.night) 0.10f else 0.05f)),
            d.right, L.w,
        ),
        size = Size(L.w, L.floorY),
    )
}

/** A faint beam of daylight through the doors, toward the sunny patch on the floor. */
private fun DrawScope.drawLightShaft(p: AtelierPalette, L: SceneLayout) {
    if (p.night) return
    val d = L.door
    val glassTop = d.top + L.archR
    val near = L.project(d.right - L.cx + d.height * 0.45f, L.focal - d.height * 0.55f)
    val nearL = L.project(d.left - L.cx + d.height * 0.45f, L.focal - d.height * 0.55f)
    val path = polyOf(listOf(Offset(d.left, glassTop), Offset(d.right, glassTop), near, nearL))
    drawPath(
        path,
        Brush.linearGradient(listOf(Color(0x1CFFF1CF), Color(0x08FFF1CF), Color.Transparent), Offset(d.center.x, glassTop), near),
    )
}

/** Polished parquet reflects the bright doors a little. */
private fun DrawScope.drawFloorReflection(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    val len = (L.h - L.floorY) * 0.45f
    val glow = if (p.night) p.skyBottom.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.16f)
    drawRect(
        Brush.verticalGradient(listOf(glow, Color.Transparent), L.floorY, L.floorY + len),
        Offset(d.left + d.width * 0.05f, L.floorY), Size(d.width * 0.9f, len),
    )
}

/** Gentle darkening at the edges, like a photograph of a room. */
private fun DrawScope.drawVignette(p: AtelierPalette, L: SceneLayout) {
    val c = Offset(L.w * 0.5f, L.h * 0.45f)
    val r = maxOf(L.w, L.h) * 0.85f
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = if (p.night) 0.30f else 0.14f)),
            c, r,
        ),
        size = Size(L.w, L.h),
    )
}

// ---------------------------------------------------------------- Room

private fun DrawScope.drawWall(p: AtelierPalette, L: SceneLayout) {
    drawRect(Brush.verticalGradient(listOf(p.wallTop, p.wallBottom), 0f, L.floorY), size = Size(L.w, L.floorY))
    val sw = max(1.5f, L.unit * 0.0035f)

    // Boiserie: tall panels above the chair rail, short ones below.
    val bay = L.unit * (if (L.portrait) 0.30f else 0.24f)
    val n = max(2, (L.w / bay).roundToInt())
    val bw = L.w / n
    val m = bw * 0.13f
    for (i in 0 until n) {
        val x0 = i * bw + m
        val x1 = (i + 1) * bw - m
        molding(p, Rect(x0, L.crownH + m * 0.9f, x1, L.railY - m * 0.7f), sw)
        molding(p, Rect(x0, L.railY + m * 0.6f, x1, L.floorY - L.baseH - m * 0.5f), sw)
    }

    // Crown molding with a soft shadow under it.
    drawRect(p.trim, size = Size(L.w, L.crownH))
    drawRect(p.moldLight, Offset(0f, L.crownH * 0.25f), Size(L.w, sw))
    drawRect(p.moldDark, Offset(0f, L.crownH * 0.62f), Size(L.w, sw))
    drawRect(
        Brush.verticalGradient(listOf(p.moldDark.copy(alpha = 0.35f), Color.Transparent), L.crownH, L.crownH + L.crownH * 0.8f),
        Offset(0f, L.crownH), Size(L.w, L.crownH * 0.8f),
    )
    // Chair rail.
    val railH = L.unit * 0.012f
    drawRect(p.trim, Offset(0f, L.railY - railH / 2f), Size(L.w, railH))
    drawRect(p.moldLight, Offset(0f, L.railY - railH / 2f), Size(L.w, sw))
    drawRect(p.moldDark.copy(alpha = 0.6f), Offset(0f, L.railY + railH / 2f), Size(L.w, sw * 1.5f))
    // Baseboard.
    drawRect(p.trim, Offset(0f, L.floorY - L.baseH), Size(L.w, L.baseH))
    drawRect(p.moldLight, Offset(0f, L.floorY - L.baseH), Size(L.w, sw))
    drawRect(p.moldDark, Offset(0f, L.floorY - L.baseH + sw * 2.2f), Size(L.w, sw * 0.8f))
}

/** A raised panel: a bright edge up-left, a shadow down-right, and a fine inner bead. */
private fun DrawScope.molding(p: AtelierPalette, r: Rect, sw: Float) {
    if (r.width <= sw * 6 || r.height <= sw * 6) return
    drawRect(p.panel, r.topLeft, r.size)
    drawRect(p.moldDark, Offset(r.left + sw, r.top + sw), r.size, style = Stroke(sw))
    drawRect(p.moldLight, r.topLeft, r.size, style = Stroke(sw))
    val i = sw * 3.2f
    drawRect(p.moldDark.copy(alpha = 0.45f), Offset(r.left + i, r.top + i), Size(r.width - i * 2, r.height - i * 2), style = Stroke(sw * 0.6f))
}

private fun DrawScope.drawFloor(p: AtelierPalette, L: SceneLayout, floor: FloorBoards) {
    clipRect(0f, L.floorY, L.w, L.h) {
        drawRect(p.floorB, Offset(0f, L.floorY), Size(L.w, L.h - L.floorY))
        val seam = Stroke(max(1f, L.unit * 0.0016f))
        floor.paths.forEachIndexed { i, path ->
            drawPath(path, lerp(p.floorA, p.floorB, floor.tones[i]))
            drawPath(path, p.floorSeam.copy(alpha = 0.55f), style = seam)
        }
        // Darker where the floor meets the wall, a soft sheen toward the viewer.
        drawRect(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent), L.floorY, L.floorY + (L.h - L.floorY) * 0.35f),
            Offset(0f, L.floorY), Size(L.w, L.h - L.floorY),
        )
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (p.night) 0.03f else 0.08f)), L.floorY, L.h),
            Offset(0f, L.floorY), Size(L.w, L.h - L.floorY),
        )
    }
}

/** Sunlight (or moonlight) falling through the panes onto the parquet. */
private fun DrawScope.drawLight(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    val zw = L.focal
    val x0 = d.left - L.cx
    val x1 = d.right - L.cx
    val glassH = d.height
    val depth = glassH * (if (p.night) 0.55f else 0.75f) * (zw / L.focal)
    val slide = (if (p.night) -0.35f else 0.55f) * glassH
    val cols = 4
    val kick = 0.18f
    val rows = 4
    val rectTop = (d.height - L.archR) / glassH // fraction of the height where the arch begins
    clipRect(0f, L.floorY, L.w, L.h) {
        for (c in 0 until cols) {
            val bar = (x1 - x0) * 0.012f
            val px0 = x0 + (x1 - x0) * c / cols + bar
            val px1 = x0 + (x1 - x0) * (c + 1) / cols - bar
            for (r in 0 until rows) {
                val t0 = kick + (rectTop - kick) * r / rows + 0.01f
                val t1 = kick + (rectTop - kick) * (r + 1) / rows - 0.01f
                val pts = listOf(
                    L.project(px0 + t0 * slide, zw - t0 * depth),
                    L.project(px1 + t0 * slide, zw - t0 * depth),
                    L.project(px1 + t1 * slide, zw - t1 * depth),
                    L.project(px0 + t1 * slide, zw - t1 * depth),
                )
                drawPath(polyOf(pts), p.sunPatch)
            }
        }
    }
}

private fun DrawScope.drawCurtains(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    val case = L.unit * 0.022f
    val rodY = d.top - case - L.unit * 0.025f
    val reach = d.width * 0.22f
    val rodL = d.left - case - reach
    val rodR = d.right + case + reach
    val panelW = reach + d.width * 0.07f
    for (side in 0..1) {
        val left = if (side == 0) rodL else rodR - panelW
        val right = left + panelW
        val bottom = L.floorY + L.unit * 0.012f
        val path = Path().apply {
            moveTo(left, rodY)
            lineTo(right, rodY)
            // Gathered a little at the tie-back, falling to a soft puddle.
            val tie = rodY + (bottom - rodY) * 0.58f
            val pinch = panelW * 0.22f
            if (side == 0) {
                cubicTo(right, tie - panelW, right - pinch, tie, right - pinch, tie)
                cubicTo(right - pinch, tie + panelW, right + panelW * 0.1f, bottom, right + panelW * 0.1f, bottom)
                lineTo(left, bottom)
            } else {
                lineTo(right, bottom)
                lineTo(left - panelW * 0.1f, bottom)
                cubicTo(left - panelW * 0.1f, bottom, left + pinch, tie + panelW, left + pinch, tie)
                cubicTo(left + pinch, tie, left, tie - panelW, left, rodY)
            }
            close()
        }
        drawPath(path, p.curtain)
        clipPath(path) {
            val folds = 5
            for (i in 0..folds) {
                val fx = left + panelW * i / folds
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, p.curtainShade.copy(alpha = 0.7f), Color.Transparent), fx - panelW * 0.09f, fx + panelW * 0.09f),
                    Offset(fx - panelW * 0.09f, rodY), Size(panelW * 0.18f, bottom - rodY),
                )
            }
        }
        // Brass tie-back.
        val tie = rodY + (L.floorY - rodY) * 0.58f
        val tx = if (side == 0) right - panelW * 0.22f else left + panelW * 0.22f
        drawCircle(p.brass, L.unit * 0.008f, Offset(tx, tie))
    }
    // Brass rod with finials.
    val rodW = L.unit * 0.008f
    drawLine(p.brassDark, Offset(rodL - rodW, rodY + rodW * 0.4f), Offset(rodR + rodW, rodY + rodW * 0.4f), rodW, StrokeCap.Round)
    drawLine(p.brass, Offset(rodL - rodW, rodY), Offset(rodR + rodW, rodY), rodW, StrokeCap.Round)
    drawCircle(p.brass, rodW * 1.6f, Offset(rodL - rodW * 2f, rodY))
    drawCircle(p.brass, rodW * 1.6f, Offset(rodR + rodW * 2f, rodY))
}

private fun DrawScope.drawRug(p: AtelierPalette, L: SceneLayout) {
    val za = L.focal * 0.97f
    val zb = max(L.nearZ * 1.03f, L.focal * 0.64f)
    // Keep the near edge of the rug inside the screen.
    val xa = max(L.console.left - L.cx - L.unit * 0.05f, (L.w * 0.03f - L.cx) * zb / L.focal)
    val xb = min(L.easel.right - L.cx + L.unit * 0.05f, (L.w * 0.97f - L.cx) * zb / L.focal)
    fun quad(ix: Float, iz: Float) = poly(
        L.project(xa + ix, za - iz), L.project(xb - ix, za - iz), L.project(xb - ix, zb + iz), L.project(xa + ix, zb + iz),
    )
    val depth = za - zb
    drawPath(quad(-L.unit * 0.004f, -depth * 0.01f), Color.Black.copy(alpha = 0.12f))
    drawPath(quad(0f, 0f), p.rugBorder)
    drawPath(quad((xb - xa) * 0.035f, depth * 0.09f), p.rug)
    drawPath(quad((xb - xa) * 0.06f, depth * 0.15f), p.rugField)
    // Diamond medallion and an inner guard line, flattened by the perspective.
    val zm = (za + zb) / 2f
    val xm = (xa + xb) / 2f
    val mx = (xb - xa) * 0.17f
    val mz = depth * 0.30f
    drawPath(poly(L.project(xm, zm + mz), L.project(xm + mx, zm), L.project(xm, zm - mz), L.project(xm - mx, zm)), p.rug)
    drawPath(poly(L.project(xm, zm + mz * 0.6f), L.project(xm + mx * 0.6f, zm), L.project(xm, zm - mz * 0.6f), L.project(xm - mx * 0.6f, zm)), p.rugBorder.copy(alpha = 0.85f))
    drawPath(poly(L.project(xm, zm + mz * 0.25f), L.project(xm + mx * 0.25f, zm), L.project(xm, zm - mz * 0.25f), L.project(xm - mx * 0.25f, zm)), p.rugField)
    val gx = (xb - xa) * 0.11f
    val gz = depth * 0.24f
    drawPath(
        poly(L.project(xa + gx, za - gz), L.project(xb - gx, za - gz), L.project(xb - gx, zb + gz), L.project(xa + gx, zb + gz)),
        p.rugBorder.copy(alpha = 0.55f), style = Stroke(max(1f, L.unit * 0.0025f)),
    )
}

// ---------------------------------------------------------------- Garden

private fun DrawScope.drawGardenView(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    val opening = L.doorPath()
    clipPath(opening) {
        val horizon = L.horizonY + d.height * 0.04f
        drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyBottom), d.top, horizon), Offset(d.left, d.top), Size(d.width, horizon - d.top))
        val rnd = Random(7)
        if (p.night) {
            repeat(46) {
                val sx = d.left + rnd.nextFloat() * d.width
                val sy = d.top + rnd.nextFloat() * (horizon - d.top) * 0.8f
                drawCircle(Color.White.copy(alpha = 0.35f + rnd.nextFloat() * 0.6f), L.unit * (0.0012f + rnd.nextFloat() * 0.0022f), Offset(sx, sy))
            }
        } else {
            repeat(2) { i ->
                val cx = d.left + d.width * (0.14f + 0.26f * i + rnd.nextFloat() * 0.06f)
                val cy = d.top + L.archR * (0.55f + rnd.nextFloat() * 0.35f)
                val r = d.width * (0.07f + rnd.nextFloat() * 0.04f)
                for (j in 0..3) drawCircle(Color.White.copy(alpha = 0.55f), r * (0.7f + 0.2f * (j % 2)), Offset(cx + (j - 1.5f) * r * 0.9f, cy + (if (j % 2 == 0) 0f else -r * 0.35f)))
            }
        }
        // Sun in the afternoon, the moon at night.
        val orb = Offset(d.left + d.width * 0.70f, d.top + L.archR * (if (p.night) 0.95f else 1.25f))
        val orbR = d.width * 0.075f
        drawCircle(Brush.radialGradient(listOf(p.orbGlow, Color.Transparent), orb, orbR * 5f), orbR * 5f, orb)
        drawCircle(p.orb, orbR, orb)
        if (p.night) {
            drawCircle(p.skyBottom.copy(alpha = 0.10f), orbR * 0.28f, Offset(orb.x - orbR * 0.3f, orb.y - orbR * 0.15f))
            drawCircle(p.skyBottom.copy(alpha = 0.08f), orbR * 0.18f, Offset(orb.x + orbR * 0.35f, orb.y + orbR * 0.3f))
        }
        // Far hills.
        val hills = Path().apply {
            moveTo(d.left, horizon - d.height * 0.015f)
            var x = d.left
            val step = d.width / 6f
            var up = true
            while (x < d.right) {
                val peak = horizon - (if (up) d.height * 0.06f else d.height * 0.02f)
                cubicTo(x + step * 0.33f, peak, x + step * 0.66f, peak, x + step, horizon - d.height * 0.015f)
                x += step
                up = !up
            }
            lineTo(d.right, horizon + d.height)
            lineTo(d.left, horizon + d.height)
            close()
        }
        drawPath(hills, p.hillFar)
        // Lawn (or snow) and a gravel path leading out from the doors.
        drawRect(Brush.verticalGradient(listOf(p.hillNear, p.ground), horizon, L.floorY), Offset(d.left, horizon), Size(d.width, L.floorY - horizon))
        val pathTop = horizon + (L.floorY - horizon) * 0.12f
        drawPath(
            poly(
                Offset(d.center.x - d.width * 0.03f, pathTop), Offset(d.center.x + d.width * 0.03f, pathTop),
                Offset(d.center.x + d.width * 0.30f, L.floorY), Offset(d.center.x - d.width * 0.30f, L.floorY),
            ),
            lerp(p.ground, if (p.night) p.hillFar else Color(0xFFE8DFCF), 0.55f),
        )
        // Clipped hedges along the path.
        for (side in listOf(-1f, 1f)) {
            for (i in 0..3) {
                val t = i / 3f
                val y = pathTop + (L.floorY - pathTop) * (0.15f + 0.75f * t)
                val x = d.center.x + side * (d.width * (0.06f + 0.30f * t) + d.width * 0.06f * (1 + t))
                val r = d.width * (0.035f + 0.06f * t)
                drawCircle(p.leafDark, r, Offset(x, y - r * 0.5f))
                drawCircle(p.leaf.copy(alpha = 0.6f), r * 0.6f, Offset(x - r * 0.25f, y - r * 0.85f))
                if (p.season == Season.WINTER) drawCircle(Color.White.copy(alpha = 0.85f), r * 0.55f, Offset(x, y - r * 1.05f))
            }
        }
        // A garden tree on the left of the view.
        drawGardenTree(p, Offset(d.left + d.width * 0.24f, horizon + (L.floorY - horizon) * 0.32f), d.height * 0.42f)
    }
}

internal fun DrawScope.drawGardenTree(p: AtelierPalette, base: Offset, height: Float) {
    val trunkW = height * 0.05f
    drawLine(p.branch, base, Offset(base.x + height * 0.02f, base.y - height * 0.55f), trunkW, StrokeCap.Round)
    if (p.bareTrees) {
        val rnd = Random(3)
        fun branch(from: Offset, angle: Float, len: Float, width: Float, depth: Int) {
            val to = Offset(from.x + cos(angle) * len, from.y + sin(angle) * len)
            drawLine(p.branch, from, to, width, StrokeCap.Round)
            if (p.season == Season.WINTER && depth <= 2) drawLine(Color.White.copy(alpha = 0.7f), from, to, width * 0.35f, StrokeCap.Round)
            if (depth > 0) {
                branch(to, angle - 0.45f - rnd.nextFloat() * 0.2f, len * 0.72f, width * 0.68f, depth - 1)
                branch(to, angle + 0.45f + rnd.nextFloat() * 0.2f, len * 0.72f, width * 0.68f, depth - 1)
            }
        }
        val top = Offset(base.x + height * 0.02f, base.y - height * 0.55f)
        branch(top, (-PI / 2).toFloat() - 0.4f, height * 0.22f, trunkW * 0.7f, 4)
        branch(top, (-PI / 2).toFloat() + 0.4f, height * 0.22f, trunkW * 0.7f, 4)
        return
    }
    val rnd = Random(9)
    val crown = Offset(base.x + height * 0.02f, base.y - height * 0.70f)
    val r = height * 0.30f
    repeat(12) {
        val a = rnd.nextFloat() * 2f * PI.toFloat()
        val dist = rnd.nextFloat() * r * 0.6f
        val c = Offset(crown.x + cos(a) * dist, crown.y + sin(a) * dist * 0.75f)
        drawCircle(if (it % 3 == 0) p.leafDark else p.leaf, r * (0.32f + rnd.nextFloat() * 0.2f), c)
    }
    if (p.season == Season.SPRING || p.season == Season.SUMMER || p.season == Season.AUTUMN) {
        repeat(if (p.season == Season.SPRING) 70 else 30) {
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val dist = sqrt(rnd.nextFloat()) * r * 0.85f
            drawCircle(p.bloom, height * (0.008f + rnd.nextFloat() * 0.01f), Offset(crown.x + cos(a) * dist, crown.y + sin(a) * dist * 0.75f))
        }
    }
}

private fun DrawScope.drawDoors(p: AtelierPalette, L: SceneLayout) {
    val d = L.door
    val case = L.unit * 0.022f
    // Casing around the opening, with a keystone at the top of the arch.
    val outer = Path().apply {
        moveTo(d.left - case, d.bottom)
        lineTo(d.left - case, d.top + L.archR)
        arcTo(Rect(d.left - case, d.top - case, d.right + case, d.top + L.archR * 2f + case), 180f, 180f, false)
        lineTo(d.right + case, d.bottom)
        close()
    }
    drawPath(outer, p.moldDark.copy(alpha = 0.5f), style = Stroke(case * 0.35f))
    clipPath(L.doorPath(), clipOp = androidx.compose.ui.graphics.ClipOp.Difference) { drawPath(outer, p.trim) }
    drawPath(L.doorPath(), p.moldDark, style = Stroke(max(1f, case * 0.18f)))
    val key = case * 1.4f
    drawPath(
        poly(Offset(d.center.x - key * 0.7f, d.top - case * 0.8f), Offset(d.center.x + key * 0.7f, d.top - case * 0.8f), Offset(d.center.x + key * 0.45f, d.top + case * 1.2f), Offset(d.center.x - key * 0.45f, d.top + case * 1.2f)),
        p.trim,
    )

    // Two door leaves, glass with fine muntins over a solid kick panel.
    val stile = d.width * 0.045f
    val bar = max(1.5f, d.width * 0.012f)
    val rectTop = d.top + L.archR
    val kickTop = d.bottom - (d.bottom - rectTop) * 0.18f
    val frame = p.trim
    for (leaf in 0..1) {
        val l = d.left + d.width / 2f * leaf
        val r = l + d.width / 2f
        // Stiles and rails.
        drawRect(frame, Offset(l, rectTop), Size(stile, d.bottom - rectTop))
        drawRect(frame, Offset(r - stile, rectTop), Size(stile, d.bottom - rectTop))
        drawRect(frame, Offset(l, rectTop - stile * 0.5f), Size(r - l, stile))
        drawRect(frame, Offset(l, kickTop - stile), Size(r - l, d.bottom - kickTop + stile))
        molding(p, Rect(l + stile * 1.4f, kickTop + stile * 0.3f, r - stile * 1.4f, d.bottom - stile * 0.9f), max(1f, bar * 0.6f))
        // Muntins: 2 columns × 4 rows.
        val gx0 = l + stile
        val gx1 = r - stile
        drawRect(frame, Offset((gx0 + gx1) / 2f - bar / 2f, rectTop), Size(bar, kickTop - stile - rectTop))
        for (k in 1..3) {
            val y = rectTop + (kickTop - stile - rectTop) * k / 4f
            drawRect(frame, Offset(gx0, y - bar / 2f), Size(gx1 - gx0, bar))
        }
        // A soft reflection on the glass.
        drawRect(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.White.copy(alpha = 0.06f)), Offset(gx0, rectTop), Offset(gx1, kickTop)),
            Offset(gx0, rectTop), Size(gx1 - gx0, kickTop - stile - rectTop),
        )
        // Brass lever.
        val hx = if (leaf == 0) r - stile * 0.5f else l + stile * 0.5f
        val hy = rectTop + (d.bottom - rectTop) * 0.55f
        drawCircle(p.brassDark, stile * 0.35f, Offset(hx, hy))
        drawLine(p.brass, Offset(hx, hy), Offset(hx + (if (leaf == 0) -1 else 1) * stile * 1.4f, hy), stile * 0.28f, StrokeCap.Round)
    }
    // Fanlight in the arch: a hub with radiating muntins.
    val hub = Offset(d.center.x, rectTop)
    clipPath(L.doorPath()) {
        for (i in 1..4) {
            val a = PI.toFloat() * (1f + i / 5f)
            drawLine(frame, hub, Offset(hub.x + cos(a) * L.archR, hub.y + sin(a) * L.archR), bar, StrokeCap.Butt)
        }
        drawArc(frame, 180f, 180f, false, Offset(hub.x - L.archR * 0.25f, hub.y - L.archR * 0.25f), Size(L.archR * 0.5f, L.archR * 0.5f), style = Stroke(bar))
        drawArc(frame, 180f, 180f, true, Offset(hub.x - L.archR * 0.12f, hub.y - L.archR * 0.12f), Size(L.archR * 0.24f, L.archR * 0.24f))
        drawPath(L.doorPath(), frame, style = Stroke(stile * 1.6f))
    }
}

// ---------------------------------------------------------------- Art and furniture

private fun DrawScope.drawWallArt(p: AtelierPalette, L: SceneLayout, works: List<ImageBitmap?>) {
    L.frames.forEachIndexed { i, r ->
        val fw = r.width * (if (i == 0) 0.075f else 0.09f)
        // Shadow cast on the wall.
        drawRect(Color.Black.copy(alpha = if (p.night) 0.30f else 0.14f), Offset(r.left + fw * 0.25f, r.top + fw * 0.6f), r.size)
        // Gilded frame.
        drawRect(Brush.linearGradient(listOf(p.frame, p.frameDark, p.frame, p.frameDark), r.topLeft, r.bottomRight), r.topLeft, r.size)
        drawRect(p.frameDark, Offset(r.left + fw * 0.45f, r.top + fw * 0.45f), Size(r.width - fw * 0.9f, r.height - fw * 0.9f), style = Stroke(max(1f, fw * 0.12f)))
        // Lit from the doors on the left: bright top-left edges, darker bottom-right ones.
        drawLine(Color.White.copy(alpha = 0.35f), r.topLeft, Offset(r.right, r.top), max(1f, fw * 0.18f))
        drawLine(Color.White.copy(alpha = 0.35f), r.topLeft, Offset(r.left, r.bottom), max(1f, fw * 0.18f))
        drawLine(Color.Black.copy(alpha = 0.25f), Offset(r.left, r.bottom), r.bottomRight, max(1f, fw * 0.18f))
        drawLine(Color.Black.copy(alpha = 0.25f), Offset(r.right, r.top), r.bottomRight, max(1f, fw * 0.18f))
        // Mat and the artwork.
        val mat = Rect(r.left + fw, r.top + fw, r.right - fw, r.bottom - fw)
        drawRect(p.mat, mat.topLeft, mat.size)
        val mw = mat.width * 0.12f
        val art = Rect(mat.left + mw, mat.top + mw, mat.right - mw, mat.bottom - mw)
        drawRect(p.moldDark.copy(alpha = 0.5f), Offset(art.left - 1f, art.top - 1f), Size(art.width + 2f, art.height + 2f), style = Stroke(1f))
        val img = works.getOrNull(i)
        if (img != null) {
            val s = min(art.width / img.width, art.height / img.height)
            val dw = img.width * s
            val dh = img.height * s
            drawRect(Color.White, art.topLeft, art.size)
            drawImage(
                img,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((art.center.x - dw / 2f).roundToInt(), (art.center.y - dh / 2f).roundToInt()),
                dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.Medium,
            )
        } else {
            // An empty linen canvas, waiting for a work.
            drawRect(p.canvas, art.topLeft, art.size)
            val rnd = Random(i + 1)
            repeat(18) {
                val y = art.top + rnd.nextFloat() * art.height
                drawLine(p.moldDark.copy(alpha = 0.12f), Offset(art.left, y), Offset(art.right, y), 1f)
            }
        }
    }
    // Brass picture light over the main work.
    val main = L.frames[0]
    val barW = main.width * 0.55f
    val armY = main.top - main.height * 0.10f
    val glow = if (p.lampOn) Color(0x66FFD596) else Color(0x22FFF2D6)
    // A round pool of light (a circle, so it never ends in a hard edge).
    val glowR = main.height * 0.8f
    val glowC = Offset(main.center.x, armY + glowR * 0.25f)
    drawCircle(Brush.radialGradient(listOf(glow, glow.copy(alpha = glow.alpha * 0.4f), Color.Transparent), glowC, glowR), glowR, glowC)
    drawLine(p.brassDark, Offset(main.center.x, main.top - main.height * 0.02f), Offset(main.center.x, armY), main.width * 0.025f)
    drawRoundRect(p.brass, Offset(main.center.x - barW / 2f, armY - main.height * 0.018f), Size(barW, main.height * 0.04f), CornerRadius(main.height * 0.02f))
    drawRect(p.brassDark, Offset(main.center.x - barW / 2f, armY + main.height * 0.012f), Size(barW, main.height * 0.008f))
}

private fun DrawScope.drawConsole(p: AtelierPalette, L: SceneLayout) {
    val c = L.console
    val top = c.top
    val slab = L.unit * 0.018f
    val apron = L.unit * 0.035f
    val legW = L.unit * 0.014f
    // Shadow on the floor.
    val castX = if (p.night) 0f else L.unit * 0.04f
    softShadow(Offset(c.center.x + castX, c.bottom), c.width * 0.6f, L.unit * 0.03f, 0.30f)
    // Contact shadow on the wall behind the table top.
    drawRect(
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), c.top, c.top + L.unit * 0.08f),
        Offset(c.left + castX * 0.5f, c.top), Size(c.width, L.unit * 0.08f),
    )
    // Back legs, then apron and front legs (tapered, with brass sabots).
    for (x in listOf(c.left + c.width * 0.08f, c.right - c.width * 0.08f - legW)) {
        drawRect(p.woodDark, Offset(x, top + slab), Size(legW * 0.8f, c.bottom - top - slab - L.unit * 0.01f))
    }
    drawRect(p.wood, Offset(c.left + c.width * 0.02f, top + slab), Size(c.width * 0.96f, apron))
    drawRect(p.woodDark, Offset(c.left + c.width * 0.02f, top + slab + apron * 0.82f), Size(c.width * 0.96f, apron * 0.18f))
    drawRect(p.brass.copy(alpha = 0.8f), Offset(c.center.x - c.width * 0.04f, top + slab + apron * 0.4f), Size(c.width * 0.08f, apron * 0.12f))
    for (x in listOf(c.left + c.width * 0.03f, c.right - c.width * 0.03f - legW)) {
        drawPath(poly(Offset(x, top + slab), Offset(x + legW, top + slab), Offset(x + legW * 0.78f, c.bottom), Offset(x + legW * 0.22f, c.bottom)), p.wood)
        drawRect(p.brass, Offset(x + legW * 0.18f, c.bottom - L.unit * 0.012f), Size(legW * 0.64f, L.unit * 0.012f))
    }
    // Marble top.
    drawRect(p.marble, Offset(c.left, top), Size(c.width, slab))
    drawRect(p.marbleVein.copy(alpha = 0.8f), Offset(c.left, top + slab * 0.72f), Size(c.width, slab * 0.28f))
    drawLine(p.marbleVein.copy(alpha = 0.6f), Offset(c.left + c.width * 0.2f, top + slab * 0.3f), Offset(c.left + c.width * 0.42f, top + slab * 0.55f), 1f)

    val u = L.unit
    // Books, stacked, with a brass paperweight.
    var stackY = top
    val bx = c.left + c.width * 0.10f
    p.books.forEachIndexed { i, col ->
        val bw = c.width * (0.26f - i * 0.025f)
        val bh = u * (0.016f + (i % 2) * 0.005f)
        val x = bx + (i % 2) * c.width * 0.015f
        drawRect(col, Offset(x, stackY - bh), Size(bw, bh))
        drawRect(Color(0xFFF2EADB), Offset(x + bw * 0.04f, stackY - bh * 0.78f), Size(bw * 0.93f, bh * 0.56f))
        drawRect(col, Offset(x, stackY - bh), Size(bw * 0.06f, bh))
        stackY -= bh
    }
    drawCircle(p.brass, u * 0.012f, Offset(bx + c.width * 0.08f, stackY - u * 0.012f))

    // Vase of seasonal flowers.
    val vx = c.left + c.width * (if (L.portrait) 0.86f else 0.55f)
    val vh = u * 0.07f
    val vw = u * 0.05f
    val vase = Path().apply {
        moveTo(vx - vw * 0.25f, top - vh)
        cubicTo(vx - vw * 0.2f, top - vh * 0.75f, vx - vw * 0.65f, top - vh * 0.55f, vx - vw * 0.5f, top - vh * 0.2f)
        lineTo(vx - vw * 0.3f, top)
        lineTo(vx + vw * 0.3f, top)
        lineTo(vx + vw * 0.5f, top - vh * 0.2f)
        cubicTo(vx + vw * 0.65f, top - vh * 0.55f, vx + vw * 0.2f, top - vh * 0.75f, vx + vw * 0.25f, top - vh)
        close()
    }
    val rnd = Random(21)
    val mouth = Offset(vx, top - vh)
    val spread = u * 0.075f
    repeat(9) {
        val a = (-PI / 2).toFloat() + (rnd.nextFloat() - 0.5f) * 1.6f
        val len = spread * (0.6f + rnd.nextFloat() * 0.5f)
        val tip = Offset(mouth.x + cos(a) * len, mouth.y + sin(a) * len)
        drawLine(p.stems, mouth, tip, max(1f, u * 0.0025f))
        val col = p.flowers[it % p.flowers.size]
        val r = u * (0.010f + rnd.nextFloat() * 0.006f)
        for (k in 0 until 5) {
            val pa = k * 2f * PI.toFloat() / 5f
            drawCircle(col, r * 0.62f, Offset(tip.x + cos(pa) * r * 0.55f, tip.y + sin(pa) * r * 0.55f))
        }
        drawCircle(lerp(col, Color.Black, 0.18f), r * 0.28f, tip)
    }
    drawPath(vase, Brush.horizontalGradient(listOf(p.urn, p.moldLight, p.urnShade), vx - vw * 0.6f, vx + vw * 0.6f))

    // Table lamp: a ginger-jar base and a pleated linen shade (lit at night).
    val lx = c.left + c.width * (if (L.portrait) 0.15f else 0.84f)
    val baseH = u * 0.06f
    val baseW = u * 0.045f
    drawOval(p.urnShade, Offset(lx - baseW / 2f, top - baseH), Size(baseW, baseH))
    drawOval(p.urn, Offset(lx - baseW * 0.42f, top - baseH * 0.95f), Size(baseW * 0.7f, baseH * 0.85f))
    drawLine(p.brass, Offset(lx, top - baseH), Offset(lx, top - baseH - u * 0.03f), max(1.5f, u * 0.004f))
    val shTop = top - baseH - u * 0.075f
    val shBot = top - baseH - u * 0.022f
    val shade = poly(Offset(lx - u * 0.032f, shTop), Offset(lx + u * 0.032f, shTop), Offset(lx + u * 0.055f, shBot), Offset(lx - u * 0.055f, shBot))
    drawPath(shade, if (p.lampOn) p.shade else p.curtain)
    clipPath(shade) {
        for (k in -6..6) drawLine(p.curtainShade.copy(alpha = 0.5f), Offset(lx + k * u * 0.0055f, shTop), Offset(lx + k * u * 0.009f, shBot), 1f)
    }
}

private fun DrawScope.drawOlive(p: AtelierPalette, L: SceneLayout) {
    val b = L.oliveBase
    val h = L.oliveH
    val potH = h * 0.26f
    val potW = h * 0.24f
    softShadow(Offset(b.x + (if (p.night) 0f else potW * 0.35f), b.y), potW * 0.85f, potH * 0.12f, 0.34f)
    // Trunk.
    val trunkTop = b.y - potH - h * 0.45f
    val tw = h * 0.025f
    drawLine(p.woodDark, Offset(b.x, b.y - potH * 0.9f), Offset(b.x - h * 0.03f, b.y - potH - h * 0.2f), tw, StrokeCap.Round)
    drawLine(p.woodDark, Offset(b.x - h * 0.03f, b.y - potH - h * 0.2f), Offset(b.x + h * 0.02f, trunkTop), tw * 0.8f, StrokeCap.Round)
    drawLine(p.woodDark, Offset(b.x - h * 0.03f, b.y - potH - h * 0.22f), Offset(b.x - h * 0.13f, trunkTop + h * 0.12f), tw * 0.55f, StrokeCap.Round)
    drawLine(p.woodDark, Offset(b.x + h * 0.0f, b.y - potH - h * 0.32f), Offset(b.x + h * 0.14f, trunkTop + h * 0.08f), tw * 0.5f, StrokeCap.Round)
    // Silvery leaves in a few loose clusters.
    val rnd = Random(13)
    val clusters = listOf(
        Offset(b.x + h * 0.02f, trunkTop - h * 0.02f), Offset(b.x - h * 0.14f, trunkTop + h * 0.10f),
        Offset(b.x + h * 0.15f, trunkTop + h * 0.06f), Offset(b.x - h * 0.03f, trunkTop + h * 0.13f),
    )
    val leafL = h * 0.05f
    clusters.forEach { cc ->
        repeat(60) {
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val dist = sqrt(rnd.nextFloat()) * h * 0.12f
            val pos = Offset(cc.x + cos(a) * dist, cc.y + sin(a) * dist * 0.8f)
            val col = when (rnd.nextInt(3)) { 0 -> p.oliveDark; 1 -> p.olive; else -> lerp(p.olive, Color.White, 0.25f) }
            withTransform({ rotate(rnd.nextFloat() * 180f, pos) }) {
                drawOval(col, Offset(pos.x - leafL / 2f, pos.y - leafL * 0.14f), Size(leafL, leafL * 0.28f))
            }
        }
    }
    // Stone urn with a rolled rim and a foot.
    val top = b.y - potH
    val urn = Path().apply {
        moveTo(b.x - potW * 0.5f, top + potH * 0.08f)
        cubicTo(b.x - potW * 0.52f, top + potH * 0.5f, b.x - potW * 0.3f, top + potH * 0.78f, b.x - potW * 0.2f, top + potH * 0.82f)
        lineTo(b.x - potW * 0.28f, b.y)
        lineTo(b.x + potW * 0.28f, b.y)
        lineTo(b.x + potW * 0.2f, top + potH * 0.82f)
        cubicTo(b.x + potW * 0.3f, top + potH * 0.78f, b.x + potW * 0.52f, top + potH * 0.5f, b.x + potW * 0.5f, top + potH * 0.08f)
        close()
    }
    drawPath(urn, Brush.horizontalGradient(listOf(p.urnShade, p.urn, p.moldLight, p.urn, p.urnShade), b.x - potW * 0.55f, b.x + potW * 0.55f))
    drawRoundRect(p.urn, Offset(b.x - potW * 0.56f, top), Size(potW * 1.12f, potH * 0.11f), CornerRadius(potH * 0.05f))
    drawRect(p.urnShade, Offset(b.x - potW * 0.5f, top + potH * 0.09f), Size(potW, potH * 0.02f))
    drawRect(p.urnShade.copy(alpha = 0.6f), Offset(b.x - potW * 0.31f, b.y - potH * 0.06f), Size(potW * 0.62f, potH * 0.06f))
}

private fun DrawScope.drawEasel(p: AtelierPalette, L: SceneLayout) {
    val e = L.easel
    val c = L.easelCanvas
    val s = e.width * 0.04f
    val top = Offset(e.center.x, e.top)
    softShadow(Offset(e.center.x + (if (p.night) 0f else e.width * 0.25f), e.bottom), e.width * 0.65f, e.height * 0.035f, 0.30f)
    // Back leg first, then the two front legs spreading from the head.
    drawLine(p.woodDark, Offset(top.x, top.y + e.height * 0.05f), Offset(e.center.x + e.width * 0.05f, e.bottom - e.height * 0.05f), s * 0.8f, StrokeCap.Round)
    drawLine(p.wood, Offset(top.x - s * 0.3f, top.y + s), Offset(e.left + e.width * 0.04f, e.bottom), s, StrokeCap.Round)
    drawLine(p.wood, Offset(top.x + s * 0.3f, top.y + s), Offset(e.right - e.width * 0.04f, e.bottom), s, StrokeCap.Round)
    // Cross brace low between the front legs.
    val braceY = e.top + e.height * 0.82f
    val spreadAt = { y: Float -> (y - e.top) / e.height * (e.width * 0.46f) }
    drawLine(p.woodDark, Offset(e.center.x - spreadAt(braceY), braceY), Offset(e.center.x + spreadAt(braceY), braceY), s * 0.6f, StrokeCap.Round)
    // The canvas on its ledge, with the stretcher edge showing on the right.
    val edge = c.width * 0.035f
    drawRect(Color.Black.copy(alpha = 0.16f), Offset(c.left + edge, c.top + edge), c.size)
    drawRect(lerp(p.canvas, Color.Black, 0.12f), Offset(c.right, c.top + edge * 0.4f), Size(edge, c.height - edge * 0.4f))
    drawRect(p.canvas, c.topLeft, c.size)
    drawRect(
        Brush.linearGradient(listOf(Color.White.copy(alpha = if (p.night) 0f else 0.25f), Color.Black.copy(alpha = 0.07f)), c.topLeft, c.bottomRight),
        c.topLeft, c.size,
    )
    drawRect(p.moldDark.copy(alpha = 0.35f), c.topLeft, c.size, style = Stroke(max(1f, edge * 0.15f)))
    // The mast in front, a clamp holding the top edge, and the ledge with a few brushes.
    drawLine(lerp(p.wood, Color.White, 0.08f), Offset(top.x, top.y - s * 0.5f), Offset(top.x, c.top), s * 1.1f, StrokeCap.Round)
    drawLine(lerp(p.wood, Color.White, 0.08f), Offset(top.x, c.bottom), Offset(top.x, e.bottom - e.height * 0.1f), s * 1.1f, StrokeCap.Round)
    drawRoundRect(p.woodDark, Offset(top.x - s * 2f, c.top - s * 0.8f), Size(s * 4f, s * 1.3f), CornerRadius(s * 0.3f))
    drawRect(p.wood, Offset(c.left - s * 1.5f, c.bottom), Size(c.width + s * 3, s * 1.4f))
    drawRect(p.woodDark, Offset(c.left - s * 1.5f, c.bottom + s * 1.4f), Size(c.width + s * 3, s * 0.5f))
    listOf(p.books[1], p.brass, p.books[0]).forEachIndexed { i, col ->
        val bx = c.left + c.width * (0.60f + i * 0.09f)
        drawLine(col, Offset(bx, c.bottom - s * 0.1f), Offset(bx + c.width * 0.14f, c.bottom - s * 0.8f), s * 0.45f, StrokeCap.Round)
    }
}

/** Warm lamplight pooling on the wall and floor at night. */
private fun DrawScope.drawNightGlow(p: AtelierPalette, L: SceneLayout) {
    if (!p.lampOn) return
    val u = L.unit
    val lx = L.console.left + L.console.width * (if (L.portrait) 0.15f else 0.84f)
    val ly = L.console.top - u * 0.11f
    val r = u * 0.55f
    drawCircle(Brush.radialGradient(listOf(p.lampGlow, Color.Transparent), Offset(lx, ly), r), r, Offset(lx, ly))
}

// ---------------------------------------------------------------- Drifting petals, leaves, snow and fireflies

/** Drawn on its own layer over the doors so only this part redraws while it moves. */
fun DrawScope.drawDrift(p: AtelierPalette, L: SceneLayout, t: Float) {
    if (p.drift == Drift.NONE) return
    val d = L.door
    clipPath(L.doorPath(d.width * 0.03f)) {
        val rnd = Random(77)
        val count = when (p.drift) { Drift.SNOW -> 46; Drift.FIREFLIES -> 16; Drift.PETALS -> 16; else -> 10 }
        repeat(count) {
            val sx = rnd.nextFloat()
            val speed = 0.03f + rnd.nextFloat() * 0.05f
            val phase = rnd.nextFloat()
            val size = d.width * (0.008f + rnd.nextFloat() * 0.012f)
            when (p.drift) {
                Drift.FIREFLIES -> {
                    val fx = d.left + d.width * (sx + 0.06f * sin(t * 0.4f + phase * 9f))
                    val fy = L.horizonY + (d.bottom - L.horizonY) * (0.1f + 0.7f * rnd.nextFloat()) + d.height * 0.03f * cos(t * 0.5f + phase * 7f)
                    val pulse = (0.5f + 0.5f * sin(t * 2f + phase * 20f)).coerceIn(0f, 1f)
                    drawCircle(Brush.radialGradient(listOf(p.driftColor.copy(alpha = 0.55f * pulse), Color.Transparent), Offset(fx, fy), size * 4f), size * 4f, Offset(fx, fy))
                    drawCircle(p.driftColor.copy(alpha = 0.4f + 0.6f * pulse), size * 0.6f, Offset(fx, fy))
                }
                else -> {
                    val prog = (t * speed + phase) % 1f
                    val fy = d.top + (d.height + size * 4) * prog - size * 2
                    val sway = if (p.drift == Drift.SNOW) 0.02f else 0.05f
                    val fx = d.left + d.width * (sx + sway * sin(t * 0.8f + phase * 12f)) + (if (p.drift == Drift.SNOW) 0f else d.width * 0.15f * prog)
                    if (p.drift == Drift.SNOW) {
                        drawCircle(p.driftColor.copy(alpha = 0.9f), size * 0.45f, Offset(fx, fy))
                    } else {
                        val big = if (p.drift == Drift.LEAVES) 1.6f else 1f
                        withTransform({ rotate((t * 60f + phase * 360f) % 360f, Offset(fx, fy)) }) {
                            drawOval(p.driftColor, Offset(fx - size * big, fy - size * 0.45f * big), Size(size * 2 * big, size * 0.9f * big))
                        }
                    }
                }
            }
        }
    }
}

/** The gallery wall: the same ivory boiserie, in tall panels, washed by soft light from above. */
fun DrawScope.drawGalleryWall(p: AtelierPalette) {
    val w = size.width
    val h = size.height
    val unit = min(w, h)
    drawRect(Brush.verticalGradient(listOf(p.wallTop, p.wallBottom)))
    val sw = max(1.5f, unit * 0.0035f)
    val crown = unit * 0.035f
    val bay = unit * 0.36f
    val n = max(2, (w / bay).roundToInt())
    val bw = w / n
    val m = bw * 0.09f
    for (i in 0 until n) molding(p, Rect(i * bw + m, crown + m, (i + 1) * bw - m, h + m * 4f), sw)
    drawRect(p.trim, size = Size(w, crown))
    drawRect(p.moldLight, Offset(0f, crown * 0.25f), Size(w, sw))
    drawRect(p.moldDark, Offset(0f, crown * 0.62f), Size(w, sw))
    drawRect(
        Brush.verticalGradient(listOf(p.moldDark.copy(alpha = 0.35f), Color.Transparent), crown, crown * 1.8f),
        Offset(0f, crown), Size(w, crown * 0.8f),
    )
    val wash = if (p.lampOn) Color(0x33FFC98A) else Color(0x40FFFFFF)
    drawRect(Brush.verticalGradient(listOf(wash, Color.Transparent), crown, h * 0.5f), Offset(0f, crown), Size(w, h * 0.5f))
}
