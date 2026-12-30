package com.fgcam.app.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/**
 * Membungkus foto dengan bingkai liquid glass:
 * latar buram dari foto itu sendiri, lapisan kaca tipis, sudut membulat,
 * garis tepi terang, dan kilau di bagian atas.
 */
object GlassFrame {

    fun wrap(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val m = (maxOf(w, h) * 0.06f).toInt().coerceAtLeast(8)
        val outW = w + m * 2
        val outH = h + m * 2
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // 1. Latar buram: foto diperkecil lalu diperbesar lagi (blur murah)
        val small = Bitmap.createScaledBitmap(
            src,
            (outW / 24).coerceAtLeast(2),
            (outH / 24).coerceAtLeast(2),
            true
        )
        val blurred = Bitmap.createScaledBitmap(small, outW, outH, true)
        canvas.drawBitmap(blurred, 0f, 0f, null)
        if (small !== src) small.recycle()
        if (blurred !== small) blurred.recycle()

        // 2. Lapisan kaca tipis di atas latar
        canvas.drawRect(
            0f, 0f, outW.toFloat(), outH.toFloat(),
            Paint().apply { color = Color.argb(70, 255, 255, 255) }
        )

        // Pantulan cahaya diagonal pada bingkai kaca
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, outW.toFloat(), outH.toFloat(),
                intArrayOf(Color.argb(110, 255, 255, 255), Color.TRANSPARENT,
                    Color.argb(60, 255, 255, 255)),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        })
        // Garis terang di tepi luar kaca
        val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = m * 0.12f
            color = Color.argb(200, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(m * 0.2f, m * 0.2f, outW - m * 0.2f, outH - m * 0.2f),
            m * 1.8f, m * 1.8f, outer)

        // Bayangan lembut di sekeliling foto
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (i in 4 downTo 1) {
            val d = m * 0.09f * i
            shadow.strokeWidth = d
            shadow.color = Color.argb(22, 0, 0, 0)
            canvas.drawRoundRect(RectF(m - d / 2, m - d / 2, m + w + d / 2, m + h + d / 2),
                m * 1.6f, m * 1.6f, shadow)
        }

        // 3. Foto dengan sudut membulat
        val radius = m * 1.4f
        val photoRect = RectF(m.toFloat(), m.toFloat(), (m + w).toFloat(), (m + h).toFloat())
        val clip = Path().apply { addRoundRect(photoRect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(src, m.toFloat(), m.toFloat(), null)

        // 4. Kilau di bagian atas foto
        val gloss = Paint().apply {
            shader = LinearGradient(
                0f, photoRect.top,
                0f, photoRect.top + h * 0.35f,
                Color.argb(45, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(photoRect, gloss)
        canvas.restore()

        // 5. Garis tepi kaca
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = m * 0.25f
            color = Color.argb(170, 255, 255, 255)
        }
        canvas.drawRoundRect(photoRect, radius, radius, rim)

        return out
    }
}
