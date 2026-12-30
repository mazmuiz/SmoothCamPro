package com.fgcam.app.processing

import android.content.Context
import android.graphics.Bitmap
import com.fgcam.app.domain.model.BlurStyle
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import timber.log.Timber
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * MiDaS v2.1 Small TFLite monocular inverse-depth estimator.
 *
 * Model asset: assets/depth/depth_model.tflite
 * Expected input: float32 NHWC [1, 256, 256, 3], RGB normalized with
 * ImageNet mean/std. Output: float32 inverse-depth map, commonly
 * [1, 256, 256, 1].
 *
 * This implementation is currently used by the still-photo Bokeh path.
 * It is NOT yet connected to the video/Cinematic recorder pipeline.
 */
object DepthBokeh {

    private const val MODEL = "depth/depth_model.tflite"
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    private var appContext: Context? = null
    @Volatile private var interpreter: Interpreter? = null
    @Volatile private var loadAttempted = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    @Synchronized
    private fun interp(): Interpreter? {
        if (!loadAttempted) {
            val ctx = appContext ?: return null
            interpreter = try {
                val fd = ctx.assets.openFd(MODEL)
                FileInputStream(fd.fileDescriptor).channel.use { channel ->
                    val mapped = channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        fd.startOffset,
                        fd.declaredLength
                    )
                    Interpreter(mapped, Interpreter.Options().setNumThreads(2))
                }
            } catch (e: Throwable) {
                Timber.e(e, "Gagal memuat MiDaS depth model dari assets")
                null
            } finally {
                loadAttempted = true
            }
        }
        return interpreter
    }

    fun isAvailable(): Boolean = interp() != null

    private val selfie: Interpreter? by lazy {
        runCatching {
            val fd = appContext!!.assets.openFd("models/selfie_segmenter.tflite")
            FileInputStream(fd.fileDescriptor).channel.use {
                Interpreter(it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength))
            }
        }.onFailure { Timber.e(it, "Gagal memuat selfie segmenter") }.getOrNull()
    }

    /** Mask orang 256x256 (1 = orang); null jika tidak ada orang yang cukup besar. */
    @Synchronized
    private fun personMask(src: Bitmap): FloatArray? = runCatching {
        val model = selfie ?: return null
        val side = 256
        val scaled = Bitmap.createScaledBitmap(src, side, side, true)
        val pixels = IntArray(side * side)
        scaled.getPixels(pixels, 0, side, 0, 0, side, side)
        if (scaled !== src) scaled.recycle()
        val input = ByteBuffer.allocateDirect(12 * side * side).order(ByteOrder.nativeOrder())
        for (p in pixels) for (shift in intArrayOf(16, 8, 0)) input.putFloat(((p shr shift) and 0xFF) / 255f)
        input.rewind()
        val output = ByteBuffer.allocateDirect(4 * side * side).order(ByteOrder.nativeOrder())
        model.run(input, output)
        output.rewind()
        val mask = FloatArray(side * side) { output.float.coerceIn(0f, 1f) }
        mask.takeIf { m -> m.count { it > 0.5f } > m.size * 0.04f }
    }.getOrNull()

    /** Menghasilkan bitmap dengan blur berbasis estimasi depth, atau null jika gagal. */
    fun apply(
        src: Bitmap,
        strength: Float,
        style: BlurStyle = BlurStyle.NORMAL,
        smoothness: Float = 0.55f
    ): Bitmap? {
        val it = interp() ?: return null
        return try {
            personMask(src)?.let { mask ->
                return blend(src, smoothDepth(mask, 256, smoothness), 256, strength, style, 1f)
            }
            val prediction = estimateDepth(it, src) ?: return null
            blend(src, smoothDepth(prediction.first, prediction.second, smoothness),
                prediction.second, strength, style)
        } catch (e: Throwable) {
            Timber.e(e, "MiDaS Bokeh gagal")
            null
        }
    }

    private fun estimateDepth(it: Interpreter, src: Bitmap): Pair<FloatArray, Int>? {
        val inputTensor = it.getInputTensor(0)
        val shape = inputTensor.shape()
        if (inputTensor.dataType() != DataType.FLOAT32 ||
            shape.size != 4 || shape[0] != 1 || shape[3] != 3
        ) {
            Timber.e("Input MiDaS tidak cocok: shape=%s type=%s", shape.contentToString(), inputTensor.dataType())
            return null
        }

        val inH = shape[1]
        val inW = shape[2]
        if (inH <= 0 || inW <= 0) return null

        val scaled = Bitmap.createScaledBitmap(src, inW, inH, true)
        val pixels = IntArray(inW * inH)
        scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        if (scaled !== src) scaled.recycle()

        val input = ByteBuffer.allocateDirect(4 * inW * inH * 3)
            .order(ByteOrder.nativeOrder())
        for (pixel in pixels) {
            val r = ((pixel shr 16) and 0xFF) / 255f
            val g = ((pixel shr 8) and 0xFF) / 255f
            val b = (pixel and 0xFF) / 255f
            input.putFloat((r - MEAN[0]) / STD[0])
            input.putFloat((g - MEAN[1]) / STD[1])
            input.putFloat((b - MEAN[2]) / STD[2])
        }
        input.rewind()

        val outputTensor = it.getOutputTensor(0)
        if (outputTensor.dataType() != DataType.FLOAT32) {
            Timber.e("Output MiDaS bukan FLOAT32: %s", outputTensor.dataType())
            return null
        }
        val outputShape = outputTensor.shape()
        val outputCount = outputShape.fold(1) { acc, dim -> acc * dim }
        if (outputCount <= 0) return null

        val output = ByteBuffer.allocateDirect(4 * outputCount)
            .order(ByteOrder.nativeOrder())
        it.run(input, output)
        output.rewind()

        val raw = FloatArray(outputCount) { output.float }
        // MiDaS output is an inverse-depth prediction. Normalize it for
        // relative foreground/background separation.
        var minValue = Float.POSITIVE_INFINITY
        var maxValue = Float.NEGATIVE_INFINITY
        for (value in raw) {
            if (!value.isFinite()) return null
            if (value < minValue) minValue = value
            if (value > maxValue) maxValue = value
        }
        val range = max(maxValue - minValue, 1e-6f)
        for (i in raw.indices) raw[i] = (raw[i] - minValue) / range

        // Output may include batch/channel dimensions; use spatial dimensions.
        val outH: Int
        val outW: Int
        if (outputShape.size >= 3) {
            outH = outputShape[outputShape.size - 3]
            outW = outputShape[outputShape.size - 2]
        } else {
            val side = sqrt(outputCount.toDouble()).toInt()
            outH = side
            outW = side
        }
        if (outH <= 0 || outW <= 0 || outH * outW != outputCount) {
            // Common TFLite output [1,H,W,1] has H*W == element count.
            val side = sqrt(outputCount.toDouble()).toInt()
            if (side * side != outputCount) {
                Timber.e("Output depth tidak berbentuk peta 2D: %s", outputShape.contentToString())
                return null
            }
            return raw to side
        }
        // Current blending expects a square map. MiDaS v2.1 Small emits 256x256.
        if (outH != outW) {
            Timber.e("Output depth bukan persegi: %dx%d", outW, outH)
            return null
        }
        return raw to outW
    }

    /** Box blur pada peta depth agar tepi subjek lebih halus. */
    private fun smoothDepth(depth: FloatArray, side: Int, amount: Float): FloatArray {
        val radius = (amount.coerceIn(0f, 1f) * 5f).toInt()
        if (radius == 0) return depth
        fun pass(input: FloatArray, horizontal: Boolean) = FloatArray(input.size) { i ->
            val x = i % side
            val y = i / side
            var sum = 0f
            for (k in -radius..radius) {
                val sx = if (horizontal) (x + k).coerceIn(0, side - 1) else x
                val sy = if (horizontal) y else (y + k).coerceIn(0, side - 1)
                sum += input[sy * side + sx]
            }
            sum / (radius * 2 + 1)
        }
        return pass(pass(depth, true), false)
    }

    /** Titik sampel kernel dalam lingkaran satuan. */
    private fun kernel(style: BlurStyle): List<Pair<Float, Float>> {
        val points = ArrayList<Pair<Float, Float>>()
        for (iy in -3..3) for (ix in -3..3) {
            val x = ix / 3f
            val y = iy / 3f
            val inside = if (style == BlurStyle.POLYGON) {
                abs(y) <= 0.87f && abs(x) * 0.87f + abs(y) * 0.5f <= 0.87f
            } else {
                x * x + y * y <= 1f
            }
            if (inside) points.add(x to y)
        }
        return points
    }

    private fun styledBlur(input: IntArray, w: Int, h: Int, style: BlurStyle, radius: Float): IntArray {
        val points = kernel(style)
        val out = IntArray(w * h)
        val halfDiagonal = sqrt((w * w + h * h).toFloat()) / 2f
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - w / 2f
            val dy = y - h / 2f
            val dist = max(sqrt(dx * dx + dy * dy), 1f)
            val ux = dx / dist
            val uy = dy / dist
            val edge = dist / halfDiagonal
            var r = 0f
            var g = 0f
            var b = 0f
            var total = 0f
            for ((px, py) in points) {
                var ox = px
                var oy = py
                if (style == BlurStyle.ANAMORPHIC) {
                    ox = px * 0.5f
                    oy = py * 1.5f
                } else if (style == BlurStyle.SWIRLY) {
                    // Memanjang searah putaran mengelilingi pusat foto.
                    val radial = px * (1f - 0.7f * edge)
                    val tangent = py * (1f + 0.9f * edge)
                    ox = radial * ux - tangent * uy
                    oy = radial * uy + tangent * ux
                } else if (style == BlurStyle.CATS_EYE) {
                    val cx = px + ux * edge * 0.9f
                    val cy = py + uy * edge * 0.9f
                    if (cx * cx + cy * cy > 1f) continue
                }
                val sx = (x + ox * radius).toInt().coerceIn(0, w - 1)
                val sy = (y + oy * radius).toInt().coerceIn(0, h - 1)
                val c = input[sy * w + sx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                // Titik terang diberi bobot lebih agar bentuk bokeh terlihat.
                val light = (cr + cg + cb) / 765f
                val weight = 1f + 4f * light * light * light * light
                r += cr * weight
                g += cg * weight
                b += cb * weight
                total += weight
            }
            out[y * w + x] = if (total > 0f) {
                (0xFF shl 24) or ((r / total).toInt() shl 16) or
                    ((g / total).toInt() shl 8) or (b / total).toInt()
            } else {
                input[y * w + x]
            }
        }
        return out
    }

    private fun blend(src: Bitmap, depth: FloatArray, side: Int, strength: Float, style: BlurStyle, focusOverride: Float? = null): Bitmap {
        val w = src.width
        val h = src.height
        val focus = focusOverride ?: depth[(side / 2) * side + side / 2]

        val sw = max(1, w / 4)
        val sh = max(1, h / 4)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        val smallPixels = IntArray(sw * sh)
        small.getPixels(smallPixels, 0, sw, 0, 0, sw, sh)
        val radius = max(sw, sh) * (0.004f + 0.012f * strength.coerceIn(0f, 1f))
        val soft = Bitmap.createBitmap(styledBlur(smallPixels, sw, sh, style, radius),
            sw, sh, Bitmap.Config.ARGB_8888)
        val blurred = Bitmap.createScaledBitmap(soft, w, h, true)
        val srcPixels = IntArray(w * h)
        val blurPixels = IntArray(w * h)
        src.getPixels(srcPixels, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPixels, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()
        if (blurred !== soft) blurred.recycle()
        soft.recycle()

        val out = IntArray(w * h)
        val amount = strength.coerceIn(0f, 1f) * 3f
        for (y in 0 until h) {
            // Interpolasi bilinear supaya tepi tidak kotak-kotak.
            val fy = (y * (side - 1f) / h)
            val y0 = fy.toInt()
            val y1 = (y0 + 1).coerceAtMost(side - 1)
            val ty = fy - y0
            for (x in 0 until w) {
                val fx = (x * (side - 1f) / w)
                val x0 = fx.toInt()
                val x1 = (x0 + 1).coerceAtMost(side - 1)
                val tx = fx - x0
                val top = depth[y0 * side + x0] * (1 - tx) + depth[y0 * side + x1] * tx
                val bottom = depth[y1 * side + x0] * (1 - tx) + depth[y1 * side + x1] * tx
                val weight = (abs(top * (1 - ty) + bottom * ty - focus) * amount).coerceIn(0f, 1f)
                val index = y * w + x
                val original = srcPixels[index]
                val softened = blurPixels[index]
                val r = lerp((original shr 16) and 0xFF, (softened shr 16) and 0xFF, weight)
                val g = lerp((original shr 8) and 0xFF, (softened shr 8) and 0xFF, weight)
                val b = lerp(original and 0xFF, softened and 0xFF, weight)
                out[index] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun lerp(a: Int, b: Int, t: Float): Int =
        (a + (b - a) * t).toInt().coerceIn(0, 255)
}
