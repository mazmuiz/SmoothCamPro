package com.fgcam.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fgcam.app.ui.ios.IosSlider

@Composable
fun GlassSliderBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
) {
    IosSlider(value, valueRange, onValueChange, modifier)
}
