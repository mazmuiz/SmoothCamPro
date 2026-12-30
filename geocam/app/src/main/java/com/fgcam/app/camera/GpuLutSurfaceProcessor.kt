package com.fgcam.app.camera

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.camera.core.ProcessingException
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import com.fgcam.app.domain.model.Lut
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

/**
 * Pipeline LUT GPU untuk preview kamera (CameraX SurfaceProcessor, OpenGL ES 3.0).
 *
 * Alur: frame kamera (texture OES) -> shader membaca LUT 3D -> surface output preview.
 * Semua pekerjaan GL dijalankan di satu HandlerThread. Jika GL gagal, [onError] dipanggil
 * dan pemanggil menonaktifkan jalur ini (preview kembali ke monitor LUT berbasis CPU).
 */
class GpuLutSurfaceProcessor(private val onError: (Throwable) -> Unit) : SurfaceProcessor {

    private val thread = HandlerThread("fgcam-gpu-lut").apply { start() }
    private val handler = Handler(thread.looper)
    private val glExecutor = Executor { handler.post(it) }

    @Volatile private var released = false

    /** Intensitas LUT 0..1, dibaca shader setiap frame. */
    @Volatile var intensity: Float = 0.8f

    @Volatile private var gradeContrast: Float = 0f
    @Volatile private var gradeRed: Float = 1f
    @Volatile private var gradeBlue: Float = 1f

    /** Grading dasar Hybrid (sebelumnya di Media3): kontras dan keseimbangan merah/biru. Default = netral. */
    fun setGrade(contrast: Float, red: Float, blue: Float) {
        gradeContrast = contrast
        gradeRed = red
        gradeBlue = blue
    }

    // ----- state GL: hanya diakses dari thread GL -----
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var outEgl: EGLSurface = EGL14.EGL_NO_SURFACE
    private var outputOwner: SurfaceOutput? = null
    private var outW = 0
    private var outH = 0

    private var program = 0
    private var uTexMatrix = -1
    private var uTexture = -1
    private var uLut = -1
    private var uLutOn = -1
    private var uLutSize = -1
    private var uIntensity = -1
    private var uContrast = -1
    private var uBalance = -1

    private var inputTexId = 0
    private var inputTexture: SurfaceTexture? = null
    private var lutTex = 0
    private var lutSize = 0

    private val inputTransform = FloatArray(16)
    private val outputTransform = FloatArray(16)
    private val quadPos: FloatBuffer = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val quadTex: FloatBuffer = floatBuffer(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))

    /** Mengganti LUT aktif. null = tanpa grading (passthrough). Dijalankan di thread GL. */
    fun setLut(lut: Lut?) {
        if (released) return
        handler.post {
            runCatching {
                ensureEgl()
                uploadLut(lut)
            }.onFailure { reportError(it) }
        }
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (released) throw ProcessingException(IllegalStateException("GpuLutSurfaceProcessor sudah dilepas"))
        handler.post {
            try {
                ensureEgl()
                val texId = createOesTexture()
                val st = SurfaceTexture(texId)
                st.setDefaultBufferSize(request.resolution.width, request.resolution.height)
                val surface = Surface(st)
                inputTexture = st
                inputTexId = texId
                st.setOnFrameAvailableListener({ onInputFrame() }, handler)
                request.provideSurface(surface, glExecutor) {
                    // CameraX sudah selesai dengan surface ini; lepaskan sumber dayanya.
                    st.setOnFrameAvailableListener(null)
                    runCatching { st.release() }
                    runCatching { surface.release() }
                    handler.post {
                        if (inputTexture === st) inputTexture = null
                        makeCurrentSafe(pbuffer)
                        GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
                    }
                }
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (released) throw ProcessingException(IllegalStateException("GpuLutSurfaceProcessor sudah dilepas"))
        handler.post {
            try {
                ensureEgl()
                releaseOutputEgl()
                val size = surfaceOutput.size
                outW = size.width
                outH = size.height
                val nativeSurface = surfaceOutput.getSurface(glExecutor) { _ ->
                    handler.post { releaseOutputOwner(surfaceOutput) }
                }
                outEgl = EGL14.eglCreateWindowSurface(
                    display, config, nativeSurface, intArrayOf(EGL14.EGL_NONE), 0
                )
                check(outEgl != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface gagal: 0x${Integer.toHexString(EGL14.eglGetError())}" }
                outputOwner = surfaceOutput
            } catch (e: Exception) {
                reportError(e)
            }
        }
    }

    /** Melepas semua resource GL. Aman dipanggil berkali-kali. */
    fun release() {
        if (released) return
        released = true
        handler.post {
            runCatching {
                releaseOutputEgl()
                if (lutTex != 0) GLES30.glDeleteTextures(1, intArrayOf(lutTex), 0)
                lutTex = 0
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbuffer)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglTerminate(display)
                }
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            pbuffer = EGL14.EGL_NO_SURFACE
            thread.quitSafely()
        }
    }

    // ----------------------------------------------------------------- frame

    private fun onInputFrame() {
        val st = inputTexture ?: return
        try {
            makeCurrentSafe(if (outEgl != EGL14.EGL_NO_SURFACE) outEgl else pbuffer)
            st.updateTexImage()
            val owner = outputOwner ?: return
            if (outEgl == EGL14.EGL_NO_SURFACE) return
            st.getTransformMatrix(inputTransform)
            owner.updateTransformMatrix(outputTransform, inputTransform)
            GLES30.glViewport(0, 0, outW, outH)
            draw()
            EGL14.eglSwapBuffers(display, outEgl)
        } catch (e: Exception) {
            reportError(e)
        }
    }

    private fun draw() {
        GLES30.glUseProgram(program)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, inputTexId)
        GLES30.glUniform1i(uTexture, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTex)
        GLES30.glUniform1i(uLut, 1)
        GLES30.glUniform1i(uLutOn, if (lutSize > 0) 1 else 0)
        GLES30.glUniform1f(uLutSize, lutSize.toFloat())
        GLES30.glUniform1f(uIntensity, intensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(uContrast, gradeContrast)
        GLES30.glUniform3f(uBalance, gradeRed, 1f, gradeBlue)
        GLES30.glUniformMatrix4fv(uTexMatrix, 1, false, outputTransform, 0)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadPos)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 0, quadTex)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    // ----------------------------------------------------------------- setup

    private fun ensureEgl() {
        if (display != EGL14.EGL_NO_DISPLAY) return
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(d != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay gagal" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(d, version, 0, version, 1)) { "eglInitialize gagal" }

        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(d, attribs, 0, configs, 0, 1, count, 0) && count[0] > 0) {
            "eglChooseConfig gagal (OpenGL ES 3 tidak tersedia)"
        }
        val cfg = configs[0] ?: error("EGLConfig kosong")
        val ctx = EGL14.eglCreateContext(d, cfg, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(ctx != EGL14.EGL_NO_CONTEXT) { "eglCreateContext gagal" }
        val pb = EGL14.eglCreatePbufferSurface(d, cfg, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(pb != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface gagal" }

        display = d
        config = cfg
        context = ctx
        pbuffer = pb
        makeCurrentSafe(pb)
        if (program == 0) createProgram()
    }

    private fun makeCurrentSafe(surface: EGLSurface) {
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
            "eglMakeCurrent gagal: 0x${Integer.toHexString(EGL14.eglGetError())}"
        }
    }

    private fun createProgram() {
        val vs = compile(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs)
        GLES30.glAttachShader(p, fs)
        GLES30.glLinkProgram(p)
        val status = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES30.GL_TRUE) { "Link program gagal: ${GLES30.glGetProgramInfoLog(p)}" }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        program = p
        uTexMatrix = GLES30.glGetUniformLocation(p, "uTexMatrix")
        uTexture = GLES30.glGetUniformLocation(p, "uTexture")
        uLut = GLES30.glGetUniformLocation(p, "uLut")
        uLutOn = GLES30.glGetUniformLocation(p, "uLutOn")
        uLutSize = GLES30.glGetUniformLocation(p, "uLutSize")
        uIntensity = GLES30.glGetUniformLocation(p, "uIntensity")
        uContrast = GLES30.glGetUniformLocation(p, "uContrast")
        uBalance = GLES30.glGetUniformLocation(p, "uBalance")
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES30.GL_TRUE) { "Compile shader gagal: ${GLES30.glGetShaderInfoLog(shader)}" }
        return shader
    }

    private fun createOesTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    /** Mengunggah cube LUT sebagai tekstur 3D. Urutan data sama dengan LutApplier: r tercepat, lalu g, lalu b. */
    private fun uploadLut(lut: Lut?) {
        if (lutTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(lutTex), 0)
            lutTex = 0
        }
        lutSize = 0
        if (lut == null) return
        val n = lut.cubeSize
        val count = n * n * n * 3
        if (n !in 2..65 || lut.data.size < count) {
            Timber.w("LUT GPU dilewati: ukuran cube tidak valid (%d)", n)
            return
        }
        val buffer: FloatBuffer = ByteBuffer.allocateDirect(count * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(lut.data, 0, count)
        buffer.position(0)

        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        lutTex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB16F, n, n, n, 0,
            GLES30.GL_RGB, GLES30.GL_FLOAT, buffer
        )
        lutSize = n
    }

    private fun releaseOutputEgl() {
        if (outEgl != EGL14.EGL_NO_SURFACE) {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
                EGL14.eglDestroySurface(display, outEgl)
            }
            outEgl = EGL14.EGL_NO_SURFACE
        }
    }

    private fun releaseOutputOwner(owner: SurfaceOutput) {
        if (outputOwner === owner) {
            releaseOutputEgl()
            outputOwner = null
        }
        runCatching { owner.close() }
    }

    private fun reportError(error: Throwable) {
        Timber.e(error, "Pipeline LUT GPU gagal")
        onError(error)
    }

    private companion object {
        fun floatBuffer(values: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer().apply { put(values); position(0) }

        const val VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec4 aPosition;
layout(location = 1) in vec2 aTexCoord;
uniform mat4 uTexMatrix;
out vec2 vTexCoord;
void main() {
    gl_Position = aPosition;
    vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
}
"""

        const val FRAGMENT_SHADER = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision mediump float;
uniform samplerExternalOES uTexture;
uniform sampler3D uLut;
uniform int uLutOn;
uniform float uLutSize;
uniform float uIntensity;
uniform float uContrast;
uniform vec3 uBalance;
in vec2 vTexCoord;
out vec4 fragColor;
void main() {
    vec4 c = texture(uTexture, vTexCoord);
    vec3 rgb = clamp(c.rgb, 0.0, 1.0);
    rgb = clamp((rgb - 0.5) * (1.0 + uContrast) + 0.5, 0.0, 1.0);
    rgb = clamp(rgb * uBalance, 0.0, 1.0);
    if (uLutOn == 0) {
        fragColor = vec4(rgb, c.a);
        return;
    }
    vec3 coord = rgb * ((uLutSize - 1.0) / uLutSize) + 0.5 / uLutSize;
    vec3 graded = texture(uLut, coord).rgb;
    fragColor = vec4(mix(rgb, graded, uIntensity), c.a);
}
"""
    }
}
