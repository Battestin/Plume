package app.plume.draw.engine

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The brush library shared by every artwork. Built-in brushes can be edited and
 * reset; user brushes can be created, duplicated, edited and deleted.
 * Saved to brushes.json in app storage after every change.
 */
object BrushStore {
    val brushes: SnapshotStateList<Brush> = mutableStateListOf<Brush>().apply { addAll(BrushLibrary.defaults) }
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "brushes.json")
        load()
    }

    fun byId(id: String): Brush? = brushes.firstOrNull { it.id == id }

    fun update(b: Brush) {
        val i = brushes.indexOfFirst { it.id == b.id }
        if (i >= 0) brushes[i] = b else brushes.add(b)
        save()
    }

    /** Copies [b] under a new id, right after the original. */
    fun duplicate(b: Brush, newName: String): Brush {
        val copy = b.copy(id = "user-" + UUID.randomUUID().toString().take(8), name = newName, nameRes = 0)
        val i = brushes.indexOfFirst { it.id == b.id }
        brushes.add(if (i >= 0) i + 1 else brushes.size, copy)
        save()
        return copy
    }

    fun create(name: String): Brush {
        val b = Brush(
            id = "user-" + UUID.randomUUID().toString().take(8),
            name = name,
            nameRes = 0,
            category = BrushCategory.CUSTOM,
            size = 12f,
        )
        brushes.add(b)
        save()
        return b
    }

    /** Deletes a user brush. Built-in brushes can only be reset. */
    fun delete(id: String): Boolean {
        val b = byId(id) ?: return false
        if (b.isBuiltIn) return false
        brushes.remove(b)
        save()
        return true
    }

    fun resetBuiltIn(id: String): Brush? {
        val original = BrushLibrary.defaults.firstOrNull { it.id == id } ?: return null
        update(original)
        return original
    }

    /** Restores every built-in brush; user brushes are kept. */
    fun resetAllBuiltIns() {
        for (d in BrushLibrary.defaults) {
            val i = brushes.indexOfFirst { it.id == d.id }
            if (i >= 0) brushes[i] = d else brushes.add(d)
        }
        save()
    }

    private fun save() {
        val f = file ?: return
        val arr = JSONArray()
        for (b in brushes) {
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("name", b.name)
                put("category", b.category.name)
                put("size", b.size.toDouble())
                put("opacity", b.opacity.toDouble())
                put("flow", b.flow.toDouble())
                put("hardness", b.hardness.toDouble())
                put("spacing", b.spacing.toDouble())
                put("tip", b.tip.name)
                put("pressureSize", b.pressureSize)
                put("pressureOpacity", b.pressureOpacity)
                put("minSizeRatio", b.minSizeRatio.toDouble())
                put("stabilizer", b.stabilizer)
                put("antialias", b.antialias)
                put("scatter", b.scatter.toDouble())
            })
        }
        runCatching { f.writeText(arr.toString()) }
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        val arr = runCatching { JSONArray(f.readText()) }.getOrNull() ?: return
        val loaded = mutableListOf<Brush>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isEmpty()) continue
            val default = BrushLibrary.defaults.firstOrNull { it.id == id }
            fun num(key: String, fallback: Float) = o.optDouble(key, fallback.toDouble()).toFloat()
            val base = default ?: Brush(id, "", 0, BrushCategory.CUSTOM, 12f)
            loaded.add(
                base.copy(
                    name = o.optString("name", base.name),
                    category = runCatching { BrushCategory.valueOf(o.optString("category")) }.getOrDefault(base.category),
                    size = num("size", base.size),
                    opacity = num("opacity", base.opacity),
                    flow = num("flow", base.flow),
                    hardness = num("hardness", base.hardness),
                    spacing = num("spacing", base.spacing),
                    tip = runCatching { BrushTip.valueOf(o.optString("tip")) }.getOrDefault(base.tip),
                    pressureSize = o.optBoolean("pressureSize", base.pressureSize),
                    pressureOpacity = o.optBoolean("pressureOpacity", base.pressureOpacity),
                    minSizeRatio = num("minSizeRatio", base.minSizeRatio),
                    stabilizer = o.optInt("stabilizer", base.stabilizer),
                    antialias = o.optBoolean("antialias", base.antialias),
                    scatter = num("scatter", base.scatter),
                ),
            )
        }
        // Built-ins added in a newer version of the app appear too.
        for (d in BrushLibrary.defaults) if (loaded.none { it.id == d.id }) loaded.add(d)
        brushes.clear()
        brushes.addAll(loaded)
    }
}
