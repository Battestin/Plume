package app.plume.draw.ui.editor

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.plume.draw.R
import app.plume.draw.engine.Brush
import app.plume.draw.engine.BrushLibrary
import app.plume.draw.engine.BrushStore
import app.plume.draw.engine.Compositor
import app.plume.draw.engine.Document
import app.plume.draw.engine.FloatingTransform
import app.plume.draw.engine.MemoryBudget
import app.plume.draw.engine.TransformMode
import app.plume.draw.engine.FloodFill
import app.plume.draw.engine.GroupEntry
import app.plume.draw.engine.History
import app.plume.draw.engine.HistoryContext
import app.plume.draw.engine.HistoryEntry
import app.plume.draw.engine.InputPoint
import app.plume.draw.engine.Layer
import app.plume.draw.engine.LayerAddEntry
import app.plume.draw.engine.LayerMoveEntry
import app.plume.draw.engine.LayerProps
import app.plume.draw.engine.LayerPropsEntry
import app.plume.draw.engine.LayerRemoveEntry
import app.plume.draw.engine.MaskEntry
import app.plume.draw.engine.MaskPixelEntry
import app.plume.draw.engine.PixelEntry
import app.plume.draw.engine.RulerMode
import app.plume.draw.engine.Selection
import app.plume.draw.engine.SelectionEntry
import app.plume.draw.engine.SelectionMode
import app.plume.draw.engine.StrokeRenderer
import app.plume.draw.engine.StrokeEntry
import app.plume.draw.engine.StrokeEraseEntry
import app.plume.draw.engine.StrokeRecord
import app.plume.draw.engine.StructureEntry
import app.plume.draw.engine.structure
import app.plume.draw.engine.SymmetryMode
import app.plume.draw.engine.cropOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tools that change a layer's own pixels; they wait while the brush and eraser are editing a mask. */
internal val maskBlockedTools = setOf(Tool.FILL, Tool.GRADIENT, Tool.SMUDGE, Tool.TEXT, Tool.TRANSFORM)

/** [hintRes] is the short explanation shown while the pen hovers over the tool. */
enum class Tool(val labelRes: Int, val hintRes: Int) {
    BRUSH(R.string.tool_brush, R.string.tool_brush_hint), ERASER(R.string.tool_eraser, R.string.tool_eraser_hint),
    FILL(R.string.tool_fill, R.string.tool_fill_hint), GRADIENT(R.string.tool_gradient, R.string.tool_gradient_hint),
    EYEDROPPER(R.string.tool_eyedropper, R.string.tool_eyedropper_hint), LASSO(R.string.tool_lasso, R.string.tool_lasso_hint),
    WAND(R.string.tool_wand, R.string.tool_wand_hint), TRANSFORM(R.string.tool_transform, R.string.tool_transform_hint),
    SMUDGE(R.string.tool_smudge, R.string.tool_smudge_hint), TEXT(R.string.tool_text, R.string.tool_text_hint),
}

enum class Panel { NONE, LAYERS, BRUSHES, BRUSH_EDITOR, COLOR, ASSIST, SETTINGS, ADJUST, CANVAS }

/** Pixel eraser removes what it passes over; stroke eraser removes whole strokes it touches. */
enum class EraserMode(val labelRes: Int, val hintRes: Int) {
    PIXEL(R.string.eraser_pixel, R.string.eraser_pixel_hint), STROKE(R.string.eraser_stroke, R.string.eraser_stroke_hint)
}

enum class SmudgeMode(val labelRes: Int) { SMUDGE(R.string.smudge_mode), BLUR(R.string.blur_mode) }

enum class PerspectiveMode(val labelRes: Int) {
    OFF(R.string.off), ONE_POINT(R.string.persp_one), TWO_POINT(R.string.persp_two)
}

enum class ReferenceMode { HIDDEN, FLOATING, SPLIT }

enum class GradientMode(val labelRes: Int, val hintRes: Int) {
    TO_TRANSPARENT(R.string.gradient_to_transparent, R.string.gradient_fade_hint),
    TWO_COLORS(R.string.gradient_two_colors, R.string.gradient_two_hint),
}

/** Text the UI translates when it shows it. Args may be strings, numbers or other UiTexts. */
data class UiText(val res: Int, val args: List<Any> = emptyList())

/** Kind of short status shown in the HUD pill; the UI picks an icon for each. */
enum class HudKind { INFO, ON, OFF, UNDO, REDO, DONE }

data class Hud(val text: UiText, val kind: HudKind, val id: Long)

internal enum class StrokeKind { BRUSH, ERASER, GRADIENT }
internal enum class TransformDrag { MOVE, SCALE, ROTATE, HANDLE, NONE }

/**
 * The editor's brain: owns the document, tools, history and rendering.
 * Fields read by the UI are Compose state so panels update automatically.
 * All methods run on the main thread unless noted.
 */
class EditorController(
    val doc: Document,
    val projectId: String,
    initialName: String,
    internal val scope: CoroutineScope,
) : HistoryContext {

    // ---------- UI state ----------
    var name by mutableStateOf(initialName)
    var tool by mutableStateOf(Tool.BRUSH)
        internal set
    internal var previousTool = Tool.BRUSH
    var panel by mutableStateOf(Panel.NONE)
    var focusMode by mutableStateOf(false)
    /** A message that needs reading (shown as a snackbar). */
    var message by mutableStateOf<UiText?>(null)
    /** A short, discreet status after an action (shown as a fading pill). */
    var hud by mutableStateOf<Hud?>(null)
        internal set
    internal var hudCounter = 0L
    var busy by mutableStateOf(false)
        internal set
    /** True while the size slider is dragged: the canvas previews the brush size. */
    var sizePreview by mutableStateOf(false)
    /** Brush that the brush editor is editing. */
    var editingBrushId by mutableStateOf<String?>(null)

    /** Turns string resources into text for names stored in the document (set by the UI). */
    var resolve: (Int, Array<out Any>) -> String = { _, _ -> "" }

    internal var brushId by mutableStateOf(BrushLibrary.defaults.first().id)
    internal var eraserId by mutableStateOf("soft-round")
    val brush: Brush get() = BrushStore.byId(brushId) ?: BrushLibrary.defaults.first()
    val eraser: Brush get() = BrushStore.byId(eraserId) ?: BrushLibrary.defaults.first { it.id == "soft-round" }
    var brushSize by mutableFloatStateOf(BrushLibrary.defaults.first().size)
    var brushOpacity by mutableFloatStateOf(1f)
    var eraserSize by mutableFloatStateOf(30f)
    var eraserOpacity by mutableFloatStateOf(1f)

    var primaryColor by mutableIntStateOf(0xFF2C2F36.toInt())
    var secondaryColor by mutableIntStateOf(Color.WHITE)
    val recentColors = mutableStateListOf<Int>()

    var fillTolerance by mutableIntStateOf(32)
    var fillSampleAll by mutableStateOf(false)
    var fillExpand by mutableIntStateOf(1)
    var wandTolerance by mutableIntStateOf(32)
    var wandSampleAll by mutableStateOf(false)
    var selectionMode by mutableStateOf(SelectionMode.REPLACE)
    var gradientMode by mutableStateOf(GradientMode.TO_TRANSPARENT)

    var symmetry by mutableStateOf(SymmetryMode.OFF)
    var radialCount by mutableIntStateOf(6)
    var ruler by mutableStateOf(RulerMode.OFF)
    var rulerAngle by mutableFloatStateOf(0f)
    var snapLineAngle by mutableStateOf(true)

    var eraserMode by mutableStateOf(EraserMode.PIXEL)
    var smudgeMode by mutableStateOf(SmudgeMode.SMUDGE)
    var smudgeSize by mutableFloatStateOf(40f)
    var smudgeStrength by mutableFloatStateOf(0.6f)

    // Guides
    var gridOn by mutableStateOf(false)
    var gridSize by mutableIntStateOf(100)
    var perspective by mutableStateOf(PerspectiveMode.OFF)
    var vp1 by mutableStateOf(android.graphics.PointF(doc.width * 0.5f, doc.height * 0.4f))
    var vp2 by mutableStateOf(android.graphics.PointF(doc.width * 1.1f, doc.height * 0.4f))
    /** While on, dragging on the canvas moves vanishing points instead of drawing. */
    var editGuides by mutableStateOf(false)

    // Reference image
    var reference by mutableStateOf<Bitmap?>(null)
    var referenceMode by mutableStateOf(ReferenceMode.HIDDEN)
    /** Floating reference window position and size, in screen pixels (-1 = not placed yet). */
    var refX by mutableFloatStateOf(-1f)
    var refY by mutableFloatStateOf(-1f)
    var refW by mutableFloatStateOf(-1f)
    var refH by mutableFloatStateOf(-1f)
    var refMinimized by mutableStateOf(false)
    /** Share of the screen the reference takes in split view. */
    var refSplit by mutableFloatStateOf(0.38f)

    // Light table: the reference laid over the canvas to trace it. Only shown, never saved into the art.
    var traceOn by mutableStateOf(false)
    var traceOpacity by mutableFloatStateOf(0.4f)
    /** False: the whole reference fits inside the canvas. True: it fills the canvas (edges may be cut). */
    var traceFill by mutableStateOf(false)

    // Copy grid: the same numbered grid over the canvas and the reference, to copy square by square.
    var copyGridOn by mutableStateOf(false)
    var copyGridCols by mutableIntStateOf(4)
    var copyGridRows by mutableIntStateOf(4)

    /** Bumped to ask the screen to open the reference picker (from places that cannot open it). */
    var referencePickRequest by mutableIntStateOf(0)

    /** While on, the brush and eraser paint on the active layer's mask instead of its pixels. */
    var editingMask by mutableStateOf(false)
    /** True when strokes go to a mask right now. */
    val maskTarget: Boolean get() = editingMask && doc.activeLayer?.mask != null

    /** Where the text tool was tapped; the UI shows the text dialog while it is set. */
    var textRequest by mutableStateOf<android.graphics.PointF?>(null)

    /** Color being picked by holding still on the canvas (shown as a loupe). */
    var holdPickColor by mutableStateOf<Int?>(null)

    /** Time-lapse recording for this artwork (chosen at creation, can be changed later). */
    var recordTimelapse by mutableStateOf(doc.recordTimelapse)
        internal set

    fun updateRecordTimelapse(on: Boolean) {
        recordTimelapse = on
        doc.recordTimelapse = on
        markModified()
    }

    /** Called after every change that is worth a time-lapse frame. */
    var onCommit: (() -> Unit)? = null

    var viewFlipped by mutableStateOf(false)
    var resetViewRequest by mutableIntStateOf(0)

    var layersVersion by mutableIntStateOf(0)
        internal set
    var selectionVersion by mutableIntStateOf(0)
        internal set
    var canUndo by mutableStateOf(false)
        internal set
    var canRedo by mutableStateOf(false)
        internal set
    var transformActive by mutableStateOf(false)
        internal set
    var modified = false
        internal set

    // ---------- rendering ----------
    val compositor = Compositor(doc.width, doc.height, doc.colorSpace)
    internal val history = History(MemoryBudget.historyBytes)
    internal val strokeBuffer = doc.createBlankBitmap()
    internal val strokeCanvas = Canvas(strokeBuffer)
    internal val stroke = StrokeRenderer(strokeBuffer)
    internal val scratch = doc.createBlankBitmap()
    internal val scratchCanvas = Canvas(scratch)
    internal val fullRect = Rect(0, 0, doc.width, doc.height)
    internal val renderRect = Rect()
    internal val strokeBounds = Rect()

    internal var strokeActive = false
    internal var strokeKind = StrokeKind.BRUSH
    internal var gradientStartX = 0f
    internal var gradientStartY = 0f

    /** Lasso path in document coordinates while the user is drawing it. */
    var lassoPath: Path? = null
    internal var lassoStartX = 0f
    internal var lassoStartY = 0f
        internal set

    var floating: FloatingTransform? = null
        internal set
    internal var transformDrag = TransformDrag.MOVE
    /** Corner (distort) or grid point (mesh) being dragged. */
    internal var transformHandle = -1
    /** Free, distort (perspective) or mesh (warp), shown in the tool bar. */
    var transformMode by mutableStateOf(TransformMode.FREE)
        private set
    internal var lastX = 0f
    internal var lastY = 0f

    /** Set by the canvas view; called whenever pixels or overlays change. */
    var onInvalidate: (() -> Unit)? = null

    internal val copyPaint = Paint().apply { blendMode = BlendMode.SRC }
    internal val strokePaint = Paint()
    internal val dstInPaint = Paint().apply { blendMode = BlendMode.DST_IN }
    internal val dstOutPaint = Paint().apply { blendMode = BlendMode.DST_OUT }
    internal val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    // ---------- state used by tool files (QuickShape.kt, Smudge.kt, StrokeEraser.kt, Guides.kt) ----------
    internal val strokePoints = ArrayList<InputPoint>()
    /** After a shape snap, the stroke ignores movement until the pen lifts. */
    internal var shapeLocked = false
    internal var strokeErasing = false
    internal var smudgeSession: SmudgeSession? = null
    internal var guideDrag = 0

    override var selection: Selection? = null
        set(value) {
            field = value
            selectionVersion++
        }

    // ---------- derived values for the UI ----------
    val activeLayer: Layer? get() = doc.activeLayer

    var activeSize: Float
        get() = when (tool) { Tool.ERASER -> eraserSize; Tool.SMUDGE -> smudgeSize; else -> brushSize }
        set(v) {
            val c = v.coerceIn(Brush.MIN_SIZE, Brush.MAX_SIZE)
            when (tool) { Tool.ERASER -> eraserSize = c; Tool.SMUDGE -> smudgeSize = c; else -> brushSize = c }
        }

    /** For the smudge tool the second slider is its strength. */
    var activeOpacity: Float
        get() = when (tool) { Tool.ERASER -> eraserOpacity; Tool.SMUDGE -> smudgeStrength; else -> brushOpacity }
        set(v) {
            val c = v.coerceIn(0.01f, 1f)
            when (tool) { Tool.ERASER -> eraserOpacity = c; Tool.SMUDGE -> smudgeStrength = c; else -> brushOpacity = c }
        }

    // ---------- tools and brushes ----------
    fun selectTool(t: Tool) {
        if (t == tool) return
        if (tool == Tool.TRANSFORM) applyTransform()
        if (gradientEditing) applyGradient()
        if (t == Tool.EYEDROPPER || t == Tool.TRANSFORM) previousTool = tool
        tool = t
        if (t == Tool.TRANSFORM) beginTransform()
    }

    /** Tool to return to when the S Pen button toggles the eraser off again. */
    internal var toolBeforeToggle = Tool.BRUSH

    /** Pen-button toggle: eraser on, and back to the previous drawing tool. */
    fun toggleEraser() {
        if (tool == Tool.ERASER) {
            selectTool(toolBeforeToggle.takeIf { it != Tool.ERASER } ?: Tool.BRUSH)
            showHud(HudKind.OFF, R.string.hud_back_to_tool, UiText(tool.labelRes))
        } else {
            toolBeforeToggle = tool
            selectTool(Tool.ERASER)
            showHud(HudKind.ON, R.string.hud_eraser_on)
        }
    }

    fun selectBrush(b: Brush) {
        if (tool == Tool.ERASER) {
            eraserId = b.id
            eraserSize = b.size
        } else {
            brushId = b.id
            brushSize = b.size
            brushOpacity = b.opacity
            if (tool != Tool.BRUSH) selectTool(Tool.BRUSH)
        }
    }

    /** Called after the brush library changes, so a deleted brush is never left selected. */
    fun ensureBrushesExist() {
        if (BrushStore.byId(brushId) == null) brushId = BrushLibrary.defaults.first().id
        if (BrushStore.byId(eraserId) == null) eraserId = "soft-round"
    }

    val currentBrush: Brush get() = if (tool == Tool.ERASER) eraser else brush

    fun setColor(c: Int) {
        primaryColor = c or 0xFF000000.toInt()
    }

    fun swapColors() {
        val p = primaryColor
        primaryColor = secondaryColor
        secondaryColor = p
    }

    internal fun rememberColor(c: Int) {
        recentColors.remove(c)
        recentColors.add(0, c)
        while (recentColors.size > 12) recentColors.removeAt(recentColors.lastIndex)
    }

    fun toast(res: Int, vararg args: Any) { message = UiText(res, args.toList()) }

    fun showHud(kind: HudKind, res: Int, vararg args: Any) {
        hud = Hud(UiText(res, args.toList()), kind, ++hudCounter)
    }

    fun clearHud(id: Long) { if (hud?.id == id) hud = null }

    // ---------- rendering ----------
    internal fun contentOf(layer: Layer): Bitmap {
        if (layer.id != doc.activeLayerId) return layer.bitmap
        val f = floating
        // When painting on the mask, the preview lives in [maskOf] instead.
        if (strokeActive && !maskTarget) {
            scratchCanvas.save()
            scratchCanvas.clipRect(renderRect)
            scratchCanvas.drawBitmap(layer.bitmap, 0f, 0f, copyPaint)
            scratchCanvas.drawBitmap(strokeBuffer, 0f, 0f, configureStrokePaint(layer))
            scratchCanvas.restore()
            return scratch
        }
        if (f != null && f.layerId == layer.id) {
            scratchCanvas.save()
            scratchCanvas.clipRect(renderRect)
            scratchCanvas.drawBitmap(layer.bitmap, 0f, 0f, copyPaint)
            f.drawShaped(scratchCanvas, f.pixels, filterPaint)
            scratchCanvas.restore()
            return scratch
        }
        return layer.bitmap
    }

    /** The mask the compositor applies to [layer]; while a mask stroke is in progress, the mask with that stroke on it. */
    internal fun maskOf(layer: Layer): Bitmap? {
        val m = layer.mask ?: return null
        if (strokeActive && layer.id == doc.activeLayerId && maskTarget) {
            scratchCanvas.save()
            scratchCanvas.clipRect(renderRect)
            scratchCanvas.drawBitmap(m, 0f, 0f, copyPaint)
            scratchCanvas.drawBitmap(strokeBuffer, 0f, 0f, configureMaskPaint())
            scratchCanvas.restore()
            return scratch
        }
        return if (layer.maskEnabled) m else null
    }

    /** On a mask the brush hides (removes mask) and the eraser reveals (adds mask back). */
    internal fun configureMaskPaint(): Paint = strokePaint.apply {
        val opacity = if (strokeKind == StrokeKind.ERASER) eraserOpacity else brushOpacity
        alpha = (opacity * 255f).toInt().coerceIn(0, 255)
        blendMode = if (strokeKind == StrokeKind.ERASER) BlendMode.SRC_OVER else BlendMode.DST_OUT
    }

    /** Where the reference lands on the canvas for the light table and the copy grid, in canvas pixels. */
    fun referenceOnCanvas(): android.graphics.RectF? {
        val ref = reference ?: return null
        if (ref.isRecycled || ref.width <= 0 || ref.height <= 0) return null
        val dw = doc.width.toFloat()
        val dh = doc.height.toFloat()
        val s = if (traceFill) maxOf(dw / ref.width, dh / ref.height) else minOf(dw / ref.width, dh / ref.height)
        val w = ref.width * s
        val h = ref.height * s
        return android.graphics.RectF((dw - w) / 2f, (dh - h) / 2f, (dw + w) / 2f, (dh + h) / 2f)
    }

    /** The copy grid's area on the canvas: where the reference lands, or the whole canvas without one. */
    fun copyGridOnCanvas(): android.graphics.RectF {
        val all = android.graphics.RectF(0f, 0f, doc.width.toFloat(), doc.height.toFloat())
        val r = referenceOnCanvas() ?: return all
        return if (r.intersect(all)) r else all
    }

    /** The part of the reference picture that matches [copyGridOnCanvas], in the picture's own pixels. */
    fun copyGridOnReference(): android.graphics.RectF? {
        val ref = reference ?: return null
        val onCanvas = referenceOnCanvas() ?: return null
        val grid = copyGridOnCanvas()
        val s = onCanvas.width() / ref.width
        if (s <= 0f) return null
        return android.graphics.RectF(
            (grid.left - onCanvas.left) / s, (grid.top - onCanvas.top) / s,
            (grid.right - onCanvas.left) / s, (grid.bottom - onCanvas.top) / s,
        )
    }

    internal fun configureStrokePaint(layer: Layer): Paint = strokePaint.apply {
        val opacity = when (strokeKind) {
            StrokeKind.ERASER -> eraserOpacity
            else -> brushOpacity
        }
        alpha = (opacity * 255f).toInt().coerceIn(0, 255)
        blendMode = when {
            strokeKind == StrokeKind.ERASER -> BlendMode.DST_OUT
            layer.alphaLocked -> BlendMode.SRC_ATOP
            else -> BlendMode.SRC_OVER
        }
    }

    /** Renders now. Anything waiting for the next frame (see [renderSoon]) is included. */
    fun render(dirty: Rect?) {
        val r = Rect(dirty ?: fullRect)
        if (!pendingDirty.isEmpty) {
            r.union(pendingDirty)
            pendingDirty.setEmpty()
        }
        renderNow(r)
    }

    private fun renderNow(r: Rect) {
        renderRect.set(r)
        if (!renderRect.intersect(fullRect)) return
        val g = gpu
        if (g != null && g.submit(doc, renderRect, { contentOf(it) }, { maskOf(it) })) {
            // The screen shows the GPU's result; the CPU copy catches up only when asked for.
            cpuPending.union(renderRect)
        } else {
            if (g != null) gpuLost()
            compositeOnCpu(renderRect)
        }
        onInvalidate?.invoke()
    }

    private fun compositeOnCpu(r: Rect) {
        renderRect.set(r)
        if (!renderRect.intersect(fullRect)) return
        compositor.render(doc.layers, renderRect, { doc.shown(it) }, { doc.effectiveOpacity(it) }, { maskOf(it) }) { contentOf(it) }
    }

    // ---------- GPU compositing ----------
    // When the GPU composites for the screen, the CPU's flattened image (for the eyedropper,
    // fill, saving, sharing and time-lapse) is only brought up to date when one of them needs it.

    /** Set while the GPU draws the artwork on screen; null while the CPU does. */
    var gpu: app.plume.draw.ui.editor.gpu.GpuLink? = null
        private set
    /** Called when the GPU stops being used, so the canvas view draws the artwork itself again. */
    var onGpuOff: (() -> Unit)? = null
    private val cpuPending = Rect()

    /** The flattened image, up to date. Use this instead of [Compositor.output] directly. */
    fun composite(): Bitmap {
        if (!cpuPending.isEmpty) {
            val r = Rect(cpuPending)
            cpuPending.setEmpty()
            val keep = Rect(renderRect)
            compositeOnCpu(r)
            renderRect.set(keep)
        }
        return compositor.output
    }

    /** Hands screen drawing to the GPU ([link] non-null) or back to the CPU. */
    fun attachGpu(link: app.plume.draw.ui.editor.gpu.GpuLink?) {
        if (gpu === link) return
        if (link == null) {
            composite()
            gpu = null
            onInvalidate?.invoke()
            return
        }
        composite()
        gpu = link
        resendToGpu()
    }

    /**
     * Stops using the GPU without touching any pixels (the controller may already be closed).
     * The CPU image catches up later, when [composite] is asked for it.
     */
    fun detachGpu() {
        gpu = null
        onGpuOff = null
    }

    /** Sends every layer to the GPU again (after it lost its textures). */
    fun resendToGpu() {
        val g = gpu ?: return
        g.forget()
        renderRect.set(fullRect)
        if (!g.submit(doc, renderRect, { contentOf(it) }, { maskOf(it) })) gpuLost()
        onInvalidate?.invoke()
    }

    /** The GPU can't be used: bring the CPU image up to date and let the view draw it. */
    fun gpuLost() {
        if (gpu == null) return
        gpu = null
        composite()
        compositeOnCpu(fullRect)
        onGpuOff?.invoke()
        onInvalidate?.invoke()
    }

    // A pen sends many samples per screen frame; compositing once per frame keeps drawing,
    // moving and smudging smooth without changing what ends up on the canvas.
    private val pendingDirty = Rect()
    private var renderPosted = false
    private var released = false
    private val frameRender = Choreographer.FrameCallback {
        renderPosted = false
        if (!released && !pendingDirty.isEmpty) {
            val d = Rect(pendingDirty)
            pendingDirty.setEmpty()
            renderNow(d)
        }
    }

    /** Renders [dirty] at the next display frame, together with anything else changed before then. */
    fun renderSoon(dirty: Rect?) {
        if (dirty == null) pendingDirty.set(fullRect) else pendingDirty.union(dirty)
        if (!renderPosted) {
            renderPosted = true
            Choreographer.getInstance().postFrameCallback(frameRender)
        }
    }

    // Runs after everything above (including the frame-render fields) exists: Kotlin
    // initializes a class top to bottom, so rendering any earlier would crash.
    init {
        stroke.centerX = doc.width / 2f
        stroke.centerY = doc.height / 2f
        render(null)
    }

    /** Time of the last touch on the canvas, so heavy work (autosave) can wait for a pause. */
    var lastInputAt = 0L
        private set

    fun idleFor(ms: Long): Boolean = SystemClock.uptimeMillis() - lastInputAt >= ms

    // ---------- pointer input (document coordinates) ----------

    /**
     * @param handleRadius touch radius for transform handles, in document pixels.
     * @return false when the tool refused the touch (a message explains why).
     */
    fun pointerDown(x: Float, y: Float, pressure: Float, handleRadius: Float): Boolean {
        if (busy) return false
        lastInputAt = SystemClock.uptimeMillis()
        lastX = x; lastY = y
        if (editGuides && perspective != PerspectiveMode.OFF) return startGuideDrag(x, y, handleRadius)
        if (maskTarget && tool in maskBlockedTools) {
            toast(R.string.msg_mask_tools)
            return false
        }
        return when (tool) {
            // Whole-stroke erasing works on strokes, not on masks: on a mask the eraser always reveals.
            Tool.ERASER -> if (eraserMode == EraserMode.STROKE && !maskTarget) startStrokeErase(x, y) else startBrushStroke(x, y, pressure)
            Tool.BRUSH -> startBrushStroke(x, y, pressure)
            Tool.SMUDGE -> startSmudge(x, y)
            Tool.TEXT -> true
            Tool.GRADIENT -> startGradient(x, y, handleRadius)
            Tool.EYEDROPPER -> { pickColor(x, y); true }
            Tool.LASSO -> {
                lassoPath = Path().apply { moveTo(x, y) }
                lassoStartX = x; lassoStartY = y
                onInvalidate?.invoke(); true
            }
            Tool.FILL, Tool.WAND -> true
            Tool.TRANSFORM -> startTransformDrag(x, y, handleRadius)
        }
    }

    fun pointerMove(x: Float, y: Float, pressure: Float) {
        lastInputAt = SystemClock.uptimeMillis()
        if (guideDrag != 0) { dragGuide(x, y); return }
        when (tool) {
            Tool.BRUSH, Tool.ERASER -> if (strokeErasing) {
                strokeEraseAt(x, y)
            } else if (strokeActive && !shapeLocked) {
                strokePoints.add(InputPoint(x, y, pressure))
                val d = stroke.move(InputPoint(x, y, pressure))
                afterStrokeDraw(d)
            }
            Tool.SMUDGE -> smudgeTo(x, y)
            Tool.TEXT -> Unit
            Tool.GRADIENT -> dragGradient(x, y)
            Tool.EYEDROPPER -> pickColor(x, y)
            Tool.LASSO -> { lassoPath?.lineTo(x, y); onInvalidate?.invoke() }
            Tool.TRANSFORM -> dragTransform(x, y)
            Tool.FILL, Tool.WAND -> Unit
        }
        lastX = x; lastY = y
    }

    fun pointerUp(x: Float, y: Float) {
        if (guideDrag != 0) { guideDrag = 0; return }
        when (tool) {
            Tool.BRUSH, Tool.ERASER -> if (strokeErasing) {
                finishStrokeErase()
            } else if (strokeActive) {
                if (!shapeLocked) afterStrokeDraw(stroke.end())
                shapeLocked = false
                commitStroke()
            }
            Tool.SMUDGE -> finishSmudge()
            Tool.TEXT -> textRequest = android.graphics.PointF(x, y)
            Tool.GRADIENT -> endGradientDrag()
            Tool.EYEDROPPER -> {
                pickColor(x, y)
                rememberColor(primaryColor)
                showHud(HudKind.DONE, R.string.hud_color_picked, "#" + hex(primaryColor))
                selectTool(previousTool.takeIf { it != Tool.EYEDROPPER } ?: Tool.BRUSH)
            }
            Tool.LASSO -> finishLasso()
            Tool.FILL -> fillAt(x, y)
            Tool.WAND -> wandAt(x, y)
            Tool.TRANSFORM -> Unit
        }
    }

    /** A second finger landed or the system cancelled: drop the stroke without committing. */
    fun pointerCancel() {
        shapeLocked = false
        guideDrag = 0
        // A gradient being adjusted stays as it is (two fingers only zoom the view).
        if (gradientEditing) { gradientHandle = 0; return }
        if (strokeErasing) finishStrokeErase()
        if (smudgeSession != null) finishSmudge()
        if (strokeActive) {
            strokeActive = false
            stroke.clear(strokeBounds)
            render(strokeBounds)
        }
        if (lassoPath != null) {
            lassoPath = null
            onInvalidate?.invoke()
        }
    }

    internal fun editableLayer(): Layer? {
        val l = doc.activeLayer
        when {
            l == null -> toast(R.string.msg_select_layer)
            l.locked -> toast(R.string.msg_layer_locked, l.name)
            !l.visible -> toast(R.string.msg_layer_hidden, l.name)
            else -> return l
        }
        return null
    }

    // ---------- brush strokes ----------
    internal fun startBrushStroke(x: Float, y: Float, pressure: Float): Boolean {
        editableLayer() ?: return false
        val erasing = tool == Tool.ERASER
        strokeKind = if (erasing) StrokeKind.ERASER else StrokeKind.BRUSH
        stroke.brush = if (erasing) eraser else brush
        stroke.size = if (erasing) eraserSize else brushSize
        stroke.color = if (erasing) Color.BLACK else primaryColor
        stroke.stabilizer = stroke.brush.stabilizer
        stroke.symmetry = symmetry
        stroke.radialCount = radialCount
        stroke.ruler = ruler
        stroke.rulerAngleDeg = rulerAngle
        stroke.snapLineAngle = snapLineAngle
        stroke.perspectivePoints = perspectivePointsForRuler()
        strokeBounds.setEmpty()
        strokeActive = true
        shapeLocked = false
        strokePoints.clear()
        strokePoints.add(InputPoint(x, y, pressure))
        afterStrokeDraw(stroke.begin(InputPoint(x, y, pressure)))
        return true
    }

    internal fun afterStrokeDraw(dirty: Rect) {
        if (dirty.isEmpty) return
        val r = Rect(dirty)
        if (!r.intersect(fullRect)) return
        selection?.let { sel ->
            strokeCanvas.save()
            strokeCanvas.clipRect(r)
            strokeCanvas.drawBitmap(sel.mask, 0f, 0f, dstInPaint)
            strokeCanvas.restore()
        }
        strokeBounds.union(r)
        renderSoon(r)
    }

    internal fun commitStroke() {
        val layer = doc.activeLayer
        val toMask = maskTarget
        strokeActive = false
        val r = Rect(strokeBounds)
        if (layer == null || r.isEmpty || !r.intersect(fullRect)) {
            stroke.clear(fullRect)
            render(null)
            return
        }
        val mask = layer.mask
        if (toMask && mask != null) {
            val before = cropOf(mask, r)
            val c = Canvas(mask)
            c.save()
            c.clipRect(r)
            c.drawBitmap(strokeBuffer, 0f, 0f, configureMaskPaint())
            c.restore()
            val after = cropOf(mask, r)
            stroke.clear(r)
            layer.contentVersion++
            push(MaskPixelEntry(layer.id, r, before, after))
            render(r)
            return
        }
        val isBrush = strokeKind == StrokeKind.BRUSH
        if (isBrush && layer.base == null) layer.base = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val before = cropOf(layer.bitmap, r)
        val paint = configureStrokePaint(layer)
        val c = Canvas(layer.bitmap)
        c.save()
        c.clipRect(r)
        c.drawBitmap(strokeBuffer, 0f, 0f, paint)
        c.restore()
        val after = cropOf(layer.bitmap, r)
        if (isBrush) {
            val record = StrokeRecord(doc.newId(), Rect(r), cropOf(strokeBuffer, r).copy(Bitmap.Config.ARGB_8888, false), paint.alpha, layer.alphaLocked)
            layer.strokes.add(record)
            trimStrokes(layer)
            stroke.clear(r)
            layer.contentVersion++
            push(StrokeEntry(layer.id, r, before, after, record))
        } else {
            stroke.clear(r)
            layer.contentVersion++
            push(PixelEntry(layer.id, r, before, after))
        }
        if (strokeKind == StrokeKind.BRUSH) rememberColor(primaryColor)
        render(r)
    }

    // ---------- gradient ----------
    // Drag across the canvas to place a gradient. It stays adjustable: drag its two ends,
    // change the colors or the mode, then Apply (or Cancel). Nothing is drawn by a tap or a
    // tiny wobble, so the canvas never suddenly changes color.

    /** True while a placed gradient can still be adjusted (the bar shows Apply / Cancel). */
    var gradientEditing by mutableStateOf(false)
        private set
    internal var gradientEndX = 0f
    internal var gradientEndY = 0f
    /** What the pen is dragging: 0 nothing, 1 the start, 2 the end, 3 a new gradient. */
    internal var gradientHandle = 0
    /** Shortest gradient, in document pixels, decided at the start of each drag. */
    private var gradientMinLength = 0f

    internal fun startGradient(x: Float, y: Float, handleRadius: Float): Boolean {
        if (gradientEditing) {
            gradientHandle = when {
                FloatingTransform.distance(gradientEndX, gradientEndY, x, y) <= handleRadius -> 2
                FloatingTransform.distance(gradientStartX, gradientStartY, x, y) <= handleRadius -> 1
                else -> 3
            }
            if (gradientHandle != 3) return true
        } else {
            editableLayer() ?: return false
            strokeKind = StrokeKind.GRADIENT
            strokeBounds.setEmpty()
            gradientHandle = 3
        }
        // A new gradient starts here; until the pen has moved a real distance nothing changes.
        gradientMinLength = handleRadius * 1.5f
        gradientDragStartX = x
        gradientDragStartY = y
        return true
    }

    private var gradientDragStartX = 0f
    private var gradientDragStartY = 0f

    internal fun dragGradient(x: Float, y: Float) {
        when (gradientHandle) {
            1 -> { gradientStartX = x; gradientStartY = y }
            2 -> { gradientEndX = x; gradientEndY = y }
            3 -> {
                if (FloatingTransform.distance(gradientDragStartX, gradientDragStartY, x, y) < gradientMinLength) return
                gradientStartX = gradientDragStartX
                gradientStartY = gradientDragStartY
                gradientEndX = x
                gradientEndY = y
                if (!gradientEditing) {
                    strokeActive = true
                    gradientEditing = true
                }
            }
            else -> return
        }
        drawGradientPreview()
    }

    internal fun endGradientDrag() {
        val wasNew = gradientHandle == 3
        gradientHandle = 0
        // Only a tap (or a tiny movement) and nothing placed yet: explain how it works.
        if (wasNew && !gradientEditing) toast(R.string.msg_drag_gradient)
        onInvalidate?.invoke()
    }

    /** Redraws the preview, e.g. after the colors or the mode changed. */
    fun refreshGradient() {
        if (gradientEditing) drawGradientPreview()
    }

    private fun drawGradientPreview() {
        // The gradient covers the selection, or the whole canvas without one.
        val area = Rect(selection?.bounds ?: fullRect)
        if (!area.intersect(fullRect)) return
        if (FloatingTransform.distance(gradientStartX, gradientStartY, gradientEndX, gradientEndY) < 1f) return
        strokeCanvas.save()
        strokeCanvas.clipRect(area)
        strokeCanvas.drawColor(0, PorterDuff.Mode.CLEAR)
        val end = if (gradientMode == GradientMode.TWO_COLORS) secondaryColor else (primaryColor and 0x00FFFFFF)
        gradientPaint.shader = LinearGradient(gradientStartX, gradientStartY, gradientEndX, gradientEndY, primaryColor, end, Shader.TileMode.CLAMP)
        strokeCanvas.drawRect(area, gradientPaint)
        selection?.let { strokeCanvas.drawBitmap(it.mask, 0f, 0f, dstInPaint) }
        strokeCanvas.restore()
        strokeBounds.set(area)
        renderSoon(area)
        onInvalidate?.invoke()
    }

    /** Keeps the gradient on the layer (one undo step). */
    fun applyGradient() {
        if (!gradientEditing) return
        gradientEditing = false
        gradientHandle = 0
        commitStroke()
        onInvalidate?.invoke()
    }

    /** Removes the gradient that was being adjusted. */
    fun cancelGradient() {
        if (!gradientEditing) return
        gradientEditing = false
        gradientHandle = 0
        strokeActive = false
        stroke.clear(strokeBounds)
        render(Rect(strokeBounds))
        onInvalidate?.invoke()
    }

    private val gradientPaint = Paint()

    // ---------- eyedropper ----------
    internal fun pickColor(x: Float, y: Float) {
        val ix = x.toInt()
        val iy = y.toInt()
        if (ix !in 0 until doc.width || iy !in 0 until doc.height) return
        val c = composite().getPixel(ix, iy)
        if (Color.alpha(c) == 0) return
        primaryColor = c or 0xFF000000.toInt()
    }

    // ---------- fill and magic wand ----------
    internal fun fillAt(x: Float, y: Float) {
        val layer = editableLayer() ?: return
        val ix = x.toInt()
        val iy = y.toInt()
        val source = if (fillSampleAll) composite() else layer.bitmap
        val tol = fillTolerance
        val expand = fillExpand
        val sel = selection
        val color = primaryColor
        val opacity = brushOpacity
        busy = true
        scope.launch {
            val region = withContext(Dispatchers.Default) { FloodFill.region(source, ix, iy, tol, expand, sel) }
            busy = false
            if (region == null) {
                toast(if (sel != null) R.string.msg_tap_inside_selection else R.string.msg_tap_canvas_fill)
                return@launch
            }
            val b = region.bounds
            val bw = b.width()
            val bh = b.height()
            val px = IntArray(bw * bh)
            for (yy in 0 until bh) {
                val srcRow = (b.top + yy) * region.width + b.left
                val dstRow = yy * bw
                for (xx in 0 until bw) if (region.filled[srcRow + xx]) px[dstRow + xx] = color
            }
            val fillBmp = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)
            val before = cropOf(layer.bitmap, b)
            val p = Paint().apply {
                alpha = (opacity * 255).toInt()
                blendMode = if (layer.alphaLocked) BlendMode.SRC_ATOP else BlendMode.SRC_OVER
            }
            Canvas(layer.bitmap).drawBitmap(fillBmp, b.left.toFloat(), b.top.toFloat(), p)
            fillBmp.recycle()
            val after = cropOf(layer.bitmap, b)
            layer.contentVersion++
            push(PixelEntry(layer.id, Rect(b), before, after))
            rememberColor(color)
            showHud(HudKind.DONE, R.string.hud_filled)
            render(b)
        }
    }

    internal fun wandAt(x: Float, y: Float) {
        val layer = doc.activeLayer ?: return
        val source = if (wandSampleAll) composite() else layer.bitmap
        val ix = x.toInt()
        val iy = y.toInt()
        val tol = wandTolerance
        val mode = selectionMode
        busy = true
        scope.launch {
            val region = withContext(Dispatchers.Default) { FloodFill.region(source, ix, iy, tol, 0, null) }
            busy = false
            if (region == null) return@launch
            val picked = Selection.fromPixels(region.width, region.height, region.filled, region.bounds)
            setSelectionWithHistory(Selection.combine(selection, picked, mode))
        }
    }

    // ---------- selection ----------
    internal fun finishLasso() {
        val path = lassoPath ?: return
        lassoPath = null
        path.close()
        val sel = Selection.fromPath(doc.width, doc.height, path)
        if (sel.bounds.width() < 3 && sel.bounds.height() < 3) {
            // A tap with the lasso clears the selection.
            if (selectionMode == SelectionMode.REPLACE && selection != null) setSelectionWithHistory(null)
            onInvalidate?.invoke()
            return
        }
        setSelectionWithHistory(Selection.combine(selection, sel, selectionMode))
    }

    internal fun setSelectionWithHistory(next: Selection?) {
        val before = selection
        selection = next
        push(SelectionEntry(before, next))
        onInvalidate?.invoke()
    }

    fun selectAll() {
        setSelectionWithHistory(Selection.all(doc.width, doc.height))
        showHud(HudKind.DONE, R.string.hud_selected_all)
    }

    fun deselect() {
        if (selection == null) return
        setSelectionWithHistory(null)
        showHud(HudKind.OFF, R.string.hud_deselected)
    }

    fun invertSelection() {
        setSelectionWithHistory(Selection.invert(selection, doc.width, doc.height))
        showHud(HudKind.DONE, R.string.hud_selection_inverted)
    }

    /** Erases the selected pixels on the active layer. */
    fun clearSelected() {
        val sel = selection ?: run { toast(R.string.msg_nothing_selected); return }
        val layer = editableLayer() ?: return
        val r = Rect(sel.bounds)
        if (!r.intersect(fullRect)) return
        val before = cropOf(layer.bitmap, r)
        Canvas(layer.bitmap).drawBitmap(sel.mask, 0f, 0f, dstOutPaint)
        val after = cropOf(layer.bitmap, r)
        layer.contentVersion++
        push(PixelEntry(layer.id, r, before, after))
        showHud(HudKind.DONE, R.string.hud_selection_erased)
        render(r)
    }

    /** Fills the selection (or the whole layer) with the primary color. */
    fun fillSelectionOrLayer() {
        val layer = editableLayer() ?: return
        val sel = selection
        val r = Rect(sel?.bounds ?: fullRect)
        if (!r.intersect(fullRect)) return
        val before = cropOf(layer.bitmap, r)
        val p = Paint().apply {
            color = primaryColor
            blendMode = if (layer.alphaLocked) BlendMode.SRC_ATOP else BlendMode.SRC_OVER
        }
        val c = Canvas(layer.bitmap)
        if (sel != null) c.drawBitmap(sel.mask, 0f, 0f, p) else c.drawRect(r, p)
        val after = cropOf(layer.bitmap, r)
        layer.contentVersion++
        push(PixelEntry(layer.id, r, before, after))
        rememberColor(primaryColor)
        showHud(HudKind.DONE, R.string.hud_filled)
        render(r)
    }

    // ---------- transform ----------
    internal fun beginTransform() {
        val layer = editableLayer()
        if (layer == null) {
            tool = previousToolOrBrush()
            return
        }
        val sel = selection
        val bounds = if (sel != null) Rect(sel.bounds) else FloodFill.contentBounds(layer.bitmap)
        if (bounds == null || !bounds.intersect(fullRect) || bounds.isEmpty) {
            toast(R.string.msg_nothing_to_transform, layer.name)
            tool = previousToolOrBrush()
            return
        }
        val layerBefore = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val lifted = cropOf(layer.bitmap, bounds).copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(layer.bitmap)
        if (sel != null) {
            // Keep only selected pixels in the lifted piece, and cut them from the layer.
            val mc = Canvas(lifted)
            mc.drawBitmap(sel.mask, -bounds.left.toFloat(), -bounds.top.toFloat(), dstInPaint)
            c.drawBitmap(sel.mask, 0f, 0f, dstOutPaint)
        } else {
            c.save()
            c.clipRect(bounds)
            c.drawColor(0, PorterDuff.Mode.CLEAR)
            c.restore()
        }
        floating = FloatingTransform(layer.id, lifted, bounds, layerBefore, sel)
        transformMode = TransformMode.FREE
        transformActive = true
        render(bounds)
    }

    internal fun previousToolOrBrush(): Tool =
        previousTool.takeIf { it != Tool.TRANSFORM && it != Tool.EYEDROPPER } ?: Tool.BRUSH

    internal fun startTransformDrag(x: Float, y: Float, handleRadius: Float): Boolean {
        val f = floating ?: return false
        if (f.mode != TransformMode.FREE) {
            // Distort and mesh: grab the nearest corner or grid point; anywhere else on the piece moves it.
            transformHandle = f.handleAt(x, y, handleRadius)
            transformDrag = when {
                transformHandle >= 0 -> TransformDrag.HANDLE
                f.contains(x, y) -> TransformDrag.MOVE
                else -> TransformDrag.NONE
            }
            return true
        }
        val corners = f.corners()
        val c = f.center()
        val rot = rotationHandle(f, handleRadius)
        transformDrag = when {
            FloatingTransform.distance(x, y, rot[0], rot[1]) <= handleRadius -> TransformDrag.ROTATE
            (0 until 4).any { FloatingTransform.distance(x, y, corners[it * 2], corners[it * 2 + 1]) <= handleRadius } -> TransformDrag.SCALE
            f.contains(x, y) -> TransformDrag.MOVE
            else -> TransformDrag.ROTATE
        }
        if (transformDrag == TransformDrag.SCALE && FloatingTransform.distance(c.x, c.y, x, y) < 1f) transformDrag = TransformDrag.MOVE
        return true
    }

    /** Point above the top edge, away from the center, where the rotate handle is drawn. */
    fun rotationHandle(f: FloatingTransform, handleRadius: Float): FloatArray {
        val k = f.corners()
        val mx = (k[0] + k[2]) / 2f
        val my = (k[1] + k[3]) / 2f
        val c = f.center()
        var dx = mx - c.x
        var dy = my - c.y
        val len = FloatingTransform.distance(0f, 0f, dx, dy).coerceAtLeast(0.001f)
        dx /= len; dy /= len
        val off = handleRadius * 2.2f
        return floatArrayOf(mx + dx * off, my + dy * off)
    }

    internal fun dragTransform(x: Float, y: Float) {
        val f = floating ?: return
        val old = f.mappedBounds()
        when (transformDrag) {
            TransformDrag.MOVE -> f.translate(x - lastX, y - lastY)
            TransformDrag.SCALE -> {
                val c = f.center()
                val d0 = FloatingTransform.distance(c.x, c.y, lastX, lastY)
                val d1 = FloatingTransform.distance(c.x, c.y, x, y)
                if (d0 > 1f) f.scaleAboutCenter((d1 / d0).coerceIn(0.5f, 2f))
            }
            TransformDrag.ROTATE -> {
                val c = f.center()
                val a0 = FloatingTransform.angle(c.x, c.y, lastX, lastY)
                val a1 = FloatingTransform.angle(c.x, c.y, x, y)
                f.rotateAboutCenter(a1 - a0)
            }
            TransformDrag.HANDLE -> {
                if (f.mode == TransformMode.MESH) f.moveMeshPoint(transformHandle, x - lastX, y - lastY)
                else f.moveCorner(transformHandle, x - lastX, y - lastY)
            }
            TransformDrag.NONE -> return
        }
        old.union(f.mappedBounds())
        renderSoon(old)
    }

    fun flipTransform(horizontal: Boolean) {
        val f = floating ?: return
        val old = f.mappedBounds()
        if (horizontal) f.flipHorizontal() else f.flipVertical()
        old.union(f.mappedBounds())
        render(old)
    }

    fun rotateTransform90() {
        val f = floating ?: return
        val old = f.mappedBounds()
        f.rotateAboutCenter(90f)
        old.union(f.mappedBounds())
        render(old)
    }

    /**
     * Switches between free, distort and mesh. Leaving mesh applies the bend first and lifts
     * the result again, because a bent piece has no straight edges left to work from.
     */
    fun setTransformShape(next: TransformMode) {
        val f = floating ?: return
        if (f.mode == next) return
        if (f.mode == TransformMode.MESH) {
            applyTransform(keepTool = true)
            beginTransform()
            floating?.switchTo(next)
        } else {
            val old = f.mappedBounds()
            f.switchTo(next)
            old.union(f.mappedBounds())
            render(old)
        }
        transformMode = floating?.mode ?: TransformMode.FREE
        onInvalidate?.invoke()
    }

    fun applyTransform(keepTool: Boolean = false) {
        val f = floating ?: return
        val layer = doc.layerById(f.layerId)
        floating = null
        transformActive = false
        if (layer == null) return
        f.drawShaped(Canvas(layer.bitmap), f.pixels, filterPaint)
        val r = Rect(f.originalBounds)
        r.union(f.mappedBounds())
        if (!r.intersect(fullRect)) r.set(f.originalBounds)
        val entries = mutableListOf<HistoryEntry>(
            PixelEntry(layer.id, r, cropOf(f.layerBefore, r), cropOf(layer.bitmap, r)),
        )
        val selBefore = f.selectionBefore
        if (selBefore != null) {
            // Move the selection with the pixels.
            val mask = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ALPHA_8)
            val piece = cropOf(selBefore.mask, f.originalBounds)
            f.drawShaped(Canvas(mask), piece, filterPaint)
            val outlineMatrix = android.graphics.Matrix(f.matrix).apply {
                preTranslate(-f.originalBounds.left.toFloat(), -f.originalBounds.top.toFloat())
            }
            // A bent (mesh) edge cannot be moved as a shape: the tint still shows the area.
            val outline = if (f.mode == TransformMode.MESH) null else selBefore.outlineMoved(outlineMatrix)
            if (piece !== selBefore.mask) piece.recycle()
            val moved = Selection.fromMask(mask, f.mappedBounds().also { it.intersect(fullRect) }).withOutline(outline)
            selection = moved
            entries.add(SelectionEntry(selBefore, moved))
        }
        f.layerBefore.recycle()
        layer.contentVersion++
        push(GroupEntry(entries))
        if (tool == Tool.TRANSFORM && !keepTool) tool = previousToolOrBrush()
        showHud(HudKind.DONE, R.string.hud_transform_applied)
        render(r)
    }

    fun cancelTransform() {
        val f = floating ?: return
        val layer = doc.layerById(f.layerId)
        floating = null
        transformActive = false
        layer?.let { Canvas(it.bitmap).drawBitmap(f.layerBefore, 0f, 0f, copyPaint) }
        if (tool == Tool.TRANSFORM) tool = previousToolOrBrush()
        showHud(HudKind.OFF, R.string.hud_transform_cancelled)
        render(null)
    }

    // ---------- layers ----------
    fun setActiveLayer(id: Long) {
        if (floating != null) applyTransform()
        if (id != doc.activeLayerId) editingMask = false
        doc.activeLayerId = id
        layersChanged()
    }

    fun addLayer() {
        val layer = doc.createLayer(doc.nextLayerName { n -> resolve(R.string.layer_n, arrayOf(n)) })
        insertLayerAboveActive(layer)
        showHud(HudKind.DONE, R.string.hud_layer_added)
    }

    internal fun insertLayerAboveActive(layer: Layer) {
        val prev = doc.activeLayerId
        val index = (doc.activeIndex + 1).coerceIn(0, doc.layers.size)
        doc.layers.add(index, layer)
        doc.activeLayerId = layer.id
        push(LayerAddEntry(layer, index, prev))
        render(null)
    }

    fun duplicateLayer() {
        val src = doc.activeLayer ?: return
        insertLayerAboveActive(src.copy(doc.newId(), resolve(R.string.layer_copy, arrayOf(src.name))))
        showHud(HudKind.DONE, R.string.hud_layer_duplicated)
    }

    fun deleteLayer() {
        val layer = doc.activeLayer ?: return
        if (doc.layers.size <= 1) { toast(R.string.msg_need_one_layer); return }
        if (floating?.layerId == layer.id) cancelTransform()
        val index = doc.activeIndex
        doc.layers.removeAt(index)
        val next = doc.layers[(index - 1).coerceAtLeast(0)].id
        doc.activeLayerId = next
        push(LayerRemoveEntry(layer, index, next))
        showHud(HudKind.DONE, R.string.hud_layer_deleted, layer.name)
        render(null)
    }

    fun moveLayer(up: Boolean) {
        val i = doc.activeIndex
        val to = if (up) i + 1 else i - 1
        if (i < 0 || to !in doc.layers.indices) return
        val l = doc.layers.removeAt(i)
        doc.layers.add(to, l)
        push(LayerMoveEntry(l.id, i, to))
        showHud(HudKind.DONE, if (up) R.string.hud_layer_moved_up else R.string.hud_layer_moved_down)
        render(null)
    }

    /** Merges the active layer into the one below it, keeping its blend mode and opacity. */
    fun mergeDown() {
        val i = doc.activeIndex
        if (i <= 0) { toast(R.string.msg_no_layer_below); return }
        val top = doc.layers[i]
        val below = doc.layers[i - 1]
        if (below.locked) { toast(R.string.msg_layer_locked, below.name); return }
        val before = below.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val p = Paint().apply {
            alpha = (top.opacity * 255).toInt()
            blendMode = top.blendMode.native
        }
        val c = Canvas(below.bitmap)
        // Masks are applied first, so the merged layer looks exactly like the two did.
        val belowMask = below.mask
        if (belowMask != null && below.maskEnabled) c.drawBitmap(belowMask, 0f, 0f, dstInPaint)
        if (top.visible) {
            val topMask = top.mask?.takeIf { top.maskEnabled }
            val needsCopy = top.clipping || topMask != null
            val src = if (needsCopy) top.bitmap.copy(Bitmap.Config.ARGB_8888, true) else top.bitmap
            if (topMask != null) Canvas(src).drawBitmap(topMask, 0f, 0f, dstInPaint)
            if (top.clipping) Canvas(src).drawBitmap(below.bitmap, 0f, 0f, dstInPaint)
            c.drawBitmap(src, 0f, 0f, p)
            if (needsCopy) src.recycle()
        }
        val pixels = PixelEntry(below.id, Rect(fullRect), before, below.bitmap.copy(Bitmap.Config.ARGB_8888, false))
        doc.layers.removeAt(i)
        doc.activeLayerId = below.id
        below.contentVersion++
        val entries = mutableListOf<HistoryEntry>(pixels)
        if (belowMask != null) {
            below.mask = null
            entries.add(MaskEntry(below.id, belowMask, null, below.maskEnabled, true))
        }
        entries.add(LayerRemoveEntry(top, i, below.id))
        editingMask = false
        push(GroupEntry(entries))
        showHud(HudKind.DONE, R.string.hud_layer_merged, below.name)
        render(null)
    }

    fun clearLayer() {
        val layer = editableLayer() ?: return
        val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
        layer.bitmap.eraseColor(0)
        layer.contentVersion++
        push(PixelEntry(layer.id, Rect(fullRect), before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)))
        showHud(HudKind.DONE, R.string.hud_layer_cleared)
        render(null)
    }

    /** Live preview of a property (for sliders); call [commitLayerProps] when the drag ends. */
    fun previewLayerProps(id: Long, props: LayerProps) {
        doc.layerById(id)?.props = props
        layersChanged()
        render(null)
    }

    fun commitLayerProps(id: Long, before: LayerProps, after: LayerProps) {
        doc.layerById(id)?.props = after
        if (before != after) push(LayerPropsEntry(id, before, after)) else layersChanged()
        describePropsChange(before, after)
        render(null)
    }

    /** One short line saying what a property change did, so a tap never feels silent. */
    internal fun describePropsChange(b: LayerProps, a: LayerProps) {
        when {
            b.visible != a.visible -> showHud(if (a.visible) HudKind.ON else HudKind.OFF, if (a.visible) R.string.hud_layer_shown else R.string.hud_layer_hidden, a.name)
            b.locked != a.locked -> showHud(if (a.locked) HudKind.ON else HudKind.OFF, if (a.locked) R.string.hud_layer_locked else R.string.hud_layer_unlocked, a.name)
            b.clipping != a.clipping -> showHud(if (a.clipping) HudKind.ON else HudKind.OFF, if (a.clipping) R.string.hud_clipping_on else R.string.hud_clipping_off)
            b.alphaLocked != a.alphaLocked -> showHud(if (a.alphaLocked) HudKind.ON else HudKind.OFF, if (a.alphaLocked) R.string.hud_alpha_lock_on else R.string.hud_alpha_lock_off)
            b.blendMode != a.blendMode -> showHud(HudKind.DONE, R.string.hud_blend, UiText(a.blendMode.labelRes))
            b.name != a.name -> showHud(HudKind.DONE, R.string.hud_layer_renamed)
            b.opacity != a.opacity -> showHud(HudKind.DONE, R.string.hud_opacity, (a.opacity * 100).toInt())
        }
    }

    fun importImage(bitmap: Bitmap) {
        val layer = doc.createLayer(resolve(R.string.layer_imported, emptyArray()))
        val left = (doc.width - bitmap.width) / 2f
        val top = (doc.height - bitmap.height) / 2f
        Canvas(layer.bitmap).drawBitmap(bitmap, left, top, filterPaint)
        insertLayerAboveActive(layer)
        showHud(HudKind.DONE, R.string.hud_image_imported)
    }

    // ---------- history ----------
    internal fun push(entry: HistoryEntry) {
        bakeFor(entry)
        history.push(entry)
        modified = true
        layersChanged()
        onCommit?.invoke()
    }

    /** Any pixel change that is not a stroke turns the layer's strokes into plain pixels. */
    internal fun bakeFor(entry: HistoryEntry) {
        when (entry) {
            is StrokeEntry, is StrokeEraseEntry -> Unit
            is PixelEntry -> doc.layerById(entry.layerId)?.bakeStrokes()
            is GroupEntry -> entry.entries.forEach { bakeFor(it) }
            else -> Unit
        }
    }

    internal fun layersChanged() {
        layersVersion++
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun undo() {
        if (gradientEditing) { cancelGradient(); return }
        if (strokeActive || busy) return
        if (floating != null) { cancelTransform(); return }
        val e = history.undo(doc, this)
        if (e != null) {
            bakeFor(e)
            afterHistoryStep()
            showHud(HudKind.UNDO, R.string.hud_undo)
        }
    }

    fun redo() {
        if (strokeActive || busy || floating != null) return
        val e = history.redo(doc, this)
        if (e != null) {
            bakeFor(e)
            afterHistoryStep()
            showHud(HudKind.REDO, R.string.hud_redo)
        }
    }

    internal fun afterHistoryStep() {
        if (doc.activeLayer == null && doc.layers.isNotEmpty()) doc.activeLayerId = doc.layers.last().id
        modified = true
        layersChanged()
        render(null)
    }

    // ---------- view ----------
    fun toggleViewFlip() {
        viewFlipped = !viewFlipped
        showHud(if (viewFlipped) HudKind.ON else HudKind.OFF, if (viewFlipped) R.string.hud_view_flipped else R.string.hud_view_unflipped)
    }

    fun fitView() {
        resetViewRequest++
        showHud(HudKind.DONE, R.string.hud_view_fit)
    }

    // ---------- saving ----------
    fun markSaved() { modified = false }
    fun markModified() { modified = true }

    /** Mirrors every layer; undoable. */
    fun flipCanvas(horizontal: Boolean) {
        if (floating != null) applyTransform()
        val entries = mutableListOf<HistoryEntry>()
        doc.layers.forEach { l ->
            val before = l.bitmap.copy(Bitmap.Config.ARGB_8888, false)
            val flippedBmp = app.plume.draw.engine.CanvasOps.flipped(l.bitmap, horizontal)
            Canvas(l.bitmap).drawBitmap(flippedBmp, 0f, 0f, copyPaint)
            l.contentVersion++
            entries.add(PixelEntry(l.id, Rect(fullRect), before, flippedBmp))
            // The mask turns with its layer.
            l.mask?.let { m ->
                val mBefore = m.copy(Bitmap.Config.ARGB_8888, false)
                val mFlipped = app.plume.draw.engine.CanvasOps.flipped(m, horizontal)
                Canvas(m).drawBitmap(mFlipped, 0f, 0f, copyPaint)
                entries.add(MaskPixelEntry(l.id, Rect(fullRect), mBefore, mFlipped))
            }
        }
        push(GroupEntry(entries))
        showHud(HudKind.DONE, if (horizontal) R.string.hud_canvas_flipped_h else R.string.hud_canvas_flipped_v)
        render(null)
    }

    /** Flattened copy of the image for export. */
    fun flattened(): Bitmap {
        render(null)
        return composite().copy(Bitmap.Config.ARGB_8888, false)
    }

    fun release() {
        released = true
        Choreographer.getInstance().removeFrameCallback(frameRender)
        strokeBuffer.recycle()
        scratch.recycle()
    }
}

/** Hex code of a color without alpha, for labels. */
fun hex(c: Int): String = "%06X".format(c and 0xFFFFFF)
