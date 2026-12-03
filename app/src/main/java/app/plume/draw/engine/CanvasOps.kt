package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect

/**
 * Whole-canvas changes that alter the canvas size. Each returns a new document with
 * every layer transformed; layer settings and folders are kept.
 */
object CanvasOps {
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    private fun rebuild(src: Document, w: Int, h: Int, draw: (Canvas, Bitmap) -> Unit): Document {
        val out = Document(w, h, src.wideColor)
        out.recordTimelapse = src.recordTimelapse
        for (l in src.layers) {
            out.reserveId(l.id)
            val bmp = out.createBlankBitmap()
            draw(Canvas(bmp), l.bitmap)
            val nl = Layer(l.id, l.name, bmp)
            nl.props = l.props
            nl.folderId = l.folderId
            out.layers.add(nl)
        }
        out.folders.addAll(src.folders)
        src.folders.forEach { out.reserveId(it.id) }
        out.activeLayerId = src.activeLayerId
        return out
    }

    fun rotate90(src: Document, clockwise: Boolean): Document =
        rebuild(src, src.height, src.width) { c, b ->
            val m = Matrix()
            if (clockwise) { m.postRotate(90f); m.postTranslate(src.height.toFloat(), 0f) }
            else { m.postRotate(-90f); m.postTranslate(0f, src.width.toFloat()) }
            c.drawBitmap(b, m, null)
        }

    /** Scales the image to the new size. */
    fun resize(src: Document, w: Int, h: Int): Document =
        rebuild(src, w, h) { c, b -> c.drawBitmap(b, null, Rect(0, 0, w, h), filter) }

    /** Keeps only [r] (for example, the selection's bounds). */
    fun crop(src: Document, r: Rect): Document =
        rebuild(src, r.width(), r.height()) { c, b -> c.drawBitmap(b, -r.left.toFloat(), -r.top.toFloat(), null) }

    /** Changes the canvas size without scaling; the image stays centered. */
    fun canvasSize(src: Document, w: Int, h: Int): Document =
        rebuild(src, w, h) { c, b -> c.drawBitmap(b, (w - src.width) / 2f, (h - src.height) / 2f, null) }

    /** Mirror of one layer, used for the undoable "flip canvas". */
    fun flipped(b: Bitmap, horizontal: Boolean): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888, true, b.colorSpace ?: android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
        val m = Matrix()
        if (horizontal) { m.postScale(-1f, 1f); m.postTranslate(b.width.toFloat(), 0f) }
        else { m.postScale(1f, -1f); m.postTranslate(0f, b.height.toFloat()) }
        Canvas(out).drawBitmap(b, m, null)
        return out
    }
}
