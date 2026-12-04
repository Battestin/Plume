package app.plume.draw.ui.atelier

import app.plume.draw.ui.SafeArea
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.plume.draw.R
import app.plume.draw.ui.hints.Icon
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * What lies past the French doors: the garden, where Haru and Indi Maria play.
 * Tap a cat to see its name. The close button and Back both return to the atelier.
 */
@Composable
fun GardenView(p: AtelierPalette, animate: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onClose)
    val reduceMotion = rememberReduceMotion()
    val running = animate && !reduceMotion
    var tag by remember { mutableStateOf(GardenCat.NONE) }
    LaunchedEffect(tag) {
        if (tag != GardenCat.NONE) {
            delay(2600)
            tag = GardenCat.NONE
        }
    }
    val haru = stringResource(R.string.cat_haru)
    val indi = stringResource(R.string.cat_indi)
    val description = stringResource(R.string.garden_desc)
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val layout = remember(w, h) { GardenLayout(w, h) }
        val time by rememberSceneClock(running)
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .semantics { contentDescription = description }
                .pointerInput(layout) {
                    detectTapGestures { o ->
                        val hit = layout.hit(o)
                        if (hit != GardenCat.NONE) tag = hit
                    }
                },
        ) {
            // A still pose that reads well when nothing moves.
            drawGarden(p, layout, if (running) time + 0.4f else 0.4f)
        }
        CatButton(layout.indiArea, indi) { tag = GardenCat.INDI }
        CatButton(layout.haruArea, haru) { tag = GardenCat.HARU }
        if (tag != GardenCat.NONE) {
            val area = if (tag == GardenCat.HARU) layout.haruArea else layout.indiArea
            NameTag(if (tag == GardenCat.HARU) haru else indi, p, area)
        }
        Surface(
            color = p.placard.copy(alpha = 0.92f),
            contentColor = p.ink,
            shape = CircleShape,
            shadowElevation = 3.dp,
            modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(SafeArea.top).padding(12.dp),
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.garden_close)) }
        }
    }
}

/** A cat as an accessibility target; taps on the picture itself are handled by the canvas. */
@Composable
private fun CatButton(area: Rect, name: String, onSelect: () -> Unit) {
    val density = LocalDensity.current
    val size = with(density) { DpSize(area.width.toDp(), area.height.toDp()) }
    Box(
        Modifier
            .offset { IntOffset(area.left.roundToInt(), area.top.roundToInt()) }
            .size(size)
            .semantics {
                role = Role.Button
                contentDescription = name
                onClick { onSelect(); true }
            },
    )
}

/** The cat's name in a little tag above it, kept inside the screen. */
@Composable
private fun NameTag(name: String, p: AtelierPalette, area: Rect) {
    Layout(
        content = {
            Surface(
                color = p.placard.copy(alpha = 0.95f),
                contentColor = p.ink,
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 2.dp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(name, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints())
        val gap = 8.dp.roundToPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = (area.center.x - placeable.width / 2f).roundToInt()
                .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
            val y = (area.top - placeable.height - gap).roundToInt().coerceAtLeast(0)
            placeable.place(x, y)
        }
    }
}
