package com.fgcam.app.processing

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Memuat model TFLite dari assets sebagai ByteBuffer langsung (hemat heap). */
object TfliteModelLoader {
    fun load(context: Context, assetPath: String, threads: Int = 2): Interpreter? {
        return try {
            val bytes = context.assets.open(assetPath).use { it.readBytes() }
            val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buf.put(bytes)
            buf.rewind()
            val options = Interpreter.Options().setNumThreads(threads)
            Interpreter(buf, options)
        } catch (e: Throwable) {
            timber.log.Timber.w(e, "Gagal memuat model %s", assetPath)
            null
        }
    }
}
