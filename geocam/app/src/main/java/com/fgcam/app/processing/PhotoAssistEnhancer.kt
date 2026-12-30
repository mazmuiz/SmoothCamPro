package com.fgcam.app.processing

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.CLAHE
import org.opencv.imgproc.Imgproc
import timber.log.Timber

/**
 * Automatic photo assist:
 * - local tone balancing helps recover perceived shadow/highlight detail
 * - restrained CLAHE improves midtone separation without global oversharpening
 *
 * This is deliberately conservative and returns null when OpenCV is unavailable,
 * allowing the caller to keep the original image safely.
 */
object PhotoAssistEnhancer {
    fun improveLightAndLocalDetail(src: Bitmap, strength: Float = 0.28f): Bitmap? {
        if (!OpenCvEnhancer.init() || src.isRecycled || src.width < 32 || src.height < 32) return null
        val amount = strength.coerceIn(0f, 0.45f)
        if (amount <= 0.01f) return null

        val rgba = Mat()
        val lab = Mat()
        val channels = ArrayList<Mat>(3)
        val enhancedL = Mat()
        val merged = Mat()
        val outRgba = Mat()
        var clahe: CLAHE? = null
        return try {
            Utils.bitmapToMat(src, rgba)
            val rgb = Mat()
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)
            val planes = channels
            if (planes.size < 3) return null

            clahe = Imgproc.createCLAHE(1.6, org.opencv.core.Size(8.0, 8.0))
            clahe.apply(planes[0], enhancedL)
            // Blend original luminance with CLAHE output to avoid a harsh HDR look.
            val blendedL = Mat()
            Core.addWeighted(planes[0], 1.0 - amount.toDouble(), enhancedL, amount.toDouble(), 0.0, blendedL)
            val outPlanes = listOf(blendedL, planes[1], planes[2])
            Core.merge(outPlanes, merged)
            val outRgb = Mat()
            Imgproc.cvtColor(merged, outRgb, Imgproc.COLOR_Lab2RGB)
            Imgproc.cvtColor(outRgb, outRgba, Imgproc.COLOR_RGB2RGBA)
            outRgb.release()
            rgb.release()

            Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also {
                Utils.matToBitmap(outRgba, it)
            }.also {
                blendedL.release()
            }
        } catch (t: Throwable) {
            Timber.w(t, "Photo assist skipped; retaining original image")
            null
        } finally {
            clahe?.collectGarbage()
            rgba.release()
            lab.release()
            channels.forEach { it.release() }
            enhancedL.release()
            merged.release()
            outRgba.release()
        }
    }
}
