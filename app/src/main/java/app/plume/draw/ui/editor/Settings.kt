package app.plume.draw.ui.editor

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
import androidx.compose.material.icons.outlined.Draw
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
import app.plume.draw.ColorPickerStyle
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
        SectionLabel(stringResource(R.string.pen_and_touch))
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

        SectionLabel(stringResource(R.string.color_picker))
        SegmentedChoice(
            options = ColorPickerStyle.entries,
            selected = AppSettings.colorPickerStyle,
            label = { stringResource(it.labelRes) },
            onSelect = { AppSettings.updateColorPickerStyle(it) },
        )

        SectionLabel(stringResource(R.string.layout_and_feedback))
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

        SectionLabel(stringResource(R.string.language))
        LanguagePicker()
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
