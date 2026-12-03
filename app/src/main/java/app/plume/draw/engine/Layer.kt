package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Rect
import app.plume.draw.R

/** Layer blend modes, mapped to Android's native blend modes (API 29+). */
enum class LayerBlendMode(val labelRes: Int, val native: BlendMode) {
    NORMAL(R.string.blend_normal, BlendMode.SRC_OVER),
    MULTIPLY(R.string.blend_multiply, BlendMode.MULTIPLY),
    SCREEN(R.string.blend_screen, BlendMode.SCREEN),
    OVERLAY(R.string.blend_overlay, BlendMode.OVERLAY),
    DARKEN(R.string.blend_darken, BlendMode.DARKEN),
    LIGHTEN(R.string.blend_lighten, BlendMode.LIGHTEN),
    COLOR_DODGE(R.string.blend_color_dodge, BlendMode.COLOR_DODGE),
    COLOR_BURN(R.string.blend_color_burn, BlendMode.COLOR_BURN),
    HARD_LIGHT(R.string.blend_hard_light, BlendMode.HARD_LIGHT),
    SOFT_LIGHT(R.string.blend_soft_light, BlendMode.SOFT_LIGHT),
    ADD(R.string.blend_add, BlendMode.PLUS),
    DIFFERENCE(R.string.blend_difference, BlendMode.DIFFERENCE),
    EXCLUSION(R.string.blend_exclusion, BlendMode.EXCLUSION),
    HUE(R.string.blend_hue, BlendMode.HUE),
    SATURATION(R.string.blend_saturation, BlendMode.SATURATION),
    COLOR(R.string.blend_color, BlendMode.COLOR),
    LUMINOSITY(R.string.blend_luminosity, BlendMode.LUMINOSITY),
}

/** Layer properties that can be changed and undone as one unit. */
data class LayerProps(
    val name: String,
    val visible: Boolean,
    val opacity: Float,
    val blendMode: LayerBlendMode,
    val locked: Boolean,
    val alphaLocked: Boolean,
    val clipping: Boolean,
)

class Layer(
    val id: Long,
    var name: String,
    var bitmap: Bitmap,
) {
    var visible: Boolean = true
    var opacity: Float = 1f
    var blendMode: LayerBlendMode = LayerBlendMode.NORMAL
    /** Locked layers reject every pixel edit. */
    var locked: Boolean = false
    /** Alpha-locked layers keep their transparency: paint only lands on existing pixels. */
    var alphaLocked: Boolean = false
    /** Clipping layers only show where the nearest non-clipping layer below has pixels. */
    var clipping: Boolean = false

    /** Bumped on every pixel change so thumbnails know when to refresh. */
    var contentVersion: Int = 0

    /** Folder this layer belongs to, or 0 for none. */
    var folderId: Long = 0L

    /**
     * Optional mask: the layer shows only where the mask is opaque. Editing the mask never
     * changes the layer's own pixels, so hidden parts can always be brought back.
     */
    var mask: Bitmap? = null
    var maskEnabled: Boolean = true

    /**
     * Brush strokes still editable as whole strokes (for the stroke eraser), drawn on top
     * of [base]. Any other pixel change "bakes" them into plain pixels.
     */
    val strokes = mutableListOf<StrokeRecord>()
    var base: Bitmap? = null

    fun bakeStrokes() {
        strokes.clear()
        base?.recycle()
        base = null
    }

    val strokeBytes: Long get() = strokes.sumOf { it.pixels.byteCount.toLong() } + (base?.byteCount ?: 0)

    var props: LayerProps
        get() = LayerProps(name, visible, opacity, blendMode, locked, alphaLocked, clipping)
        set(value) {
            name = value.name
            visible = value.visible
            opacity = value.opacity
            blendMode = value.blendMode
            locked = value.locked
            alphaLocked = value.alphaLocked
            clipping = value.clipping
        }

    fun copy(newId: Long, newName: String = name): Layer {
        val l = Layer(newId, newName, bitmap.copy(Bitmap.Config.ARGB_8888, true))
        l.props = props.copy(name = newName)
        l.mask = mask?.copy(Bitmap.Config.ARGB_8888, true)
        l.maskEnabled = maskEnabled
        return l
    }
}

/**
 * One committed brush stroke, kept as its exact pixels so it can be removed whole
 * and the layer rebuilt from [Layer.base] plus the strokes that remain.
 */
class StrokeRecord(
    val id: Long,
    val bounds: Rect,
    val pixels: Bitmap,
    val alpha: Int,
    val alphaLocked: Boolean,
)

/** A folder groups layers; hiding it hides them, its opacity multiplies theirs. */
data class Folder(
    val id: Long,
    val name: String,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val collapsed: Boolean = false,
)
