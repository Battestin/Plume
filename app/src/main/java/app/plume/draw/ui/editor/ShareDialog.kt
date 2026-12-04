package app.plume.draw.ui.editor

import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Crop
import app.plume.draw.AppSettings
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import app.plume.draw.ui.hints.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.plume.draw.R
import app.plume.draw.engine.ProjectIO
import app.plume.draw.engine.ShareBackground
import app.plume.draw.engine.ShareFraming
import kotlin.math.min
import kotlin.math.roundToInt

enum class ShareKind(val labelRes: Int) { IMAGE(R.string.share_image), VIDEO(R.string.share_video) }

data class ShareOptions(
    val kind: ShareKind = ShareKind.IMAGE,
    val framing: ShareFraming = ShareFraming.ORIGINAL,
    val background: ShareBackground = ShareBackground.BLURRED,
    val format: ProjectIO.ImageFormat = ProjectIO.ImageFormat.JPG,
)

/**
 * Share to Instagram, WhatsApp, TikTok and other apps through Android's share sheet.
 * Picks a social-friendly shape; the artwork is always shown whole, never cropped.
 */
@Composable
fun ShareDialog(
    preview: Bitmap?,
    canShareVideo: Boolean,
    videoProgress: Float?,
    onShare: (ShareOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    var o by remember { mutableStateOf(ShareOptions()) }
    val previewImage = remember(preview) { preview?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_to_social)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (canShareVideo) {
                    SegmentedChoice(ShareKind.entries, o.kind, { stringResource(it.labelRes) }, { o = o.copy(kind = it) })
                    VSpace(12.dp)
                }
                if (o.kind == ShareKind.IMAGE) {
                    // Live preview of the frame and background.
                    val frameRatio = if (o.framing == ShareFraming.ORIGINAL) {
                        preview?.let { it.width / it.height.toFloat() } ?: 1f
                    } else o.framing.w / o.framing.h.toFloat()
                    val bg = when (o.background) {
                        ShareBackground.WHITE -> Color.White
                        ShareBackground.BLACK -> Color.Black
                        ShareBackground.BLURRED -> Color(0xFF9A9A9A)
                    }
                    val desc = stringResource(o.framing.labelRes)
                    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = desc }) {
                            val fh = size.height
                            val fw = min(size.width, fh * frameRatio)
                            val fhh = fw / frameRatio
                            val left = (size.width - fw) / 2f
                            val top = (size.height - fhh) / 2f
                            drawRect(if (o.framing == ShareFraming.ORIGINAL) Color.Transparent else bg, Offset(left, top), Size(fw, fhh))
                            previewImage?.let { img ->
                                val margin = if (o.framing == ShareFraming.ORIGINAL) 0f else 0.06f
                                val fit = min(fw * (1 - 2 * margin) / img.width, fhh * (1 - 2 * margin) / img.height)
                                val w = img.width * fit
                                val h = img.height * fit
                                drawImage(
                                    img,
                                    dstOffset = IntOffset((left + (fw - w) / 2f).roundToInt(), (top + (fhh - h) / 2f).roundToInt()),
                                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                                )
                            }
                        }
                    }
                    GroupCard(stringResource(R.string.framing), Icons.Outlined.Crop) {
                        SegmentedChoice(ShareFraming.entries, o.framing, { stringResource(it.labelRes) }, { o = o.copy(framing = it) })
                        if (o.framing != ShareFraming.ORIGINAL) {
                            SectionLabel(stringResource(R.string.background))
                            SegmentedChoice(ShareBackground.entries, o.background, { stringResource(it.labelRes) }, { o = o.copy(background = it) })
                        }
                    }
                    GroupCard(stringResource(R.string.file_format), Icons.Outlined.Image) {
                        SegmentedChoice(ProjectIO.ImageFormat.entries, o.format, { it.name }, { o = o.copy(format = it) })
                        if (rememberSignature() != null) {
                            LabeledSwitch(stringResource(R.string.sign_image), AppSettings.signOnExport, { AppSettings.updateSignOnExport(it) })
                        }
                    }
                    Text(
                        stringResource(R.string.share_format_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    Text(stringResource(R.string.share_video_note), style = MaterialTheme.typography.bodyMedium)
                    if (videoProgress != null) {
                        Text(
                            stringResource(R.string.making_video, (videoProgress * 100).roundToInt()),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        LinearProgressIndicator(progress = { videoProgress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
                Text(
                    stringResource(R.string.share_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                )
            }
        },
        confirmButton = {
            FilledTonalButton(enabled = videoProgress == null, onClick = { onShare(o) }) {
                Icon(Icons.Outlined.Share, contentDescription = null)
                Text("  " + stringResource(R.string.share))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
