package app.plume.draw.ui.editor

import app.plume.draw.R
import kotlin.math.roundToInt

// ======================= Copying from a reference =======================

/** Turns the light table on or off (it needs a reference picture). */
fun EditorController.setTrace(on: Boolean) {
    if (on && reference == null) { toast(R.string.msg_need_reference); return }
    traceOn = on
    showHud(if (on) HudKind.ON else HudKind.OFF, if (on) R.string.hud_light_table_on else R.string.hud_light_table_off)
    onInvalidate?.invoke()
}

/** Turns the copy grid on or off. */
fun EditorController.setCopyGrid(on: Boolean) {
    copyGridOn = on
    showHud(if (on) HudKind.ON else HudKind.OFF, if (on) R.string.hud_copy_grid_on else R.string.hud_copy_grid_off)
    onInvalidate?.invoke()
}

/** Sets the number of rows so the grid's squares come out square for the current columns. */
fun EditorController.squareCopyGridCells() {
    val g = copyGridOnCanvas()
    if (g.width() <= 0f) return
    copyGridRows = (copyGridCols * g.height() / g.width()).roundToInt().coerceIn(1, 24)
    onInvalidate?.invoke()
}
