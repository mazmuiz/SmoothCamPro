package com.fgcam.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.fgcam.app.ui.theme.FgCamAccent
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.max

/**
 * Lightweight curved zoom dial. The arc and tick marks are drawn in one Canvas pass;
 * no blur, bitmap effects, or per-frame animations are used while dragging.
 */
@Composable
fun ZoomControl(
    zoomRatio: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
    supportedZooms: List<Float> = listOf(1f, 2f, 3f, 4f, 5f)
) {
    val zooms = supportedZooms.filter { it > 0f }.distinct().sorted()
    if (zooms.isEmpty()) return
    val minZoom = zooms.first()
    val maxZoom = max(minZoom + 0.01f, zooms.last())
    val callbackState = rememberUpdatedState(onSelectZoom)
    val currentZoomState = rememberUpdatedState(zoomRatio.coerceIn(minZoom, maxZoom))

    fun zoomAt(position: Float, width: Float): Float {
        val fraction = (position / max(1f, width)).coerceIn(0f, 1f)
        // Logarithmic mapping feels natural across wide optical/digital zoom ranges.
        return exp(ln(minZoom) + (ln(maxZoom) - ln(minZoom)) * fraction)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(cornerRadius = 28.dp, activeGlow = false)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Text(
                text = String.format(java.util.Locale.US, "%.1f×", zoomRatio),
                color = FgCamAccent,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .liquidGlass(cornerRadius = 18.dp, activeGlow = true)
                    .padding(horizontal = 17.dp, vertical = 5.dp)
                    .align(Alignment.TopCenter)
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 35.dp)
                    .height(83.dp)
                    .pointerInput(minZoom, maxZoom) {
                        detectTapGestures { offset ->
                            callbackState.value(zoomAt(offset.x, size.width.toFloat()))
                        }
                    }
                    .pointerInput(minZoom, maxZoom) {
                        detectDragGestures(
                            onDragStart = { offset -> callbackState.value(zoomAt(offset.x, size.width.toFloat())) },
                            onDrag = { change, _ ->
                                change.consume()
                                callbackState.value(zoomAt(change.position.x, size.width.toFloat()))
                            }
                        )
                    }
            ) {
                drawCurvedZoomScale(
                    zoomRatio = currentZoomState.value,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    presets = zooms
                )
            }
        }
    }
}

private fun DrawScope.drawCurvedZoomScale(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    presets: List<Float>
) {
    val width = size.width
    val height = size.height
    val left = width * 0.055f
    val right = width * 0.945f
    val centerX = width * 0.5f
    val baseY = height * 0.82f
    val crownY = height * 0.12f
    val activeFraction = ((ln(zoomRatio.coerceIn(minZoom, maxZoom)) - ln(minZoom)) /
        (ln(maxZoom) - ln(minZoom)).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    val activeX = left + (right - left) * activeFraction

    val arc = Path().apply {
        moveTo(left, baseY)
        quadraticBezierTo(centerX, crownY - height * 0.18f, right, baseY)
    }
    drawPath(arc, Color.White.copy(alpha = 0.28f), style = Stroke(width = 5.dp.toPx()))
    drawPath(arc, Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.dp.toPx()))

    val tickCount =  fortyOne
    for (index in 0 until tickCount) {
        val fraction = index / (tickCount - 1f)
        val x = left + (right - left) * fraction
        val curve = 4f * fraction * (1f - fraction)
        val y = baseY - (baseY - crownY) * curve
        val major = index % 10 == 0
        val tickLength = if (major) 14.dp.toPx() else 8.dp.toPx()
        drawLine(
            color = Color.White.copy(alpha = if (major) 0.88f else 0.48f),
            start = androidx.compose.ui.geometry.Offset(x, y - tickLength / 2f),
            end = androidx.compose.ui.geometry.Offset(x, y + tickLength / 2f),
            strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx()
        )
    }

    // Active cyan marker follows the arc and is the only high-contrast moving element.
    val markerCurve = 4f * activeFraction * (1f - activeFraction)
    val markerY = baseY - (baseY - crownY) * markerCurve
    drawLine(
        color = Color(0xFF16CFFF),
        start = androidx.compose.ui.geometry.Offset(activeX, markerY - 20.dp.toPx()),
        end = androidx.compose.ui.geometry.Offset(activeX, markerY + 18.dp.toPx()),
        strokeWidth = 3.dp.toPx()
    )
    drawCircle(Color(0xFF16CFFF).copy(alpha = 0.20f), radius = 7.dp.toPx(),
        center = androidx.compose.ui.geometry.Offset(activeX, markerY))

    // Print only useful zoom landmarks, not every tick, to keep the dial clean.
    val labels = if (presets.size > 5) presets.filterIndexed { i, _ -> i == 0 || i == presets.lastIndex || i % 2 == 0 } else presets
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 12.dp.toPx()
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        textAlign = android.graphics.Paint.Align.CENTER
        alpha = 225
    }
    labels.forEach { value ->
        val fraction = ((ln(value) - ln(minZoom)) / (ln(maxZoom) - ln(minZoom)).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        val x = left + (right - left) * fraction
        val curve = 4f * fraction * (1f - fraction)
        val y = baseY - (baseY - crownY) * curve
        drawContext.canvas.nativeCanvas.drawText(
            if (value < 1f) String.format(java.util.Locale.US, "%.1f", value) else String.format(java.util.Locale.US, "%.0f", value),
            x, y + 27.dp.toPx(), paint
        )
    }
}

private const val fortyOne = 41
