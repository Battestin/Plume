package app.plume.draw.ui.gallery

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.plume.draw.AppViewModel
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ProjectInfo
import app.plume.draw.R
import app.plume.draw.ui.editor.PanelSurface
import app.plume.draw.ui.editor.RenameDialog
import app.plume.draw.ui.editor.SettingsContent
import app.plume.draw.ui.editor.text
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(vm: AppViewModel) {
    var showNew by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectInfo?>(null) }
    var deleting by remember { mutableStateOf<ProjectInfo?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val msg = vm.galleryMessage?.text()
    LaunchedEffect(vm.galleryMessage) {
        if (msg != null) { snackbar.showSnackbar(msg); vm.galleryMessage = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_artworks), fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = { settingsOpen = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNew = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_canvas)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (vm.projects.isEmpty()) {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.no_artworks), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.no_artworks_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = { showNew = true }, modifier = Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.new_canvas)) }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(180.dp),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(vm.projects, key = { it.id }) { p ->
                        ProjectCard(
                            p = p,
                            thumbsVersion = vm.thumbsVersion,
                            onOpen = { vm.open(p.id) },
                            onRename = { renaming = p },
                            onExport = { vm.exportProject(p.id) },
                            onDelete = { deleting = p },
                        )
                    }
                }
            }
        }
    }

    if (showNew) {
        val paper = stringResource(R.string.layer_paper)
        val first = stringResource(R.string.layer_n, 1)
        NewCanvasDialog(onDismiss = { showNew = false }) { name, w, h ->
            showNew = false
            vm.create(name, w, h, paper, first)
        }
    }
    if (settingsOpen) {
        Dialog(onDismissRequest = { settingsOpen = false }) {
            PanelSurface(
                title = stringResource(R.string.settings),
                onClose = { settingsOpen = false },
                modifier = Modifier.widthIn(max = 480.dp).heightIn(max = 640.dp),
            ) {
                SettingsContent(Modifier.verticalScroll(rememberScrollState()).padding(12.dp))
            }
        }
    }
    renaming?.let { p ->
        RenameDialog(stringResource(R.string.rename_artwork), p.name, onDismiss = { renaming = null }) {
            vm.rename(p.id, it)
            renaming = null
        }
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_artwork_title, p.name)) },
            text = { Text(stringResource(R.string.delete_artwork_desc)) },
            confirmButton = {
                TextButton(onClick = { vm.delete(p.id); deleting = null }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ProjectCard(
    p: ProjectInfo,
    thumbsVersion: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val thumb by produceState<ImageBitmap?>(null, p.id, p.modified, thumbsVersion) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(p.thumbnail.path)?.asImageBitmap() }.getOrNull()
        }
    }
    Card(shape = RoundedCornerShape(16.dp)) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color(0xFFE6E6E6))
                    .clickable(onClickLabel = stringResource(R.string.open_named, p.name), role = Role.Button, onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) {
                thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp)) }
            }
            Row(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${p.width} × ${p.height} · ${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(p.modified))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.options_for, p.name)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.open)) }, onClick = { menu = false; onOpen() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_png)) }, onClick = { menu = false; onExport() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}

private data class SizePreset(val labelRes: Int, val w: Int, val h: Int)

private val presets = listOf(
    SizePreset(R.string.preset_tablet_landscape, 2560, 1600),
    SizePreset(R.string.preset_tablet_portrait, 1600, 2560),
    SizePreset(R.string.preset_square, 2048, 2048),
    SizePreset(R.string.preset_full_hd, 1920, 1080),
    SizePreset(R.string.preset_phone_wallpaper, 1080, 1920),
    SizePreset(R.string.preset_small_sketch, 1200, 900),
)

@Composable
private fun NewCanvasDialog(onDismiss: () -> Unit, onCreate: (String, Int, Int) -> Unit) {
    val untitled = stringResource(R.string.untitled)
    var name by remember { mutableStateOf(untitled) }
    var selected by remember { mutableStateOf(0) } // index in presets, or -1 for custom
    var customW by remember { mutableStateOf("2000") }
    var customH by remember { mutableStateOf("2000") }
    val cw = customW.toIntOrNull()
    val ch = customH.toIntOrNull()
    val customValid = cw != null && ch != null && cw in 16..ProjectIO.MAX_SIDE && ch in 16..ProjectIO.MAX_SIDE
    val canCreate = selected >= 0 || customValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_canvas)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                presets.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected == i, role = Role.RadioButton) { selected = i }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected == i, onClick = null)
                        Text("${stringResource(p.labelRes)}  ·  ${p.w} × ${p.h}", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().selectable(selected == -1, role = Role.RadioButton) { selected = -1 }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected == -1, onClick = null)
                    Text(stringResource(R.string.custom_size), modifier = Modifier.padding(start = 8.dp))
                }
                if (selected == -1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            customW, { customW = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.width)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp),
                        )
                        OutlinedTextField(
                            customH, { customH = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.height)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp),
                        )
                    }
                    if (!customValid) {
                        Text(
                            stringResource(R.string.size_limits, ProjectIO.MAX_SIDE),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canCreate, onClick = {
                if (selected >= 0) onCreate(name, presets[selected].w, presets[selected].h)
                else if (cw != null && ch != null) onCreate(name, cw, ch)
            }) { Text(stringResource(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
