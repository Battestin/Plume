package app.plume.draw.ui.editor

import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.plume.draw.AppSettings
import app.plume.draw.HomeScene
import app.plume.draw.AtelierSeasonMode
import app.plume.draw.ColorPickerStyle
import app.plume.draw.PenButtonAction
import app.plume.draw.PressureCurve
import app.plume.draw.R

@Composable
fun SettingsPanel(c: EditorController, modifier: Modifier = Modifier) {
    PanelSurface(title = stringResource(R.string.settings), onClose = { c.panel = Panel.NONE }, modifier = modifier) {
        SettingsContent(Modifier.verticalScroll(rememberScrollState()).padding(12.dp))
    }
}

/** Shared by the canvas settings panel and the gallery. */
@Composable
fun SettingsContent(modifier: Modifier = Modifier) {
    Column(modifier) {
        GroupCard(stringResource(R.string.pen_and_touch), Icons.Outlined.Draw) {
            OptionRow(
                icon = Icons.Outlined.Draw,
                title = stringResource(R.string.stylus_only),
                description = stringResource(R.string.stylus_only_desc),
                checked = AppSettings.stylusOnly,
                onChange = { AppSettings.updateStylusOnly(it) },
            )
            OptionRow(
                icon = Icons.Outlined.BackHand,
                title = stringResource(R.string.palm_rejection),
                description = stringResource(R.string.palm_rejection_desc),
                checked = AppSettings.palmRejection,
                onChange = { AppSettings.updatePalmRejection(it) },
            )
            SectionLabel(stringResource(R.string.pen_button))
            PenButtonPicker()
            SectionLabel(stringResource(R.string.pressure_curve))
            PressureCurvePicker()
        }

        GroupCard(stringResource(R.string.helpers), Icons.Outlined.AutoFixHigh) {
            OptionRow(
                Icons.Outlined.Colorize, stringResource(R.string.hold_eyedropper), stringResource(R.string.hold_eyedropper_desc),
                AppSettings.holdEyedropper, { AppSettings.updateHoldEyedropper(it) },
            )
            OptionRow(
                Icons.Outlined.Gesture, stringResource(R.string.hold_shape), stringResource(R.string.hold_shape_desc),
                AppSettings.holdShape, { AppSettings.updateHoldShape(it) },
            )
            OptionRow(
                Icons.Outlined.Movie, stringResource(R.string.timelapse_default), stringResource(R.string.timelapse_default_desc),
                AppSettings.recordTimelapse, { AppSettings.updateRecordTimelapse(it) },
            )
            TextButton(onClick = { AppSettings.updateGestureTipsShown(false) }) { Text(stringResource(R.string.show_gesture_tips)) }
        }

        GroupCard(stringResource(R.string.layout_and_feedback), Icons.Outlined.Tune) {
            SectionLabel(stringResource(R.string.color_picker))
            SegmentedChoice(
                options = ColorPickerStyle.entries,
                selected = AppSettings.colorPickerStyle,
                label = { stringResource(it.labelRes) },
                onSelect = { AppSettings.updateColorPickerStyle(it) },
            )
            OptionRow(
                icon = Icons.Outlined.SwapHoriz,
                title = stringResource(R.string.left_handed),
                description = stringResource(R.string.left_handed_desc),
                checked = AppSettings.leftHanded,
                onChange = { AppSettings.updateLeftHanded(it) },
            )
            OptionRow(
                icon = Icons.Outlined.Vibration,
                title = stringResource(R.string.haptics),
                description = stringResource(R.string.haptics_desc),
                checked = AppSettings.haptics,
                onChange = { AppSettings.updateHaptics(it) },
            )
            OptionRow(
                icon = Icons.Outlined.Memory,
                title = stringResource(R.string.gpu_rendering),
                description = stringResource(R.string.gpu_rendering_desc),
                checked = AppSettings.gpuRendering,
                onChange = { AppSettings.updateGpuRendering(it) },
            )
        }

        GroupCard(stringResource(R.string.home_scene), Icons.Outlined.Home) {
            HomeScenePicker()
            OptionRow(
                icon = Icons.Outlined.Lightbulb,
                title = stringResource(R.string.studio_hints),
                description = stringResource(R.string.studio_hints_desc),
                checked = AppSettings.studioHints,
                onChange = { AppSettings.updateStudioHints(it) },
            )
            SectionLabel(stringResource(R.string.atelier_seasons))
            SeasonPicker()
        }

        GroupCard(stringResource(R.string.signature), Icons.Outlined.HistoryEdu) {
            SignatureSettings()
        }

        GroupCard(stringResource(R.string.language), Icons.Outlined.Translate) {
            LanguagePicker()
        }

        GroupCard(stringResource(R.string.privacy), Icons.Outlined.Shield) {
            OptionRow(
                Icons.Outlined.Shield, stringResource(R.string.block_screenshots), stringResource(R.string.block_screenshots_desc),
                AppSettings.blockScreenshots, { AppSettings.updateBlockScreenshots(it) },
            )
            Text(
                stringResource(R.string.privacy_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            )
        }
        VSpace(12.dp)
    }
}

@Composable
private fun LanguagePicker() {
    // Changing the language restarts the screen; the drawing stays open.
    var current by remember { mutableStateOf(AppSettings.currentLanguageTag()) }
    val options = listOf("" to stringResource(R.string.system_default)) +
        AppSettings.languages.map { it.tag to it.nativeName }
    val scheme = MaterialTheme.colorScheme
    Column {
        options.forEach { (tag, name) ->
            val selected = if (tag.isEmpty()) current.isEmpty()
            else current.substringBefore('-').equals(tag.substringBefore('-'), ignoreCase = true)
            val bg by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent, label = "lang")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton) {
                        current = tag
                        AppSettings.setLanguage(tag)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    name,
                    modifier = Modifier.padding(start = 12.dp),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Text(
            stringResource(R.string.language_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, start = 12.dp, end = 12.dp),
        )
    }
}

/** Which scene the home screen shows. */
@Composable
private fun HomeScenePicker() {
    val scheme = MaterialTheme.colorScheme
    Column {
        HomeScene.entries.forEach { m ->
            val selected = AppSettings.homeScene == m
            val bg by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent, label = "home")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton) { AppSettings.updateHomeScene(m) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(stringResource(m.labelRes), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    Text(stringResource(m.descRes), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** What the atelier window shows: the default scene, the season of the user's region, or one fixed season. */
@Composable
private fun SeasonPicker() {
    val scheme = MaterialTheme.colorScheme
    Column {
        AtelierSeasonMode.entries.forEach { m ->
            val selected = AppSettings.seasonMode == m
            val bg by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent, label = "season")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton) { AppSettings.updateSeasonMode(m) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(stringResource(m.labelRes), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    when (m) {
                        AtelierSeasonMode.FIXED -> Text(stringResource(R.string.season_fixed_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        AtelierSeasonMode.AUTO -> Text(stringResource(R.string.season_auto_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun PenButtonPicker() {
    val scheme = MaterialTheme.colorScheme
    Column {
        PenButtonAction.entries.forEach { a ->
            val selected = AppSettings.penButton == a
            val bg by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent, label = "pen")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton) { AppSettings.updatePenButton(a) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(stringResource(a.labelRes), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    Text(stringResource(a.descRes), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
        Text(
            stringResource(R.string.pen_button_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp),
        )
    }
}

/** Curve presets plus a fine-tune slider, with a small graph of input → output pressure. */
@Composable
private fun PressureCurvePicker() {
    val scheme = MaterialTheme.colorScheme
    Column {
        SegmentedChoice(PressureCurve.entries, AppSettings.pressureCurve, { stringResource(it.labelRes) }, { AppSettings.updatePressureCurve(it) })
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surfaceVariant)) {
                val n = 40
                val path = androidx.compose.ui.graphics.Path()
                for (i in 0..n) {
                    val x = i / n.toFloat()
                    val y = AppSettings.curvedPressure(x)
                    val px = x * size.width
                    val py = size.height - y * size.height
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawLine(scheme.outline, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, 0f), 1f)
                drawPath(path, scheme.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
            Text(
                stringResource(R.string.pressure_curve_desc),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        if (AppSettings.pressureCurve == PressureCurve.CUSTOM) {
            LabeledSlider(
                stringResource(R.string.firmness), AppSettings.pressureGamma, { AppSettings.updatePressureGamma(it) },
                0.3f..3f, "%.1f".format(AppSettings.pressureGamma),
            )
        }
    }
}
