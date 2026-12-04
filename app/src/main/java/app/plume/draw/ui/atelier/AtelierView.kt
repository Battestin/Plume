package app.plume.draw.ui.atelier

import android.provider.Settings
import androidx.compose.foundation.Canvas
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
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawStudioOutside(p, layout) }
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
        ) { drawStudio(p, layout, canvas, work, crateWorks) }
        // A soft glow on what is being pressed (on its own layer, so the room is not redrawn).
        if (pressed != StudioTarget.NONE && pressed != StudioTarget.GLASS) {
            Canvas(Modifier.fillMaxSize()) {
                val c = layout.labelFor(pressed, canvas)
                val r = layout.scale(3f) * 0.35f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.25f), Color.Transparent), c, r), r, c)
            }
        }
        if (showLabels) {
            SceneHints(
                p,
                listOf(
                    layout.labelFor(StudioTarget.TABLE, canvas) to labels.tableShort,
                    layout.labelFor(StudioTarget.BRUSHES, canvas) to labels.brushesShort,
                    layout.labelFor(StudioTarget.EASEL, canvas) to labels.easelShort,
                    layout.labelFor(StudioTarget.CRATE, canvas) to labels.crateShort,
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

/**
 * Small, quiet labels on the things that can be tapped. They are only hints: the picture
 * and the buttons in the title bar work without them. Invisible to screen readers (the
 * accessible buttons already say the same).
 */
@Composable
internal fun SceneHints(p: AtelierPalette, items: List<Pair<Offset, String>>) {
    Layout(
        content = {
            items.forEach { (_, text) ->
                Surface(
                    color = p.placard.copy(alpha = 0.80f),
                    contentColor = p.ink,
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = 1.dp,
                    modifier = Modifier.clearAndSetSemantics { },
                ) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(p.oak))
                        Text(text, fontSize = 11.sp, letterSpacing = 0.3.sp, modifier = Modifier.padding(start = 5.dp), maxLines = 1)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, pl ->
                val at = items[i].first
                val x = (at.x - pl.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - pl.width).coerceAtLeast(0))
                val y = (at.y - pl.height / 2f).roundToInt().coerceIn(0, (constraints.maxHeight - pl.height).coerceAtLeast(0))
                pl.place(x, y)
            }
        }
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
