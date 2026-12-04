package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStream

/**
 * Writes an artwork as a layered Photoshop file (.psd, version 1, 8-bit RGB), which Photoshop,
 * Krita, GIMP, Affinity, Procreate and Clip Studio can open.
 *
 * Kept: every layer with its pixels, name (full Unicode), visibility, opacity, blend mode,
 * clipping, alpha lock and lock, layer masks (also when turned off), and folders with their
 * name, visibility and opacity. A flattened image is stored too, for viewers that do not read
 * layers. Wide-color (Display P3) artworks are converted to sRGB, the space every reader expects.
 *
 * Channel data is compressed with PackBits (RLE), like Photoshop does. The pixel data is first
 * written to a temporary file, so even a 4096 px artwork with many layers never needs its whole
 * file in memory.
 */
object PsdWriter {

    /** Photoshop's four-letter key for each blend mode. */
    private fun blendKey(m: LayerBlendMode): String = when (m) {
        LayerBlendMode.NORMAL -> "norm"
        LayerBlendMode.MULTIPLY -> "mul "
        LayerBlendMode.SCREEN -> "scrn"
        LayerBlendMode.OVERLAY -> "over"
        LayerBlendMode.DARKEN -> "dark"
        LayerBlendMode.LIGHTEN -> "lite"
        LayerBlendMode.COLOR_DODGE -> "div "
        LayerBlendMode.COLOR_BURN -> "idiv"
        LayerBlendMode.HARD_LIGHT -> "hLit"
        LayerBlendMode.SOFT_LIGHT -> "sLit"
        LayerBlendMode.ADD -> "lddg"
        LayerBlendMode.DIFFERENCE -> "diff"
        LayerBlendMode.EXCLUSION -> "smud"
        LayerBlendMode.HUE -> "hue "
        LayerBlendMode.SATURATION -> "sat "
        LayerBlendMode.COLOR -> "colr"
        LayerBlendMode.LUMINOSITY -> "lum "
    }

    /** One entry of the PSD layer list, bottom first. Folders become a pair of entries. */
    private sealed interface Entry {
        class Pixels(val layer: Layer) : Entry
        class GroupEnd : Entry
        class GroupStart(val folder: Folder) : Entry
    }

    /** Channel sizes of one written entry: id and byte length (compression flag included). */
    private class Channels(val bounds: IntArray, val ids: List<Int>, val lengths: List<Long>, val maskBounds: IntArray?)

    /**
     * Writes [doc] with the flattened [composite] to [out]. [tempDir] holds a scratch file
     * while writing; it is removed afterwards.
     */
    fun write(doc: Document, composite: Bitmap, out: OutputStream, tempDir: File) {
        val w = doc.width
        val h = doc.height
        require(w in 1..30000 && h in 1..30000)
        val entries = entries(doc)

        tempDir.mkdirs()
        val pixelFile = File.createTempFile("psd", ".bin", tempDir)
        try {
            // 1) The pixel data of every entry, compressed, into the scratch file.
            val channels = ArrayList<Channels>(entries.size)
            DataOutputStream(BufferedOutputStream(pixelFile.outputStream(), 1 shl 16)).use { data ->
                for (e in entries) {
                    channels += when (e) {
                        is Entry.Pixels -> writeLayerChannels(doc, e.layer, data)
                        else -> writeEmptyChannels(data)
                    }
                }
            }

            // 2) The layer records, which need the sizes from step 1.
            val records = ByteArrayOutputStream()
            DataOutputStream(records).use { r ->
                for ((i, e) in entries.withIndex()) writeRecord(r, doc, e, channels[i])
            }

            val d = DataOutputStream(BufferedOutputStream(out, 1 shl 16))
            // Header.
            d.writeBytes("8BPS")
            d.writeShort(1)
            d.write(ByteArray(6))
            d.writeShort(3) // R, G, B for the flattened image; layers carry their own transparency
            d.writeInt(h)
            d.writeInt(w)
            d.writeShort(8)
            d.writeShort(3) // RGB
            // Color mode data and image resources: none.
            d.writeInt(0)
            d.writeInt(0)

            // Layer and mask information.
            var layerInfoLength = 2L + records.size() + pixelFile.length()
            val pad = (layerInfoLength % 2).toInt()
            layerInfoLength += pad
            d.writeInt((4L + layerInfoLength + 4L).toInt())
            d.writeInt(layerInfoLength.toInt())
            d.writeShort(entries.size)
            records.writeTo(d)
            pixelFile.inputStream().use { it.copyTo(d, 1 shl 16) }
            if (pad == 1) d.writeByte(0)
            d.writeInt(0) // global layer mask info: none

            // The flattened image, over white (readers without layers show this).
            writeComposite(d, doc, composite)
            d.flush()
        } finally {
            pixelFile.delete()
        }
    }

    /** Layers bottom first; each run of layers in a folder is wrapped in a group. */
    private fun entries(doc: Document): List<Entry> {
        val list = ArrayList<Entry>()
        var open: Folder? = null
        for (l in doc.layers) {
            val f = doc.folderById(l.folderId)
            if (f?.id != open?.id) {
                open?.let { list += Entry.GroupStart(it) }
                if (f != null) list += Entry.GroupEnd()
                open = f
            }
            list += Entry.Pixels(l)
        }
        open?.let { list += Entry.GroupStart(it) }
        return list
    }

    /** The layer's pixels in sRGB (a converted copy for wide-color artworks). */
    private fun srgb(doc: Document, b: Bitmap): Bitmap {
        if (!doc.wideColor) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888, true, ColorSpace.get(ColorSpace.Named.SRGB))
        Canvas(out).drawBitmap(b, 0f, 0f, null)
        return out
    }

    /** The smallest rectangle holding every pixel that is not fully transparent, or null. */
    private fun opaqueBounds(b: Bitmap): IntArray? {
        val w = b.width
        val row = IntArray(w)
        var top = -1; var bottom = -1; var left = w; var right = -1
        for (y in 0 until b.height) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            var first = -1; var last = -1
            for (x in 0 until w) if (row[x] ushr 24 != 0) { if (first < 0) first = x; last = x }
            if (first >= 0) {
                if (top < 0) top = y
                bottom = y
                if (first < left) left = first
                if (last > right) right = last
            }
        }
        return if (top < 0) null else intArrayOf(top, left, bottom + 1, right + 1)
    }

    private fun writeLayerChannels(doc: Document, layer: Layer, data: DataOutputStream): Channels {
        val bmp = srgb(doc, layer.bitmap)
        try {
            val bounds = opaqueBounds(bmp)
            val ids = ArrayList<Int>()
            val lengths = ArrayList<Long>()
            if (bounds == null) {
                for (id in intArrayOf(-1, 0, 1, 2)) { ids += id; lengths += 2L; data.writeShort(0) }
            } else {
                val (top, left, bottom, right) = bounds.toList()
                // Alpha, red, green, blue: Photoshop's order and ids.
                for ((id, shift) in listOf(-1 to 24, 0 to 16, 1 to 8, 2 to 0)) {
                    ids += id
                    lengths += writeChannel(data, bmp, left, top, right - left, bottom - top, shift)
                }
            }
            // The mask covers the whole canvas; its gray is the mask's opacity.
            var maskBounds: IntArray? = null
            layer.mask?.let { m ->
                ids += -2
                lengths += writeChannel(data, m, 0, 0, m.width, m.height, 24)
                maskBounds = intArrayOf(0, 0, m.height, m.width)
            }
            return Channels(bounds ?: intArrayOf(0, 0, 0, 0), ids, lengths, maskBounds)
        } finally {
            if (bmp !== layer.bitmap) bmp.recycle()
        }
    }

    /** A folder marker has no pixels: four empty, uncompressed channels. */
    private fun writeEmptyChannels(data: DataOutputStream): Channels {
        repeat(4) { data.writeShort(0) }
        return Channels(intArrayOf(0, 0, 0, 0), listOf(-1, 0, 1, 2), listOf(2L, 2L, 2L, 2L), null)
    }

    /**
     * One channel of the area (left, top, w, h): the RLE flag, the byte count of every row,
     * then the packed rows. Returns the number of bytes written.
     */
    private fun writeChannel(data: DataOutputStream, b: Bitmap, left: Int, top: Int, w: Int, h: Int, shift: Int): Long {
        val row = IntArray(w)
        val plain = ByteArray(w)
        val packed = ByteArrayOutputStream(w + w / 64 + 16)
        val counts = IntArray(h)
        for (y in 0 until h) {
            b.getPixels(row, 0, w, left, top + y, w, 1)
            for (x in 0 until w) plain[x] = (row[x] ushr shift).toByte()
            val before = packed.size()
            packBits(plain, w, packed)
            counts[y] = packed.size() - before
        }
        data.writeShort(1)
        for (c in counts) data.writeShort(c)
        packed.writeTo(data)
        return 2L + 2L * h + packed.size()
    }

    /** PackBits: runs of 2–128 equal bytes and stretches of 1–128 literal bytes. */
    private fun packBits(src: ByteArray, n: Int, out: ByteArrayOutputStream) {
        var i = 0
        while (i < n) {
            var run = 1
            while (i + run < n && run < 128 && src[i + run] == src[i]) run++
            if (run >= 2) {
                out.write(1 - run)
                out.write(src[i].toInt())
                i += run
            } else {
                var lit = 1
                while (i + lit < n && lit < 128) {
                    if (i + lit + 1 < n && src[i + lit] == src[i + lit + 1]) break
                    lit++
                }
                out.write(lit - 1)
                out.write(src, i, lit)
                i += lit
            }
        }
    }

    private fun writeRecord(r: DataOutputStream, doc: Document, e: Entry, ch: Channels) {
        val (top, left, bottom, right) = ch.bounds.toList()
        r.writeInt(top); r.writeInt(left); r.writeInt(bottom); r.writeInt(right)
        r.writeShort(ch.ids.size)
        for (i in ch.ids.indices) { r.writeShort(ch.ids[i]); r.writeInt(ch.lengths[i].toInt()) }
        r.writeBytes("8BIM")

        val name: String
        val extra = ByteArrayOutputStream()
        val x = DataOutputStream(extra)
        when (e) {
            is Entry.Pixels -> {
                val l = e.layer
                name = l.name
                r.writeBytes(blendKey(l.blendMode))
                r.writeByte((l.opacity.coerceIn(0f, 1f) * 255f).toInt())
                r.writeByte(if (l.clipping) 1 else 0)
                var flags = 0x08
                if (l.alphaLocked) flags = flags or 0x01
                if (!l.visible) flags = flags or 0x02
                r.writeByte(flags)
                r.writeByte(0)
                // Layer mask data.
                val mb = ch.maskBounds
                if (mb != null) {
                    x.writeInt(20)
                    mb.forEach { x.writeInt(it) }
                    x.writeByte(0) // outside the mask: hidden
                    x.writeByte(if (l.maskEnabled) 0 else 0x02)
                    x.writeShort(0)
                } else {
                    x.writeInt(0)
                }
                x.writeInt(0) // blending ranges
                writePascalName(x, name)
                writeUnicodeName(x, name)
                if (l.locked || l.alphaLocked) {
                    x.writeBytes("8BIMlspf")
                    x.writeInt(4)
                    x.writeInt(if (l.locked) 0x80000000.toInt() else 0x01)
                }
            }
            is Entry.GroupStart -> {
                val f = e.folder
                name = f.name
                r.writeBytes("pass")
                r.writeByte((f.opacity.coerceIn(0f, 1f) * 255f).toInt())
                r.writeByte(0)
                r.writeByte(if (f.visible) 0x08 else 0x0A)
                r.writeByte(0)
                x.writeInt(0); x.writeInt(0)
                writePascalName(x, name)
                writeUnicodeName(x, name)
                x.writeBytes("8BIMlsct")
                x.writeInt(12)
                x.writeInt(if (f.collapsed) 2 else 1)
                x.writeBytes("8BIMpass")
            }
            is Entry.GroupEnd -> {
                name = "</Layer group>"
                r.writeBytes("norm")
                r.writeByte(255)
                r.writeByte(0)
                r.writeByte(0x0A) // hidden marker
                r.writeByte(0)
                x.writeInt(0); x.writeInt(0)
                writePascalName(x, name)
                writeUnicodeName(x, name)
                x.writeBytes("8BIMlsct")
                x.writeInt(4)
                x.writeInt(3)
            }
        }
        x.flush()
        r.writeInt(extra.size())
        extra.writeTo(r)
    }

    /** The name as a Pascal string (ASCII, up to 31 characters), padded to a multiple of 4. */
    private fun writePascalName(x: DataOutputStream, name: String) {
        val ascii = name.map { if (it.code in 32..126) it.code.toByte() else '?'.code.toByte() }.take(31).toByteArray()
        x.writeByte(ascii.size)
        x.write(ascii)
        val used = 1 + ascii.size
        repeat((4 - used % 4) % 4) { x.writeByte(0) }
    }

    /** The full name in Unicode ('luni'), which every modern reader prefers. */
    private fun writeUnicodeName(x: DataOutputStream, name: String) {
        val chars = name.take(255)
        var len = 4 + chars.length * 2
        val pad = (4 - len % 4) % 4
        len += pad
        x.writeBytes("8BIMluni")
        x.writeInt(len)
        x.writeInt(chars.length)
        chars.forEach { x.writeChar(it.code) }
        repeat(pad) { x.writeByte(0) }
    }

    /** The flattened image: R, G and B over white, RLE compressed. */
    private fun writeComposite(d: DataOutputStream, doc: Document, composite: Bitmap) {
        val w = composite.width
        val h = composite.height
        val flat = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888, false, ColorSpace.get(ColorSpace.Named.SRGB))
        try {
            Canvas(flat).apply {
                drawColor(android.graphics.Color.WHITE)
                drawBitmap(composite, 0f, 0f, null)
            }
            val row = IntArray(w)
            val plain = ByteArray(w)
            val packed = ByteArrayOutputStream()
            val counts = IntArray(h * 3)
            for ((c, shift) in intArrayOf(16, 8, 0).withIndex()) {
                for (y in 0 until h) {
                    flat.getPixels(row, 0, w, 0, y, w, 1)
                    for (x in 0 until w) plain[x] = (row[x] ushr shift).toByte()
                    val before = packed.size()
                    packBits(plain, w, packed)
                    counts[c * h + y] = packed.size() - before
                }
            }
            d.writeShort(1)
            for (n in counts) d.writeShort(n)
            packed.writeTo(d)
        } finally {
            flat.recycle()
        }
    }
}
