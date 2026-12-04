package app.plume.draw.ui.editor.gpu

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.widget.FrameLayout
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import app.plume.draw.ui.editor.CanvasView
import app.plume.draw.ui.editor.EditorController

/**
 * The canvas area: a GL surface that shows the artwork composited on the GPU, with the
 * [CanvasView] on top for touch, the cursor, guides, selection and every other overlay.
 *
 * When the GPU is off (in Settings), not available, or fails at any point, the GL surface is
 * removed and the [CanvasView] draws the CPU's image itself, exactly as before. Nothing is
 * lost on the way: the CPU always keeps every layer.
 */
class ArtSurface(context: Context) : FrameLayout(context) {

    val canvasView = CanvasView(context)

    private var gl: GLSurfaceView? = null
    private var renderer: GlArtRenderer? = null
    private var bound: EditorController? = null
    /** The artwork for which the GPU failed; it stays on the CPU until another one opens. */
    private var failedFor: EditorController? = null

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onResume(owner: LifecycleOwner) { gl?.onResume() }
        override fun onPause(owner: LifecycleOwner) { gl?.onPause() }
    }
    private var observed: LifecycleOwner? = null

    init {
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        canvasView.onPresent = { values, flipped, scale, background ->
            renderer?.setView(values, flipped, scale, background)
            gl?.requestRender()
        }
    }

    /** Shows [c], on the GPU when [wantGpu] and the device can. Safe to call on every recomposition. */
    fun bind(c: EditorController, wantGpu: Boolean) {
        if (bound !== c) {
            bound?.detachGpu()
            bound = c
            failedFor = null
        }
        val useGpu = wantGpu && failedFor !== c && !c.doc.wideColor && supportsGles3(context)
        if (useGpu && c.gpu == null) {
            val r = renderer ?: createGl()
            c.onGpuOff = { gpuOff(c) }
            canvasView.gpuDraws = true
            c.attachGpu(GpuLink(r, { gl?.requestRender() }, budget(context)))
            canvasView.invalidate()
        } else if (!useGpu && (c.gpu != null || gl != null)) {
            c.onGpuOff = null
            c.attachGpu(null)
            canvasView.gpuDraws = false
            removeGl()
            canvasView.invalidate()
        }
    }

    private fun gpuOff(c: EditorController) {
        failedFor = c
        canvasView.gpuDraws = false
        removeGl()
        canvasView.invalidate()
    }

    private fun createGl(): GlArtRenderer {
        val r = GlArtRenderer()
        r.listener = object : GlArtRenderer.Listener {
            override fun onGpuFailed() { bound?.gpuLost() }
            override fun onGpuLostTextures() { bound?.resendToGpu() }
        }
        val v = GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 0, 0)
            preserveEGLContextOnPause = true
            setRenderer(r)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            // Nothing to read here for accessibility: the canvas view on top describes the canvas.
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addView(v, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        gl = v
        renderer = r
        return r
    }

    private fun removeGl() {
        renderer?.listener = null
        gl?.let { removeView(it) }
        gl = null
        renderer = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        observed = findViewTreeLifecycleOwner()?.also { it.lifecycle.addObserver(lifecycleObserver) }
    }

    override fun onDetachedFromWindow() {
        observed?.lifecycle?.removeObserver(lifecycleObserver)
        observed = null
        bound?.detachGpu()
        bound = null
        removeGl()
        super.onDetachedFromWindow()
    }

    private companion object {
        fun supportsGles3(context: Context): Boolean {
            val am = context.getSystemService(ActivityManager::class.java) ?: return false
            return am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000
        }

        /** A quarter of the device's memory for layer textures; beyond that, the CPU path is kinder. */
        fun budget(context: Context): Long {
            val am = context.getSystemService(ActivityManager::class.java) ?: return 512L shl 20
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            return if (am.isLowRamDevice) 0L else info.totalMem / 4
        }
    }
}
