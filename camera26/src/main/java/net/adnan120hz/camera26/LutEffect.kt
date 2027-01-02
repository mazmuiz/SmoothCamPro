package net.adnan120hz.camera26

import android.content.Context
import android.content.SharedPreferences
import android.graphics.SurfaceTexture
import android.opengl.*
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.camera.core.*
import androidx.core.util.Consumer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor

/** LUT .cube pilihan pengguna, diterapkan langsung ke preview dan rekaman video. */
class LutEffect private constructor(private val gl: LutProcessor) : CameraEffect(
    PREVIEW or VIDEO_CAPTURE, gl.executor, gl, Consumer<Throwable> { }
) {
    fun release() = gl.release()

    companion object {
        /** null bila tidak ada LUT aktif atau GPU gagal disiapkan. */
        fun create(context: Context): LutEffect? {
            if (AiLut.prefs(context).getString("lut", null) == null) return null
            val processor = LutProcessor(context.applicationContext)
            return if (processor.start()) LutEffect(processor) else { processor.release(); null }
        }
    }
}

private class LutProcessor(private val context: Context) : SurfaceProcessor {
    private val thread = HandlerThread("lut-gl").apply { start() }
    private val handler = Handler(thread.looper)
    val executor = Executor { handler.post(it) }

    private var display = EGL14.EGL_NO_DISPLAY
    private var eglContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var pbuffer = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var cameraTex = 0
    private var lutTex = 0
    private var size = 0
    private var strength = 1f
    private var released = false
    private var inputs = 0
    private val outputs = HashMap<SurfaceOutput, EGLSurface>()
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
        .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "lut" || key == "lut_strength") handler.post { if (!released) loadLut() }
    }

    fun start(): Boolean {
        val done = java.util.concurrent.CountDownLatch(1)
        var ok = false
        handler.post {
            ok = runCatching { initGl(); loadLut() }.isSuccess
            done.countDown()
        }
        done.await(2, java.util.concurrent.TimeUnit.SECONDS)
        if (ok) AiLut.prefs(context).registerOnSharedPreferenceChangeListener(prefsListener)
        return ok
    }

    private fun initGl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1))
        val attrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            0x3142 /* EGL_RECORDABLE_ANDROID */, 1, EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) && count[0] > 0)
        config = configs[0]
        eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        pbuffer = EGL14.eglCreatePbufferSurface(display, config,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, pbuffer, pbuffer, eglContext))
        program = GLES20.glCreateProgram()
        for ((type, source) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            GLES20.glAttachShader(program, shader)
        }
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE)
        val tex = IntArray(2)
        GLES20.glGenTextures(2, tex, 0)
        cameraTex = tex[0]
        lutTex = tex[1]
        setup(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTex)
        setup(GLES20.GL_TEXTURE_2D, lutTex)
    }

    private fun setup(target: Int, id: Int) {
        GLES20.glBindTexture(target, id)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    /** Muat LUT aktif ke tekstur (lebar n*n, tinggi n). LUT > 33 diperkecil. */
    private fun loadLut() {
        size = 0
        strength = AiLut.strength(context).coerceIn(0f, 1f)
        val name = AiLut.prefs(context).getString("lut", null) ?: return
        runCatching {
            var src = 0
            val data = ArrayList<Float>()
            File(AiLut.lutDir(context), name).forEachLine { line ->
                val t = line.trim().split(Regex("\\s+"))
                if (t[0] == "LUT_3D_SIZE") src = t[1].toInt()
                else if (t.size == 3 && t[0].toFloatOrNull() != null) t.forEach { data.add(it.toFloat()) }
            }
            require(src in 2..65 && data.size == src * src * src * 3)
            val n = minOf(src, 33)
            fun at(i: Int) = (i * (src - 1f) / (n - 1)).toInt()
            val pixels = ByteBuffer.allocateDirect(n * n * n * 4)
            for (g in 0 until n) for (b in 0 until n) for (r in 0 until n) {
                val i = ((at(b) * src + at(g)) * src + at(r)) * 3
                for (k in 0..2) pixels.put((data[i + k].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte())
                pixels.put(255.toByte())
            }
            pixels.position(0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n * n, n, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            size = n
        }
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (released) { request.willNotProvideSurface(); return }
        inputs++
        val texture = SurfaceTexture(cameraTex)
        texture.setDefaultBufferSize(request.resolution.width, request.resolution.height)
        val surface = Surface(texture)
        texture.setOnFrameAvailableListener({ draw(it) }, handler)
        request.provideSurface(surface, executor) {
            texture.setOnFrameAvailableListener(null)
            texture.release()
            surface.release()
            inputs--
            quitIfDone()
        }
    }

    override fun onOutputSurface(output: SurfaceOutput) {
        if (released) { output.close(); return }
        val surface = output.getSurface(executor) {
            output.close()
            outputs.remove(output)?.let { egl -> if (!released) EGL14.eglDestroySurface(display, egl) }
        }
        val egl = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (egl != null && egl != EGL14.EGL_NO_SURFACE) outputs[output] = egl
    }

    private fun draw(texture: SurfaceTexture) {
        if (released) return
        runCatching {
            EGL14.eglMakeCurrent(display, pbuffer, pbuffer, eglContext)
            texture.updateTexImage()
            val input = FloatArray(16)
            val matrix = FloatArray(16)
            texture.getTransformMatrix(input)
            for ((output, egl) in outputs) {
                output.updateTransformMatrix(matrix, input)
                if (!EGL14.eglMakeCurrent(display, egl, egl, eglContext)) continue
                GLES20.glViewport(0, 0, output.size.width, output.size.height)
                GLES20.glUseProgram(program)
                val position = GLES20.glGetAttribLocation(program, "aPos")
                GLES20.glEnableVertexAttribArray(position)
                GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
                GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMatrix"), 1, false, matrix, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uCamera"), 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLut"), 1)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSize"), size.toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uStrength"), if (size > 0) strength else 0f)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                EGLExt.eglPresentationTimeANDROID(display, egl, texture.timestamp)
                EGL14.eglSwapBuffers(display, egl)
            }
        }
    }

    fun release() {
        AiLut.prefs(context).unregisterOnSharedPreferenceChangeListener(prefsListener)
        handler.post {
            if (released) return@post
            released = true
            outputs.forEach { (output, egl) -> EGL14.eglDestroySurface(display, egl); output.close() }
            outputs.clear()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbuffer)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            quitIfDone()
        }
    }

    private fun quitIfDone() {
        if (released && inputs == 0) thread.quitSafely()
    }

    private companion object {
        const val VERTEX = """
            attribute vec4 aPos;
            uniform mat4 uMatrix;
            varying vec2 vUv;
            void main() {
                gl_Position = aPos;
                vUv = (uMatrix * vec4(aPos.xy * 0.5 + 0.5, 0.0, 1.0)).xy;
            }
        """
        const val FRAGMENT = """#extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            varying vec2 vUv;
            uniform samplerExternalOES uCamera;
            uniform sampler2D uLut;
            uniform float uSize;
            uniform float uStrength;
            vec3 slice(vec3 c, float b) {
                float n = uSize;
                vec2 uv = vec2((b * n + c.r * (n - 1.0) + 0.5) / (n * n), (c.g * (n - 1.0) + 0.5) / n);
                return texture2D(uLut, uv).rgb;
            }
            void main() {
                vec3 c = texture2D(uCamera, vUv).rgb;
                if (uStrength <= 0.0) { gl_FragColor = vec4(c, 1.0); return; }
                float b = c.b * (uSize - 1.0);
                float low = floor(b);
                vec3 graded = mix(slice(c, low), slice(c, min(low + 1.0, uSize - 1.0)), b - low);
                gl_FragColor = vec4(mix(c, graded, uStrength), 1.0);
            }
        """
    }
}
