package com.fgcam.app.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fgcam.app.camera.ZoomInfo
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private val Silver = Color(0xFFD9DCDE)
private val SilverDim = Color(0xFF9A9DA0)
private val Graphite = Brush.verticalGradient(listOf(Color(0x59FFFFFF), Color(0x66141418), Color(0x73141418)))
private val Rim = Brush.verticalGradient(listOf(Color(0x99E6E8EA), Color(0x40C0C3C6)))

/** Jarak geser (dp) untuk menempuh seluruh rentang zoom. */
private const val DRAG_RANGE_DP = 200f

/** Graphite transparan + rim silver. Tanpa blur real-time agar preview tetap lancar di Android 8.1. */
private fun Modifier.graphiteGlass(radius: Int): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(Graphite).border(1.dp, Rim, shape)
}

/** Preset yang masuk rentang kamera aktif; 0.5x (atau minimum ultra-wide) hanya bila didukung. */
private fun presetsFor(min: Float, max: Float): List<Float> = buildList {
    if (min < 0.95f) add(min)
    add(1f)
    if (max >= 2f) add(2f)
    if (max >= 5f) add(5f)
}

private fun label(value: Float): String {
    val tenths = (value * 10f).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}x" else String.format(Locale.US, "%.1fx", tenths / 10f)
}

/**
 * Kontrol zoom gaya iPhone.
 * Tap = preset, tahan = buka panel, geser = zoom halus, lepas = panel tertutup.
 */
@Composable
fun ZoomControl(
    zoomFlow: StateFlow<ZoomInfo>,
    onPreset: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier
) {
    // State dikumpulkan di sini agar drag tidak merekomposisi seluruh layar kamera.
    val zoom by zoomFlow.collectAsState()
    val presets = remember(zoom.min, zoom.max) { presetsFor(zoom.min, zoom.max) }
    val activeIndex = presets.indexOfLast { zoom.ratio >= it - 0.05f }.coerceAtLeast(0)
    var expanded by remember { mutableStateOf(false) }

    val info by rememberUpdatedState(zoom)
    val presetList by rememberUpdatedState(presets)
    val preset by rememberUpdatedState(onPreset)
    val dragStart by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val opened by rememberUpdatedState(onOpened)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Panel melayang: tinggi layout 0 sehingga tombol lain tidak bergeser.
        Box(
            Modifier.layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                layout(p.width, 0) { p.place(0, -p.height - 10.dp.roundToPx()) }
            }
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(160)) + scaleIn(tween(180), 0.9f, TransformOrigin(0.5f, 1f)),
                exit = fadeOut(tween(140)) + scaleOut(tween(160), 0.92f, TransformOrigin(0.5f, 1f))
            ) {
                ZoomPanel(zoom, presets)
            }
        }

        Row(
            Modifier
                .graphiteGlass(24)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val slop = viewConfiguration.touchSlop
                        var cancelled = false
                        var released = false
                        var lastX = down.position.x
                        // Sebelum batas long-press: lepas = tap, geser = langsung drag.
                        val beforeTimeout = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (c == null || c.isConsumed) { cancelled = true; break }
                                c.consume()
                                if (!c.pressed) { released = true; break }
                                val d = c.position - down.position
                                if (abs(d.x) > slop) { lastX = c.position.x; break }
                                if (abs(d.y) > slop * 3) { cancelled = true; break }
                            }
                            true
                        }
                        if (cancelled) return@awaitEachGesture
                        if (released) {
                            val list = presetList
                            val i = (down.position.x / size.width * list.size).toInt().coerceIn(0, list.lastIndex)
                            preset(list[i])
                            return@awaitEachGesture
                        }
                        // Long press tanpa gerak: mulai dari posisi jari saat ini.
                        if (beforeTimeout == null) lastX = currentEvent.changes
                            .firstOrNull { it.id == down.id }?.position?.x ?: lastX

                        var ratio = info.ratio
                        expanded = true
                        dragStart()
                        opened()
                        try {
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                if (!c.pressed) break
                                val dx = c.position.x - lastX
                                lastX = c.position.x
                                val min = info.min
                                val max = info.max
                                if (dx != 0f && max > min) {
                                    // Skala logaritmik: tiap geseran terasa sama di zoom rendah maupun tinggi.
                                    ratio = (ratio * exp(dx / DRAG_RANGE_DP.dp.toPx() * ln(max / min)))
                                        .coerceIn(min, max)
                                    drag(ratio)
                                }
                            }
                        } finally {
                            expanded = false
                            dragEnd()
                        }
                    }
                }
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEachIndexed { index, value ->
                val active = index == activeIndex
                val text = label(if (active) zoom.ratio else value)
                Box(
                    Modifier
                        .width(48.dp)
                        .height(40.dp)
                        .semantics {
                            contentDescription = "Zoom ${label(value)}"
                            onClick { preset(value); true }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(if (active) 38.dp else 30.dp)
                            .clip(CircleShape)
                            .background(if (active) Silver else Color(0x40000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text,
                            color = if (active) Color(0xFF151515) else Color(0xFFF2F2F2),
                            fontSize = if (active) 12.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomPanel(zoom: ZoomInfo, presets: List<Float>) {
    fun fraction(value: Float): Float =
        if (zoom.max <= zoom.min) 0f
        else (ln(value / zoom.min) / ln(zoom.max / zoom.min)).coerceIn(0f, 1f)

    Column(
        Modifier
            .widthIn(max = 300.dp)
            .fillMaxWidth()
            .graphiteGlass(24)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            String.format(Locale.US, "%.1fx", zoom.ratio),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold
        )
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val y = size.height / 2f
            val inset = 8.dp.toPx()
            val span = size.width - 2 * inset
            for (i in 0..30) {
                val x = inset + span * i / 30f
                val h = (if (i % 5 == 0) 7.dp else 4.dp).toPx()
                drawLine(SilverDim.copy(alpha = 0.7f), Offset(x, y - h), Offset(x, y + h), 1.dp.toPx())
            }
            presets.forEach {
                drawCircle(Color.White, 2.5.dp.toPx(), Offset(inset + span * fraction(it), y + 13.dp.toPx()))
            }
            val thumbX = inset + span * fraction(zoom.ratio)
            drawLine(
                Silver, Offset(thumbX, y - 14.dp.toPx()), Offset(thumbX, y + 9.dp.toPx()),
                3.dp.toPx(), StrokeCap.Round
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text(label(zoom.min), color = SilverDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(label(zoom.max), color = SilverDim, fontSize = 11.sp)
        }
    }
}

/** Pinch dua jari pada preview. Memberi faktor perubahan, bukan nilai absolut. */
fun Modifier.pinchZoom(onStart: () -> Unit, onZoom: (Float) -> Unit, onEnd: () -> Unit): Modifier = composed {
    val start by rememberUpdatedState(onStart)
    val change by rememberUpdatedState(onZoom)
    val end by rememberUpdatedState(onEnd)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var pinching = false
            try {
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } >= 2) {
                        if (!pinching) { pinching = true; start() }
                        val factor = event.calculateZoom()
                        if (factor != 1f) change(factor)
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinching) end()
            }
        }
    }
}
