package com.fgcam.app.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fgcam.app.ui.theme.FgCamTextPrimary
import com.fgcam.app.ui.theme.FgCamTextSecondary
import com.fgcam.app.ui.theme.FgCamTypography
import kotlin.math.abs

/** Geser satu jari ke kiri (+1) atau kanan (-1). Cubit zoom diabaikan. */
@Composable
fun Modifier.swipeModes(onSwipe: (Int) -> Unit): Modifier {
    val callback by rememberUpdatedState(onSwipe)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var multi = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) multi = true
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    val d = change.position - down.position
                    if (!multi && abs(d.x) > 64.dp.toPx() && abs(d.x) > 2 * abs(d.y)) {
                        change.consume()
                        callback(if (d.x < 0) 1 else -1)
                    }
                    break
                }
            }
        }
    }
}

/** Pemilih mode ala iPhone: ikut jari, momentum, lalu snap ke tengah. */
@Composable
fun ModeSelector(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val itemWidth = 96.dp
    val widthPx = with(LocalDensity.current) { itemWidth.toPx() }
    val position = remember { Animatable(selectedIndex.toFloat()) }
    val scope = rememberCoroutineScope()
    val centered by remember { derivedStateOf { position.value.roundToInt() } }
    val snap = spring<Float>(dampingRatio = 0.8f, stiffness = 400f)
    LaunchedEffect(selectedIndex) { position.animateTo(selectedIndex.toFloat(), snap) }

    Box(
        modifier = modifier.fillMaxWidth().height(48.dp)
            .liquidGlass(cornerRadius = 50.dp, activeGlow = true)
            .clip(RoundedCornerShape(50)).draggable(
            orientation = Orientation.Horizontal,
            enabled = enabled,
            state = rememberDraggableState { delta ->
                scope.launch {
                    position.snapTo((position.value - delta / widthPx).coerceIn(0f, labels.lastIndex.toFloat()))
                }
            },
            onDragStopped = { velocity ->
                val target = (position.value - velocity / widthPx * 0.12f)
                    .roundToInt().coerceIn(0, labels.lastIndex)
                scope.launch { position.animateTo(target.toFloat(), snap) }
                onSelect(target)
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        // lensa kaca: melar saat digeser
        Box(
            Modifier.width(itemWidth + 8.dp).height(42.dp)
                .graphicsLayer {
                    val d = kotlin.math.abs(position.value - position.value.roundToInt())
                    scaleX = 1f + d * 0.3f
                    scaleY = 1f - d * 0.12f
                }
                .liquidGlass(cornerRadius = 50.dp, activeGlow = true)
        )
        labels.forEachIndexed { index, label ->
            Box(
                Modifier
                    .offset { IntOffset(((index - position.value) * widthPx).roundToInt(), 0) }
                    .width(itemWidth).height(52.dp)
                    .graphicsLayer {
                        val d = kotlin.math.abs(index - position.value)
                        alpha = (1f - (d - 1f) * 0.6f).coerceIn(0.2f, 1f)
                    }
                    .clickable(enabled = enabled) { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                // Segmented ala iOS: label terpilih tebal putih, lainnya abu-abu.
                Text(
                    label,
                    style = FgCamTypography.labelMedium,
                    color = if (index == centered) Color.White else Color(0xFFC9D0D8),
                    fontWeight = if (index == centered) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
