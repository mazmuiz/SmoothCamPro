package com.fgcam.app.ui.screen

import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import com.fgcam.app.domain.model.lutActive
import com.fgcam.app.ui.components.ToolPanel
import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.foundation.Image

import kotlinx.coroutines.launch

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.animation.core.Animatable

import com.fgcam.app.util.StorageInfo

import kotlinx.coroutines.delay

import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.layout.width

import androidx.compose.material3.LinearProgressIndicator

import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fgcam.app.R
import com.fgcam.app.domain.model.CameraMode
import com.fgcam.app.ui.components.FocusRing
import com.fgcam.app.ui.components.GlassButton
import com.fgcam.app.ui.components.GlassTopBar
import com.fgcam.app.ui.components.glassPressable
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.components.HorizonLevel
import com.fgcam.app.ui.components.ModeSelector
import com.fgcam.app.ui.components.swipeModes
import com.fgcam.app.ui.components.ShutterButton
import com.fgcam.app.ui.components.GridOverlay
import com.fgcam.app.ui.components.PeakingOverlay
import com.fgcam.app.ui.components.ZebraOverlay
import com.fgcam.app.ui.components.ZoomControl
import com.fgcam.app.ui.theme.FgCamAccent
import com.fgcam.app.ui.theme.FgCamBackground
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTypography
import com.fgcam.app.ui.viewmodel.CameraViewModel
import com.fgcam.app.ui.viewmodel.PresetViewModel
import com.fgcam.app.ui.viewmodel.SettingsViewModel

@SuppressLint("ClickableViewAccessibility")
@Composable
fun CameraScreen(
    cameraViewModel: CameraViewModel,
    settingsViewModel: SettingsViewModel,
    presetViewModel: PresetViewModel,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by settingsViewModel.settings.collectAsState()
    val luts by settingsViewModel.luts.collectAsState()
    val presets by presetViewModel.presets.collectAsState()
    val eisStatus by cameraViewModel.eisStatus.collectAsState()
    val horizonState by cameraViewModel.horizonState.collectAsState()
    val focusState by cameraViewModel.focusState.collectAsState()
    val zebraStats by cameraViewModel.zebraStats.collectAsState()
    val peakingMask by cameraViewModel.peakingMask.collectAsState()
    val lutFrame by cameraViewModel.lutPreviewFrame.collectAsState()
    val saveProgress by cameraViewModel.saveProgress.collectAsState()
    val detectedObjectLabel by cameraViewModel.detectedObjectLabel.collectAsState()
    val scope = rememberCoroutineScope()
    var zoomJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val splash = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val isRecording by cameraViewModel.isRecording.collectAsState()
    val lastMessage by cameraViewModel.statusMessage.collectAsState()
    val torchOn by cameraViewModel.torchOn.collectAsState()
    val supports10BitHdr = remember { cameraViewModel.supports10BitHdrVideo() }

    val ripple = remember { Animatable(0f) }
    val fire: () -> Unit = {
        if (settings.hapticEnabled) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        }
        val videoMode = settings.mode == CameraMode.VIDEO || settings.mode == CameraMode.CINEMATIC
        if ((settings.liveEnabled || settings.mode == CameraMode.FOTO) && !videoMode) {
            scope.launch {
                val durasi = (450 / settings.splashSpeed).toInt()
                repeat(2) {
                    splash.snapTo(0.9f)
                    splash.animateTo(0f, tween(durationMillis = durasi))
                }
            }
        }
        scope.launch {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(durationMillis = 520))
        }
        cameraViewModel.triggerShutter()
    }
    // Preset zoom mengikuti lensa aktif; diperbarui berkala karena kamera baru terikat setelah layar tampil.
    val zoomPresets by androidx.compose.runtime.produceState(listOf(1f, 2f, 5f)) {
        while (true) {
            value = cameraViewModel.supportedZoomPresets(listOf(0.5f, 1f, 2f, 3f, 5f))
            delay(700)
        }
    }
    var countdown by remember { mutableStateOf(0) }
    var timerJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val onShutter: () -> Unit = {
        val video = settings.mode == CameraMode.VIDEO || settings.mode == CameraMode.CINEMATIC
        if (countdown > 0) {
            timerJob?.cancel()
            countdown = 0
        } else if (!video && settings.timerSeconds.seconds > 0) {
            timerJob = scope.launch {
                for (i in settings.timerSeconds.seconds downTo 1) {
                    countdown = i
                    delay(1000L)
                }
                countdown = 0
                fire()
            }
        } else {
            fire()
        }
    }
    var toolsOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var proPanelOpen by remember { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = galleryOpen || settingsOpen || toolsOpen) {
        if (toolsOpen) { toolsOpen = false; return@BackHandler }
        if (galleryOpen) galleryOpen = false else settingsOpen = false
    }
    // (label, mode, live)
    val modes = listOf(
        Triple("VIDEO", CameraMode.VIDEO, false),
        Triple("CINEMATIC", CameraMode.CINEMATIC, false),
        Triple("FOTO", CameraMode.FOTO, false),
        Triple("LIVE", CameraMode.FOTO, true),
        Triple("POTRET", CameraMode.PORTRAIT, false),
        Triple("NIGHT", CameraMode.NIGHT, false),
        Triple("PRO", CameraMode.PRO, false)
    )
    val modeIndex = when {
        settings.mode == CameraMode.FOTO -> if (settings.liveEnabled) 3 else 2
        else -> modes.indexOfFirst { it.second == settings.mode }
    }
    val selectMode: (Int) -> Unit = { target ->
        val index = target.coerceIn(0, modes.lastIndex)
        if (index != modeIndex && !isRecording && countdown == 0) {
            settingsViewModel.setMode(modes[index].second, modes[index].third)
            proPanelOpen = modes[index].second == CameraMode.PRO && !toolsOpen
        }
    }
    var shutterPressed by remember { mutableStateOf(false) }
    var viewWidthPx by remember { mutableFloatStateOf(1080f) }
    var viewHeightPx by remember { mutableFloatStateOf(1920f) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val lutImporterLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            settingsViewModel.importLut(uri)
        }
    }

    LaunchedEffect(hasPermissions) {
        if (hasPermissions) {
            cameraViewModel.startSensors()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraViewModel.stopSensors()
        }
    }

    val activeLut = remember(luts, settings.activeLutId) {
        luts.firstOrNull { it.id == settings.activeLutId }
    }

    LaunchedEffect(hasPermissions, settings, activeLut) {
        if (hasPermissions) {
            cameraViewModel.bindCamera(lifecycleOwner, previewView, settings, activeLut)
        }
    }

    val modeAnimScale by animateFloatAsState(
        targetValue = 1.0f,
        animationSpec = tween(durationMillis = 200),
        label = "modeScale"
    )

    if (!hasPermissions) {
        PermissionScreen(onFinish = onRequestPermissions)
        return
    }

    if (galleryOpen) {
        GalleryScreen(
            onClose = { galleryOpen = false },
            activeLut = activeLut,
            lutIntensity = settings.lutIntensity
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FgCamBackground)
            .onSizeChanged { sz ->
                viewWidthPx = sz.width.toFloat().coerceAtLeast(1f)
                viewHeightPx = sz.height.toFloat().coerceAtLeast(1f)
            }
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .scale(modeAnimScale)
                .swipeModes { selectMode(modeIndex + it) }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        val nextZoom = (settings.zoomRatio * zoomChange).coerceIn(1.0f, 8.0f)
                        settingsViewModel.setZoom(nextZoom)
                        cameraViewModel.setZoom(nextZoom)
                    }
                }
                .pointerInput(previewView) {
                    detectTapGestures(
                        onTap = { offset ->
                            val normX = (offset.x / viewWidthPx).coerceIn(0f, 1f)
                            val normY = (offset.y / viewHeightPx).coerceIn(0f, 1f)
                            cameraViewModel.tapFocus(
                                factory = previewView.meteringPointFactory,
                                x = offset.x,
                                y = offset.y,
                                normX = normX,
                                normY = normY,
                                lock = false
                            )
                        },
                        onLongPress = { offset ->
                            val normX = (offset.x / viewWidthPx).coerceIn(0f, 1f)
                            val normY = (offset.y / viewHeightPx).coerceIn(0f, 1f)
                            cameraViewModel.tapFocus(
                                factory = previewView.meteringPointFactory,
                                x = offset.x,
                                y = offset.y,
                                normX = normX,
                                normY = normY,
                                lock = true
                            )
                        }
                    )
                }
        )
        if (settings.brightness != 0f && settings.mode != CameraMode.VIDEO && settings.mode != CameraMode.CINEMATIC) {
            Box(Modifier.fillMaxSize().background(
                (if (settings.brightness > 0f) Color.White else Color.Black)
                    .copy(alpha = kotlin.math.abs(settings.brightness) * 0.43f)))
        }

        val lutFrameNow = lutFrame
        if (settings.lutActive && lutFrameNow != null) {
            Image(
                bitmap = lutFrameNow.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (settings.mode == CameraMode.CINEMATIC || settings.aspectRatio.name == "RATIO_CINEMA") {
            val barHeight = with(LocalDensity.current) { (viewHeightPx * 0.11f).toDp() }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(barHeight)
                    .background(FgCamBackground)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(barHeight)
                    .background(FgCamBackground)
            )
        }

        GridOverlay(style = settings.gridStyle)
        if (settings.horizonLevelEnabled) {
            HorizonLevel(horizonState = horizonState)
        }

        val recordStart by cameraViewModel.recordStartMs.collectAsState()
        var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
        var freeMb by remember { mutableStateOf(0L) }
        LaunchedEffect(recordStart) {
            while (recordStart > 0L) {
                nowMs = System.currentTimeMillis()
                freeMb = StorageInfo.freeMb()
                delay(1000L)
            }
        }
        val paused by cameraViewModel.isPaused.collectAsState()
        if (recordStart > 0L) {
            val secs = ((nowMs - recordStart) / 1000L).coerceAtLeast(0L)
            val perMin = settings.videoBitrate.estimatedMbPerMinute.coerceAtLeast(1)
            val remainMin = freeMb / perMin
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 170.dp)
                    .liquidGlass(cornerRadius = 12.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "REC %02d:%02d".format(secs / 60, secs % 60),
                    style = FgCamTypography.labelSmall,
                    color = FgCamAccent
                )
                Text(
                    text = "Sisa ~$remainMin menit",
                    style = FgCamTypography.labelSmall,
                    color = FgCamTextPrimary
                )
                GlassButton(
                    text = if (paused) "LANJUT" else "JEDA",
                    active = paused,
                    onClick = { cameraViewModel.toggleVideoPause() }
                )
            }
        }

        if (ripple.value > 0f && ripple.value < 1f) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height - 120.dp.toPx())
                val r = size.minDimension * 0.08f + size.minDimension * 0.6f * ripple.value
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f * (1f - ripple.value)),
                    radius = r,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                )
            }
        }

        if (splash.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = splash.value))
            )
        }


        if (settings.mode == CameraMode.PRO) {
            if (settings.zebraEnabled) ZebraOverlay(stats = zebraStats)
            if (settings.peakingEnabled) PeakingOverlay(mask = peakingMask)
        }

        FocusRing(
            focusState = focusState,
            viewWidthPx = viewWidthPx,
            viewHeightPx = viewHeightPx
        )

        GlassTopBar(
            settings = settings,
            eisStatus = eisStatus,
            supports10BitHdr = supports10BitHdr,
            showAudioMeter = (settings.mode == CameraMode.VIDEO || settings.mode == CameraMode.CINEMATIC) &&
                !isRecording && settings.audioRecordingEnabled,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        )

        if (!isRecording) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 70.dp, end = 16.dp)
                    .size(42.dp)
                    .glassPressable(cornerRadius = 21.dp) {
                        toolsOpen = false
                        settingsOpen = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Outlined.Settings,
                    contentDescription = "Pengaturan",
                    tint = FgCamTextPrimary
                )
            }
        }

        if (settings.autoTrackEnabled) {
            Row(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 62.dp)
                    .liquidGlass(cornerRadius = 18.dp, activeGlow = true)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(6.dp).background(Color(0xFFB8C7A9), androidx.compose.foundation.shape.CircleShape))
                Text(
                    detectedObjectLabel?.let { "AI SCAN  •  $it" } ?: "AI OBJECT SCAN  •  SEARCHING",
                    color = Color(0xFFE9E6DE), style = FgCamTypography.labelSmall
                )
            }
        }

        if (!lastMessage.isNullOrBlank()) {
            GlassButton(
                text = lastMessage.orEmpty(),
                active = true,
                onClick = { cameraViewModel.clearStatusMessage() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (settings.mode == CameraMode.PRO) {
                GlassButton(
                    text = if (proPanelOpen) "PRO CONTROLS  ▾" else "PRO CONTROLS  ▴",
                    active = proPanelOpen,
                    onClick = {
                        proPanelOpen = !proPanelOpen
                        if (proPanelOpen) toolsOpen = false
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                AnimatedVisibility(
                    visible = proPanelOpen,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.97f),
                    exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.97f)
                ) {
                ProModeOverlay(
                    settings = settings,
                    zebraStats = zebraStats,
                    maxShutterMs = (cameraViewModel.maxExposureTimeNs() / 1_000_000L).coerceAtLeast(1L).toFloat(),
                    onIsoChange = { settingsViewModel.setProIso(it) },
                    onShutterChange = { settingsViewModel.setProShutter(it) },
                    onWhiteBalanceChange = { settingsViewModel.setProWhiteBalance(it) },
                    onFocusDistanceChange = { settingsViewModel.setProFocusDistance(it) },
                    onZebraToggle = { settingsViewModel.setZebraEnabled(it) },
                    onExposureChange = { settingsViewModel.setExposureEv(it) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                }
            }

            // Panel berada di atas shutter dan pilihan mode; isinya mengikuti mode aktif.
            if (toolsOpen && !isRecording) {
                var sliderKey by remember(settings.mode, settings.liveEnabled) { mutableStateOf<String?>(null) }
                val tools = modeTools(
                    settings = settings,
                    vm = settingsViewModel,
                    torchOn = torchOn,
                    onTorch = { cameraViewModel.toggleTorch() },
                    selected = sliderKey,
                    onSlider = { sliderKey = if (sliderKey == it) null else it },
                    onMoreSettings = { toolsOpen = false; settingsOpen = true },
                    onImportLut = { lutImporterLauncher.launch(arrayOf("*/*")) }
                )
                ToolPanel(
                    tools,
                    slider = modeSlider(sliderKey, settings, settingsViewModel) { cameraViewModel.setZoom(it) },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            if (countdown > 0) GlassButton(text = "$countdown  •  ketuk shutter untuk batal", active = true, onClick = {})

            if (!toolsOpen || isRecording) ZoomControl(
                zoomRatio = settings.zoomRatio,
                onSelectZoom = { z ->
                    zoomJob?.cancel()
                    val from = settings.zoomRatio
                    val curve = settings.zoomCurve
                    // Durasi dihitung per 2x perbesaran.
                    val steps = kotlin.math.abs(kotlin.math.ln(z / from)) / kotlin.math.ln(2f)
                    val duration = (settings.zoomDurationMs * steps).toInt()
                    zoomJob = scope.launch {
                        Animatable(from).animateTo(z, tween(duration,
                            easing = androidx.compose.animation.core.CubicBezierEasing(
                                curve.x1, curve.y1, curve.x2, curve.y2))) {
                            cameraViewModel.setZoom(value)
                        }
                        settingsViewModel.setZoom(z)
                    }
                },
                modifier = Modifier
                    .padding(horizontal = 4.dp),
                supportedZooms = zoomPresets
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(cornerRadius = 23.dp, activeGlow = false)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .align(Alignment.CenterStart)
                        .glassPressable(cornerRadius = 18.dp) { galleryOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_gallery),
                        contentDescription = stringResource(id = R.string.cd_gallery),
                        tint = FgCamTextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                ShutterButton(
                    isRecording = isRecording,
                    isPressed = shutterPressed,
                    onPressStart = { shutterPressed = true },
                    onPressEnd = { shutterPressed = false },
                    onClick = onShutter,
                    modifier = Modifier.align(Alignment.Center)
                )


                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isRecording) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .glassPressable(cornerRadius = 21.dp) {
                                    toolsOpen = !toolsOpen
                                    if (toolsOpen) proPanelOpen = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(androidx.compose.material.icons.Icons.Outlined.Tune, "Panel alat",
                                tint = FgCamTextPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .glassPressable(cornerRadius = 22.dp) {
                                cameraViewModel.switchCamera()
                                cameraViewModel.bindCamera(lifecycleOwner, previewView, settings, activeLut)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_camera_switch),
                            contentDescription = stringResource(id = R.string.cd_switch_camera),
                            tint = FgCamTextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
                ModeSelector(
                    labels = modes.map { it.first },
                    enabled = !isRecording && countdown == 0,
                    selectedIndex = modeIndex,
                    onSelect = selectMode,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

            }
        }

        val saving by cameraViewModel.saveProgress.collectAsState()
        if (saving != null) {
            Column(Modifier.align(Alignment.Center).liquidGlass(cornerRadius = 24.dp).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                Text("Menyimpan…", color = Color.White)
            }
        }

        AnimatedVisibility(
            visible = settingsOpen,
            enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.985f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.985f),
            modifier = Modifier.fillMaxSize()
        ) {
            // Full-screen modal scrim owns the layer above all camera controls.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000))
                        .clickable { settingsOpen = false }
                )
                SettingsPanel(
                    settings = settings,
                luts = luts,
                presets = presets,
                onClose = { settingsOpen = false },
                onToggleHdrUltra = { settingsViewModel.setHdrUltra(it) },
                onToggleMotionDeblur = { settingsViewModel.setMotionDeblur(it) },
                onToggleSuperResolution = { settingsViewModel.setSuperResolution(it) },
                onToggleHaptic = { settingsViewModel.setHaptic(it) },
                onCycleGrid = { settingsViewModel.cycleGrid() },
                onCycleVideoResolution = { settingsViewModel.cycleVideoResolution() },
                onCycleTimer = { settingsViewModel.cycleTimer() },
                onCyclePhotoSize = { settingsViewModel.cyclePhotoSize() },
                onToggleRawCapture = { settingsViewModel.setRawCaptureEnabled(it) },
                rawCaptureSupported = cameraViewModel.supportsRawCapture(),
                onToggleAudio = { settingsViewModel.setAudioRecording(it) },
                onToggleEis = { settingsViewModel.setEis(it) },
                onToggleOis = { settingsViewModel.setOis(it) },
                onSharpeningChange = { settingsViewModel.setSharpening(it) },
                onCameraSharpnessChange = { settingsViewModel.setCameraSharpness(it) },
                onNoiseReductionChange = { settingsViewModel.setNoiseReduction(it) },
                onToggleWalkStab = { settingsViewModel.setWalkingStabilization(it) },
                onWalkStabIntensityChange = { settingsViewModel.setWalkingStabilizationIntensity(it) },
                onToggleAntiShake = { settingsViewModel.setAntiShake(it) },
                onAntiShakeIntensityChange = { settingsViewModel.setAntiShakeIntensity(it) },
                onBitrateChange = { settingsViewModel.setVideoBitrate(it) },
                onToggle10BitHdr = { settingsViewModel.set10BitHdrVideo(it) },
                onToggleLog = { settingsViewModel.setLogProfile(it) },
                onToggleGlassFrame = { settingsViewModel.setGlassFrame(it) },
                onTogglePeaking = { settingsViewModel.setPeaking(it) },
                onSetVideoFps = { settingsViewModel.setVideoFps(it) },
                onSetExposureEv = { settingsViewModel.setExposureEv(it) },
                onApplyLook = { settingsViewModel.applyNeutralLook() },
                onCycleLookProfile = { settingsViewModel.cycleLookProfile() },
                onClarityChange = { settingsViewModel.setClarity(it) },
                onToggleSmooth = { settingsViewModel.setSmooth(it) },
                onToggleNaturalSkinTone = { settingsViewModel.setNaturalSkinTone(it) },
                onSmoothIntensityChange = { settingsViewModel.setSmoothIntensity(it) },
                onContrastChange = { settingsViewModel.setContrast(it) },
                onToggleLive = { settingsViewModel.setLive(it) },
                onSetLiveSeconds = { settingsViewModel.setLiveSeconds(it) },
                onResetSettings = { settingsViewModel.resetSettings() },
                onToggleAiBokeh = { settingsViewModel.setAiBokeh(it) },
                onBokehStrength = { settingsViewModel.setBokehStrength(it) },
                onSetStabilization = { settingsViewModel.setStabilization(it) },
                onApplyDeviceProfile = { settingsViewModel.applyDeviceProfile() },
                onSelectLut = { lut -> settingsViewModel.toggleLut(lut) },
                onLutIntensityChange = { intensity -> settingsViewModel.setLutIntensity(intensity) },
                onRequestImportLut = { lutImporterLauncher.launch(arrayOf("*/*")) },
                onApplyPreset = { preset ->
                    presetViewModel.applyPreset(preset, settings)
                    settingsOpen = false
                },
                    onSaveCustomPreset = { name ->
                        presetViewModel.saveCustomPreset(name, settings)
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        // Lapisan simpan berada paling atas agar kontrol kamera tidak tertimpa.
        saveProgress?.let { progress ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.30f))
                    .clickable(enabled = true, onClick = {}),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .liquidGlass(cornerRadius = 22.dp, activeGlow = true)
                        .padding(horizontal = 26.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "MENYIMPAN MEDIA",
                        style = FgCamTypography.labelMedium,
                        color = FgCamTextPrimary
                    )
                    if (progress < 0f) {
                        LinearProgressIndicator(
                            modifier = Modifier.width(220.dp),
                            color = FgCamAccent,
                            trackColor = Color(0x33FFFFFF)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = progress.coerceIn(0f, 1f),
                            modifier = Modifier.width(220.dp),
                            color = FgCamAccent,
                            trackColor = Color(0x33FFFFFF)
                        )
                        Text(
                            text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = FgCamTypography.labelSmall,
                            color = FgCamAccent
                        )
                    }
                    Text(
                        text = "Jangan tutup aplikasi dulu",
                        style = FgCamTypography.labelSmall,
                        color = com.fgcam.app.ui.theme.FgCamTextSecondary
                    )
                }
            }
        }

    }
}
