package app.plume.draw.ui.editor

import android.graphics.PointF
import kotlin.math.hypot

/*
 * Grid and perspective guides. Vanishing points live in document coordinates and
 * may sit outside the canvas. While "edit guides" is on, dragging a point moves it.
 */

internal fun EditorController.perspectivePointsForRuler(): List<PointF> = when (perspective) {
    PerspectiveMode.OFF -> emptyList()
    PerspectiveMode.ONE_POINT -> listOf(vp1)
    PerspectiveMode.TWO_POINT -> listOf(vp1, vp2)
}

internal fun EditorController.startGuideDrag(x: Float, y: Float, handleRadius: Float): Boolean {
    val r = handleRadius * 1.5f
    guideDrag = when {
        hypot(x - vp1.x, y - vp1.y) <= r -> 1
        perspective == PerspectiveMode.TWO_POINT && hypot(x - vp2.x, y - vp2.y) <= r -> 2
        else -> 0
    }
    return guideDrag != 0
}

internal fun EditorController.dragGuide(x: Float, y: Float) {
    when (guideDrag) {
        1 -> vp1 = PointF(x, y)
        2 -> vp2 = PointF(x, y)
    }
    onInvalidate?.invoke()
}
