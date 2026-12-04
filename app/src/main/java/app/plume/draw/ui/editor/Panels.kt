package app.plume.draw.ui.editor

import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.AutoFixHigh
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.Layers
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
import app.plume.draw.engine.PaletteStore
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
            PaletteSection(c)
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

// ======================= Assist: helpers, symmetry, rulers and guides =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistPanel(c: EditorController, modifier: Modifier = Modifier) {
    val haptic = rememberHaptic()
    PanelSurface(title = stringResource(R.string.assist_title), onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            // Hold gestures: on by default, one tap to turn off or on again; kept for every artwork.
            GroupCard(stringResource(R.string.helpers), Icons.Outlined.AutoFixHigh) {
                OptionRow(
                    Icons.Outlined.Colorize, stringResource(R.string.hold_eyedropper), stringResource(R.string.hold_eyedropper_desc),
                    AppSettings.holdEyedropper, {
                        AppSettings.updateHoldEyedropper(it)
                        c.showHud(if (it) HudKind.ON else HudKind.OFF, if (it) R.string.hud_hold_pick_on else R.string.hud_hold_pick_off)
                    },
                )
                OptionRow(
                    Icons.Outlined.Gesture, stringResource(R.string.hold_shape), stringResource(R.string.hold_shape_desc),
                    AppSettings.holdShape, {
                        AppSettings.updateHoldShape(it)
                        c.showHud(if (it) HudKind.ON else HudKind.OFF, if (it) R.string.hud_hold_shape_on else R.string.hud_hold_shape_off)
                    },
                )
            }
            GroupCard(stringResource(R.string.symmetry), Icons.Outlined.Flip) {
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
            }
            GroupCard(stringResource(R.string.ruler), Icons.Outlined.Straighten) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RulerMode.entries.forEach { m ->
                        val needsGuides = m == RulerMode.PERSPECTIVE && c.perspective == PerspectiveMode.OFF
                        FilterChip(
                            selected = c.ruler == m,
                            enabled = !needsGuides,
                            onClick = {
                                haptic()
                                c.ruler = m
                                c.showHud(if (m == RulerMode.OFF) HudKind.OFF else HudKind.ON, R.string.hud_ruler, UiText(m.labelRes))
                            },
                            label = { Text(stringResource(m.labelRes)) },
                        )
                    }
                }
                when (c.ruler) {
                    RulerMode.LINE -> LabeledSwitch(stringResource(R.string.snap_15), c.snapLineAngle, { c.snapLineAngle = it })
                    RulerMode.PARALLEL -> LabeledSlider(stringResource(R.string.angle), c.rulerAngle, { c.rulerAngle = it }, -90f..90f, "${c.rulerAngle.roundToInt()}°")
                    else -> Unit
                }

                // Copying from a reference: light table and copy grid.
            }
            GroupCard(stringResource(R.string.copy_aids), Icons.Outlined.Layers) {
                if (c.reference == null) {
                    Text(
                        stringResource(R.string.copy_aids_need_reference),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    TextButton(onClick = { c.referencePickRequest++ }) { Text(stringResource(R.string.choose_reference)) }
                }
                OptionRow(
                    Icons.Outlined.Layers, stringResource(R.string.light_table), stringResource(R.string.light_table_desc),
                    c.traceOn, { c.setTrace(it) },
                )
                if (c.traceOn) {
                    LabeledSlider(
                        stringResource(R.string.reference_opacity), c.traceOpacity,
                        { c.traceOpacity = it; c.onInvalidate?.invoke() }, 0.05f..0.95f, "${(c.traceOpacity * 100).roundToInt()}%",
                    )
                    SegmentedChoice(
                        listOf(false, true), c.traceFill,
                        { stringResource(if (it) R.string.trace_fill else R.string.trace_fit) },
                        { c.traceFill = it; c.onInvalidate?.invoke() },
                    )
                }
                OptionRow(
                    Icons.Outlined.Grid4x4, stringResource(R.string.copy_grid), stringResource(R.string.copy_grid_desc),
                    c.copyGridOn, { c.setCopyGrid(it) },
                )
                if (c.copyGridOn) {
                    LabeledSlider(
                        stringResource(R.string.grid_columns), c.copyGridCols.toFloat(),
                        { c.copyGridCols = it.roundToInt(); c.onInvalidate?.invoke() }, 2f..12f, "${c.copyGridCols}", steps = 9,
                    )
                    LabeledSlider(
                        stringResource(R.string.grid_rows), c.copyGridRows.toFloat(),
                        { c.copyGridRows = it.roundToInt(); c.onInvalidate?.invoke() }, 2f..24f, "${c.copyGridRows}", steps = 21,
                    )
                    TextButton(onClick = { haptic(); c.squareCopyGridCells() }) { Text(stringResource(R.string.square_cells)) }
                }
            }
            GroupCard(stringResource(R.string.guides), Icons.Outlined.GridOn) {
                OptionRow(Icons.Outlined.GridOn, stringResource(R.string.grid), null, c.gridOn, {
                    c.gridOn = it
                    c.onInvalidate?.invoke()
                })
                if (c.gridOn) {
                    LabeledSlider(stringResource(R.string.grid_size), c.gridSize.toFloat(), { c.gridSize = it.roundToInt(); c.onInvalidate?.invoke() }, 16f..400f, "${c.gridSize} px")
                }
                Text(stringResource(R.string.perspective), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                SegmentedChoice(PerspectiveMode.entries, c.perspective, { stringResource(it.labelRes) }, {
                    c.perspective = it
                    if (it == PerspectiveMode.OFF) {
                        c.editGuides = false
                        if (c.ruler == RulerMode.PERSPECTIVE) c.ruler = RulerMode.OFF
                    }
                    c.onInvalidate?.invoke()
                })
                if (c.perspective != PerspectiveMode.OFF) {
                    OptionRow(
                        Icons.Outlined.OpenWith, stringResource(R.string.edit_vanishing_points), stringResource(R.string.edit_vanishing_points_desc),
                        c.editGuides, { c.editGuides = it; c.onInvalidate?.invoke() },
                    )
                }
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

// ======================= Saved palettes =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteSection(c: EditorController) {
    var selectedId by remember { mutableStateOf(PaletteStore.BUILT_IN_ID) }
    var editing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val all = PaletteStore.all()
    val selected = all.firstOrNull { it.id == selectedId } ?: PaletteStore.builtIn
    val isUser = selected.id != PaletteStore.BUILT_IN_ID
    val newName = stringResource(R.string.new_palette_name)
    val refName = stringResource(R.string.reference_palette_name)
    val scheme = MaterialTheme.colorScheme

    SectionLabel(stringResource(R.string.palettes))
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        all.forEach { p ->
            FilterChip(
                selected = p.id == selected.id,
                onClick = { selectedId = p.id; editing = false },
                label = { Text(if (p.id == PaletteStore.BUILT_IN_ID) stringResource(R.string.palette_basics) else p.name) },
            )
        }
        IconButton(onClick = {
            val p = PaletteStore.create(newName, listOf(c.primaryColor))
            selectedId = p.id
        }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_palette)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        selected.colors.forEachIndexed { i, col ->
            if (editing && isUser) {
                // In edit mode a tap removes the color; the swatch shows a cross to say so.
                Box(contentAlignment = Alignment.Center) {
                    Swatch(Color(col), 32, stringResource(R.string.remove_color, hex(col)), false) {
                        PaletteStore.update(selected.copy(colors = selected.colors.filterIndexed { j, _ -> j != i }))
                    }
                    Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            } else {
                Swatch(Color(col), 32, "#${hex(col)}", col == c.primaryColor) { c.setColor(col) }
            }
        }
        if (isUser && !editing) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) {
                    PaletteStore.update(selected.copy(colors = selected.colors + c.primaryColor))
                    c.showHud(HudKind.DONE, R.string.hud_color_added)
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).border(1.5.dp, scheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_current_color), modifier = Modifier.size(18.dp)) }
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        c.reference?.let { ref ->
            TextButton(onClick = {
                val colors = PaletteStore.extract(ref)
                if (colors.isNotEmpty()) {
                    val p = PaletteStore.create(refName, colors)
                    selectedId = p.id
                    c.showHud(HudKind.DONE, R.string.hud_palette_from_reference)
                }
            }) { Text(stringResource(R.string.palette_from_reference)) }
        }
        if (isUser) {
            TextButton(onClick = { editing = !editing }) { Text(stringResource(if (editing) R.string.done else R.string.edit)) }
            TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.rename)) }
            TextButton(onClick = { PaletteStore.delete(selected.id); selectedId = PaletteStore.BUILT_IN_ID }) {
                Text(stringResource(R.string.delete), color = scheme.error)
            }
        }
    }
    if (renaming) {
        RenameDialog(stringResource(R.string.rename_palette), selected.name, onDismiss = { renaming = false }) {
            PaletteStore.update(selected.copy(name = it))
            renaming = false
        }
    }
}
