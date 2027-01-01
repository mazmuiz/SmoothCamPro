// Filter dari Fanhua Camera, dipakai dengan izin pemiliknya.
package net.adnan120hz.camera26

import kotlin.math.max
import kotlin.math.min

/**
 * 单个滤镜的调色参数。
 *
 * 这套参数被 CPU 侧（滤镜色卡预览、单元测试）与 GPU 侧（[GradePass]）
 * 共同使用，因此必须保持**纯函数、无 Android 依赖**，两条路径的结果才能一致。
 */
data class FilterGrade(
    val contrast: Float,
    val saturation: Float,
    val temperature: Float,
    val fade: Float,
    val lift: FloatArray,
    val gain: FloatArray,
    val shadowTint: FloatArray,
    val highlightTint: FloatArray,
    val bloomStrength: Float,
    val bloomThreshold: Float,
    val grain: Float,
    val vignette: Float,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val greenHue: Float = 0f,
    val greenSat: Float = 0f,
    val greenLum: Float = 0f,
    /** 局部对比（中间调层次感），正数增强，负数柔化。 */
    val clarity: Float = 0f,
    /** 高光红晕强度，模拟胶片 halation。 */
    val halation: Float = 0f,
    /** S 曲线暗部压缩强度，0 表示不生效。 */
    val curveShadow: Float = 0f,
    /** S 曲线亮部提亮强度，0 表示不生效。 */
    val curveHighlight: Float = 0f
) {

    fun apply(r: Float, g: Float, b: Float): FloatArray {
        var cr = (r - 0.5f) * contrast + 0.5f
        var cg = (g - 0.5f) * contrast + 0.5f
        var cb = (b - 0.5f) * contrast + 0.5f

        cr *= 1f + temperature * 0.12f
        cg *= 1f + temperature * 0.02f
        cb *= 1f - temperature * 0.12f

        var luma = 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
        cr = luma + (cr - luma) * saturation
        cg = luma + (cg - luma) * saturation
        cb = luma + (cb - luma) * saturation

        val shadowMask = 1f - smoothstep(0f, 0.46f, luma)
        val highlightMask = smoothstep(0.54f, 1f, luma)

        cr += lift[0] * (1f - luma) + shadowTint[0] * shadowMask + highlightTint[0] * highlightMask
        cg += lift[1] * (1f - luma) + shadowTint[1] * shadowMask + highlightTint[1] * highlightMask
        cb += lift[2] * (1f - luma) + shadowTint[2] * shadowMask + highlightTint[2] * highlightMask

        cr *= gain[0]
        cg *= gain[1]
        cb *= gain[2]

        // 高光 / 阴影明暗调整（与 GPU 侧 uHighlights / uShadows 一致）
        if (highlights != 0f) {
            val k = 1f + highlights * smoothstep(0.55f, 1f, luma) * 0.40f
            cr *= k
            cg *= k
            cb *= k
        }
        if (shadows != 0f) {
            val k = 1f + shadows * (1f - smoothstep(0f, 0.45f, luma)) * 0.50f
            cr *= k
            cg *= k
            cb *= k
        }

        // 绿色通道 HSL 微调（与 GPU 侧 uGreenH / uGreenS / uGreenL 一致）
        if (greenHue != 0f || greenSat != 0f || greenLum != 0f) {
            val hsl = rgbToHsl(cr, cg, cb)
            val greenDistance = abs(hsl[0] - 0.5f)
            val greenMask = 1f - smoothstep(0.10f, 0.30f, greenDistance)
            if (greenMask > 0.001f) {
                var h = (hsl[0] + greenHue / 360f) % 1f
                if (h < 0f) h += 1f
                val sat = hsl[1] * (1f + greenSat * greenMask)
                val lum = hsl[2] * (1f + greenLum * greenMask)
                val rgb = hslToRgb(h, sat, lum)
                cr = rgb[0]
                cg = rgb[1]
                cb = rgb[2]
                luma = 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
            }
        }

        // 局部对比：把中间调往外推，等效 S 曲线，避免死黑死白。
        if (clarity != 0f) {
            val midMask = 1f - abs(2f * luma - 1f)
            val amount = clarity * midMask
            cr = 0.5f + (cr - 0.5f) * (1f + amount)
            cg = 0.5f + (cg - 0.5f) * (1f + amount)
            cb = 0.5f + (cb - 0.5f) * (1f + amount)
            luma = 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
        }

        // 胶片 halation：高光处叠加少量红光溢出。
        if (halation != 0f) {
            val hot = smoothstep(0.62f, 1f, luma) * halation
            cr += hot * 0.30f
            cg += hot * 0.08f
            cb += hot * 0.03f
        }

        // 双段曲线：分别压暗部、提亮部，模拟胶片的肩趾。
        if (curveShadow != 0f) {
            val m = 1f - smoothstep(0f, 0.5f, luma)
            val k = curveShadow * m
            cr -= k * 0.10f * (1f - cr)
            cg -= k * 0.10f * (1f - cg)
            cb -= k * 0.10f * (1f - cb)
        }
        if (curveHighlight != 0f) {
            val m = smoothstep(0.5f, 1f, luma)
            val k = curveHighlight * m
            cr += k * 0.10f * (1f - cr)
            cg += k * 0.10f * (1f - cg)
            cb += k * 0.10f * (1f - cb)
        }

        val fadedR = 0.5f + (cr - 0.5f) * 0.82f + 0.055f
        val fadedG = 0.5f + (cg - 0.5f) * 0.82f + 0.055f
        val fadedB = 0.5f + (cb - 0.5f) * 0.82f + 0.055f

        return floatArrayOf(
            clamp01(cr + (fadedR - cr) * fade),
            clamp01(cg + (fadedG - cg) * fade),
            clamp01(cb + (fadedB - cb) * fade)
        )
    }

    private fun abs(value: Float): Float = if (value < 0f) -value else value

    /** RGB → HSL，h/s/l 均为 0..1，与 GLSL 的 rgb2hsl 逐行对应。 */
    private fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val mx = max(max(r, g), b)
        val mn = min(min(r, g), b)
        val l = (mx + mn) * 0.5f
        val d = mx - mn
        var h = 0f
        var s = 0f
        if (d > 0.001f) {
            s = d / max(1f - abs(2f * l - 1f), 0.0001f)
            h = when (mx) {
                r -> (((g - b) / d + (if (g < b) 6f else 0f)) / 6f)
                g -> (((b - r) / d + 2f) / 6f)
                else -> (((r - g) / d + 4f) / 6f)
            }
            h -= kotlin.math.floor(h)
        }
        return floatArrayOf(h, s, l)
    }

    /** HSL → RGB，与 GLSL 的 hsl2rgb 逐行对应。 */
    private fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
        val rgb = floatArrayOf(0f, 0f, 0f)
        val mod = floatArrayOf(h * 6f, h * 6f + 4f, h * 6f + 2f)
        for (i in 0..2) {
            var v = mod[i] % 6f
            if (v < 0f) v += 6f
            val raw = abs(v - 3f) - 1f
            val ch = raw.coerceIn(0f, 1f)
            rgb[i] = l + s * (ch - 0.5f) * (1f - abs(2f * l - 1f))
        }
        return rgb
    }

    private fun clamp01(value: Float): Float = min(1f, max(0f, value))

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        /** Tulis tiap gaya sebagai file LUT supaya muncul di daftar LUT. */
        fun install(dir: java.io.File) {
            val looks = listOf(
            "Gaya_Klasik" to FilterGrade(
                contrast = 1.18f,
                saturation = 0.92f,
                temperature = -0.08f,
                fade = 0.05f,
                lift = floatArrayOf(-0.010f, -0.008f, -0.002f),
                gain = floatArrayOf(1.014f, 1.010f, 1.006f),
                shadowTint = floatArrayOf(0.012f, -0.004f, 0.018f),
                highlightTint = floatArrayOf(0.006f, 0.018f, 0.012f),
                bloomStrength = 0.05f,
                bloomThreshold = 0.90f,
                grain = 0.026f,
                vignette = 0.24f,
                greenHue = 6f,
                greenSat = 0.14f,
                greenLum = -0.04f,
                clarity = 0.10f,
                curveShadow = 0.24f,
                curveHighlight = 0.08f
            ),
            "Gaya_Potret_Hangat" to FilterGrade(
                contrast = 0.98f,
                saturation = 1.04f,
                temperature = 0.42f,
                fade = 0.12f,
                lift = floatArrayOf(0.014f, 0.008f, 0.004f),
                gain = floatArrayOf(1.026f, 1.006f, 0.978f),
                shadowTint = floatArrayOf(0.010f, 0.006f, 0.020f),
                highlightTint = floatArrayOf(0.038f, 0.026f, 0.010f),
                bloomStrength = 0.10f,
                bloomThreshold = 0.86f,
                grain = 0.030f,
                vignette = 0.20f,
                halation = 0.26f,
                curveHighlight = 0.14f
            ),
            "Gaya_Teal_Orange" to FilterGrade(
                contrast = 1.22f,
                saturation = 1.10f,
                temperature = 0.14f,
                fade = 0.02f,
                lift = floatArrayOf(-0.016f, -0.006f, 0.006f),
                gain = floatArrayOf(1.024f, 1.004f, 0.986f),
                shadowTint = floatArrayOf(-0.026f, 0.010f, 0.042f),
                highlightTint = floatArrayOf(0.052f, 0.026f, -0.010f),
                bloomStrength = 0.09f,
                bloomThreshold = 0.88f,
                grain = 0.014f,
                vignette = 0.30f,
                clarity = 0.14f,
                curveShadow = 0.28f,
                curveHighlight = 0.06f
            ),
            "Gaya_Sinema" to FilterGrade(
                contrast = 1.12f,
                saturation = 0.82f,
                temperature = -0.06f,
                fade = 0.20f,
                lift = floatArrayOf(0.006f, 0.010f, 0.020f),
                gain = floatArrayOf(0.998f, 1.000f, 1.004f),
                shadowTint = floatArrayOf(-0.012f, 0.006f, 0.030f),
                highlightTint = floatArrayOf(0.024f, 0.020f, 0.010f),
                bloomStrength = 0.12f,
                bloomThreshold = 0.84f,
                grain = 0.020f,
                vignette = 0.36f,
                clarity = 0.08f,
                halation = 0.24f,
                curveShadow = 0.22f,
                curveHighlight = 0.10f
            ),
            // Original NexaCam profiles inspired by broad photographic characteristics
            // (natural color, restrained chrome, classic film and monochrome). These are
            // not Leica firmware, proprietary Leica LUTs, or official Leica color science.
            "Nexa_Leica_Inspired_Natural" to FilterGrade(
                contrast = 1.035f, saturation = 0.94f, temperature = 0.015f, fade = 0.025f,
                lift = floatArrayOf(0.003f, 0.003f, 0.004f),
                gain = floatArrayOf(1.008f, 1.006f, 1.004f),
                shadowTint = floatArrayOf(0.001f, 0.001f, 0.003f),
                highlightTint = floatArrayOf(0.003f, 0.003f, 0.002f),
                bloomStrength = 0.015f, bloomThreshold = 0.94f, grain = 0.003f,
                vignette = 0.08f, clarity = 0.025f, curveShadow = 0.035f, curveHighlight = 0.045f
            ),
            "Nexa_Leica_Inspired_Chrome" to FilterGrade(
                contrast = 1.075f, saturation = 0.78f, temperature = -0.035f, fade = 0.055f,
                lift = floatArrayOf(0.002f, 0.004f, 0.008f),
                gain = floatArrayOf(1.004f, 1.006f, 1.012f),
                shadowTint = floatArrayOf(-0.003f, 0.002f, 0.008f),
                highlightTint = floatArrayOf(0.002f, 0.004f, 0.008f),
                bloomStrength = 0.01f, bloomThreshold = 0.95f, grain = 0.008f,
                vignette = 0.16f, clarity = 0.055f, curveShadow = 0.09f, curveHighlight = 0.035f
            ),
            "Nexa_Leica_Inspired_Classic" to FilterGrade(
                contrast = 1.13f, saturation = 0.86f, temperature = 0.075f, fade = 0.105f,
                lift = floatArrayOf(0.010f, 0.007f, 0.002f),
                gain = floatArrayOf(1.012f, 1.006f, 0.994f),
                shadowTint = floatArrayOf(0.006f, 0.002f, -0.004f),
                highlightTint = floatArrayOf(0.014f, 0.009f, 0.002f),
                bloomStrength = 0.035f, bloomThreshold = 0.91f, grain = 0.018f,
                vignette = 0.22f, clarity = 0.045f, halation = 0.06f,
                curveShadow = 0.16f, curveHighlight = 0.055f
            ),
            "Nexa_Leica_Inspired_Cine_Warm" to FilterGrade(
                contrast = 1.055f, saturation = 0.91f, temperature = 0.12f, fade = 0.085f,
                lift = floatArrayOf(0.008f, 0.005f, 0.001f),
                gain = floatArrayOf(1.014f, 1.006f, 0.988f),
                shadowTint = floatArrayOf(0.003f, 0.002f, 0.008f),
                highlightTint = floatArrayOf(0.018f, 0.012f, 0.004f),
                bloomStrength = 0.055f, bloomThreshold = 0.90f, grain = 0.012f,
                vignette = 0.18f, clarity = 0.035f, halation = 0.085f,
                curveShadow = 0.095f, curveHighlight = 0.075f
            ),
            "Nexa_Leica_Inspired_Monochrome" to FilterGrade(
                contrast = 1.12f, saturation = 0.0f, temperature = 0f, fade = 0.035f,
                lift = floatArrayOf(0.002f, 0.002f, 0.002f),
                gain = floatArrayOf(1.008f, 1.008f, 1.008f),
                shadowTint = floatArrayOf(0f, 0f, 0f),
                highlightTint = floatArrayOf(0.002f, 0.002f, 0.002f),
                bloomStrength = 0.012f, bloomThreshold = 0.95f, grain = 0.022f,
                vignette = 0.20f, clarity = 0.07f, curveShadow = 0.12f, curveHighlight = 0.06f
            ),
            )
            val n = 17
            for ((name, grade) in looks) {
                val file = java.io.File(dir, "$name.cube")
                if (file.exists()) continue
                val text = StringBuilder("LUT_3D_SIZE $n\n")
                for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
                    val c = grade.apply(r / (n - 1f), g / (n - 1f), b / (n - 1f))
                    text.append("${c[0].coerceIn(0f, 1f)} ${c[1].coerceIn(0f, 1f)} ${c[2].coerceIn(0f, 1f)}\n")
                }
                file.writeText(text.toString())
            }
        }
    }
}
