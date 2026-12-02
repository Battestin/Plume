package app.plume.draw.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.plume.draw.engine.RulerMode
import app.plume.draw.engine.SelectionMode
import app.plume.draw.engine.SymmetryMode
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    c: EditorController,
    saving: Boolean,
    onClose: () -> Unit,
    onExport: () -> Unit,
    onImport: (Uri) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var renaming by remember { mutableStateOf(false) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImport(uri)
    }

    LaunchedEffect(c.message) {
        val m = c.message
        if (m != null) {
            snackbar.showSnackbar(m)
            c.message = null
        }
    }

    // Back always does something visible: close the top-most thing first, then leave.
    BackHandler {
        when {
            c.panel != Panel.NONE -> c.panel = Panel.NONE
            c.transformActive -> c.cancelTransform()
            c.focusMode -> c.focusMode = false
            else -> onClose()
        }
    }

    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().background(scheme.background)) {
        val wide = maxWidth >= 600.dp

        AndroidView(
            factory = { ctx -> CanvasView(ctx) },
            modifier = Modifier.fillMaxSize(),
            update = { v ->
                if (v.controller !== c) {
                    v.controller = c
                    v.onViewChanged = { z, r -> zoom = z; rotation = r }
                }
                v.flipped = c.viewFlipped
                v.backgroundTone = scheme.background.toArgb()
                v.accentColor = scheme.primary.toArgb()
                if (c.resetViewRequest != v.lastResetRequest) {
                    v.lastResetRequest = c.resetViewRequest
                    v.fitToScreen()
                }
                // Overlays depend on these; reading them here redraws the view when they change.
                @Suppress("UNUSED_VARIABLE")
                val deps = listOf(c.selectionVersion, c.symmetry, c.radialCount, c.tool, c.transformActive)
                v.invalidate()
            },
        )

        if (c.focusMode) {
            // A visible way out of focus mode, always.
            Row(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RoundIcon(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = c.canUndo) { c.undo() }
                FilledTonalButton(onClick = { c.focusMode = false }) {
                    Icon(Icons.Outlined.FullscreenExit, contentDescription = null)
                    Text("  Exit focus")
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(
                    c = c,
                    wide = wide,
                    zoom = zoom,
                    rotation = rotation,
                    onClose = onClose,
                    onImport = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onExport = onExport,
                    onRename = { renaming = true },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SliderRail(
                        c,
                        Modifier
                            .align(if (c.leftHanded) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 12.dp),
                    )
                    PanelHost(c, wide)
                }
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ToolOptionsBar(c)
                    VSpace(8.dp)
                    Toolbar(c, wide)
                }
            }
        }

        if (c.busy || saving) {
            LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding())
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp))
    }

    if (renaming) {
        RenameDialog("Rename artwork", c.name, onDismiss = { renaming = false }) {
            c.name = it
            renaming = false
        }
    }
}

// ---------------- top bar ----------------

@Composable
private fun TopBar(
    c: EditorController,
    wide: Boolean,
    zoom: Float,
    rotation: Float,
    onClose: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wide) {
                TextButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Text("  Gallery")
                }
            } else {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to gallery") }
            }
            Column(
                Modifier.weight(1f).padding(horizontal = 8.dp).clickable(onClickLabel = "Rename artwork", onClick = onRename),
            ) {
                Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val rot = if (rotation.roundToInt() != 0) " · ${rotation.roundToInt()}°" else ""
                Text(
                    "${c.doc.width} × ${c.doc.height} · ${(zoom * 100).roundToInt()}%$rot",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = { c.undo() }, enabled = c.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            IconButton(onClick = { c.redo() }, enabled = c.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
            IconButton(onClick = { c.panel = Panel.NONE; c.focusMode = true }) {
                Icon(Icons.Outlined.Fullscreen, contentDescription = "Focus mode, hide panels")
            }
            val layersOpen = c.panel == Panel.LAYERS
            if (wide) {
                FilterChip(
                    selected = layersOpen,
                    onClick = { c.panel = if (layersOpen) Panel.NONE else Panel.LAYERS },
                    label = { Text("Layers") },
                    leadingIcon = { Icon(Icons.Outlined.Layers, contentDescription = null) },
                )
            } else {
                IconButton(onClick = { c.panel = if (layersOpen) Panel.NONE else Panel.LAYERS }) {
                    Icon(Icons.Outlined.Layers, contentDescription = if (layersOpen) "Close layers" else "Open layers")
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Import image as layer") }, onClick = { menuOpen = false; onImport() })
                    DropdownMenuItem(text = { Text("Export PNG to Pictures") }, onClick = { menuOpen = false; onExport() })
                    DropdownMenuItem(text = { Text("Rename artwork") }, onClick = { menuOpen = false; onRename() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Fit canvas to screen") }, onClick = { menuOpen = false; c.resetViewRequest++ })
                    DropdownMenuItem(
                        text = { Text(if (c.viewFlipped) "Unflip view" else "Flip view horizontally") },
                        onClick = { menuOpen = false; c.viewFlipped = !c.viewFlipped },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Draw with stylus only") },
                        trailingIcon = { Checkbox(checked = c.stylusOnly, onCheckedChange = null) },
                        onClick = { c.stylusOnly = !c.stylusOnly },
                    )
                    DropdownMenuItem(
                        text = { Text("Left-handed layout") },
                        trailingIcon = { Checkbox(checked = c.leftHanded, onCheckedChange = null) },
                        onClick = { c.leftHanded = !c.leftHanded },
                    )
                }
            }
        }
    }
}

// ---------------- size / opacity rail ----------------

@Composable
private fun SliderRail(c: EditorController, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VerticalSlider(
                value = sizeToSlider(c.activeSize),
                onValueChange = { c.activeSize = sliderToSize(it) },
                label = "Brush size",
                valueText = sizeLabel(c.activeSize),
                height = 160.dp,
            )
            Text(sizeLabel(c.activeSize), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            HorizontalDivider(Modifier.width(32.dp).padding(vertical = 10.dp))
            Text("Opacity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VerticalSlider(
                value = c.activeOpacity,
                onValueChange = { c.activeOpacity = it.coerceAtLeast(0.01f) },
                label = "Brush opacity",
                valueText = "${(c.activeOpacity * 100).roundToInt()}%",
                height = 160.dp,
            )
            Text("${(c.activeOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------- panels ----------------

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PanelHost(c: EditorController, wide: Boolean) {
    val m = if (wide) {
        Modifier.align(Alignment.TopEnd).padding(12.dp).width(360.dp).fillMaxHeight()
    } else {
        Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().heightIn(max = 520.dp)
    }
    when (c.panel) {
        Panel.LAYERS -> LayersPanel(c, m)
        Panel.BRUSHES -> BrushPanel(c, m)
        Panel.COLOR -> ColorPanel(c, m)
        Panel.ASSIST -> AssistPanel(c, m)
        Panel.MENU, Panel.NONE -> Unit
    }
}

// ---------------- toolbar ----------------

private data class ToolItem(val tool: Tool, val icon: ImageVector)

private val toolItems = listOf(
    ToolItem(Tool.BRUSH, Icons.Outlined.Brush),
    ToolItem(Tool.ERASER, PlumeIcons.Eraser),
    ToolItem(Tool.FILL, Icons.Outlined.FormatColorFill),
    ToolItem(Tool.GRADIENT, Icons.Outlined.Gradient),
    ToolItem(Tool.EYEDROPPER, Icons.Outlined.Colorize),
    ToolItem(Tool.LASSO, Icons.Outlined.Gesture),
    ToolItem(Tool.WAND, Icons.Outlined.AutoFixHigh),
    ToolItem(Tool.TRANSFORM, Icons.Outlined.OpenWith),
)

@Composable
private fun Toolbar(c: EditorController, wide: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Current brush: opens the brush picker.
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClickLabel = "Change brush", role = Role.Button) {
                    c.panel = if (c.panel == Panel.BRUSHES) Panel.NONE else Panel.BRUSHES
                },
        ) {
            Row(Modifier.padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(scheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (c.tool == Tool.ERASER) PlumeIcons.Eraser else Icons.Outlined.Brush, contentDescription = null)
                }
                Column(Modifier.padding(start = 10.dp).widthIn(max = if (wide) 160.dp else 96.dp)) {
                    Text(c.currentBrush.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${sizeLabel(c.activeSize)} · ${(c.activeOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        Surface(shape = RoundedCornerShape(30.dp), color = scheme.surface, tonalElevation = 2.dp, shadowElevation = 4.dp) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                toolItems.forEach { item ->
                    ToolButton(item.icon, item.tool.label, selected = c.tool == item.tool) { c.selectTool(item.tool) }
                }
                Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 28.dp).background(scheme.outlineVariant))
                val assistOn = c.symmetry != SymmetryMode.OFF || c.ruler != RulerMode.OFF
                ToolButton(
                    PlumeIcons.Symmetry,
                    if (assistOn) "Symmetry and rulers, on" else "Symmetry and rulers",
                    selected = c.panel == Panel.ASSIST || assistOn,
                ) { c.panel = if (c.panel == Panel.ASSIST) Panel.NONE else Panel.ASSIST }
                // Color swatch.
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "Color #${hex(c.primaryColor)}, open color picker" }
                        .clickable(role = Role.Button) { c.panel = if (c.panel == Panel.COLOR) Panel.NONE else Panel.COLOR },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Color(c.primaryColor))
                            .border(3.dp, scheme.onSurface, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else Color.Transparent)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) scheme.onPrimary else scheme.onSurface)
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
        IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
    }
}

// ---------------- contextual options above the toolbar ----------------

@Composable
private fun ToolOptionsBar(c: EditorController) {
    @Suppress("UNUSED_VARIABLE") val sv = c.selectionVersion
    val hasSelection = c.selection != null
    val show = c.tool in setOf(Tool.FILL, Tool.GRADIENT, Tool.LASSO, Tool.WAND, Tool.TRANSFORM) || hasSelection
    if (!show) return
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.padding(horizontal = 8.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when (c.tool) {
                Tool.FILL -> {
                    ToleranceStepper(c.fillTolerance) { c.fillTolerance = it }
                    FilterChip(c.fillSampleAll, { c.fillSampleAll = !c.fillSampleAll }, { Text("Sample all layers") })
                    FilterChip(c.fillExpand > 0, { c.fillExpand = if (c.fillExpand > 0) 0 else 1 }, { Text("Cover edges") })
                }
                Tool.WAND -> {
                    ToleranceStepper(c.wandTolerance) { c.wandTolerance = it }
                    FilterChip(c.wandSampleAll, { c.wandSampleAll = !c.wandSampleAll }, { Text("Sample all layers") })
                    SelectionModeChips(c)
                }
                Tool.LASSO -> SelectionModeChips(c)
                Tool.GRADIENT -> GradientMode.entries.forEach { m ->
                    FilterChip(c.gradientMode == m, { c.gradientMode = m }, { Text(m.label) })
                }
                Tool.TRANSFORM -> {
                    IconButton(onClick = { c.flipTransform(true) }) { Icon(Icons.Outlined.Flip, contentDescription = "Flip horizontally") }
                    IconButton(onClick = { c.flipTransform(false) }) {
                        Icon(Icons.Outlined.Flip, contentDescription = "Flip vertically", modifier = Modifier.rotate(90f))
                    }
                    IconButton(onClick = { c.rotateTransform90() }) { Icon(Icons.Outlined.RotateRight, contentDescription = "Rotate 90 degrees") }
                    TextButton(onClick = { c.cancelTransform() }) {
                        Icon(Icons.Outlined.Close, contentDescription = null); Text(" Cancel")
                    }
                    FilledTonalButton(onClick = { c.applyTransform() }) {
                        Icon(Icons.Outlined.Check, contentDescription = null); Text(" Apply")
                    }
                }
                else -> Unit
            }
            if (hasSelection && c.tool != Tool.TRANSFORM) {
                if (c.tool in setOf(Tool.FILL, Tool.WAND, Tool.LASSO, Tool.GRADIENT)) {
                    Box(Modifier.size(1.dp, 28.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
                IconButton(onClick = { c.selectAll() }) { Icon(Icons.Outlined.SelectAll, contentDescription = "Select all") }
                IconButton(onClick = { c.invertSelection() }) { Icon(Icons.Outlined.InvertColors, contentDescription = "Invert selection") }
                TextButton(onClick = { c.clearSelected() }) { Text("Erase") }
                TextButton(onClick = { c.fillSelectionOrLayer() }) { Text("Fill") }
                TextButton(onClick = { c.deselect() }) {
                    Icon(Icons.Outlined.Deselect, contentDescription = null); Text(" Deselect")
                }
            } else if (c.tool == Tool.LASSO || c.tool == Tool.WAND) {
                IconButton(onClick = { c.selectAll() }) { Icon(Icons.Outlined.SelectAll, contentDescription = "Select all") }
            }
        }
    }
}

@Composable
private fun SelectionModeChips(c: EditorController) {
    SelectionMode.entries.forEach { m ->
        FilterChip(c.selectionMode == m, { c.selectionMode = m }, { Text(m.label) })
    }
}

/** Tolerance as a compact stepper; −/+ buttons are easy to hit and work with TalkBack. */
@Composable
private fun ToleranceStepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Tolerance", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { onChange((value - 8).coerceAtLeast(0)) }) { Text("−") }
        Text(
            "${(value / 2.55f).roundToInt()}%",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp).semantics { contentDescription = "Tolerance ${(value / 2.55f).roundToInt()} percent" },
        )
        TextButton(onClick = { onChange((value + 8).coerceAtMost(255)) }) { Text("+") }
    }
}
