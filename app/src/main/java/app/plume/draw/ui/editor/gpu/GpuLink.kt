package app.plume.draw.ui.editor.gpu

import android.graphics.Bitmap
import android.graphics.Rect
import app.plume.draw.engine.Document
import app.plume.draw.engine.Layer

/**
 * The main thread's side of GPU compositing for one open artwork.
 *
 * It remembers which pixels the GPU already has for every layer and mask, and on each render
 * sends only what changed: Android bumps a bitmap's generation id on every pixel edit, so an
 * unchanged layer costs nothing, and a changed one sends just the rectangle being redrawn.
 * Live previews (a stroke in progress, a transform being dragged) are sent as they are drawn and
 * replaced by the real pixels once they end.
 */
class GpuLink(
    private val renderer: GlArtRenderer,
    private val requestFrame: () -> Unit,
    /** The most texture memory (bytes) this artwork may use before going back to the CPU. */
    private val budgetBytes: Long,
) {
    private class Sync {
        var bitmap: Bitmap? = null
        var gen = 0
        val preview = Rect()
        var mask: Bitmap? = null
        var maskGen = 0
        val maskPreview = Rect()
    }

    private val sync = HashMap<Long, Sync>()
    private var size = 0L
    private var started = false

    /** True once the GPU cannot be used for this artwork; the CPU path takes over. */
    var failed = false
        private set

    /** Forget what the GPU has; the next [submit] sends everything again. */
    fun forget() {
        sync.clear()
        started = false
    }

    /**
     * Sends the changes inside [rect] and composites it. [contentOf] and [maskOf] give what to
     * show for a layer right now (the editor's live previews included). Returns false when the
     * GPU can no longer be used.
     */
    fun submit(doc: Document, rect: Rect, contentOf: (Layer) -> Bitmap, maskOf: (Layer) -> Bitmap?): Boolean {
        if (failed || renderer.failed) { failed = true; return false }
        val pixels = doc.width.toLong() * doc.height * 4
        // Layers, masks, and the four working textures (the art one with mipmaps, about 4/3).
        val needed = pixels * (doc.layers.size + doc.layers.count { it.mask != null } + 5)
        if (needed > budgetBytes) { failed = true; return false }

        if (!started) {
            renderer.post(GlArtRenderer.Op.Reset(doc.width, doc.height))
            sync.clear()
            started = true
        }
        val full = Rect(0, 0, doc.width, doc.height)
        val r = Rect(rect)
        if (!r.intersect(full)) return true

        val stack = ArrayList<GlArtRenderer.LayerState>(doc.layers.size)
        val present = HashSet<Long>()
        for (l in doc.layers) {
            present += l.id
            val s = sync.getOrPut(l.id) { Sync() }

            // ---- color
            if (s.bitmap !== l.bitmap) {
                s.bitmap = l.bitmap
                s.gen = l.bitmap.generationId
                s.preview.setEmpty()
                send(l.id, false, l.bitmap, full)
            }
            val content = contentOf(l)
            if (content !== l.bitmap) {
                send(l.id, false, content, r)
                s.preview.union(r)
            } else {
                if (s.gen != l.bitmap.generationId) {
                    s.gen = l.bitmap.generationId
                    send(l.id, false, l.bitmap, r)
                }
                if (!s.preview.isEmpty) {
                    send(l.id, false, l.bitmap, s.preview)
                    s.preview.setEmpty()
                }
            }

            // ---- mask
            val mask = l.mask
            val shownMask = maskOf(l)
            if (mask == null) {
                if (s.mask != null) {
                    renderer.post(GlArtRenderer.Op.Delete(l.id, maskOnly = true))
                    s.mask = null
                    s.maskPreview.setEmpty()
                }
            } else {
                if (s.mask !== mask) {
                    s.mask = mask
                    s.maskGen = mask.generationId
                    s.maskPreview.setEmpty()
                    send(l.id, true, mask, full)
                }
                if (shownMask != null && shownMask !== mask) {
                    send(l.id, true, shownMask, r)
                    s.maskPreview.union(r)
                } else {
                    if (s.maskGen != mask.generationId) {
                        s.maskGen = mask.generationId
                        send(l.id, true, mask, r)
                    }
                    if (!s.maskPreview.isEmpty) {
                        send(l.id, true, mask, s.maskPreview)
                        s.maskPreview.setEmpty()
                    }
                }
            }

            val op = doc.effectiveOpacity(l).coerceIn(0f, 1f)
            stack += GlArtRenderer.LayerState(
                id = l.id,
                visible = doc.shown(l),
                // The CPU path rounds opacity to a byte; so does this.
                opacity = ((op * 255f + 0.5f).toInt()) / 255f,
                mode = l.blendMode.ordinal,
                clipping = l.clipping,
                hasMask = shownMask != null,
            )
        }
        val gone = sync.keys.filter { it !in present }
        for (id in gone) {
            sync.remove(id)
            renderer.post(GlArtRenderer.Op.Delete(id, maskOnly = false))
        }
        renderer.post(GlArtRenderer.Op.Composite(r, stack))
        requestFrame()
        return true
    }

    /** Copies [area] of [src] (in bands, so a whole layer never needs a second full copy at once) and queues it. */
    private fun send(id: Long, mask: Boolean, src: Bitmap, area: Rect) {
        val a = Rect(area)
        if (!a.intersect(0, 0, src.width, src.height)) return
        val band = 256
        var y = a.top
        while (y < a.bottom) {
            val h = minOf(band, a.bottom - y)
            var part = Bitmap.createBitmap(src, a.left, y, a.width(), h)
            // An immutable source asked for whole can come back as itself; the renderer recycles what it gets.
            if (part === src || part.config != Bitmap.Config.ARGB_8888) {
                val copy = part.copy(Bitmap.Config.ARGB_8888, false)
                if (part !== src) part.recycle()
                part = copy
            }
            renderer.post(GlArtRenderer.Op.Upload(id, mask, a.left, y, part))
            y += h
        }
    }
}
