package app.plume.draw.ui.gallery

import app.plume.draw.ui.SafeArea
import androidx.compose.foundation.layout.windowInsetsPadding
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.FileOpen
import app.plume.draw.ATELIER_WALL
import app.plume.draw.HomeScene
import app.plume.draw.AppSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import app.plume.draw.ui.atelier.GardenView
import androidx.compose.material.icons.outlined.Brush
import app.plume.draw.ui.bench.BrushBenchScreen
import app.plume.draw.ui.atelier.StudioLabels
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import app.plume.draw.ui.hints.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.plume.draw.AppViewModel
import app.plume.draw.R
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ProjectInfo
import app.plume.draw.engine.StartNames
import app.plume.draw.ui.atelier.AtelierPalette
import app.plume.draw.ui.atelier.AtelierView
import app.plume.draw.ui.atelier.drawClassicGalleryWall
import app.plume.draw.ui.atelier.drawStudioGalleryWall
import app.plume.draw.ui.atelier.ClassicAtelierView
import app.plume.draw.ui.atelier.ClassicLabels
import app.plume.draw.ui.atelier.rememberAtelierPalette
import app.plume.draw.ui.atelier.rememberReduceMotion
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

private enum class HomeView { ATELIER, GALLERY }

@Composable
fun GalleryScreen(vm: AppViewModel) {
    val p = rememberAtelierPalette()
    var view by rememberSaveable { mutableStateOf(HomeView.ATELIER) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectInfo?>(null) }
    var deleting by remember { mutableStateOf<ProjectInfo?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var gardenOpen by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<ProjectInfo?>(null) }
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share)
    val snackbar = remember { SnackbarHostState() }
    val reduceMotion = rememberReduceMotion()
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    // Project files (.plume): the system file picker chooses where; no storage permission needed.
    var exportingId by rememberSaveable { mutableStateOf<String?>(null) }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val id = exportingId
        exportingId = null
        if (uri != null && id != null) vm.exportProjectFile(id, uri)
    }
    // Layered Photoshop files (.psd), saved the same way.
    var psdId by rememberSaveable { mutableStateOf<String?>(null) }
    val exportPsd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/vnd.adobe.photoshop")) { uri ->
        val id = psdId
        psdId = null
        if (uri != null && id != null) vm.exportProjectPsd(id, uri)
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importProjectFile(uri)
    }
    val onImport = { importFile.launch(arrayOf("*/*")) }

    val msg = vm.galleryMessage?.text()
    LaunchedEffect(vm.galleryMessage) {
        if (msg != null) { snackbar.showSnackbar(msg); vm.galleryMessage = null }
    }
    val safeStartMsg = stringResource(R.string.msg_safe_start)
    var safeStartShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (AppSettings.safeStart && !safeStartShown) {
            safeStartShown = true
            snackbar.showSnackbar(safeStartMsg)
        }
    }
    BackHandler(enabled = view == HomeView.GALLERY && !showNew) { view = HomeView.ATELIER }

    // The easel holds the latest artwork; the crate shows the chosen works first, then the latest.
    val latest = vm.projects.maxByOrNull { it.modified }
    val picks = AppSettings.atelierPicks.mapNotNull { id -> vm.projects.firstOrNull { it.id == id } }
    val recent = (picks + vm.projects.filter { it !in picks }).take(ATELIER_WALL)
    val shown = listOfNotNull(latest) + recent
    val shownKey = shown.map { it.id to it.modified }
    val thumbs by produceState(emptyList<ImageBitmap?>(), shownKey, vm.thumbsVersion) {
        // After a launch that closed by itself, the studio shows no artworks for this session.
        if (AppSettings.safeStart) return@produceState
        value = withContext(Dispatchers.IO) {
            shown.map { info -> runCatching { BitmapFactory.decodeFile(info.thumbnail.path)?.asImageBitmap() }.getOrNull() }
        }
    }
    val easelWork = if (latest != null) thumbs.getOrNull(0) else null
    val crateWorks = if (latest != null) thumbs.drop(1) else thumbs
    var benchOpen by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(p.wallBottom)) {
        // Zoom into the wall art when opening the gallery, back out when leaving it.
        // Zoom toward where the works are: the wall of works, or the crate under the table.
        val studio = AppSettings.homeScene == HomeScene.STUDIO
        val origin = when {
            studio -> TransformOrigin(0.27f, 0.88f)
            portrait -> TransformOrigin(0.74f, 0.26f)
            else -> TransformOrigin(0.58f, 0.27f)
        }
        AnimatedContent(
            targetState = view,
            transitionSpec = {
                if (reduceMotion) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else if (targetState == HomeView.GALLERY) {
                    (fadeIn(tween(380, delayMillis = 140)) + scaleIn(tween(520), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(420)) + scaleOut(tween(520), targetScale = 1.6f, transformOrigin = origin))
                } else {
                    (fadeIn(tween(420)) + scaleIn(tween(520), initialScale = 1.6f, transformOrigin = origin)) togetherWith
                        (fadeOut(tween(300)) + scaleOut(tween(420), targetScale = 0.94f))
                }
            },
            label = "home",
        ) { v ->
            when (v) {
                HomeView.ATELIER -> AtelierHome(
                    p = p,
                    count = vm.projects.size,
                    work = easelWork,
                    crateWorks = crateWorks,
                    hasWork = latest != null,
                    animate = !AppSettings.safeStart && !gardenOpen && !showNew && !settingsOpen && !benchOpen,
                    onGallery = { view = HomeView.GALLERY },
                    onNew = { showNew = true },
                    onBrushes = { benchOpen = true },
                    onContinue = { if (latest != null) vm.open(latest.id) else showNew = true },
                    onWindow = { gardenOpen = true },
                    onSettings = { settingsOpen = true },
                )
                HomeView.GALLERY -> GalleryWall(
                    p = p,
                    vm = vm,
                    onBack = { view = HomeView.ATELIER },
                    onNew = { showNew = true },
                    onSettings = { settingsOpen = true },
                    onRename = { renaming = it },
                    onShare = { sharing = it },
                    onDelete = { deleting = it },
                    onExportFile = { info ->
                        exportingId = info.id
                        val safe = info.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "artwork" }
                        exportFile.launch("$safe.plume")
                    },
                    onExportPsd = { info ->
                        psdId = info.id
                        val safe = info.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "artwork" }
                        exportPsd.launch("$safe.psd")
                    },
                    onImport = onImport,
                )
            }
        }
        // The garden outside the window (a small surprise behind the French doors).
        AnimatedVisibility(
            visible = gardenOpen && view == HomeView.ATELIER,
            enter = fadeIn(tween(if (reduceMotion) 120 else 450)),
            exit = fadeOut(tween(if (reduceMotion) 120 else 300)),
        ) {
            GardenView(p, animate = !AppSettings.safeStart, onClose = { gardenOpen = false }, modifier = Modifier.fillMaxSize())
        }
        // The brush bench: try, make and adjust brushes and colors, on their own screen.
        AnimatedVisibility(
            visible = benchOpen,
            enter = if (reduceMotion) fadeIn() else slideInVertically(tween(320)) { it / 8 } + fadeIn(tween(240)),
            exit = if (reduceMotion) fadeOut() else slideOutVertically(tween(260)) { it / 8 } + fadeOut(tween(200)),
        ) {
            BrushBenchScreen(p, onClose = { benchOpen = false })
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding())
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(SafeArea.bottom).padding(bottom = 24.dp))

        AnimatedVisibility(
            visible = showNew,
            enter = if (reduceMotion) fadeIn() else slideInVertically(tween(320)) { it / 8 } + fadeIn(tween(240)),
            exit = if (reduceMotion) fadeOut() else slideOutVertically(tween(260)) { it / 8 } + fadeOut(tween(200)),
        ) {
            val names = startNames()
            NewCanvasScreen(
                p = p,
                portraitScreen = portrait,
                onDismiss = { showNew = false },
                onCreate = { spec, photo, use ->
                    showNew = false
                    vm.create(spec, names, photo, use)
                },
            )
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
    sharing?.let { info ->
        val preview = remember(info.id) { runCatching { BitmapFactory.decodeFile(info.thumbnail.path) }.getOrNull() }
        ShareDialog(
            preview = preview,
            canShareVideo = false,
            videoProgress = null,
            onShare = { o ->
                sharing = null
                vm.shareProject(info.id, o) { uri, mime -> startShare(context, uri, mime, shareTitle) }
            },
            onDismiss = { sharing = null },
        )
    }
    renaming?.let { info ->
        RenameDialog(stringResource(R.string.rename_artwork), info.name, onDismiss = { renaming = null }) {
            vm.rename(info.id, it)
            renaming = null
        }
    }
    deleting?.let { info ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_artwork_title, info.name)) },
            text = { Text(stringResource(R.string.delete_artwork_desc)) },
            confirmButton = {
                TextButton(onClick = { vm.delete(info.id); deleting = null }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Translated names for the layers a new canvas starts with. */
@Composable
private fun startNames(): StartNames {
    val res = LocalContext.current.resources
    return StartNames(
        paper = stringResource(R.string.layer_paper),
        lines = stringResource(R.string.layer_paper_lines),
        photo = stringResource(R.string.layer_photo),
        layerN = { n -> res.getString(R.string.layer_n, n) },
        sketch = stringResource(R.string.layer_sketch),
        ink = stringResource(R.string.layer_ink),
        color = stringResource(R.string.layer_color),
        texture = stringResource(R.string.layer_texture),
    )
}

// ---------------------------------------------------------------- The atelier

@Composable
private fun AtelierHome(
    p: AtelierPalette,
    count: Int,
    work: ImageBitmap?,
    crateWorks: List<ImageBitmap?>,
    hasWork: Boolean,
    animate: Boolean,
    onGallery: () -> Unit,
    onNew: () -> Unit,
    onBrushes: () -> Unit,
    onContinue: () -> Unit,
    onWindow: () -> Unit,
    onSettings: () -> Unit,
) {
    // The room starts below the title bar (on a ceiling band), so the bar never covers it.
    val statusTop = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toFloat() }
    var barBottom by remember { mutableFloatStateOf(0f) }
    val fallback = with(LocalDensity.current) { 88.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        val topInset = if (barBottom > 0f) barBottom else statusTop + fallback
        if (AppSettings.homeScene == HomeScene.CLASSIC) ClassicAtelierView(
            p = p,
            works = crateWorks,
            labels = ClassicLabels(
                wall = stringResource(R.string.studio_wall),
                easel = stringResource(R.string.easel_new_canvas),
                window = stringResource(R.string.window_garden),
                wallShort = stringResource(R.string.gallery),
                easelShort = stringResource(R.string.new_canvas),
            ),
            topInset = topInset,
            animate = animate,
            showLabels = AppSettings.studioHints,
            onOpenGallery = onGallery,
            onNewCanvas = onNew,
            onOpenWindow = onWindow,
            modifier = Modifier.fillMaxSize(),
        ) else AtelierView(
            p = p,
            work = work,
            crateWorks = crateWorks,
            labels = StudioLabels(
                table = stringResource(R.string.studio_table),
                brushes = stringResource(R.string.studio_brushes),
                easel = stringResource(if (hasWork) R.string.studio_easel else R.string.easel_new_canvas),
                crate = stringResource(R.string.studio_crate),
                window = stringResource(R.string.window_garden),
                tableShort = stringResource(R.string.new_canvas),
                brushesShort = stringResource(R.string.hint_brushes),
                easelShort = stringResource(if (hasWork) R.string.hint_continue else R.string.hint_start),
                crateShort = stringResource(R.string.gallery),
            ),
            topInset = topInset,
            animate = animate,
            showLabels = AppSettings.studioHints,
            onNewCanvas = onNew,
            onBrushes = onBrushes,
            onContinue = onContinue,
            onOpenGallery = onGallery,
            onOpenWindow = onWindow,
            modifier = Modifier.fillMaxSize(),
        )
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { barBottom = it.boundsInParent().bottom }
                .windowInsetsPadding(SafeArea.top)
                .padding(12.dp),
        ) {
            val compact = maxWidth < 600.dp
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                // A small museum plaque with the title.
                Surface(
                    color = p.placard.copy(alpha = 0.92f),
                    contentColor = p.ink,
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 3.dp,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            stringResource(R.string.atelier), fontFamily = FontFamily.Serif, fontSize = if (compact) 22.sp else 26.sp,
                            fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            when {
                                AppSettings.homeScene == HomeScene.STUDIO && count > 0 -> stringResource(R.string.atelier_hint_works_studio, count)
                                AppSettings.homeScene == HomeScene.STUDIO -> stringResource(R.string.atelier_hint_empty_studio)
                                count > 0 -> stringResource(R.string.atelier_hint_works, count)
                                else -> stringResource(R.string.atelier_hint_empty)
                            },
                            fontSize = 12.sp, color = p.inkSoft, maxLines = 2,
                        )
                    }
                }
                Surface(
                    color = p.placard.copy(alpha = 0.92f),
                    contentColor = p.ink,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 3.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                        if (compact) {
                            IconButton(onClick = onGallery) { Icon(Icons.Outlined.Collections, stringResource(R.string.gallery)) }
                            IconButton(onClick = onBrushes) { Icon(Icons.Outlined.Brush, stringResource(R.string.brush_bench)) }
                            IconButton(onClick = onNew) { Icon(PlumeIcons.Easel, stringResource(R.string.new_canvas)) }
                        } else {
                            TextButton(onClick = onGallery) {
                                Icon(Icons.Outlined.Collections, contentDescription = null, tint = p.ink)
                                Text(stringResource(R.string.gallery), color = p.ink, modifier = Modifier.padding(start = 8.dp))
                            }
                            TextButton(onClick = onBrushes) {
                                Icon(Icons.Outlined.Brush, contentDescription = null, tint = p.ink)
                                Text(stringResource(R.string.hint_brushes), color = p.ink, modifier = Modifier.padding(start = 8.dp))
                            }
                            TextButton(onClick = onNew) {
                                Icon(PlumeIcons.Easel, contentDescription = null, tint = p.ink)
                                Text(stringResource(R.string.new_canvas), color = p.ink, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                        IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.settings)) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- The gallery wall

@Composable
private fun GalleryWall(
    p: AtelierPalette,
    vm: AppViewModel,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onRename: (ProjectInfo) -> Unit,
    onShare: (ProjectInfo) -> Unit,
    onDelete: (ProjectInfo) -> Unit,
    onExportFile: (ProjectInfo) -> Unit,
    onExportPsd: (ProjectInfo) -> Unit,
    onImport: () -> Unit,
) {
    val studio = AppSettings.homeScene == HomeScene.STUDIO
    Column(Modifier.fillMaxSize().drawBehind { if (studio) drawStudioGalleryWall(p) else drawClassicGalleryWall(p) }) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(SafeArea.top).padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back_to_atelier), tint = p.ink)
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    stringResource(R.string.gallery), fontFamily = FontFamily.Serif, fontSize = 30.sp, color = p.ink,
                    fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.works_count, vm.projects.size), fontFamily = FontFamily.Serif, fontSize = 14.sp, color = p.inkSoft)
            }
            IconButton(onClick = onImport) { Icon(Icons.Outlined.FileOpen, stringResource(R.string.import_project), tint = p.ink) }
            FilledTonalButton(onClick = onNew) {
                Icon(PlumeIcons.Easel, contentDescription = null)
                Text(stringResource(R.string.new_canvas), modifier = Modifier.padding(start = 8.dp))
            }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.settings), tint = p.ink) }
        }
        if (vm.projects.isEmpty() && !vm.loading) {
            EmptyStudio(p, onNew, onImport)
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(220.dp),
                contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 12.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(36.dp),
                verticalItemSpacing = 40.dp,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(SafeArea.bottom),
            ) {
                items(vm.projects, key = { it.id }) { info ->
                    FramedWork(
                        p = p,
                        info = info,
                        thumbsVersion = vm.thumbsVersion,
                        hung = info.id in AppSettings.atelierPicks,
                        onToggleHung = { vm.toggleAtelierPick(info.id) },
                        onExportFile = { onExportFile(info) },
                        onExportPsd = { onExportPsd(info) },
                        onOpen = { vm.open(info.id) },
                        onRename = { onRename(info) },
                        onExport = { vm.exportProject(info.id, it) },
                        onShare = { onShare(info) },
                        onDelete = { onDelete(info) },
                    )
                }
                item(span = StaggeredGridItemSpan.FullLine) { Box(Modifier.height(8.dp)) }
            }
        }
    }
}

private enum class FrameStyle { GILT, BLACK, OAK }

/** A work in a frame with a mat, lit by a brass picture light, with a museum label under it. */
@Composable
private fun FramedWork(
    p: AtelierPalette,
    info: ProjectInfo,
    thumbsVersion: Int,
    hung: Boolean,
    onToggleHung: () -> Unit,
    onExportFile: () -> Unit,
    onExportPsd: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onExport: (ProjectIO.ImageFormat) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val thumb by produceState<ImageBitmap?>(null, info.id, info.modified, thumbsVersion) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(info.thumbnail.path)?.asImageBitmap() }.getOrNull()
        }
    }
    val style = FrameStyle.entries[abs(info.id.hashCode()) % FrameStyle.entries.size]
    val (light, dark) = when (style) {
        FrameStyle.GILT -> p.frame to p.frameDark
        FrameStyle.BLACK -> Color(0xFF2E2A26) to Color(0xFF110F0D)
        FrameStyle.OAK -> p.wood to p.woodDark
    }
    val glow = if (p.lampOn) Color(0x55FFD596) else Color(0x30FFF6E0)
    val ratio = (info.width / info.height.toFloat()).coerceIn(0.35f, 3f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Picture light.
        Canvas(Modifier.fillMaxWidth(0.5f).height(18.dp)) {
            drawLine(p.brassDark, Offset(size.width / 2f, size.height), Offset(size.width / 2f, size.height * 0.4f), 2.dp.toPx())
            drawRoundRect(p.brass, Offset(0f, 0f), Size(size.width, size.height * 0.45f), CornerRadius(size.height * 0.22f))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(14.dp, RectangleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .background(Brush.linearGradient(listOf(light, dark, light, dark)))
                .clickable(onClickLabel = stringResource(R.string.open_named, info.name), role = Role.Button, onClick = onOpen)
                .padding(9.dp)
                .background(p.mat)
                .padding(14.dp)
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width / 2f, -size.height * 0.1f), size.maxDimension * 0.9f))
                },
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(Color.White)) {
                thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
        }
        Surface(
            color = p.placard,
            contentColor = p.ink,
            shape = RoundedCornerShape(4.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.padding(top = 14.dp).widthIn(max = 260.dp),
        ) {
            Row(Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hung) {
                    // A small brass pin: this work hangs in the atelier.
                    Icon(
                        Icons.Filled.PushPin, contentDescription = stringResource(R.string.hung_in_atelier),
                        tint = p.brassDark, modifier = Modifier.padding(end = 6.dp).size(16.dp),
                    )
                }
                Column(Modifier.weight(1f, fill = false).padding(vertical = 6.dp)) {
                    Text(info.name, fontFamily = FontFamily.Serif, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = p.ink)
                    Text(
                        "${info.width} × ${info.height} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(info.modified))}",
                        fontSize = 11.sp, color = p.inkSoft, maxLines = 1,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.options_for, info.name), tint = p.inkSoft)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.open)) }, onClick = { menu = false; onOpen() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share_to_social)) }, onClick = { menu = false; onShare() })
                        DropdownMenuItem(
                            text = { Text(stringResource(if (hung) R.string.take_down_from_atelier else R.string.hang_in_atelier)) },
                            onClick = { menu = false; onToggleHung() },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_png)) }, onClick = { menu = false; onExport(ProjectIO.ImageFormat.PNG) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_jpg)) }, onClick = { menu = false; onExport(ProjectIO.ImageFormat.JPG) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_psd_menu)) }, onClick = { menu = false; onExportPsd() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_project_file)) }, onClick = { menu = false; onExportFile() })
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

/** An easel with a blank canvas waiting, for the empty gallery. */
@Composable
private fun SmallEasel(p: AtelierPalette, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.03f
        drawLine(p.woodDark, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.56f, h * 0.96f), stroke * 0.8f, StrokeCap.Round)
        drawLine(p.wood, Offset(w * 0.5f, h * 0.04f), Offset(w * 0.2f, h * 0.98f), stroke, StrokeCap.Round)
        drawLine(p.wood, Offset(w * 0.5f, h * 0.04f), Offset(w * 0.8f, h * 0.98f), stroke, StrokeCap.Round)
        val cw = w * 0.62f
        val ch = h * 0.46f
        val left = (w - cw) / 2f
        val top = h * 0.14f
        drawRect(Color.Black.copy(alpha = 0.16f), Offset(left + stroke, top + stroke), Size(cw, ch))
        drawRect(p.canvas, Offset(left, top), Size(cw, ch))
        drawRect(p.wood, Offset(left - stroke, top + ch), Size(cw + stroke * 2, stroke * 1.4f))
        drawRect(p.woodDark, Offset(w * 0.5f - stroke * 1.5f, top - stroke), Size(stroke * 3, stroke * 1.2f))
    }
}

@Composable
private fun EmptyStudio(p: AtelierPalette, onNew: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(SafeArea.bottom).padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SmallEasel(p, Modifier.size(180.dp, 220.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.new_canvas), onClick = onNew))
        Text(stringResource(R.string.no_artworks), fontFamily = FontFamily.Serif, fontSize = 24.sp, color = p.ink, modifier = Modifier.padding(top = 20.dp))
        Text(stringResource(R.string.no_artworks_desc), color = p.inkSoft, modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp))
        FilledTonalButton(onClick = onNew, modifier = Modifier.padding(top = 20.dp)) { Text(stringResource(R.string.create_canvas)) }
        TextButton(onClick = onImport, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.import_project)) }
    }
}
