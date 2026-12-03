package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect

/**
 * Flattens the layer stack into [output]. Only the dirty rectangle is redrawn,
 * which keeps stroke updates cheap on large canvases.
 *
 * Masks: a layer's pixels are multiplied by its mask's alpha before anything else,
 * so blending and clipping see the masked result.
 *
 * Clipping groups: a run of clipping layers sits on the nearest non-clipping
 * layer below it (the base). Each clipping layer is masked by the base's alpha,
 * blended into the group with its own mode, and the group is then blended into
 * the output with the base's mode and opacity.
 */
class Compositor(width: Int, height: Int, colorSpace: android.graphics.ColorSpace = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB)) {
    val output: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, true, colorSpace)
    private val outCanvas = Canvas(output)

    private val group: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, true, colorSpace)
    private val groupCanvas = Canvas(group)

    private val clipTmp: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, true, colorSpace)
    private val clipCanvas = Canvas(clipTmp)

    private val space = colorSpace
    private val fullRect = Rect(0, 0, width, height)

    // Only made when a layer actually has a mask (a full-size bitmap is not free).
    private var maskTmp: Bitmap? = null
    private var maskCanvas: Canvas? = null

    /** [content] with [mask] applied, or [content] itself when there is no mask. */
    private fun masked(content: Bitmap, mask: Bitmap?, clip: Rect): Bitmap {
        if (mask == null) return content
        val tmp = maskTmp ?: Bitmap.createBitmap(fullRect.width(), fullRect.height(), Bitmap.Config.ARGB_8888, true, space)
            .also { maskTmp = it; maskCanvas = Canvas(it) }
        val mc = maskCanvas ?: Canvas(tmp).also { maskCanvas = it }
        mc.save()
        mc.clipRect(clip)
        mc.drawColor(0, PorterDuff.Mode.CLEAR)
        mc.drawBitmap(content, 0f, 0f, null)
        mc.drawBitmap(mask, 0f, 0f, dstInPaint)
        mc.restore()
        return tmp
    }
    private val layerPaint = Paint()
    private val dstInPaint = Paint().apply { blendMode = BlendMode.DST_IN }

    private var opacityOf: (Layer) -> Float = { it.opacity }

    private fun paintFor(layer: Layer): Paint = layerPaint.apply {
        alpha = (opacityOf(layer).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        blendMode = layer.blendMode.native
    }

    /**
     * @param contentOf returns the pixels to show for a layer. Normally the layer's
     * bitmap; for the active layer it may include a stroke or transform preview.
     * @param maskOf returns the mask to apply to a layer, or null for none.
     */
    fun render(
        layers: List<Layer>,
        dirty: Rect?,
        visible: (Layer) -> Boolean = { it.visible },
        opacity: (Layer) -> Float = { it.opacity },
        maskOf: (Layer) -> Bitmap? = { if (it.maskEnabled) it.mask else null },
        contentOf: (Layer) -> Bitmap,
    ) {
        opacityOf = opacity
        val clip = Rect(dirty ?: fullRect)
        if (!clip.intersect(fullRect)) return

        outCanvas.save()
        outCanvas.clipRect(clip)
        outCanvas.drawColor(0, PorterDuff.Mode.CLEAR)

        var i = 0
        while (i < layers.size) {
            val base = layers[i]
            var j = i + 1
            while (j < layers.size && layers[j].clipping) j++

            if (visible(base)) {
                val baseContent = masked(contentOf(base), maskOf(base), clip)
                val hasVisibleClips = (i + 1 until j).any { visible(layers[it]) }
                if (!hasVisibleClips) {
                    outCanvas.drawBitmap(baseContent, 0f, 0f, paintFor(base))
                } else {
                    groupCanvas.save()
                    groupCanvas.clipRect(clip)
                    groupCanvas.drawColor(0, PorterDuff.Mode.CLEAR)
                    groupCanvas.drawBitmap(baseContent, 0f, 0f, null)
                    for (k in i + 1 until j) {
                        val clipped = layers[k]
                        if (!visible(clipped)) continue
                        clipCanvas.save()
                        clipCanvas.clipRect(clip)
                        clipCanvas.drawColor(0, PorterDuff.Mode.CLEAR)
                        clipCanvas.drawBitmap(contentOf(clipped), 0f, 0f, null)
                        maskOf(clipped)?.let { clipCanvas.drawBitmap(it, 0f, 0f, dstInPaint) }
                        clipCanvas.drawBitmap(baseContent, 0f, 0f, dstInPaint)
                        clipCanvas.restore()
                        groupCanvas.drawBitmap(clipTmp, 0f, 0f, paintFor(clipped))
                    }
                    groupCanvas.restore()
                    outCanvas.drawBitmap(group, 0f, 0f, paintFor(base))
                }
            }
            i = j
        }
        outCanvas.restore()
    }
}
