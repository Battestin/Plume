package app.plume.draw.ui.atelier

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/** What each part of the classic atelier is called, for the small labels and for accessibility. */
class ClassicLabels(
    val wall: String,
    val easel: String,
    val window: String,
    val wallShort: String,
    val easelShort: String,
)

/**
 * The classic atelier: boiserie, French doors onto the garden, a wall of works on a wire
 * grid, a console and an easel. Drawn to fit below [topInset] (where the title bar sits),
 * with the ceiling above. The wall opens the gallery, the easel starts a new canvas and
 * the window shows the garden; furniture, the floor and the curtains do nothing.
 *
 * The room is kept in two layers (behind and in front of the doors), with whatever drifts
 * past the glass in between, so only that small part redraws while it moves.
 */
@Composable
fun ClassicAtelierView(
    p: AtelierPalette,
    works: List<ImageBitmap?>,
    labels: ClassicLabels,
    topInset: Float,
    animate: Boolean,
    showLabels: Boolean,
    onOpenGallery: () -> Unit,
    onNewCanvas: () -> Unit,
    onOpenWindow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val openGallery by rememberUpdatedState(onOpenGallery)
    val newCanvas by rememberUpdatedState(onNewCanvas)
    val openWindow by rememberUpdatedState(onOpenWindow)
    fun act(t: ClassicTarget) = when (t) {
        ClassicTarget.WALL -> openGallery()
        ClassicTarget.EASEL -> newCanvas()
        ClassicTarget.WINDOW -> openWindow()
        ClassicTarget.NONE -> Unit
    }
    BoxWithConstraints(modifier) {
        val fullW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val fullH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        // The ceiling never takes more than a fifth of the screen.
        val top = topInset.coerceIn(0f, fullH * 0.2f)
        val layout = remember(fullW, fullH, top) { SceneLayout(fullW, fullH - top) }
        val floor = remember(layout) { buildHerringbone(layout) }
        var pressed by remember { mutableStateOf(ClassicTarget.NONE) }
        val grain = rememberGrain()
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawClassicCeiling(p, fullW, top)
            translate(0f, top) { drawClassicBack(p, layout) }
        }
        if (p.drift != Drift.NONE) {
            val time by rememberSceneClock(animate && !reduceMotion)
            Canvas(Modifier.fillMaxSize().graphicsLayer()) { translate(0f, top) { drawClassicDrift(p, layout, time) } }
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
                            pressed = ClassicTarget.NONE
                        },
                        onTap = { o -> act(target(o)) },
                    )
                },
        ) {
            translate(0f, top) { drawClassicFront(p, layout, floor, works) }
            drawGrain(grain)
        }
        // A soft glow on what is being pressed (on its own layer, so the room is not redrawn).
        if (pressed == ClassicTarget.WALL || pressed == ClassicTarget.EASEL) {
            Canvas(Modifier.fillMaxSize()) {
                val area = if (pressed == ClassicTarget.EASEL) layout.easelCanvas else layout.galleryArea
                val c = Offset(area.center.x, area.center.y + top)
                val r = maxOf(area.width, area.height) * 0.6f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), c, r), r, c)
            }
        }
        fun moved(r: Rect) = Rect(r.left, r.top + top, r.right, r.bottom + top)
        if (showLabels) {
            val e = layout.easelCanvas
            SceneHints(
                p,
                listOf(
                    // A brass plaque on the wall, just above the wall of works on the left.
                    SceneHint(Offset(layout.grid.left + layout.grid.width * 0.14f, layout.grid.top + top - layout.unit * 0.03f), labels.wallShort, HintStyle.BRASS),
                    // A paper tag tucked on the easel's mast, below the canvas.
                    SceneHint(Offset(e.center.x + layout.unit * 0.012f, e.bottom + top + layout.unit * 0.07f), labels.easelShort, HintStyle.PAPER, 4f),
                ),
            )
        }
        SceneButton(moved(layout.galleryArea), labels.wall) { act(ClassicTarget.WALL) }
        SceneButton(moved(layout.easelCanvas), labels.easel) { act(ClassicTarget.EASEL) }
        SceneButton(moved(layout.door), labels.window) { act(ClassicTarget.WINDOW) }
    }
}
