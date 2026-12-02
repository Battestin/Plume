package app.plume.draw.engine

import android.graphics.Bitmap
import android.graphics.BlendMode

/** Layer blend modes, mapped to Android's native blend modes (API 29+). */
enum class LayerBlendMode(val label: String, val native: BlendMode) {
    NORMAL("Normal", BlendMode.SRC_OVER),
    MULTIPLY("Multiply", BlendMode.MULTIPLY),
    SCREEN("Screen", BlendMode.SCREEN),
    OVERLAY("Overlay", BlendMode.OVERLAY),
    DARKEN("Darken", BlendMode.DARKEN),
    LIGHTEN("Lighten", BlendMode.LIGHTEN),
    COLOR_DODGE("Color dodge", BlendMode.COLOR_DODGE),
    COLOR_BURN("Color burn", BlendMode.COLOR_BURN),
    HARD_LIGHT("Hard light", BlendMode.HARD_LIGHT),
    SOFT_LIGHT("Soft light", BlendMode.SOFT_LIGHT),
    ADD("Add", BlendMode.PLUS),
    DIFFERENCE("Difference", BlendMode.DIFFERENCE),
    EXCLUSION("Exclusion", BlendMode.EXCLUSION),
    HUE("Hue", BlendMode.HUE),
    SATURATION("Saturation", BlendMode.SATURATION),
    COLOR("Color", BlendMode.COLOR),
    LUMINOSITY("Luminosity", BlendMode.LUMINOSITY),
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
        return l
    }
}
