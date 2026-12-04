package app.plume.draw.ui.editor

import app.plume.draw.ui.editor.gpu.ArtSurface
import app.plume.draw.ui.SafeArea
import androidx.compose.foundation.layout.windowInsetsPadding
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ToggleOff
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Intent
import app.plume.draw.AppSettings
import app.plume.draw.AppViewModel
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.Timelapse
import app.plume.draw.R
import app.plume.draw.engine.TransformMode
import app.plume.draw.ui.hints.hoverHint
import app.plume.draw.engine.RulerMode
import app.plume.draw.engine.SelectionMode
import app.plume.draw.engine.SymmetryMode
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Turns a UiText into a string in the current language. */
@Composable
fun UiText.text(): String {
    val args = args.map { if (it is UiText) it.text() else it }.toTypedArray()
    return stringResource(res, *args)
}

@Composable
fun EditorScreen(c: EditorController, vm: AppViewModel) {
    val context = LocalContext.current
    c.resolve = { id, args -> context.getString(id, *args) }
    val saving = vm.saving
    val onClose = { vm.closeEditor() }
    val onImport: (Uri) -> Unit = { vm.importIntoCurrent(it) }
    val pickReference = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.loadReference(uri)
    }
    val launchReferencePicker = { pickReference.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // Panels ask for the reference picker through the controller; a request is handled once,
    // even when the screen is rebuilt (rotation), so the picker never reopens by itself.
    var handledPickRequest by rememberSaveable { mutableIntStateOf(c.referencePickRequest) }
    LaunchedEffect(c.referencePickRequest) {
        if (c.referencePickRequest != handledPickRequest) {
            handledPickRequest = c.referencePickRequest
            launchReferencePicker()
        }
    }
    val shareTitle = stringResource(R.string.share)
    var sharing by remember { mutableStateOf(false) }
    // Opens the share dialog; the format chosen there wins over the one passed here.
    val onShare: (ProjectIO.ImageFormat) -> Unit = { sharing = true }
    var valueDialog by remember { mutableStateOf<String?>(null) } // "size" or "opacity"

    val snackbar = remember { SnackbarHostState() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var renaming by remember { mutableStateOf(false) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImport(uri)
    }

    val messageText = c.message?.text()
    LaunchedEffect(c.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            c.message = null
        }
    }

    // A gradient being adjusted follows the colors and the mode as they change.
    LaunchedEffect(c.primaryColor, c.secondaryColor, c.gradientMode) { c.refreshGradient() }
    // Opening the layers keeps the gradient first, so it lands on the layer it was made for.
    LaunchedEffect(c.panel) { if (c.panel == Panel.LAYERS) c.applyGradient() }

    // Back always does something visible: close the top-most thing first, then leave.
    BackHandler {
        when {
            c.panel == Panel.BRUSH_EDITOR -> c.panel = Panel.BRUSHES
            c.panel != Panel.NONE -> c.panel = Panel.NONE
            c.transformActive -> c.cancelTransform()
            c.gradientEditing -> c.cancelGradient()
            c.maskTarget -> c.setMaskEditing(false)
            c.focusMode -> c.focusMode = false
            else -> onClose()
        }
    }

    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().background(scheme.background)) {
        val wide = maxWidth >= 600.dp
        val railOnRight = AppSettings.leftHanded

        val ref = c.reference
        val split = ref != null && c.referenceMode == ReferenceMode.SPLIT
        val sideBySide = maxWidth > maxHeight
        val canvasModifier = Modifier.fillMaxSize()
        if (split && ref != null) {
            // Split screen: reference beside the canvas (landscape) or above it (portrait / phones).
            val total = with(androidx.compose.ui.platform.LocalDensity.current) { (if (sideBySide) maxWidth else maxHeight).toPx() }
            val refFirst = !sideBySide || railOnRight
            val refPane: @Composable (Modifier) -> Unit = { m ->
                ReferencePane(
                    c, ref, launchReferencePicker,
                    m.then(Modifier.windowInsetsPadding(SafeArea.top).padding(top = 64.dp)),
                )
            }
            if (sideBySide) {
                Row(Modifier.fillMaxSize()) {
                    if (refFirst) { refPane(Modifier.weight(c.refSplit).fillMaxHeight()); SplitDivider(c, false, total, true) }
                    Box(Modifier.weight(1f - c.refSplit).fillMaxHeight()) { CanvasHost(c, scheme, { z, r -> zoom = z; rotation = r }) }
                    if (!refFirst) { SplitDivider(c, false, total, false); refPane(Modifier.weight(c.refSplit).fillMaxHeight()) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    refPane(Modifier.weight(c.refSplit).fillMaxWidth())
                    SplitDivider(c, true, total, true)
                    Box(Modifier.weight(1f - c.refSplit).fillMaxWidth()) { CanvasHost(c, scheme, { z, r -> zoom = z; rotation = r }) }
                }
            }
        } else {
            CanvasHost(c, scheme, { z, r -> zoom = z; rotation = r }, canvasModifier)
        }
        // Touching anywhere outside an open panel closes it.
        if (c.panel != Panel.NONE) DismissScrim { c.panel = Panel.NONE }

        if (ref != null && c.referenceMode == ReferenceMode.FLOATING && !c.focusMode) {
            FloatingReference(c, ref, launchReferencePicker)
        }

        if (c.focusMode) {
            Row(
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(SafeArea.top).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassSurface(shape = CircleShape) {
                    IconButton(onClick = { c.undo() }, enabled = c.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.undo))
                    }
                }
                GlassSurface(shape = RoundedCornerShape(24.dp)) {
                    TextButton(onClick = { c.focusMode = false }) {
                        Icon(Icons.Outlined.FullscreenExit, contentDescription = null)
                        Text("  " + stringResource(R.string.exit_focus))
                    }
                }
            }
        } else {
            // ---- top: two small floating clusters, the canvas stays visible between them
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(SafeArea.top).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TitleCluster(c, wide, zoom, rotation, onClose, onRename = { renaming = true })
                Box(Modifier.weight(1f))
                ActionCluster(
                    c,
                    onShare = { sharing = true },
                    onImport = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onReference = {
                        when {
                            c.reference == null -> launchReferencePicker()
                            c.referenceMode == ReferenceMode.HIDDEN -> { c.referenceMode = ReferenceMode.FLOATING; c.refMinimized = false }
                            else -> c.referenceMode = ReferenceMode.HIDDEN
                        }
                    },
                    onReplaceReference = launchReferencePicker,
                    onRename = { renaming = true },
                )
            }

            // ---- side rail
            SideRail(
                c,
                onEditValue = { valueDialog = it },
                modifier = Modifier
                    .align(if (railOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .windowInsetsPadding(SafeArea.sides)
                    .padding(horizontal = 12.dp),
            )

            // ---- bottom: contextual options + tool dock
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(SafeArea.bottom).padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ModeChips(c)
                ToolOptionsBar(c)
                VSpace(8.dp)
                Dock(c, wide)
            }

            // ---- panels
            PanelHost(c, wide, railOnRight, vm, onShare)
        }

        // ---- HUD: one short line after an action, then it fades away
        HudPill(c, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = if (c.focusMode) 16.dp else 72.dp))

        if (c.busy || saving) {
            LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding())
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(SafeArea.bottom).padding(bottom = 150.dp))

        // Placing the signature before an export or a share: a full-screen layer over the editor.
        if (vm.pendingExport != null) {
            val signature = rememberSignature()
            val art by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, c.layersVersion) {
                val out = c.composite()
                val s = (1600f / maxOf(out.width, out.height)).coerceAtMost(1f)
                value = android.graphics.Bitmap.createScaledBitmap(
                    out, (out.width * s).roundToInt().coerceAtLeast(1), (out.height * s).roundToInt().coerceAtLeast(1), true,
                ).asImageBitmap()
            }
            if (signature != null) {
                SignaturePlacer(art, signature, AppSettings.signStamp, onCancel = { vm.cancelSigned() }, onConfirm = { vm.confirmSigned(it) })
            }
        }
    }

    if (sharing) {
        val preview = remember(c.layersVersion) {
            val out = c.composite()
            val s = 480f / maxOf(out.width, out.height)
            android.graphics.Bitmap.createScaledBitmap(out, (out.width * s).roundToInt().coerceAtLeast(1), (out.height * s).roundToInt().coerceAtLeast(1), true)
        }
        ShareDialog(
            preview = preview,
            canShareVideo = Timelapse.frameCount(context, c.projectId) > 1,
            videoProgress = vm.videoProgress,
            onShare = { o ->
                vm.requestShare(o) { uri, mime ->
                    sharing = false
                    startShare(context, uri, mime, shareTitle)
                }
                if (o.kind == ShareKind.IMAGE) sharing = false
            },
            onDismiss = { sharing = false },
        )
    }
    if (c.textRequest != null) TextDialog(c)
    if (!AppSettings.gestureTipsShown && !c.focusMode) GestureTipsDialog { AppSettings.updateGestureTipsShown(true) }
    when (valueDialog) {
        "size" -> ValueDialog(
            stringResource(R.string.brush_size), c.activeSize.roundToInt(), 1..500, "px",
            onDismiss = { valueDialog = null },
        ) { c.activeSize = it.toFloat(); valueDialog = null }
        "opacity" -> ValueDialog(
            stringResource(if (c.tool == Tool.SMUDGE) R.string.strength else R.string.brush_opacity), (c.activeOpacity * 100).roundToInt(), 1..100, "%",
            onDismiss = { valueDialog = null },
        ) { c.activeOpacity = it / 100f; valueDialog = null }
    }

    if (renaming) {
        RenameDialog(stringResource(R.string.rename_artwork), c.name, onDismiss = { renaming = false }) {
            c.name = it
            renaming = false
        }
    }
}

// ---------------- canvas ----------------

@Composable
private fun CanvasHost(
    c: EditorController,
    scheme: androidx.compose.material3.ColorScheme,
    onViewChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val useGpu = AppSettings.gpuRendering
    AndroidView(
        factory = { ctx -> ArtSurface(ctx) },
        modifier = modifier,
        update = { surface ->
            val v = surface.canvasView
            if (v.controller !== c) {
                v.controller = c
                v.onViewChanged = onViewChanged
            }
            surface.bind(c, useGpu)
            v.flipped = c.viewFlipped
            v.backgroundTone = scheme.background.toArgb()
            v.accentColor = scheme.primary.toArgb()
            if (c.resetViewRequest != v.lastResetRequest) {
                v.lastResetRequest = c.resetViewRequest
                v.fitToScreen()
            }
            // Overlays depend on these; reading them here redraws the view when they change.
            @Suppress("UNUSED_VARIABLE")
            val deps = listOf(
                c.selectionVersion, c.symmetry, c.radialCount, c.tool, c.transformActive, c.sizePreview,
                c.brushSize, c.eraserSize, c.smudgeSize, c.gridOn, c.gridSize, c.perspective, c.editGuides,
                c.vp1, c.vp2, c.holdPickColor, c.reference, c.traceOn, c.traceOpacity, c.traceFill,
                c.copyGridOn, c.copyGridCols, c.copyGridRows,
            )
            v.invalidate()
        },
    )
}

// ---------------- Modes that stay on ----------------

/**
 * Small chips for modes that change what a stroke does, each with a one-tap way out:
 * painting on a mask, and the light table.
 */
@Composable
private fun ModeChips(c: EditorController) {
    // Undo can remove a mask: read the layer version so the chip follows.
    @Suppress("UNUSED_VARIABLE") val version = c.layersVersion
    val showMask = c.maskTarget
    val showTrace = c.traceOn && c.reference != null
    if (!showMask && !showTrace) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        if (showMask) {
            GlassSurface(shape = RoundedCornerShape(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
                    Column {
                        Text(stringResource(R.string.editing_mask), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.mask_hint), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { c.setMaskEditing(false) }) { Text(stringResource(R.string.done)) }
                }
            }
        }
        if (showTrace) {
            GlassSurface(shape = RoundedCornerShape(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        stringResource(R.string.light_table_chip, (c.traceOpacity * 100).roundToInt()),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    TextButton(onClick = { c.setTrace(false) }) { Text(stringResource(R.string.turn_off)) }
                }
            }
        }
    }
}

// ---------------- HUD ----------------

@Composable
private fun HudPill(c: EditorController, modifier: Modifier) {
    val hud = c.hud
    LaunchedEffect(hud?.id) {
        if (hud != null) {
            delay(1400)
            c.clearHud(hud.id)
        }
    }
    var last by remember { mutableStateOf<Hud?>(null) }
    if (hud != null) last = hud
    AnimatedVisibility(
        visible = hud != null,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut(),
    ) {
        val shown = last ?: return@AnimatedVisibility
        val scheme = MaterialTheme.colorScheme
        val icon = when (shown.kind) {
            HudKind.ON -> Icons.Outlined.ToggleOn
            HudKind.OFF -> Icons.Outlined.ToggleOff
            HudKind.UNDO -> Icons.AutoMirrored.Filled.Undo
            HudKind.REDO -> Icons.AutoMirrored.Filled.Redo
            HudKind.DONE -> Icons.Filled.CheckCircle
            HudKind.INFO -> Icons.Outlined.Info
        }
        val text = shown.text.text()
        GlassSurface(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; contentDescription = text },
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon, contentDescription = null, modifier = Modifier.size(18.dp),
                    tint = if (shown.kind == HudKind.OFF) scheme.onSurfaceVariant else scheme.primary,
                )
                Text(text, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ---------------- top clusters ----------------

@Composable
private fun TitleCluster(c: EditorController, wide: Boolean, zoom: Float, rotation: Float, onClose: () -> Unit, onRename: () -> Unit) {
    GlassSurface {
        Row(Modifier.height(48.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back_to_gallery))
            }
            Column(
                Modifier
                    .widthIn(max = if (wide) 260.dp else 140.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.rename_artwork), onClick = onRename),
            ) {
                Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val rot = if (rotation.roundToInt() != 0) " · ${rotation.roundToInt()}°" else ""
                Text(
                    "${(zoom * 100).roundToInt()}%$rot",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ActionCluster(
    c: EditorController,
    onShare: () -> Unit,
    onImport: () -> Unit,
    onReference: () -> Unit,
    onReplaceReference: () -> Unit,
    onRename: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    GlassSurface {
        Row(Modifier.height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val refShown = c.reference != null && c.referenceMode != ReferenceMode.HIDDEN
            val refBg by animateColorAsState(if (refShown) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent, label = "refBtn")
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(refBg)
                    .semantics { selected = refShown }
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.reference)) { haptic(); onReference() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Image, contentDescription = stringResource(R.string.reference),
                    tint = if (refShown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = { haptic(); onShare() }) {
                Icon(Icons.Outlined.IosShare, contentDescription = stringResource(R.string.share_to_social))
            }
            TogglePanelButton(c, Panel.LAYERS, Icons.Outlined.Layers, stringResource(R.string.layers))
            TogglePanelButton(c, Panel.SETTINGS, Icons.Outlined.Settings, stringResource(R.string.settings))
            IconButton(onClick = { haptic(); c.panel = Panel.NONE; c.focusMode = true }) {
                Icon(Icons.Outlined.Fullscreen, contentDescription = stringResource(R.string.focus_mode))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.canvas_and_export)) }, onClick = { menuOpen = false; c.panel = Panel.CANVAS })
                    DropdownMenuItem(text = { Text(stringResource(R.string.adjustments)) }, onClick = { menuOpen = false; c.panel = Panel.ADJUST })
                    DropdownMenuItem(text = { Text(stringResource(R.string.import_image)) }, onClick = { menuOpen = false; onImport() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.choose_reference)) }, onClick = { menuOpen = false; onReplaceReference() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.rename_artwork)) }, onClick = { menuOpen = false; onRename() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(R.string.fit_view)) }, onClick = { menuOpen = false; c.fitView() })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.flip_view)) },
                        trailingIcon = { if (c.viewFlipped) Icon(Icons.Outlined.Check, contentDescription = null) },
                        onClick = { menuOpen = false; c.toggleViewFlip() },
                    )
                }
            }
        }
    }
}

/** Icon button for a panel; tinted while its panel is open so the state is always visible. */
@Composable
private fun TogglePanelButton(c: EditorController, panel: Panel, icon: ImageVector, label: String) {
    val open = c.panel == panel
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (open) scheme.primary.copy(alpha = 0.18f) else Color.Transparent, label = "panelBtn")
    val haptic = rememberHaptic()
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(bg)
            .semantics { selected = open }
            .clickable(role = Role.Button, onClickLabel = label) { haptic(); c.panel = if (open) Panel.NONE else panel },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (open) scheme.primary else scheme.onSurface)
    }
}

// ---------------- side rail ----------------

@Composable
private fun SideRail(c: EditorController, modifier: Modifier, onEditValue: (String) -> Unit) {
    GlassSurface(modifier, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VerticalSlider(
                value = sizeToSlider(c.activeSize),
                onValueChange = { c.activeSize = sliderToSize(it) },
                label = stringResource(R.string.brush_size),
                valueText = sizeLabel(c.activeSize),
                height = 150.dp,
                onDragChange = { c.sizePreview = it },
            )
            // Tap the number to type an exact value.
            Text(
                sizeLabel(c.activeSize), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable(onClickLabel = stringResource(R.string.type_value)) { onEditValue("size") }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
            HorizontalDivider(Modifier.width(28.dp).padding(vertical = 8.dp))
            VerticalSlider(
                value = c.activeOpacity,
                onValueChange = { c.activeOpacity = it.coerceAtLeast(0.01f) },
                label = stringResource(if (c.tool == Tool.SMUDGE) R.string.strength else R.string.brush_opacity),
                valueText = "${(c.activeOpacity * 100).roundToInt()}%",
                height = 150.dp,
            )
            Text(
                "${(c.activeOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable(onClickLabel = stringResource(R.string.type_value)) { onEditValue("opacity") }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
            HorizontalDivider(Modifier.width(28.dp).padding(vertical = 8.dp))
            IconButton(onClick = { c.undo() }, enabled = c.canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.undo))
            }
            IconButton(onClick = { c.redo() }, enabled = c.canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.redo))
            }
        }
    }
}

// ---------------- panels ----------------

@Composable
private fun BoxScope.PanelHost(
    c: EditorController,
    wide: Boolean,
    railOnRight: Boolean,
    vm: AppViewModel,
    onShare: (ProjectIO.ImageFormat) -> Unit,
) {
    var lastPanel by remember { mutableStateOf(Panel.LAYERS) }
    if (c.panel != Panel.NONE) lastPanel = c.panel
    // Layered .psd: the system file picker chooses where (Files, Drive…); no permission needed.
    val exportPsd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/vnd.adobe.photoshop")) { uri ->
        if (uri != null) vm.exportCurrentPsd(uri)
    }
    val m = if (wide) {
        Modifier
            .align(if (railOnRight) Alignment.TopStart else Alignment.TopEnd)
            .windowInsetsPadding(SafeArea.all)
            .padding(top = 64.dp, start = 12.dp, end = 12.dp, bottom = 12.dp)
            // The layers list gets a little more room on tablets.
            .width(if (lastPanel == Panel.LAYERS) 430.dp else 380.dp)
            .fillMaxHeight(0.86f)
    } else {
        Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(SafeArea.bottom)
            .padding(8.dp)
            .fillMaxWidth()
            .heightIn(max = 560.dp)
    }
    val enter = if (wide) {
        fadeIn() + slideInHorizontally { if (railOnRight) -it / 6 else it / 6 }
    } else {
        fadeIn() + slideInVertically { it / 4 }
    }
    val exit = if (wide) {
        fadeOut() + slideOutHorizontally { if (railOnRight) -it / 6 else it / 6 }
    } else {
        fadeOut() + slideOutVertically { it / 4 }
    }
    AnimatedVisibility(visible = c.panel != Panel.NONE, modifier = m, enter = enter, exit = exit) {
        val inner = Modifier.fillMaxWidth()
        when (lastPanel) {
            Panel.LAYERS -> LayersPanel(c, inner)
            Panel.BRUSHES -> BrushPanel(c, inner)
            Panel.BRUSH_EDITOR -> BrushEditorPanel(c, inner)
            Panel.COLOR -> ColorPanel(c, inner)
            Panel.ASSIST -> AssistPanel(c, inner)
            Panel.SETTINGS -> SettingsPanel(c, inner)
            Panel.ADJUST -> AdjustPanel(c, inner)
            Panel.CANVAS -> {
                val context = LocalContext.current
                val frames = remember(c.layersVersion, vm.videoProgress) { Timelapse.frameCount(context, c.projectId) }
                CanvasPanel(
                    c, vm.videoProgress, frames,
                    onChange = { vm.changeCanvas(it); c.panel = Panel.NONE },
                    onExport = { vm.requestExport(it) },
                    onShare = onShare,
                    onExportVideo = { vm.exportTimelapse() },
                    onExportPsd = {
                        val safe = c.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "artwork" }
                        exportPsd.launch("$safe.psd")
                    },
                    modifier = inner,
                )
            }
            Panel.NONE -> Unit
        }
    }
}

// ---------------- dock ----------------

private data class ToolItem(val tool: Tool, val icon: ImageVector)

private val toolItems = listOf(
    ToolItem(Tool.BRUSH, Icons.Outlined.Brush),
    ToolItem(Tool.ERASER, PlumeIcons.Eraser),
    ToolItem(Tool.FILL, Icons.Outlined.FormatColorFill),
    ToolItem(Tool.GRADIENT, Icons.Outlined.Gradient),
    ToolItem(Tool.EYEDROPPER, Icons.Outlined.Colorize),
    ToolItem(Tool.LASSO, Icons.Outlined.Gesture),
    ToolItem(Tool.WAND, Icons.Outlined.AutoFixHigh),
    ToolItem(Tool.SMUDGE, Icons.Outlined.BlurOn),
    ToolItem(Tool.TEXT, Icons.Outlined.TextFields),
    ToolItem(Tool.TRANSFORM, Icons.Outlined.OpenWith),
)

@Composable
private fun Dock(c: EditorController, wide: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Current brush: opens the brush library.
        val brushesOpen = c.panel == Panel.BRUSHES || c.panel == Panel.BRUSH_EDITOR
        val chipBorder by animateColorAsState(if (brushesOpen) scheme.primary else Color.Transparent, label = "chip")
        GlassSurface(
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.5.dp, chipBorder, RoundedCornerShape(26.dp))
                .clickable(onClickLabel = stringResource(R.string.change_brush), role = Role.Button) {
                    haptic()
                    c.panel = if (brushesOpen) Panel.NONE else Panel.BRUSHES
                },
        ) {
            Row(Modifier.padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(scheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (c.tool == Tool.ERASER) PlumeIcons.Eraser else Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.padding(start = 10.dp).widthIn(max = if (wide) 150.dp else 90.dp)) {
                    Text(brushName(c.currentBrush), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${sizeLabel(c.activeSize)} · ${(c.activeOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        GlassSurface(shape = RoundedCornerShape(28.dp)) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                toolItems.forEach { item ->
                    ToolButton(
                        item.icon, stringResource(item.tool.labelRes), selected = c.tool == item.tool,
                        hint = stringResource(item.tool.labelRes) + "\n" + stringResource(item.tool.hintRes),
                    ) {
                        haptic(); c.selectTool(item.tool)
                    }
                }
                Box(Modifier.padding(horizontal = 4.dp).size(1.dp, 24.dp).background(scheme.outlineVariant))
                val assistOn = c.symmetry != SymmetryMode.OFF || c.ruler != RulerMode.OFF
                ToolButton(
                    PlumeIcons.Symmetry,
                    stringResource(R.string.symmetry_and_rulers),
                    selected = c.panel == Panel.ASSIST,
                    badge = assistOn,
                ) { haptic(); c.panel = if (c.panel == Panel.ASSIST) Panel.NONE else Panel.ASSIST }
                val colorOpen = c.panel == Panel.COLOR
                val ring by animateColorAsState(if (colorOpen) scheme.primary else scheme.onSurface.copy(alpha = 0.8f), label = "swatchRing")
                val pickDesc = stringResource(R.string.color_named, hex(c.primaryColor))
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = pickDesc; selected = colorOpen }
                        .clickable(role = Role.Button) { haptic(); c.panel = if (colorOpen) Panel.NONE else Panel.COLOR },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c.primaryColor)).border(2.5.dp, ring, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, badge: Boolean = false, hint: String? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primary else Color.Transparent, label = "toolBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, label = "toolFg")
    Box(
        Modifier
            .size(48.dp)
            .padding(2.dp)
            .clip(CircleShape)
            .background(bg)
            .semantics { this.selected = selected }
            .hoverHint(hint ?: label)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        if (badge && !selected) {
            // A small dot: this assist is on even while its panel is closed.
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(7.dp).clip(CircleShape).background(scheme.primary))
        }
    }
}

// ---------------- contextual options above the dock ----------------

@Composable
private fun ToolOptionsBar(c: EditorController) {
    @Suppress("UNUSED_VARIABLE") val sv = c.selectionVersion
    val hasSelection = c.selection != null
    val show = c.tool in setOf(Tool.FILL, Tool.GRADIENT, Tool.LASSO, Tool.WAND, Tool.TRANSFORM, Tool.ERASER, Tool.SMUDGE) || hasSelection
    AnimatedVisibility(visible = show, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        GlassSurface(shape = RoundedCornerShape(22.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (c.tool) {
                    Tool.FILL -> {
                        ToleranceStepper(c.fillTolerance) { c.fillTolerance = it }
                        ToggleChip(c.fillSampleAll, stringResource(R.string.sample_all_layers)) { c.fillSampleAll = it }
                        ToggleChip(c.fillExpand > 0, stringResource(R.string.cover_edges)) { c.fillExpand = if (it) 1 else 0 }
                    }
                    Tool.WAND -> {
                        ToleranceStepper(c.wandTolerance) { c.wandTolerance = it }
                        ToggleChip(c.wandSampleAll, stringResource(R.string.sample_all_layers)) { c.wandSampleAll = it }
                        SelectionModeChips(c)
                    }
                    Tool.LASSO -> SelectionModeChips(c)
                    Tool.ERASER -> EraserMode.entries.forEach { m ->
                        ToggleChip(c.eraserMode == m, stringResource(m.labelRes), stringResource(m.hintRes)) { if (it) c.eraserMode = m }
                    }
                    Tool.SMUDGE -> SmudgeMode.entries.forEach { m ->
                        ToggleChip(c.smudgeMode == m, stringResource(m.labelRes)) { if (it) c.smudgeMode = m }
                    }
                    Tool.GRADIENT -> {
                        GradientMode.entries.forEach { m ->
                            ToggleChip(c.gradientMode == m, stringResource(m.labelRes), stringResource(m.hintRes)) { if (it) c.gradientMode = m }
                        }
                        if (c.gradientEditing) {
                            Box(Modifier.size(1.dp, 24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            TextButton(onClick = { c.cancelGradient() }) {
                                Icon(Icons.Outlined.Close, contentDescription = null); Text(" " + stringResource(R.string.cancel))
                            }
                            FilledTonalButton(onClick = { c.applyGradient() }) {
                                Icon(Icons.Outlined.Check, contentDescription = null); Text(" " + stringResource(R.string.apply))
                            }
                        }
                    }
                    Tool.TRANSFORM -> {
                        TransformMode.entries.forEach { m ->
                            ToggleChip(c.transformMode == m, stringResource(m.labelRes), stringResource(m.hintRes)) { if (it) c.setTransformShape(m) }
                        }
                        Box(Modifier.size(1.dp, 24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        IconButton(onClick = { c.flipTransform(true) }) {
                            Icon(Icons.Outlined.Flip, contentDescription = stringResource(R.string.flip_horizontal))
                        }
                        IconButton(onClick = { c.flipTransform(false) }) {
                            Icon(Icons.Outlined.Flip, contentDescription = stringResource(R.string.flip_vertical), modifier = Modifier.rotate(90f))
                        }
                        IconButton(onClick = { c.rotateTransform90() }) {
                            Icon(Icons.Outlined.RotateRight, contentDescription = stringResource(R.string.rotate_90))
                        }
                        TextButton(onClick = { c.cancelTransform() }) {
                            Icon(Icons.Outlined.Close, contentDescription = null); Text(" " + stringResource(R.string.cancel))
                        }
                        FilledTonalButton(onClick = { c.applyTransform() }) {
                            Icon(Icons.Outlined.Check, contentDescription = null); Text(" " + stringResource(R.string.apply))
                        }
                    }
                    else -> Unit
                }
                if (hasSelection && c.tool != Tool.TRANSFORM) {
                    if (c.tool in setOf(Tool.FILL, Tool.WAND, Tool.LASSO, Tool.GRADIENT)) {
                        Box(Modifier.size(1.dp, 24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    IconButton(onClick = { c.selectAll() }) { Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all)) }
                    IconButton(onClick = { c.invertSelection() }) { Icon(Icons.Outlined.InvertColors, contentDescription = stringResource(R.string.invert_selection)) }
                    TextButton(onClick = { c.clearSelected() }) { Text(stringResource(R.string.erase)) }
                    TextButton(onClick = { c.fillSelectionOrLayer() }) { Text(stringResource(R.string.fill)) }
                    TextButton(onClick = { c.deselect() }) {
                        Icon(Icons.Outlined.Deselect, contentDescription = null); Text(" " + stringResource(R.string.deselect))
                    }
                } else if (c.tool == Tool.LASSO || c.tool == Tool.WAND) {
                    IconButton(onClick = { c.selectAll() }) { Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all)) }
                }
            }
        }
    }
}

/** On/off chip that shows a check mark when on, so its state is never ambiguous. */
@Composable
private fun ToggleChip(on: Boolean, label: String, hint: String? = null, onChange: (Boolean) -> Unit) {
    val haptic = rememberHaptic()
    FilterChip(
        modifier = Modifier.hoverHint(hint?.let { label + "\n" + it }),
        selected = on,
        onClick = { haptic(); onChange(!on) },
        label = { Text(label) },
        leadingIcon = {
            Icon(
                if (on) Icons.Outlined.Check else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

@Composable
private fun SelectionModeChips(c: EditorController) {
    SelectionMode.entries.forEach { m ->
        ToggleChip(c.selectionMode == m, stringResource(m.labelRes)) { if (it) c.selectionMode = m }
    }
}

/** Tolerance as a compact stepper; −/+ buttons are easy to hit and work with TalkBack. */
@Composable
private fun ToleranceStepper(value: Int, onChange: (Int) -> Unit) {
    val pctValue = (value / 2.55f).roundToInt()
    val desc = stringResource(R.string.tolerance_value, pctValue)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.tolerance), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp))
        TextButton(onClick = { onChange((value - 8).coerceAtLeast(0)) }) { Text("−") }
        Text(
            "$pctValue%",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp).semantics { contentDescription = desc },
        )
        TextButton(onClick = { onChange((value + 8).coerceAtMost(255)) }) { Text("+") }
    }
}

/** Opens Android's share sheet with a temporary, read-only link to the file. */
fun startShare(context: android.content.Context, uri: Uri, mime: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}
