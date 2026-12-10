package com.example.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MunaUiState
import com.example.ui.components.AnimatedRgbVideoBox
import com.example.ui.components.AudioWaveform
import com.example.ui.components.MunaAvatar
import com.example.ui.components.StatusIndicator
import com.example.ui.components.VoiceButton
import com.example.ui.theme.DeepCosmicPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceHigh
import com.example.ui.theme.MidnightViolet
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoseError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    uiState: MunaUiState,
    onPowerToggle: () -> Unit,
    onMicTapped: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissRationale: () -> Unit,
    onClearError: () -> Unit,
    onUploadDashboardLogo: (Uri) -> Unit,
    onUploadDashboardVideo: (Uri) -> Unit,
    onClearDashboardVideo: () -> Unit,
    onRestoreDashboardMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var videoSectionY by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .drawBehind {
                // Atmospheric futuristic black & dark-purple radial nebula backdrop
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(ObsidianBlack, DeepCosmicPurple, ObsidianBlack)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(NeonPurple.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.22f),
                        radius = size.width * 0.7f
                    ),
                    center = Offset(size.width * 0.2f, size.height * 0.22f),
                    radius = size.width * 0.7f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricBlue.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.65f),
                        radius = size.width * 0.65f
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.65f),
                    radius = size.width * 0.65f
                )
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isExpandedScreen = maxWidth >= 840.dp
            val avatarSize = when {
                maxHeight < 620.dp -> 168.dp
                maxHeight < 740.dp -> 200.dp
                else -> 228.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = if (isExpandedScreen) 1080.dp else 560.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top branding header + quick Dashboard Jump Pills (on compact/medium layouts)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("brand_title")
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!isExpandedScreen) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val isVideoSectionVisible = videoSectionY > 0 && scrollState.value >= (videoSectionY * 0.55f)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(GlassSurface)
                                .border(1.dp, GlassBorder.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DashboardJumpPill(
                                icon = Icons.Outlined.GraphicEq,
                                label = stringResource(R.string.dashboard_tab_voice),
                                active = !isVideoSectionVisible,
                                onClick = {
                                    scope.launch { scrollState.animateScrollTo(0) }
                                },
                                testTag = "dashboard_jump_voice"
                            )
                            DashboardJumpPill(
                                icon = Icons.Outlined.PlayCircle,
                                label = stringResource(R.string.dashboard_tab_video),
                                active = isVideoSectionVisible,
                                onClick = {
                                    scope.launch { scrollState.animateScrollTo(videoSectionY) }
                                },
                                testTag = "dashboard_jump_video"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Subtle status/error/offline banner (no conversation transcripts)
                    AnimatedVisibility(
                        visible = !uiState.isOnline || !uiState.errorMessage.isNullOrBlank() || !uiState.statusNotice.isNullOrBlank(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        val bannerText = when {
                            !uiState.errorMessage.isNullOrBlank() -> uiState.errorMessage
                            !uiState.isOnline -> stringResource(R.string.offline_notice)
                            else -> uiState.statusNotice.orEmpty()
                        }
                        val isError = !uiState.errorMessage.isNullOrBlank() || !uiState.isOnline
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isError) RoseError.copy(alpha = 0.16f) else GlassSurfaceHigh
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isError) RoseError.copy(alpha = 0.55f) else GlassBorder,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!uiState.isOnline) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = RoseError,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isError) RoseError else TextPrimary,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!uiState.errorMessage.isNullOrBlank()) {
                                IconButton(
                                    onClick = onClearError,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss error",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Dashboard Center Content: Adaptive (side-by-side on tablets, scrollable showcase on phones)
                if (isExpandedScreen) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            VoiceCoreHero(
                                uiState = uiState,
                                avatarSize = avatarSize
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight()
                                .verticalScroll(scrollState),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedRgbVideoBox(
                                mediaConfig = uiState.settings.dashboardMedia,
                                animationsEnabled = uiState.settings.animationsEnabled,
                                onUploadLogo = onUploadDashboardLogo,
                                onUploadVideo = onUploadDashboardVideo,
                                onClearVideo = onClearDashboardVideo,
                                onRestoreDefaults = onRestoreDashboardMedia
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        VoiceCoreHero(
                            uiState = uiState,
                            avatarSize = avatarSize
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    videoSectionY = coords.positionInParent().y.roundToInt()
                                }
                        ) {
                            AnimatedRgbVideoBox(
                                mediaConfig = uiState.settings.dashboardMedia,
                                animationsEnabled = uiState.settings.animationsEnabled,
                                onUploadLogo = onUploadDashboardLogo,
                                onUploadVideo = onUploadDashboardVideo,
                                onClearVideo = onClearDashboardVideo,
                                onRestoreDefaults = onRestoreDashboardMedia
                            )
                        }
                    }
                }

                // Bottom futuristic glassmorphism control dock: Power | Microphone | Settings
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .clip(RoundedCornerShape(36.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(GlassSurfaceHigh, MidnightViolet.copy(alpha = 0.72f))
                            )
                        )
                        .border(1.dp, GlassBorder, RoundedCornerShape(36.dp))
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val powerColor = if (uiState.isPoweredOn) ElectricBlue else TextMuted
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.isPoweredOn) ElectricBlue.copy(alpha = 0.18f)
                                else Color.White.copy(alpha = 0.06f)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (uiState.isPoweredOn) ElectricBlue.copy(alpha = 0.75f)
                                else GlassBorder.copy(alpha = 0.4f),
                                shape = CircleShape
                            )
                            .clickable(onClick = onPowerToggle)
                            .testTag("power_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = stringResource(R.string.cd_power_button),
                            tint = powerColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    VoiceButton(
                        appState = uiState.appState,
                        isPoweredOn = uiState.isPoweredOn,
                        isMicMuted = uiState.isMicMuted,
                        inputAmplitude = uiState.inputAmplitude,
                        animationsEnabled = uiState.settings.animationsEnabled,
                        onClick = onMicTapped
                    )

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 1.dp,
                                color = GlassBorder.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                            .clickable(onClick = onOpenSettings)
                            .testTag("settings_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings_button),
                            tint = TextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }

    if (uiState.showPermissionRationale) {
        AlertDialog(
            onDismissRequest = onDismissRationale,
            containerColor = DeepCosmicPurple,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.permission_rationale_title),
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(text = stringResource(R.string.permission_rationale_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissRationale()
                        onRequestMicPermission()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                ) {
                    Text(stringResource(R.string.grant_permission_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDismissRationale()
                        onOpenAppSettings()
                    }
                ) {
                    Text(stringResource(R.string.open_app_settings_action), color = ElectricBlue)
                }
            }
        )
    }
}

@Composable
private fun VoiceCoreHero(
    uiState: MunaUiState,
    avatarSize: Dp
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MunaAvatar(
            appState = uiState.appState,
            inputAmplitude = uiState.inputAmplitude,
            outputAmplitude = uiState.outputAmplitude,
            animationsEnabled = uiState.settings.animationsEnabled,
            avatarAssets = uiState.settings.avatarAssets,
            avatarSize = avatarSize
        )

        StatusIndicator(
            appState = uiState.appState,
            activeToolLabel = uiState.activeToolLabel
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(GlassSurface)
                .border(1.dp, GlassBorder.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            AudioWaveform(
                appState = uiState.appState,
                inputAmplitude = uiState.inputAmplitude,
                outputAmplitude = uiState.outputAmplitude,
                animationsEnabled = uiState.settings.animationsEnabled
            )
        }
    }
}

@Composable
private fun DashboardJumpPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(
                if (active) {
                    Brush.linearGradient(
                        listOf(NeonPurple.copy(alpha = 0.36f), ElectricBlue.copy(alpha = 0.24f))
                    )
                } else {
                    Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) ElectricBlue.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) ElectricBlue else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) TextPrimary else TextSecondary
        )
    }
}
