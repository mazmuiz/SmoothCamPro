package com.fgcam.app.camera

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.DngCreator
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.graphics.ImageFormat
import android.util.Size
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/** Camera2 RAW_SENSOR capture. Called only after CameraX has released the camera. */
class RawDngCapture(private val context: Context) {
    data class Capability(val supported: Boolean, val cameraId: String?, val sizes: List<Size>)

    fun capability(lensFacing: Int): Capability {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = manager.cameraIdList.firstOrNull { cameraId ->
            manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.LENS_FACING) == lensFacing
        } ?: return Capability(false, null, emptyList())
        val characteristics = manager.getCameraCharacteristics(id)
        val hardware = characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val rawCapable = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        val sizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.toList().orEmpty()
            .sortedByDescending { it.width.toLong() * it.height }
        // LEGACY devices often expose no RAW stream even if a vendor reports other manual controls.
        return Capability(rawCapable && sizes.isNotEmpty() && hardware != null, id, sizes)
    }

    suspend fun capture(lensFacing: Int): String = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val capability = capability(lensFacing)
        val cameraId = capability.cameraId
            ?: throw IOException("Kamera tidak ditemukan")
        if (!capability.supported) throw IOException("Perangkat ini tidak mendukung RAW_SENSOR/DNG")

        val characteristics = manager.getCameraCharacteristics(cameraId)
        val size = capability.sizes.first()
        val thread = HandlerThread("XPhotonRawCapture").apply { start() }
        val handler = Handler(thread.looper)
        var device: CameraDevice? = null
        var reader: ImageReader? = null
        var session: CameraCaptureSession? = null
        var image: Image? = null
        var outputUri: Uri? = null
        try {
            val opened = CompletableDeferred<CameraDevice>()
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) { opened.complete(camera) }
                override fun onDisconnected(camera: CameraDevice) {
                    camera.close(); opened.completeExceptionally(IOException("Kamera terputus"))
                }
                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close(); opened.completeExceptionally(IOException("Camera2 gagal dibuka: $error"))
                }
            }, handler)
            val cameraDevice = withTimeout(10_000) { opened.await() }
            device = cameraDevice

            val rawReader = ImageReader.newInstance(size.width, size.height, ImageFormat.RAW_SENSOR, 2)
            reader = rawReader
            val capturedResult = CompletableDeferred<TotalCaptureResult>()
            val capturedImage = CompletableDeferred<Image>()
            rawReader.setOnImageAvailableListener({ source ->
                val next = runCatching { source.acquireNextImage() }.getOrNull()
                if (next != null && !capturedImage.isCompleted) capturedImage.complete(next) else next?.close()
            }, handler)

            val configured = CompletableDeferred<CameraCaptureSession>()
            cameraDevice.createCaptureSession(listOf(rawReader.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(value: CameraCaptureSession) { configured.complete(value) }
                override fun onConfigureFailed(value: CameraCaptureSession) {
                    configured.completeExceptionally(IOException("Sesi RAW tidak dapat dikonfigurasi"))
                }
            }, handler)
            val captureSession = withTimeout(10_000) { configured.await() }
            session = captureSession

            val request = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(rawReader.surface)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }.build()
            captureSession.capture(request, object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) { capturedResult.complete(result) }
                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: android.hardware.camera2.CaptureFailure
                ) { capturedResult.completeExceptionally(IOException("Capture RAW gagal: ${failure.reason}")) }
            }, handler)

            val result = withTimeout(15_000) { capturedResult.await() }
            val rawImage = withTimeout(15_000) { capturedImage.await() }
            image = rawImage

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "XPHOTON_RAW_${System.currentTimeMillis()}.dng")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/XPhoton/RAW")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            outputUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Tidak dapat membuat file DNG")
            resolver.openOutputStream(outputUri!!, "w")?.use { stream ->
                DngCreator(characteristics, result).use { creator ->
                    creator.setOrientation(0)
                    creator.writeImage(stream, rawImage)
                }
            } ?: throw IOException("Tidak dapat membuka file DNG")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(outputUri!!, publish, null, null)
            }
            outputUri!!.toString()
        } catch (error: Throwable) {
            outputUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            throw error
        } finally {
            image?.close()
            session?.close()
            reader?.close()
            device?.close()
            thread.quitSafely()
        }
    }
}
