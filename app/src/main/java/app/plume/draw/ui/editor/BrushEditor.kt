package app.plume.draw.ui.editor

import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Category
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.LineWeight
import androidx.compose.material3.FilterChip
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.plume.draw.R
import app.plume.draw.engine.Brush
import app.plume.draw.engine.BrushCategory
import app.plume.draw.engine.BrushStore
import app.plume.draw.engine.BrushTip
import app.plume.draw.engine.InputPoint
import app.plume.draw.engine.StrokeRenderer
import kotlin.math.roundToInt

/**
 * Brush studio: every setting of one brush, a live preview and a pad to try it.
 * Changes are saved as they are made; Back returns to the brush list.
 */
@Composable
fun BrushEditorPanel(c: EditorController, modifier: Modifier = Modifier) {
    val id = c.editingBrushId ?: c.currentBrush.id
    // A deleted brush falls back to the current one, so the panel never shows nothing.
    val b = BrushStore.byId(id) ?: c.currentBrush
    fun update(n: Brush) = BrushStore.update(n)
    val shownName = brushName(b)
    var nameText by remember(b.id) { mutableStateOf(shownName) }
    val copyFormat = stringResource(R.string.brush_copy)

    PanelSurface(
        title = stringResource(R.string.brush_studio),
        onClose = { c.panel = Panel.NONE },
        modifier = modifier,
        actions = {
            IconButton(onClick = { c.panel = Panel.BRUSHES }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back_to_brushes))
            }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
            OutlinedTextField(
                value = nameText,
                onValueChange = {
                    nameText = it.take(40)
                    if (nameText.isNotBlank()) update(b.copy(name = nameText.trim()))
                },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel(stringResource(R.string.preview))
            BrushPreviewLarge(b)
            VSpace(8.dp)
            TryPad(b, c.primaryColor)

            BrushSettingsFields(b, ::update)

            VSpace(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    val copy = BrushStore.duplicate(b, copyFormat.format(shownName))
                    c.selectBrush(copy)
                    c.editingBrushId = copy.id
                    c.showHud(HudKind.DONE, R.string.hud_brush_duplicated)
                }) { Text(stringResource(R.string.duplicate)) }
                if (b.isBuiltIn) {
                    TextButton(onClick = {
                        BrushStore.resetBuiltIn(b.id)
                        c.showHud(HudKind.DONE, R.string.hud_brush_reset)
                    }) { Text(stringResource(R.string.reset_to_default)) }
                } else {
                    TextButton(onClick = {
                        BrushStore.delete(b.id)
                        c.ensureBrushesExist()
                        c.editingBrushId = null
                        c.panel = Panel.BRUSHES
                        c.showHud(HudKind.DONE, R.string.hud_brush_deleted, shownName)
                    }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}


/** Every setting of a brush (shape, stroke, pressure). Shared by the editor panel and the brush bench. */
@Composable
fun BrushSettingsFields(b: Brush, update: (Brush) -> Unit) {
    Column {
        GroupCard(stringResource(R.string.category), Icons.Outlined.Category) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrushCategory.entries.forEach { cat ->
                    FilterChip(selected = b.category == cat, onClick = { update(b.copy(category = cat)) }, label = { Text(stringResource(cat.labelRes)) })
                }
            }
        }
        GroupCard(stringResource(R.string.tip_shape), Icons.Outlined.Brush) {
            SegmentedChoice(BrushTip.entries, b.tip, { stringResource(it.labelRes) }, { update(b.copy(tip = it)) })
            LabeledSlider(stringResource(R.string.default_size), sizeToSlider(b.size), { update(b.copy(size = sliderToSize(it))) }, 0f..1f, sizeLabel(b.size))
            LabeledSlider(stringResource(R.string.hardness), b.hardness, { update(b.copy(hardness = it)) }, 0f..1f, pct(b.hardness))
        }
        GroupCard(stringResource(R.string.stroke), Icons.Outlined.Timeline) {
            LabeledSlider(stringResource(R.string.opacity), b.opacity, { update(b.copy(opacity = it)) }, 0.01f..1f, pct(b.opacity))
            LabeledSlider(stringResource(R.string.flow), b.flow, { update(b.copy(flow = it)) }, 0.02f..1f, pct(b.flow))
            LabeledSlider(stringResource(R.string.spacing), b.spacing, { update(b.copy(spacing = it)) }, 0.02f..1f, pct(b.spacing))
            LabeledSlider(stringResource(R.string.scatter), b.scatter, { update(b.copy(scatter = it)) }, 0f..0.5f, pct(b.scatter * 2))
            LabeledSlider(
                stringResource(R.string.stabilizer), b.stabilizer.toFloat(), { update(b.copy(stabilizer = it.roundToInt())) }, 0f..10f,
                if (b.stabilizer == 0) stringResource(R.string.off) else "${b.stabilizer}", steps = 9,
            )
        }
        GroupCard(stringResource(R.string.pen_pressure), Icons.Outlined.Draw) {
            OptionRow(Icons.Outlined.LineWeight, stringResource(R.string.pressure_size), stringResource(R.string.pressure_size_desc), b.pressureSize, { update(b.copy(pressureSize = it)) })
            if (b.pressureSize) {
                LabeledSlider(stringResource(R.string.thinnest), b.minSizeRatio, { update(b.copy(minSizeRatio = it)) }, 0.01f..1f, pct(b.minSizeRatio))
            }
            OptionRow(Icons.Outlined.Gesture, stringResource(R.string.pressure_opacity), stringResource(R.string.pressure_opacity_desc), b.pressureOpacity, { update(b.copy(pressureOpacity = it)) })
            OptionRow(Icons.Outlined.BlurOn, stringResource(R.string.smooth_edges), stringResource(R.string.smooth_edges_desc), b.antialias, { update(b.copy(antialias = it)) })
        }
    }
}

private fun pct(v: Float) = "${(v * 100).roundToInt()}%"

@Composable
private fun BrushPreviewLarge(b: Brush) {
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = constraints.maxWidth
        val h = with(density) { 72.dp.roundToPx() }
        val img = remember(b, w, ink) {
            renderBrushPreview(b, w, h, ink.toArgb()).asImageBitmap()
        }
        Canvas(Modifier.fillMaxWidth().height(72.dp)) { drawImage(img) }
    }
}

/** A small paper to test the brush with the pen, with pressure. */
@Composable
private fun TryPad(b: Brush, color: Int) {
    val density = LocalDensity.current
    val brush by rememberUpdatedState(b)
    val ink by rememberUpdatedState(color)
    var tick by remember { mutableIntStateOf(0) }
    val description = stringResource(R.string.try_pad_desc)
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = constraints.maxWidth.coerceAtLeast(1)
            val h = with(density) { 140.dp.roundToPx() }
            val bmp = remember(w, h) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
            val renderer = remember(bmp) { StrokeRenderer(bmp) }
            val image = remember(bmp) { bmp.asImageBitmap() }
            Column {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .semantics { contentDescription = description }
                    .pointerInput(bmp) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            renderer.brush = brush
                            renderer.size = brush.size.coerceAtMost(h * 0.45f)
                            renderer.color = ink
                            renderer.stabilizer = brush.stabilizer
                            renderer.begin(InputPoint(down.position.x, down.position.y, down.pressure.coerceIn(0.05f, 1f)))
                            tick++
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val p = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!p.pressed) break
                                renderer.move(InputPoint(p.position.x, p.position.y, p.pressure.coerceIn(0.05f, 1f)))
                                tick++
                                p.consume()
                            }
                            renderer.end()
                            tick++
                        }
                    },
            ) {
                @Suppress("UNUSED_VARIABLE") val t = tick
                drawImage(image)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { bmp.eraseColor(0); tick++ }) {
                    Text(stringResource(R.string.clear_pad), fontWeight = FontWeight.Medium)
                }
            }
            }
        }
    }
}
