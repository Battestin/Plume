package app.plume.draw.ui.atelier

import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.translate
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

/**
 * The atelier, drawn to fit the screen under a ceiling band of [topInset] (where the title
 * and buttons sit). Only the things themselves react to a tap: the wall opens the gallery,
 * the easel starts a new canvas and the window shows the garden outside. Each also has an
 * accessible button, and the bar at the top has labeled buttons too, so nothing depends
 * on finding the right spot in the picture.
 *
 * The room is drawn in two kept layers (behind and in front of the doors), with whatever
 * drifts past the window in between, so only that small part redraws while it moves.
 * When [animate] is false (or animations are off in the system), nothing moves at all.
 */
@Composable
fun AtelierView(
    p: AtelierPalette,
    works: List<ImageBitmap?>,
    galleryLabel: String,
    easelLabel: String,
    windowLabel: String,
    topInset: Float,
    animate: Boolean,
    onOpenGallery: () -> Unit,
    onNewCanvas: () -> Unit,
    onOpenWindow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val openGallery by rememberUpdatedState(onOpenGallery)
    val newCanvas by rememberUpdatedState(onNewCanvas)
    val openWindow by rememberUpdatedState(onOpenWindow)
    BoxWithConstraints(modifier) {
        val fullW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val fullH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // The ceiling never takes more than a fifth of the screen.
        val top = topInset.coerceIn(0f, fullH * 0.2f)
        val layout = remember(fullW, fullH, top) { SceneLayout(fullW, fullH - top) }
        val floor = remember(layout) { buildHerringbone(layout) }
        var pressed by remember { mutableStateOf(SceneTarget.NONE) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawCeiling(p, fullW, top)
            translate(0f, top) { drawAtelierBack(p, layout) }
        }
        if (p.drift != Drift.NONE) {
            val time by rememberSceneClock(animate && !reduceMotion)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) { translate(0f, top) { drawDrift(p, layout, time) } }
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(layout, top) {
                    fun target(o: Offset) = layout.hit(Offset(o.x, o.y - top))
                    detectTapGestures(
                        onPress = { o ->
                            pressed = target(o)
                            tryAwaitRelease()
                            pressed = SceneTarget.NONE
                        },
                        onTap = { o ->
                            when (target(o)) {
                                SceneTarget.EASEL -> newCanvas()
                                SceneTarget.WALL -> openGallery()
                                SceneTarget.WINDOW -> openWindow()
                                SceneTarget.NONE -> Unit
                            }
                        },
                    )
                },
        ) { translate(0f, top) { drawAtelierFront(p, layout, floor, works) } }
        // A soft glow on what is being pressed (on its own layer, so the room is not redrawn).
        if (pressed != SceneTarget.NONE) {
            Canvas(Modifier.fillMaxSize()) {
                val glow = when (pressed) {
                    SceneTarget.EASEL -> layout.easelCanvas
                    SceneTarget.WINDOW -> layout.door
                    else -> layout.galleryArea
                }
                val c = Offset(glow.center.x, glow.center.y + top)
                val r = maxOf(glow.width, glow.height) * 0.6f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), c, r), r, c)
            }
        }
        SceneButton(layout.galleryArea, top, galleryLabel) { openGallery() }
        SceneButton(layout.easel, top, easelLabel) { newCanvas() }
        SceneButton(layout.door, top, windowLabel) { openWindow() }
    }
}

/**
 * An accessibility target over part of the drawing. It has no touch handling of its own,
 * so a tap in the picture is judged only by the shape that was actually touched.
 */
@Composable
private fun SceneButton(r: Rect, top: Float, label: String, onSelect: () -> Unit) {
    val density = LocalDensity.current
    val size = with(density) { DpSize(r.width.toDp(), r.height.toDp()) }
    Box(
        Modifier
            .offset { IntOffset(r.left.roundToInt(), (r.top + top).roundToInt()) }
            .size(size)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { onSelect(); true }
            },
    )
}
