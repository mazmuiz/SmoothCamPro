package com.fgcam.app.ui.screen

import com.fgcam.app.ui.ios.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fgcam.app.camera.DeviceReport
import com.fgcam.app.camera.DeviceScanner
import com.fgcam.app.camera.ScanStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val scanLabels = listOf(
    "Mendeteksi perangkat kamera",
    "Memindai lensa belakang",
    "Memeriksa kamera depan",
    "Membaca resolusi foto",
    "Memeriksa kemampuan FPS",
    "Memeriksa sistem fokus",
    "Memeriksa stabilisasi video",
    "Memeriksa HDR, RAW, dan Camera2",
    "Memeriksa mikrofon"
)

/** Pemindaian kemampuan kamera sungguhan; tampilan hanya memvisualisasikan hasil Camera2. */
@Composable
fun DeviceScanScreen(onFinished: (DeviceReport) -> Unit) {
    val context = LocalContext.current
    val scanner = remember { DeviceScanner(context) }
    val steps = remember { mutableStateListOf<ScanStep>() }
    var currentStep by remember { mutableIntStateOf(0) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var report by remember { mutableStateOf<DeviceReport?>(null) }
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    LaunchedEffect(Unit) {
        val started = SystemClock.elapsedRealtime()
        for (index in 0 until scanner.totalSteps) {
            currentStep = index
            val result = withContext(Dispatchers.Default) { scanner.runStep(index) }
            steps.add(result)
            elapsed = SystemClock.elapsedRealtime() - started
            if (!reduceMotion) delay(130L)
        }
        report = withContext(Dispatchers.Default) {
            scanner.buildReport(SystemClock.elapsedRealtime() - started)
        }
        elapsed = SystemClock.elapsedRealtime() - started
    }

    val done = report != null
    val progress by animateFloatAsState(steps.size.toFloat() / scanner.totalSteps, tween(300), label = "scanProgress")

    Column(Modifier.fillMaxSize().background(IosColor.Black).padding(vertical = 24.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            IosLargeTitle(if (done) "Kamera Siap" else "Memeriksa Kamera")
            val r = report
            if (r == null) {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    IosSpinner(Modifier.size(40.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(IosColor.Fill)) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(IosColor.Silver))
                    }
                    Text(scanLabels.getOrElse(currentStep) { "Menyelesaikan pemeriksaan" }, color = IosColor.Secondary, fontSize = 15.sp)
                }
            } else {
                IosGroup("Hasil pemindaian") {
                    IosRow("Lensa Belakang", value = "${r.backLenses}")
                    IosRow("Kamera Depan", value = if (r.hasFrontCamera) "Tersedia" else "Tidak ada")
                    IosRow("Resolusi Foto", value = r.maxPhotoResolution)
                    IosRow("Video 24 fps", value = if (r.supports24Fps) "Ya" else "Terbatas")
                    IosRow("Fokus", value = if (r.manualFocus) "AF + Manual" else if (r.autoFocus) "AF" else "Terbatas")
                    IosRow("Stabilisasi", value = listOfNotNull(if (r.eis) "EIS" else null, if (r.ois) "OIS" else null).joinToString(" + ").ifEmpty { "Tidak ada" })
                    IosRow("HDR", value = if (r.hdrScene) "Ya" else "Tidak")
                    IosRow("RAW", value = if (r.raw) "Ya" else "Tidak")
                    IosRow("Camera2", value = "${r.apiLevel}")
                    IosRow("Mikrofon", value = if (r.microphone) "Ya" else "Tidak", separator = false)
                }
            }
        }
        report?.let { r ->
            IosButton("Lanjut ke Kamera", { onFinished(r) }, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        }
    }
}
