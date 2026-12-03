package app.plume.draw.ui.editor

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import app.plume.draw.R
import app.plume.draw.engine.GroupEntry
import app.plume.draw.engine.MaskEntry
import app.plume.draw.engine.MaskPixelEntry
import app.plume.draw.engine.PixelEntry

// ======================= Layer masks =======================
// A mask hides parts of a layer without erasing them. On the mask, the brush hides and the
// eraser brings back. Every change is one undo step.

/**
 * Adds a mask to the active layer and starts editing it. With a selection, the mask shows
 * only the selected area; otherwise the whole layer stays visible.
 */
fun EditorController.addMask() {
    val layer = editableLayer() ?: return
    if (layer.mask != null) { editingMask = true; return }
    val m = doc.createBlankBitmap()
    val sel = selection
    if (sel != null) {
        Canvas(m).drawBitmap(sel.mask, 0f, 0f, Paint().apply { color = Color.WHITE })
    } else {
        m.eraseColor(Color.WHITE)
    }
    layer.mask = m
    layer.maskEnabled = true
    layer.contentVersion++
    push(MaskEntry(layer.id, null, m, layer.maskEnabled, true))
    editingMask = true
    showHud(HudKind.ON, if (sel != null) R.string.hud_mask_from_selection else R.string.hud_mask_added)
    render(null)
}

/** Switches between painting on the mask and painting on the layer. */
fun EditorController.setMaskEditing(on: Boolean) {
    val layer = doc.activeLayer ?: return
    if (on && layer.mask == null) return
    if (on && !layer.maskEnabled) {
        // Editing an unused mask would show nothing: turn it on first.
        val m = layer.mask
        layer.maskEnabled = true
        push(MaskEntry(layer.id, m, m, false, true))
        render(null)
    }
    editingMask = on
    showHud(if (on) HudKind.ON else HudKind.OFF, if (on) R.string.hud_editing_mask else R.string.hud_editing_layer)
}

/** Turns the mask's effect on or off without removing it. */
fun EditorController.setMaskEnabled(on: Boolean) {
    val layer = doc.activeLayer ?: return
    val m = layer.mask ?: return
    if (layer.maskEnabled == on) return
    layer.maskEnabled = on
    push(MaskEntry(layer.id, m, m, !on, on))
    if (!on) editingMask = false
    showHud(if (on) HudKind.ON else HudKind.OFF, if (on) R.string.hud_mask_on else R.string.hud_mask_off)
    render(null)
}

/** Swaps what the mask shows and hides. */
fun EditorController.invertMask() {
    val layer = editableLayer() ?: return
    val m = layer.mask ?: return
    val before = m.copy(Bitmap.Config.ARGB_8888, false)
    val inverted = doc.createBlankBitmap()
    inverted.eraseColor(Color.WHITE)
    Canvas(inverted).drawBitmap(m, 0f, 0f, Paint().apply { blendMode = BlendMode.DST_OUT })
    Canvas(m).drawBitmap(inverted, 0f, 0f, copyPaint)
    inverted.recycle()
    layer.contentVersion++
    push(MaskPixelEntry(layer.id, Rect(fullRect), before, m.copy(Bitmap.Config.ARGB_8888, false)))
    showHud(HudKind.DONE, R.string.hud_mask_inverted)
    render(null)
}

/** Makes the mask permanent: hidden parts are erased from the layer and the mask goes away. */
fun EditorController.applyMask() {
    val layer = editableLayer() ?: return
    val m = layer.mask ?: return
    val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
    if (layer.maskEnabled) Canvas(layer.bitmap).drawBitmap(m, 0f, 0f, dstInPaint)
    val after = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
    layer.mask = null
    layer.contentVersion++
    editingMask = false
    push(GroupEntry(listOf(PixelEntry(layer.id, Rect(fullRect), before, after), MaskEntry(layer.id, m, null, layer.maskEnabled, true))))
    showHud(HudKind.DONE, R.string.hud_mask_applied)
    render(null)
}

/** Removes the mask; everything it hid shows again. */
fun EditorController.deleteMask() {
    val layer = editableLayer() ?: return
    val m = layer.mask ?: return
    layer.mask = null
    layer.contentVersion++
    editingMask = false
    push(MaskEntry(layer.id, m, null, layer.maskEnabled, true))
    showHud(HudKind.DONE, R.string.hud_mask_deleted)
    render(null)
}
