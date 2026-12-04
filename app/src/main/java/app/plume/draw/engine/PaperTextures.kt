package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Color
import app.plume.draw.R
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Paper surface. The pictures are made by the app (no image files), and repeat seamlessly. */
enum class PaperTexture(val labelRes: Int) {
    NONE(R.string.texture_none),
    FINE(R.string.texture_fine),
    COLD_PRESS(R.string.texture_cold_press),
    CANVAS(R.string.texture_canvas),
    KRAFT(R.string.texture_kraft),
}

/**
 * Grayscale tiles (white = no change) to multiply over the paper color:
 * fine grain, cold-press watercolor cotton, woven canvas, and kraft fibers.
 */
object PaperTextures {
    const val SIZE = 512
    private val cache = HashMap<PaperTexture, Bitmap>()

    @Synchronized
    fun tile(t: PaperTexture): Bitmap? {
        if (t == PaperTexture.NONE) return null
        cache[t]?.let { if (!it.isRecycled) return it }
        val v = when (t) {
            PaperTexture.FINE -> fine()
            PaperTexture.COLD_PRESS -> coldPress()
            PaperTexture.CANVAS -> canvas()
            PaperTexture.KRAFT -> kraft()
            PaperTexture.NONE -> return null
        }
        val px = IntArray(SIZE * SIZE) { i ->
            val g = (v[i].coerceIn(0f, 1f) * 255f).toInt()
            Color.rgb(g, g, g)
        }
        return Bitmap.createBitmap(px, SIZE, SIZE, Bitmap.Config.ARGB_8888).also { cache[t] = it }
    }

    // ---- tileable value noise ----

    private fun noise(seed: Int, cells: Int): FloatArray {
        val r = Random(seed)
        val g = FloatArray(cells * cells) { r.nextFloat() }
        val out = FloatArray(SIZE * SIZE)
        for (y in 0 until SIZE) {
            val fy = y.toFloat() * cells / SIZE
            val y0 = floor(fy).toInt()
            var ty = fy - y0
            ty = ty * ty * (3 - 2 * ty)
            val ya = y0 % cells
            val yb = (y0 + 1) % cells
            for (x in 0 until SIZE) {
                val fx = x.toFloat() * cells / SIZE
                val x0 = floor(fx).toInt()
                var tx = fx - x0
                tx = tx * tx * (3 - 2 * tx)
                val xa = x0 % cells
                val xb = (x0 + 1) % cells
                val a = g[ya * cells + xa] * (1 - tx) + g[ya * cells + xb] * tx
                val b = g[yb * cells + xa] * (1 - tx) + g[yb * cells + xb] * tx
                out[y * SIZE + x] = a * (1 - ty) + b * ty
            }
        }
        return out
    }

    private fun fbm(seed: Int, base: Int, octaves: Int, gain: Float = 0.5f): FloatArray {
        val out = FloatArray(SIZE * SIZE)
        var amp = 1f
        var total = 0f
        for (o in 0 until octaves) {
            val n = noise(seed + o * 31, base shl o)
            for (i in out.indices) out[i] += n[i] * amp
            total += amp
            amp *= gain
        }
        for (i in out.indices) out[i] /= total
        return out
    }

    /** Light from the top-left: a surface rising toward it is brighter. */
    private fun shade(h: FloatArray, k: Float): FloatArray = FloatArray(SIZE * SIZE) { i ->
        val x = i % SIZE
        val y = i / SIZE
        val up = h[((y - 1 + SIZE) % SIZE) * SIZE + (x - 1 + SIZE) % SIZE]
        val down = h[((y + 1) % SIZE) * SIZE + (x + 1) % SIZE]
        1f + k * (up - down)
    }

    private fun fine(): FloatArray {
        val n = fbm(1, 64, 3)
        return FloatArray(n.size) { 0.965f + (n[it] - 0.5f) * 0.06f }
    }

    private fun coldPress(): FloatArray {
        val h = fbm(2, 24, 4)
        val h2 = fbm(9, 48, 2)
        val s = shade(h, 0.9f)
        val v = FloatArray(h.size) { s[it] * 0.965f + (h2[it] - 0.5f) * 0.05f }
        val r = Random(5)
        repeat(14) { v[r.nextInt(SIZE) * SIZE + r.nextInt(SIZE)] *= 0.6f } // cotton specks
        return v
    }

    private fun canvas(): FloatArray {
        val period = SIZE / 80f
        val jitter = fbm(3, 16, 2)
        val seg = noise(4, 64)
        val h = FloatArray(SIZE * SIZE) { i ->
            val y = i / SIZE
            val weft = 0.5f + 0.5f * sin(2 * PI.toFloat() * (y / period + jitter[i] * 0.8f))
            weft * (0.4f + 0.6f * seg[i])
        }
        val s = shade(h, 0.16f)
        return FloatArray(h.size) { s[it] * 0.975f + (h[it] - 0.5f) * 0.035f }
    }

    private fun kraft(): FloatArray {
        val n = fbm(6, 32, 4, 0.6f)
        val sp = noise(7, 256)
        return FloatArray(n.size) { 0.97f + (n[it] - 0.5f) * 0.10f - (if (sp[it] > 0.93f) 0.08f else 0f) }
    }
}
