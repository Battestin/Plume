package app.plume.draw.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Palette(val id: String, val name: String, val colors: List<Int>)

/** User color palettes, shared by all artworks. Saved to palettes.json. */
object PaletteStore {
    const val BUILT_IN_ID = "basics"
    val builtIn = Palette(
        BUILT_IN_ID, "",
        listOf(
            0xFF000000, 0xFF2C2F36, 0xFF7A7F8A, 0xFFFFFFFF, 0xFFE53935, 0xFFF4511E, 0xFFFFB300, 0xFFFDD835,
            0xFF7CB342, 0xFF2E7D32, 0xFF00ACC1, 0xFF1E88E5, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60, 0xFF6D4C41,
        ).map { it.toInt() },
    )
    val palettes: SnapshotStateList<Palette> = mutableStateListOf()
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "palettes.json")
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val cs = o.getJSONArray("colors")
                palettes.add(Palette(o.getString("id"), o.getString("name"), (0 until cs.length()).map { cs.getInt(it) }))
            }
        }
    }

    fun all(): List<Palette> = listOf(builtIn) + palettes

    fun create(name: String, colors: List<Int> = emptyList()): Palette {
        val p = Palette(UUID.randomUUID().toString().take(8), name, colors)
        palettes.add(p)
        save()
        return p
    }

    fun update(p: Palette) {
        val i = palettes.indexOfFirst { it.id == p.id }
        if (i >= 0) { palettes[i] = p; save() }
    }

    fun delete(id: String) { palettes.removeAll { it.id == id }; save() }

    private fun save() {
        val arr = JSONArray()
        palettes.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("name", p.name); put("colors", JSONArray(p.colors))
            })
        }
        runCatching { file?.writeText(arr.toString()) }
    }

    /**
     * Picks [count] representative colors from an image (median cut on a small copy),
     * sorted from dark to light.
     */
    fun extract(bitmap: Bitmap, count: Int = 8): List<Int> {
        val small = Bitmap.createScaledBitmap(bitmap, 64, (64f * bitmap.height / bitmap.width).toInt().coerceAtLeast(1), true)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        small.recycle()
        var boxes = listOf(px.filter { Color.alpha(it) > 200 })
        if (boxes[0].isEmpty()) return emptyList()
        while (boxes.size < count) {
            val big = boxes.maxByOrNull { it.size } ?: break
            if (big.size < 2) break
            fun range(sel: (Int) -> Int) = big.maxOf(sel) - big.minOf(sel)
            val rr = range(Color::red); val gr = range(Color::green); val br = range(Color::blue)
            val key: (Int) -> Int = when {
                rr >= gr && rr >= br -> Color::red
                gr >= br -> Color::green
                else -> Color::blue
            }
            val sorted = big.sortedBy(key)
            val half = sorted.size / 2
            boxes = boxes - listOf(big) + listOf(sorted.subList(0, half), sorted.subList(half, sorted.size))
        }
        return boxes.filter { it.isNotEmpty() }.map { box ->
            Color.rgb(box.sumOf { Color.red(it) } / box.size, box.sumOf { Color.green(it) } / box.size, box.sumOf { Color.blue(it) } / box.size)
        }.sortedBy { Color.red(it) * 299 + Color.green(it) * 587 + Color.blue(it) * 114 }
    }
}
