package app.plume.draw.ui.editor

import app.plume.draw.R
import app.plume.draw.engine.ActiveLayerEntry
import app.plume.draw.engine.Folder
import app.plume.draw.engine.GroupEntry
import app.plume.draw.engine.HistoryEntry
import app.plume.draw.engine.LayerPropsEntry
import app.plume.draw.engine.LayerRemoveEntry

// ======================= Several layers at once =======================

/**
 * Deletes the chosen layers in one step (one undo brings them all back). At least one
 * layer always stays, so the canvas is never left without a layer to draw on.
 */
fun EditorController.deleteLayers(ids: Set<Long>) {
    val doomed = doc.layers.filter { it.id in ids }
    if (doomed.isEmpty()) return
    if (doomed.size >= doc.layers.size) { toast(R.string.msg_need_one_layer); return }
    if (floating?.layerId?.let { it in ids } == true) cancelTransform()
    val activeBefore = doc.activeLayerId
    // The new active layer: the nearest kept layer below the old active one, else the lowest kept layer.
    val activeIndex = doc.activeIndex
    val keep = doc.layers.filter { it.id !in ids }
    val activeAfter = if (activeBefore !in ids) activeBefore
    else doc.layers.take(activeIndex.coerceAtLeast(0)).lastOrNull { it.id !in ids }?.id ?: keep.first().id
    val entries = mutableListOf<HistoryEntry>(ActiveLayerEntry(activeBefore, activeAfter))
    // Top first, recording each index at the moment it is removed; undo puts them back in reverse.
    for (layer in doomed.asReversed()) {
        val index = doc.layers.indexOf(layer)
        doc.layers.removeAt(index)
        entries.add(LayerRemoveEntry(layer, index, activeAfter))
    }
    doc.activeLayerId = activeAfter
    push(GroupEntry(entries))
    showHud(HudKind.DONE, R.string.hud_layers_deleted, doomed.size)
    render(null)
}

/** Shows or hides the chosen layers in one step. */
fun EditorController.setLayersVisible(ids: Set<Long>, visible: Boolean) {
    val entries = doc.layers.filter { it.id in ids && it.visible != visible }.map { l ->
        val before = l.props
        val after = before.copy(visible = visible)
        l.props = after
        LayerPropsEntry(l.id, before, after)
    }
    if (entries.isEmpty()) return
    push(GroupEntry(entries))
    showHud(if (visible) HudKind.ON else HudKind.OFF, if (visible) R.string.hud_layers_shown else R.string.hud_layers_hidden, entries.size)
    render(null)
}

/**
 * Moves the chosen layers into a folder (0 = out of any folder), keeping their order.
 * Joining a folder puts them on top of it; leaving one keeps them where they are.
 */
fun EditorController.moveLayersToFolder(ids: Set<Long>, folderId: Long) {
    val chosen = doc.layers.filter { it.id in ids }
    if (chosen.isEmpty()) return
    structural {
        if (folderId == 0L) {
            chosen.forEach { it.folderId = 0L }
        } else {
            doc.layers.removeAll { it.id in ids }
            chosen.forEach { it.folderId = folderId }
            val top = doc.layers.indexOfLast { it.folderId == folderId }
            doc.layers.addAll(if (top >= 0) top + 1 else doc.layers.size, chosen)
        }
    }
    showHud(HudKind.DONE, if (folderId == 0L) R.string.hud_left_folder else R.string.hud_moved_to_folder)
}

/** Puts the chosen layers into a new folder, where the highest of them was. */
fun EditorController.newFolderFromLayers(ids: Set<Long>, name: String) {
    val chosen = doc.layers.filter { it.id in ids }
    if (chosen.isEmpty()) return
    structural {
        val f = Folder(doc.newId(), name)
        doc.folders.add(f)
        val at = doc.layers.indexOf(chosen.last()) - (chosen.size - 1)
        doc.layers.removeAll { it.id in ids }
        chosen.forEach { it.folderId = f.id }
        doc.layers.addAll(at.coerceIn(0, doc.layers.size), chosen)
    }
    showHud(HudKind.DONE, R.string.hud_folder_created)
}

/**
 * Moves a layer (dragged in the list) to sit just above or below another one, joining
 * that layer's folder. One undo step.
 */
fun EditorController.moveLayerNextTo(id: Long, anchorId: Long, above: Boolean) {
    if (id == anchorId) return
    val anchor = doc.layerById(anchorId) ?: return
    val layer = doc.layerById(id) ?: return
    structural {
        doc.layers.remove(layer)
        val at = doc.layers.indexOf(anchor)
        doc.layers.add(if (above) at + 1 else at, layer)
        layer.folderId = anchor.folderId
    }
    showHud(HudKind.DONE, R.string.hud_layer_moved)
}

/** Puts a dragged layer at the top of a folder. */
fun EditorController.moveLayerIntoFolder(id: Long, folderId: Long) {
    val layer = doc.layerById(id) ?: return
    structural {
        doc.layers.remove(layer)
        val top = doc.layers.indexOfLast { it.folderId == folderId }
        doc.layers.add(if (top >= 0) top + 1 else doc.layers.size, layer)
        layer.folderId = folderId
    }
    showHud(HudKind.DONE, R.string.hud_moved_to_folder)
}
