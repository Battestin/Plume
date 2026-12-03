package app.plume.draw.ui.atelier

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
 * The atelier, drawn to fit the screen. Tapping the wall opens the gallery and tapping
 * the easel starts a new canvas. Both also have accessible buttons on top of the drawing,
 * and the screen around it has labeled buttons too, so nothing depends on finding the
 * right spot in the picture.
 */
@Composable
fun AtelierView(
    p: AtelierPalette,
    works: List<ImageBitmap?>,
    galleryLabel: String,
    easelLabel: String,
    onOpenGallery: () -> Unit,
    onNewCanvas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val openGallery by rememberUpdatedState(onOpenGallery)
    val newCanvas by rememberUpdatedState(onNewCanvas)
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val layout = remember(w, h) { SceneLayout(w, h) }
        val floor = remember(layout) { buildHerringbone(layout) }
        // Own layers, so the drifting petals redraw without repainting the whole room.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(layout) {
                    detectTapGestures { o ->
                        when {
                            layout.easel.contains(o) -> newCanvas()
                            layout.isWall(o) -> openGallery()
                        }
                    }
                },
        ) { drawAtelier(p, layout, floor, works) }
        if (p.drift != Drift.NONE) {
            val time by rememberSceneClock(!reduceMotion)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawDrift(p, layout, time) }
        }
        HotSpot(layout.galleryArea, galleryLabel) { openGallery() }
        HotSpot(layout.easel, easelLabel) { newCanvas() }
    }
}

/** An invisible button over part of the drawing, with a soft glow while pressed. */
@Composable
private fun HotSpot(r: Rect, label: String, onClick: () -> Unit) {
    val density = LocalDensity.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size = with(density) { androidx.compose.ui.unit.DpSize(r.width.toDp(), r.height.toDp()) }
    Box(
        Modifier
            .offset { IntOffset(r.left.toInt(), r.top.toInt()) }
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (pressed) Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent))
                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
            )
            .semantics { contentDescription = label }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
    )
}
