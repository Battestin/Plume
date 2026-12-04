package app.plume.draw.ui.editor.gpu

import android.graphics.Bitmap
import android.graphics.Rect
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Composites the layers on the GPU (OpenGL ES 3.0) and shows the result on screen.
 *
 * The CPU keeps the layers as bitmaps, as before; this renderer keeps a texture copy of each
 * layer (and of each mask) and only receives the parts that changed. Every frame it blends the
 * changed area of the stack into one "art" texture, with the same rules as the CPU compositor:
 * masks first, then clipping groups (each clipping layer limited by its base), then the 17 blend
 * modes with each layer's opacity. Only the art texture is then drawn on screen with the view's
 * zoom, rotation and mirror, over the transparency checkerboard.
 *
 * All GL work happens on the GLSurfaceView's thread. The main thread only posts [Op]s: copies
 * of the changed pixels, and the list of layers to blend.
 */
class GlArtRenderer : GLSurfaceView.Renderer {

    /** Work posted by the main thread, done in order on the GL thread. */
    sealed interface Op {
        /** A new artwork size: forget every texture and start over. */
        class Reset(val width: Int, val height: Int) : Op
        /** Pixels for a layer ([mask] false) or its mask, placed at ([x], [y]). [pixels] is a private copy. */
        class Upload(val id: Long, val mask: Boolean, val x: Int, val y: Int, val pixels: Bitmap) : Op
        /** The layer (or only its mask) is gone. */
        class Delete(val id: Long, val maskOnly: Boolean) : Op
        /** Blend [stack] (bottom first) inside [rect] into the art texture. */
        class Composite(val rect: Rect, val stack: List<LayerState>) : Op
    }

    /** What the compositor needs to know about one layer. */
    class LayerState(
        val id: Long,
        val visible: Boolean,
        val opacity: Float,
        val mode: Int,
        val clipping: Boolean,
        val hasMask: Boolean,
    )

    interface Listener {
        /** The GPU cannot be used (too old, out of memory, an error): go back to the CPU path. */
        fun onGpuFailed()
        /** The GL context was recreated: every texture must be sent again. */
        fun onGpuLostTextures()
    }

    var listener: Listener? = null
    private val main = Handler(Looper.getMainLooper())
    private val ops = ConcurrentLinkedQueue<Op>()

    @Volatile var failed = false
        private set

    // ---- what to show, set from the main thread
    private val viewLock = Any()
    private val viewValues = FloatArray(9).also { it[0] = 1f; it[4] = 1f; it[8] = 1f }
    private var viewFlipped = false
    private var viewScale = 1f
    private var background = 0xFF1A1B1F.toInt()

    /** Queues [op]; [GLSurfaceView.requestRender] must follow. */
    fun post(op: Op) {
        if (failed) { (op as? Op.Upload)?.pixels?.recycle(); return }
        ops.add(op)
    }

    /** The view's matrix (document to view pixels), mirror, zoom and background color. */
    fun setView(values: FloatArray, flipped: Boolean, scale: Float, backgroundColor: Int) {
        synchronized(viewLock) {
            System.arraycopy(values, 0, viewValues, 0, 9)
            viewFlipped = flipped
            viewScale = scale
            background = backgroundColor
        }
    }

    // ---- GL state (GL thread only)
    private var contexts = 0
    private var docW = 0
    private var docH = 0
    private var surfaceW = 1
    private var surfaceH = 1
    private val color = HashMap<Long, Int>()
    private val masks = HashMap<Long, Int>()
    /** Art (shown on screen, with mipmaps), its partner for blending, and two for clipping groups. */
    private val tex = IntArray(4)
    private val fbo = IntArray(4)
    private var artLevels = 1
    private var mipsStale = true
    private var dummy = 0
    private var blendProgram = 0
    private var showProgram = 0
    private var quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        contexts++
        // A new context: every texture of the old one is gone.
        color.clear(); masks.clear()
        tex.fill(0); fbo.fill(0)
        docW = 0; docH = 0
        try {
            blendProgram = program(VERTEX_FULL, FRAGMENT_BLEND)
            showProgram = program(VERTEX_SHOW, FRAGMENT_SHOW)
            dummy = newTexture(1, 1, 1)
        } catch (e: Exception) {
            fail("shaders: ${e.message}")
            return
        }
        if (contexts > 1) {
            // Work posted for the old context refers to textures that no longer exist.
            while (true) { val op = ops.poll() ?: break; (op as? Op.Upload)?.pixels?.recycle() }
            main.post { listener?.onGpuLostTextures() }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(1)
        surfaceH = height.coerceAtLeast(1)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (failed) { glClearColor(0f, 0f, 0f, 1f); glClear(GL_COLOR_BUFFER_BIT); return }
        try {
            while (true) {
                val op = ops.poll() ?: break
                when (op) {
                    is Op.Reset -> reset(op.width, op.height)
                    is Op.Upload -> upload(op)
                    is Op.Delete -> delete(op)
                    is Op.Composite -> composite(op.rect, op.stack)
                }
                if (failed) return
            }
            show()
            val err = glGetError()
            if (err == GL_OUT_OF_MEMORY) fail("out of memory")
        } catch (e: Throwable) {
            fail(e.toString())
        }
    }

    private fun fail(why: String) {
        if (failed) return
        failed = true
        Log.w("Plume", "GPU compositing off: $why")
        while (true) { val op = ops.poll() ?: break; (op as? Op.Upload)?.pixels?.recycle() }
        main.post { listener?.onGpuFailed() }
    }

    // ---------------- textures

    private fun newTexture(w: Int, h: Int, levels: Int): Int {
        val ids = IntArray(1)
        glGenTextures(1, ids, 0)
        glBindTexture(GL_TEXTURE_2D, ids[0])
        glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, w, h)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, levels - 1)
        return ids[0]
    }

    private fun newTarget(i: Int, levels: Int) {
        tex[i] = newTexture(docW, docH, levels)
        val ids = IntArray(1)
        glGenFramebuffers(1, ids, 0)
        fbo[i] = ids[0]
        glBindFramebuffer(GL_FRAMEBUFFER, fbo[i])
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex[i], 0)
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw IllegalStateException("framebuffer")
        glDisable(GL_SCISSOR_TEST)
        glViewport(0, 0, docW, docH)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    private fun reset(w: Int, h: Int) {
        val all = (color.values + masks.values).toIntArray()
        if (all.isNotEmpty()) glDeleteTextures(all.size, all, 0)
        color.clear(); masks.clear()
        if (tex.any { it != 0 }) glDeleteTextures(4, tex.filter { it != 0 }.toIntArray().copyOf(4), 0)
        if (fbo.any { it != 0 }) glDeleteFramebuffers(4, fbo.filter { it != 0 }.toIntArray().copyOf(4), 0)
        tex.fill(0); fbo.fill(0)
        val max = IntArray(1)
        glGetIntegerv(GL_MAX_TEXTURE_SIZE, max, 0)
        if (w > max[0] || h > max[0]) { fail("canvas larger than ${max[0]} px"); return }
        docW = w; docH = h
        artLevels = 1 + (31 - Integer.numberOfLeadingZeros(maxOf(w, h)))
        newTarget(0, artLevels)
        newTarget(1, 1)
        mipsStale = true
    }

    /** The two textures for clipping groups, made only when a clipping layer appears. */
    private fun ensureGroupTargets() {
        if (tex[2] == 0) newTarget(2, 1)
        if (tex[3] == 0) newTarget(3, 1)
    }

    private fun upload(op: Op.Upload) {
        try {
            if (docW == 0) return
            val map = if (op.mask) masks else color
            val t = map.getOrPut(op.id) { newTexture(docW, docH, 1) }
            glBindTexture(GL_TEXTURE_2D, t)
            GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, op.x, op.y, op.pixels)
        } finally {
            op.pixels.recycle()
        }
    }

    private fun delete(op: Op.Delete) {
        masks.remove(op.id)?.let { glDeleteTextures(1, intArrayOf(it), 0) }
        if (!op.maskOnly) color.remove(op.id)?.let { glDeleteTextures(1, intArrayOf(it), 0) }
    }

    // ---------------- blending

    private fun bind(unit: Int, texture: Int) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, if (texture != 0) texture else dummy)
    }

    /**
     * Draws into [target] (scissored to the current rectangle): [src] (with its [srcMask],
     * limited by the base's alpha when clipping), blended over [dst] with [mode] and [opacity].
     */
    private fun blendPass(target: Int, src: Int, srcMask: Int, base: Int, baseMask: Int, dst: Int, mode: Int, opacity: Float) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo[target])
        glUseProgram(blendProgram)
        bind(0, src); bind(1, srcMask); bind(2, base); bind(3, baseMask); bind(4, tex[dst])
        glUniform1i(glGetUniformLocation(blendProgram, "uHasSrcMask"), if (srcMask != 0) 1 else 0)
        glUniform1i(glGetUniformLocation(blendProgram, "uHasBase"), if (base != 0) 1 else 0)
        glUniform1i(glGetUniformLocation(blendProgram, "uHasBaseMask"), if (baseMask != 0) 1 else 0)
        glUniform1i(glGetUniformLocation(blendProgram, "uMode"), mode)
        glUniform1f(glGetUniformLocation(blendProgram, "uOpacity"), opacity)
        glDrawArrays(GL_TRIANGLES, 0, 3)
    }

    private fun clearTarget(target: Int) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo[target])
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    private fun composite(rect: Rect, stack: List<LayerState>) {
        if (docW == 0) return
        val r = Rect(rect)
        if (!r.intersect(0, 0, docW, docH)) return
        if (stack.any { it.clipping }) ensureGroupTargets()

        glDisable(GL_BLEND)
        glViewport(0, 0, docW, docH)
        glEnable(GL_SCISSOR_TEST)
        // Texture rows are stored top first, and gl_FragCoord.y counts rows the same way,
        // so the document's rectangle is used as it is.
        glScissor(r.left, r.top, r.width(), r.height())
        glUseProgram(blendProgram)
        for ((i, name) in listOf("uSrc", "uSrcMask", "uBase", "uBaseMask", "uDst").withIndex()) {
            glUniform1i(glGetUniformLocation(blendProgram, name), i)
        }

        var acc = 0
        var other = 1
        clearTarget(acc)
        var i = 0
        while (i < stack.size) {
            val base = stack[i]
            var j = i + 1
            while (j < stack.size && stack[j].clipping) j++
            val baseTex = color[base.id] ?: 0
            if (base.visible && baseTex != 0) {
                val baseMask = if (base.hasMask) masks[base.id] ?: 0 else 0
                val clips = (i + 1 until j).map { stack[it] }.filter { it.visible && (color[it.id] ?: 0) != 0 }
                if (clips.isEmpty()) {
                    blendPass(other, baseTex, baseMask, 0, 0, acc, base.mode, base.opacity)
                } else {
                    // The group: the base, then each clipping layer limited to the base's pixels.
                    var g = 2
                    var gOther = 3
                    clearTarget(g)
                    blendPass(gOther, baseTex, baseMask, 0, 0, g, 0, 1f)
                    run { val t = g; g = gOther; gOther = t }
                    for (cl in clips) {
                        val clMask = if (cl.hasMask) masks[cl.id] ?: 0 else 0
                        blendPass(gOther, color[cl.id] ?: 0, clMask, baseTex, baseMask, g, cl.mode, cl.opacity)
                        val t = g; g = gOther; gOther = t
                    }
                    blendPass(other, tex[g], 0, 0, 0, acc, base.mode, base.opacity)
                }
                val t = acc; acc = other; other = t
            }
            i = j
        }
        if (acc != 0) {
            // The result must end in the art texture (0), which is what the screen shows.
            glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo[acc])
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo[0])
            glBlitFramebuffer(r.left, r.top, r.right, r.bottom, r.left, r.top, r.right, r.bottom, GL_COLOR_BUFFER_BIT, GL_NEAREST)
        }
        glDisable(GL_SCISSOR_TEST)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        mipsStale = true
    }

    // ---------------- showing

    private fun show() {
        val v = FloatArray(9)
        val flipped: Boolean
        val scale: Float
        val bg: Int
        synchronized(viewLock) {
            System.arraycopy(viewValues, 0, v, 0, 9)
            flipped = viewFlipped
            scale = viewScale
            bg = background
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glDisable(GL_SCISSOR_TEST)
        glViewport(0, 0, surfaceW, surfaceH)
        glClearColor(((bg shr 16) and 255) / 255f, ((bg shr 8) and 255) / 255f, (bg and 255) / 255f, 1f)
        glClear(GL_COLOR_BUFFER_BIT)
        if (docW == 0 || tex[0] == 0) return

        // Document pixels to clip space: the view's matrix, the mirror, then -1..1 with y up.
        val f = if (flipped) -1f else 1f
        val w = surfaceW.toFloat()
        val h = surfaceH.toFloat()
        val m = floatArrayOf(
            f * 2f * v[0] / w, -2f * v[3] / h, 0f,
            f * 2f * v[1] / w, -2f * v[4] / h, 0f,
            f * (2f * v[2] / w - 1f), 1f - 2f * v[5] / h, 1f,
        )
        glUseProgram(showProgram)
        glUniformMatrix3fv(glGetUniformLocation(showProgram, "uM"), 1, false, m, 0)
        glUniform2f(glGetUniformLocation(showProgram, "uSize"), docW.toFloat(), docH.toFloat())
        glUniform1i(glGetUniformLocation(showProgram, "uArt"), 0)
        val aPos = glGetAttribLocation(showProgram, "aPos")
        glEnableVertexAttribArray(aPos)

        // The paper's shadow, like the CPU view: a plain translucent rectangle, a little lower.
        val sh = 6f / scale.coerceAtLeast(0.0001f)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUniform1i(glGetUniformLocation(showProgram, "uMode"), 0)
        glUniform4f(glGetUniformLocation(showProgram, "uColor"), 0f, 0f, 0f, 90f / 255f)
        drawRect(aPos, sh * 0.3f, sh, docW + sh * 0.3f, docH + sh)
        glDisable(GL_BLEND)

        // The artwork over the checkerboard. Sharp pixels when zoomed in, smooth (mipmapped) when zoomed out.
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, tex[0])
        when {
            scale >= 2f -> {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
            }
            scale < 1f && artLevels > 1 -> {
                if (mipsStale) { glGenerateMipmap(GL_TEXTURE_2D); mipsStale = false }
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            }
            else -> {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            }
        }
        glUniform1i(glGetUniformLocation(showProgram, "uMode"), 1)
        drawRect(aPos, 0f, 0f, docW.toFloat(), docH.toFloat())
        glDisableVertexAttribArray(aPos)
        // Compositing reads the art texture with exact texel lookups, which ignore these filters.
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
    }

    private fun drawRect(aPos: Int, l: Float, t: Float, r: Float, b: Float) {
        quad.clear()
        quad.put(floatArrayOf(l, t, r, t, l, b, r, b))
        quad.position(0)
        glVertexAttribPointer(aPos, 2, GL_FLOAT, false, 0, quad)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    // ---------------- shaders

    private fun shader(type: Int, src: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src)
        glCompileShader(s)
        val ok = IntArray(1)
        glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException(glGetShaderInfoLog(s))
        return s
    }

    private fun program(vs: String, fs: String): Int {
        val p = glCreateProgram()
        glAttachShader(p, shader(GL_VERTEX_SHADER, vs))
        glAttachShader(p, shader(GL_FRAGMENT_SHADER, fs))
        glLinkProgram(p)
        val ok = IntArray(1)
        glGetProgramiv(p, GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw IllegalStateException(glGetProgramInfoLog(p))
        return p
    }

    private companion object {
        /** One triangle that covers the whole target; the scissor keeps it to the changed area. */
        const val VERTEX_FULL = """#version 300 es
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}"""

        /**
         * Premultiplied colors throughout, like Android's bitmaps. The blend formulas are the
         * W3C compositing ones, which Android's blend modes follow.
         */
        const val FRAGMENT_BLEND = """#version 300 es
precision highp float;
uniform sampler2D uSrc;
uniform sampler2D uSrcMask;
uniform sampler2D uBase;
uniform sampler2D uBaseMask;
uniform sampler2D uDst;
uniform bool uHasSrcMask;
uniform bool uHasBase;
uniform bool uHasBaseMask;
uniform int uMode;
uniform float uOpacity;
out vec4 outColor;

vec3 unpremul(vec4 c) { return c.a > 0.0 ? clamp(c.rgb / c.a, 0.0, 1.0) : vec3(0.0); }
float lum(vec3 c) { return dot(c, vec3(0.3, 0.59, 0.11)); }
vec3 clipColor(vec3 c) {
    float l = lum(c);
    float n = min(min(c.r, c.g), c.b);
    float x = max(max(c.r, c.g), c.b);
    if (n < 0.0) c = l + (c - l) * l / (l - n);
    if (x > 1.0) c = l + (c - l) * (1.0 - l) / (x - l);
    return c;
}
vec3 setLum(vec3 c, float l) { return clipColor(c + (l - lum(c))); }
float sat(vec3 c) { return max(max(c.r, c.g), c.b) - min(min(c.r, c.g), c.b); }
vec3 setSat(vec3 c, float s) {
    float mx = max(max(c.r, c.g), c.b);
    float mn = min(min(c.r, c.g), c.b);
    return mx > mn ? (c - mn) * s / (mx - mn) : vec3(0.0);
}
float dodge(float s, float d) { return d <= 0.0 ? 0.0 : (s >= 1.0 ? 1.0 : min(1.0, d / (1.0 - s))); }
float burn(float s, float d) { return d >= 1.0 ? 1.0 : (s <= 0.0 ? 0.0 : 1.0 - min(1.0, (1.0 - d) / s)); }
float hard(float s, float d) { return s <= 0.5 ? d * 2.0 * s : d + (2.0 * s - 1.0) - d * (2.0 * s - 1.0); }
float soft(float s, float d) {
    if (s <= 0.5) return d - (1.0 - 2.0 * s) * d * (1.0 - d);
    float g = d <= 0.25 ? ((16.0 * d - 12.0) * d + 4.0) * d : sqrt(d);
    return d + (2.0 * s - 1.0) * (g - d);
}

vec3 blend(vec3 s, vec3 d) {
    if (uMode == 1) return s * d;
    if (uMode == 2) return s + d - s * d;
    if (uMode == 3) return vec3(hard(d.r, s.r), hard(d.g, s.g), hard(d.b, s.b));
    if (uMode == 4) return min(s, d);
    if (uMode == 5) return max(s, d);
    if (uMode == 6) return vec3(dodge(s.r, d.r), dodge(s.g, d.g), dodge(s.b, d.b));
    if (uMode == 7) return vec3(burn(s.r, d.r), burn(s.g, d.g), burn(s.b, d.b));
    if (uMode == 8) return vec3(hard(s.r, d.r), hard(s.g, d.g), hard(s.b, d.b));
    if (uMode == 9) return vec3(soft(s.r, d.r), soft(s.g, d.g), soft(s.b, d.b));
    if (uMode == 11) return abs(s - d);
    if (uMode == 12) return s + d - 2.0 * s * d;
    if (uMode == 13) return setLum(setSat(s, sat(d)), lum(d));
    if (uMode == 14) return setLum(setSat(d, sat(s)), lum(d));
    if (uMode == 15) return setLum(s, lum(d));
    if (uMode == 16) return setLum(d, lum(s));
    return s;
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec4 s = texelFetch(uSrc, p, 0);
    if (uHasSrcMask) s *= texelFetch(uSrcMask, p, 0).a;
    if (uHasBase) {
        float ba = texelFetch(uBase, p, 0).a;
        if (uHasBaseMask) ba *= texelFetch(uBaseMask, p, 0).a;
        s *= ba;
    }
    s *= uOpacity;
    vec4 d = texelFetch(uDst, p, 0);
    if (uMode == 0) { outColor = s + d * (1.0 - s.a); return; }
    if (uMode == 10) { outColor = min(s + d, vec4(1.0)); return; }
    vec3 b = blend(unpremul(s), unpremul(d));
    outColor = vec4(s.rgb * (1.0 - d.a) + d.rgb * (1.0 - s.a) + s.a * d.a * b, s.a + d.a - s.a * d.a);
}"""

        const val VERTEX_SHOW = """#version 300 es
uniform mat3 uM;
in vec2 aPos;
out vec2 vDoc;
void main() {
    vDoc = aPos;
    vec3 p = uM * vec3(aPos, 1.0);
    gl_Position = vec4(p.xy, 0.0, 1.0);
}"""

        /** Mode 0: a plain color (the shadow). Mode 1: the art over an 8 px checkerboard. */
        const val FRAGMENT_SHOW = """#version 300 es
precision highp float;
uniform sampler2D uArt;
uniform vec2 uSize;
uniform int uMode;
uniform vec4 uColor;
in vec2 vDoc;
out vec4 outColor;
void main() {
    if (uMode == 0) { outColor = uColor; return; }
    vec2 cell = floor(vDoc / 8.0);
    float dark = mod(cell.x + cell.y, 2.0) < 0.5 ? 1.0 : 0.0;
    vec3 checker = mix(vec3(236.0), vec3(206.0), dark) / 255.0;
    vec4 a = texture(uArt, vDoc / uSize);
    outColor = vec4(a.rgb + checker * (1.0 - a.a), 1.0);
}"""
    }
}
