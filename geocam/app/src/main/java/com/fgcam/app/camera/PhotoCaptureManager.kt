package com.fgcam.app.camera


import com.fgcam.app.domain.model.lutActive
import com.fgcam.app.processing.GlassFrame
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.domain.model.Lut
import com.fgcam.app.processing.BitmapPool
import com.fgcam.app.processing.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PhotoCaptureManager(
    private val context: Context,
    private val imageProcessor: ImageProcessor,
    private val bitmapPool: BitmapPool
) {

    var cameraControl: androidx.camera.core.CameraControl? = null

    /** Foto dari kamera depan dibalik horizontal agar sama dengan tampilan di layar. */
    var mirrorFrontCapture: Boolean = false
    @Volatile var lastSavedPhotoUri: String? = null
        private set
    suspend fun captureSingle(
        imageCapture: ImageCapture,
        settings: CameraSettings,
        activeLut: Lut?,
        deviceTier: DeviceTier
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = File.createTempFile("shot_", ".jpg", pendingDir)
            try {
                takeToTempFile(imageCapture, raw)
            } catch (e: Throwable) {
                raw.delete()
                throw e
            }
            // Status cermin disalin saat jepret, agar ganti kamera tidak mengubah hasil antrean.
            val mirror = mirrorFrontCapture
            queue.launch {
                oneAtATime.withLock {
                    try {
                        val savedUri = try {
                            processAndSave(raw, settings, activeLut, deviceTier, mirror)
                        } catch (e: Throwable) {
                            Timber.e(e, "Pemrosesan gagal, menyimpan dengan LUT saja")
                            runCatching { saveLutFallback(raw, settings, activeLut, deviceTier, mirror) }
                                .getOrElse { fallbackError ->
                                    Timber.e(fallbackError, "Fallback LUT gagal, menyimpan JPEG asli")
                                    saveRaw(raw, settings)
                                }
                        }
                        lastSavedPhotoUri = savedUri
                        raw.delete()
                        events.tryEmit("TERSIMPAN")
                    } catch (e: Throwable) {
                        Timber.e(e, "Gagal menyimpan foto")
                        events.tryEmit("GAGAL SIMPAN: ${e.message}")
                    }
                }
            }
            raw.absolutePath
        }
    }


    /** Foto malam: 3 frame berurutan, diselaraskan dan dirata-rata, lalu diproses seperti biasa. */
    suspend fun captureNightBurst(
        imageCapture: ImageCapture,
        settings: CameraSettings,
        activeLut: Lut?,
        deviceTier: DeviceTier
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val frames = (0 until com.fgcam.app.domain.model.ProcessingProfile.forTier(deviceTier).nightFrames).map { File.createTempFile("burst_", ".jpg", pendingDir) }
            try {
                frames.forEach { takeToTempFile(imageCapture, it) }
            } catch (e: Throwable) {
                frames.forEach { it.delete() }
                throw e
            }
            val mirror = mirrorFrontCapture
            queue.launch {
                oneAtATime.withLock {
                    var merged: File? = null
                    try {
                        merged = runCatching { mergeBurst(frames) }
                            .onFailure { Timber.w(it, "Gabung burst gagal, memakai frame pertama") }
                            .getOrNull()
                        val source = merged ?: frames[0]
                        try {
                            processAndSave(source, settings, activeLut, deviceTier, mirror)
                        } catch (e: Throwable) {
                            Timber.e(e, "Pemrosesan burst gagal, menyimpan dengan LUT saja")
                            runCatching { saveLutFallback(source, settings, activeLut, deviceTier, mirror) }
                                .onFailure { saveRaw(source, settings) }
                        }
                        events.tryEmit("TERSIMPAN")
                    } catch (e: Throwable) {
                        Timber.e(e, "Gagal menyimpan foto malam")
                        events.tryEmit("GAGAL SIMPAN: ${e.message}")
                    } finally {
                        merged?.delete()
                        frames.forEach { it.delete() }
                    }
                }
            }
            frames[0].absolutePath
        }
    }

    /** Menyelaraskan dan merata-ratakan frame burst. Mengembalikan file JPEG baru, atau null. */
    private fun mergeBurst(frames: List<File>): File? {
        val shifts = BurstAligner.shifts(frames.map { it.absolutePath }) ?: return null
        val avg = BurstAligner.average(frames.size, shifts) { i ->
            BitmapFactory.decodeFile(frames[i].absolutePath)
        } ?: return null
        val out = File.createTempFile("burst_avg_", ".jpg", pendingDir)
        FileOutputStream(out).use { avg.compress(Bitmap.CompressFormat.JPEG, 98, it) }
        avg.recycle()
        val orient = runCatching {
            ExifInterface(frames[0].absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        runCatching {
            ExifInterface(out.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orient.toString())
                saveAttributes()
            }
        }
        return out
    }

    /** Jalur cadangan: foto asli + LUT saja, supaya warna LUT tetap ikut tersimpan. */
    private suspend fun saveLutFallback(
        file: File,
        settings: CameraSettings,
        activeLut: Lut?,
        deviceTier: DeviceTier,
        mirror: Boolean
    ): String {
        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: error("Gagal decode cadangan")
        val upright = applyExifOrientation(decoded, file.absolutePath)
        val cropped = cropToSelectedAspect(upright, settings.aspectRatio.ratio)
        if (decoded !== upright && !decoded.isRecycled) decoded.recycle()
        if (upright !== cropped && !upright.isRecycled) upright.recycle()
        val graded = imageProcessor.applyLutOnly(cropped, settings, activeLut, deviceTier)
        try {
            return saveBitmapToMediaStore(graded, settings, mirror).also { writeLutMetadata(it, settings, activeLut); writeXmpMetadata(it, settings, activeLut) }
        } finally {
            if (graded !== cropped && !graded.isRecycled) graded.recycle()
            if (!cropped.isRecycled) cropped.recycle()
        }
    }

    private fun saveRaw(file: File, settings: CameraSettings): String {
        return insertPhoto(settings) { out -> file.inputStream().use { it.copyTo(out) } }
    }

    private val pendingDir = File(context.filesDir, "pending").apply { mkdirs() }
    private val queue = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()
    val events = MutableSharedFlow<String>(extraBufferCapacity = 16)

    init {
        // Pulihkan foto yang belum sempat diproses karena aplikasi ditutup.
        val leftovers = pendingDir.listFiles().orEmpty()
        queue.launch {
            leftovers.forEach { f ->
                runCatching { if (f.length() > 0) saveRaw(f, CameraSettings()); f.delete() }
            }
        }
    }

    private suspend fun processAndSave(
        tempFile: File,
        settings: CameraSettings,
        activeLut: Lut?,
        deviceTier: DeviceTier,
        mirror: Boolean
    ): String {
        val decoded = BitmapFactory.decodeFile(tempFile.absolutePath)
            ?: error("Gagal decode foto mentah")
        val upright = applyExifOrientation(decoded, tempFile.absolutePath)
        val rawBitmap = cropToSelectedAspect(upright, settings.aspectRatio.ratio)
        if (decoded !== upright && !decoded.isRecycled) decoded.recycle()
        if (upright !== rawBitmap && !upright.isRecycled) upright.recycle()
        try {
            
            val processed = imageProcessor.processPhoto(
                inputBitmap = rawBitmap,
                settings = settings,
                activeLut = activeLut,
                deviceTier = deviceTier
            )
            
            try {
                return saveBitmapToMediaStore(processed, settings, mirror).also { writeLutMetadata(it, settings, activeLut); writeXmpMetadata(it, settings, activeLut) }
            } finally {
                if (processed !== rawBitmap) bitmapPool.release(processed)
            }
        } finally {
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = runCatching { ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
        ) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Center-crop to the selected ratio; this changes framing, never pixel geometry. */
    private fun cropToSelectedAspect(bitmap: Bitmap, requestedRatio: Float): Bitmap {
        if (bitmap.width <= 0 || bitmap.height <= 0 || requestedRatio <= 0f) return bitmap
        val targetRatio = if (bitmap.height > bitmap.width) 1f / requestedRatio else requestedRatio
        val currentRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val cropWidth: Int
        val cropHeight: Int
        if (currentRatio > targetRatio) {
            cropHeight = bitmap.height
            cropWidth = (bitmap.height * targetRatio).toInt().coerceIn(1, bitmap.width)
        } else {
            cropWidth = bitmap.width
            cropHeight = (bitmap.width / targetRatio).toInt().coerceIn(1, bitmap.height)
        }
        if (cropWidth == bitmap.width && cropHeight == bitmap.height) return bitmap
        val left = (bitmap.width - cropWidth) / 2
        val top = (bitmap.height - cropHeight) / 2
        return Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
    }

    private suspend fun takeToTempFile(imageCapture: ImageCapture, outFile: File) =
        suspendCancellableCoroutine<Unit> { cont ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                }
            )
        }

    /** Menulis nama LUT, intensitas, dan zoom ke EXIF. Hanya saat LUT benar-benar aktif. */
    private fun writeLutMetadata(uriString: String, settings: CameraSettings, lut: Lut?) {
        if (lut == null || !settings.lutActive) return
        runCatching {
            val uri = android.net.Uri.parse(uriString)
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                val text = "FGCAM; LUT=${lut.name}; intensitas=${"%.2f".format(settings.lutIntensity)}; zoom=${"%.1f".format(settings.zoomRatio)}x"
                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, text)
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, text)
                exif.saveAttributes()
            }
        }.onFailure { Timber.w(it, "Metadata LUT gagal ditulis") }
    }

    /** Menulis metadata XMP (namespace fgcam) ke foto JPEG. Berlaku untuk semua foto, dengan atau tanpa LUT. */
    private fun writeXmpMetadata(uriString: String, settings: CameraSettings, lut: Lut?) {
        runCatching {
            val resolver = context.contentResolver
            val uri = android.net.Uri.parse(uriString)
            val original = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            val props = linkedMapOf(
                "Pipeline" to "FGCAM-XMP-1",
                "Mode" to settings.mode.name,
                "Zoom" to "%.1f".format(settings.zoomRatio),
                "LutAktif" to (if (lut != null && settings.lutActive) "true" else "false"),
                "LutNama" to (if (lut != null && settings.lutActive) lut.name else ""),
                "LutIntensitas" to (if (lut != null && settings.lutActive) "%.2f".format(settings.lutIntensity) else ""),
                "BingkaiKaca" to settings.glassFrameEnabled.toString()
            )
            val packet = com.fgcam.app.util.JpegXmp.build(props)
            val withXmp = com.fgcam.app.util.JpegXmp.inject(original, packet)
            resolver.openOutputStream(uri, "wt")?.use { it.write(withXmp) }
        }.onFailure { Timber.w(it, "Metadata XMP gagal ditulis") }
    }

    private fun saveBitmapToMediaStore(bitmap: Bitmap, settings: CameraSettings, mirror: Boolean): String {
        val source = if (mirror) {
            val matrix = android.graphics.Matrix().apply { preScale(-1f, 1f) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
        val framed = if (settings.glassFrameEnabled) {
            runCatching { GlassFrame.wrap(source) }.getOrDefault(source)
        } else {
            source
        }
        try {
            return insertPhoto(settings) { out ->
                framed.compress(Bitmap.CompressFormat.JPEG, 97, out)
            }
        } finally {
            if (framed !== source) framed.recycle()
            if (source !== bitmap) source.recycle()
        }
    }

    /** Menyimpan foto LIVE sebagai GIF animasi di Pictures/FGCAM. Mengembalikan URI/path. */
    fun saveLiveGif(base: String, frames: List<android.graphics.Bitmap>): String {
        val bytes = GifEncoder.encode(frames)
        val fileName = "$base.gif"
        val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/gif")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FGCAM/$day")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Gagal membuat entri GIF")
        try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Gagal menulis GIF")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
            }
        } catch (e: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
        return uri.toString()
    }

    private fun insertPhoto(settings: CameraSettings, write: (java.io.OutputStream) -> Unit): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val fileName = LiveNaming.base?.let { "$it.jpg" } ?: "FGCAM_${settings.mode.name}_$timestamp.jpg"
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "FGCAM/$day"
            )
            dir.mkdirs()
            val target = File(dir, fileName)
            target.outputStream().use(write)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATA, target.absolutePath)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            return uri?.toString() ?: target.absolutePath
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FGCAM/$day")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Gagal membuat entri MediaStore")
        try {
            context.contentResolver.openOutputStream(uri)?.use(write)
                ?: error("Gagal membuka output stream MediaStore")
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
        context.contentResolver.update(
            uri,
            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
            null, null
        )
        return uri.toString()
    }
}
