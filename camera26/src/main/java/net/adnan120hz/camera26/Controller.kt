package net.adnan120hz.camera26

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.Dispatchers
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

suspend fun <T> ListenableFuture<T>.awaitValue(executor: Executor): T =
    suspendCancellableCoroutine { cont ->
        addListener({
            try {
                cont.resume(get())
            } catch (e: Throwable) {
                cont.resumeWithException(e)
            }
        }, executor)
    }

class CameraController(private val context: Context) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    var provider: ProcessCameraProvider? = null
        private set
    var extensionsManager: ExtensionsManager? = null
        private set
    var camera: Camera? = null
        private set

    /** Real device/HAL capability snapshot; feature UI should gate on these facts. */
    var engineProfile: CameraEngineProfile = CameraEngineProfile()
        private set

    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var lutEffect: LutEffect? = null
    private var recording: Recording? = null

    /** Photo post-processing (portrait segmentation, grading) off the main thread. */
    private val processingExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    // Camera2 interop options applied together so neither overwrites the other.
    private var fpsWanted: Int? = null
    private var stabWanted: Boolean? = null

    /**
     * Total zoom ratio to apply as a centred SCALER_CROP_REGION when the
     * user zooms past CameraX's own zoom range (2.0.0 item 3); null = no
     * override, CameraX zoom rules. Updated per animation frame but only
     * re-applied when it moved meaningfully.
     */
    @Volatile private var zoomCropRatio: Float? = null

    // fix11 zoom-lag throttle state: crop applies are capped at ~25/s
    // with a trailing flush, and a rect identical to the last applied one
    // is never re-sent to the HAL.
    @Volatile private var lastAppliedCropRect: android.graphics.Rect? = null
    @Volatile private var pendingCropRatio: Float? = null
    @Volatile private var lastCropApplyMs = 0L
    private val cropFlushScheduled =
        java.util.concurrent.atomic.AtomicBoolean(false)
    private val cropFlushExecutor =
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "camera26-zoomcrop").apply { isDaemon = true }
        }

    private companion object {
        /** Minimum gap between crop-region applies while zooming (≈25/s). */
        const val CROP_APPLY_MIN_INTERVAL_MS = 40L
    }

    // Sensor active-array cache for the crop-zoom path: a fixed fact per
    // bound camera, fetched once instead of on every zoom frame.
    private var aaCacheFor: Camera? = null
    private var aaCache: android.graphics.Rect? = null

    private fun activeArrayCached(cam: Camera): android.graphics.Rect? {
        if (aaCacheFor === cam) return aaCache
        val aa = try {
            Camera2CameraInfo.from(cam.cameraInfo)
                .getCameraCharacteristic(
                    android.hardware.camera2.CameraCharacteristics
                        .SENSOR_INFO_ACTIVE_ARRAY_SIZE
                )
        } catch (e: Throwable) {
            null
        }
        aaCacheFor = cam
        aaCache = aa
        return aa
    }

    // ----------------------------------------------------------- foto live
    private val livePhoto = LivePhotoCaptureManager(context)
    private var liveBusy = false

    /** Aktifkan saat mode Live dipilih. false = video tidak tersedia. */
    fun startLive(withAudio: Boolean): Boolean {
        val vc = videoCapture ?: return false
        livePhoto.start(vc) { withAudio }
        return true
    }

    fun stopLive() = livePhoto.stop()

    fun takeLivePhoto(onSaved: (Uri) -> Unit, onError: (String) -> Unit) {
        val ic = imageCapture ?: return onError("Kamera belum siap")
        if (liveBusy) return onError("Foto live masih diproses")
        val shutterMs = livePhoto.beginCapture() ?: return onError("Live belum siap")
        val halfMs = AiLut.liveHalfMs(context)
        liveBusy = true
        fun fail(message: String) {
            livePhoto.cancelCapture()
            liveBusy = false
            onError(message)
        }
        ic.takePicture(mainExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val jpeg = try {
                    val buffer = image.planes[0].buffer
                    val raw = ByteArray(buffer.remaining()).also { buffer.get(it) }
                    val degrees = image.imageInfo.rotationDegrees
                    withOrientation(raw, degrees)
                } catch (e: Throwable) {
                    null
                } finally {
                    image.close()
                }
                if (jpeg == null) return fail("Gagal memproses foto")
                MainScope().launch {
                    var segment: java.io.File? = null
                    val clip = java.io.File(context.cacheDir, "live_clip.mp4")
                    try {
                        delay(halfMs)
                        segment = livePhoto.finishCapture() ?: error("Video live gagal")
                        val uri = withContext(Dispatchers.IO) {
                            val merged = buildLiveJpeg(jpeg, segment!!, clip, shutterMs, halfMs)
                            val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + "_MP.jpg"
                            saveJpeg(merged, name)
                        }
                        if (uri != null) onSaved(uri) else onError("Gagal menyimpan foto")
                    } catch (e: Throwable) {
                        onError(e.message ?: "Foto live gagal")
                    } finally {
                        livePhoto.cancelCapture()
                        segment?.delete()
                        clip.delete()
                        liveBusy = false
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) = fail("Gagal mengambil foto")
        })
    }

    /** Pastikan arah putar tercatat di EXIF JPEG. */
    private fun withOrientation(jpeg: ByteArray, degrees: Int): ByteArray {
        val file = java.io.File.createTempFile("live_", ".jpg", context.cacheDir)
        return try {
            file.writeBytes(jpeg)
            val exif = android.media.ExifInterface(file.absolutePath)
            val current = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 0)
            if (current == 0 && degrees != 0) {
                val value = when (degrees) { 90 -> 6; 180 -> 3; else -> 8 }
                exif.setAttribute(android.media.ExifInterface.TAG_ORIENTATION, value.toString())
                exif.saveAttributes()
            }
            file.readBytes()
        } finally {
            file.delete()
        }
    }

    val recordingActive: Boolean get() = recording != null
    val videoReady: Boolean get() = videoCapture != null

    /** Release the camera completely (the EIS GL pipeline takes over). */
    fun unbindAll() {
        livePhoto.stop()
        try {
            provider?.unbindAll()
        } catch (e: Throwable) { /* already unbound */ }
        camera = null
        imageCapture = null
        videoCapture = null
    }

    suspend fun initProvider(): ProcessCameraProvider {
        provider?.let { return it }
        engineProfile = inspectCameraEngine(context.applicationContext)
        val p = ProcessCameraProvider.getInstance(context).awaitValue(mainExecutor)
        provider = p
        return p
    }

    suspend fun initExtensions(p: ProcessCameraProvider) {
        try {
            extensionsManager =
                ExtensionsManager.getInstanceAsync(context, p).awaitValue(mainExecutor)
        } catch (e: Throwable) {
            extensionsManager = null
        }
    }

    private fun baseSelector(front: Boolean, sessionCameraId: String?): CameraSelector {
        val b = CameraSelector.Builder()
            .requireLensFacing(
                if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            )
        if (sessionCameraId != null) {
            b.addCameraFilter { infos ->
                infos.filter { info ->
                    try {
                        Camera2CameraInfo.from(info).cameraId == sessionCameraId
                    } catch (e: Throwable) {
                        false
                    }
                }.toMutableList()
            }
        }
        return b.build()
    }

    /**
     * Bind Preview + ImageCapture (+ VideoCapture unless an extension mode is
     * active). Returns true on success; falls back to the default camera
     * before giving up so the viewfinder never stays dead silently.
     */
    fun bind(
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        front: Boolean,
        sessionCameraId: String?,
        extensionMode: Int,
        aspect: PhotoAspect,
        videoQuality: Quality,
        screenW: Int,
        screenH: Int,
        videoOnly: Boolean = false
    ): Boolean {
        val p = provider ?: return false

        // Mode Video: Preview + VideoCapture saja (kombinasi paling aman).
        // Bila gagal, lanjut ke jalur biasa di bawah.
        if (videoOnly && extensionMode == ExtensionMode.NONE) {
            val plainSel = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            for (sel in listOf(baseSelector(front, sessionCameraId), plainSel)) {
                if (bindOnce(p, lifecycleOwner, surfaceProvider, sel, extensionMode, aspect, videoQuality, screenW, screenH, withPhoto = false)) return true
            }
        }

        val base = baseSelector(front, sessionCameraId)
        val selector = if (extensionMode != ExtensionMode.NONE && extensionsManager != null) {
            try {
                extensionsManager!!.getExtensionEnabledCameraSelector(base, extensionMode)
            } catch (e: Throwable) {
                base
            }
        } else base

        if (bindOnce(p, lifecycleOwner, surfaceProvider, selector, extensionMode, aspect, videoQuality, screenW, screenH)) {
            return true
        }
        // Fallback 1: default camera, no extension, no physical-lens filter.
        if (extensionMode != ExtensionMode.NONE || sessionCameraId != null) {
            val plain = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            if (bindOnce(p, lifecycleOwner, surfaceProvider, plain, ExtensionMode.NONE, aspect, videoQuality, screenW, screenH)) {
                return true
            }
        }
        // Fallback 2 (last resort): preview + photo only, so the viewfinder
        // never stays dead on an exotic device. Video reports "not ready".
        val plain = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        return bindOnce(
            p, lifecycleOwner, surfaceProvider, plain,
            ExtensionMode.NONE, aspect, videoQuality, screenW, screenH, withVideo = false
        )
    }

    private fun bindOnce(
        p: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        surfaceProvider: Preview.SurfaceProvider,
        selector: CameraSelector,
        extensionMode: Int,
        aspect: PhotoAspect,
        videoQuality: Quality,
        screenW: Int,
        screenH: Int,
        withVideo: Boolean = true,
        withPhoto: Boolean = true
    ): Boolean {
        return try {
            livePhoto.stop()
            p.unbindAll()
            lutEffect?.release()
            lutEffect = null
            // Screen-matched preview (the user's core complaint): rank every
            // supported preview size by how close its aspect ratio is to the
            // DISPLAY's aspect ratio, then by closeness to the display's pixel
            // count, so the viewfinder fills this phone's screen with the
            // correct crop at the display's own resolution — never
            // stretched, never a fixed one-size buffer.
            val screenLong = maxOf(screenW, screenH).coerceAtLeast(1)
            val screenShort = minOf(screenW, screenH).coerceAtLeast(1)
            val screenAspect = screenLong.toDouble() / screenShort.toDouble()
            val screenArea = screenW.toDouble() * screenH.toDouble()
            val previewSelector = ResolutionSelector.Builder()
                .setResolutionFilter { sizes, _ ->
                    sizes.sortedBy { s ->
                        val long = maxOf(s.width, s.height).coerceAtLeast(1)
                        val short = minOf(s.width, s.height).coerceAtLeast(1)
                        val aspectScore = kotlin.math.abs(kotlin.math.ln((long.toDouble() / short.toDouble()) / screenAspect))
                        val area = s.width.toDouble() * s.height.toDouble()
                        val areaScore = kotlin.math.abs(kotlin.math.ln(area / screenArea))
                        aspectScore * 2.0 + areaScore
                    }
                }
                .build()
            val preview = Preview.Builder()
                .setResolutionSelector(previewSelector)
                .build()
            preview.setSurfaceProvider(surfaceProvider)

            val ratio = if (aspect == PhotoAspect.RATIO_16_9) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
            val resSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    AspectRatioStrategy(ratio, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                )
                .setResolutionStrategy(androidx.camera.core.resolutionselector.ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()
            val ic = ImageCapture.Builder().also { sharpen(it) }
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(100)
                .setResolutionSelector(resSelector)
                .build()

            camera = if (extensionMode != ExtensionMode.NONE || !withVideo) {
                // CameraX Extensions support Preview + ImageCapture only; the
                // photo-only fallback also skips VideoCapture.
                videoCapture = null
                p.bindToLifecycle(lifecycleOwner, selector, preview, ic)
            } else {
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        // Kualitas pilihan pengguna dulu; bila tidak didukung,
                        // turun berurutan FHD -> HD -> SD (urutan dari CameraSend).
                        QualitySelector.fromOrderedList(
                            listOf(videoQuality, Quality.FHD, Quality.HD, Quality.SD).distinct(),
                            FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                        )
                    )
                    .build()
                val vc = VideoCapture.withOutput(recorder)
                videoCapture = vc
                if (withPhoto) p.bindToLifecycle(lifecycleOwner, selector, preview, ic, vc)
                else {
                    // Mode Video: pasang LUT aktif; bila ditolak perangkat, rekam tanpa LUT.
                    val effect = LutEffect.create(context)
                    val withLut = effect?.let {
                        runCatching {
                            p.bindToLifecycle(lifecycleOwner, selector,
                                androidx.camera.core.UseCaseGroup.Builder()
                                    .addUseCase(preview).addUseCase(vc).addEffect(it).build())
                        }.getOrNull()
                    }
                    if (withLut != null) { lutEffect = effect; withLut }
                    else {
                        effect?.release()
                        p.unbindAll()
                        p.bindToLifecycle(lifecycleOwner, selector, preview, vc)
                    }
                }
            }
            imageCapture = if (withPhoto) ic else null
            true
        } catch (e: Throwable) {
            false
        }
    }

    // ------------------------------------------------------------- controls

    fun setFlashMode(f: FlashSetting) {
        imageCapture?.flashMode = when (f) {
            FlashSetting.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
        }
    }

    fun setTorch(on: Boolean) {
        try {
            camera?.cameraControl?.enableTorch(on)
        } catch (e: Throwable) { /* no torch on this camera */ }
    }

    fun setExposure(index: Int) {
        try {
            camera?.cameraControl?.setExposureCompensationIndex(index)
        } catch (e: Throwable) { /* unsupported */ }
    }

    /** Returns (minIndex, maxIndex, step) or null when exposure comp is unsupported. */
    fun readExposureState(): Triple<Int, Int, Float>? {
        val es = camera?.cameraInfo?.exposureState ?: return null
        if (!es.isExposureCompensationSupported) return null
        return Triple(
            es.exposureCompensationRange.lower,
            es.exposureCompensationRange.upper,
            es.exposureCompensationStep.toFloat()
        )
    }

    /** Returns (minZoomRatio, maxZoomRatio) of the bound camera. */
    fun readZoomState(): Pair<Float, Float>? {
        val zs = camera?.cameraInfo?.zoomState?.value ?: return null
        return zs.minZoomRatio to zs.maxZoomRatio
    }

    fun applyZoomRatio(ratio: Float) {
        try {
            camera?.cameraControl?.setZoomRatio(ratio)
        } catch (e: Throwable) { /* unsupported */ }
    }

    /**
     * Zoom past CameraX's advertised maximum (2.0.0 item 3): a total ratio
     * above the range is applied as a centred crop of the sensor's active
     * array via SCALER_CROP_REGION, with CONTROL_ZOOM_RATIO pinned to 1.0
     * so the HAL never double-zooms. Every stream (preview, photo, video)
     * reads the same capture request, so what the finder shows is what
     * gets captured. null clears the override. HALs may clamp the crop to
     * their own minimum crop size — that is a device-truth caveat recorded
     * in the audit report, not something the app can read back (CameraX
     * 1.4.2 interop exposes no capture-result listener).
     */
    fun setZoomCropOverride(totalRatio: Float?) {
        val v = totalRatio?.takeIf { it > 1f }
        val prev = zoomCropRatio
        if (v == null && prev == null) return
        // ROMBAK zoom-lag fix: was 0.4% — during a dial/pinch sweep the
        // animator emits a value every frame, so HAL capture-request
        // options were rebuilt dozens of times per sweep on top of a
        // per-call CameraCharacteristics fetch (below). Quantise to 2%
        // steps: the crop still tracks the finger, request rebuilds drop
        // ~5x.
        if (v != null && prev != null &&
            kotlin.math.abs(v - prev) / prev < 0.02f
        ) {
            return // ignore sub-2-percent churn from the animator
        }
        if (v == null) {
            // Clearing is rare and must land immediately: reset throttle.
            lastAppliedCropRect = null
            pendingCropRatio = null
            lastCropApplyMs = 0L
        }
        zoomCropRatio = v
        applyCropOptions()
    }

    /** Centred crop rect of the active array for total ratio [zr]. */
    private fun cropRectFor(aa: android.graphics.Rect, zr: Float): android.graphics.Rect {
        val cw = (aa.width() / zr).roundToInt().coerceAtLeast(1)
        val ch = (aa.height() / zr).roundToInt().coerceAtLeast(1)
        val left = aa.left + (aa.width() - cw) / 2
        val top = aa.top + (aa.height() - ch) / 2
        return android.graphics.Rect(left, top, left + cw, top + ch)
    }

    /**
     * fix11: even past the 2% gate, a fast 40x sweep used to rebuild
     * CaptureRequestOptions on every animator step — each rebuild is a
     * Camera2 interop round-trip landing in the UI-critical zoom path
     * ("slider zoom 40x lag parah"). Now an identical rect is never
     * re-sent, applies are capped at ~25/s, and a trailing flush applies
     * the settled final rect exactly, so the reachable range is
     * unchanged — only the churn is gone.
     */
    private fun applyCropOptions() {
        val cam = camera ?: return
        val zr = zoomCropRatio ?: run {
            applyCamera2Options() // clear path: immediate, unthrottled
            return
        }
        val aa = activeArrayCached(cam)
        val rect = if (aa != null && aa.width() > 0 && aa.height() > 0) {
            cropRectFor(aa, zr)
        } else {
            null
        }
        if (rect != null && rect == lastAppliedCropRect) return // identical: skip
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCropApplyMs < CROP_APPLY_MIN_INTERVAL_MS) {
            pendingCropRatio = zr
            scheduleCropFlush()
            return
        }
        applyCamera2Options()
        lastAppliedCropRect = rect
        lastCropApplyMs = now
        pendingCropRatio = null
    }

    private fun scheduleCropFlush() {
        if (!cropFlushScheduled.compareAndSet(false, true)) return
        try {
            cropFlushExecutor.schedule({
                cropFlushScheduled.set(false)
                val pending = pendingCropRatio
                if (pending != null && pending == zoomCropRatio) {
                    mainExecutor.execute { applyCropOptions() }
                }
            }, CROP_APPLY_MIN_INTERVAL_MS, TimeUnit.MILLISECONDS)
        } catch (e: Throwable) {
            cropFlushScheduled.set(false)
        }
    }

    fun setTargetFps(fps: Int) {
        fpsWanted = fps
        applyCamera2Options()
    }

    /** Action mode: real video stabilization via Camera2 interop. */
    fun setVideoStabilization(on: Boolean) {
        stabWanted = on
        applyCamera2Options()
    }

    private fun applyCamera2Options() {
        val cam = camera ?: return
        try {
            val control = Camera2CameraControl.from(cam.cameraControl)
            val builder = CaptureRequestOptions.Builder()
            fpsWanted?.let { fps ->
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(fps, fps)
                )
            }
            stabWanted?.let { on ->
                builder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    if (on) 1 else 0 // 1 = CONTROL_VIDEO_STABILIZATION_MODE_ON
                )
            }
            zoomCropRatio?.let { zr ->
                // Active-array size is a fixed per-camera fact: read it
                // ONCE per bound camera and cache it. The old code fetched
                // the CameraCharacteristics on every accepted zoom frame —
                // interop conversion churn right in the zoom path (part of
                // the "zoom lambat/lag" report).
                val aa = activeArrayCached(cam)
                if (aa != null && aa.width() > 0 && aa.height() > 0) {
                    builder.setCaptureRequestOption(
                        CaptureRequest.SCALER_CROP_REGION,
                        cropRectFor(aa, zr)
                    )
                    builder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_ZOOM_RATIO, 1.0f
                    )
                }
            }
            control.setCaptureRequestOptions(builder.build())
        } catch (e: Throwable) { /* device clamps silently */ }
    }

    fun startFocus(point: MeteringPoint, lock: Boolean) {
        val cam = camera ?: return
        try {
            val builder = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
            if (lock) {
                builder.setAutoCancelDuration(365, TimeUnit.DAYS)
            } else {
                builder.setAutoCancelDuration(4, TimeUnit.SECONDS)
            }
            cam.cameraControl.startFocusAndMetering(builder.build())
        } catch (e: Throwable) { /* metering unsupported */ }
    }

    fun cancelFocus() {
        try {
            camera?.cameraControl?.cancelFocusAndMetering()
        } catch (e: Throwable) { /* ignore */ }
    }

    /** Minta ISP memakai pengurang noise, penajam tepi, dan stabilisasi lensa terbaiknya. */
    @androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
    private fun sharpen(builder: ImageCapture.Builder) {
        // Halus: pengurang noise kuat (default). Tajam: tepi dipertegas, noise sedikit lebih terlihat.
        val tajam = AiLut.sharpTajam(context)
        androidx.camera.camera2.interop.Camera2Interop.Extender(builder)
            .setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE,
                if (tajam) CaptureRequest.NOISE_REDUCTION_MODE_FAST else CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
            .setCaptureRequestOption(CaptureRequest.EDGE_MODE,
                if (tajam) CaptureRequest.EDGE_MODE_HIGH_QUALITY else CaptureRequest.EDGE_MODE_FAST)
            .setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY)
            .setCaptureRequestOption(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON)
    }

    // ------------------------------------------------------------- capture

    fun takePhoto(
        squareCrop: Boolean,
        gradeMatrix: FloatArray? = null,
        portraitStrength: Float? = null,
        focusEffect: String = "off",
        focusBlurStrength: Float = 0.72f,
        focusRadius: Float = 0.42f,
        photoConfig: PhotoConfig? = null,
        sunlightProtection: Boolean = true,
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit,
        onNotice: (String) -> Unit = {}
    ) {
        val ic = imageCapture ?: run { onError("Kamera belum siap"); return }
        fun process(bmp: Bitmap) {
                processingExecutor.execute {
                    fun finish(processed: Bitmap, notice: String? = null) {
                        try {
                            // CONFIG (the app's own quality settings) is
                            // applied for real, after any colour grade.
                            // Natural baseline tuning is applied when the user has
                            // not selected a manual preset: restrained detail, colour
                            // and tonal lift without an aggressive HDR/cartoon look.
                            // Otomatis: hanya aktif saat ada silau/terik matahari.
                            val sunlightBalanced = SunlightProcessor.applyIfGlare(processed)
                            val effectiveConfig = photoConfig ?: PhotoConfig(
                                sharpness = 0.055f,
                                saturation = 1.025f,
                                contrast = 1.015f,
                                gamma = 1.01f,
                                denoise = 0.14f
                            )
                            val configured = if (!effectiveConfig.isNeutral) {
                                PhotoConfigProcessor.apply(sunlightBalanced, effectiveConfig)
                            } else {
                                sunlightBalanced
                            }
                            val (edited, aiNote) = AiLut.apply(context, configured)
                            val finalBmp = if (squareCrop) cropBitmapToSquare(edited) else edited
                            val baos = ByteArrayOutputStream()
                            finalBmp.compress(Bitmap.CompressFormat.JPEG, 97, baos)
                            val uri = saveJpeg(baos.toByteArray())
                            if (uri != null) {
                                onSaved(uri)
                                (aiNote ?: notice)?.let { onNotice(it) }
                            } else {
                                onError("Gagal menyimpan foto")
                            }
                        } catch (e: Throwable) {
                            onError("Gagal menyimpan foto")
                        }
                    }
                    when {
                        focusEffect == "center" -> finish(CenterFocusProcessor.apply(bmp, focusBlurStrength, focusRadius))
                        focusEffect == "subject" -> PortraitProcessor.process(bmp, focusBlurStrength) { result ->
                            if (result != null) finish(result)
                            else finish(bmp, "Subjek manusia tidak terdeteksi — foto asli disimpan")
                        }
                        portraitStrength != null ->
                            PortraitProcessor.process(bmp, portraitStrength) { result ->
                                // Portrait lighting grades the composited
                                // portrait for real (same matrix pipeline).
                                val graded = if (gradeMatrix != null) {
                                    applyGrade(result ?: bmp, gradeMatrix)
                                } else {
                                    result ?: bmp
                                }
                                if (result != null) {
                                    finish(graded)
                                } else {
                                    // Honest fallback: keep the photo, say so.
                                    finish(graded, "Subjek tidak terdeteksi jelas — foto disimpan tanpa blur latar")
                                }
                            }
                        gradeMatrix != null -> finish(applyGrade(bmp, gradeMatrix))
                        else -> finish(bmp)
                    }
                }
        }
        if (AiLut.hdr(context)) {
            if (hdrBusy) return onNotice("Tahan sebentar, HDR sedang memotret")
            hdrBusy = true
            captureHdr { bmp -> if (bmp == null) onError("Gagal mengambil foto HDR") else process(bmp) }
            return
        }
        ic.takePicture(mainExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                // Every still photo passes through the restrained natural
                // finishing stage above, so avoid the untouched-JPEG fast path.
                val needsBitmap = true
                if (!needsBitmap) {
                    // Fast path: save the captured JPEG untouched.
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
                        image.close()
                        processingExecutor.execute {
                            val uri = saveJpeg(bytes)
                            if (uri != null) onSaved(uri) else onError("Gagal menyimpan foto")
                        }
                    } catch (e: Throwable) {
                        try { image.close() } catch (_: Throwable) { }
                        onError("Gagal memproses foto")
                    }
                    return
                }
                val bmp = try {
                    imageProxyToBitmap(image)
                } catch (e: Throwable) {
                    null
                }
                try { image.close() } catch (_: Throwable) { }
                if (bmp == null) {
                    onError("Gagal memproses foto")
                    return
                }
                onProgress(0.6f)
                process(bmp)
            }

            override fun onError(exception: ImageCaptureException) {
                onError("Gagal mengambil foto")
            }
        })
    }

    /** HDR Ultra: foto gelap, normal, terang lalu digabung. */
    private var hdrBusy = false

    /** Progres 0..1 untuk lingkaran di layar saat foto diproses. */
    var onProgress: (Float) -> Unit = {}
    private val decodeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun captureHdr(onResult: (Bitmap?) -> Unit) {
        val state = readExposureState()
        val start = state?.first ?: 0
        val range = camera?.cameraInfo?.exposureState?.exposureCompensationRange
        val step = state?.third ?: 0f
        val two = if (step > 0f) (2f / step).toInt() else 0
        val indexes = listOf(start - two, start, start + two)
            .map { if (range != null) it.coerceIn(range.lower, range.upper) else start }
        val shots = mutableListOf<Bitmap>()
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        fun next(i: Int) {
            if (i == indexes.size) {
                setExposure(start)
                hdrBusy = false
                onProgress(0.85f)
                processingExecutor.execute {
                    val out = try { Hdr.fuse(shots) } catch (e: Throwable) { shots.getOrNull(1) }
                    onResult(out)
                }
                return
            }
            setExposure(indexes[i])
            handler.postDelayed({
                captureBitmap({ Hdr.limit(it) }) { bmp ->
                    if (bmp == null) { setExposure(start); hdrBusy = false; onResult(null) }
                    else {
                        shots.add(bmp)
                        onProgress(0.2f + 0.2f * (i + 1))
                        next(i + 1)
                    }
                }
            }, 100)
        }
        next(0)
    }

    /** Capture one still as a rotated Bitmap (time-lapse frame source). */
    fun captureBitmap(transform: (Bitmap) -> Bitmap = { it }, onResult: (Bitmap?) -> Unit) {
        val ic = imageCapture ?: run { onResult(null); return }
        try {
            ic.takePicture(decodeExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = try {
                        transform(imageProxyToBitmap(image)!!)
                    } catch (e: Throwable) {
                        null
                    }
                    try { image.close() } catch (_: Throwable) { }
                    mainExecutor.execute { onResult(bmp) }
                }

                override fun onError(exception: ImageCaptureException) {
                    mainExecutor.execute { onResult(null) }
                }
            })
        } catch (e: Throwable) {
            onResult(null)
        }
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("decode failed")
        val rotation = image.imageInfo.rotationDegrees
        if (rotation != 0) {
            val m = Matrix().apply { postRotate(rotation.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        return bmp
    }

    /** Apply a real colour grade (FILTER / STYLES) to the captured photo. */
    private fun applyGrade(src: Bitmap, matrix: FloatArray): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix))
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun cropBitmapToSquare(bmp: Bitmap): Bitmap {
        val side = min(bmp.width, bmp.height)
        return Bitmap.createBitmap(
            bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side
        )
    }

    private fun saveJpeg(
        bytes: ByteArray,
        name: String = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + ".jpg"
    ): Uri? {
        val id = SaveNotice.start(context)
        // Foto live punya video di dalam file, jadi tidak diolah ulang.
        val data = if (name.endsWith("_MP.jpg")) bytes else GlassMark.apply(bytes)
        val uri = try { writeJpeg(data, name) } catch (e: Throwable) { null }
        SaveNotice.done(context, id, uri)
        return uri
    }

    private fun writeJpeg(bytes: ByteArray, name: String): Uri? {
        val resolver = context.contentResolver
        // Android 9 ke bawah: tulis file ke DCIM lalu daftarkan ke galeri.
        if (android.os.Build.VERSION.SDK_INT < 29) {
            return try {
                @Suppress("DEPRECATION")
                val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera")
                dir.mkdirs()
                val file = java.io.File(dir, name)
                file.writeBytes(bytes)
                @Suppress("DEPRECATION")
                val legacy = ContentValues().apply {
                    put(MediaStore.Images.Media.DATA, file.absolutePath)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                }
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, legacy)
            } catch (e: Exception) {
                null // izin Penyimpanan belum diberikan
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    // ------------------------------------------------------------- video

    var lastVideoError = 0
        private set

    fun startRecording(withAudio: Boolean, onFinalize: (Uri?, Boolean) -> Unit) {
        val vc = videoCapture ?: run { onFinalize(null, false); return }
        val name = "VID_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Camera26")
            }
        }
        val output = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        var pending = vc.output.prepareRecording(context, output)
        if (withAudio) pending = pending.withAudioEnabled()
        var noticeId = 0
        recording = pending.start(mainExecutor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                // Sebagian error tetap menghasilkan file yang bisa diputar.
                val usable = event.error in listOf(
                    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
                    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
                    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE
                ) && event.recordingStats.recordedDurationNanos > 0 &&
                    event.outputResults.outputUri != Uri.EMPTY
                val ok = !event.hasError() || usable
                lastVideoError = event.error
                noticeId = SaveNotice.start(context, true)
                SaveNotice.done(context, noticeId, if (ok) event.outputResults.outputUri else null, true)
                recording = null
                onFinalize(if (ok) event.outputResults.outputUri else null, ok)
            }
        }
    }

    fun stopRecording() {
        try {
            recording?.stop()
        } catch (e: Throwable) { /* already stopped */ }
        recording = null
    }
}
