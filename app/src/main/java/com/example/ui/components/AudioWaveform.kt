package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import com.example.audio.AudioUtils
import com.example.model.AppState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarmMagenta

@Composable
fun AudioWaveform(
    appState: AppState,
    inputAmplitude: Float,
    outputAmplitude: Float,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveform_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val targetEnergy = when (appState) {
        AppState.LISTENING -> inputAmplitude.coerceAtLeast(0.10f)
        AppState.SPEAKING -> outputAmplitude.coerceAtLeast(0.18f)
        AppState.THINKING -> 0.28f
        AppState.CONNECTING -> 0.22f
        AppState.HAPPY -> 0.35f
        AppState.IDLE -> 0.08f
        AppState.DISCONNECTED -> 0.02f
    }

    val smoothEnergy by animateFloatAsState(
        targetValue = if (animationsEnabled) targetEnergy else targetEnergy * 0.4f,
        animationSpec = spring(stiffness = 480f, dampingRatio = 0.72f),
        label = "smooth_wave_energy"
    )

    val effectivePhase = if (animationsEnabled) phase else 0.7f
    val barCount = 31
    val bands = AudioUtils.buildWaveformBands(
        barCount = barCount,
        amplitude = smoothEnergy,
        phase = effectivePhase
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        val totalWidth = size.width
        val maxBarHeight = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.52f).coerceIn(3.dp.toPx(), 7.dp.toPx())

        val brush = when (appState) {
            AppState.LISTENING -> Brush.verticalGradient(listOf(ElectricBlue, CyberCyan))
            AppState.SPEAKING -> Brush.verticalGradient(listOf(ElectricBlue, NeonPurple, WarmMagenta))
            AppState.THINKING -> Brush.verticalGradient(listOf(NeonPurple, WarmMagenta))
            AppState.HAPPY -> Brush.verticalGradient(listOf(WarmMagenta, ElectricBlue))
            AppState.CONNECTING -> Brush.verticalGradient(listOf(CyberCyan, NeonPurple))
            AppState.IDLE -> Brush.verticalGradient(listOf(NeonPurple.copy(alpha = 0.55f), ElectricBlue.copy(alpha = 0.45f)))
            AppState.DISCONNECTED -> Brush.verticalGradient(listOf(TextMuted.copy(alpha = 0.28f), TextMuted.copy(alpha = 0.16f)))
        }

        bands.forEachIndexed { index, magnitude ->
            val barH = (maxBarHeight * magnitude).coerceAtLeast(4.dp.toPx())
            val x = index * slotWidth + (slotWidth - barWidth) / 2f
            val y = (maxBarHeight - barH) / 2f
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
