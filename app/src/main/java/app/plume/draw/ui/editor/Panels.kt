package app.plume.draw.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush as GBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.plume.draw.engine.Brush
import app.plume.draw.engine.BrushCategory
import app.plume.draw.engine.BrushTip
import app.plume.draw.engine.RulerMode
import app.plume.draw.engine.SymmetryMode
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ---------- size mapping: fine control at small sizes ----------
fun sizeToSlider(size: Float): Float = sqrt(((size - Brush.MIN_SIZE) / (Brush.MAX_SIZE - Brush.MIN_SIZE)).coerceIn(0f, 1f))
fun sliderToSize(t: Float): Float = Brush.MIN_SIZE + (Brush.MAX_SIZE - Brush.MIN_SIZE) * t * t
fun sizeLabel(size: Float): String = if (size < 10f) "%.1f px".format(size) else "${size.roundToInt()} px"

// ======================= Brushes =======================

@Composable
fun BrushPanel(c: EditorController, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<BrushCategory?>(null) }
    val erasing = c.tool == Tool.ERASER
    val current = c.currentBrush

    PanelSurface(title = if (erasing) "Eraser tip" else "Brushes", onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                label = { Text("Search brushes") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All") })
                BrushCategory.entries.forEach { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.label) })
                }
            }
            val list = c.brushes.filter {
                (category == null || it.category == category) && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true))
            }
            if (list.isEmpty()) {
                Text("No brushes match \"$query\".", modifier = Modifier.padding(vertical = 16.dp))
            }
            list.forEach { b ->
                BrushRow(b, selected = b.id == current.id, onClick = { c.selectBrush(b) })
            }

            SectionLabel("${current.name} settings")
            BrushSettings(c, current)
            TextButton(onClick = { c.resetBrushes() }) { Text("Reset all brushes to defaults") }
        }
    }
}

@Composable
private fun BrushRow(b: Brush, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) scheme.primaryContainer else Color.Transparent)
            .border(2.dp, if (selected) scheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StrokePreview(b, scheme.onSurface, Modifier.size(96.dp, 36.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(b.name, fontWeight = FontWeight.SemiBold)
            Text(b.category.label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StrokePreview(b: Brush, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val p = Path().apply {
            moveTo(4f, size.height * 0.72f)
            cubicTo(size.width * 0.3f, -size.height * 0.1f, size.width * 0.5f, size.height * 1.1f, size.width - 4f, size.height * 0.28f)
        }
        val w = (2f + sqrt(b.size) * 1.6f).coerceAtMost(size.height * 0.6f)
        val alpha = (b.opacity * if (b.flow < 0.5f) 0.6f else 1f).coerceIn(0.15f, 1f)
        val cap = if (b.tip == BrushTip.SQUARE) StrokeCap.Square else StrokeCap.Round
        drawPath(p, color.copy(alpha = alpha), style = Stroke(width = w, cap = cap))
    }
}

@Composable
private fun BrushSettings(c: EditorController, b: Brush) {
    fun update(n: Brush) = c.updateCurrentBrush(n)
    LabeledSlider("Size", sizeToSlider(c.activeSize), { c.activeSize = sliderToSize(it) }, 0f..1f, sizeLabel(c.activeSize))
    LabeledSlider("Opacity", c.activeOpacity, { c.activeOpacity = it }, 0.01f..1f, "${(c.activeOpacity * 100).roundToInt()}%")
    LabeledSlider("Flow", b.flow, { update(b.copy(flow = it)) }, 0.02f..1f, "${(b.flow * 100).roundToInt()}%")
    LabeledSlider("Hardness", b.hardness, { update(b.copy(hardness = it)) }, 0f..1f, "${(b.hardness * 100).roundToInt()}%")
    LabeledSlider("Spacing", b.spacing, { update(b.copy(spacing = it)) }, 0.02f..1f, "${(b.spacing * 100).roundToInt()}%")
    LabeledSlider(
        "Stabilizer", b.stabilizer.toFloat(), { update(b.copy(stabilizer = it.roundToInt())) }, 0f..10f,
        if (b.stabilizer == 0) "Off" else "${b.stabilizer}", steps = 9,
    )
    LabeledSlider("Scatter", b.scatter, { update(b.copy(scatter = it)) }, 0f..0.5f, "${(b.scatter * 200).roundToInt()}%")
    LabeledSwitch("Pressure changes size", b.pressureSize, { update(b.copy(pressureSize = it)) })
    if (b.pressureSize) {
        LabeledSlider("Thinnest", b.minSizeRatio, { update(b.copy(minSizeRatio = it)) }, 0.01f..1f, "${(b.minSizeRatio * 100).roundToInt()}%")
    }
    LabeledSwitch("Pressure changes opacity", b.pressureOpacity, { update(b.copy(pressureOpacity = it)) })
    LabeledSwitch("Smooth edges (anti-alias)", b.antialias, { update(b.copy(antialias = it)) })
}

// ======================= Color =======================

private val palette = listOf(
    0xFF000000, 0xFF2C2F36, 0xFF7A7F8A, 0xFFFFFFFF, 0xFFE53935, 0xFFF4511E, 0xFFFFB300, 0xFFFDD835,
    0xFF7CB342, 0xFF2E7D32, 0xFF00ACC1, 0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60, 0xFF6D4C41,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPanel(c: EditorController, modifier: Modifier = Modifier) {
    val hsv = remember(c.primaryColor) { FloatArray(3).also { android.graphics.Color.colorToHSV(c.primaryColor, it) } }
    var hue by remember(c.primaryColor) { mutableStateOf(hsv[0]) }
    var sat by remember(c.primaryColor) { mutableStateOf(hsv[1]) }
    var value by remember(c.primaryColor) { mutableStateOf(hsv[2]) }
    fun apply(h: Float = hue, s: Float = sat, v: Float = value) {
        hue = h; sat = s; value = v
        c.setColor(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    }

    PanelSurface(title = "Color", onClose = { c.panel = Panel.NONE }, modifier = modifier, actions = {
        IconButton(onClick = { c.selectTool(Tool.EYEDROPPER); c.panel = Panel.NONE }) {
            Icon(Icons.Outlined.Colorize, contentDescription = "Pick a color from the canvas")
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(Color(c.primaryColor), 44, "Primary color", selected = true) {}
                IconButton(onClick = { c.swapColors() }) { Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap primary and secondary colors") }
                Swatch(Color(c.secondaryColor), 36, "Secondary color", selected = false) { c.swapColors() }
                HSpace(16.dp)
                HexField(c.primaryColor) { c.setColor(it) }
            }
            VSpace(12.dp)
            SaturationValueSquare(hue, sat, value, onChange = { s, v -> apply(s = s, v = v) })
            VSpace(8.dp)
            LabeledSlider("Hue", hue, { apply(h = it) }, 0f..360f, "${hue.roundToInt()}°")
            LabeledSlider("Saturation", sat, { apply(s = it) }, 0f..1f, "${(sat * 100).roundToInt()}%")
            LabeledSlider("Brightness", value, { apply(v = it) }, 0f..1f, "${(value * 100).roundToInt()}%")

            if (c.recentColors.isNotEmpty()) {
                SectionLabel("Recent")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    c.recentColors.forEach { col -> Swatch(Color(col), 36, "Recent color #${hex(col)}", col == c.primaryColor) { c.setColor(col) } }
                }
            }
            SectionLabel("Palette")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { col -> Swatch(Color(col), 36, "Color #${hex(col)}", col == c.primaryColor) { c.setColor(col) } }
            }
        }
    }
}

fun hex(c: Int): String = "%06X".format(c and 0xFFFFFF)

@Composable
private fun HexField(color: Int, onColor: (Int) -> Unit) {
    var text by remember(color) { mutableStateOf(hex(color)) }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            val clean = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
            text = clean
            if (clean.length == 6) onColor(0xFF000000.toInt() or clean.toInt(16))
        },
        prefix = { Text("#") },
        label = { Text("Hex") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        modifier = Modifier.width(140.dp),
    )
}

@Composable
fun Swatch(color: Color, sizeDp: Int, description: String, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .size(maxOf(sizeDp, 44).dp)
            .semantics { contentDescription = description; this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(sizeDp.dp).clip(CircleShape).background(color)
                .border(if (selected) 3.dp else 1.dp, ring, CircleShape),
        )
    }
}

/** Saturation (x) and brightness (y) for the current hue. The sliders below are the accessible equivalent. */
@Composable
private fun SaturationValueSquare(hue: Float, sat: Float, value: Float, onChange: (Float, Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.6f)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun emit(o: Offset) = change(
                        (o.x / size.width).coerceIn(0f, 1f),
                        (1f - o.y / size.height).coerceIn(0f, 1f),
                    )
                    emit(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val p = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!p.pressed) break
                        emit(p.position)
                        p.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(GBrush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(GBrush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val o = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.White, 11.dp.toPx(), o, style = Stroke(3.dp.toPx()))
            drawCircle(Color.Black, 12.5.dp.toPx(), o, style = Stroke(1.dp.toPx()))
        }
    }
}

// ======================= Assist: symmetry and rulers =======================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssistPanel(c: EditorController, modifier: Modifier = Modifier) {
    PanelSurface(title = "Symmetry and rulers", onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            SectionLabel("Symmetry")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SymmetryMode.entries.forEach { m ->
                    FilterChip(selected = c.symmetry == m, onClick = { c.symmetry = m }, label = { Text(m.label) })
                }
            }
            if (c.symmetry == SymmetryMode.RADIAL) {
                LabeledSlider("Copies", c.radialCount.toFloat(), { c.radialCount = it.roundToInt() }, 2f..16f, "${c.radialCount}", steps = 13)
            }

            SectionLabel("Ruler")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                RulerMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = c.ruler == m,
                        onClick = { c.ruler = m },
                        shape = SegmentedButtonDefaults.itemShape(i, RulerMode.entries.size),
                    ) { Text(m.label) }
                }
            }
            when (c.ruler) {
                RulerMode.LINE -> LabeledSwitch("Snap to 15° steps", c.snapLineAngle, { c.snapLineAngle = it })
                RulerMode.PARALLEL -> LabeledSlider("Angle", c.rulerAngle, { c.rulerAngle = it }, -90f..90f, "${c.rulerAngle.roundToInt()}°")
                RulerMode.OFF -> Unit
            }
            VSpace(8.dp)
            Text(
                "Rulers and symmetry apply to the brush and eraser. Turn them off here at any time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
