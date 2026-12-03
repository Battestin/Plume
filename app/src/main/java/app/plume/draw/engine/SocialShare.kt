package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import app.plume.draw.R
import kotlin.math.max
import kotlin.math.min

/** Shapes that social apps show best. Sizes are the common 1080-wide formats. */
enum class ShareFraming(val labelRes: Int, val w: Int, val h: Int) {
    ORIGINAL(R.string.framing_original, 0, 0),
    SQUARE(R.string.framing_square, 1080, 1080),
    PORTRAIT(R.string.framing_portrait, 1080, 1350),
    STORY(R.string.framing_story, 1080, 1920),
}

enum class ShareBackground(val labelRes: Int) {
    WHITE(R.string.bg_white), BLACK(R.string.bg_black), BLURRED(R.string.bg_blurred)
}

object SocialShare {
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /**
     * Fits the whole artwork (never cropped) inside the chosen frame, with a margin.
     * The blurred background is the artwork itself, enlarged and softened behind it.
     */
    fun frame(art: Bitmap, framing: ShareFraming, background: ShareBackground): Bitmap {
        if (framing == ShareFraming.ORIGINAL) return art.copy(Bitmap.Config.ARGB_8888, false)
        val out = Bitmap.createBitmap(framing.w, framing.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        when (background) {
            ShareBackground.WHITE -> c.drawColor(Color.WHITE)
            ShareBackground.BLACK -> c.drawColor(Color.BLACK)
            ShareBackground.BLURRED -> {
                c.drawColor(Color.WHITE)
                val cover = max(framing.w / art.width.toFloat(), framing.h / art.height.toFloat())
                val small = Bitmap.createScaledBitmap(art, max(1, art.width / 24), max(1, art.height / 24), true)
                val cw = art.width * cover
                val ch = art.height * cover
                c.drawBitmap(small, null, RectF((framing.w - cw) / 2f, (framing.h - ch) / 2f, (framing.w + cw) / 2f, (framing.h + ch) / 2f), filter)
                small.recycle()
                c.drawColor(Color.argb(60, 0, 0, 0))
            }
        }
        val margin = 0.06f
        val fit = min(framing.w * (1 - 2 * margin) / art.width, framing.h * (1 - 2 * margin) / art.height)
        val w = art.width * fit
        val h = art.height * fit
        val dst = RectF((framing.w - w) / 2f, (framing.h - h) / 2f, (framing.w + w) / 2f, (framing.h + h) / 2f)
        if (background == ShareBackground.BLURRED) {
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
            c.drawRect(RectF(dst.left + 6f, dst.top + 10f, dst.right + 6f, dst.bottom + 10f), shadow)
        }
        c.drawBitmap(art, null, dst, filter)
        return out
    }
}
