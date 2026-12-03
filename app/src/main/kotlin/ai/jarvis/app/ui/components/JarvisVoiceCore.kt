package ai.jarvis.app.ui.components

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.jarvis.app.model.JarvisVoiceState
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.AccentSilverCyanGlow
import ai.jarvis.app.ui.theme.AccentSilverCyanMuted
import ai.jarvis.app.ui.theme.ObsidianBorder
import ai.jarvis.app.ui.theme.ObsidianElevated
import ai.jarvis.app.ui.theme.ObsidianSurface
import ai.jarvis.app.ui.theme.TextMuted
import ai.jarvis.app.ui.theme.TextPrimary
import ai.jarvis.app.ui.theme.TextSecondary

@Composable
fun JarvisVoiceCore(
    state: JarvisVoiceState,
    modifier: Modifier = Modifier,
    onCoreClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "corePulse")

    // Idle breathing pulse
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulse"
    )

    // Continuous rotation for processing state
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotationAngle"
    )

    // Wave ripple for listening/responding
    val rippleScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rippleScale"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(230.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCoreClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(230.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val baseRadius = size.minDimension / 2

                // Outer Telemetry Ring (Dark precision border)
                drawCircle(
                    color = ObsidianBorder,
                    radius = baseRadius * 0.94f,
                    center = center,
                    style = Stroke(width = 1.5f)
                )

                // Micro Calibration Ticks on Perimeter (Automotive gauge style)
                val tickCount = 48
                for (i in 0 until tickCount) {
                    val angle = (i * (360f / tickCount)) * (Math.PI / 180f)
                    val isMajor = i % 6 == 0
                    val tickLen = if (isMajor) 9f else 4f
                    val outerR = baseRadius * 0.92f
                    val innerR = outerR - tickLen
                    val start = Offset(
                        (center.x + innerR * Math.cos(angle)).toFloat(),
                        (center.y + innerR * Math.sin(angle)).toFloat()
                    )
                    val end = Offset(
                        (center.x + outerR * Math.cos(angle)).toFloat(),
                        (center.y + outerR * Math.sin(angle)).toFloat()
                    )
                    drawHorizontalLine(
                        start = start,
                        end = end,
                        color = if (isMajor) AccentSilverCyan.copy(alpha = 0.6f) else ObsidianBorder
                    )
                }

                // Middle Dynamic Track based on State
                when (state) {
                    JarvisVoiceState.IDLE -> {
                        // Subtle breathing secondary ring
                        drawCircle(
                            color = AccentSilverCyanMuted,
                            radius = baseRadius * 0.76f * idlePulse,
                            center = center,
                            style = Stroke(width = 2f)
                        )
                    }
                    JarvisVoiceState.LISTENING -> {
                        // Expanding acoustic ripples
                        drawCircle(
                            color = AccentSilverCyanGlow,
                            radius = baseRadius * 0.82f * rippleScale,
                            center = center,
                            style = Stroke(width = 2.5f)
                        )
                        drawCircle(
                            color = AccentSilverCyan.copy(alpha = 0.25f),
                            radius = baseRadius * 0.72f * rippleScale,
                            center = center,
                            style = Stroke(width = 1.5f)
                        )
                    }
                    JarvisVoiceState.PROCESSING -> {
                        // Quad-arc rotating tracking segments
                        val arcRadius = baseRadius * 0.78f
                        val arcSize = Size(arcRadius * 2, arcRadius * 2)
                        val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                        for (j in 0..3) {
                            drawArc(
                                color = AccentSilverCyan,
                                startAngle = rotationAngle + (j * 90f),
                                sweepAngle = 45f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        }
                    }
                    JarvisVoiceState.RESPONDING -> {
                        // Harmonized dual active rings
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(AccentSilverCyan.copy(alpha = 0.35f), Color.Transparent),
                                center = center,
                                radius = baseRadius * 0.88f
                            ),
                            radius = baseRadius * 0.85f,
                            center = center
                        )
                        drawCircle(
                            color = AccentSilverCyan,
                            radius = baseRadius * 0.78f * rippleScale,
                            center = center,
                            style = Stroke(width = 3f)
                        )
                    }
                }

                // Inner Core Disc (Obsidian Elevated)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ObsidianElevated, ObsidianSurface),
                        center = center,
                        radius = baseRadius * 0.55f
                    ),
                    radius = baseRadius * 0.52f,
                    center = center
                )

                // Inner Precision Rim
                drawCircle(
                    color = when (state) {
                        JarvisVoiceState.IDLE -> ObsidianBorder
                        JarvisVoiceState.LISTENING -> AccentSilverCyan.copy(alpha = 0.8f)
                        JarvisVoiceState.PROCESSING -> AccentSilverCyan
                        JarvisVoiceState.RESPONDING -> AccentSilverCyan
                    },
                    radius = baseRadius * 0.52f,
                    center = center,
                    style = Stroke(width = 1.5f)
                )

                // Central Luminous Node
                val nodeGlowRadius = baseRadius * 0.22f * (if (state == JarvisVoiceState.IDLE) idlePulse else rippleScale)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AccentSilverCyan.copy(alpha = if (state == JarvisVoiceState.IDLE) 0.65f else 0.95f),
                            AccentSilverCyan.copy(alpha = 0.2f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = nodeGlowRadius
                    ),
                    radius = nodeGlowRadius,
                    center = center
                )

                // Core metallic center point
                drawCircle(
                    color = TextPrimary,
                    radius = baseRadius * 0.045f,
                    center = center
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // State Typography Label
        Text(
            text = state.label,
            color = AccentSilverCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.2.sp
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = state.subText,
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHorizontalLine(
    start: Offset,
    end: Offset,
    color: Color
) {
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = 1.2f
    )
}
