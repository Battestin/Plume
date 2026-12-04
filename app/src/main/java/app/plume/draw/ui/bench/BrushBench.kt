package app.plume.draw.ui.bench

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.plume.draw.R
import app.plume.draw.engine.BrushStore
import app.plume.draw.engine.InputPoint
import app.plume.draw.engine.PaperTexture
import app.plume.draw.engine.PaperTextures
import app.plume.draw.engine.StrokeRenderer
import app.plume.draw.ui.atelier.AtelierPalette
import app.plume.draw.ui.editor.BrushSettingsFields
import app.plume.draw.ui.editor.HueTriangle
import app.plume.draw.ui.editor.SectionLabel
import app.plume.draw.ui.editor.brushName
import app.plume.draw.ui.editor.renderBrushPreview
import app.plume.draw.ui.editor.rememberHaptic
import app.plume.draw.ui.hints.Icon
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.plume.draw.engine.Brush as PlumeBrush

/** Paint pots on the bench: a full spectrum plus earth tones, white and black. */
private val pots = listOf(
    0xFF2D3142, 0xFFE4572E, 0xFFF3A712, 0xFFF6D55C, 0xFF7BC67B, 0xFF2E9E8F, 0xFF3B7DD8, 0xFF6C4AB6,
    0xFFD94F8A, 0xFFE98A5F, 0xFF9C6644, 0xFFF4F1EA,
).map { it.toInt() }

/**
 * The brush bench: a workbench to try, make and adjust brushes, away from any artwork.
 * Pick a brush from the rack, a color from the paint pots (or the color wheel), and play
 * on the paper. Every change to a brush is saved and is the same brush in the editor.
 */
@Composable
fun BrushBenchScreen(p: AtelierPalette, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    var selectedId by rememberSaveable { mutableStateOf(BrushStore.brushes.firstOrNull()?.id) }
    val brush = selectedId?.let { BrushStore.byId(it) } ?: BrushStore.brushes.firstOrNull()
    var color by rememberSaveable { mutableIntStateOf(pots[0]) }
    var clearTick by remember { mutableIntStateOf(0) }
    var undoTick by remember { mutableIntStateOf(0) }
    var canUndo by remember { mutableStateOf(false) }
    val newName = stringResource(R.string.new_brush_name)
    val copyFormat = stringResource(R.string.brush_copy)
    val brushLabel = brush?.let { brushName(it) }.orEmpty()

    Surface(color = lerp(p.oak, Color.Black, if (p.night) 0.35f else 0.05f), modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .drawBehind { drawWorkbench(p) }
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            // Title bar.
            Surface(
                color = p.placard.copy(alpha = 0.94f),
                contentColor = p.ink,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.brush_bench), fontFamily = FontFamily.Serif, fontSize = 22.sp, maxLines = 1)
                        Text(stringResource(R.string.brush_bench_desc), fontSize = 12.sp, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { undoTick++ }, enabled = canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo)) }
                    IconButton(onClick = { clearTick++ }) { Icon(Icons.Outlined.CleaningServices, stringResource(R.string.clear_pad)) }
                    TextButton(onClick = {
                        val b = BrushStore.create(newName)
                        selectedId = b.id
                        haptic()
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = p.ink)
                        Text(stringResource(R.string.new_brush), color = p.ink, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }

            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 840.dp && maxWidth > maxHeight
                val paperHeight = maxHeight * 0.45f
                val pad: @Composable (Modifier) -> Unit = { m ->
                    if (brush != null) {
                        TestPaper(brush, color, clearTick, undoTick, onUndoable = { canUndo = it }, modifier = m)
                    }
                }
                val potsRow: @Composable () -> Unit = {
                    PaintPots(color) { color = it; haptic() }
                }
                val settings: @Composable () -> Unit = {
                    if (brush != null) {
                        BrushCard(brush, color, onColor = { color = it }) { action ->
                            when (action) {
                                BenchAction.DUPLICATE -> {
                                    val copy = BrushStore.duplicate(brush, copyFormat.format(brushLabel))
                                    selectedId = copy.id
                                }
                                BenchAction.RESET -> BrushStore.resetBuiltIn(brush.id)
                                BenchAction.DELETE -> {
                                    val i = BrushStore.brushes.indexOfFirst { it.id == brush.id }
                                    BrushStore.delete(brush.id)
                                    selectedId = BrushStore.brushes.getOrNull((i - 1).coerceAtLeast(0))?.id
                                }
                            }
                        }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                        BrushRack(selectedId, color, vertical = true, modifier = Modifier.width(240.dp).fillMaxHeight()) { selectedId = it; haptic() }
                        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 12.dp)) {
                            pad(Modifier.weight(1f).fillMaxWidth())
                            Spacer(Modifier.height(12.dp))
                            potsRow()
                        }
                        Box(Modifier.width(360.dp).fillMaxHeight()) { settings() }
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                        pad(Modifier.fillMaxWidth().height(paperHeight))
                        Spacer(Modifier.height(10.dp))
                        potsRow()
                        Spacer(Modifier.height(10.dp))
                        BrushRack(selectedId, color, vertical = false, modifier = Modifier.fillMaxWidth()) { selectedId = it; haptic() }
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.weight(1f).fillMaxWidth()) { settings() }
                    }
                }
            }
        }
    }
}

private enum class BenchAction { DUPLICATE, RESET, DELETE }

/** Warm oak planks with a little grain, under everything on the bench. */
private fun DrawScope.drawWorkbench(p: AtelierPalette) {
    val w = size.width
    val h = size.height
    val base = lerp(p.oak, Color.Black, if (p.night) 0.35f else 0.05f)
    drawRect(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.06f), lerp(base, Color.Black, 0.08f))))
    val plank = (h / 7f).coerceAtLeast(60f)
    val rnd = Random(3)
    var y = 0f
    var i = 0
    while (y < h) {
        drawRect(Color.Black.copy(alpha = if (i % 2 == 0) 0.03f else 0f), Offset(0f, y), Size(w, plank))
        repeat(10) {
            val gy = y + rnd.nextFloat() * plank
            drawLine(Color.Black.copy(alpha = 0.05f), Offset(0f, gy), Offset(w, gy + (rnd.nextFloat() - 0.5f) * plank * 0.3f), 1.2f)
        }
        drawLine(Color.Black.copy(alpha = 0.16f), Offset(0f, y), Offset(w, y), 2f)
        y += plank
        i++
    }
    // Light falling on the bench from above.
    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.night) 0.06f else 0.14f), Color.Transparent), Offset(w * 0.5f, 0f), maxOf(w, h) * 0.8f))
}

/**
 * A sheet of paper to play on. Strokes build up with the brush's opacity, as on a canvas;
 * the last stroke can be undone. [clear] and [undo] are counters: each change acts once.
 */
@Composable
private fun TestPaper(
    brush: PlumeBrush,
    color: Int,
    clear: Int,
    undo: Int,
    onUndoable: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val current by rememberUpdatedState(brush)
    val ink by rememberUpdatedState(color)
    val undoable by rememberUpdatedState(onUndoable)
    var tick by remember { mutableIntStateOf(0) }
    val description = stringResource(R.string.try_pad_desc)
    // The paper grain is made in the background the first time (it takes a moment).
    val texture by produceState<ImageBitmap?>(null) {
        value = withContext(Dispatchers.Default) { PaperTextures.tile(PaperTexture.FINE)?.asImageBitmap() }
    }
    BoxWithConstraints(
        modifier
            .shadow(8.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFFFFDF8)),
    ) {
        val w = constraints.maxWidth.coerceAtLeast(1)
        val h = constraints.maxHeight.coerceAtLeast(1)
        val paper = remember(w, h) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        val stroke = remember(w, h) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        val before = remember(w, h) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
        val renderer = remember(stroke) { StrokeRenderer(stroke) }
        val paperImage = remember(paper) { paper.asImageBitmap() }
        val strokeImage = remember(stroke) { stroke.asImageBitmap() }
        val canvas = remember(paper) { android.graphics.Canvas(paper) }
        val layPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
        var strokeAlpha by remember { mutableStateOf(1f) }
        DisposableEffect(paper) {
            onDispose { paper.recycle(); stroke.recycle(); before.recycle() }
        }
        // Clear and undo act on the counters' changes (not on the first composition).
        val firstClear = remember(paper) { clear }
        LaunchedEffect(clear) {
            if (clear == firstClear) return@LaunchedEffect
            android.graphics.Canvas(before).apply {
                drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                drawBitmap(paper, 0f, 0f, null)
            }
            paper.eraseColor(0)
            undoable(true)
            tick++
        }
        val firstUndo = remember(paper) { undo }
        LaunchedEffect(undo) {
            if (undo == firstUndo) return@LaunchedEffect
            paper.eraseColor(0)
            canvas.drawBitmap(before, 0f, 0f, null)
            undoable(false)
            tick++
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .pointerInput(paper) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val b = current
                        renderer.brush = b
                        renderer.size = b.size.coerceAtMost(h * 0.3f)
                        renderer.color = ink
                        renderer.stabilizer = b.stabilizer
                        strokeAlpha = b.opacity
                        stroke.eraseColor(0)
                        renderer.begin(InputPoint(down.position.x, down.position.y, down.pressure.coerceIn(0.05f, 1f)))
                        tick++
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pc = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!pc.pressed) break
                            renderer.move(InputPoint(pc.position.x, pc.position.y, pc.pressure.coerceIn(0.05f, 1f)))
                            tick++
                            pc.consume()
                        }
                        renderer.end()
                        // Lay the finished stroke onto the paper, keeping the paper before it for Undo.
                        android.graphics.Canvas(before).apply {
                            drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                            drawBitmap(paper, 0f, 0f, null)
                        }
                        layPaint.alpha = (strokeAlpha * 255).toInt().coerceIn(1, 255)
                        canvas.drawBitmap(stroke, 0f, 0f, layPaint)
                        stroke.eraseColor(0)
                        undoable(true)
                        tick++
                    }
                },
        ) {
            @Suppress("UNUSED_VARIABLE") val t = tick
            drawImage(paperImage)
            drawImage(strokeImage, alpha = strokeAlpha)
            // The grain of the paper shows through the paint.
            texture?.let { grain ->
                drawRect(
                    ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)),
                    alpha = 0.35f,
                    blendMode = androidx.compose.ui.graphics.BlendMode.Multiply,
                )
            }
        }
    }
}

/** A row of paint pots; the selected one wears a ring. */
@Composable
private fun PaintPots(color: Int, onPick: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
        items(pots) { c ->
            val sel = c == color
            Box(
                Modifier
                    .size(40.dp)
                    .shadow(if (sel) 6.dp else 2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else Color.Black.copy(alpha = 0.15f), CircleShape)
                    .semantics { selected = sel; contentDescription = "#%06X".format(c and 0xFFFFFF) }
                    .clickable(role = Role.RadioButton) { onPick(c) }
                    .drawBehind {
                        // A glossy highlight, like wet paint.
                        drawCircle(Color.White.copy(alpha = 0.35f), size.minDimension * 0.14f, Offset(size.width * 0.34f, size.height * 0.32f))
                    },
            )
        }
    }
}

/** The brush rack: every brush, drawn in the chosen color. */
@Composable
private fun BrushRack(selectedId: String?, color: Int, vertical: Boolean, modifier: Modifier, onPick: (String) -> Unit) {
    val list = BrushStore.brushes
    if (vertical) {
        LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { b -> RackItem(b, color, b.id == selectedId, Modifier.fillMaxWidth()) { onPick(b.id) } }
        }
    } else {
        LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { b -> RackItem(b, color, b.id == selectedId, Modifier.width(150.dp)) { onPick(b.id) } }
        }
    }
}

@Composable
private fun RackItem(b: PlumeBrush, color: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val name = brushName(b)
    val preview: ImageBitmap = remember(b, color) {
        with(density) { renderBrushPreview(b, 130.dp.roundToPx(), 34.dp.roundToPx(), color).asImageBitmap() }
    }
    Surface(
        color = if (selected) Color(0xFFFFFDF8) else Color(0xFFFFFDF8).copy(alpha = 0.82f),
        contentColor = Color(0xFF3A322A),
        shape = RoundedCornerShape(12.dp),
        shadowElevation = if (selected) 6.dp else 1.dp,
        modifier = modifier
            .border(if (selected) 2.dp else 0.dp, if (selected) scheme.primary else Color.Transparent, RoundedCornerShape(12.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClickLabel = name, onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(name, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Image(preview, contentDescription = null, modifier = Modifier.padding(top = 4.dp).size(130.dp, 34.dp))
        }
    }
}

/** The selected brush's name, every setting, the color wheel and the brush actions. */
@Composable
private fun BrushCard(b: PlumeBrush, color: Int, onColor: (Int) -> Unit, onAction: (BenchAction) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shownName = brushName(b)
    var nameText by remember(b.id) { mutableStateOf(shownName) }
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    Surface(
        color = scheme.surface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            OutlinedTextField(
                value = nameText,
                onValueChange = {
                    nameText = it.take(40)
                    if (nameText.isNotBlank()) BrushStore.update(b.copy(name = nameText.trim()))
                },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SectionLabel(stringResource(R.string.color))
            HueTriangle(
                hue = hsv[0], sat = hsv[1], value = hsv[2],
                onHue = { h -> onColor(android.graphics.Color.HSVToColor(floatArrayOf(h, hsv[1], hsv[2]))) },
                onSatVal = { s, v -> onColor(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s, v))) },
                modifier = Modifier.fillMaxWidth(),
            )
            BrushSettingsFields(b) { BrushStore.update(it) }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { onAction(BenchAction.DUPLICATE) }) { Text(stringResource(R.string.duplicate)) }
                if (b.isBuiltIn) {
                    OutlinedButton(onClick = { onAction(BenchAction.RESET) }) { Text(stringResource(R.string.reset_to_default)) }
                } else {
                    TextButton(onClick = { onAction(BenchAction.DELETE) }) { Text(stringResource(R.string.delete), color = scheme.error) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
