package app.plume.draw.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.plume.draw.engine.Layer
import app.plume.draw.engine.LayerBlendMode
import kotlin.math.roundToInt

@Composable
fun LayersPanel(c: EditorController, modifier: Modifier = Modifier) {
    // Reading the version makes this panel refresh after any layer change.
    @Suppress("UNUSED_VARIABLE") val version = c.layersVersion
    var renaming by remember { mutableStateOf<Layer?>(null) }

    PanelSurface(
        title = "Layers",
        onClose = { c.panel = Panel.NONE },
        modifier = modifier,
        actions = {
            IconButton(onClick = { c.addLayer() }) { Icon(Icons.Filled.Add, contentDescription = "Add layer") }
        },
    ) {
        val top = c.doc.layers.asReversed().toList()
        LazyColumn(
            Modifier.weight(1f, fill = false).heightIn(max = 420.dp).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(top, key = { it.id }) { layer ->
                LayerRow(
                    layer = layer,
                    active = layer.id == c.doc.activeLayerId,
                    onSelect = { c.setActiveLayer(layer.id) },
                    onToggleVisible = {
                        val before = layer.props
                        c.commitLayerProps(layer.id, before, before.copy(visible = !before.visible))
                    },
                    onToggleLock = {
                        val before = layer.props
                        c.commitLayerProps(layer.id, before, before.copy(locked = !before.locked))
                    },
                )
            }
        }

        c.activeLayer?.let { active ->
            ActiveLayerProperties(c, active, onRename = { renaming = active })
        }
    }

    renaming?.let { layer ->
        RenameDialog(
            title = "Rename layer",
            initial = layer.name,
            onDismiss = { renaming = null },
            onConfirm = { newName ->
                val before = layer.props
                c.commitLayerProps(layer.id, before, before.copy(name = newName))
                renaming = null
            },
        )
    }
}

@Composable
private fun LayerRow(
    layer: Layer,
    active: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val thumb = remember(layer.id, layer.contentVersion, layer.bitmap) {
        val s = 112f / maxOf(layer.bitmap.width, layer.bitmap.height)
        Bitmap.createScaledBitmap(
            layer.bitmap,
            (layer.bitmap.width * s).roundToInt().coerceAtLeast(1),
            (layer.bitmap.height * s).roundToInt().coerceAtLeast(1),
            true,
        ).asImageBitmap()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) scheme.primaryContainer else Color.Transparent)
            .border(BorderStroke(2.dp, if (active) scheme.primary else Color.Transparent), RoundedCornerShape(12.dp))
            .semantics { selected = active }
            .clickable(role = Role.Button, onClickLabel = "Select layer", onClick = onSelect)
            .padding(start = if (layer.clipping) 20.dp else 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(56.dp, 42.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE6E6E6)),
        ) {
            Image(thumb, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(layer.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val flags = buildList {
                add(layer.blendMode.label)
                add("${(layer.opacity * 100).roundToInt()}%")
                if (layer.clipping) add("clipped")
                if (layer.alphaLocked) add("alpha lock")
            }.joinToString(" · ")
            Text(flags, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        IconButton(onClick = onToggleLock) {
            Icon(
                if (layer.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription = if (layer.locked) "Unlock ${layer.name}" else "Lock ${layer.name}",
                tint = if (layer.locked) scheme.primary else scheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onToggleVisible) {
            Icon(
                if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}",
            )
        }
    }
}

@Composable
private fun ActiveLayerProperties(c: EditorController, layer: Layer, onRename: () -> Unit) {
    var blendOpen by remember { mutableStateOf(false) }
    var opacityStart by remember(layer.id) { mutableStateOf<app.plume.draw.engine.LayerProps?>(null) }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Blend mode", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
            Box {
                OutlinedButton(onClick = { blendOpen = true }) { Text(layer.blendMode.label) }
                DropdownMenu(expanded = blendOpen, onDismissRequest = { blendOpen = false }) {
                    LayerBlendMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                blendOpen = false
                                val before = layer.props
                                c.commitLayerProps(layer.id, before, before.copy(blendMode = mode))
                            },
                        )
                    }
                }
            }
        }
        LabeledSlider(
            label = "Opacity",
            value = layer.opacity,
            onValueChange = { v ->
                if (opacityStart == null) opacityStart = layer.props
                c.previewLayerProps(layer.id, layer.props.copy(opacity = v))
            },
            onValueChangeFinished = {
                val start = opacityStart
                if (start != null) c.commitLayerProps(layer.id, start, layer.props)
                opacityStart = null
            },
            valueRange = 0f..1f,
            valueText = "${(layer.opacity * 100).roundToInt()}%",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = layer.clipping,
                onClick = { val b = layer.props; c.commitLayerProps(layer.id, b, b.copy(clipping = !b.clipping)) },
                label = { Text("Clip to layer below") },
            )
            FilterChip(
                selected = layer.alphaLocked,
                onClick = { val b = layer.props; c.commitLayerProps(layer.id, b, b.copy(alphaLocked = !b.alphaLocked)) },
                label = { Text("Lock transparency") },
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { c.moveLayer(up = true) }) { Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Move layer up") }
            IconButton(onClick = { c.moveLayer(up = false) }) { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Move layer down") }
            IconButton(onClick = { c.duplicateLayer() }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate layer") }
            IconButton(onClick = { c.mergeDown() }) { Icon(Icons.Outlined.MergeType, contentDescription = "Merge into layer below") }
            IconButton(onClick = onRename) { Icon(Icons.Outlined.Edit, contentDescription = "Rename layer") }
            IconButton(onClick = { c.clearLayer() }) { Icon(Icons.Outlined.LayersClear, contentDescription = "Clear layer") }
            IconButton(onClick = { c.deleteLayer() }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete layer") }
        }
    }
}

@Composable
fun RenameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it.take(60) }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim().ifEmpty { initial }) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
