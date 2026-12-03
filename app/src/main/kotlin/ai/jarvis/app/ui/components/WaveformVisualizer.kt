package ai.jarvis.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import ai.jarvis.app.model.JarvisVoiceState
import ai.jarvis.app.ui.theme.AccentSilverCyan
import ai.jarvis.app.ui.theme.ObsidianBorder
import kotlin.math.sin

@Composable
fun WaveformVisualizer(
    state: JarvisVoiceState,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveformTransition")

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    JarvisVoiceState.IDLE -> 3000
                    JarvisVoiceState.LISTENING -> 1400
                    JarvisVoiceState.PROCESSING -> 900
                    JarvisVoiceState.RESPONDING -> 1200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phaseAnimation"
    )

    val amplitudeMultiplier by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "amplitudePulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
    ) {
        val barCount = 28
        val spacing = size.width / (barCount * 1.6f)
        val barWidth = spacing * 0.75f
        val maxHeight = size.height * 0.95f
        val centerY = size.height / 2

        val startX = (size.width - (barCount * spacing)) / 2f

        for (i in 0 until barCount) {
            val normalizedIndex = i.toFloat() / barCount
            // Bell curve envelope so edges stay subtle and center is pronounced
            val envelope = sin(normalizedIndex * Math.PI).toFloat()

            val rawHeightFactor = when (state) {
                JarvisVoiceState.IDLE -> {
                    val wave = sin((i * 0.35f) + phase).toFloat()
                    0.20f + (wave * 0.15f * envelope)
                }
                JarvisVoiceState.LISTENING -> {
                    val wave = sin((i * 0.6f) + phase * 2).toFloat()
                    0.35f + (Math.abs(wave) * 0.60f * envelope * amplitudeMultiplier)
                }
                JarvisVoiceState.PROCESSING -> {
                    val wave = sin((i * 0.8f) - phase * 3).toFloat()
                    0.25f + (Math.abs(wave) * 0.45f * envelope)
                }
                JarvisVoiceState.RESPONDING -> {
                    val wave1 = sin((i * 0.5f) + phase * 2.5f).toFloat()
                    val wave2 = sin((i * 1.1f) - phase * 1.8f).toFloat()
                    0.30f + (Math.abs(wave1 * 0.5f + wave2 * 0.5f) * 0.70f * envelope * amplitudeMultiplier)
                }
            }

            val barHeight = (rawHeightFactor * maxHeight).coerceIn(4f, maxHeight)
            val top = centerY - (barHeight / 2)
            val x = startX + (i * spacing)

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        AccentSilverCyan.copy(alpha = if (state == JarvisVoiceState.IDLE) 0.5f else 0.9f),
                        ObsidianBorder.copy(alpha = 0.8f)
                    ),
                    startY = top,
                    endY = top + barHeight
                ),
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}
