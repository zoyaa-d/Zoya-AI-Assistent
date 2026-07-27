package com.example.zoya.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingMagenta
import com.example.ui.theme.NeonCyan
import com.example.zoya.model.ZoyaState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ZoyaOrbVisualizer(
    state: ZoyaState,
    amplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "OrbTransition")

    // Slow breathing animation
    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Breathing"
    )

    // Rotation angle for thinking state
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "Rotation"
    )

    // Wave phase animation
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag("zoya_orb_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = (this.size.width / 2f) * 0.55f

            when (state) {
                ZoyaState.IDLE -> {
                    val currentRadius = baseRadius * breathingScale
                    // Outer subtle glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                GlowingMagenta.copy(alpha = 0.45f),
                                ElectricViolet.copy(alpha = 0.2f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = currentRadius * 1.5f
                        ),
                        center = center,
                        radius = currentRadius * 1.5f
                    )
                    // Core Orb
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                GlowingMagenta,
                                ElectricViolet,
                                Color(0xFF1B0033)
                            ),
                            center = center,
                            radius = currentRadius
                        ),
                        center = center,
                        radius = currentRadius
                    )
                    // Inner ring accent
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.6f),
                        center = center,
                        radius = currentRadius * 0.85f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                ZoyaState.LISTENING -> {
                    val activeRadius = baseRadius + (amplitude * 40.dp.toPx())
                    // Reacting listening aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                NeonCyan.copy(alpha = 0.6f),
                                ElectricViolet.copy(alpha = 0.3f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = activeRadius * 1.6f
                        ),
                        center = center,
                        radius = activeRadius * 1.6f
                    )

                    // Draw active audio frequency waveform around circle
                    val wavePath = Path()
                    val points = 60
                    for (i in 0..points) {
                        val angle = (i.toDouble() / points) * 2.0 * Math.PI
                        val waveOffset = (sin(angle * 6.0 + wavePhase) * (amplitude * 28.dp.toPx())).toFloat()
                        val r = activeRadius + waveOffset
                        val x = (center.x + r * cos(angle)).toFloat()
                        val y = (center.y + r * sin(angle)).toFloat()

                        if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                    }
                    wavePath.close()

                    drawPath(
                        path = wavePath,
                        brush = Brush.sweepGradient(
                            colors = listOf(NeonCyan, GlowingMagenta, ElectricViolet, NeonCyan),
                            center = center
                        ),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Core sphere
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(NeonCyan.copy(alpha = 0.8f), ElectricViolet),
                            center = center,
                            radius = activeRadius * 0.8f
                        ),
                        center = center,
                        radius = activeRadius * 0.8f
                    )
                }

                ZoyaState.THINKING -> {
                    val currentRadius = baseRadius * breathingScale
                    // Rotating thinking ring
                    val rotRad = Math.toRadians(rotationAngle.toDouble())

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                GlowingMagenta.copy(alpha = 0.5f),
                                ElectricViolet.copy(alpha = 0.2f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = currentRadius * 1.4f
                        ),
                        center = center,
                        radius = currentRadius * 1.4f
                    )

                    // Spinning neon arc ring
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(NeonCyan, GlowingMagenta, Color.Transparent, NeonCyan),
                            center = center
                        ),
                        startAngle = rotationAngle,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(center.x - currentRadius * 1.2f, center.y - currentRadius * 1.2f),
                        size = androidx.compose.ui.geometry.Size(currentRadius * 2.4f, currentRadius * 2.4f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Core pulse
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(GlowingMagenta, ElectricViolet),
                            center = center,
                            radius = currentRadius * 0.75f
                        ),
                        center = center,
                        radius = currentRadius * 0.75f
                    )
                }

                ZoyaState.SPEAKING -> {
                    val speakRadius = baseRadius + (amplitude * 50.dp.toPx())

                    // Dynamic radiating output sound waves matching audio
                    for (w in 1..3) {
                        val ringRadius = speakRadius * (0.8f + w * 0.25f)
                        val alpha = (0.7f - w * 0.2f).coerceIn(0.1f, 0.8f)
                        drawCircle(
                            color = GlowingMagenta.copy(alpha = alpha),
                            center = center,
                            radius = ringRadius,
                            style = Stroke(width = (3.dp.toPx() + amplitude * 4.dp.toPx()))
                        )
                    }

                    // Bright core speaking orb
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                GlowingMagenta,
                                ElectricViolet,
                                Color(0xFF320066)
                            ),
                            center = center,
                            radius = speakRadius
                        ),
                        center = center,
                        radius = speakRadius
                    )

                    drawCircle(
                        color = Color.White.copy(alpha = 0.8f),
                        center = center,
                        radius = speakRadius * 0.3f
                    )
                }

                ZoyaState.ERROR -> {
                    drawCircle(
                        color = Color.Red.copy(alpha = 0.3f),
                        center = center,
                        radius = baseRadius * 1.3f
                    )
                    drawCircle(
                        color = Color(0xFFD32F2F),
                        center = center,
                        radius = baseRadius
                    )
                }
            }
        }
    }
}
