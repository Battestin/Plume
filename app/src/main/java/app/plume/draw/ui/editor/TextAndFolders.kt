package app.plume.draw.ui.editor

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import app.plume.draw.R
import app.plume.draw.engine.Folder
import app.plume.draw.engine.StructureEntry
import app.plume.draw.engine.structure

// ======================= Text tool =======================

enum class TextFont(val labelRes: Int, val family: String) {
    SANS(R.string.font_sans, "sans-serif"),
    SERIF(R.string.font_serif, "serif"),
    MONO(R.string.font_mono, "monospace"),
    HAND(R.string.font_hand, "cursive"),
}

/**
 * Draws the text on a new layer at the tapped point, then switches to Transform so it
 * can be moved, scaled or rotated right away.
 */
fun EditorController.addText(text: String, font: TextFont, sizePx: Float, bold: Boolean, italic: Boolean) {
    val at = textRequest ?: return
    textRequest = null
    if (text.isBlank()) return
    val style = when {
        bold && italic -> Typeface.BOLD_ITALIC
        bold -> Typeface.BOLD
        italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(font.family, style)
        textSize = sizePx
        color = primaryColor
    }
    val layer = doc.createLayer(text.lineSequence().first().take(24))
    val c = Canvas(layer.bitmap)
    var y = at.y - paint.ascent()
    for (line in text.lines()) {
        c.drawText(line, at.x, y, paint)
        y += paint.fontSpacing
    }
    layer.contentVersion++
    insertLayerAboveActive(layer)
    rememberColor(primaryColor)
    showHud(HudKind.DONE, R.string.hud_text_added)
    selectTool(Tool.TRANSFORM)
}

// ======================= Folders =======================

internal fun EditorController.structural(change: () -> Unit) {
    val before = doc.structure()
    change()
    val after = doc.structure()
    if (before != after) push(StructureEntry(before, after))
    render(null)
}

/** Puts the active layer in a new folder. */
fun EditorController.newFolderFromActive(name: String) {
    val layer = doc.activeLayer ?: return
    structural {
        val f = Folder(doc.newId(), name)
        doc.folders.add(f)
        layer.folderId = f.id
    }
    showHud(HudKind.DONE, R.string.hud_folder_created)
}

/** Moves the active layer into [folderId] (0 = out of any folder), next to the folder's top layer. */
fun EditorController.moveActiveToFolder(folderId: Long) {
    val layer = doc.activeLayer ?: return
    structural {
        val oldIndex = doc.layers.indexOf(layer)
        doc.layers.remove(layer)
        layer.folderId = folderId
        val top = if (folderId != 0L) doc.layers.indexOfLast { it.folderId == folderId } else -1
        // Joining a folder: sit on top of it. Leaving one: stay where it was.
        doc.layers.add(if (top >= 0) top + 1 else oldIndex.coerceIn(0, doc.layers.size), layer)
    }
    showHud(HudKind.DONE, if (folderId == 0L) R.string.hud_left_folder else R.string.hud_moved_to_folder)
}

fun EditorController.updateFolder(f: Folder, withHistory: Boolean = true) {
    val i = doc.folders.indexOfFirst { it.id == f.id }
    if (i < 0) return
    if (withHistory) structural { doc.folders[i] = f } else {
        doc.folders[i] = f
        layersChangedPublic()
        render(null)
    }
}

/** Removes the folder; its layers stay, outside any folder. */
fun EditorController.ungroupFolder(f: Folder) {
    structural {
        doc.layers.filter { it.folderId == f.id }.forEach { it.folderId = 0L }
        doc.folders.removeAll { it.id == f.id }
    }
    showHud(HudKind.DONE, R.string.hud_folder_ungrouped)
}

internal fun EditorController.layersChangedPublic() = layersChanged()
