package app.plume.draw.ui.editor

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import app.plume.draw.ui.SafeArea
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.outlined.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.plume.draw.AppSettings
import app.plume.draw.R
import app.plume.draw.engine.Signature
import app.plume.draw.engine.SignatureStamp
import app.plume.draw.ui.hints.Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The signature image, loaded in the background; refreshed when it changes. */
@Composable
fun rememberSignature(): ImageBitmap? {
    val context = LocalContext.current
    val version = AppSettings.signVersion
    val sig by produceState<ImageBitmap?>(null, version) {
        value = withContext(Dispatchers.IO) { Signature.load(context)?.asImageBitmap() }
    }
    return sig
}

/** A light checkerboard, so a transparent signature shows what is and is not ink. */
private fun Modifier.checkerboard() = this.background(Color(0xFFF2F2F2))

@OptIn(ExperimentalLayoutApi::class)
/** Settings: choose a signature image (PNG with transparency, or a photo of it on paper), or remove it. */
@Composable
fun SignatureSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sig = rememberSignature()
    var failed by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Signature.import(context, uri, AppSettings.signClearLight) }
                failed = !ok
                if (ok) AppSettings.signatureChanged()
            }
        }
    }
    Column {
        Text(stringResource(R.string.signature_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        val description = stringResource(R.string.signature)
        Box(
            Modifier
                .padding(vertical = 8.dp)
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(12.dp))
                .checkerboard()
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            if (sig != null) {
                Image(sig, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            } else {
                Text(stringResource(R.string.signature_none), color = Color(0xFF6B6B6B), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (failed) Text(stringResource(R.string.msg_import_failed), color = scheme.error, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { drawing = true }) {
                Icon(Icons.Outlined.Draw, contentDescription = null)
                Text(stringResource(R.string.signature_draw), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Outlined.Image, contentDescription = null)
                Text(stringResource(R.string.signature_choose), modifier = Modifier.padding(start = 8.dp))
            }
            if (sig != null) {
                TextButton(onClick = {
                    Signature.remove(context)
                    AppSettings.updateSignOnExport(false)
                    AppSettings.signatureChanged()
                }) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = scheme.error)
                    Text(stringResource(R.string.signature_remove), color = scheme.error, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        LabeledSwitch(stringResource(R.string.signature_clear_light), AppSettings.signClearLight, { AppSettings.updateSignClearLight(it) })
        Text(stringResource(R.string.signature_clear_light_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
    if (drawing) {
        SignaturePad(
            onCancel = { drawing = false },
            onSave = { bmp ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { Signature.save(context, bmp) }
                    bmp.recycle()
                    drawing = false
                    failed = !ok
                    if (ok) AppSettings.signatureChanged()
                }
            },
        )
    }
}

/** Ink colors for a drawn signature. */
private val inks = listOf(0xFF1C1915, 0xFF1F3A8A, 0xFF7A1F1F, 0xFFFFFFFF).map { it.toInt() }

/**
 * A small pad to sign on, right in the app. The background is transparent, so the result is
 * a PNG of ink only. Pressure from the pen makes the line thicker or thinner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignaturePad(onCancel: () -> Unit, onSave: (android.graphics.Bitmap) -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val scheme = MaterialTheme.colorScheme
        var ink by remember { mutableIntStateOf(inks[0]) }
        var width by remember { mutableFloatStateOf(6f) }
        var tick by remember { mutableIntStateOf(0) }
        var hasInk by remember { mutableStateOf(false) }
        // The pad: a wide strip, 1200 x 400 pixels (3:1), drawn on a transparent bitmap.
        val pad = remember { android.graphics.Bitmap.createBitmap(1200, 400, android.graphics.Bitmap.Config.ARGB_8888) }
        val before = remember { android.graphics.Bitmap.createBitmap(1200, 400, android.graphics.Bitmap.Config.ARGB_8888) }
        val canvas = remember { android.graphics.Canvas(pad) }
        val image = remember { pad.asImageBitmap() }
        val paint = remember {
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
        }
        val currentInk by rememberUpdatedState(ink)
        val currentWidth by rememberUpdatedState(width)
        Surface(shape = RoundedCornerShape(24.dp), color = scheme.surface, modifier = Modifier.padding(24.dp).widthIn(max = 720.dp)) {
            // Scrolls when the screen is short (a phone on its side), so Save is always reachable.
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(stringResource(R.string.signature_draw_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.signature_draw_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                val padDesc = stringResource(R.string.signature_draw_title)
                BoxWithConstraints(
                    Modifier
                        .padding(vertical = 12.dp)
                        .fillMaxWidth()
                        .aspectRatio(3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ink == inks[3]) Color(0xFF3A3632) else Color(0xFFFBF8F2))
                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp)),
                ) {
                    val toPad = 1200f / constraints.maxWidth.coerceAtLeast(1)
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = padDesc }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    android.graphics.Canvas(before).apply {
                                        drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                                        drawBitmap(pad, 0f, 0f, null)
                                    }
                                    paint.color = currentInk
                                    var last = down.position * toPad
                                    var lastW = currentWidth * (0.4f + 0.6f * down.pressure.coerceIn(0.05f, 1f))
                                    paint.strokeWidth = lastW
                                    canvas.drawPoint(last.x, last.y, paint)
                                    hasInk = true
                                    tick++
                                    down.consume()
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val pc = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!pc.pressed) break
                                        val pt = pc.position * toPad
                                        val w = currentWidth * (0.4f + 0.6f * pc.pressure.coerceIn(0.05f, 1f))
                                        // Ease the width between samples, so the line swells smoothly.
                                        paint.strokeWidth = (lastW + w) / 2f
                                        canvas.drawLine(last.x, last.y, pt.x, pt.y, paint)
                                        last = pt
                                        lastW = w
                                        tick++
                                        pc.consume()
                                    }
                                }
                            },
                    ) {
                        @Suppress("UNUSED_VARIABLE") val t = tick
                        // A line to sign on.
                        drawLine(Color(0x33000000), Offset(size.width * 0.06f, size.height * 0.78f), Offset(size.width * 0.94f, size.height * 0.78f), 2f)
                        drawImage(image, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
                    }
                }
                // Inks and thickness on one line; on a narrow screen, on two.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 420.dp
                    val inkRow: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            inks.forEach { c ->
                                val sel = c == ink
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(if (sel) 3.dp else 1.dp, if (sel) scheme.primary else scheme.outlineVariant, CircleShape)
                                        .semantics { selected = sel; contentDescription = "#%06X".format(c and 0xFFFFFF) }
                                        .clickable(role = Role.RadioButton) { ink = c },
                                )
                            }
                        }
                    }
                    val thickness: @Composable (Modifier) -> Unit = { m ->
                        Row(m, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.signature_thickness), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                            Slider(value = width, onValueChange = { width = it }, valueRange = 2f..16f, modifier = Modifier.weight(1f))
                        }
                    }
                    if (narrow) {
                        Column { inkRow(); thickness(Modifier.fillMaxWidth()) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            inkRow()
                            thickness(Modifier.weight(1f).padding(start = 18.dp))
                        }
                    }
                }
                // Undo and Clear on one side, Cancel and Save on the other; on a narrow screen,
                // Cancel and Save move to their own line instead of being pushed off the edge.
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            pad.eraseColor(0)
                            canvas.drawBitmap(before, 0f, 0f, null)
                            tick++
                        }) { Text(stringResource(R.string.undo)) }
                        TextButton(onClick = { pad.eraseColor(0); before.eraseColor(0); hasInk = false; tick++ }) { Text(stringResource(R.string.clear_pad)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                        Button(onClick = { onSave(pad.copy(android.graphics.Bitmap.Config.ARGB_8888, true)) }, enabled = hasInk) { Text(stringResource(R.string.save)) }
                    }
                }
            }
        }
    }
}

/**
 * Place the signature on the artwork before exporting: drag it anywhere, pinch (or use the
 * slider) to size it, or send it to a corner with the buttons. Back or Cancel leave without
 * exporting.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignaturePlacer(
    art: ImageBitmap?,
    signature: ImageBitmap,
    initial: SignatureStamp,
    onCancel: () -> Unit,
    onConfirm: (SignatureStamp) -> Unit,
) {
    // Drawn as a layer in the app's own window, not as a dialog window: there the insets of the
    // navigation bar are always known, so the buttons at the bottom are never under it.
    BackHandler(onBack = onCancel)
    DarkSystemBarIcons()
    var stamp by remember { mutableStateOf(initial) }
    val sigAspect = signature.height / signature.width.toFloat().coerceAtLeast(1f)
    val title = stringResource(R.string.signature_place)
    Box(Modifier.fillMaxSize()) {
        // The Surface takes every touch, so nothing reaches the editor below.
        Surface(color = Color(0xFF1E1B18), modifier = Modifier.fillMaxSize().semantics { paneTitle = title }) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(SafeArea.all)) {
                Text(
                    stringResource(R.string.signature_place),
                    color = Color.White, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    if (art == null) return@BoxWithConstraints
                    val boxW = constraints.maxWidth.toFloat()
                    val boxH = constraints.maxHeight.toFloat()
                    val scale = minOf(boxW / art.width, boxH / art.height)
                    val shownW = art.width * scale
                    val shownH = art.height * scale
                    val left = (boxW - shownW) / 2f
                    val top = (boxH - shownH) / 2f
                    val density = LocalDensity.current
                    val placeDesc = stringResource(R.string.signature_place_desc)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = placeDesc }
                            .pointerInput(shownW, shownH, sigAspect) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val w = (stamp.width * zoom).coerceIn(0.03f, 0.9f)
                                    val halfW = w / 2f
                                    val halfH = w * shownW * sigAspect / shownH / 2f
                                    stamp = SignatureStamp(
                                        (stamp.x + pan.x / shownW).coerceIn(halfW, 1f - halfW),
                                        (stamp.y + pan.y / shownH).coerceIn(halfH.coerceAtMost(0.5f), (1f - halfH).coerceAtLeast(0.5f)),
                                        w,
                                    )
                                }
                            },
                    ) {
                        Image(art, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        val sw = stamp.width * shownW
                        val sh = sw * sigAspect
                        val sx = left + stamp.x * shownW - sw / 2f
                        val sy = top + stamp.y * shownH - sh / 2f
                        with(density) {
                            Image(
                                signature, contentDescription = null, contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .offset { IntOffset(sx.roundToInt(), sy.roundToInt()) }
                                    .size(sw.toDp(), sh.toDp()),
                            )
                        }
                        // A dashed box around the signature while placing it.
                        Canvas(Modifier.fillMaxSize()) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            drawRect(Color.White, Offset(sx - 4f, sy - 4f), Size(sw + 8f, sh + 8f), style = Stroke(2f, pathEffect = dash))
                            drawRect(Color.Black.copy(alpha = 0.5f), Offset(sx - 5f, sy - 5f), Size(sw + 10f, sh + 10f), style = Stroke(1f, pathEffect = dash))
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.signature_size), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                    Slider(value = stamp.width, onValueChange = { stamp = stamp.copy(width = it) }, valueRange = 0.03f..0.9f)
                    // Corners on one side, Cancel and Export on the other; on a narrow screen the
                    // buttons move to their own line instead of being pushed off the edge.
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val m = stamp.width / 2f + 0.03f
                        @Composable
                        fun corner(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, x: Float, y: Float) {
                            IconButton(onClick = { stamp = stamp.copy(x = x, y = y) }) {
                                Icon(icon, stringResource(label), tint = Color.White)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            corner(Icons.Outlined.NorthWest, R.string.corner_top_left, m, 0.08f)
                            corner(Icons.Outlined.NorthEast, R.string.corner_top_right, 1f - m, 0.08f)
                            corner(Icons.Outlined.SouthWest, R.string.corner_bottom_left, m, 0.92f)
                            corner(Icons.Outlined.SouthEast, R.string.corner_bottom_right, 1f - m, 0.92f)
                        }
                        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = Color.White) }
                            Button(onClick = { onConfirm(stamp) }) { Text(stringResource(R.string.export)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * While a full-screen dark layer is shown, the status bar and navigation bar icons are light,
 * so they stay visible on it. The previous look comes back when the layer closes.
 */
@Composable
private fun DarkSystemBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        var ctx = view.context
        while (ctx !is android.app.Activity && ctx is android.content.ContextWrapper) ctx = ctx.baseContext
        val window = (ctx as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = controller?.isAppearanceLightStatusBars
        val nav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (status != null) controller?.isAppearanceLightStatusBars = status
            if (nav != null) controller?.isAppearanceLightNavigationBars = nav
        }
    }
}
