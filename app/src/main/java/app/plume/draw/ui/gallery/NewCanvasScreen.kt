package app.plume.draw.ui.gallery

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.FilterChip
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.plume.draw.AppSettings
import app.plume.draw.PhotoUse
import app.plume.draw.R
import app.plume.draw.engine.CanvasPreset
import app.plume.draw.engine.CanvasPresetStore
import app.plume.draw.engine.CanvasSpec
import app.plume.draw.engine.PaperLines
import app.plume.draw.engine.PaperTexture
import app.plume.draw.engine.PaperTextures
import android.graphics.Bitmap
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import app.plume.draw.engine.PaperType
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.SizeUnit
import app.plume.draw.engine.StartLayers
import app.plume.draw.ui.atelier.AtelierPalette
import app.plume.draw.ui.editor.LabeledSwitch
import app.plume.draw.ui.editor.RenameDialog
import app.plume.draw.ui.editor.SegmentedChoice
import app.plume.draw.ui.editor.rememberHaptic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private data class SizePreset(val labelRes: Int, val w: Int, val h: Int, val dpi: Int = 300)

private val builtInPresets = listOf(
    SizePreset(R.string.preset_tablet_landscape, 2560, 1600, 150),
    SizePreset(R.string.preset_tablet_portrait, 1600, 2560, 150),
    SizePreset(R.string.preset_square, 2048, 2048, 150),
    SizePreset(R.string.preset_social_post, 1080, 1350, 72),
    SizePreset(R.string.preset_full_hd, 1920, 1080, 72),
    SizePreset(R.string.preset_phone_wallpaper, 1080, 1920, 72),
    SizePreset(R.string.preset_a4, 2480, 3508),
    SizePreset(R.string.preset_a5, 1748, 2480),
    SizePreset(R.string.preset_letter, 2550, 3300),
    SizePreset(R.string.preset_small_sketch, 1200, 900, 150),
)

/** Proportions the corner handles snap to while dragging. */
private val snapRatios = listOf(
    1f to "1:1", 5f / 4f to "5:4", 4f / 3f to "4:3", sqrt(2f) to "√2:1", 3f / 2f to "3:2",
    16f / 10f to "16:10", 16f / 9f to "16:9", 2f to "2:1",
)

/** The name of a common proportion, written for the orientation of the canvas. */
private fun ratioName(w: Int, h: Int): String? {
    val r = max(w, h) / min(w, h).toFloat()
    val hit = snapRatios.firstOrNull { abs(r - it.first) / it.first < 0.006f } ?: return null
    if (w >= h) return hit.second
    val (a, b) = hit.second.split(':')
    return "$b:$a"
}

private val paperSwatches = listOf(
    0xFFFFFDF6.toInt(), 0xFFF6EFE1.toInt(), 0xFFF3D9D3.toInt(), 0xFFDCE5D3.toInt(),
    0xFFDCE7F2.toInt(), 0xFF4A5160.toInt(), 0xFF2B2B2B.toInt(), 0xFF000000.toInt(),
)

private fun paperPreview(type: PaperType, color: Int): Color = when (type) {
    PaperType.WHITE -> Color.White
    PaperType.TRANSPARENT -> Color.Transparent
    PaperType.COLOR -> Color(color or 0xFF000000.toInt())
    PaperType.KRAFT -> Color(0xFFC9A57C)
    PaperType.WATERCOLOR -> Color(0xFFF8F4EB)
}

private fun format(unit: SizeUnit, px: Int, dpi: Int): String {
    val v = unit.fromPx(px, dpi)
    return when (unit) {
        SizeUnit.PX -> px.toString()
        SizeUnit.MM -> String.format(Locale.getDefault(), "%.0f", v)
        SizeUnit.CM -> String.format(Locale.getDefault(), "%.1f", v)
        SizeUnit.IN -> String.format(Locale.getDefault(), "%.2f", v)
    }
}

private fun parse(text: String): Float? = text.replace(',', '.').toFloatOrNull()

/** Keeps a text field above the keyboard: it scrolls into view when focused and again once the keyboard has opened. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun Modifier.keepAboveKeyboard(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, ime) {
        if (focused) {
            delay(80)
            requester.bringIntoView()
        }
    }
    return this.bringIntoViewRequester(requester).onFocusEvent { focused = it.isFocused }
}

/**
 * Setting up a new canvas: the canvas stands on an easel and can be resized by dragging its
 * corners, by typing a size in pixels or in print units, or by picking a preset. Full screen
 * (not a dialog) so the keyboard pushes the content up instead of covering the fields.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewCanvasScreen(
    p: AtelierPalette,
    portraitScreen: Boolean,
    onDismiss: () -> Unit,
    onCreate: (CanvasSpec, Uri?, PhotoUse) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val untitled = stringResource(R.string.untitled)
    val start = if (portraitScreen) builtInPresets[1] else builtInPresets[0]

    var name by rememberSaveable { mutableStateOf(untitled) }
    var w by rememberSaveable { mutableIntStateOf(start.w) }
    var h by rememberSaveable { mutableIntStateOf(start.h) }
    var unit by rememberSaveable { mutableStateOf(SizeUnit.PX) }
    var dpi by rememberSaveable { mutableIntStateOf(start.dpi) }
    var tw by rememberSaveable { mutableStateOf(w.toString()) }
    var th by rememberSaveable { mutableStateOf(h.toString()) }
    var lock by rememberSaveable { mutableStateOf(false) }
    var paper by rememberSaveable { mutableStateOf(PaperType.WHITE) }
    var paperColor by rememberSaveable { mutableIntStateOf(paperSwatches[1]) }
    var hex by rememberSaveable { mutableStateOf("") }
    var lines by rememberSaveable { mutableStateOf(PaperLines.NONE) }
    var texture by rememberSaveable { mutableStateOf(PaperTexture.NONE) }
    var textureOver by rememberSaveable { mutableStateOf(false) }
    var wideColor by rememberSaveable { mutableStateOf(false) }
    var startLayers by rememberSaveable { mutableStateOf(StartLayers.ONE) }
    var layerCount by rememberSaveable { mutableIntStateOf(3) }
    var timelapse by rememberSaveable { mutableStateOf(AppSettings.recordTimelapse) }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var photoThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoUse by rememberSaveable { mutableStateOf(PhotoUse.LAYER) }
    var photoFailed by remember { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var layersOpen by rememberSaveable { mutableStateOf(false) }
    var savingPreset by remember { mutableStateOf(false) }

    fun setSize(nw: Int, nh: Int) {
        w = nw; h = nh
        tw = format(unit, nw, dpi); th = format(unit, nh, dpi)
    }
    fun setUnit(u: SizeUnit) {
        unit = u
        tw = format(u, w, dpi); th = format(u, h, dpi)
    }
    fun setDpi(d: Int) {
        // A print size stays the same size on paper: the pixel count follows the resolution.
        if (unit != SizeUnit.PX) {
            val pw = parse(tw); val ph = parse(th)
            dpi = d
            if (pw != null) w = unit.toPx(pw, d)
            if (ph != null) h = unit.toPx(ph, d)
        } else dpi = d
    }
    fun spec(specName: String) = CanvasSpec(
        name = specName, width = w, height = h, unit = unit, dpi = dpi, paper = paper, paperColor = paperColor,
        lines = lines, wideColor = wideColor, startLayers = startLayers, customLayerCount = layerCount, timelapse = timelapse,
        texture = texture, textureOver = textureOver,
    )
    fun applyPreset(s: CanvasSpec) {
        unit = s.unit; dpi = s.dpi; setSize(s.width, s.height)
        paper = s.paper; paperColor = s.paperColor; lines = s.lines; wideColor = s.wideColor
        startLayers = s.startLayers; layerCount = s.customLayerCount; timelapse = s.timelapse
        texture = s.texture; textureOver = s.textureOver
    }

    // Reload the small preview after the screen is recreated (rotation, language change).
    LaunchedEffect(photo) {
        val uri = photo ?: return@LaunchedEffect
        if (photoThumb == null) {
            photoThumb = withContext(Dispatchers.IO) {
                runCatching { ProjectIO.decodeImport(context, uri, 512, 512).asImageBitmap() }.getOrNull()
            }
        }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val size = withContext(Dispatchers.IO) { ProjectIO.imageSize(context, uri) }
            if (size == null) { photoFailed = true; return@launch }
            photoFailed = false
            photoThumb = null
            photo = uri
            val s = min(1f, ProjectIO.MAX_SIDE / max(size.first, size.second).toFloat())
            unit = SizeUnit.PX
            setSize((size.first * s).roundToInt().coerceAtLeast(16), (size.second * s).roundToInt().coerceAtLeast(16))
        }
    }

    val valid = w in 16..ProjectIO.MAX_SIDE && h in 16..ProjectIO.MAX_SIDE
    val create = {
        focus.clearFocus()
        if (valid) onCreate(spec(name.trim().ifBlank { untitled }), photo, photoUse)
    }

    Surface(color = scheme.surface, contentColor = scheme.onSurface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // Title bar: always visible, so "Create canvas" is reachable even with the keyboard open.
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel)) }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(stringResource(R.string.new_canvas), fontFamily = FontFamily.Serif, fontSize = 24.sp, maxLines = 1)
                    Text(stringResource(R.string.new_canvas_subtitle), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                }
                Button(onClick = create, enabled = valid) { Text(stringResource(R.string.create_canvas)) }
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Read the size here: inside Row/Column below, BoxWithConstraints' maxWidth is out of scope.
                val wide = maxWidth >= 720.dp && maxWidth > maxHeight
                val formWidth = if (maxWidth > 1000.dp) 460.dp else 400.dp
                val sizerHeight = if (maxHeight > 640.dp) 340.dp else 260.dp
                val sizer: @Composable (Modifier) -> Unit = { m ->
                    CanvasSizer(
                        p = p, w = w, h = h, lock = lock, paper = paper, paperColor = paperColor, lines = lines, dpi = dpi,
                        texture = texture,
                        photo = photoThumb.takeIf { photo != null && photoUse != PhotoUse.REFERENCE },
                        onResize = { nw, nh -> setSize(nw, nh) },
                        modifier = m,
                    )
                }
                val form: @Composable ColumnScope.() -> Unit = {
                    // The main choices first (name and size), then the rest grouped by topic.
                    OutlinedTextField(
                        name, { name = it.take(60) }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).keepAboveKeyboard(),
                    )

                    FormCard(stringResource(R.string.canvas_size), Icons.Outlined.AspectRatio) {
                        PresetStrip(
                            w = w, h = h,
                            onPick = { pr -> unit = SizeUnit.PX; dpi = pr.dpi; setSize(pr.w, pr.h) },
                            onPickMine = { applyPreset(it.spec) },
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                tw,
                                { v ->
                                    tw = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7)
                                    parse(tw)?.let { value ->
                                        val nw = unit.toPx(value, dpi)
                                        if (lock && w > 0) { h = (nw * h / w.toFloat()).roundToInt(); th = format(unit, h, dpi) }
                                        w = nw
                                    }
                                },
                                label = { Text(stringResource(R.string.width)) }, singleLine = true,
                                suffix = { Text(stringResource(unit.labelRes)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                modifier = Modifier.weight(1f).keepAboveKeyboard(),
                            )
                            IconToggleButton(checked = lock, onCheckedChange = { lock = it }) {
                                Icon(
                                    if (lock) Icons.Outlined.Link else Icons.Outlined.LinkOff,
                                    contentDescription = stringResource(R.string.keep_proportions),
                                    tint = if (lock) scheme.primary else scheme.onSurfaceVariant,
                                )
                            }
                            OutlinedTextField(
                                th,
                                { v ->
                                    th = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7)
                                    parse(th)?.let { value ->
                                        val nh = unit.toPx(value, dpi)
                                        if (lock && h > 0) { w = (nh * w / h.toFloat()).roundToInt(); tw = format(unit, w, dpi) }
                                        h = nh
                                    }
                                },
                                label = { Text(stringResource(R.string.height)) }, singleLine = true,
                                suffix = { Text(stringResource(unit.labelRes)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                modifier = Modifier.weight(1f).keepAboveKeyboard(),
                            )
                            IconButton(onClick = { setSize(h, w) }) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = stringResource(R.string.swap_orientation))
                            }
                        }
                        if (!valid) {
                            Text(stringResource(R.string.size_limits, ProjectIO.MAX_SIDE), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        SegmentedChoice(SizeUnit.entries, unit, { stringResource(it.labelRes) }, { setUnit(it) }, Modifier.padding(top = 8.dp))
                    }

                    FormCard(stringResource(R.string.paper), Icons.Outlined.Description) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaperType.entries.forEach { t ->
                                FilterChip(
                                    selected = paper == t, onClick = { paper = t },
                                    label = { Text(stringResource(t.labelRes)) },
                                    leadingIcon = { PaperDot(t, paperColor) },
                                )
                            }
                        }
                        AnimatedVisibility(paper == PaperType.COLOR) {
                            Column {
                                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    paperSwatches.forEach { c ->
                                        val sel = c == paperColor
                                        Box(
                                            Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color(c))
                                                .border(if (sel) 3.dp else 1.dp, if (sel) scheme.primary else scheme.outlineVariant, CircleShape)
                                                .semantics { selected = sel; contentDescription = "#%06X".format(c and 0xFFFFFF) }
                                                .clickable(role = Role.RadioButton) { paperColor = c; hex = "" },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    hex,
                                    { v ->
                                        hex = v.filter { it.isLetterOrDigit() }.take(6).uppercase()
                                        if (hex.length == 6) hex.toIntOrNull(16)?.let { paperColor = it or 0xFF000000.toInt() }
                                    },
                                    label = { Text(stringResource(R.string.hex_color)) }, prefix = { Text("#") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                    modifier = Modifier.width(200.dp).keepAboveKeyboard(),
                                )
                            }
                        }
                        CardLabel(stringResource(R.string.paper_texture))
                        TexturePicker(texture) { texture = it }
                        if (texture != PaperTexture.NONE) {
                            LabeledSwitch(stringResource(R.string.texture_over_drawing), textureOver, { textureOver = it })
                            Text(stringResource(R.string.texture_over_drawing_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        CardLabel(stringResource(R.string.paper_lines))
                        SegmentedChoice(PaperLines.entries, lines, { stringResource(it.labelRes) }, { lines = it })
                        if (lines != PaperLines.NONE) {
                            Text(stringResource(R.string.paper_lines_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    FormCard(stringResource(R.string.start_from_photo), Icons.Outlined.AddPhotoAlternate) {
                        if (photo == null) {
                            OutlinedButton(onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                                Text(stringResource(R.string.choose_photo), modifier = Modifier.padding(start = 8.dp))
                            }
                            if (photoFailed) Text(stringResource(R.string.msg_import_failed), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surfaceVariant)) {
                                    photoThumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                }
                                Text(
                                    stringResource(R.string.photo_sets_size), style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                )
                                IconButton(onClick = { photo = null; photoThumb = null }) {
                                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.remove_photo))
                                }
                            }
                            SegmentedChoice(PhotoUse.entries, photoUse, { stringResource(it.labelRes) }, { photoUse = it }, Modifier.padding(top = 8.dp))
                        }
                    }

                    FormCard(
                        stringResource(R.string.section_layers_recording), Icons.Outlined.Layers,
                        summary = stringResource(startLayers.labelRes),
                        expanded = layersOpen, onToggle = { layersOpen = !layersOpen },
                    ) {
                        // A list rather than buttons side by side, so longer names are never cut short.
                        StartLayers.entries.forEach { option ->
                            val chosen = startLayers == option
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .selectable(selected = chosen, role = Role.RadioButton) { startLayers = option }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = chosen, onClick = null)
                                Text(stringResource(option.labelRes), modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                        if (startLayers == StartLayers.CUSTOM) {
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { layerCount = (layerCount - 1).coerceAtLeast(1) }, enabled = layerCount > 1) {
                                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.fewer_layers))
                                }
                                Text(stringResource(R.string.layers_count, layerCount), modifier = Modifier.width(96.dp), fontWeight = FontWeight.Medium)
                                IconButton(onClick = { layerCount = (layerCount + 1).coerceAtMost(8) }, enabled = layerCount < 8) {
                                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.more_layers))
                                }
                            }
                        }
                        LabeledSwitch(stringResource(R.string.timelapse_this), timelapse, { timelapse = it }, Modifier.padding(top = 8.dp))
                    }

                    FormCard(
                        stringResource(R.string.section_print_color), Icons.Outlined.Print,
                        summary = stringResource(R.string.dpi_value, dpi) + " · " + stringResource(if (wideColor) R.string.color_p3 else R.string.color_srgb),
                        expanded = advanced, onToggle = { advanced = !advanced },
                    ) {
                        CardLabel(stringResource(R.string.resolution))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(72, 150, 300, 600).forEach { d ->
                                FilterChip(selected = dpi == d, onClick = { setDpi(d) }, label = { Text(stringResource(R.string.dpi_value, d)) })
                            }
                        }
                        Text(
                            stringResource(
                                R.string.print_size,
                                format(SizeUnit.CM, w, dpi), format(SizeUnit.CM, h, dpi),
                                format(SizeUnit.IN, w, dpi), format(SizeUnit.IN, h, dpi), dpi,
                            ),
                            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                        )
                        CardLabel(stringResource(R.string.color_space))
                        SegmentedChoice(listOf(false, true), wideColor, { stringResource(if (it) R.string.color_p3 else R.string.color_srgb) }, { wideColor = it })
                        Text(stringResource(R.string.color_p3_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }

                    OutlinedButton(onClick = { savingPreset = true }, enabled = valid, modifier = Modifier.padding(top = 12.dp)) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = null)
                        Text(stringResource(R.string.save_as_my_size), modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                }

                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        sizer(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, bottom = 16.dp))
                        Column(
                            Modifier
                                .width(formWidth)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                            content = form,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        sizer(Modifier.fillMaxWidth().height(sizerHeight).padding(horizontal = 16.dp))
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), content = form)
                    }
                }
            }
        }
    }

    if (savingPreset) {
        RenameDialog(stringResource(R.string.save_as_my_size), "$w × $h", onDismiss = { savingPreset = false }) {
            CanvasPresetStore.add(spec(it.trim().ifBlank { "$w × $h" }))
            savingPreset = false
        }
    }
}

/** A small heading inside a card. */
@Composable
private fun CardLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

/**
 * A group of related options on a soft card. With [onToggle] it folds away, showing a
 * one-line [summary] of the current choice while closed.
 */
@Composable
private fun FormCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    summary: String? = null,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(Modifier.animateContentSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            val header = Modifier
                .fillMaxWidth()
                .let { m ->
                    if (onToggle == null) m else m
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClickLabel = title) { onToggle() }
                        .semantics { stateDescription = context.getString(if (expanded) R.string.expanded else R.string.collapsed) }
                }
                .padding(vertical = 4.dp)
            Row(header, verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (onToggle != null && !expanded && summary != null) {
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                if (onToggle != null) {
                    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "card")
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.rotate(turn))
                }
            }
            if (expanded) {
                Column(Modifier.padding(top = 6.dp), content = content)
            }
        }
    }
}

/** Texture choices, each shown as a small swatch of the real surface. */
@Composable
private fun TexturePicker(selected: PaperTexture, onPick: (PaperTexture) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PaperTexture.entries.forEach { t ->
            val chosen = t == selected
            val swatch by produceState<ImageBitmap?>(null, t) {
                value = withContext(Dispatchers.Default) { PaperTextures.tile(t)?.let { Bitmap.createBitmap(it, 0, 0, 160, 160).asImageBitmap() } }
            }
            Column(
                Modifier
                    .width(84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(if (chosen) 2.dp else 1.dp, if (chosen) scheme.primary else scheme.outlineVariant, RoundedCornerShape(12.dp))
                    .semantics { this.selected = chosen }
                    .clickable(role = Role.RadioButton) { onPick(t) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).border(1.dp, scheme.outlineVariant, RoundedCornerShape(8.dp))) {
                    swatch?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Text(stringResource(t.labelRes), fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun PaperDot(t: PaperType, color: Int) {
    val c = paperPreview(t, color)
    Box(
        Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(if (t == PaperType.TRANSPARENT) Brush.linearGradient(listOf(Color.LightGray, Color.White, Color.LightGray)) else Brush.linearGradient(listOf(c, c)))
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

/** Presets as little canvases in their real proportions; the user's own sizes come first. */
@Composable
private fun PresetStrip(w: Int, h: Int, onPick: (SizePreset) -> Unit, onPickMine: (CanvasPreset) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CanvasPresetStore.presets.forEach { pr ->
            Box {
                PresetTile(pr.spec.name, pr.spec.width, pr.spec.height, pr.spec.width == w && pr.spec.height == h, mine = true) { onPickMine(pr) }
                val desc = stringResource(R.string.delete_named, pr.spec.name)
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(32.dp)
                        .semantics { contentDescription = desc }
                        .clickable(role = Role.Button) { CanvasPresetStore.delete(pr.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(scheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        builtInPresets.forEach { pr ->
            PresetTile(stringResource(pr.labelRes), pr.w, pr.h, pr.w == w && pr.h == h, mine = false) { onPick(pr) }
        }
    }
}

@Composable
private fun PresetTile(label: String, pw: Int, ph: Int, selected: Boolean, mine: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val border by animateColorAsState(if (selected) scheme.primary else scheme.outlineVariant, label = "preset")
    Column(
        Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (mine) scheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(14.dp))
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            val r = pw / ph.toFloat()
            val bw = if (r >= 1f) 40.dp else 40.dp * r
            val bh = if (r >= 1f) 40.dp / r else 40.dp
            Box(Modifier.size(bw, bh).background(Color.White).border(1.dp, scheme.outline))
        }
        Text(label, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Text("$pw×$ph", fontSize = 10.sp, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * The canvas on a small easel, drawn to scale inside the largest allowed size (the dashed
 * square). Drag any corner to resize; the canvas stays centered, snaps to common proportions
 * and keeps its proportions when they are locked. Screen readers get actions to resize in steps.
 */
@Composable
private fun CanvasSizer(
    p: AtelierPalette,
    w: Int,
    h: Int,
    lock: Boolean,
    paper: PaperType,
    paperColor: Int,
    lines: PaperLines,
    dpi: Int,
    texture: PaperTexture,
    photo: ImageBitmap?,
    onResize: (Int, Int) -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    val cw by rememberUpdatedState(w)
    val ch by rememberUpdatedState(h)
    val resize by rememberUpdatedState(onResize)
    val maxSide = ProjectIO.MAX_SIDE
    val wider = stringResource(R.string.make_wider)
    val narrower = stringResource(R.string.make_narrower)
    val taller = stringResource(R.string.make_taller)
    val shorter = stringResource(R.string.make_shorter)
    val desc = stringResource(R.string.canvas_size_desc, w, h)
    fun step(fw: Float, fh: Float) {
        val nw = (cw * (if (lock) max(fw, fh) else fw)).roundToInt().coerceIn(16, maxSide)
        val nh = (ch * (if (lock) max(fw, fh) else fh)).roundToInt().coerceIn(16, maxSide)
        resize(nw, nh)
    }

    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .semantics {
                contentDescription = desc
                customActions = listOf(
                    CustomAccessibilityAction(wider) { step(1.1f, if (lock) 1.1f else 1f); true },
                    CustomAccessibilityAction(narrower) { step(1f / 1.1f, if (lock) 1f / 1.1f else 1f); true },
                    CustomAccessibilityAction(taller) { step(if (lock) 1.1f else 1f, 1.1f); true },
                    CustomAccessibilityAction(shorter) { step(if (lock) 1f / 1.1f else 1f, 1f / 1.1f); true },
                )
            },
    ) {
        val density = LocalDensity.current
        val areaW = constraints.maxWidth.toFloat()
        val areaH = constraints.maxHeight.toFloat()
        val square = min(areaW * 0.80f, areaH * 0.70f)
        val scale = square / maxSide
        val center = Offset(areaW / 2f, areaH * 0.44f)
        val touch = with(density) { 32.dp.toPx() }
        var snapped by remember { mutableStateOf<String?>(null) }
        val texTile by produceState<ImageBitmap?>(null, texture) {
            value = withContext(Dispatchers.Default) { PaperTextures.tile(texture)?.asImageBitmap() }
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(scale, lock) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val hw = cw * scale / 2f
                        val hh = ch * scale / 2f
                        val near = listOf(Offset(-hw, -hh), Offset(hw, -hh), Offset(-hw, hh), Offset(hw, hh))
                            .any { (center + it - down.position).getDistance() < touch }
                        if (!near || cw < 1 || ch < 1) return@awaitEachGesture
                        down.consume()
                        val w0 = cw
                        val h0 = ch
                        // The proportion currently held; it is let go only past a wider margin,
                        // so common proportions are easy to find and to keep.
                        var held: Float? = null
                        drag(down.id) { change ->
                            change.consume()
                            val dx = abs(change.position.x - center.x) * 2f / scale
                            val dy = abs(change.position.y - center.y) * 2f / scale
                            var nw: Float
                            var nh: Float
                            if (lock) {
                                val hi = maxSide / max(w0, h0).toFloat()
                                val lo = min(64f / min(w0, h0), hi)
                                val t = max(dx / w0, dy / h0).coerceIn(lo, hi)
                                nw = w0 * t; nh = h0 * t
                            } else {
                                nw = dx.coerceIn(64f, maxSide.toFloat())
                                nh = dy.coerceIn(64f, maxSide.toFloat())
                                val r = nw / nh
                                fun near(target: Float, margin: Float) = abs(r - target) / target < margin
                                val keep = held?.takeIf { near(it, 0.09f) }
                                val hit = keep
                                    ?: snapRatios.firstOrNull { near(it.first, 0.06f) }?.first
                                    ?: snapRatios.firstOrNull { near(1f / it.first, 0.06f) }?.let { 1f / it.first }
                                held = hit
                                if (hit != null) nh = nw / hit
                                val name = hit?.let { "$it" }
                                if (name != snapped) { snapped = name; if (name != null) haptic() }
                            }
                            val rw = ((nw / 10f).roundToInt() * 10).coerceIn(16, maxSide)
                            val heldRatio = held
                            val rh = when {
                                lock -> (rw * h0 / w0.toFloat()).roundToInt().coerceIn(16, maxSide)
                                // Exactly the proportion, so its name shows (not rounded off it).
                                heldRatio != null -> (rw / heldRatio).roundToInt().coerceIn(16, maxSide)
                                else -> ((nh / 10f).roundToInt() * 10).coerceIn(16, maxSide)
                            }
                            resize(rw, rh)
                        }
                        snapped = null
                    }
                },
        ) {
            // A corner of the atelier: wall, floor, and the easel.
            drawRect(Brush.verticalGradient(listOf(p.wallTop, p.wallBottom)))
            val floorTop = size.height * 0.86f
            drawRect(Brush.verticalGradient(listOf(p.floorB, p.floorA), floorTop, size.height), Offset(0f, floorTop), Size(size.width, size.height - floorTop))
            val hw = w * scale / 2f
            val hh = h * scale / 2f
            val rect = Rect(center.x - hw, center.y - hh, center.x + hw, center.y + hh)
            val leg = 5.dp.toPx()
            val headY = (rect.top - 18.dp.toPx()).coerceAtLeast(6.dp.toPx())
            drawLine(p.woodDark, Offset(center.x, headY), Offset(center.x + 10.dp.toPx(), size.height * 0.97f), leg * 0.8f, StrokeCap.Round)
            drawLine(p.wood, Offset(center.x, headY), Offset(center.x - size.width * 0.16f, size.height * 0.98f), leg, StrokeCap.Round)
            drawLine(p.wood, Offset(center.x, headY), Offset(center.x + size.width * 0.16f, size.height * 0.98f), leg, StrokeCap.Round)
            drawLine(p.wood, Offset(center.x, headY), Offset(center.x, size.height * 0.92f), leg * 1.1f, StrokeCap.Round)
            // The largest canvas allowed.
            val sq = square / 2f
            drawRoundRect(
                p.inkSoft.copy(alpha = 0.45f), Offset(center.x - sq, center.y - sq), Size(sq * 2, sq * 2), CornerRadius(6.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
            )
            // Canvas with its paper, photo and printed lines.
            drawRect(Color.Black.copy(alpha = 0.18f), Offset(rect.left + 4.dp.toPx(), rect.top + 5.dp.toPx()), rect.size)
            if (paper == PaperType.TRANSPARENT) {
                val cell = 8.dp.toPx()
                clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                    drawRect(Color.White, rect.topLeft, rect.size)
                    var y = rect.top
                    var row = 0
                    while (y < rect.bottom) {
                        var x = rect.left + (if (row % 2 == 0) 0f else cell)
                        while (x < rect.right) { drawRect(Color(0xFFDDDDDD), Offset(x, y), Size(cell, cell)); x += cell * 2 }
                        y += cell; row++
                    }
                }
            } else {
                drawRect(paperPreview(paper, paperColor), rect.topLeft, rect.size)
            }
            texTile?.let { tile ->
                if (paper != PaperType.TRANSPARENT) {
                    drawRect(
                        ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)), rect.topLeft, rect.size,
                        blendMode = BlendMode.Multiply,
                    )
                }
            }
            if (photo != null) {
                val s = min(rect.width / photo.width, rect.height / photo.height)
                val dw = photo.width * s
                val dh = photo.height * s
                drawImage(
                    photo, IntOffset.Zero, IntSize(photo.width, photo.height),
                    IntOffset((rect.center.x - dw / 2f).roundToInt(), (rect.center.y - dh / 2f).roundToInt()),
                    IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                )
            }
            if (lines != PaperLines.NONE) {
                val mm = dpi / 25.4f * scale
                val ink = Color(0x6E6E96C8)
                clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                    val step = (mm * if (lines == PaperLines.LINED) 8f else 5f).coerceAtLeast(3f)
                    var y = rect.top + step * (if (lines == PaperLines.LINED) 1.5f else 1f)
                    while (y < rect.bottom) {
                        if (lines == PaperLines.DOTS) {
                            var x = rect.left + step
                            while (x < rect.right) { drawCircle(ink, 1.2f, Offset(x, y)); x += step }
                        } else drawLine(ink, Offset(rect.left, y), Offset(rect.right, y), 1f)
                        y += step
                    }
                    if (lines == PaperLines.GRID) {
                        var x = rect.left + step
                        while (x < rect.right) { drawLine(ink, Offset(x, rect.top), Offset(x, rect.bottom), 1f); x += step }
                    }
                }
            }
            drawRect(p.moldDark.copy(alpha = 0.6f), rect.topLeft, rect.size, style = Stroke(1.dp.toPx()))
            // Ledge under the canvas and a clamp on top.
            drawRoundRect(p.wood, Offset(rect.left - 10.dp.toPx(), rect.bottom), Size(rect.width + 20.dp.toPx(), 6.dp.toPx()), CornerRadius(2.dp.toPx()))
            drawRoundRect(p.woodDark, Offset(center.x - 12.dp.toPx(), rect.top - 6.dp.toPx()), Size(24.dp.toPx(), 7.dp.toPx()), CornerRadius(2.dp.toPx()))
            // Corner handles.
            listOf(rect.topLeft, rect.topRight, rect.bottomLeft, rect.bottomRight).forEach { c ->
                drawCircle(Color.Black.copy(alpha = 0.2f), 11.dp.toPx(), c + Offset(0f, 1.5.dp.toPx()))
                drawCircle(scheme.surface, 10.dp.toPx(), c)
                drawCircle(scheme.primary, 10.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
            }
        }
        // Size readout and a hint, on a museum-style label.
        Surface(
            color = p.placard.copy(alpha = 0.94f),
            contentColor = p.ink,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 2.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                val ratio = ratioName(w, h)
                Text("$w × $h px" + (ratio?.let { " · $it" } ?: ""), fontFamily = FontFamily.Serif, fontSize = 15.sp)
                Text(stringResource(R.string.drag_corners_hint), fontSize = 11.sp, color = p.inkSoft)
            }
        }
    }
}
