package app.plume.draw.ui.editor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import app.plume.draw.AppSettings
import app.plume.draw.PenButtonAction
import app.plume.draw.R
import app.plume.draw.engine.SymmetryMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * The drawing surface. Shows the composite through a pan/zoom/rotate view matrix
 * and turns touches into tool input (in document coordinates) or view gestures.
 *
 * - Stylus or one finger: use the current tool (fingers only pan when "stylus only" is on).
 * - Two fingers: pan, pinch-zoom, rotate. Quick two-finger tap: undo. Three-finger tap: redo.
 * - Touches from the palm are ignored while the stylus is drawing.
 * - Palm rejection (setting): large contacts, and finger touches while the pen is
 *   near the screen or was just lifted, never draw.
 * - S Pen only (setting): fingers never draw; one finger pans.
 */
@SuppressLint("ViewConstructor")
class CanvasView(context: Context) : View(context) {

    var controller: EditorController? = null
        set(value) {
            field?.onInvalidate = null
            field = value
            value?.onInvalidate = { postInvalidateOnAnimation() }
            initialized = false
            requestLayout()
            invalidate()
        }

    /** Mirror the view horizontally (a common way to check a drawing's balance). */
    var flipped = false
        set(value) { field = value; invalidate() }

    /**
     * True while the GPU shows the artwork (see [app.plume.draw.ui.editor.gpu.ArtSurface]): this
     * view then draws only what goes on top of it, and hands the view's matrix to [onPresent].
     */
    var gpuDraws = false
        set(value) { field = value; invalidate() }
    var onPresent: ((values: FloatArray, flipped: Boolean, scale: Float, background: Int) -> Unit)? = null
    private val presentValues = FloatArray(9)

    var backgroundTone: Int = Color.rgb(26, 27, 31)
    var accentColor: Int = Color.rgb(61, 123, 255)
    var lastResetRequest = 0
    var onViewChanged: ((zoom: Float, rotationDeg: Float) -> Unit)? = null

    private val viewMatrix = Matrix()
    private val inverse = Matrix()
    private var initialized = false
    private val density = resources.displayMetrics.density

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pixelPaint = Paint()
    private val shadowPaint = Paint().apply { color = Color.argb(90, 0, 0, 0) }
    private val checkerPaint = Paint().apply {
        val tile = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val c = Canvas(tile)
        c.drawColor(Color.rgb(236, 236, 236))
        val p = Paint().apply { color = Color.rgb(206, 206, 206) }
        c.drawRect(0f, 0f, 8f, 8f, p)
        c.drawRect(8f, 8f, 16f, 16f, p)
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    private val selectionPaint = Paint()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val boxPath = Path()

    // --- touch state ---
    private enum class Mode { NONE, DRAW, GESTURE }
    private var mode = Mode.NONE
    private var drawPointerId = -1
    private var drawIsStylus = false
    private var drawStartTime = 0L
    private var switchedToEraser = false
    private var toolBeforeEraser: Tool? = null

    private val startMatrix = Matrix()
    private var startFocalX = 0f
    private var startFocalY = 0f
    private var startSpan = 1f
    private var startAngle = 0f
    private var panLastX = 0f
    private var panLastY = 0f
    private var gestureStartTime = 0L
    private var gestureMaxPointers = 0
    private var gestureTravel = 0f
    private var gestureStartRawX = 0f
    private var gestureStartRawY = 0f

    /** Last time the stylus touched or hovered, for palm rejection. */
    private var lastStylusSeen = 0L
    private var ignoringPalm = false
    private val pxPerMm = resources.displayMetrics.xdpi / 25.4f
    private val previewPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var hoverX = -1f
    private var hoverY = -1f

    private val pt = FloatArray(2)

    init {
        contentDescription = context.getString(R.string.drawing_canvas)
        isFocusable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized) fitToScreen()
    }

    fun fitToScreen() {
        val c = controller ?: return
        if (width == 0 || height == 0) return
        val dw = c.doc.width.toFloat()
        val dh = c.doc.height.toFloat()
        val s = min(width * 0.9f / dw, height * 0.84f / dh)
        viewMatrix.reset()
        viewMatrix.postScale(s, s)
        viewMatrix.postTranslate((width - dw * s) / 2f, (height - dh * s) / 2f)
        initialized = true
        notifyViewChanged()
        invalidate()
    }

    private fun currentScale(): Float {
        val v = FloatArray(9)
        viewMatrix.getValues(v)
        return hypot(v[Matrix.MSCALE_X], v[Matrix.MSKEW_Y])
    }

    private fun currentRotation(): Float {
        val v = FloatArray(9)
        viewMatrix.getValues(v)
        return Math.toDegrees(atan2(v[Matrix.MSKEW_Y].toDouble(), v[Matrix.MSCALE_X].toDouble())).toFloat()
    }

    private fun notifyViewChanged() = onViewChanged?.invoke(currentScale(), currentRotation())

    /** Maps a view point to document coordinates into [pt]. */
    private fun toDoc(x: Float, y: Float): FloatArray {
        viewMatrix.invert(inverse)
        pt[0] = if (flipped) width - x else x
        pt[1] = y
        inverse.mapPoints(pt)
        return pt
    }

    // ---------------- drawing ----------------
    override fun onDraw(canvas: Canvas) {
        val c = controller ?: return
        if (!initialized) fitToScreen()
        val scale = currentScale()
        val gpu = gpuDraws && c.gpu != null
        if (gpu) {
            // The GL surface below draws the background, the paper's shadow, the checkerboard and the art.
            viewMatrix.getValues(presentValues)
            onPresent?.invoke(presentValues, flipped, scale, backgroundTone)
        } else {
            canvas.drawColor(backgroundTone)
        }

        canvas.save()
        if (flipped) canvas.scale(-1f, 1f, width / 2f, height / 2f)
        canvas.concat(viewMatrix)

        val dw = c.doc.width.toFloat()
        val dh = c.doc.height.toFloat()
        if (!gpu) {
            val sh = 6f / scale
            canvas.drawRect(sh * 0.3f, sh, dw + sh * 0.3f, dh + sh, shadowPaint)
            canvas.drawRect(0f, 0f, dw, dh, checkerPaint)
            // Smooth when zoomed out, crisp pixels when zoomed in.
            canvas.drawBitmap(c.composite(), 0f, 0f, if (scale >= 2f) pixelPaint else bitmapPaint)
        }

        // Light table: the reference laid over the art for tracing. Shown only, never saved.
        val ref = c.reference
        if (c.traceOn && ref != null && !ref.isRecycled) {
            c.referenceOnCanvas()?.let { r ->
                canvas.save()
                canvas.clipRect(0f, 0f, dw, dh)
                tracePaint.alpha = (c.traceOpacity.coerceIn(0f, 1f) * 255f).toInt()
                canvas.drawBitmap(ref, null, r, tracePaint)
                canvas.restore()
            }
        }

        c.selection?.let { sel ->
            selectionPaint.color = accentColor
            selectionPaint.alpha = 44
            canvas.drawBitmap(sel.mask, 0f, 0f, selectionPaint)
            // The exact edge: a light line under a dark dashed one, readable on any color.
            sel.outline?.let { o -> drawDashedEdge(canvas, o, scale) }
        }

        drawSymmetryGuides(canvas, c, scale)
        drawGuides(canvas, c, scale)
        drawCopyGrid(canvas, c, scale)

        c.lassoPath?.let { path ->
            // What will be selected, including the straight line that closes the shape.
            selectionPaint.color = accentColor
            selectionPaint.alpha = 40
            selectionPaint.style = Paint.Style.FILL
            canvas.drawPath(path, selectionPaint)
            drawDashedEdge(canvas, path, scale)
            linePaint.color = accentColor
            linePaint.strokeWidth = 1.5f * density / scale
            linePaint.pathEffect = DashPathEffect(floatArrayOf(4f * density / scale, 4f * density / scale), 0f)
            canvas.drawLine(c.lastX, c.lastY, c.lassoStartX, c.lassoStartY, linePaint)
            linePaint.pathEffect = null
        }

        c.floating?.let { f -> drawTransformBox(canvas, c, f, scale) }
        if (c.gradientEditing) drawGradientHandles(canvas, c, scale)

        canvas.restore()

        // Loupe while picking a color by holding: the picked color, just above the finger or pen.
        c.holdPickColor?.let { col ->
            val r = 26f * density
            val cy = (downY - 56f * density).coerceAtLeast(r + 4f)
            previewPaint.style = Paint.Style.FILL
            previewPaint.color = col
            canvas.drawCircle(downX, cy, r, previewPaint)
            previewPaint.style = Paint.Style.STROKE
            previewPaint.strokeWidth = 4f * density
            previewPaint.color = Color.WHITE
            canvas.drawCircle(downX, cy, r, previewPaint)
            previewPaint.strokeWidth = 1f * density
            previewPaint.color = Color.argb(120, 0, 0, 0)
            canvas.drawCircle(downX, cy, r + 2.5f * density, previewPaint)
        }

        if (c.sizePreview) {
            // Shows the real brush size, at the current zoom, while the size slider moves.
            val r = (c.activeSize / 2f * scale).coerceAtLeast(1.5f * density)
            previewPaint.style = Paint.Style.FILL
            previewPaint.color = Color.argb(40, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            canvas.drawCircle(width / 2f, height / 2f, r, previewPaint)
            previewPaint.style = Paint.Style.STROKE
            previewPaint.strokeWidth = 2f * density
            previewPaint.color = accentColor
            canvas.drawCircle(width / 2f, height / 2f, r, previewPaint)
        }

        if (hoverX >= 0 && (c.tool == Tool.BRUSH || c.tool == Tool.ERASER)) {
            cursorPaint.color = Color.argb(200, 255, 255, 255)
            cursorPaint.strokeWidth = 1.5f * density
            canvas.drawCircle(hoverX, hoverY, (c.activeSize / 2f * scale).coerceAtLeast(2f * density), cursorPaint)
        }
    }

    private fun drawSymmetryGuides(canvas: Canvas, c: EditorController, scale: Float) {
        if (c.symmetry == SymmetryMode.OFF) return
        val cx = c.doc.width / 2f
        val cy = c.doc.height / 2f
        linePaint.color = Color.argb(150, 61, 123, 255)
        linePaint.strokeWidth = 1.5f / scale
        linePaint.pathEffect = DashPathEffect(floatArrayOf(10f / scale, 8f / scale), 0f)
        when (c.symmetry) {
            SymmetryMode.LEFT_RIGHT -> canvas.drawLine(cx, 0f, cx, c.doc.height.toFloat(), linePaint)
            SymmetryMode.TOP_BOTTOM -> canvas.drawLine(0f, cy, c.doc.width.toFloat(), cy, linePaint)
            SymmetryMode.FOUR_WAY -> {
                canvas.drawLine(cx, 0f, cx, c.doc.height.toFloat(), linePaint)
                canvas.drawLine(0f, cy, c.doc.width.toFloat(), cy, linePaint)
            }
            SymmetryMode.RADIAL -> {
                val r = hypot(cx, cy)
                val n = c.radialCount.coerceIn(2, 32)
                for (k in 0 until n) {
                    val a = 2.0 * Math.PI * k / n - Math.PI / 2
                    canvas.drawLine(cx, cy, cx + (r * Math.cos(a)).toFloat(), cy + (r * Math.sin(a)).toFloat(), linePaint)
                }
            }
            SymmetryMode.OFF -> Unit
        }
        linePaint.pathEffect = null
    }

    private val tracePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val edgeLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.argb(220, 255, 255, 255) }
    private val edgeDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.argb(230, 20, 20, 20) }

    private fun drawDashedEdge(canvas: Canvas, path: android.graphics.Path, scale: Float) {
        edgeLight.strokeWidth = 2.5f * density / scale
        edgeDark.strokeWidth = 1.2f * density / scale
        edgeDark.pathEffect = DashPathEffect(floatArrayOf(5f * density / scale, 4f * density / scale), 0f)
        canvas.drawPath(path, edgeLight)
        canvas.drawPath(path, edgeDark)
    }
    private val copyGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cellLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 30, 30, 30) }
    private val cellLabelHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    /**
     * The copy grid: equal squares over the part of the canvas that matches the reference,
     * each labeled (A1, B1, …) like the same grid on the reference window.
     */
    private fun drawCopyGrid(canvas: Canvas, c: EditorController, scale: Float) {
        if (!c.copyGridOn) return
        val g = c.copyGridOnCanvas()
        val cols = c.copyGridCols.coerceIn(1, 26)
        val rows = c.copyGridRows.coerceIn(1, 50)
        // A light halo under a dark line keeps the grid readable on any color.
        for (pass in 0..1) {
            copyGridPaint.color = if (pass == 0) Color.argb(150, 255, 255, 255) else Color.argb(200, 30, 30, 30)
            copyGridPaint.strokeWidth = (if (pass == 0) 3.5f else 1.4f) * density / scale
            for (i in 0..cols) {
                val x = g.left + g.width() * i / cols
                canvas.drawLine(x, g.top, x, g.bottom, copyGridPaint)
            }
            for (j in 0..rows) {
                val y = g.top + g.height() * j / rows
                canvas.drawLine(g.left, y, g.right, y, copyGridPaint)
            }
        }
        // Labels only when the squares are big enough on screen to hold them.
        if (g.width() / cols * scale < 34f * density || g.height() / rows * scale < 24f * density) return
        val text = 11f * density / scale
        cellLabelPaint.textSize = text
        cellLabelHalo.textSize = text
        cellLabelHalo.strokeWidth = 3f * density / scale
        val pad = 4f * density / scale
        for (i in 0 until cols) for (j in 0 until rows) {
            val label = "${'A' + i}${j + 1}"
            val x = g.left + g.width() * i / cols + pad
            val y = g.top + g.height() * j / rows + pad + text
            canvas.drawText(label, x, y, cellLabelHalo)
            canvas.drawText(label, x, y, cellLabelPaint)
        }
    }

    /** Grid and perspective lines, drawn in document space over the artwork. */
    private fun drawGuides(canvas: Canvas, c: EditorController, scale: Float) {
        val w = c.doc.width.toFloat()
        val h = c.doc.height.toFloat()
        if (c.gridOn) {
            linePaint.pathEffect = null
            linePaint.color = Color.argb(70, 61, 123, 255)
            linePaint.strokeWidth = 1f / scale
            val step = c.gridSize.coerceAtLeast(8).toFloat()
            var x = step
            while (x < w) { canvas.drawLine(x, 0f, x, h, linePaint); x += step }
            var y = step
            while (y < h) { canvas.drawLine(0f, y, w, y, linePaint); y += step }
        }
        if (c.perspective == PerspectiveMode.OFF) return
        val vps = c.perspectivePointsForRuler()
        linePaint.color = Color.argb(90, 233, 120, 60)
        linePaint.strokeWidth = 1f / scale
        val far = maxOf(w, h) * 3f
        for (vp in vps) {
            for (k in 0 until 24) {
                val a = Math.PI * 2 * k / 24
                canvas.drawLine(vp.x, vp.y, vp.x + (Math.cos(a) * far).toFloat(), vp.y + (Math.sin(a) * far).toFloat(), linePaint)
            }
        }
        // Horizon through the vanishing points.
        linePaint.color = Color.argb(150, 233, 120, 60)
        linePaint.strokeWidth = 1.5f / scale
        val first = vps.first()
        val last = vps.last()
        if (vps.size > 1 && kotlin.math.abs(last.x - first.x) > 1f) {
            val slope = (last.y - first.y) / (last.x - first.x)
            canvas.drawLine(-far, first.y - slope * (first.x + far), w + far, first.y + slope * (w + far - first.x), linePaint)
        } else {
            canvas.drawLine(-far, first.y, w + far, first.y, linePaint)
        }
        if (c.editGuides) {
            val r = 12f * density / scale
            for (vp in vps) {
                handlePaint.color = Color.WHITE
                canvas.drawCircle(vp.x, vp.y, r, handlePaint)
                handlePaint.color = Color.rgb(233, 120, 60)
                canvas.drawCircle(vp.x, vp.y, r * 0.6f, handlePaint)
            }
        }
    }

    private fun drawTransformBox(canvas: Canvas, c: EditorController, f: app.plume.draw.engine.FloatingTransform, scale: Float) {
        val k = f.corners()
        linePaint.color = accentColor
        linePaint.strokeWidth = 2f / scale
        val r = 9f * density / scale
        val mesh = f.mesh
        if (f.mode == app.plume.draw.engine.TransformMode.MESH && mesh != null) {
            // Mesh: the grid lines and a handle on every point.
            val n = app.plume.draw.engine.FloatingTransform.MESH_CELLS
            linePaint.strokeWidth = 1.5f / scale
            for (j in 0..n) for (i in 0..n) {
                val a = (j * (n + 1) + i) * 2
                if (i < n) canvas.drawLine(mesh[a], mesh[a + 1], mesh[a + 2], mesh[a + 3], linePaint)
                if (j < n) canvas.drawLine(mesh[a], mesh[a + 1], mesh[a + (n + 1) * 2], mesh[a + (n + 1) * 2 + 1], linePaint)
            }
            for (i in 0 until mesh.size / 2) {
                handlePaint.color = Color.WHITE
                canvas.drawCircle(mesh[i * 2], mesh[i * 2 + 1], r * 0.8f, handlePaint)
                handlePaint.color = accentColor
                canvas.drawCircle(mesh[i * 2], mesh[i * 2 + 1], r * 0.45f, handlePaint)
            }
            return
        }
        boxPath.reset()
        boxPath.moveTo(k[0], k[1]); boxPath.lineTo(k[2], k[3]); boxPath.lineTo(k[4], k[5]); boxPath.lineTo(k[6], k[7]); boxPath.close()
        canvas.drawPath(boxPath, linePaint)
        for (i in 0 until 4) {
            handlePaint.color = Color.WHITE
            canvas.drawCircle(k[i * 2], k[i * 2 + 1], r, handlePaint)
            handlePaint.color = accentColor
            canvas.drawCircle(k[i * 2], k[i * 2 + 1], r * 0.6f, handlePaint)
        }
        // Distort moves corners only: no rotation handle.
        if (f.mode == app.plume.draw.engine.TransformMode.DISTORT) return
        val rot = c.rotationHandle(f, handleRadiusDoc())
        val mx = (k[0] + k[2]) / 2f
        val my = (k[1] + k[3]) / 2f
        canvas.drawLine(mx, my, rot[0], rot[1], linePaint)
        handlePaint.color = Color.WHITE
        canvas.drawCircle(rot[0], rot[1], r * 1.1f, handlePaint)
        handlePaint.color = accentColor
        canvas.drawCircle(rot[0], rot[1], r * 0.55f, handlePaint)
    }

    /** The two ends of a gradient being adjusted, joined by a line: drag either end. */
    private fun drawGradientHandles(canvas: Canvas, c: EditorController, scale: Float) {
        val r = 10f * density / scale
        linePaint.color = Color.WHITE
        linePaint.strokeWidth = 4f * density / scale
        canvas.drawLine(c.gradientStartX, c.gradientStartY, c.gradientEndX, c.gradientEndY, linePaint)
        linePaint.color = accentColor
        linePaint.strokeWidth = 2f * density / scale
        canvas.drawLine(c.gradientStartX, c.gradientStartY, c.gradientEndX, c.gradientEndY, linePaint)
        // Each end shows the color it starts or ends with.
        val endColor = if (c.gradientMode == GradientMode.TWO_COLORS) c.secondaryColor else Color.WHITE
        for ((x, y, col) in listOf(
            Triple(c.gradientStartX, c.gradientStartY, c.primaryColor),
            Triple(c.gradientEndX, c.gradientEndY, endColor),
        )) {
            handlePaint.color = accentColor
            canvas.drawCircle(x, y, r * 1.25f, handlePaint)
            handlePaint.color = Color.WHITE
            canvas.drawCircle(x, y, r, handlePaint)
            handlePaint.color = col or 0xFF000000.toInt()
            canvas.drawCircle(x, y, r * 0.7f, handlePaint)
        }
    }

    /** 24dp touch radius expressed in document pixels. */
    private fun handleRadiusDoc(): Float = 24f * density / currentScale()

    // ---------------- input ----------------
    private val slop = 8f * density
    private var downX = 0f
    private var downY = 0f
    private var lastShapeX = 0f
    private var lastShapeY = 0f
    private var lastButtons = 0
    private var picking = false

    /** Holding still right after touching down picks a color (setting: hold for eyedropper). */
    private val holdPickRunnable = Runnable {
        val c = controller ?: return@Runnable
        if (mode == Mode.DRAW && !picking) {
            picking = true
            toDoc(downX, downY)
            c.beginHoldPick(pt[0], pt[1])
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }
    }

    /** Holding still at the end of a stroke snaps it to a clean shape (setting: hold to shape). */
    private val shapeRunnable = Runnable {
        val c = controller ?: return@Runnable
        if (mode == Mode.DRAW && !picking && c.trySnapShape()) {
            performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    private fun cancelHolds() {
        removeCallbacks(holdPickRunnable)
        removeCallbacks(shapeRunnable)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                hoverX = event.x; hoverY = event.y
                if (isStylus(event, 0)) lastStylusSeen = SystemClock.uptimeMillis()
            }
            MotionEvent.ACTION_HOVER_EXIT -> { hoverX = -1f; hoverY = -1f }
        }
        checkPenButton(event)
        invalidate()
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_BUTTON_PRESS || event.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE) {
            checkPenButton(event)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    /** Reacts to the S Pen side button being pressed while the pen hovers (not while drawing). */
    private fun checkPenButton(e: MotionEvent) {
        val c = controller ?: return
        if (!isStylus(e, 0)) return
        val buttons = e.buttonState
        val pressedNow = buttons and MotionEvent.BUTTON_STYLUS_PRIMARY != 0
        val wasPressed = lastButtons and MotionEvent.BUTTON_STYLUS_PRIMARY != 0
        lastButtons = buttons
        if (!pressedNow || wasPressed || mode == Mode.DRAW) return
        when (AppSettings.penButton) {
            PenButtonAction.TOGGLE_ERASER -> c.toggleEraser()
            PenButtonAction.UNDO -> c.undo()
            else -> Unit // The hold actions apply when the pen touches the screen.
        }
    }

    private fun isStylus(e: MotionEvent, index: Int): Boolean {
        val t = e.getToolType(index)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    /** A finger contact that is probably the side of the hand. */
    private fun isPalm(e: MotionEvent, index: Int): Boolean {
        if (!AppSettings.palmRejection || isStylus(e, index)) return false
        val bigContact = e.getTouchMajor(index) / pxPerMm > 18f
        val penNearby = SystemClock.uptimeMillis() - lastStylusSeen < 600
        return bigContact || penNearby
    }

    private fun noteStylus(c: EditorController) {
        lastStylusSeen = SystemClock.uptimeMillis()
        if (AppSettings.onStylusSeen()) c.showHud(HudKind.INFO, R.string.hud_stylus_only_auto)
    }

    private fun pressureOf(e: MotionEvent, index: Int, historical: Int = -1): Float {
        if (!isStylus(e, index)) return 1f
        val p = if (historical >= 0) e.getHistoricalPressure(index, historical) else e.getPressure(index)
        return AppSettings.curvedPressure(p).coerceIn(0.02f, 1f)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val c = controller ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                hoverX = -1f
                gestureMaxPointers = 1
                ignoringPalm = false
                picking = false
                val stylus = isStylus(e, 0)
                if (stylus) noteStylus(c)
                when {
                    !stylus && AppSettings.stylusOnly -> beginPan(e)
                    isPalm(e, 0) -> { ignoringPalm = true; mode = Mode.NONE }
                    else -> startDrawing(e, 0, stylus)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                gestureMaxPointers = maxOf(gestureMaxPointers, e.pointerCount)
                val newIsStylus = isStylus(e, idx)
                if (newIsStylus) noteStylus(c)
                when {
                    ignoringPalm && newIsStylus -> { ignoringPalm = false; startDrawing(e, idx, true) }
                    ignoringPalm -> Unit // more of the hand: keep ignoring
                    mode == Mode.DRAW && drawIsStylus && !newIsStylus -> Unit // palm while drawing: ignore
                    mode == Mode.DRAW && !drawIsStylus && isPalm(e, idx) -> {
                        cancelHolds(); endPicking(c)
                        c.pointerCancel()
                        mode = Mode.NONE
                        ignoringPalm = true
                    }
                    mode == Mode.DRAW && !drawIsStylus && newIsStylus -> {
                        // The first touch was the palm; the stylus is the real input.
                        cancelHolds(); endPicking(c)
                        c.pointerCancel()
                        startDrawing(e, idx, true)
                    }
                    mode == Mode.DRAW -> {
                        // Second finger: this is a gesture. Very short strokes were accidental.
                        cancelHolds()
                        if (picking) endPicking(c)
                        else if (SystemClock.uptimeMillis() - drawStartTime < 300) c.pointerCancel()
                        else {
                            val i = e.findPointerIndex(drawPointerId)
                            if (i >= 0) { toDoc(e.getX(i), e.getY(i)); c.pointerUp(pt[0], pt[1]) }
                        }
                        restoreEraserSwitch(c)
                        beginGesture(e)
                    }
                    else -> beginGesture(e)
                }
            }
            MotionEvent.ACTION_MOVE -> when (mode) {
                Mode.DRAW -> {
                    val i = e.findPointerIndex(drawPointerId)
                    if (i >= 0 && !drawIsStylus && isPalm(e, i)) {
                        // The contact grew into a palm: drop the stroke.
                        cancelHolds(); endPicking(c)
                        c.pointerCancel()
                        mode = Mode.NONE
                        ignoringPalm = true
                    } else if (i >= 0 && picking) {
                        downX = e.getX(i); downY = e.getY(i)
                        toDoc(e.getX(i), e.getY(i))
                        c.holdPickAt(pt[0], pt[1])
                        invalidate()
                    } else if (i >= 0) {
                        if (drawIsStylus) lastStylusSeen = SystemClock.uptimeMillis()
                        val x = e.getX(i)
                        val y = e.getY(i)
                        if (kotlin.math.hypot(x - downX, y - downY) > slop) removeCallbacks(holdPickRunnable)
                        if (AppSettings.holdShape && c.tool == Tool.BRUSH &&
                            kotlin.math.hypot(x - lastShapeX, y - lastShapeY) > 1.5f * density
                        ) {
                            lastShapeX = x; lastShapeY = y
                            removeCallbacks(shapeRunnable)
                            postDelayed(shapeRunnable, 600)
                        }
                        for (h in 0 until e.historySize) {
                            toDoc(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                            c.pointerMove(pt[0], pt[1], pressureOf(e, i, h))
                        }
                        toDoc(x, y)
                        c.pointerMove(pt[0], pt[1], pressureOf(e, i))
                    }
                }
                Mode.GESTURE -> updateGesture(e)
                Mode.NONE -> Unit
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (mode == Mode.GESTURE) {
                    // Re-anchor with the pointers that remain.
                    beginGesture(e, excludeIndex = e.actionIndex)
                } else if (mode == Mode.DRAW && e.getPointerId(e.actionIndex) == drawPointerId) {
                    finishDraw(c, e.getX(e.actionIndex), e.getY(e.actionIndex))
                    mode = Mode.NONE
                }
            }
            MotionEvent.ACTION_UP -> {
                when (mode) {
                    Mode.DRAW -> finishDraw(c, e.x, e.y)
                    Mode.GESTURE -> {
                        val quick = SystemClock.uptimeMillis() - gestureStartTime < 250 && gestureTravel < 24f * density
                        if (quick && gestureMaxPointers == 2) c.undo()
                        if (quick && gestureMaxPointers == 3) c.redo()
                    }
                    Mode.NONE -> Unit
                }
                if (drawIsStylus) lastStylusSeen = SystemClock.uptimeMillis()
                mode = Mode.NONE
                drawPointerId = -1
                ignoringPalm = false
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelHolds()
                endPicking(c)
                if (mode == Mode.DRAW) c.pointerCancel()
                restoreEraserSwitch(c)
                mode = Mode.NONE
                drawPointerId = -1
            }
        }
        return true
    }

    private fun finishDraw(c: EditorController, x: Float, y: Float) {
        cancelHolds()
        if (picking) {
            endPicking(c)
        } else {
            toDoc(x, y)
            c.pointerUp(pt[0], pt[1])
        }
        restoreEraserSwitch(c)
    }

    private fun endPicking(c: EditorController) {
        if (!picking) return
        picking = false
        c.endHoldPick()
        invalidate()
    }

    private fun startDrawing(e: MotionEvent, index: Int, stylus: Boolean) {
        val c = controller ?: return
        val penButtonHeld = stylus && e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0
        lastButtons = e.buttonState
        // The stylus eraser end, or the pen button when set to "hold to erase", erases for this stroke only.
        val eraseNow = e.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER ||
            (penButtonHeld && AppSettings.penButton == PenButtonAction.HOLD_ERASER)
        if (eraseNow && c.tool != Tool.ERASER) {
            toolBeforeEraser = c.tool
            c.selectTool(Tool.ERASER)
            switchedToEraser = true
        }
        drawPointerId = e.getPointerId(index)
        drawIsStylus = stylus
        drawStartTime = SystemClock.uptimeMillis()
        downX = e.getX(index); downY = e.getY(index)
        lastShapeX = downX; lastShapeY = downY
        mode = Mode.DRAW
        if (penButtonHeld && AppSettings.penButton == PenButtonAction.HOLD_EYEDROPPER) {
            // Pen button held: this touch only picks colors.
            picking = true
            toDoc(downX, downY)
            c.holdPickAt(pt[0], pt[1])
            return
        }
        toDoc(downX, downY)
        mode = if (c.pointerDown(pt[0], pt[1], pressureOf(e, index), handleRadiusDoc())) Mode.DRAW else Mode.NONE
        if (mode == Mode.NONE) restoreEraserSwitch(c)
        else if (AppSettings.holdEyedropper && (c.tool == Tool.BRUSH || c.tool == Tool.ERASER) && !c.editGuides) {
            postDelayed(holdPickRunnable, 500)
        }
    }

    private fun restoreEraserSwitch(c: EditorController) {
        if (switchedToEraser) {
            switchedToEraser = false
            toolBeforeEraser?.let { c.selectTool(it) }
            toolBeforeEraser = null
        }
    }

    private fun beginPan(e: MotionEvent) {
        mode = Mode.GESTURE
        gestureStartTime = SystemClock.uptimeMillis()
        gestureTravel = 0f
        gestureStartRawX = e.x
        gestureStartRawY = e.y
        panLastX = e.x
        panLastY = e.y
        startFocalX = e.x
        startFocalY = e.y
        startSpan = 0f
    }

    private fun beginGesture(e: MotionEvent, excludeIndex: Int = -1) {
        val wasGesture = mode == Mode.GESTURE
        mode = Mode.GESTURE
        if (!wasGesture) {
            gestureStartTime = SystemClock.uptimeMillis()
            gestureTravel = 0f
        }
        val idx = (0 until e.pointerCount).filter { it != excludeIndex }
        if (idx.isEmpty()) return
        startMatrix.set(viewMatrix)
        if (idx.size == 1) {
            panLastX = e.getX(idx[0]); panLastY = e.getY(idx[0])
            startFocalX = panLastX; startFocalY = panLastY
            startSpan = 0f
            return
        }
        val a = idx[0]
        val b = idx[1]
        startFocalX = (e.getX(a) + e.getX(b)) / 2f
        startFocalY = (e.getY(a) + e.getY(b)) / 2f
        gestureStartRawX = startFocalX
        gestureStartRawY = startFocalY
        startSpan = hypot(e.getX(b) - e.getX(a), e.getY(b) - e.getY(a)).coerceAtLeast(1f)
        startAngle = Math.toDegrees(atan2((e.getY(b) - e.getY(a)).toDouble(), (e.getX(b) - e.getX(a)).toDouble())).toFloat()
    }

    private fun updateGesture(e: MotionEvent) {
        val sign = if (flipped) -1f else 1f
        if (e.pointerCount < 2 || startSpan == 0f) {
            val dx = e.x - panLastX
            val dy = e.y - panLastY
            panLastX = e.x; panLastY = e.y
            gestureTravel = maxOf(gestureTravel, hypot(e.x - startFocalX, e.y - startFocalY))
            viewMatrix.postTranslate(dx * sign, dy)
        } else {
            val fx = (e.getX(0) + e.getX(1)) / 2f
            val fy = (e.getY(0) + e.getY(1)) / 2f
            val span = hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0))
            val angle = Math.toDegrees(atan2((e.getY(1) - e.getY(0)).toDouble(), (e.getX(1) - e.getX(0)).toDouble())).toFloat()
            gestureTravel = maxOf(gestureTravel, hypot(fx - gestureStartRawX, fy - gestureStartRawY), abs(span - startSpan))

            viewMatrix.set(startMatrix)
            val vfx = if (flipped) width - fx else fx
            val vsx = if (flipped) width - startFocalX else startFocalX
            viewMatrix.postTranslate(vfx - vsx, fy - startFocalY)
            val startScale = run { val v = FloatArray(9); startMatrix.getValues(v); hypot(v[Matrix.MSCALE_X], v[Matrix.MSKEW_Y]) }
            val targetScale = (startScale * span / startSpan).coerceIn(0.05f, 64f)
            viewMatrix.postScale(targetScale / startScale, targetScale / startScale, vfx, fy)
            var rot = (angle - startAngle) * sign
            // Snap near-straight rotations so the canvas is easy to level again.
            val total = normalize(currentRotationOf(startMatrix) + rot)
            if (abs(total) < 4f) rot -= total
            viewMatrix.postRotate(rot, vfx, fy)
        }
        notifyViewChanged()
        invalidate()
    }

    private fun currentRotationOf(m: Matrix): Float {
        val v = FloatArray(9)
        m.getValues(v)
        return Math.toDegrees(atan2(v[Matrix.MSKEW_Y].toDouble(), v[Matrix.MSCALE_X].toDouble())).toFloat()
    }

    private fun normalize(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }
}
