package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.random.Random

enum class BrushCategory(val label: String) {
    SKETCH("Sketch"), INK("Ink"), PAINT("Paint"), AIRBRUSH("Airbrush"), TEXTURE("Texture"), PIXEL("Pixel")
}

enum class BrushTip { ROUND, GRAIN, SQUARE }

/**
 * A brush preset. Sizes are in document pixels.
 * - [opacity] caps how dark one stroke can get.
 * - [flow] is the alpha of each dab inside a stroke (builds up within the cap).
 * - [spacing] is the dab distance as a fraction of the current dab size.
 */
data class Brush(
    val id: String,
    val name: String,
    val category: BrushCategory,
    val size: Float,
    val opacity: Float = 1f,
    val flow: Float = 1f,
    val hardness: Float = 1f,
    val spacing: Float = 0.08f,
    val tip: BrushTip = BrushTip.ROUND,
    val pressureSize: Boolean = true,
    val pressureOpacity: Boolean = false,
    val minSizeRatio: Float = 0.15f,
    val stabilizer: Int = 0,
    val antialias: Boolean = true,
    val scatter: Float = 0f,
) {
    companion object {
        const val MIN_SIZE = 1f
        const val MAX_SIZE = 500f
    }
}

object BrushLibrary {
    val defaults: List<Brush> = listOf(
        Brush("pencil", "Pencil", BrushCategory.SKETCH, size = 6f, flow = 0.75f, hardness = 0.8f,
            tip = BrushTip.GRAIN, pressureOpacity = true, minSizeRatio = 0.5f),
        Brush("soft-pencil", "Soft pencil", BrushCategory.SKETCH, size = 14f, flow = 0.45f, hardness = 0.5f,
            tip = BrushTip.GRAIN, pressureOpacity = true, minSizeRatio = 0.4f),
        Brush("dip-pen", "Dip pen", BrushCategory.INK, size = 8f, minSizeRatio = 0.08f, stabilizer = 3),
        Brush("fine-liner", "Fine liner", BrushCategory.INK, size = 4f, pressureSize = false, stabilizer = 2),
        Brush("brush-pen", "Brush pen", BrushCategory.INK, size = 18f, minSizeRatio = 0.05f, hardness = 0.95f, stabilizer = 4),
        Brush("marker", "Marker", BrushCategory.PAINT, size = 22f, opacity = 0.8f, hardness = 0.9f, pressureSize = false),
        Brush("hard-round", "Hard round", BrushCategory.PAINT, size = 30f, minSizeRatio = 0.3f),
        Brush("soft-round", "Soft round", BrushCategory.PAINT, size = 40f, hardness = 0.35f, minSizeRatio = 0.3f),
        Brush("wash", "Wash", BrushCategory.PAINT, size = 48f, opacity = 0.7f, flow = 0.25f, hardness = 0.4f,
            pressureOpacity = true, pressureSize = false),
        Brush("airbrush", "Airbrush", BrushCategory.AIRBRUSH, size = 90f, flow = 0.12f, hardness = 0f,
            pressureSize = false, pressureOpacity = true, spacing = 0.05f),
        Brush("chalk", "Chalk", BrushCategory.TEXTURE, size = 26f, flow = 0.8f, hardness = 0.7f,
            tip = BrushTip.GRAIN, scatter = 0.08f, minSizeRatio = 0.5f),
        Brush("charcoal", "Charcoal", BrushCategory.TEXTURE, size = 18f, flow = 0.55f, hardness = 0.55f,
            tip = BrushTip.GRAIN, pressureOpacity = true, minSizeRatio = 0.6f),
        Brush("flat", "Flat square", BrushCategory.TEXTURE, size = 14f, tip = BrushTip.SQUARE, minSizeRatio = 0.4f),
        Brush("pixel", "Pixel", BrushCategory.PIXEL, size = 1f, tip = BrushTip.SQUARE, antialias = false,
            pressureSize = false, spacing = 0.5f),
    )
}

/** Caches white alpha stamps per tip and hardness. Color is applied at draw time. */
object StampCache {
    private const val STAMP = 256
    private val cache = HashMap<String, Bitmap>()

    fun stampFor(brush: Brush): Bitmap {
        val hard = (brush.hardness * 20).toInt() / 20f
        val key = "${brush.tip}-$hard"
        return cache.getOrPut(key) { build(brush.tip, hard) }
    }

    private fun build(tip: BrushTip, hardness: Float): Bitmap {
        val bmp = Bitmap.createBitmap(STAMP, STAMP, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = STAMP / 2f
        when (tip) {
            BrushTip.SQUARE -> c.drawColor(Color.WHITE)
            BrushTip.ROUND -> drawRound(c, r, hardness)
            BrushTip.GRAIN -> {
                drawRound(c, r, hardness)
                val px = IntArray(STAMP * STAMP)
                bmp.getPixels(px, 0, STAMP, 0, 0, STAMP, STAMP)
                val rnd = Random(42)
                for (i in px.indices) {
                    val a = Color.alpha(px[i])
                    if (a == 0) continue
                    val noise = 0.25f + 0.75f * rnd.nextFloat()
                    px[i] = Color.argb((a * noise).toInt(), 255, 255, 255)
                }
                bmp.setPixels(px, 0, STAMP, 0, 0, STAMP, STAMP)
            }
        }
        return bmp
    }

    private fun drawRound(c: Canvas, r: Float, hardness: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (hardness >= 0.99f) {
            p.color = Color.WHITE
            c.drawCircle(r, r, r - 1f, p)
        } else {
            val inner = hardness.coerceIn(0f, 0.98f)
            p.shader = RadialGradient(
                r, r, r - 1f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.argb(0, 255, 255, 255)),
                floatArrayOf(0f, inner, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawCircle(r, r, r, p)
        }
    }
}
