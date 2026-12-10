package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepCosmicPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VividViolet
import com.example.ui.theme.WarmMagenta

@Composable
fun VoiceButton(
    appState: AppState,
    isPoweredOn: Boolean,
    isMicMuted: Boolean,
    inputAmplitude: Float,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_halo_scale"
    )

    val reactiveScale by animateFloatAsState(
        targetValue = when {
            !animationsEnabled -> 1f
            isPoweredOn && !isMicMuted && appState == AppState.LISTENING -> 1f + inputAmplitude * 0.14f
            isPoweredOn && appState == AppState.SPEAKING -> 1.04f
            else -> 1f
        },
        animationSpec = spring(stiffness = 450f, dampingRatio = 0.7f),
        label = "reactive_mic_scale"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when {
            !isPoweredOn -> NeonPurple
            isMicMuted -> RoseError
            appState == AppState.LISTENING -> ElectricBlue
            appState == AppState.SPEAKING -> CyberCyan
            appState == AppState.THINKING -> NeonPurple
            appState == AppState.HAPPY -> WarmMagenta
            else -> VividViolet
        },
        label = "mic_primary_glow"
    )

    val haloScale = if (animationsEnabled && isPoweredOn && !isMicMuted) pulse else 1f

    Box(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer translucent energy halo
        Box(
            modifier = Modifier
                .size(90.dp)
                .scale(haloScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = if (isPoweredOn) 0.38f else 0.18f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Core circular microphone button
        Box(
            modifier = Modifier
                .size(76.dp)
                .scale(reactiveScale)
                .clip(CircleShape)
                .background(
                    brush = if (!isPoweredOn) {
                        Brush.linearGradient(listOf(VividViolet, DeepCosmicPurple))
                    } else if (isMicMuted) {
                        Brush.linearGradient(listOf(Color(0xFF4A1936), DeepCosmicPurple))
                    } else {
                        Brush.linearGradient(listOf(ElectricBlue, NeonPurple))
                    }
                )
                .border(
                    width = 2.dp,
                    color = primaryGlow.copy(alpha = 0.9f),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White),
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    }
                )
                .testTag("mic_button"),
            contentAlignment = Alignment.Center
        ) {
            val icon = when {
                !isPoweredOn -> Icons.Rounded.Mic
                isMicMuted -> Icons.Rounded.MicOff
                appState == AppState.SPEAKING -> Icons.Rounded.GraphicEq
                else -> Icons.Rounded.Mic
            }
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.cd_mic_button),
                tint = TextPrimary,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
