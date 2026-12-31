package com.fgcam.app.ui.ios

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ikon garis tipis buatan sendiri bergaya SF Symbols (SF Symbols tidak boleh dibundel di Android). */
object IosIcons {
    private fun line(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ).build()

    val ChevronLeft = line("chevronLeft", "M15 5L8 12L15 19")
    val Controls = line("controls", "M4 7H11M17 7H20M4 17H7M13 17H20M14 4.5a2.5 2.5 0 1 0 0.01 0M10 14.5a2.5 2.5 0 1 0 0.01 0")
    val Gear = line("gear", "M12 8.5a3.5 3.5 0 1 0 0.01 0M12 2.5V5M12 19V21.5M2.5 12H5M19 12H21.5M5.3 5.3L7 7M17 17L18.7 18.7M5.3 18.7L7 17M17 7L18.7 5.3")
    val Share = line("share", "M12 3V15M8 7L12 3L16 7M7 10H5V21H19V10H17")
    val Trash = line("trash", "M4 7H20M9 7V4H15V7M6 7L7 21H17L18 7M10 11V17M14 11V17")
    val Flash = line("flash", "M13 2L5 14H11L10 22L19 9H13Z")
    val FlashOff = line("flashOff", "M13 2L5 14H11L10 22L19 9H13ZM4 4L20 20")
    val FlashAuto = line("flashAuto", "M11 2L4 14H10L9 22L16 11H11ZM15 22L18 15L21 22M16 20H20")
    val Timer = line("timer", "M12 6a8 8 0 1 0 0.01 0M12 14L15 10M10 2.5H14")
    val Crop = line("crop", "M4 9V4H9M15 4H20V9M20 15V20H15M9 20H4V15")
    val Exposure = line("exposure", "M4 4H20V20H4ZM4 20L20 4M7 8.5H11M9 6.5V10.5M13 16H17")
    val Mic = line("mic", "M9 6a3 3 0 0 1 6 0V11a3 3 0 0 1-6 0ZM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M9 21H15")
    val MicOff = line("micOff", "M9 6a3 3 0 0 1 6 0V11a3 3 0 0 1-6 0ZM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M4 4L20 20")
    val Stabilize = line("stabilize", "M8 4H16V20H8ZM4 8V16M20 8V16")
    val Photo = line("photo", "M4 5H20V19H4ZM4 16L9 11L13 15L16 12L20 16M15 9h0.01")
    val Folder = line("folder", "M3 6H10L12 8H21V19H3Z")
    val Lock = line("lock", "M6 11H18V21H6ZM8.5 11V7.5a3.5 3.5 0 0 1 7 0V11")
}
