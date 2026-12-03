package app.plume.draw.ui.editor

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.plume.draw.AppSettings
import app.plume.draw.ColorPickerStyle
import app.plume.draw.R
import app.plume.draw.engine.Brush
import app.plume.draw.engine.BrushCategory
import app.plume.draw.engine.BrushStore
import app.plume.draw.engine.InputPoint
import app.plume.draw.engine.RulerMode
import app.plume.draw.engine.StrokeRenderer
import app.plume.draw.engine.SymmetryMode
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ---------- size mapping: fine control at small sizes ----------
fun sizeToSlider(size: Float): Float = sqrt(((size - Brush.MIN_SIZE) / (Brush.MAX_SIZE - Brush.MIN_SIZE)).coerceIn(0f, 1f))
fun sliderToSize(t: Float): Float = Brush.MIN_SIZE + (Brush.MAX_SIZE - Brush.MIN_SIZE) * t * t
fun sizeLabel(size: Float): String = if (size < 10f) "%.1f px".format(size) else "${size.roundToInt()} px"

/** Shown name of a brush: the user's name, or the translated built-in name. */
@Composable
fun brushName(b: Brush): String = if (b.name.isNotEmpty() || b.nameRes == 0) b.name else stringResource(b.nameRes)

/**
 * Draws a real stroke with the brush engine (an S curve, light → firm → light pressure),
 * so previews show exactly what the brush paints.
 */
fun renderBrushPreview(b: Brush, w: Int, h: Int, color: Int, size: Float = b.size): Bitmap {
    val bmp = Bitmap.createBitmap(w.coerceAtLeast(8), h.coerceAtLeast(8), Bitmap.Config.ARGB_8888)
    val r = StrokeRenderer(bmp)
    r.brush = b
    r.size = size.coerceIn(1f, h * 0.45f)
    r.color = color
    val pad = r.size / 2f + 4f
    val steps = 48
    fun point(i: Int): InputPoint {
        val t = i / steps.toFloat()
        val x = pad + (w - 2 * pad) * t
        val y = h / 2f + sin(t * 2 * PI).toFloat() * (h / 2f - pad) * 0.6f
        val p = sin(t * PI).toFloat().coerceIn(0.15f, 1f)
        return InputPoint(x, y, p)
    }
    r.begin(point(0))
    for (i in 1..steps) r.move(point(i))
    r.end()
    return bmp
}

@Composable
private fun BrushPreview(b: Brush, modifier: Modifier, widthDp: Int = 110, heightDp: Int = 40) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface.toArgb()
    val img = remember(b, ink) {
        with(density) {
            renderBrushPreview(b, widthDp.dp.roundToPx(), heightDp.dp.roundToPx(), ink).asImageBitmap()
        }
    }
    Image(img, contentDescription = null, modifier = modifier.size(widthDp.dp, heightDp.dp))
}

// ======================= Brushes =======================

@Composable
fun BrushPanel(c: EditorController, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<BrushCategory?>(null) }
    val erasing = c.tool == Tool.ERASER
    val current = c.currentBrush
    val haptic = rememberHaptic()
    val newName = stringResource(R.string.new_brush_name)
    val copyFormat = stringResource(R.string.brush_copy)

    PanelSurface(
        title = stringResource(if (erasing) R.string.eraser_tip else R.string.brushes),
        onClose = { c.panel = Panel.NONE },
        modifier = modifier,
        actions = {
            IconButton(onClick = {
                val b = BrushStore.create(newName)
                c.selectBrush(b)
                c.editingBrushId = b.id
                c.panel = Panel.BRUSH_EDITOR
            }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_brush)) }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.search_brushes)) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = category == null, onClick = { category = null }, label = { Text(stringResource(R.string.all)) })
                BrushCategory.entries.forEach { cat ->
                    if (cat == BrushCategory.CUSTOM && BrushStore.brushes.none { it.category == cat }) return@forEach
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(stringResource(cat.labelRes)) })
                }
            }
            val list = BrushStore.brushes.filter { category == null || it.category == category }
            var shown = 0
            list.forEach { b ->
                val label = brushName(b)
                if (query.isNotBlank() && !label.contains(query.trim(), ignoreCase = true)) return@forEach
                shown++
                BrushRow(
                    b = b,
                    label = label,
                    selected = b.id == current.id,
                    onClick = { haptic(); c.selectBrush(b) },
                    onEdit = { c.selectBrush(b); c.editingBrushId = b.id; c.panel = Panel.BRUSH_EDITOR },
                    onDuplicate = {
                        val copy = BrushStore.duplicate(b, copyFormat.format(label))
                        c.selectBrush(copy)
                        c.showHud(HudKind.DONE, R.string.hud_brush_duplicated)
                    },
                    onDeleteOrReset = {
                        if (b.isBuiltIn) {
                            BrushStore.resetBuiltIn(b.id)
                            c.showHud(HudKind.DONE, R.string.hud_brush_reset)
                        } else {
                            BrushStore.delete(b.id)
                            c.ensureBrushesExist()
                            c.showHud(HudKind.DONE, R.string.hud_brush_deleted, label)
                        }
                    },
                )
            }
            if (shown == 0) {
                Text(stringResource(R.string.no_brushes_match, query), modifier = Modifier.padding(vertical = 16.dp))
            }
            FilledTonalButton(
                onClick = { c.editingBrushId = current.id; c.panel = Panel.BRUSH_EDITOR },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null)
                Text("  " + stringResource(R.string.edit_brush_named, brushName(current)))
            }
            TextButton(onClick = {
                BrushStore.resetAllBuiltIns()
                c.showHud(HudKind.DONE, R.string.hud_brushes_reset)
            }) { Text(stringResource(R.string.reset_builtin_brushes)) }
        }
    }
}

@Composable
private fun BrushRow(
    b: Brush,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteOrReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent, label = "brushBg")
    val ring by animateColorAsState(if (selected) scheme.primary else Color.Transparent, label = "brushRing")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.5.dp, ring, RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrushPreview(b, Modifier)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            Text(stringResource(b.category.labelRes), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.options_for, label))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, onClick = { menu = false; onDuplicate() })
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(if (b.isBuiltIn) R.string.reset_to_default else R.string.delete),
                            color = if (b.isBuiltIn) scheme.onSurface else scheme.error,
                        )
                    },
                    onClick = { menu = false; onDeleteOrReset() },
                )
            }
        }
    }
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

    PanelSurface(title = stringResource(R.string.color), onClose = { c.panel = Panel.NONE }, modifier = modifier, actions = {
        IconButton(onClick = { c.selectTool(Tool.EYEDROPPER); c.panel = Panel.NONE }) {
            Icon(Icons.Outlined.Colorize, contentDescription = stringResource(R.string.pick_from_canvas))
        }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            // The picker shape can be switched right here, without leaving the canvas.
            SegmentedChoice(
                options = ColorPickerStyle.entries,
                selected = AppSettings.colorPickerStyle,
                label = { stringResource(it.labelRes) },
                onSelect = { AppSettings.updateColorPickerStyle(it) },
            )
            VSpace(12.dp)
            when (AppSettings.colorPickerStyle) {
                ColorPickerStyle.SQUARE -> SaturationValueSquare(hue, sat, value) { s, v -> apply(s = s, v = v) }
                ColorPickerStyle.TRIANGLE -> HueTriangle(
                    hue, sat, value,
                    onHue = { apply(h = it) },
                    onSatVal = { s, v -> apply(s = s, v = v) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            VSpace(12.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(Color(c.primaryColor), 44, stringResource(R.string.primary_color), selected = true) {}
                IconButton(onClick = { c.swapColors() }) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = stringResource(R.string.swap_colors))
                }
                Swatch(Color(c.secondaryColor), 36, stringResource(R.string.secondary_color), selected = false) { c.swapColors() }
                HSpace(16.dp)
                HexField(c.primaryColor) { c.setColor(it) }
            }
            VSpace(8.dp)
            LabeledSlider(stringResource(R.string.hue), hue, { apply(h = it) }, 0f..360f, "${hue.roundToInt()}°")
            LabeledSlider(stringResource(R.string.saturation), sat, { apply(s = it) }, 0f..1f, "${(sat * 100).roundToInt()}%")
            LabeledSlider(stringResource(R.string.brightness), value, { apply(v = it) }, 0f..1f, "${(value * 100).roundToInt()}%")

            if (c.recentColors.isNotEmpty()) {
                SectionLabel(stringResource(R.string.recent))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    c.recentColors.forEach { col ->
                        Swatch(Color(col), 32, "#${hex(col)}", col == c.primaryColor) { c.setColor(col) }
                    }
                }
            }
            SectionLabel(stringResource(R.string.palette))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                palette.forEach { col -> Swatch(Color(col), 32, "#${hex(col)}", col == c.primaryColor) { c.setColor(col) } }
            }
        }
    }
}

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
        label = { Text(stringResource(R.string.hex)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        modifier = Modifier.width(140.dp),
    )
}

@Composable
fun Swatch(color: Color, sizeDp: Int, description: String, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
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

// ======================= Assist: symmetry and rulers =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistPanel(c: EditorController, modifier: Modifier = Modifier) {
    val haptic = rememberHaptic()
    PanelSurface(title = stringResource(R.string.symmetry_and_rulers), onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            SectionLabel(stringResource(R.string.symmetry))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SymmetryMode.entries.forEach { m ->
                    FilterChip(
                        selected = c.symmetry == m,
                        onClick = {
                            haptic()
                            c.symmetry = m
                            c.showHud(if (m == SymmetryMode.OFF) HudKind.OFF else HudKind.ON, R.string.hud_symmetry, UiText(m.labelRes))
                        },
                        label = { Text(stringResource(m.labelRes)) },
                    )
                }
            }
            if (c.symmetry == SymmetryMode.RADIAL) {
                LabeledSlider(stringResource(R.string.copies), c.radialCount.toFloat(), { c.radialCount = it.roundToInt() }, 2f..16f, "${c.radialCount}", steps = 13)
            }

            SectionLabel(stringResource(R.string.ruler))
            SegmentedChoice(
                options = RulerMode.entries,
                selected = c.ruler,
                label = { stringResource(it.labelRes) },
                onSelect = {
                    c.ruler = it
                    c.showHud(if (it == RulerMode.OFF) HudKind.OFF else HudKind.ON, R.string.hud_ruler, UiText(it.labelRes))
                },
            )
            when (c.ruler) {
                RulerMode.LINE -> LabeledSwitch(stringResource(R.string.snap_15), c.snapLineAngle, { c.snapLineAngle = it })
                RulerMode.PARALLEL -> LabeledSlider(stringResource(R.string.angle), c.rulerAngle, { c.rulerAngle = it }, -90f..90f, "${c.rulerAngle.roundToInt()}°")
                RulerMode.OFF -> Unit
            }
            VSpace(8.dp)
            Text(
                stringResource(R.string.assist_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
