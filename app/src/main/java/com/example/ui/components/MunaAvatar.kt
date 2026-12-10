package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.AppState
import com.example.model.AvatarAssetConfig
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepCosmicPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.VividViolet
import com.example.ui.theme.WarmMagenta
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MunaAvatar(
    appState: AppState,
    inputAmplitude: Float,
    outputAmplitude: Float,
    animationsEnabled: Boolean,
    avatarAssets: AvatarAssetConfig,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 230.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "muna_avatar_motion")

    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_phase"
    )

    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val ringPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_pulse"
    )

    val activeAmp = when (appState) {
        AppState.LISTENING -> inputAmplitude
        AppState.SPEAKING -> outputAmplitude
        else -> 0f
    }

    val smoothAmp by animateFloatAsState(
        targetValue = activeAmp,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.72f),
        label = "smooth_amp"
    )

    val avatarScale = when {
        !animationsEnabled -> 1f
        appState == AppState.DISCONNECTED -> 0.96f
        appState == AppState.SPEAKING -> 1.0f + smoothAmp * 0.065f
        appState == AppState.HAPPY -> 1.04f + breathPhase * 0.02f
        appState == AppState.LISTENING -> 1.0f + smoothAmp * 0.03f
        else -> 1.0f + breathPhase * 0.025f
    }

    val borderBrush = remember(appState) {
        when (appState) {
            AppState.LISTENING -> Brush.sweepGradient(listOf(ElectricBlue, CyberCyan, NeonPurple, ElectricBlue))
            AppState.THINKING -> Brush.sweepGradient(listOf(NeonPurple, WarmMagenta, VividViolet, NeonPurple))
            AppState.SPEAKING -> Brush.sweepGradient(listOf(ElectricBlue, NeonPurple, WarmMagenta, ElectricBlue))
            AppState.HAPPY -> Brush.sweepGradient(listOf(WarmMagenta, ElectricBlue, NeonPurple, WarmMagenta))
            AppState.CONNECTING -> Brush.sweepGradient(listOf(ElectricBlue, VividViolet, Color.Transparent, ElectricBlue))
            AppState.IDLE -> Brush.linearGradient(listOf(NeonPurple.copy(alpha = 0.65f), ElectricBlue.copy(alpha = 0.45f)))
            AppState.DISCONNECTED -> Brush.linearGradient(listOf(Color(0x445B4B8A), Color(0x3334285A)))
        }
    }

    Box(
        modifier = modifier
            .size(avatarSize + 96.dp)
            .testTag("muna_avatar_container"),
        contentAlignment = Alignment.Center
    ) {
        // Futuristic multi-state Canvas aura, listening rings, thinking particles & speaking halo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = avatarSize.toPx() / 2f

            // Ambient radial glow behind Muna
            val glowColor = when (appState) {
                AppState.LISTENING -> ElectricBlue.copy(alpha = 0.24f + smoothAmp * 0.18f)
                AppState.THINKING -> NeonPurple.copy(alpha = 0.30f)
                AppState.SPEAKING -> ElectricBlue.copy(alpha = 0.22f + smoothAmp * 0.26f)
                AppState.HAPPY -> WarmMagenta.copy(alpha = 0.30f)
                AppState.CONNECTING -> CyberCyan.copy(alpha = 0.20f)
                AppState.IDLE -> NeonPurple.copy(alpha = 0.16f)
                AppState.DISCONNECTED -> VividViolet.copy(alpha = 0.07f)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = center,
                    radius = baseRadius * 1.55f
                ),
                radius = baseRadius * 1.55f,
                center = center
            )

            if (!animationsEnabled) return@Canvas

            when (appState) {
                AppState.LISTENING -> {
                    // Expanding blue glowing audio rings
                    for (i in 0..2) {
                        val progress = (ringPulse + i / 3f) % 1f
                        val radius = baseRadius + 8.dp.toPx() + progress * (36.dp.toPx() + smoothAmp * 18.dp.toPx())
                        val alpha = (1f - progress) * (0.55f + smoothAmp * 0.40f)
                        drawCircle(
                            color = ElectricBlue.copy(alpha = alpha.coerceIn(0f, 0.9f)),
                            radius = radius,
                            center = center,
                            style = Stroke(width = (2.5f - progress * 1.2f).dp.toPx())
                        )
                    }
                }

                AppState.THINKING -> {
                    // Orbiting purple neural particles
                    val particleCount = 10
                    for (i in 0 until particleCount) {
                        val angleRad = ((orbitAngle + i * (360f / particleCount)) * PI / 180.0).toFloat()
                        val wobble = sin((orbitAngle * 2f + i * 45f) * PI / 180.0).toFloat() * 6.dp.toPx()
                        val orbitRadius = baseRadius + 18.dp.toPx() + wobble
                        val px = center.x + cos(angleRad) * orbitRadius
                        val py = center.y + sin(angleRad) * orbitRadius
                        val dotRadius = if (i % 2 == 0) 4.5.dp.toPx() else 3.dp.toPx()
                        val dotColor = if (i % 2 == 0) NeonPurple else WarmMagenta
                        drawCircle(
                            color = dotColor.copy(alpha = 0.85f),
                            radius = dotRadius,
                            center = Offset(px, py)
                        )
                    }
                }

                AppState.SPEAKING -> {
                    // Dynamic speaking orbital equalizer arcs
                    val arcCount = 24
                    for (i in 0 until arcCount) {
                        val angle = (i * (360f / arcCount) + orbitAngle * 0.4f)
                        val rad = (angle * PI / 180.0).toFloat()
                        val wave = (sin(rad * 3f + orbitAngle * 0.08f) * 0.5f + 0.5f)
                        val barLen = 6.dp.toPx() + (smoothAmp * 26.dp.toPx() * (0.4f + 0.6f * wave))
                        val rInner = baseRadius + 6.dp.toPx()
                        val rOuter = rInner + barLen
                        val color = if (i % 2 == 0) ElectricBlue else NeonPurple
                        drawLine(
                            color = color.copy(alpha = 0.82f),
                            start = Offset(center.x + cos(rad) * rInner, center.y + sin(rad) * rInner),
                            end = Offset(center.x + cos(rad) * rOuter, center.y + sin(rad) * rOuter),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                AppState.HAPPY -> {
                    // Radiant cheerful sparkle halo
                    val sparkleCount = 12
                    for (i in 0 until sparkleCount) {
                        val rad = ((orbitAngle * 0.7f + i * (360f / sparkleCount)) * PI / 180.0).toFloat()
                        val dist = baseRadius + 16.dp.toPx() + (breathPhase * 12.dp.toPx())
                        val pos = Offset(center.x + cos(rad) * dist, center.y + sin(rad) * dist)
                        drawCircle(
                            color = (if (i % 2 == 0) ElectricBlue else WarmMagenta).copy(alpha = 0.9f),
                            radius = 3.5.dp.toPx(),
                            center = pos
                        )
                    }
                }

                AppState.CONNECTING -> {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color.Transparent, ElectricBlue, NeonPurple)),
                        startAngle = orbitAngle,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = Offset(center.x - baseRadius - 10.dp.toPx(), center.y - baseRadius - 10.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(
                            (baseRadius + 10.dp.toPx()) * 2f,
                            (baseRadius + 10.dp.toPx()) * 2f
                        ),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                AppState.IDLE, AppState.DISCONNECTED -> Unit
            }
        }

        // Core circular Muna avatar portrait with replaceable asset support
        val isHappy = appState == AppState.HAPPY
        val avatarDimAlpha = if (appState == AppState.DISCONNECTED) 0.58f else 1f

        Box(
            modifier = Modifier
                .size(avatarSize)
                .scale(avatarScale)
                .alpha(avatarDimAlpha)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(DeepCosmicPurple, ObsidianBlack)
                    )
                )
                .border(width = 2.5.dp, brush = borderBrush, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = isHappy,
                animationSpec = tween(durationMillis = 320),
                label = "avatar_expression_crossfade"
            ) { happy ->
                val customUri = if (happy) {
                    avatarAssets.customHappyUri ?: avatarAssets.customDefaultUri
                } else {
                    avatarAssets.customDefaultUri
                }
                val fallbackRes = if (happy) {
                    R.drawable.img_muna_avatar_happy
                } else {
                    R.drawable.img_muna_avatar_default
                }

                if (!customUri.isNullOrBlank()) {
                    val context = LocalContext.current
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(Uri.parse(customUri))
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(R.string.cd_muna_avatar),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = fallbackRes),
                        contentDescription = stringResource(R.string.cd_muna_avatar),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
