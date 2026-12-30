package com.fgcam.app.ui.components
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
@Composable
fun IosSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (on) 16.dp else 0.dp, label = "iosSwitch")
    Box(modifier.size(38.dp, 22.dp).background(if (on) Color(0xFF34C759) else Color(0x55787880), CircleShape).padding(2.dp)) {
        Box(Modifier.offset(x = x).size(18.dp).background(Color.White, CircleShape))
    }
}
