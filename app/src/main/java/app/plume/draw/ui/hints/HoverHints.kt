package app.plume.draw.ui.hints

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The one name shown at a time while a pen (or mouse) hovers over a button. */
class HoverHintState(internal val root: View) {
    var label by mutableStateOf<String?>(null)
        private set
    var anchor by mutableStateOf(Rect.Zero)
        private set
    private var owner: Any? = null

    fun show(key: Any, text: String, at: Rect) {
        owner = key
        anchor = at
        label = text
    }

    fun hide(key: Any) {
        if (owner === key) {
            owner = null
            label = null
        }
    }
}

val LocalHoverHints = staticCompositionLocalOf<HoverHintState?> { null }

/**
 * Shows [label] above this element while a pen or mouse hovers over it without touching.
 * Fingers cannot hover, so touch use is unchanged. Does nothing inside dialogs and menus
 * (they are separate windows), where the names are already written out.
 */
fun Modifier.hoverHint(label: String?): Modifier = composed {
    val state = LocalHoverHints.current
    val view = LocalView.current
    if (state == null || label.isNullOrBlank() || view.rootView !== state.root) return@composed Modifier
    val key = remember { Any() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    DisposableEffect(Unit) { onDispose { state.hide(key) } }
    Modifier
        .onGloballyPositioned { bounds = it.boundsInRoot() }
        .pointerInput(label) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val hovering = e.changes.any { it.type == PointerType.Stylus || it.type == PointerType.Mouse || it.type == PointerType.Eraser }
                    when (e.type) {
                        PointerEventType.Enter, PointerEventType.Move -> if (hovering && e.changes.none { it.pressed }) state.show(key, label, bounds)
                        PointerEventType.Exit, PointerEventType.Press -> state.hide(key)
                        else -> Unit
                    }
                }
            }
        }
}

/** Drop-in for Material's Icon: an icon with a name also shows that name on pen hover. */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier.hoverHint(contentDescription), tint)
}

@Composable
fun Icon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    androidx.compose.material3.Icon(painter, contentDescription, modifier.hoverHint(contentDescription), tint)
}

/** Wraps the app: holds the hover state and draws the name tag above everything. */
@Composable
fun HoverHintHost(content: @Composable () -> Unit) {
    val view = LocalView.current
    val state = remember(view) { HoverHintState(view.rootView) }
    CompositionLocalProvider(LocalHoverHints provides state) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            content()
            val label = state.label
            // A short pause, so passing over buttons does not flash names.
            var shown by remember { mutableStateOf<String?>(null) }
            var lastText by remember { mutableStateOf("") }
            LaunchedEffect(label) {
                if (label == null) shown = null else { delay(220); shown = label; lastText = label }
            }
            var size by remember { mutableStateOf(IntSize.Zero) }
            val density = LocalDensity.current
            val gap = with(density) { 8.dp.toPx() }
            val maxW = constraints.maxWidth
            val a = state.anchor
            val x = (a.center.x - size.width / 2f).coerceIn(4f, (maxW - size.width - 4f).coerceAtLeast(4f))
            val y = if (a.top - size.height - gap > 0f) a.top - size.height - gap else a.bottom + gap
            AnimatedVisibility(
                visible = shown != null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(90)),
                modifier = Modifier.offset { IntOffset(x.toInt(), y.toInt()) }.onSizeChanged { size = it },
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shape = RoundedCornerShape(8.dp),
                    shadowElevation = 4.dp,
                ) {
                    // "Name\nWhat it does": the name stands out, the description is smaller and quieter.
                    val text = shown ?: lastText
                    val title = text.substringBefore('\n')
                    val detail = text.substringAfter('\n', "")
                    Column(Modifier.widthIn(max = 260.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (detail.isNotEmpty()) {
                            Text(detail, fontSize = 11.sp, lineHeight = 14.sp, color = LocalContentColor.current.copy(alpha = 0.72f))
                        }
                    }
                }
            }
        }
    }
}
