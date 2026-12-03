package app.plume.draw.ui.editor

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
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

private enum class LayersPage { LIST, OPTIONS }

/**
 * The layers panel. The list gets most of the room; under it sits a slim bar with the
 * active layer's blend mode, opacity and quick actions, and "More" opens a full page of
 * layer options. "Select" (or a long press on a row) switches to picking several layers
 * to delete, hide, show or move into a folder at once.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LayersPanel(c: EditorController, modifier: Modifier = Modifier) {
    // Reading the version refreshes this panel after any layer change.
    @Suppress("UNUSED_VARIABLE") val version = c.layersVersion
    var renaming by remember { mutableStateOf<Layer?>(null) }
    var page by remember { mutableStateOf(LayersPage.LIST) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val scheme = MaterialTheme.colorScheme

    // Forget picks of layers that no longer exist (after undo, delete, merge).
    val existing = c.doc.layers.map { it.id }.toSet()
    if (!existing.containsAll(selected)) selected = selected intersect existing
    fun exitSelection() { selecting = false; selected = emptySet() }
    BackHandler(enabled = selecting || page == LayersPage.OPTIONS) {
        if (selecting) exitSelection() else page = LayersPage.LIST
    }

    val optionsFor = c.activeLayer.takeIf { page == LayersPage.OPTIONS }
    PanelSurface(
        title = stringResource(if (optionsFor != null) R.string.layer_options else R.string.layers),
        onClose = { c.panel = Panel.NONE },
        modifier = modifier,
        actions = {
            if (optionsFor == null) {
                if (selecting) {
                    val all = selected.size == c.doc.layers.size
                    TextButton(onClick = { haptic(); selected = if (all) emptySet() else existing }) {
                        Text(stringResource(if (all) R.string.select_none else R.string.select_all))
                    }
                    TextButton(onClick = { exitSelection() }) { Text(stringResource(R.string.done)) }
                } else {
                    IconButton(onClick = { haptic(); selecting = true; selected = setOf(c.doc.activeLayerId) }) {
                        Icon(Icons.Outlined.Checklist, contentDescription = stringResource(R.string.select_layers))
                    }
                    IconButton(onClick = { haptic(); c.addLayer() }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_layer))
                    }
                }
            }
        },
    ) {
        if (optionsFor != null) {
            val active = optionsFor
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { page = LayersPage.LIST }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back_to_layers))
                }
                Text(active.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                ActiveLayerProperties(c, active, onRename = { renaming = active })
            }
        } else {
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
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(rows, key = { if (it is Layer) "l${it.id}" else "f${(it as Folder).id}${rows.indexOf(it)}" }) { row ->
                    if (row is Folder) {
                        FolderRow(c, row, selecting) { folderId ->
                            val inFolder = c.doc.layers.filter { it.folderId == folderId }.map { it.id }.toSet()
                            selected = if (selected.containsAll(inFolder)) selected - inFolder else selected + inFolder
                        }
                        return@items
                    }
                    val layer = row as Layer
                    LayerRow(
                        inFolder = layer.folderId != 0L,
                        layer = layer,
                        active = layer.id == c.doc.activeLayerId,
                        selecting = selecting,
                        checked = layer.id in selected,
                        onSelect = {
                            haptic()
                            if (selecting) selected = if (layer.id in selected) selected - layer.id else selected + layer.id
                            else c.setActiveLayer(layer.id)
                        },
                        onLongPress = {
                            haptic()
                            if (!selecting) { selecting = true; selected = setOf(layer.id) }
                        },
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
            HorizontalDivider(color = scheme.outlineVariant)
            if (selecting) {
                SelectionBar(c, selected, onDelete = { confirmDelete = true }, onDone = { exitSelection() })
            } else {
                c.activeLayer?.let { active -> QuickBar(c, active, onMore = { page = LayersPage.OPTIONS }) }
        }
        }
    }

    if (confirmDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_layers_title, n)) },
            text = { Text(stringResource(R.string.delete_layers_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    c.deleteLayers(selected)
                    exitSelection()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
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

/** The active layer's blend mode and opacity, plus the actions used most, in two slim rows. */
@Composable
private fun QuickBar(c: EditorController, layer: Layer, onMore: () -> Unit) {
    var blendOpen by remember { mutableStateOf(false) }
    var opacityStart by remember(layer.id) { mutableStateOf<LayerProps?>(null) }
    val scheme = MaterialTheme.colorScheme
    val opacityLabel = stringResource(R.string.opacity)
    val count = c.doc.layers.size
    val index = c.doc.activeIndex
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                OutlinedButton(onClick = { blendOpen = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(stringResource(layer.blendMode.labelRes), maxLines = 1)
                }
                BlendMenu(blendOpen, layer, onDismiss = { blendOpen = false }) { mode ->
                    blendOpen = false
                    val before = layer.props
                    c.commitLayerProps(layer.id, before, before.copy(blendMode = mode))
                }
            }
            Slider(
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
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp).semantics { contentDescription = opacityLabel },
            )
            Text("${(layer.opacity * 100).roundToInt()}%", fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { c.moveLayer(up = true) }, enabled = index < count - 1) {
                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.move_up))
            }
            IconButton(onClick = { c.moveLayer(up = false) }, enabled = index > 0) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.move_down))
            }
            IconButton(onClick = { c.duplicateLayer() }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.duplicate))
            }
            IconButton(onClick = { c.mergeDown() }, enabled = index > 0) {
                Icon(Icons.Outlined.MergeType, contentDescription = stringResource(R.string.merge_down))
            }
            IconButton(onClick = { c.deleteLayer() }, enabled = count > 1) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = if (count > 1) scheme.error else scheme.onSurface.copy(alpha = 0.38f))
            }
            TextButton(onClick = onMore) {
                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.more), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Actions for the picked layers. */
@Composable
private fun SelectionBar(c: EditorController, selected: Set<Long>, onDelete: () -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var folderOpen by remember { mutableStateOf(false) }
    val n = selected.size
    val any = n > 0
    val all = n >= c.doc.layers.size
    val newName = stringResource(R.string.folder_n, c.doc.folders.size + 1)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(
            if (all) stringResource(R.string.keep_one_layer) else stringResource(R.string.n_selected, n),
            style = MaterialTheme.typography.bodySmall,
            color = if (all) scheme.error else scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ActionTile(Icons.Outlined.VisibilityOff, stringResource(R.string.hide), { c.setLayersVisible(selected, false) }, enabled = any)
            ActionTile(Icons.Outlined.Visibility, stringResource(R.string.show), { c.setLayersVisible(selected, true) }, enabled = any)
            Box {
                ActionTile(Icons.Outlined.FolderIcon, stringResource(R.string.folder), { folderOpen = true }, enabled = any)
                DropdownMenu(expanded = folderOpen, onDismissRequest = { folderOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.new_folder_with_selected)) }, onClick = {
                        folderOpen = false; c.newFolderFromLayers(selected, newName); onDone()
                    })
                    c.doc.folders.forEach { f ->
                        DropdownMenuItem(text = { Text(stringResource(R.string.move_to_folder, f.name)) }, onClick = {
                            folderOpen = false; c.moveLayersToFolder(selected, f.id); onDone()
                        })
                    }
                    if (c.doc.layers.any { it.id in selected && it.folderId != 0L }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_folder)) }, onClick = {
                            folderOpen = false; c.moveLayersToFolder(selected, 0L); onDone()
                        })
                    }
                }
            }
            ActionTile(Icons.Outlined.Delete, stringResource(R.string.delete), onDelete, enabled = any && !all, destructive = true)
        }
    }
}

@Composable
private fun BlendMenu(open: Boolean, layer: Layer, onDismiss: () -> Unit, onPick: (LayerBlendMode) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        LayerBlendMode.entries.forEach { mode ->
            DropdownMenuItem(
                text = { Text(stringResource(mode.labelRes), fontWeight = if (mode == layer.blendMode) FontWeight.SemiBold else FontWeight.Normal) },
                trailingIcon = { if (mode == layer.blendMode) Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary) },
                onClick = { onPick(mode) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayerRow(
    inFolder: Boolean,
    layer: Layer,
    active: Boolean,
    selecting: Boolean,
    checked: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val highlight = if (selecting) checked else active
    val bg by animateColorAsState(if (highlight) scheme.primary.copy(alpha = 0.16f) else Color.Transparent, label = "rowBg")
    val ring by animateColorAsState(if (highlight) scheme.primary else Color.Transparent, label = "rowRing")
    val contentAlpha by animateFloatAsState(if (layer.visible) 1f else 0.45f, label = "rowAlpha")
    val thumb = remember(layer.id, layer.contentVersion, layer.bitmap) {
        val s = 144f / maxOf(layer.bitmap.width, layer.bitmap.height)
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
    val selectLabel = stringResource(R.string.select_layers)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.5.dp, ring, RoundedCornerShape(12.dp))
            .semantics {
                if (selecting) {
                    role = Role.Checkbox
                    toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                } else {
                    selected = active
                }
                stateDescription = listOfNotNull(
                    hiddenWord.takeIf { !layer.visible },
                    lockedWord.takeIf { layer.locked },
                    clippedWord.takeIf { layer.clipping },
                ).joinToString(", ")
            }
            .combinedClickable(onClick = onSelect, onLongClick = onLongPress, onLongClickLabel = selectLabel)
            .padding(start = if (inFolder) 22.dp else 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 6.dp))
        }
        if (layer.clipping) {
            // Clipped layers are indented with an arrow pointing at the layer they clip to.
            Icon(Icons.Outlined.SubdirectoryArrowRight, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        }
        Box(
            Modifier.size(64.dp, 48.dp).alpha(contentAlpha).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE6E6E6))
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(8.dp)),
        ) {
            Image(thumb, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp).alpha(contentAlpha)) {
            Text(layer.name, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${stringResource(layer.blendMode.labelRes)} · ${(layer.opacity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1,
                )
                if (layer.alphaLocked) Icon(Icons.Outlined.FilterNone, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
            }
        }
        if (!selecting) {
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveLayerProperties(c: EditorController, layer: Layer, onRename: () -> Unit) {
    var blendOpen by remember { mutableStateOf(false) }
    var opacityStart by remember(layer.id) { mutableStateOf<LayerProps?>(null) }

    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.blend_mode), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(100.dp))
            Box {
                OutlinedButton(onClick = { blendOpen = true }) { Text(stringResource(layer.blendMode.labelRes)) }
                BlendMenu(blendOpen, layer, onDismiss = { blendOpen = false }) { mode ->
                    blendOpen = false
                    val before = layer.props
                    c.commitLayerProps(layer.id, before, before.copy(blendMode = mode))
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
private fun FolderRow(c: EditorController, f: Folder, selecting: Boolean = false, onToggleSelect: (Long) -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (selecting) R.string.select_folder_layers else if (f.collapsed) R.string.expand else R.string.collapse),
            ) {
                haptic()
                if (selecting) onToggleSelect(f.id) else c.updateFolder(f.copy(collapsed = !f.collapsed), withHistory = false)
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
