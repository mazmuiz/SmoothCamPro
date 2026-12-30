package com.fgcam.app.ui.components
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
@Composable
fun ModernSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange)
    val span = range.endInclusive - range.start
    fun at(x: Float, w: Int, pad: Float) = range.start + ((x - pad) / (w - 2 * pad)).coerceIn(0f, 1f) * span
    Canvas(modifier.fillMaxWidth().height(36.dp)
        .pointerInput(range) { detectTapGestures { change(at(it.x, size.width, 14.dp.toPx())) } }
        .pointerInput(range) { detectHorizontalDragGestures { p, _ -> p.consume(); change(at(p.position.x, size.width, 14.dp.toPx())) } }) {
        val pad = 14.dp.toPx()
        val y = size.height / 2
        val x = pad + ((value - range.start) / span).coerceIn(0f, 1f) * (size.width - 2 * pad)
        drawLine(Color(0x33000000), Offset(pad, y), Offset(size.width - pad, y), 8.dp.toPx(), StrokeCap.Round)
        drawLine(Color(0xFF0A84FF), Offset(pad, y), Offset(x, y), 8.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0x33000000), 14.dp.toPx(), Offset(x, y + 1.dp.toPx()))
        drawCircle(Color.White, 13.dp.toPx(), Offset(x, y))
    }
}
