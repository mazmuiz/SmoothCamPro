package net.adnan120hz.camera26

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Gentle backlight/highlight balancing for captured stills.
 *
 * This is computational tone mapping, not optical lens-flare removal:
 * reflections created inside the physical lens cannot reliably be reconstructed.
 */
object SunlightProcessor {

    /** Porsi piksel yang hampir putih (silau/terik matahari), dihitung dari sampel. */
    fun glareFraction(src: Bitmap): Float {
        val w = src.width
        val h = src.height
        if (w < 2 || h < 2) return 0f
        val step = 4
        var total = 0
        var bright = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = src.getPixel(x, y)
                val r = (c ushr 16) and 0xff
                val g = (c ushr 8) and 0xff
                val b = c and 0xff
                // Luminansi kasar; piksel di atas 240 dianggap silau.
                val l = (r * 77 + g * 150 + b * 29) shr 8
                if (l >= 240) bright++
                total++
                x += step
            }
            y += step
        }
        return if (total == 0) 0f else bright.toFloat() / total
    }

    /** Otomatis: hanya diproses bila foto memang silau. Foto normal dikembalikan apa adanya. */
    fun applyIfGlare(src: Bitmap, threshold: Float = 0.04f): Bitmap =
        if (glareFraction(src) >= threshold) apply(src) else src
    fun apply(src: Bitmap): Bitmap {
        if (src.width < 2 || src.height < 2) return src
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c ushr 24
            var r = (c ushr 16) and 0xff
            var g = (c ushr 8) and 0xff
            var b = c and 0xff
            val y = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

            // Compress only the upper highlights; retain midtone contrast.
            val highlight = ((y - 0.62f) / 0.38f).coerceIn(0f, 1f)
            val compressedY = y - 0.13f * highlight * highlight

            // Lift deep backlit shadows gently, without washing out blacks.
            val shadow = ((0.42f - y) / 0.42f).coerceIn(0f, 1f)
            val liftedY = compressedY + 0.075f * shadow * shadow

            val targetY = liftedY.coerceIn(0f, 1f)
            val scale = if (y > 0.015f) (targetY / y).coerceIn(0.82f, 1.30f) else 1f
            r = (r * scale).toInt().coerceIn(0, 255)
            g = (g * scale).toInt().coerceIn(0, 255)
            b = (b * scale).toInt().coerceIn(0, 255)

            // Very mild highlight colour decontamination: avoid pushing warm
            // sunlight into an artificial grey/blue cast.
            if (highlight > 0.75f) {
                val neutral = (r + g + b) / 3
                val mix = (highlight - 0.75f) * 0.10f
                r = (r * (1f - mix) + neutral * mix).toInt().coerceIn(0, 255)
                g = (g * (1f - mix) + neutral * mix).toInt().coerceIn(0, 255)
                b = (b * (1f - mix) + neutral * mix).toInt().coerceIn(0, 255)
            }
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }
}
