package app.plume.draw.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import app.plume.draw.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

/** Units for typing a canvas size. [perInch] converts to inches (pixels use the DPI directly). */
enum class SizeUnit(val labelRes: Int, val perInch: Float) {
    PX(R.string.unit_px, 0f), MM(R.string.unit_mm, 25.4f), CM(R.string.unit_cm, 2.54f), IN(R.string.unit_in, 1f);

    fun toPx(value: Float, dpi: Int): Int = if (this == PX) value.roundToInt() else (value / perInch * dpi).roundToInt()
    fun fromPx(px: Int, dpi: Int): Float = if (this == PX) px.toFloat() else px / dpi.toFloat() * perInch
}

enum class PaperType(val labelRes: Int) {
    WHITE(R.string.paper_white), TRANSPARENT(R.string.paper_transparent), COLOR(R.string.paper_color),
    KRAFT(R.string.paper_kraft), WATERCOLOR(R.string.paper_watercolor),
}

/** Printed-paper guides, kept on their own locked layer so they can be hidden before export. */
enum class PaperLines(val labelRes: Int) {
    NONE(R.string.off), LINED(R.string.lines_lined), GRID(R.string.lines_grid), DOTS(R.string.lines_dots)
}

enum class StartLayers(val labelRes: Int) {
    ONE(R.string.start_one), SKETCH_INK_COLOR(R.string.start_sketch_ink_color), CUSTOM(R.string.start_custom)
}

/** Everything chosen when creating a canvas. */
data class CanvasSpec(
    val name: String,
    val width: Int,
    val height: Int,
    val unit: SizeUnit = SizeUnit.PX,
    val dpi: Int = 300,
    val paper: PaperType = PaperType.WHITE,
    val paperColor: Int = Color.WHITE,
    val lines: PaperLines = PaperLines.NONE,
    val wideColor: Boolean = false,
    val startLayers: StartLayers = StartLayers.ONE,
    val customLayerCount: Int = 3,
    val timelapse: Boolean = true,
)

/** Translated names for the layers a new canvas starts with. */
data class StartNames(
    val paper: String,
    val lines: String,
    val photo: String,
    val layerN: (Int) -> String,
    val sketch: String,
    val ink: String,
    val color: String,
)

object CanvasFactory {
    const val MAX_SIDE = ProjectIO.MAX_SIDE

    /** [photo], when given, goes on its own layer above the paper, centered and fitted. */
    fun build(spec: CanvasSpec, names: StartNames, photo: Bitmap? = null): Document {
        val doc = Document(spec.width.coerceIn(16, MAX_SIDE), spec.height.coerceIn(16, MAX_SIDE), spec.wideColor)
        doc.recordTimelapse = spec.timelapse

        val paper = doc.createLayer(names.paper)
        paintPaper(Canvas(paper.bitmap), doc.width, doc.height, spec)
        doc.layers.add(paper)

        if (spec.lines != PaperLines.NONE) {
            val lines = doc.createLayer(names.lines)
            drawLines(Canvas(lines.bitmap), doc.width, doc.height, spec)
            lines.locked = true
            doc.layers.add(lines)
        }

        if (photo != null) {
            val layer = doc.createLayer(names.photo)
            val scale = minOf(doc.width / photo.width.toFloat(), doc.height / photo.height.toFloat())
            val w = photo.width * scale
            val h = photo.height * scale
            val left = (doc.width - w) / 2f
            val top = (doc.height - h) / 2f
            Canvas(layer.bitmap).drawBitmap(
                photo, null, android.graphics.RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG),
            )
            doc.layers.add(layer)
        }

        when (spec.startLayers) {
            StartLayers.ONE -> doc.layers.add(doc.createLayer(names.layerN(1)))
            StartLayers.SKETCH_INK_COLOR -> {
                doc.layers.add(doc.createLayer(names.color))
                doc.layers.add(doc.createLayer(names.ink))
                // The sketch sits on top, a little see-through, ready to trace over.
                doc.layers.add(doc.createLayer(names.sketch).apply { opacity = 0.6f })
            }
            StartLayers.CUSTOM -> for (i in 1..spec.customLayerCount.coerceIn(1, 8)) doc.layers.add(doc.createLayer(names.layerN(i)))
        }
        doc.activeLayerId = doc.layers.last().id
        return doc
    }

    private fun paintPaper(c: Canvas, w: Int, h: Int, spec: CanvasSpec) {
        when (spec.paper) {
            PaperType.WHITE -> c.drawColor(Color.WHITE)
            PaperType.TRANSPARENT -> Unit
            PaperType.COLOR -> c.drawColor(spec.paperColor or 0xFF000000.toInt())
            PaperType.KRAFT -> {
                c.drawColor(Color.rgb(201, 165, 124))
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = tile(kraftTile()) })
            }
            PaperType.WATERCOLOR -> {
                c.drawColor(Color.rgb(248, 244, 235))
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = tile(coldPressTile()) })
            }
        }
    }

    private fun tile(b: Bitmap) = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

    /** Kraft paper: short darker and lighter fibers. */
    private fun kraftTile(): Bitmap {
        val s = 256
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = Random(11)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
        repeat(900) {
            val x = r.nextFloat() * s
            val y = r.nextFloat() * s
            val len = 2f + r.nextFloat() * 7f
            val dark = r.nextBoolean()
            p.color = if (dark) Color.argb(28 + r.nextInt(30), 90, 60, 30) else Color.argb(22 + r.nextInt(26), 255, 236, 205)
            c.drawLine(x, y, x + len * (r.nextFloat() - 0.5f), y + len * (r.nextFloat() - 0.5f), p)
        }
        return b
    }

    /** Cold-press watercolor paper: soft, uneven bumps. */
    private fun coldPressTile(): Bitmap {
        val small = 48
        val r = Random(5)
        val px = IntArray(small * small) {
            val v = r.nextInt(0, 34)
            if (r.nextBoolean()) Color.argb(v, 120, 110, 95) else Color.argb(v, 255, 255, 255)
        }
        val tiny = Bitmap.createBitmap(px, small, small, Bitmap.Config.ARGB_8888)
        val out = Bitmap.createScaledBitmap(tiny, 256, 256, true)
        tiny.recycle()
        return out
    }

    private fun drawLines(c: Canvas, w: Int, h: Int, spec: CanvasSpec) {
        val mm = spec.dpi / 25.4f
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 110, 150, 200)
            strokeWidth = (mm * 0.2f).coerceAtLeast(1f)
        }
        when (spec.lines) {
            PaperLines.NONE -> Unit
            PaperLines.LINED -> {
                val step = (mm * 8f).coerceAtLeast(12f)
                var y = step * 1.5f
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, ink); y += step }
                val margin = Paint(ink).apply { color = Color.argb(110, 220, 110, 110) }
                val x = (mm * 25f).coerceAtMost(w * 0.15f)
                c.drawLine(x, 0f, x, h.toFloat(), margin)
            }
            PaperLines.GRID -> {
                val step = (mm * 5f).coerceAtLeast(10f)
                var x = step
                while (x < w) { c.drawLine(x, 0f, x, h.toFloat(), ink); x += step }
                var y = step
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, ink); y += step }
            }
            PaperLines.DOTS -> {
                val step = (mm * 5f).coerceAtLeast(10f)
                val r = (mm * 0.3f).coerceAtLeast(1.2f)
                ink.color = Color.argb(140, 110, 120, 140)
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) { c.drawCircle(x, y, r, ink); x += step }
                    y += step
                }
            }
        }
    }
}

data class CanvasPreset(val id: String, val spec: CanvasSpec)

/** The user's own canvas presets. Saved to canvas_presets.json. */
object CanvasPresetStore {
    val presets: SnapshotStateList<CanvasPreset> = mutableStateListOf()
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "canvas_presets.json")
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                presets.add(CanvasPreset(o.getString("id"), fromJson(o)))
            }
        }
    }

    fun add(spec: CanvasSpec) {
        presets.add(CanvasPreset(UUID.randomUUID().toString().take(8), spec))
        save()
    }

    fun delete(id: String) {
        presets.removeAll { it.id == id }
        save()
    }

    private fun save() {
        val arr = JSONArray()
        presets.forEach { p -> arr.put(toJson(p.spec).put("id", p.id)) }
        runCatching { file?.writeText(arr.toString()) }
    }

    private fun toJson(s: CanvasSpec) = JSONObject().apply {
        put("name", s.name); put("width", s.width); put("height", s.height)
        put("unit", s.unit.name); put("dpi", s.dpi); put("paper", s.paper.name); put("paperColor", s.paperColor)
        put("lines", s.lines.name); put("wideColor", s.wideColor); put("startLayers", s.startLayers.name)
        put("customLayerCount", s.customLayerCount); put("timelapse", s.timelapse)
    }

    private fun fromJson(o: JSONObject) = CanvasSpec(
        name = o.optString("name"),
        width = o.optInt("width", 2048).coerceIn(16, ProjectIO.MAX_SIDE),
        height = o.optInt("height", 2048).coerceIn(16, ProjectIO.MAX_SIDE),
        unit = runCatching { SizeUnit.valueOf(o.optString("unit")) }.getOrDefault(SizeUnit.PX),
        dpi = o.optInt("dpi", 300).coerceIn(72, 1200),
        paper = runCatching { PaperType.valueOf(o.optString("paper")) }.getOrDefault(PaperType.WHITE),
        paperColor = o.optInt("paperColor", Color.WHITE),
        lines = runCatching { PaperLines.valueOf(o.optString("lines")) }.getOrDefault(PaperLines.NONE),
        wideColor = o.optBoolean("wideColor", false),
        startLayers = runCatching { StartLayers.valueOf(o.optString("startLayers")) }.getOrDefault(StartLayers.ONE),
        customLayerCount = o.optInt("customLayerCount", 3).coerceIn(1, 8),
        timelapse = o.optBoolean("timelapse", true),
    )
}
