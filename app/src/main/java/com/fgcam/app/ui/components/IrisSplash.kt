package com.fgcam.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.cos
import kotlin.math.sin

private val SplashRainbow = listOf(
    Color(0xFFE5E1D8), Color(0xFF8D8B86), Color(0xFF4B4B49), Color(0xFFD2CEC5), Color(0xFFE5E1D8)
)

/** Splash GeoCam: silver optical emblem with a translucent Liquid Glass lens housing. */
@Composable
fun IrisSplash(modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "geocamSplash")
    val rotation by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6200, easing = LinearEasing), RepeatMode.Restart),
        label = "lensRotation"
    )
    val glow by motion.animateFloat(
        initialValue = .72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "lensGlow"
    )

    Box(
        modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF191918), Color(0xFF070808), Color(0xFF111211)))
        ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0x223F3F3B), Color.Transparent), center, size.minDimension * .62f),
                size.minDimension * .62f,
                center
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0x1A9C978C), Color.Transparent), Offset(size.width * .92f, size.height * .8f), size.minDimension * .42f),
                size.minDimension * .42f,
                Offset(size.width * .92f, size.height * .8f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(142.dp)
                    .liquidGlass(cornerRadius = 38.dp, activeGlow = true),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(106.dp)) {
                    val c = center
                    val radius = size.minDimension * .39f
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xAA77756E), Color(0xFF262623), Color(0xFF101110)), c, radius * 1.2f),
                        radius * 1.15f,
                        c
                    )
                    drawCircle(Brush.sweepGradient(SplashRainbow, c), radius * 1.15f, c, style = Stroke(3.4.dp.toPx()))
                    drawCircle(Color(0xAAFFFFFF), radius * .91f, c, style = Stroke(1.dp.toPx()))
                    val hole = radius * .46f
                    for (i in 0 until 6) {
                        val start = Math.toRadians((i * 60f + rotation).toDouble())
                        val end = start + Math.toRadians(60.0)
                        fun point(angle: Double, r: Float) = androidx.compose.ui.geometry.Offset(
                            c.x + cos(angle).toFloat() * r,
                            c.y + sin(angle).toFloat() * r
                        )
                        val path = Path().apply {
                            val a = point(start, hole)
                            val b = point(end, hole)
                            val d = point(end + .48, radius * .98f)
                            val e = point(start + .48, radius * .98f)
                            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); lineTo(e.x, e.y); close()
                        }
                        drawPath(path, Brush.linearGradient(listOf(Color(0xFFC9C5BB), Color(0xFF575650), Color(0xFF1B1B19))))
                    }
                    drawCircle(Color(0xFF101110), hole * .82f, c)
                    drawCircle(Color.White.copy(alpha = .65f * glow), radius * .12f, androidx.compose.ui.geometry.Offset(c.x - radius * .2f, c.y - radius * .22f))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "GeoCam",
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "CAPTURE  •  EXPLORE  •  MORE",
                color = Color(0xFFB7B5AE),
                fontSize = 10.sp,
                letterSpacing = 2.1.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(26.dp))
            Box(
                Modifier.size(width = 112.dp, height = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(SplashRainbow))
            )
        }
    }
}

/** Emblem lensa kecil untuk layar izin. */
@Composable
fun IrisEmblem(modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "geocamEmblem")
    val rotation by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "emblemRotation")
    Canvas(modifier.size(96.dp)) {
        val r = size.minDimension * .42f
        drawCircle(Brush.sweepGradient(SplashRainbow, center), r, center, style = Stroke(3.dp.toPx()))
        drawCircle(Color(0x333B3B38), r * .78f, center)
        for (i in 0 until 6) {
            val a = Math.toRadians((i * 60f + rotation).toDouble())
            val b = a + Math.toRadians(60.0)
            fun p(angle: Double, radius: Float) = androidx.compose.ui.geometry.Offset(center.x + cos(angle).toFloat() * radius, center.y + sin(angle).toFloat() * radius)
            val path = Path().apply {
                val p1 = p(a, r * .43f); val p2 = p(b, r * .43f)
                val p3 = p(b + .5, r); val p4 = p(a + .5, r)
                moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close()
            }
            drawPath(path, Brush.linearGradient(listOf(Color(0xFFC9C5BB), Color(0xFF55534E), Color(0xFF1A1A18))))
        }
        drawCircle(Color(0xFF101110), r * .35f, center)
    }
}
