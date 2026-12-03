package app.plume.draw.ui.gallery

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.plume.draw.AppViewModel
import app.plume.draw.R
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ProjectInfo
import app.plume.draw.ui.editor.PanelSurface
import app.plume.draw.ui.editor.PlumeIcons
import app.plume.draw.ui.editor.RenameDialog
import app.plume.draw.ui.editor.SettingsContent
import app.plume.draw.ui.editor.ShareDialog
import app.plume.draw.ui.editor.startShare
import app.plume.draw.ui.editor.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/**
 * Colors of the atelier. Day: a warm plaster wall in soft daylight.
 * Night: a deep blue-gray studio lit by one warm lamp. Both stay calm and low-contrast
 * around the artworks so the pictures are what stands out.
 */
private data class Atelier(
    val wallTop: Color,
    val wallBottom: Color,
    val light: Color,
    val canvasEdge: Color,
    val placard: Color,
    val ink: Color,
    val inkSoft: Color,
    val wood: Color,
    val woodDark: Color,
)

@Composable
private fun atelier(): Atelier = if (isSystemInDarkTheme()) {
    Atelier(
        wallTop = Color(0xFF242833), wallBottom = Color(0xFF16181E), light = Color(0x26FFB36B),
        canvasEdge = Color(0xFFE9E2D6), placard = Color(0xFF2B2F39), ink = Color(0xFFEDE7DD), inkSoft = Color(0xFFB9B2A6),
        wood = Color(0xFF8A6446), woodDark = Color(0xFF5E432F),
    )
} else {
    Atelier(
        wallTop = Color(0xFFF5F0E8), wallBottom = Color(0xFFE6DDCF), light = Color(0x80FFFFFF),
        canvasEdge = Color(0xFFF8F4EC), placard = Color(0xFFFFFCF6), ink = Color(0xFF3A342D), inkSoft = Color(0xFF7D7366),
        wood = Color(0xFFB98B5E), woodDark = Color(0xFF8C6340),
    )
}

/** The studio wall: a soft gradient with a pool of light near the top. */
private fun Modifier.wall(a: Atelier) = drawBehind {
    drawRect(Brush.verticalGradient(listOf(a.wallTop, a.wallBottom)))
    drawRect(
        Brush.radialGradient(
            listOf(a.light, Color.Transparent),
            center = Offset(size.width * 0.5f, -size.height * 0.05f),
            radius = size.maxDimension * 0.75f,
        ),
    )
}

@Composable
fun GalleryScreen(vm: AppViewModel) {
    val a = atelier()
    var showNew by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectInfo?>(null) }
    var deleting by remember { mutableStateOf<ProjectInfo?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<ProjectInfo?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareTitle = stringResource(R.string.share)
    val snackbar = remember { SnackbarHostState() }

    val msg = vm.galleryMessage?.text()
    LaunchedEffect(vm.galleryMessage) {
        if (msg != null) { snackbar.showSnackbar(msg); vm.galleryMessage = null }
    }

    Box(Modifier.fillMaxSize().wall(a)) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(200.dp),
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalItemSpacing = 32.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Header(a, vm.projects.size, onSettings = { settingsOpen = true })
            }
            if (vm.projects.isEmpty() && !vm.loading) {
                item(span = StaggeredGridItemSpan.FullLine) { EmptyStudio(a) { showNew = true } }
            }
            items(vm.projects, key = { it.id }) { p ->
                HangingCanvas(
                    a = a,
                    p = p,
                    thumbsVersion = vm.thumbsVersion,
                    onOpen = { vm.open(p.id) },
                    onRename = { renaming = p },
                    onExport = { vm.exportProject(p.id, it) },
                    onShare = { sharing = p },
                    onDelete = { deleting = p },
                )
            }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding())
        ExtendedFloatingActionButton(
            onClick = { showNew = true },
            icon = { Icon(PlumeIcons.Easel, contentDescription = null) },
            text = { Text(stringResource(R.string.new_canvas)) },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp),
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
    }

    if (showNew) {
        val paper = stringResource(R.string.layer_paper)
        val first = stringResource(R.string.layer_n, 1)
        NewCanvasDialog(a, onDismiss = { showNew = false }) { name, w, h ->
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
    sharing?.let { p ->
        val preview = remember(p.id) { runCatching { BitmapFactory.decodeFile(p.thumbnail.path) }.getOrNull() }
        ShareDialog(
            preview = preview,
            canShareVideo = false,
            videoProgress = null,
            onShare = { o ->
                sharing = null
                vm.shareProject(p.id, o) { uri, mime -> startShare(context, uri, mime, shareTitle) }
            },
            onDismiss = { sharing = null },
        )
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
private fun Header(a: Atelier, count: Int, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.atelier),
                fontFamily = FontFamily.Serif,
                fontSize = 40.sp,
                fontWeight = FontWeight.Medium,
                color = a.ink,
            )
            Text(
                stringResource(R.string.works_count, count),
                fontFamily = FontFamily.Serif,
                fontSize = 15.sp,
                color = a.inkSoft,
            )
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings), tint = a.ink)
        }
    }
}

/** An artwork shown as a stretched canvas hanging on the wall, with a small museum label. */
@Composable
private fun HangingCanvas(
    a: Atelier,
    p: ProjectInfo,
    thumbsVersion: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onExport: (ProjectIO.ImageFormat) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val thumb by produceState<ImageBitmap?>(null, p.id, p.modified, thumbsVersion) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(p.thumbnail.path)?.asImageBitmap() }.getOrNull()
        }
    }
    // A tiny, steady tilt per artwork makes the wall feel hand-hung.
    val tilt = ((abs(p.id.hashCode()) % 13) - 6) / 10f
    val ratio = p.width / p.height.toFloat()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .rotate(tilt)
                .shadow(14.dp, RoundedCornerShape(3.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .background(a.canvasEdge, RoundedCornerShape(3.dp))
                .clickable(onClickLabel = stringResource(R.string.open_named, p.name), role = Role.Button, onClick = onOpen)
                .padding(7.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(Color.White)) {
                thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
        }
        // Museum-style label under the canvas.
        Surface(
            color = a.placard,
            contentColor = a.ink,
            shape = RoundedCornerShape(4.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.padding(top = 14.dp).widthIn(max = 260.dp),
        ) {
            Row(Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false).padding(vertical = 6.dp)) {
                    Text(p.name, fontFamily = FontFamily.Serif, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = a.ink)
                    Text(
                        "${p.width} × ${p.height} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.modified))}",
                        fontSize = 11.sp,
                        color = a.inkSoft,
                        maxLines = 1,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.options_for, p.name), tint = a.inkSoft)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.open)) }, onClick = { menu = false; onOpen() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share_to_social)) }, onClick = { menu = false; onShare() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_png)) }, onClick = { menu = false; onExport(ProjectIO.ImageFormat.PNG) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_jpg)) }, onClick = { menu = false; onExport(ProjectIO.ImageFormat.JPG) })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

/** An easel with a blank canvas waiting. */
@Composable
private fun Easel(a: Atelier, canvasRatio: Float, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.022f
        // Legs and mast.
        drawLine(a.wood, Offset(w * 0.5f, h * 0.04f), Offset(w * 0.5f, h * 0.98f), stroke, StrokeCap.Round)
        drawLine(a.wood, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.2f, h * 0.98f), stroke, StrokeCap.Round)
        drawLine(a.wood, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.8f, h * 0.98f), stroke, StrokeCap.Round)
        // Canvas, fitted into the upper part and sitting on the shelf.
        val maxW = w * 0.78f
        val maxH = h * 0.58f
        val cw = if (canvasRatio >= maxW / maxH) maxW else maxH * canvasRatio
        val ch = if (canvasRatio >= maxW / maxH) maxW / canvasRatio else maxH
        val shelfY = h * 0.70f
        val left = (w - cw) / 2f
        val top = shelfY - ch
        drawRect(Color.Black.copy(alpha = 0.18f), Offset(left + stroke, top + stroke), Size(cw, ch))
        drawRect(a.canvasEdge, Offset(left, top), Size(cw, ch))
        drawRect(Color.White, Offset(left + stroke * 0.8f, top + stroke * 0.8f), Size(cw - stroke * 1.6f, ch - stroke * 1.6f))
        // Shelf.
        drawLine(a.woodDark, Offset(w * 0.22f, shelfY + stroke * 0.6f), Offset(w * 0.78f, shelfY + stroke * 0.6f), stroke * 1.4f, StrokeCap.Round)
    }
}

@Composable
private fun EmptyStudio(a: Atelier, onNew: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Easel(a, 0.8f, Modifier.size(200.dp, 240.dp))
        Text(
            stringResource(R.string.no_artworks),
            fontFamily = FontFamily.Serif, fontSize = 24.sp, color = a.ink, modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            stringResource(R.string.no_artworks_desc),
            color = a.inkSoft, modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp),
        )
        FilledTonalButton(onClick = onNew, modifier = Modifier.padding(top = 20.dp)) { Text(stringResource(R.string.stretch_canvas)) }
    }
}

private data class SizePreset(val labelRes: Int, val w: Int, val h: Int)

private val presets = listOf(
    SizePreset(R.string.preset_tablet_landscape, 2560, 1600),
    SizePreset(R.string.preset_tablet_portrait, 1600, 2560),
    SizePreset(R.string.preset_square, 2048, 2048),
    SizePreset(R.string.preset_full_hd, 1920, 1080),
    SizePreset(R.string.preset_phone_wallpaper, 1080, 1920),
    SizePreset(R.string.preset_a4, 2480, 3508),
    SizePreset(R.string.preset_small_sketch, 1200, 900),
)

/**
 * Choosing a new canvas like picking a stretched canvas for the easel: the preview on the
 * easel takes the chosen proportions as you change the size.
 */
@Composable
private fun NewCanvasDialog(a: Atelier, onDismiss: () -> Unit, onCreate: (String, Int, Int) -> Unit) {
    val untitled = stringResource(R.string.untitled)
    var name by remember { mutableStateOf(untitled) }
    var w by remember { mutableIntStateOf(presets[0].w) }
    var h by remember { mutableIntStateOf(presets[0].h) }
    var tw by remember { mutableStateOf(w.toString()) }
    var th by remember { mutableStateOf(h.toString()) }
    fun setSize(nw: Int, nh: Int) { w = nw; h = nh; tw = nw.toString(); th = nh.toString() }
    val valid = w in 16..ProjectIO.MAX_SIDE && h in 16..ProjectIO.MAX_SIDE
    val scheme = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surface,
            contentColor = scheme.onSurface,
            modifier = Modifier.padding(16.dp).widthIn(max = 720.dp).fillMaxWidth(),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text(stringResource(R.string.stretch_new_canvas), fontFamily = FontFamily.Serif, fontSize = 26.sp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .wall(a)
                        .semantics { contentDescription = "$w × $h" },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Easel(a, w / h.toFloat(), Modifier.size(220.dp, 240.dp))
                        Text("$w × $h px", fontFamily = FontFamily.Serif, color = a.ink, fontSize = 16.sp)
                    }
                    IconButton(onClick = { setSize(h, w) }, modifier = Modifier.align(Alignment.TopEnd)) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = stringResource(R.string.swap_orientation), tint = a.ink)
                    }
                }
                // Presets as little canvases in their real proportions.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    presets.forEach { p ->
                        val selected = p.w == w && p.h == h
                        val border by animateColorAsState(if (selected) scheme.primary else scheme.outlineVariant, label = "preset")
                        Column(
                            Modifier
                                .width(96.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(14.dp))
                                .semantics { this.selected = selected }
                                .clickable(role = Role.RadioButton) { setSize(p.w, p.h) }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                val r = p.w / p.h.toFloat()
                                val bw = if (r >= 1f) 44.dp else 44.dp * r
                                val bh = if (r >= 1f) 44.dp / r else 44.dp
                                Box(Modifier.size(bw, bh).shadow(2.dp).background(Color.White).border(1.dp, a.canvasEdge))
                            }
                            Text(stringResource(p.labelRes), fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        tw, { v -> tw = v.filter(Char::isDigit).take(4); tw.toIntOrNull()?.let { w = it } },
                        label = { Text(stringResource(R.string.width)) }, singleLine = true, suffix = { Text("px") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        th, { v -> th = v.filter(Char::isDigit).take(4); th.toIntOrNull()?.let { h = it } },
                        label = { Text(stringResource(R.string.height)) }, singleLine = true, suffix = { Text("px") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                    )
                }
                if (!valid) {
                    Text(stringResource(R.string.size_limits, ProjectIO.MAX_SIDE), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    FilledTonalButton(enabled = valid, onClick = { onCreate(name, w, h) }) { Text(stringResource(R.string.stretch_canvas)) }
                }
            }
        }
    }
}
