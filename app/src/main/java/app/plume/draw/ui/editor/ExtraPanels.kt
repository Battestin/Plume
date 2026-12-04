package app.plume.draw.ui.editor

import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.plume.draw.AppSettings
import app.plume.draw.CanvasChange
import app.plume.draw.R
import app.plume.draw.engine.ProjectIO
import kotlin.math.roundToInt

// ======================= Adjustments =======================

@Composable
fun AdjustPanel(c: EditorController, modifier: Modifier = Modifier) {
    var v by remember { mutableStateOf(AdjustValues()) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        started = c.beginAdjust()
        if (!started) c.panel = Panel.NONE
    }
    // Leaving the panel without Apply puts the original pixels back.
    DisposableEffect(Unit) { onDispose { c.cancelAdjust() } }
    fun set(n: AdjustValues) { v = n; c.previewAdjust(n) }

    PanelSurface(title = stringResource(R.string.adjustments), onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(
                stringResource(if (c.selection != null) R.string.adjust_scope_selection else R.string.adjust_scope_layer, c.activeLayer?.name ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LabeledSlider(stringResource(R.string.hue), v.hue, { set(v.copy(hue = it)) }, -180f..180f, "${v.hue.roundToInt()}°")
            LabeledSlider(stringResource(R.string.saturation), v.saturation, { set(v.copy(saturation = it)) }, 0f..2f, "${(v.saturation * 100).roundToInt()}%")
            LabeledSlider(stringResource(R.string.brightness), v.brightness, { set(v.copy(brightness = it)) }, -1f..1f, "${(v.brightness * 100).roundToInt()}")
            LabeledSlider(stringResource(R.string.contrast), v.contrast, { set(v.copy(contrast = it)) }, 0f..2f, "${(v.contrast * 100).roundToInt()}%")
            LabeledSlider(stringResource(R.string.blur), v.blur, { set(v.copy(blur = it)) }, 0f..40f, "${v.blur.roundToInt()} px")
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = { set(AdjustValues()) }) { Text(stringResource(R.string.reset)) }
                OutlinedButton(onClick = { c.panel = Panel.NONE }) { Text(stringResource(R.string.cancel)) }
                FilledTonalButton(onClick = { c.applyAdjust(); c.panel = Panel.NONE }) { Text(stringResource(R.string.apply)) }
            }
        }
    }
}

// ======================= Canvas, export and time-lapse =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CanvasPanel(
    c: EditorController,
    videoProgress: Float?,
    frameCount: Int,
    onChange: (CanvasChange) -> Unit,
    onExport: (ProjectIO.ImageFormat) -> Unit,
    onShare: (ProjectIO.ImageFormat) -> Unit,
    onExportVideo: () -> Unit,
    onExportPsd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var format by remember { mutableStateOf(ProjectIO.ImageFormat.PNG) }
    var confirm by remember { mutableStateOf<CanvasChange?>(null) }
    var sizeDialog by remember { mutableStateOf<String?>(null) } // "resize" or "canvas"

    PanelSurface(title = stringResource(R.string.canvas_and_export), onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            GroupCard(stringResource(R.string.export), Icons.Outlined.SaveAlt) {
                SegmentedChoice(ProjectIO.ImageFormat.entries, format, { it.name }, { format = it })
                if (rememberSignature() != null) {
                    OptionRow(
                        Icons.Outlined.Draw, stringResource(R.string.sign_image), stringResource(R.string.sign_image_desc),
                        AppSettings.signOnExport, { AppSettings.updateSignOnExport(it) },
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onExport(format) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null); Text("  " + stringResource(R.string.save_to_gallery))
                    }
                    OutlinedButton(onClick = { onShare(format) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Share, contentDescription = null); Text("  " + stringResource(R.string.share_to_social))
                    }
                }
                // Every layer, folder, mask and blend mode, for Photoshop, Krita, GIMP and others.
                OutlinedButton(onClick = onExportPsd, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Layers, contentDescription = null); Text("  " + stringResource(R.string.export_psd))
                }
                Text(
                    stringResource(R.string.export_psd_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            GroupCard(stringResource(R.string.timelapse), Icons.Outlined.Movie) {
                OptionRow(
                    Icons.Outlined.Movie, stringResource(R.string.record_timelapse), stringResource(R.string.record_timelapse_desc, frameCount),
                    c.recordTimelapse, { c.updateRecordTimelapse(it) },
                )
                if (videoProgress != null) {
                    Text(stringResource(R.string.making_video, (videoProgress * 100).roundToInt()), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { videoProgress }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                } else {
                    OutlinedButton(onClick = onExportVideo, enabled = frameCount > 1, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.export_video))
                    }
                }
            }
            GroupCard(stringResource(R.string.canvas), Icons.Outlined.PhotoSizeSelectLarge) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ActionTile(Icons.Outlined.Flip, stringResource(R.string.flip_h_short), { c.flipCanvas(true) })
                    ActionTile(Icons.Outlined.Flip, stringResource(R.string.flip_v_short), { c.flipCanvas(false) }, iconRotation = 90f)
                    ActionTile(Icons.Outlined.RotateLeft, stringResource(R.string.rotate_left), { confirm = CanvasChange.Rotate(false) })
                    ActionTile(Icons.Outlined.RotateRight, stringResource(R.string.rotate_right), { confirm = CanvasChange.Rotate(true) })
                    ActionTile(Icons.Outlined.PhotoSizeSelectLarge, stringResource(R.string.resize_image), { sizeDialog = "resize" })
                    ActionTile(Icons.Outlined.OpenInFull, stringResource(R.string.canvas_size), { sizeDialog = "canvas" })
                    ActionTile(Icons.Outlined.Crop, stringResource(R.string.crop_to_selection), { confirm = CanvasChange.CropToSelection }, enabled = c.selection != null)
                }
                Text(
                    stringResource(R.string.canvas_size_now, c.doc.width, c.doc.height),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    confirm?.let { change ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.canvas_change_title)) },
            text = { Text(stringResource(R.string.canvas_change_desc)) },
            confirmButton = { TextButton(onClick = { confirm = null; onChange(change) }) { Text(stringResource(R.string.continue_label)) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    sizeDialog?.let { kind ->
        SizeDialog(
            title = stringResource(if (kind == "resize") R.string.resize_image else R.string.canvas_size),
            w = c.doc.width, h = c.doc.height,
            onDismiss = { sizeDialog = null },
            onConfirm = { w, h ->
                sizeDialog = null
                confirm = if (kind == "resize") CanvasChange.Resize(w, h) else CanvasChange.CanvasSize(w, h)
            },
        )
    }
}

@Composable
private fun SizeDialog(title: String, w: Int, h: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    var tw by remember { mutableStateOf(w.toString()) }
    var th by remember { mutableStateOf(h.toString()) }
    var keepRatio by remember { mutableStateOf(true) }
    val nw = tw.toIntOrNull()
    val nh = th.toIntOrNull()
    val ok = nw != null && nh != null && nw in 16..ProjectIO.MAX_SIDE && nh in 16..ProjectIO.MAX_SIDE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(tw, { v ->
                        tw = v.filter(Char::isDigit).take(4)
                        val x = tw.toIntOrNull()
                        if (keepRatio && x != null) th = (x * h / w.toFloat()).roundToInt().toString()
                    }, label = { Text(stringResource(R.string.width)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp))
                    OutlinedTextField(th, { v ->
                        th = v.filter(Char::isDigit).take(4)
                        val y = th.toIntOrNull()
                        if (keepRatio && y != null) tw = (y * w / h.toFloat()).roundToInt().toString()
                    }, label = { Text(stringResource(R.string.height)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp))
                }
                LabeledSwitch(stringResource(R.string.keep_proportions), keepRatio, { keepRatio = it })
                if (!ok) Text(stringResource(R.string.size_limits, ProjectIO.MAX_SIDE), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { if (nw != null && nh != null) onConfirm(nw, nh) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ======================= Text =======================

@Composable
fun TextDialog(c: EditorController) {
    var text by remember { mutableStateOf("") }
    var font by remember { mutableStateOf(TextFont.SANS) }
    var size by remember { mutableStateOf(64f) }
    var bold by remember { mutableStateOf(false) }
    var italic by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { c.textRequest = null },
        title = { Text(stringResource(R.string.add_text)) },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it.take(500) },
                    label = { Text(stringResource(R.string.text)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                )
                VSpace(8.dp)
                SegmentedChoice(TextFont.entries, font, { stringResource(it.labelRes) }, { font = it })
                LabeledSlider(stringResource(R.string.text_size), size, { size = it }, 8f..400f, "${size.roundToInt()} px")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(bold, { bold = !bold }, { Text(stringResource(R.string.bold), fontWeight = FontWeight.Bold) })
                    FilterChip(italic, { italic = !italic }, { Text(stringResource(R.string.italic)) })
                }
                Text(
                    stringResource(R.string.text_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { c.addText(text, font, size, bold, italic) }) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = { c.textRequest = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

// ======================= Exact value =======================

/** Type an exact number (size in px, opacity in %). */
@Composable
fun ValueDialog(title: String, initial: Int, range: IntRange, unit: String, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var t by remember { mutableStateOf(initial.toString()) }
    val v = t.toIntOrNull()
    val ok = v != null && v in range
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                t, { t = it.filter(Char::isDigit).take(4) },
                suffix = { Text(unit) },
                supportingText = { Text("${range.first}–${range.last} $unit") },
                isError = !ok,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(enabled = ok, onClick = { if (v != null) onConfirm(v) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ======================= Gesture tips =======================

@Composable
fun GestureTipsDialog(onDone: () -> Unit) {
    val tips = listOf(
        Icons.AutoMirrored.Filled.Undo to R.string.tip_two_finger,
        Icons.AutoMirrored.Filled.Redo to R.string.tip_three_finger,
        Icons.Outlined.Pinch to R.string.tip_pinch,
        Icons.Outlined.Colorize to R.string.tip_hold_pick,
        Icons.Outlined.Gesture to R.string.tip_hold_shape,
        Icons.Outlined.TouchApp to R.string.tip_tap_outside,
    )
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.gesture_tips)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tips.forEach { (icon, res) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Text(stringResource(res), modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.got_it)) } },
    )
}
