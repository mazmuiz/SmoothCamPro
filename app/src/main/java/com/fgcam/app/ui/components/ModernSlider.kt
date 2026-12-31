package com.fgcam.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fgcam.app.ui.ios.IosSlider

@Composable
fun ModernSlider(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    IosSlider(value, range, onChange, modifier)
}
