package app.plume.draw.ui.editor

import androidx.compose.ui.platform.LocalLayoutDirection
import app.plume.draw.ui.SafeArea
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.VerticalSplit
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.plume.draw.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The reference picture with its own pinch zoom and pan. With the eyedropper tool,
 * tapping it picks a color from the picture.
 */
@Composable
fun ReferenceImage(c: EditorController, bitmap: Bitmap, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var ox by remember(bitmap) { mutableFloatStateOf(0f) }
    var oy by remember(bitmap) { mutableFloatStateOf(0f) }
    val controller by rememberUpdatedState(c)
    val description = stringResource(R.string.reference_desc)
    val measurer = rememberTextMeasurer()
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF2A2A2A))
            .semantics { contentDescription = description }
            .pointerInput(bitmap) {
                detectTransformGestures { centroid, pan, z, _ ->
                    val nz = (zoom * z).coerceIn(1f, 12f)
                    val f = nz / zoom
                    ox = centroid.x - (centroid.x - ox) * f + pan.x
                    oy = centroid.y - (centroid.y - oy) * f + pan.y
                    zoom = nz
                }
            }
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = { zoom = 1f; ox = 0f; oy = 0f },
                    onTap = { tap ->
                        val cc = controller
                        val s0 = min(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat())
                        val dx = (size.width - bitmap.width * s0) / 2f
                        val dy = (size.height - bitmap.height * s0) / 2f
                        val qx = (tap.x - ox) / zoom
                        val qy = (tap.y - oy) / zoom
                        val ix = ((qx - dx) / s0).toInt()
                        val iy = ((qy - dy) / s0).toInt()
                        if (cc.tool == Tool.EYEDROPPER && ix in 0 until bitmap.width && iy in 0 until bitmap.height) {
                            cc.setColor(bitmap.getPixel(ix, iy))
                            cc.showHud(HudKind.DONE, R.string.hud_color_picked, "#" + hex(cc.primaryColor))
                        }
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s0 = min(size.width / bitmap.width, size.height / bitmap.height)
            val w = bitmap.width * s0
            val h = bitmap.height * s0
            withTransform({
                translate(ox, oy)
                scale(zoom, zoom, Offset.Zero)
            }) {
                translate((size.width - w) / 2f, (size.height - h) / 2f) {
                    drawImage(image, dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                    // The same copy grid as on the canvas, over the matching part of the picture.
                    val g = if (c.copyGridOn) c.copyGridOnReference() else null
                    if (g != null) {
                        val cols = c.copyGridCols.coerceIn(1, 26)
                        val rows = c.copyGridRows.coerceIn(1, 50)
                        val left = g.left * s0
                        val top = g.top * s0
                        val gw = g.width() * s0
                        val gh = g.height() * s0
                        for (pass in 0..1) {
                            val color = if (pass == 0) Color.White.copy(alpha = 0.6f) else Color(0xCC1E1E1E)
                            val stroke = (if (pass == 0) 3.dp.toPx() else 1.2.dp.toPx()) / zoom
                            for (i in 0..cols) {
                                val x = left + gw * i / cols
                                drawLine(color, Offset(x, top), Offset(x, top + gh), stroke)
                            }
                            for (j in 0..rows) {
                                val y = top + gh * j / rows
                                drawLine(color, Offset(left, y), Offset(left + gw, y), stroke)
                            }
                        }
                        if (gw / cols * zoom >= 30.dp.toPx() && gh / rows * zoom >= 20.dp.toPx()) {
                            val style = TextStyle(
                                color = Color(0xFF1E1E1E),
                                fontSize = (10f / zoom).sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = Shadow(Color.White, Offset.Zero, 6f),
                            )
                            val pad = 3.dp.toPx() / zoom
                            for (i in 0 until cols) for (j in 0 until rows) {
                                drawText(
                                    measurer, "${'A' + i}${j + 1}",
                                    topLeft = Offset(left + gw * i / cols + pad, top + gh * j / rows + pad),
                                    style = style,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Header shared by the floating window and the split pane. */
@Composable
private fun ReferenceHeader(
    c: EditorController,
    onReplace: () -> Unit,
    dragModifier: Modifier,
    split: Boolean,
) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(dragModifier.weight(1f).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!split) Icon(Icons.Outlined.DragIndicator, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.reference),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
                maxLines = 1,
            )
        }
        IconButton(onClick = onReplace) { Icon(Icons.Outlined.Image, contentDescription = stringResource(R.string.replace_reference)) }
        // Copying aids: light table and copy grid.
        Box {
            var open by remember { mutableStateOf(false) }
            IconButton(onClick = { open = true }) { Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.copy_aids)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.light_table)) },
                    leadingIcon = { if (c.traceOn) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { open = false; c.setTrace(!c.traceOn) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.copy_grid)) },
                    leadingIcon = { if (c.copyGridOn) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { open = false; c.setCopyGrid(!c.copyGridOn) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.copy_aids_settings)) },
                    onClick = { open = false; c.panel = Panel.ASSIST },
                )
            }
        }
        IconButton(onClick = {
            c.referenceMode = if (split) ReferenceMode.FLOATING else ReferenceMode.SPLIT
        }) {
            Icon(
                if (split) Icons.Outlined.OpenInFull else Icons.Outlined.VerticalSplit,
                contentDescription = stringResource(if (split) R.string.reference_float else R.string.reference_split),
            )
        }
        if (!split) {
            IconButton(onClick = { c.refMinimized = true }) {
                Icon(Icons.Outlined.Minimize, contentDescription = stringResource(R.string.reference_minimize))
            }
        }
        IconButton(onClick = { c.referenceMode = ReferenceMode.HIDDEN }) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.reference_hide))
        }
    }
}

/**
 * Floating, movable and resizable reference window. On small screens it starts small,
 * and it can be minimized to a round thumbnail that never covers much of the canvas.
 */
@Composable
fun BoxWithConstraintsScope.FloatingReference(c: EditorController, bitmap: Bitmap, onReplace: () -> Unit) {
    val density = LocalDensity.current
    val maxW = with(density) { maxWidth.toPx() }
    val maxH = with(density) { maxHeight.toPx() }
    val wide = maxWidth >= 600.dp
    // The window and the bubble always stay clear of the status bar, the navigation bar and the
    // cutout, so they can always be grabbed again (also after the screen turns).
    val safe = SafeArea.all
    val layoutDirection = LocalLayoutDirection.current
    val safeL = safe.getLeft(density, layoutDirection).toFloat()
    val safeR = safe.getRight(density, layoutDirection).toFloat()
    val safeT = safe.getTop(density).toFloat()
    val safeB = safe.getBottom(density).toFloat()
    val header = with(density) { 48.dp.toPx() }
    fun clampX(x: Float, w: Float) = x.coerceIn(safeL - w * 0.6f, (maxW - safeR - w * 0.4f).coerceAtLeast(safeL - w * 0.6f))
    fun clampY(y: Float) = y.coerceIn(safeT, (maxH - safeB - header).coerceAtLeast(safeT))
    if (c.refW < 0f) {
        // First placement: a third of the width on tablets, half on phones; top right, below the toolbar.
        val w = maxW * (if (wide) 0.3f else 0.5f)
        val h = (w * bitmap.height / bitmap.width + with(density) { 40.dp.toPx() }).coerceAtMost(maxH * 0.5f)
        c.refW = w; c.refH = h
        c.refX = maxW - safeR - w - with(density) { 16.dp.toPx() }
        c.refY = safeT + with(density) { 72.dp.toPx() }
    }
    val minSize = with(density) { 140.dp.toPx() }

    if (c.refMinimized) {
        val bubble = with(density) { 64.dp.toPx() }
        Surface(
            modifier = Modifier
                .offset {
                    IntOffset(
                        c.refX.coerceIn(safeL, (maxW - safeR - bubble).coerceAtLeast(safeL)).roundToInt(),
                        c.refY.coerceIn(safeT, (maxH - safeB - bubble).coerceAtLeast(safeT)).roundToInt(),
                    )
                }
                .size(64.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        c.refX = (c.refX + drag.x).coerceIn(safeL, (maxW - safeR - bubble).coerceAtLeast(safeL))
                        c.refY = (c.refY + drag.y).coerceIn(safeT, (maxH - safeB - bubble).coerceAtLeast(safeT))
                    }
                },
            shape = CircleShape,
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                img,
                contentDescription = stringResource(R.string.reference_restore),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape).clickable { c.refMinimized = false },
            )
        }
        return
    }

    Surface(
        modifier = Modifier
            .offset { IntOffset(clampX(c.refX, c.refW).roundToInt(), clampY(c.refY).roundToInt()) }
            .size(with(density) { c.refW.toDp() }, with(density) { c.refH.toDp() }),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 12.dp,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column {
            ReferenceHeader(
                c, onReplace,
                dragModifier = Modifier.pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        c.refX = clampX(clampX(c.refX, c.refW) + drag.x, c.refW)
                        c.refY = clampY(clampY(c.refY) + drag.y)
                    }
                },
                split = false,
            )
            Box(Modifier.fillMaxSize().padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
                ReferenceImage(c, bitmap, Modifier.fillMaxSize())
                // Resize handle in the corner.
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(32.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                c.refW = (c.refW + drag.x).coerceIn(minSize, maxW)
                                c.refH = (c.refH + drag.y).coerceIn(minSize, maxH)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.CloseFullscreen,
                        contentDescription = stringResource(R.string.reference_resize),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Reference as one side of a split screen (or the top on narrow screens). */
@Composable
fun ReferencePane(c: EditorController, bitmap: Bitmap, onReplace: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(8.dp)) {
            ReferenceHeader(c, onReplace, Modifier, split = true)
            ReferenceImage(c, bitmap, Modifier.fillMaxSize())
        }
    }
}

/** Draggable divider between the reference and the canvas. */
@Composable
fun SplitDivider(c: EditorController, horizontal: Boolean, totalPx: Float, referenceFirst: Boolean) {
    val sign = if (referenceFirst) 1f else -1f
    Box(
        Modifier
            .then(if (horizontal) Modifier.fillMaxWidth().height(14.dp) else Modifier.width(14.dp).fillMaxHeight())
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(totalPx) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val d = if (horizontal) drag.y else drag.x
                    c.refSplit = (c.refSplit + sign * d / totalPx).coerceIn(0.2f, 0.65f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(if (horizontal) Modifier.size(40.dp, 4.dp) else Modifier.size(4.dp, 40.dp))
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline),
        )
    }
}
