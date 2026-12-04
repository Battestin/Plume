package app.plume.draw.ui.atelier

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.plume.draw.engine.PaperTextures
import app.plume.draw.engine.PaperTexture
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/** True when the user has turned animations off in the system settings. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            .getOrDefault(false)
    }
}

/** Seconds since the scene appeared, ticking at about 30 frames a second while [running]. */
@Composable
fun rememberSceneClock(running: Boolean): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { t.floatValue = (it - start) / 1_000_000_000f }
            delay(33)
        }
    }
    return t
}

/** What each part of the studio is called, for the small labels and for accessibility. */
class StudioLabels(
    val table: String,
    val brushes: String,
    val easel: String,
    val crate: String,
    val window: String,
    val tableShort: String,
    val brushesShort: String,
    val easelShort: String,
    val crateShort: String,
)

/**
 * The studio, drawn to fit the screen; the title bar sits over the glass roof ([topInset]).
 * Only the things themselves react to a tap: the papers on the table start a new canvas,
 * the paints and brushes open the brush bench, the easel continues the latest artwork,
 * the crate under the table opens the gallery, and the glass shows the garden. Small
 * labels say so, and each also has an accessible button.
 *
 * The garden and the room are kept layers; only what drifts past the glass redraws.
 * When [animate] is false (or animations are off in the system), nothing moves at all.
 */
@Composable
fun AtelierView(
    p: AtelierPalette,
    work: ImageBitmap?,
    crateWorks: List<ImageBitmap?>,
    labels: StudioLabels,
    topInset: Float,
    animate: Boolean,
    showLabels: Boolean,
    onNewCanvas: () -> Unit,
    onBrushes: () -> Unit,
    onContinue: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenWindow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val newCanvas by rememberUpdatedState(onNewCanvas)
    val brushes by rememberUpdatedState(onBrushes)
    val continueWork by rememberUpdatedState(onContinue)
    val openGallery by rememberUpdatedState(onOpenGallery)
    val openWindow by rememberUpdatedState(onOpenWindow)
    fun act(t: StudioTarget) = when (t) {
        StudioTarget.TABLE -> newCanvas()
        StudioTarget.BRUSHES -> brushes()
        StudioTarget.EASEL -> continueWork()
        StudioTarget.CRATE -> openGallery()
        StudioTarget.GLASS -> openWindow()
        StudioTarget.NONE -> Unit
    }
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // The title bar never takes more than a fifth of the screen.
        val top = topInset.coerceIn(0f, h * 0.2f)
        val layout = remember(w, h, top) { StudioLayout(w, h, top) }
        // The canvas on the easel takes the shape of the artwork on it.
        val aspect = work?.let { it.width / it.height.toFloat().coerceAtLeast(1f) } ?: 0.8f
        val canvas = remember(layout, aspect) { layout.canvasRect(aspect) }
        var pressed by remember { mutableStateOf(StudioTarget.NONE) }
        // The garden is out of focus, as through a camera focused on the room: it is drawn
        // once at a quarter of the size and spread out softly (cheap, and it never redraws).
        val density = LocalDensity.current
        val outside = remember(layout, p) {
            val sw = (w / 4f).roundToInt().coerceAtLeast(1)
            val sh = (h / 4f).roundToInt().coerceAtLeast(1)
            ImageBitmap(sw, sh).also { img ->
                CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(img), Size(sw.toFloat(), sh.toFloat())) {
                    scale(sw / w, sh / h, pivot = Offset.Zero) { drawStudioOutside(p, layout) }
                }
            }
        }
        val grain = rememberGrain()
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawImage(outside, dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.High)
        }
        if (p.drift != Drift.NONE) {
            val time by rememberSceneClock(animate && !reduceMotion)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawStudioDrift(p, layout, time) }
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(layout, canvas) {
                    detectTapGestures(
                        onPress = { o ->
                            pressed = layout.hit(o, canvas)
                            tryAwaitRelease()
                            pressed = StudioTarget.NONE
                        },
                        onTap = { o -> act(layout.hit(o, canvas)) },
                    )
                },
        ) {
            drawStudio(p, layout, canvas, work, crateWorks)
            drawGrain(grain)
        }
        // A soft glow on what is being pressed (on its own layer, so the room is not redrawn).
        if (pressed != StudioTarget.NONE && pressed != StudioTarget.GLASS) {
            Canvas(Modifier.fillMaxSize()) {
                val c = when (pressed) {
                    StudioTarget.TABLE -> Offset((layout.paper[0].x + layout.paper[2].x) / 2f, (layout.paper[0].y + layout.paper[2].y) / 2f)
                    StudioTarget.BRUSHES -> layout.labelFor(StudioTarget.BRUSHES, canvas)
                    StudioTarget.EASEL -> canvas.center
                    else -> layout.crate.center
                }
                val r = layout.scale(3f) * 0.35f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent), c, r), r, c)
            }
        }
        if (showLabels) {
            SceneHints(
                p,
                listOf(
                    SceneHint(layout.labelFor(StudioTarget.TABLE, canvas), labels.tableShort, HintStyle.PAPER, -3f),
                    SceneHint(layout.labelFor(StudioTarget.BRUSHES, canvas), labels.brushesShort, HintStyle.BRASS),
                    SceneHint(layout.labelFor(StudioTarget.EASEL, canvas), labels.easelShort, HintStyle.BRASS),
                    SceneHint(layout.labelFor(StudioTarget.CRATE, canvas), labels.crateShort, HintStyle.WOOD),
                ),
            )
        }
        fun bounds(pts: List<Offset>) = Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
        val paperArea = bounds(layout.paper)
        val shelfArea = bounds(layout.shelfArea)
        SceneButton(paperArea, labels.table) { act(StudioTarget.TABLE) }
        SceneButton(shelfArea, labels.brushes) { act(StudioTarget.BRUSHES) }
        SceneButton(canvas, labels.easel) { act(StudioTarget.EASEL) }
        SceneButton(layout.crate, labels.crate) { act(StudioTarget.CRATE) }
        SceneButton(Rect(canvas.right, layout.wallTop, layout.cornerX * 0.85f, layout.tableFarY), labels.window) { act(StudioTarget.GLASS) }
    }
}

/** A fine grain over the room, so flat colors read as real surfaces (made once, in the background). */
@Composable
internal fun rememberGrain(): ImageBitmap? {
    val grain by produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.Default) { PaperTextures.tile(PaperTexture.FINE)?.asImageBitmap() }
    }
    return grain
}

internal fun DrawScope.drawGrain(grain: ImageBitmap?) {
    if (grain == null) return
    drawRect(ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)), alpha = 0.10f, blendMode = BlendMode.Multiply)
}

/** How a label is made, so it belongs to the thing it names. */
enum class HintStyle {
    /** A small engraved brass plaque, as on a gallery wall. */
    BRASS,
    /** A paper tag, as tucked on an easel or under a sheet. */
    PAPER,
    /** Letters burned into wood, as on a crate or a shelf. */
    WOOD,
}

/** A label: where its center goes, what it says, and how it is made. */
class SceneHint(val at: Offset, val text: String, val style: HintStyle, val tilt: Float = 0f)

/**
 * Small, quiet labels made as part of the room (a brass plaque, a paper tag, letters in
 * wood), each on the thing it names and never over an artwork. They are only hints: the
 * picture and the buttons in the title bar work without them. Invisible to screen readers
 * (the accessible buttons already say the same).
 */
@Composable
internal fun SceneHints(p: AtelierPalette, items: List<SceneHint>) {
    Layout(
        content = { items.forEach { HintLabel(p, it) } },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, pl ->
                val at = items[i].at
                val x = (at.x - pl.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - pl.width).coerceAtLeast(0))
                val y = (at.y - pl.height / 2f).roundToInt().coerceIn(0, (constraints.maxHeight - pl.height).coerceAtLeast(0))
                pl.place(x, y)
            }
        }
    }
}

@Composable
private fun HintLabel(p: AtelierPalette, h: SceneHint) {
    val base = Modifier.clearAndSetSemantics { }.rotate(h.tilt)
    when (h.style) {
        HintStyle.BRASS -> Box(
            base
                .shadow(1.dp, RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(lerp(p.brass, Color.White, 0.25f), p.brass, p.brassDark)), RoundedCornerShape(2.dp))
                .border(0.5.dp, p.brassDark, RoundedCornerShape(2.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                h.text.uppercase(), fontSize = 9.sp, letterSpacing = 1.4.sp, fontFamily = FontFamily.Serif,
                color = lerp(p.brassDark, Color.Black, 0.55f), maxLines = 1,
            )
        }
        HintStyle.PAPER -> Box(
            base
                .shadow(2.dp, RoundedCornerShape(1.dp))
                .background(Color(0xFFFBF6EA), RoundedCornerShape(1.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            // Handwritten in pencil.
            Text(h.text, fontSize = 11.sp, fontFamily = FontFamily.Cursive, color = Color(0xFF4A443C), maxLines = 1)
        }
        HintStyle.WOOD -> Text(
            h.text.uppercase(), fontSize = 10.sp, letterSpacing = 1.6.sp, fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold, color = Color(0xFF3B2614).copy(alpha = 0.72f), maxLines = 1,
            modifier = base.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

/**
 * An accessibility target over part of the drawing. It has no touch handling of its own,
 * so a tap in the picture is judged only by the shape that was actually touched.
 */
@Composable
internal fun SceneButton(r: Rect, label: String, onSelect: () -> Unit) {
    val density = LocalDensity.current
    val size = with(density) { DpSize(r.width.coerceAtLeast(1f).toDp(), r.height.coerceAtLeast(1f).toDp()) }
    Box(
        Modifier
            .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
            .size(size)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { onSelect(); true }
            },
    )
}
