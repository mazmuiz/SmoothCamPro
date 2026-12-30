package com.fgcam.app.ui.screen

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.components.glassPressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val ScanBg = Color(0xFFF7F3EA)
private val Ice = Color(0xFF1B2233)
private val Muted = Color(0xFF8A6D3B)
private val Rainbow = listOf(
    Color(0xFFE1DDD3), Color(0xFF96938A), Color(0xFF55544F), Color(0xFFBDB9AF), Color(0xFFE1DDD3)
)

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
    val progress = steps.size.toFloat() / scanner.totalSteps.toFloat()
    val animatedProgress by animateFloatAsState(progress, tween(380, easing = FastOutSlowInEasing), label = "scanProgress")
    val motion = rememberInfiniteTransition(label = "scannerMotion")
    val rotation by motion.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(6500, easing = LinearEasing), RepeatMode.Restart),
        label = "scannerRotation"
    )
    val sweep by motion.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "scannerSweep"
    )
    val pulse by motion.animateFloat(
        0.78f, 1f,
        infiniteRepeatable(tween(1250), RepeatMode.Reverse),
        label = "scannerPulse"
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color.White, ScanBg, Color(0xFFE9EEF7)))
        )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val gold = Color(0xFFB8975A)
            val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * .34f)
            for (i in 1..4) drawCircle(gold.copy(alpha = .22f / i), size.width * (.22f + i * .12f), c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }

        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "GoCam  /  DEVICE CHECK",
                color = Muted,
                fontSize = 10.sp,
                letterSpacing = 2.2.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (done) "SCANNING SELESAI" else "PROSES SCANNING",
                color = Ice,
                fontSize = 24.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(18.dp))

            Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(progress = 1f, modifier = Modifier.fillMaxSize(), color = Color(0x22B8975A), strokeWidth = 8.dp)
                androidx.compose.material3.CircularProgressIndicator(progress = animatedProgress, modifier = Modifier.fillMaxSize(), color = Color(0xFFB8975A), strokeWidth = 8.dp)
                if (!done) androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(150.dp), color = Color(0xFF1B2233), strokeWidth = 1.5.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(animatedProgress * 100).toInt()}%", color = Ice, fontSize = 38.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                    Text("${steps.size} / ${scanner.totalSteps}", color = Muted, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .liquidGlass(cornerRadius = 50.dp, activeGlow = !done)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape)
                        .background(if (done) Color(0xFF9DBAA9) else Rainbow[0])
                )
                Text(
                    text = if (done) "Pemindaian berhasil" else "${scanLabels.getOrElse(currentStep) { "Memeriksa kamera…" }}…",
                    color = Ice,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))


            Spacer(Modifier.height(14.dp))
            if (!done) {
                Column(
                    Modifier.fillMaxWidth().liquidGlass(cornerRadius = 20.dp)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PEMERIKSAAN AKTIF", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp, modifier = Modifier.weight(1f))
                        Text("${(elapsed / 1000f).let { "%.1f".format(it) }} dtk", color = Muted, fontSize = 10.sp)
                    }
                    Text(
                        scanLabels.getOrElse(currentStep) { "Menyelesaikan pemeriksaan" },
                        color = Ice,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (steps.isNotEmpty()) {
                        Text(
                            "Terakhir: ${steps.last().detail.ifBlank { steps.last().title }}",
                            color = Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                val r = report!!
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScanMetric("LENSA BELAKANG", "${r.backLenses}", Modifier.weight(1f))
                        ScanMetric("KAMERA DEPAN", if (r.hasFrontCamera) "Tersedia" else "Tidak ada", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScanMetric("RESOLUSI FOTO", r.maxPhotoResolution, Modifier.weight(1f))
                        ScanMetric("FPS", if (r.supports24Fps) "24 fps" else "Terbatas", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScanMetric("FOKUS", if (r.manualFocus) "AF + Manual" else if (r.autoFocus) "AF" else "Terbatas", Modifier.weight(1f))
                        ScanMetric("STABILISASI", listOfNotNull(if (r.eis) "EIS" else null, if (r.ois) "OIS" else null).ifEmpty { listOf("Tidak ada") }.joinToString(" + "), Modifier.weight(1f))
                    }
                    Text(
                        "HDR ${if (r.hdrScene) "✓" else "—"}   RAW ${if (r.raw) "✓" else "—"}   Camera2 ${r.apiLevel}   Mikrofon ${if (r.microphone) "✓" else "—"}",
                        color = Muted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .glassPressable(cornerRadius = 18.dp, active = true, onClick = { onFinished(r) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("LANJUT KE KAMERA  ›", color = Ice, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
        }
    }
}

/** Progress bar sinematik: persentase besar, batang cahaya, dan sapuan cahaya yang bergerak. */
@Composable
private fun CinematicScanBar(
    progress: Float,
    sweep: Float,
    done: Boolean,
    stepText: String,
    modifier: Modifier = Modifier
) {
    val p = progress.coerceIn(0f, 1f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "${(p * 100).toInt()}%",
            color = Ice,
            fontSize = 52.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-1).sp
        )
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            val h = size.height
            val corner = androidx.compose.ui.geometry.CornerRadius(h / 2f)
            val midY = h / 2f
            drawRoundRect(Color(0x22FFFFFF), cornerRadius = corner)
            val w = size.width * p
            if (w > 0f) {
                drawRoundRect(
                    Brush.horizontalGradient(Rainbow, startX = 0f, endX = size.width),
                    size = androidx.compose.ui.geometry.Size(w, h),
                    cornerRadius = corner
                )
                drawCircle(Color.White.copy(alpha = .35f), radius = h * 1.4f, center = androidx.compose.ui.geometry.Offset(w, midY))
                drawCircle(Color.White, radius = h * .5f, center = androidx.compose.ui.geometry.Offset(w, midY))
            }
            if (!done) {
                val sx = size.width * sweep
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = .4f), Color.Transparent),
                        startX = sx - 60.dp.toPx(),
                        endX = sx + 60.dp.toPx()
                    ),
                    cornerRadius = corner
                )
            }
        }
        Text(
            text = if (done) "SELESAI  •  $stepText" else stepText,
            color = Muted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )
    }
}

@Composable
private fun ScannerVisual(
    progress: Float,
    rotation: Float,
    sweep: Float,
    pulse: Float,
    done: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension * .39f
        val ring = Brush.sweepGradient(Rainbow, center = c)
        drawCircle(Color(0x1AFFFFFF), r * 1.23f, c)
        drawCircle(Color(0x12FFFFFF), r * 1.08f, c, style = Stroke(1.dp.toPx()))
        drawCircle(ring, r * 1.02f, c, style = Stroke(3.2.dp.toPx()))
        drawCircle(Color(0x55FFFFFF), r * .84f, c, style = Stroke(1.1.dp.toPx()))
        drawArc(
            brush = Brush.sweepGradient(Rainbow, center = c),
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 1.16f, c.y - r * 1.16f),
            size = androidx.compose.ui.geometry.Size(r * 2.32f, r * 2.32f),
            style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        )
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45f + rotation).toDouble())
            val x = c.x + kotlin.math.cos(angle).toFloat() * r * 1.12f
            val y = c.y + kotlin.math.sin(angle).toFloat() * r * 1.12f
            drawCircle(Color.White.copy(alpha = .25f * pulse), 3.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
        }
        val lineY = c.y - r * .68f + (r * 1.36f * sweep)
        if (!done) {
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF9EA4A8), Color.White, Color(0xFFDDE1E3), Color.Transparent)),
                androidx.compose.ui.geometry.Offset(c.x - r * .72f, lineY),
                androidx.compose.ui.geometry.Offset(c.x + r * .72f, lineY),
                strokeWidth = 2.dp.toPx()
            )
        }
        // Stylized optical aperture, kept compact so the progress ring remains dominant.
        drawCircle(Brush.radialGradient(listOf(Color(0xAABFC4C7), Color(0xFF34383B), Color(0xFF0A0C0E)), c, r * .72f), r * .70f, c)
        drawCircle(Color(0x99FFFFFF), r * .70f, c, style = Stroke(1.2.dp.toPx()))
        drawCircle(Color(0xFF090B0D), r * .34f, c)
        drawCircle(Brush.radialGradient(listOf(Color(0xAACED3D6), Color(0xFF53595D), Color(0xFF0B0D0F)), c, r * .40f), r * .33f, c)
        drawCircle(Color.White.copy(alpha = .75f), 2.dp.toPx(), androidx.compose.ui.geometry.Offset(c.x - r * .13f, c.y - r * .14f))
    }
}

@Composable
private fun ScanMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.liquidGlass(cornerRadius = 15.dp).padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = Muted, fontSize = 8.sp, letterSpacing = .8.sp, maxLines = 1)
        Text(value, color = Ice, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
