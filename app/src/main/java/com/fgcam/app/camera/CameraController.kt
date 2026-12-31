package com.fgcam.app.camera
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async

import com.fgcam.app.domain.model.lutActive
import com.fgcam.app.processing.LutApplier

import com.fgcam.app.processing.BitmapPool

import android.graphics.Bitmap

import kotlin.math.roundToInt

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.os.Trace
import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.core.content.ContextCompat
import androidx.camera.core.CameraEffect
import androidx.camera.media3.effect.Media3Effect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.domain.model.CameraSettings
import com.fgcam.app.domain.model.DeviceTier
import com.fgcam.app.domain.model.FlashMode
import com.fgcam.app.domain.model.Lut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.concurrent.Executors

class CameraController(
    private val context: Context,
    private val cameraXSetup: CameraXSetup,
    private val photoCaptureManager: PhotoCaptureManager,
    private val videoRecorder: VideoRecorder,
    private val capabilityChecker: CapabilityChecker,
    private val eisIndicatorController: EisIndicatorController,
    val focusController: FocusController,
    val zebraAnalyzer: ZebraAnalyzer
) {
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var lastBindKey: String? = null
    private val rawDngCapture = RawDngCapture(context.applicationContext)
    private var lastLifecycleOwner: LifecycleOwner? = null
    private var lastPreviewView: PreviewView? = null

    val peakingAnalyzer = PeakingAnalyzer()
    private val lutPreview by lazy {
        LutPreviewAnalyzer(LutApplier(context.applicationContext, BitmapPool()))
    }
    val lutPreviewFrame: StateFlow<Bitmap?> get() = lutPreview.frame
    private val analysisHub by lazy {
        FrameAnalysisHub(
            zebraAnalyzer,
            peakingAnalyzer,
            { currentSettings.zebraEnabled },
            { currentSettings.peakingEnabled },
            lutPreview,
            {
                // Saat pipeline GPU aktif, preview sudah di-grade di GPU: monitor CPU dimatikan.
                lutPreview.lut = currentLut.takeIf { currentSettings.lutActive && activeGpuEffect == null }
                gpuLutProcessor?.let { processor ->
                    if (lastGpuLut !== currentLut) {
                        lastGpuLut = currentLut
                        processor.setLut(currentLut)
                    }
                    processor.intensity = currentSettings.lutIntensity
                }
                lutPreview.mirror = currentLensFacing == CameraCharacteristics.LENS_FACING_FRONT
                lutPreview.intensity = currentSettings.lutIntensity
                lutPreview.sharpness = currentSettings.lutSharpness
                currentSettings.lutActive
            }
        )
    }
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeVideoEffect: Media3Effect? = null
    private var activeGpuEffect: CameraEffect? = null
    private var gpuLutProcessor: GpuLutSurfaceProcessor? = null
    private var lastGpuLut: Lut? = null
    private var gpuPreviewDisabled = false

    private var currentLensFacing = CameraCharacteristics.LENS_FACING_BACK
    private var currentSettings = CameraSettings()
    private var currentTier = DeviceTier.STANDARD
    private var currentLut: Lut? = null

    private val _cameraReady = MutableStateFlow(false)
    val cameraReady: StateFlow<Boolean> = _cameraReady.asStateFlow()

    private val _detectedObjectLabel = MutableStateFlow<String?>(null)
    val detectedObjectLabel: StateFlow<String?> = _detectedObjectLabel.asStateFlow()

    val isRecording: StateFlow<Boolean> = videoRecorder.isRecording
    val recordStartMs: StateFlow<Long> = videoRecorder.recordStartMs
    val isPaused: StateFlow<Boolean> = videoRecorder.isPaused

    fun toggleVideoPause() = videoRecorder.togglePause()

    private val _torchOn = MutableStateFlow(false)
    val torchOn: StateFlow<Boolean> = _torchOn.asStateFlow()

    fun toggleTorch() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        val next = !_torchOn.value
        cam.cameraControl.enableTorch(next)
        _torchOn.value = next
    }

    val lastSavedMediaUri: StateFlow<String?> = videoRecorder.lastSavedUri

    /**
     * Pengaturan yang benar-benar mengubah pipeline kamera. Jika key ini sama
     * dengan bind sebelumnya, kamera tidak perlu dilepas dan dipasang ulang.
     */
    private fun bindKey(settings: CameraSettings, tier: DeviceTier): String {
        val pipeline = when (settings.mode) {
            CameraMode.VIDEO, CameraMode.CINEMATIC,
            CameraMode.PORTRAIT, CameraMode.NIGHT -> settings.mode.name
            else -> "PHOTO"
        }
        return listOf(
            currentLensFacing,
            tier.name,
            pipeline,
            settings.aspectRatio.name,
            settings.eisEnabled,
            settings.oisEnabled,
            settings.walkingStabilizationEnabled,
            settings.antiShakeEnabled,
            settings.zebraEnabled,
            settings.thermalThrottled,
            settings.hdrUltraEnabled,
            // Bokeh changes the CameraX extension selector, so it must force a rebind.
            settings.aiBokehEnabled,
            settings.liveEnabled,
            settings.peakingEnabled,
            settings.videoFps,
            settings.videoResolution.name,
            settings.videoBitrate.name,
            settings.hdr10BitVideoEnabled,
            settings.photoSize,
            settings.lutActive,
            // Manual PRO capture request is baked into ImageCapture; changes must rebind it.
            settings.proIso,
            settings.proShutterNs,
            settings.proFocusDistance
        ).joinToString("|")
    }

    suspend fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        settings: CameraSettings,
        deviceTier: DeviceTier,
        activeLut: Lut?
    ) {
        Trace.beginSection("CameraController.bindCamera")
        lastLifecycleOwner = lifecycleOwner
        lastPreviewView = previewView
        try {
            val key = bindKey(settings, deviceTier)
            photoCaptureManager.mirrorFrontCapture = currentLensFacing == CameraCharacteristics.LENS_FACING_FRONT
            if (camera != null && key == lastBindKey) {
                // Hanya pengaturan yang bisa diubah langsung: tanpa unbind/rebind
                currentSettings = settings
                currentTier = deviceTier
                currentLut = activeLut
                imageCapture?.flashMode = when (settings.flashMode) {
                    FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
                    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
                }
                setZoom(settings.zoomRatio)
                applyExposure(settings)
                return
            }
            lastBindKey = null
            currentSettings = settings
            currentTier = deviceTier
            currentLut = activeLut

            val videoMode = settings.mode == CameraMode.VIDEO || settings.mode == CameraMode.CINEMATIC
            val report = capabilityChecker.inspect(currentLensFacing)
            eisIndicatorController.updateCapabilities(report.eisSupported, report.oisSupported)
            val effectiveEis = videoMode && settings.eisEnabled && report.eisSupported
            val effectiveOis = settings.oisEnabled && report.oisSupported && (!videoMode || !effectiveEis)
            eisIndicatorController.updateActive(
                eisActive = effectiveEis,
                oisActive = effectiveOis
            )

            val provider = cameraProvider ?: cameraXSetup.getCameraProvider().also {
                cameraProvider = it
            }
            livePhoto.stop()
            liveVideoCase = null
            provider.unbindAll()
            activeVideoEffect?.let { oldEffect -> runCatching { oldEffect.close() } }
            activeVideoEffect = null
            releaseGpuLut()

            val selector = cameraXSetup.resolveCameraSelector(provider, currentLensFacing, settings)
            val preview = cameraXSetup.buildPreview(settings, deviceTier, currentLensFacing).also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val useCases = mutableListOf<UseCase>(preview)
            subjectTracker.resetTracking()
            if (videoMode) {
                val vid = cameraXSetup.buildVideoCapture(settings, currentLensFacing, deviceTier)
                videoCapture = vid
                useCases.add(vid)
                // AI subject tracking can also keep autofocus on a detected object during video.
                liveAnalysisCase = null
                trackAnalysisCase = null
                if (settings.autoTrackEnabled) {
                    val track = ImageAnalysis.Builder()
                        .setTargetResolution(android.util.Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, subjectTracker) }
                    trackAnalysisCase = track
                    useCases.add(track)
                }
            } else {
                val cap = cameraXSetup.buildImageCapture(settings, currentLensFacing)
                cap.flashMode = when (settings.flashMode) {
                    FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
                    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
                }
                imageCapture = cap
                useCases.add(cap)
                videoCapture = null
                // LIVE: analisis frame untuk dirangkai menjadi GIF
                liveAnalysisCase = null
                trackAnalysisCase = null
                subjectTracker.resetTracking()
                if (settings.autoTrackEnabled && !settings.liveEnabled) {
                    val track = ImageAnalysis.Builder()
                        .setTargetResolution(android.util.Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, subjectTracker) }
                    trackAnalysisCase = track
                    useCases.add(track)
                }
                if (settings.liveEnabled) {
                    val live = cameraXSetup.buildVideoCapture(
                        settings.copy(
                            videoResolution = com.fgcam.app.domain.model.VideoResolution.HD_720,
                            videoFps = 30
                        ),
                        currentLensFacing,
                        deviceTier
                    )
                    liveVideoCase = live
                    useCases.add(live)
                }
            }

            val analysisUseCase = if (settings.zebraEnabled || settings.peakingEnabled || settings.lutActive) {
                cameraXSetup.buildImageAnalysis(analysisHub, analysisExecutor)
            } else {
                null
            }
            analysisUseCase?.let { useCases.add(it) }

            if (videoMode) {
                activeVideoEffect = HybridVideoEffect.create(
                    context = context,
                    thermalThrottled = settings.thermalThrottled,
                    lowRam = deviceTier == DeviceTier.LOW_RAM
                )
            }

            // Preview LUT GPU; di mode video juga dipakai untuk merekam (LUT ikut ke MP4).
            if (!gpuPreviewDisabled && (videoMode || settings.lutActive)) {
                activeGpuEffect = createGpuLutEffect(
                    currentLut, videoMode, settings.thermalThrottled, deviceTier == DeviceTier.LOW_RAM
                )
                if (activeGpuEffect != null && videoMode) {
                    activeVideoEffect?.let { runCatching { it.close() } }
                    activeVideoEffect = null
                }
            }

            val boundCamera = try {
                bindUseCases(provider, lifecycleOwner, selector, useCases)
            } catch (e: IllegalArgumentException) {
                // Kombinasi use case terlalu banyak untuk hardware ini: lepas analisis dulu
                Timber.w(e, "Analisis dilepas agar kamera bisa terpasang")
                analysisUseCase?.let { useCases.remove(it) }
                // HP tidak sanggup preview + foto + video: pakai cara lama (frame preview).
                liveVideoCase?.let { video ->
                    useCases.remove(video)
                    liveVideoCase = null
                    buildLiveAnalysis(settings).also {
                        liveAnalysisCase = it
                        useCases.add(it)
                    }
                }
                try {
                    bindUseCases(provider, lifecycleOwner, selector, useCases)
                } catch (e2: IllegalArgumentException) {
                    liveAnalysisCase?.let { useCases.remove(it) }
                    liveAnalysisCase = null
                    trackAnalysisCase?.let { useCases.remove(it) }
                    trackAnalysisCase = null

                    if (videoMode) {
                        // FHD may exist but fail with this device's active stream combination.
                        // Retry at 720p30 after dropping analysis to preserve a usable recorder.
                        Timber.w(e2, "Kombinasi video FHD tidak didukung; mencoba fallback HD 720p30")
                        useCases.removeAll { it is VideoCapture<*> }
                        val fallbackSettings = settings.copy(
                            videoResolution = com.fgcam.app.domain.model.VideoResolution.HD_720,
                            videoFps = 30
                        )
                        val fallbackCapture = cameraXSetup.buildVideoCapture(
                            fallbackSettings,
                            currentLensFacing,
                            deviceTier
                        )
                        videoCapture = fallbackCapture
                        useCases.add(fallbackCapture)
                        bindUseCases(provider, lifecycleOwner, selector, useCases)
                    } else {
                        // Photo mode: retry without optional live/tracking analysis.
                        Timber.w(e2, "Analisis LIVE/tracking dilepas agar foto tetap aktif")
                        bindUseCases(provider, lifecycleOwner, selector, useCases)
                    }
                }
            }
            camera = boundCamera
            liveVideoCase?.let { video -> livePhoto.start(video) { currentSettings.audioRecordingEnabled } }
            reapplyZoomWhenOpen(lifecycleOwner, boundCamera)
            // Senter hanya untuk mode video; rebind mematikannya, jadi pasang lagi.
            if (!videoMode || !boundCamera.cameraInfo.hasFlashUnit()) _torchOn.value = false
            if (_torchOn.value) boundCamera.cameraControl.enableTorch(true)
            photoCaptureManager.cameraControl = boundCamera.cameraControl
            setZoom(settings.zoomRatio)
            applyExposure(settings)
            _cameraReady.value = true
            lastBindKey = key
            Timber.d("Camera bound mode=%s lens=%d", settings.mode, currentLensFacing)
        } finally {
            Trace.endSection()
        }
    }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        useCases: List<UseCase>
    ): Camera {
        val effect: CameraEffect? = activeVideoEffect ?: activeGpuEffect
        if (effect != null) {
            try {
                val group = UseCaseGroup.Builder().apply {
                    useCases.forEach { addUseCase(it) }
                    addEffect(effect)
                }.build()
                return provider.bindToLifecycle(lifecycleOwner, selector, group)
            } catch (error: Exception) {
                Timber.w(error, "Hybrid CameraEffect tidak dapat dipasang; mencoba jalur CameraX standar")
                if (activeVideoEffect === effect) activeVideoEffect = null
                if (activeGpuEffect === effect) {
                    activeGpuEffect = null
                    releaseGpuLut()
                }
            }
        }
        return provider.bindToLifecycle(lifecycleOwner, selector, *useCases.toTypedArray())
    }

    fun switchCamera() {
        _torchOn.value = false
        currentLensFacing = if (currentLensFacing == CameraCharacteristics.LENS_FACING_BACK) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
    }

    private val _zoomInfo = MutableStateFlow(ZoomInfo())
    val zoomInfo: StateFlow<ZoomInfo> = _zoomInfo.asStateFlow()
    private var requestedZoom = 1f
    private var observedState: LiveData<CameraState>? = null
    private var stateObserver: Observer<CameraState>? = null

    /**
     * Kamera yang baru dibuka (ganti mode/lensa, kembali dari background) mulai dari 1x,
     * jadi zoom terakhir diterapkan ulang begitu statusnya OPEN.
     */
    private fun reapplyZoomWhenOpen(owner: LifecycleOwner, bound: Camera) {
        stateObserver?.let { observedState?.removeObserver(it) }
        val observer = Observer<CameraState> { state ->
            if (state.type == CameraState.Type.OPEN) setZoom(requestedZoom)
        }
        stateObserver = observer
        observedState = bound.cameraInfo.cameraState.also { it.observe(owner, observer) }
    }

    /** [zoomRatio] adalah rasio pengguna; batasnya dibaca dari kamera yang sedang aktif. */
    fun setZoom(zoomRatio: Float) {
        requestedZoom = zoomRatio
        val cam = camera ?: return
        val state = cam.cameraInfo.zoomState.value ?: return
        val hwMin = state.minZoomRatio
        val hwMax = state.maxZoomRatio.coerceAtMost(10f).coerceAtLeast(hwMin)
        // Walking stabilization memakai crop 1,1x di belakang layar.
        val walking = currentSettings.walkingStabilizationEnabled
        val factor = if (walking) 1.1f else 1f
        val min = if (walking) 1f else hwMin
        val max = (hwMax / factor).coerceAtLeast(min)
        val ratio = zoomRatio.coerceIn(min, max)
        cam.cameraControl.setZoomRatio((ratio * factor).coerceIn(hwMin, hwMax))
        _zoomInfo.value = ZoomInfo(ratio, min, max)
    }

    fun tapFocus(
        factory: MeteringPointFactory,
        x: Float,
        y: Float,
        normX: Float,
        normY: Float,
        lock: Boolean = false
    ) {
        focusController.triggerTapFocus(camera, factory, x, y, normX, normY, lock)
    }

    fun supportsRawCapture(): Boolean = rawDngCapture.capability(currentLensFacing).supported

    fun maxExposureTimeNs(): Long = cameraXSetup.maxExposureTimeNs(currentLensFacing)

    val saveEvents get() = photoCaptureManager.events

    suspend fun capturePhoto(): Result<String> {
        if (currentSettings.rawCaptureEnabled) {
            if (currentSettings.mode == CameraMode.VIDEO || currentSettings.mode == CameraMode.CINEMATIC) {
                return Result.failure(IllegalStateException("RAW/DNG hanya tersedia untuk foto"))
            }
            val owner = lastLifecycleOwner
                ?: return Result.failure(IllegalStateException("Lifecycle kamera belum siap"))
            val preview = lastPreviewView
                ?: return Result.failure(IllegalStateException("Preview kamera belum siap"))
            return runCatching {
                _cameraReady.value = false
                livePhoto.stop()
                cameraProvider?.unbindAll()
                camera = null
                lastBindKey = null
                rawDngCapture.capture(currentLensFacing)
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it) }
            ).also {
                runCatching {
                    bindCamera(owner, preview, currentSettings, currentTier, currentLut)
                }.onFailure { Timber.e(it, "Gagal memulihkan preview setelah RAW capture") }
            }
        }
        val cap = imageCapture ?: return Result.failure(IllegalStateException("ImageCapture belum siap"))
        if (currentSettings.liveEnabled && liveVideoCase != null && !isVideoMode()) {
            return captureLiveVideo(cap)
        }
        if (currentSettings.liveEnabled && liveAnalysisCase != null && !isVideoMode()) {
            return captureLive(cap)
        }
        if (currentSettings.mode == com.fgcam.app.domain.model.CameraMode.NIGHT &&
            com.fgcam.app.domain.model.ProcessingProfile.forTier(currentTier).nightFrames > 1) {
            return photoCaptureManager.captureNightBurst(cap, currentSettings, currentLut, currentTier)
        }
        return photoCaptureManager.captureSingle(
            cap, currentSettings, currentLut, currentTier
        )
    }

    @Volatile
    private var liveBusy = false

    fun isLiveBusy(): Boolean = liveBusy

    @Volatile
    private var liveAnalysisCase: ImageAnalysis? = null

    @Volatile
    private var trackAnalysisCase: ImageAnalysis? = null

    private val subjectTracker = com.fgcam.app.camera.SubjectTracker(
        onTarget = { nx, ny -> applyAutoFocus(nx, ny) },
        onObjectLabel = { label -> _detectedObjectLabel.value = label }
    )

    /** Memindahkan fokus dan exposure ke titik yang dipilih pelacak (koordinat ternormalisasi). */
    private fun applyAutoFocus(nx: Float, ny: Float) {
        val cam = camera ?: return
        val point = androidx.camera.core.SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(nx, ny)
        val action = androidx.camera.core.FocusMeteringAction.Builder(point).build()
        cam.cameraControl.startFocusAndMetering(action)
    }
    private val liveGrabber = LiveFrameGrabber()
    private val livePhoto by lazy { LivePhotoCaptureManager(context) }
    private var liveVideoCase: VideoCapture<Recorder>? = null

    private fun buildLiveAnalysis(settings: CameraSettings): ImageAnalysis = ImageAnalysis.Builder()
        .setTargetResolution(android.util.Size(640, 480))
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .also {
            it.setAnalyzer(analysisExecutor, ImageAnalysis.Analyzer { proxy ->
                liveGrabber.grab(proxy)
                if (settings.autoTrackEnabled) subjectTracker.analyze(proxy) else proxy.close()
            })
        }

    /** Foto Live dengan video asli (bersuara) yang dipotong di sekitar waktu jepret. */
    private suspend fun captureLiveVideo(cap: ImageCapture): Result<String> {
        if (liveBusy) return Result.failure(IllegalStateException("Foto Live sebelumnya masih diproses"))
        val shutterMs = livePhoto.beginCapture()
            ?: return Result.failure(IllegalStateException("Live belum siap, coba sebentar lagi"))
        liveBusy = true
        var segment: java.io.File? = null
        val clip = java.io.File(context.cacheDir, "live_clip_${System.nanoTime()}.mp4")
        LiveNaming.base = "FGCAM_LIVE_" + java.text.SimpleDateFormat(
            "yyyyMMdd_HHmmss_SSS", java.util.Locale.US
        ).format(java.util.Date())
        return try {
            kotlinx.coroutines.coroutineScope<Result<String>> {
                val saved = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    kotlinx.coroutines.withTimeout(45_000L) {
                        photoCaptureManager.events.first { it == "TERSIMPAN" || it.startsWith("GAGAL SIMPAN") }
                    }
                }
                val still = photoCaptureManager.captureSingle(cap, currentSettings, currentLut, currentTier)
                if (still.isFailure) {
                    saved.cancel()
                    return@coroutineScope still
                }
                val halfMs = currentSettings.liveSeconds * 500L
                kotlinx.coroutines.delay(halfMs)
                segment = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    livePhoto.finishCapture()
                }
                val event = saved.await()
                if (event.startsWith("GAGAL")) return@coroutineScope Result.failure<String>(IllegalStateException(event))
                val uri = photoCaptureManager.lastSavedPhotoUri
                    ?: error("URI foto tidak ditemukan")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val source = segment ?: error("Foto tersimpan, tetapi video Live gagal")
                    var clipStartUs = 0L
                    val trimmed = Mp4Trimmer.trim(
                        source, clip,
                        (shutterMs - halfMs).coerceAtLeast(0L) * 1000,
                        (shutterMs + halfMs) * 1000
                    ) { clipStartUs = it }
                    if (!trimmed) error("Foto tersimpan, tetapi video Live gagal dipotong")
                    val target = android.net.Uri.parse(uri)
                    val jpeg = context.contentResolver.openInputStream(target)?.use { it.readBytes() }
                        ?: error("Foto tidak dapat dibaca")
                    val merged = MotionPhotoWriter.build(
                        jpeg, clip.readBytes(), (shutterMs * 1000 - clipStartUs).coerceAtLeast(0L)
                    )
                    context.contentResolver.openOutputStream(target, "wt")?.use { it.write(merged) }
                        ?: error("Foto Live tidak dapat ditulis")
                }
                Result.success(uri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            livePhoto.cancelCapture()
            segment?.delete()
            clip.delete()
            LiveNaming.base = null
            liveBusy = false
        }
    }

    /**
     * LIVE capture: preserve a rolling pre-shutter frame window, capture the processed
     * full-resolution still, then encode the post-shutter frames into an embedded
     * JPEG + H.264 MP4 Motion Photo with XMP metadata.
     */
    private suspend fun captureLive(cap: ImageCapture): Result<String> {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
            .format(java.util.Date())
        val base = "FGCAM_LIVE_$stamp"
        liveBusy = true
        LiveNaming.base = base
        try {
            return kotlinx.coroutines.coroutineScope<Result<String>> {
                // Mulai mengamati event sebelum capture agar event penyimpanan tidak terlewat.
                val saveEventDeferred = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    kotlinx.coroutines.withTimeout(45_000L) {
                        photoCaptureManager.events.first {
                            it == "TERSIMPAN" || it.startsWith("GAGAL SIMPAN")
                        }
                    }
                }

                liveGrabber.start()
                val stillResult = photoCaptureManager.captureSingle(
                    cap, currentSettings, currentLut, currentTier
                )
                if (stillResult.isFailure) {
                    liveGrabber.stop().forEach { frame ->
                        if (!frame.isRecycled) frame.recycle()
                    }
                    saveEventDeferred.cancel()
                    return@coroutineScope Result.failure<String>(
                        stillResult.exceptionOrNull()
                            ?: IllegalStateException("Gagal mengambil foto LIVE")
                    )
                }

                val preRollMs = LiveFrameGrabber.PRE_ROLL_FRAMES * LiveFrameGrabber.FRAME_INTERVAL_MS
                val postRollMs = (
                    currentSettings.liveSeconds * 1000L - preRollMs
                ).coerceAtLeast(0L)
                kotlinx.coroutines.delay(postRollMs)
                val frames = liveGrabber.stop()
                try {
                    val saveEvent: String = saveEventDeferred.await()
                    if (saveEvent.startsWith("GAGAL SIMPAN")) {
                        return@coroutineScope Result.failure<String>(IllegalStateException(saveEvent))
                    }
                    if (frames.isEmpty()) {
                        return@coroutineScope Result.failure<String>(IllegalStateException("Frame LIVE kosong"))
                    }
                    val photoUri = photoCaptureManager.lastSavedPhotoUri
                        ?: return@coroutineScope Result.failure<String>(
                            IllegalStateException("URI foto LIVE tidak ditemukan")
                        )
                    val embedded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        MotionPhotoEncoder.attach(context, android.net.Uri.parse(photoUri), frames)
                    }
                    if (!embedded) {
                        val gifUri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            photoCaptureManager.saveLiveGif(base, frames)
                        }
                        Timber.w("Motion Photo embed tidak tersedia; GIF fallback disimpan: %s", gifUri)
                        Result.failure<String>(
                            IllegalStateException("Motion Photo tidak didukung encoder perangkat; GIF fallback tersimpan")
                        )
                    } else {
                        Result.success(photoUri)
                    }
                } finally {
                    frames.forEach { frame -> if (!frame.isRecycled) frame.recycle() }
                }
            }
        } catch (e: Exception) {
            LiveNaming.base = null
            return Result.failure(e)
        } finally {
            LiveNaming.base = null
            liveBusy = false
        }
    }

    /** Kompensasi EV dalam stop, dikonversi ke indeks sesuai langkah perangkat. */
    private fun applyExposure(settings: CameraSettings) {
        val state = camera?.cameraInfo?.exposureState ?: return
        if (!state.isExposureCompensationSupported) return
        val rational = state.exposureCompensationStep
        if (rational.denominator == 0) return
        val step = rational.numerator.toFloat() / rational.denominator.toFloat()
        if (step <= 0f) return
        val range = state.exposureCompensationRange
        val index = (settings.exposureEv / step).roundToInt().coerceIn(range.lower, range.upper)
        camera?.cameraControl?.setExposureCompensationIndex(index)
    }

    /** Membuat CameraEffect preview berbasis GPU. Mengembalikan null jika tidak bisa dibuat. */
    private fun createGpuLutEffect(
        lut: Lut?,
        videoMode: Boolean,
        thermal: Boolean,
        lowRam: Boolean
    ): CameraEffect? = runCatching {
        val processor = GpuLutSurfaceProcessor { error ->
            Timber.e(error, "Pipeline LUT GPU dinonaktifkan; preview kembali ke monitor LUT")
            gpuPreviewDisabled = true
        }
        gpuLutProcessor = processor
        processor.intensity = currentSettings.lutIntensity
        // Grading dasar Hybrid hanya untuk video, sama seperti HybridVideoEffect sebelumnya.
        if (videoMode) {
            val contrast = when {
                thermal -> 0.012f
                lowRam -> 0.018f
                else -> 0.025f
            }
            val red = if (thermal || lowRam) 1.006f else 1.010f
            val blue = if (thermal || lowRam) 0.997f else 0.994f
            processor.setGrade(contrast, red, blue)
        }
        processor.setLut(lut)
        lastGpuLut = lut
        val targets = if (videoMode) {
            CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
        } else {
            CameraEffect.PREVIEW
        }
        object : CameraEffect(
            targets,
            ContextCompat.getMainExecutor(context),
            processor,
            androidx.core.util.Consumer<Throwable> { error ->
            Timber.e(error, "CameraEffect LUT GPU gagal; preview kembali ke monitor LUT")
            gpuPreviewDisabled = true
            }
        ) {}
    }.onFailure {
        Timber.w(it, "Pipeline LUT GPU tidak tersedia; memakai monitor LUT")
        gpuLutProcessor?.release()
        gpuLutProcessor = null
    }.getOrNull()

    private fun releaseGpuLut() {
        activeGpuEffect = null
        gpuLutProcessor?.release()
        gpuLutProcessor = null
        lastGpuLut = null
    }

    fun isVideoMode(): Boolean =
        currentSettings.mode == CameraMode.VIDEO || currentSettings.mode == CameraMode.CINEMATIC

    fun toggleVideoRecording(): Boolean {
        if (videoRecorder.isRecording.value) {
            videoRecorder.stopRecording()
            return true
        }
        val vid = videoCapture ?: run {
            Timber.e("VideoCapture belum terpasang; bind kamera belum menyiapkan use case video")
            return false
        }
        videoRecorder.startRecording(vid, currentSettings)
        return true
    }

    /** Stop recording without toggling; used by the timed Live Photo workflow. */
    fun stopVideoRecording() {
        videoRecorder.stopRecording()
    }

    fun release() {
        livePhoto.stop()
        runCatching { cameraProvider?.unbindAll() }
        activeVideoEffect?.let { effect -> runCatching { effect.close() } }
        activeVideoEffect = null
        releaseGpuLut()
        liveGrabber.release()
        lutPreview.release()
        subjectTracker.close()
        analysisExecutor.shutdown()
    }
}
