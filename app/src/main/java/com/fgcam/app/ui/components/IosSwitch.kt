package com.fgcam.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun IosSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (on) 20.dp else 0.dp, label = "iosSwitch")
    val track by animateColorAsState(if (on) Color(0xFFAEAEB2) else Color(0xFF39393D), label = "iosSwitchTrack")
    Box(modifier.size(51.dp, 31.dp).background(track, CircleShape).padding(2.dp)) {
        Box(Modifier.offset(x = x).size(27.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape))
    }
}
