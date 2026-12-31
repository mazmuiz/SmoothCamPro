package com.fgcam.app.ui.ios

import com.fgcam.app.ui.components.liquidGlass
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Token warna tema gelap iOS. Aksen putih/silver, tanpa biru. */
object IosColor {
    val Black = Color(0xFF000000)
    val Group = Color(0xFF1C1C1E)
    val Elevated = Color(0xFF2C2C2E)
    val Fill = Color(0x3D787880)
    val Selected = Color(0xFF636366)
    val Separator = Color(0x99545458)
    val Label = Color(0xFFFFFFFF)
    val Secondary = Color(0x99EBEBF5)
    val Silver = Color(0xFFD1D1D6)
    val Destructive = Color(0xFFFF453A)
}

/** Umpan balik tekan gaya iOS (meredup), pengganti ripple Material. */
object IosPressIndication : Indication {
    private class Instance(private val pressed: State<Boolean>) : IndicationInstance {
        override fun ContentDrawScope.drawIndication() {
            drawContent()
            if (pressed.value) drawRect(Color.White.copy(alpha = 0.10f))
        }
    }

    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val pressed = interactionSource.collectIsPressedAsState()
        return remember(interactionSource) { Instance(pressed) }
    }
}

private fun text(size: Int, color: Color = IosColor.Label, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, color = color, fontWeight = weight)

@Composable
fun IosNavBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    trailing: String? = null,
    onTrailing: () -> Unit = {}
) {
    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
        Row(
            Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(IosIcons.ChevronLeft, "Kembali", tint = IosColor.Label, modifier = Modifier.size(22.dp))
            Text(backLabel, style = text(17))
        }
        Text(title, style = text(17, weight = FontWeight.SemiBold), modifier = Modifier.align(Alignment.Center))
        if (trailing != null) {
            Text(
                trailing, style = text(17),
                modifier = Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailing).padding(8.dp)
            )
        }
    }
}

@Composable
fun IosLargeTitle(title: String) {
    Text(title, style = text(34, weight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

/** Daftar berkelompok (inset grouped). */
@Composable
fun IosGroup(header: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) Text(header.uppercase(), style = text(13, IosColor.Secondary), modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 7.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(IosColor.Group), content = content)
        if (footer != null) Text(footer, style = text(13, IosColor.Secondary), modifier = Modifier.padding(16.dp, 7.dp, 16.dp, 0.dp))
    }
}

@Composable
fun IosSeparator() {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp).background(IosColor.Separator))
}

@Composable
fun IosRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    separator: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = text(17, if (enabled) IosColor.Label else IosColor.Secondary))
            if (subtitle != null) Text(subtitle, style = text(13, IosColor.Secondary))
        }
        if (value != null) Text(value, style = text(17, IosColor.Secondary))
        trailing()
    }
    if (separator) IosSeparator()
}

@Composable
fun IosSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    separator: Boolean = true
) {
    IosRow(title, subtitle, enabled = enabled, separator = separator, onClick = { onChange(!checked) }) {
        com.fgcam.app.ui.components.IosSwitch(checked)
    }
}

@Composable
fun IosSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val change by rememberUpdatedState(onChange)
    val span = (range.endInclusive - range.start).coerceAtLeast(1e-6f)
    fun at(x: Float, width: Int, pad: Float) =
        range.start + ((x - pad) / (width - 2 * pad)).coerceIn(0f, 1f) * span
    Canvas(
        modifier.fillMaxWidth().height(36.dp)
            .pointerInput(range) { detectTapGestures { change(at(it.x, size.width, 14.dp.toPx())) } }
            .pointerInput(range) {
                detectHorizontalDragGestures { c, _ -> c.consume(); change(at(c.position.x, size.width, 14.dp.toPx())) }
            }
    ) {
        val pad = 14.dp.toPx()
        val y = size.height / 2f
        val x = pad + ((value - range.start) / span).coerceIn(0f, 1f) * (size.width - 2 * pad)
        drawLine(IosColor.Fill, Offset(pad, y), Offset(size.width - pad, y), 4.dp.toPx(), StrokeCap.Round)
        drawLine(IosColor.Silver, Offset(pad, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0x55000000), 14.5.dp.toPx(), Offset(x, y + 2.dp.toPx()))
        drawCircle(Color.White, 14.dp.toPx(), Offset(x, y))
    }
}

@Composable
fun IosSliderRow(
    title: String,
    valueText: String,
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    separator: Boolean = true
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, style = text(17), modifier = Modifier.weight(1f))
            Text(valueText, style = text(17, IosColor.Secondary))
        }
        IosSlider(value, range, onChange)
    }
    if (separator) IosSeparator()
}

@Composable
fun <T> IosSegmented(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(IosColor.Fill).padding(2.dp)) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier.weight(1f)
                    .then(if (active) Modifier.shadow(3.dp, RoundedCornerShape(7.dp)) else Modifier)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) IosColor.Selected else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 2.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label(option), style = text(13, weight = if (active) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1)
            }
        }
    }
}

/** Tombol kapsul; utama = putih dengan teks hitam. */
@Composable
fun IosButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true) {
    Box(
        modifier.clip(CircleShape)
            .background(if (!enabled) IosColor.Elevated else if (primary) IosColor.Label else IosColor.Fill)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 22.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        val color = if (!enabled) IosColor.Secondary else if (primary) IosColor.Black else IosColor.Label
        Text(label, style = text(17, color, FontWeight.SemiBold))
    }
}

@Composable
fun IosIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).liquidGlass(cornerRadius = 20.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, description, tint = IosColor.Label, modifier = Modifier.size(22.dp)) }
}

/** Dialog konfirmasi gaya UIAlertController. */
@Composable
fun IosAlert(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.width(270.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xF22C2C2E))) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = text(17, weight = FontWeight.SemiBold), textAlign = TextAlign.Center)
                Text(message, style = text(13), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(IosColor.Separator))
            Row(Modifier.height(44.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("Batal", style = text(17, weight = FontWeight.SemiBold))
                }
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(IosColor.Separator))
                Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onConfirm), contentAlignment = Alignment.Center) {
                    Text(confirm, style = text(17, IosColor.Destructive))
                }
            }
        }
    }
}

/** Action sheet dari bawah untuk aksi destruktif. */
@Composable
fun IosActionSheet(message: String, action: String, onAction: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }.padding(8.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xF52C2C2E))) {
                    Text(message, style = text(13, IosColor.Secondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp))
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(IosColor.Separator))
                    Box(Modifier.fillMaxWidth().height(57.dp).clickable(onClick = onAction), contentAlignment = Alignment.Center) {
                        Text(action, style = text(20, IosColor.Destructive))
                    }
                }
                Box(
                    Modifier.fillMaxWidth().height(57.dp).clip(RoundedCornerShape(14.dp)).background(IosColor.Elevated).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { Text("Batal", style = text(20, weight = FontWeight.SemiBold)) }
            }
        }
    }
}

@Composable
fun IosTextField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = text(17),
        cursorBrush = SolidColor(IosColor.Label),
        modifier = modifier,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = text(17, IosColor.Secondary))
                inner()
            }
        }
    )
}

/** Indikator aktivitas 8 jeruji ala iOS. */
@Composable
fun IosSpinner(modifier: Modifier = Modifier.size(22.dp)) {
    val step by rememberInfiniteTransition(label = "spinner").animateFloat(
        0f, 8f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "spoke"
    )
    Canvas(modifier) {
        val r = size.minDimension / 2f
        for (i in 0 until 8) {
            val age = ((step.toInt() - i) + 8) % 8
            rotate(i * 45f) {
                drawLine(
                    Color.White.copy(alpha = 1f - age * 0.11f),
                    Offset(center.x, center.y - r * 0.9f), Offset(center.x, center.y - r * 0.45f),
                    r * 0.2f, StrokeCap.Round
                )
            }
        }
    }
}
