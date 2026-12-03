package app.plume.draw.ui.editor

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.plume.draw.R
import app.plume.draw.engine.Folder
import app.plume.draw.engine.Layer
import app.plume.draw.engine.LayerBlendMode
import app.plume.draw.engine.LayerProps
import kotlin.math.roundToInt

@Composable
fun LayersPanel(c: EditorController, modifier: Modifier = Modifier) {
    // Reading the version refreshes this panel after any layer change.
    @Suppress("UNUSED_VARIABLE") val version = c.layersVersion
    var renaming by remember { mutableStateOf<Layer?>(null) }
    val haptic = rememberHaptic()

    PanelSurface(
        title = stringResource(R.string.layers),
        onClose = { c.panel = Panel.NONE },
        modifier = modifier,
        actions = {
            IconButton(onClick = { haptic(); c.addLayer() }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_layer))
            }
        },
    ) {
        // Rows top to bottom; a folder header sits above the first layer of each folder run.
        val rows = buildList<Any> {
            var lastFolder = 0L
            for (layer in c.doc.layers.asReversed()) {
                val folder = c.doc.folderById(layer.folderId)
                if (folder != null && folder.id != lastFolder) add(folder)
                lastFolder = folder?.id ?: 0L
                if (folder == null || !folder.collapsed) add(layer)
            }
        }
        LazyColumn(
            Modifier.heightIn(max = 360.dp).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(rows, key = { if (it is Layer) "l${it.id}" else "f${(it as Folder).id}${rows.indexOf(it)}" }) { row ->
                if (row is Folder) {
                    FolderRow(c, row)
                    return@items
                }
                val layer = row as Layer
                LayerRow(
                    inFolder = layer.folderId != 0L,
                    layer = layer,
                    active = layer.id == c.doc.activeLayerId,
                    onSelect = { haptic(); c.setActiveLayer(layer.id) },
                    onToggleVisible = {
                        haptic()
                        val before = layer.props
                        c.commitLayerProps(layer.id, before, before.copy(visible = !before.visible))
                    },
                    onToggleLock = {
                        haptic()
                        val before = layer.props
                        c.commitLayerProps(layer.id, before, before.copy(locked = !before.locked))
                    },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        c.activeLayer?.let { active ->
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ActiveLayerProperties(c, active, onRename = { renaming = active })
            }
        }
    }

    renaming?.let { layer ->
        RenameDialog(
            title = stringResource(R.string.rename_layer),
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
    inFolder: Boolean,
    layer: Layer,
    active: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) scheme.primary.copy(alpha = 0.16f) else Color.Transparent, label = "rowBg")
    val ring by animateColorAsState(if (active) scheme.primary else Color.Transparent, label = "rowRing")
    val contentAlpha by animateFloatAsState(if (layer.visible) 1f else 0.45f, label = "rowAlpha")
    val thumb = remember(layer.id, layer.contentVersion, layer.bitmap) {
        val s = 112f / maxOf(layer.bitmap.width, layer.bitmap.height)
        Bitmap.createScaledBitmap(
            layer.bitmap,
            (layer.bitmap.width * s).roundToInt().coerceAtLeast(1),
            (layer.bitmap.height * s).roundToInt().coerceAtLeast(1),
            true,
        ).asImageBitmap()
    }
    val hiddenWord = stringResource(R.string.state_hidden)
    val lockedWord = stringResource(R.string.state_locked)
    val clippedWord = stringResource(R.string.state_clipped)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.5.dp, ring, RoundedCornerShape(12.dp))
            .semantics {
                selected = active
                stateDescription = listOfNotNull(
                    hiddenWord.takeIf { !layer.visible },
                    lockedWord.takeIf { layer.locked },
                    clippedWord.takeIf { layer.clipping },
                ).joinToString(", ")
            }
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(start = if (inFolder) 24.dp else 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (layer.clipping) {
            // Clipped layers are indented with an arrow pointing at the layer they clip to.
            Icon(
                Icons.Outlined.SubdirectoryArrowRight,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Box(
            Modifier.size(56.dp, 42.dp).alpha(contentAlpha).clip(RoundedCornerShape(6.dp)).background(Color(0xFFE6E6E6)),
        ) {
            Image(thumb, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp).alpha(contentAlpha)) {
            Text(
                layer.name,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${stringResource(layer.blendMode.labelRes)} · ${(layer.opacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (layer.alphaLocked) {
                    Icon(Icons.Outlined.FilterNone, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
                }
            }
        }
        IconButton(onClick = onToggleLock) {
            Icon(
                if (layer.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                contentDescription = stringResource(if (layer.locked) R.string.unlock_named else R.string.lock_named, layer.name),
                tint = if (layer.locked) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
        IconButton(onClick = onToggleVisible) {
            Icon(
                if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = stringResource(if (layer.visible) R.string.hide_named else R.string.show_named, layer.name),
                tint = if (layer.visible) scheme.onSurface else scheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveLayerProperties(c: EditorController, layer: Layer, onRename: () -> Unit) {
    var blendOpen by remember { mutableStateOf(false) }
    var opacityStart by remember(layer.id) { mutableStateOf<LayerProps?>(null) }
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.blend_mode), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(100.dp))
            Box {
                OutlinedButton(onClick = { blendOpen = true }) { Text(stringResource(layer.blendMode.labelRes)) }
                DropdownMenu(expanded = blendOpen, onDismissRequest = { blendOpen = false }) {
                    LayerBlendMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(mode.labelRes),
                                    fontWeight = if (mode == layer.blendMode) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            trailingIcon = {
                                if (mode == layer.blendMode) Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                            },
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
            label = stringResource(R.string.opacity),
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
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        OptionRow(
            icon = Icons.Outlined.SubdirectoryArrowRight,
            title = stringResource(R.string.clip_to_below),
            description = stringResource(R.string.clip_to_below_desc),
            checked = layer.clipping,
            onChange = { on -> val b = layer.props; c.commitLayerProps(layer.id, b, b.copy(clipping = on)) },
        )
        OptionRow(
            icon = Icons.Outlined.Opacity,
            title = stringResource(R.string.lock_transparency),
            description = stringResource(R.string.lock_transparency_desc),
            checked = layer.alphaLocked,
            onChange = { on -> val b = layer.props; c.commitLayerProps(layer.id, b, b.copy(alphaLocked = on)) },
        )
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val count = c.doc.layers.size
            val index = c.doc.activeIndex
            ActionTile(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_up), { c.moveLayer(up = true) }, enabled = index < count - 1)
            ActionTile(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_down), { c.moveLayer(up = false) }, enabled = index > 0)
            ActionTile(Icons.Outlined.ContentCopy, stringResource(R.string.duplicate), { c.duplicateLayer() })
            ActionTile(Icons.Outlined.MergeType, stringResource(R.string.merge_down), { c.mergeDown() }, enabled = index > 0)
            ActionTile(Icons.Outlined.Edit, stringResource(R.string.rename), onRename)
            FolderTile(c, layer)
            ActionTile(Icons.Outlined.Tune, stringResource(R.string.adjust), { c.panel = Panel.ADJUST })
            ActionTile(Icons.Outlined.LayersClear, stringResource(R.string.clear), { c.clearLayer() })
            ActionTile(Icons.Outlined.Delete, stringResource(R.string.delete), { c.deleteLayer() }, enabled = count > 1, destructive = true)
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
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                singleLine = true,
                label = { Text(stringResource(R.string.name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim().ifEmpty { initial }) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun FolderRow(c: EditorController, f: Folder) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(role = Role.Button, onClickLabel = stringResource(if (f.collapsed) R.string.expand else R.string.collapse)) {
                haptic(); c.updateFolder(f.copy(collapsed = !f.collapsed), withHistory = false)
            }
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (f.collapsed) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore, contentDescription = null)
        Icon(if (f.collapsed) Icons.Outlined.FolderIcon else Icons.Outlined.FolderOpen, contentDescription = null, tint = scheme.primary)
        Text(
            f.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp).alpha(if (f.visible) 1f else 0.5f),
        )
        IconButton(onClick = { haptic(); c.updateFolder(f.copy(visible = !f.visible)) }) {
            Icon(
                if (f.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = stringResource(if (f.visible) R.string.hide_named else R.string.show_named, f.name),
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.options_for, f.name))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; renaming = true })
                DropdownMenuItem(text = { Text(stringResource(R.string.ungroup)) }, onClick = { menu = false; c.ungroupFolder(f) })
            }
        }
    }
    if (renaming) {
        RenameDialog(stringResource(R.string.rename_folder), f.name, onDismiss = { renaming = false }) {
            c.updateFolder(f.copy(name = it)); renaming = false
        }
    }
}

/** Folder actions for the active layer: new folder, move into one, or take it out. */
@Composable
private fun FolderTile(c: EditorController, layer: Layer) {
    var open by remember { mutableStateOf(false) }
    val newName = stringResource(R.string.folder_n, c.doc.folders.size + 1)
    Box {
        ActionTile(Icons.Outlined.FolderIcon, stringResource(R.string.folder), { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.new_folder)) }, onClick = { open = false; c.newFolderFromActive(newName) })
            c.doc.folders.filter { it.id != layer.folderId }.forEach { f ->
                DropdownMenuItem(text = { Text(stringResource(R.string.move_to_folder, f.name)) }, onClick = { open = false; c.moveActiveToFolder(f.id) })
            }
            if (layer.folderId != 0L) {
                DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_folder)) }, onClick = { open = false; c.moveActiveToFolder(0L) })
            }
        }
    }
}
