package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil.compose.AsyncImage
import com.example.R
import com.example.model.DashboardMediaConfig
import com.example.ui.theme.DeepCosmicPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceHigh
import com.example.ui.theme.MidnightViolet
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlinx.coroutines.delay

private val RainbowColors = listOf(
    Color(0xFFFF1E56), // Neon Red
    Color(0xFFFF8A00), // Solar Orange
    Color(0xFFFFE600), // Luminous Yellow
    Color(0xFF00F59B), // Cyber Green
    Color(0xFF00E5FF), // Electric Cyan
    Color(0xFF3B82F6), // Hyper Blue
    Color(0xFFB829FF), // Neon Violet
    Color(0xFFFF1E56)  // Seamless loop back to Red
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimatedRgbVideoBox(
    mediaConfig: DashboardMediaConfig,
    animationsEnabled: Boolean,
    onUploadLogo: (Uri) -> Unit,
    onUploadVideo: (Uri) -> Unit,
    onClearVideo: () -> Unit,
    onRestoreDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Hoisted infinite RGB rainbow animation: never resets or stops when video or logo changes.
    val infiniteTransition = rememberInfiniteTransition(label = "rgb_rainbow_border")
    val animatedAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rgb_rotation"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rgb_glow_pulse"
    )

    val borderRotation = if (animationsEnabled) animatedAngle else 28f
    val borderGlowAlpha = if (animationsEnabled) glowPulse else 0.72f

    // Photo & Video Pickers (zero-permission Android Photo Picker)
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadLogo(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadVideo(uri)
    }

    // Active video URI (pre-bundled attachment by default, or user-uploaded video, or null when cleared)
    val activeVideoUri = remember(mediaConfig.customVideoUri, mediaConfig.isVideoCleared, context.packageName) {
        when {
            mediaConfig.isVideoCleared -> null
            !mediaConfig.customVideoUri.isNullOrBlank() -> Uri.parse(mediaConfig.customVideoUri)
            else -> Uri.parse("android.resource://${context.packageName}/${R.raw.muna_showcase_video}")
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var volume by rememberSaveable { mutableFloatStateOf(1f) }
    var isMuted by rememberSaveable { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(activeVideoUri) {
        if (activeVideoUri != null) {
            exoPlayer.setMediaItem(MediaItem.fromUri(activeVideoUri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            positionMs = 0L
        } else {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            isPlaying = false
            durationMs = 0L
            positionMs = 0L
        }
    }

    LaunchedEffect(volume, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else volume
    }

    LaunchedEffect(activeVideoUri, isPlaying) {
        while (activeVideoUri != null) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            delay(250L)
        }
    }

    // Outer 3D RGB Animated Frame Container
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .drawBehind {
                val outerCorner = CornerRadius(30.dp.toPx(), 30.dp.toPx())
                val center = Offset(size.width / 2f, size.height / 2f)
                val rainbowBrush = Brush.sweepGradient(colors = RainbowColors, center = center)

                // Soft 3D neon rainbow bloom behind the showcase box
                rotate(degrees = borderRotation, pivot = center) {
                    drawRoundRect(
                        brush = rainbowBrush,
                        topLeft = Offset(-6.dp.toPx(), -6.dp.toPx()),
                        size = Size(size.width + 12.dp.toPx(), size.height + 12.dp.toPx()),
                        cornerRadius = outerCorner,
                        alpha = 0.24f * borderGlowAlpha
                    )
                    drawRoundRect(
                        brush = rainbowBrush,
                        topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                        cornerRadius = outerCorner,
                        style = Stroke(width = 8.dp.toPx()),
                        alpha = 0.42f * borderGlowAlpha
                    )
                }
            }
            .shadow(
                elevation = 20.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = ElectricBlue.copy(alpha = 0.45f),
                spotColor = NeonPurple.copy(alpha = 0.55f)
            )
            .clip(RoundedCornerShape(28.dp))
            .drawBehind {
                val center = Offset(size.width / 2f, size.height / 2f)
                val rainbowBrush = Brush.sweepGradient(colors = RainbowColors, center = center)
                rotate(degrees = borderRotation, pivot = center) {
                    drawRect(brush = rainbowBrush)
                }
            }
            .padding(3.5.dp) // Crisp 3.5dp animated 7-color RGB border thickness
            .testTag("animated_rgb_video_box")
    ) {
        // Inner Glassmorphism 3D Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(25.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MidnightViolet.copy(alpha = 0.94f),
                            ObsidianBlack.copy(alpha = 0.97f),
                            DeepCosmicPurple.copy(alpha = 0.95f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            GlassBorder.copy(alpha = 0.35f),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(25.dp)
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Dynamic Brand Logo Section Above Video
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    // Auto-adjusted non-distorting Logo Container (ContentScale.Fit)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 44.dp, max = 58.dp)
                            .widthIn(min = 44.dp, max = 120.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianBlack.copy(alpha = 0.65f))
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(listOf(NeonPurple, ElectricBlue)),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(3.dp)
                            .testTag("showcase_logo_container"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!mediaConfig.customLogoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = mediaConfig.customLogoUri,
                                contentDescription = stringResource(R.string.cd_brand_logo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("showcase_logo_image")
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_uploaded_brand_logo),
                                contentDescription = stringResource(R.string.cd_brand_logo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("showcase_logo_image")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.video_box_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ElectricBlue)
                            )
                            Text(
                                text = stringResource(R.string.video_box_logo_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlue
                            )
                        }
                    }
                }

                // Quick Logo Upload Chip
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElectricBlue.copy(alpha = 0.14f))
                        .border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .clickable {
                            logoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("upload_logo_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Logo",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
            }

            // 2. Responsive Video Player Viewport (clipped strictly inside the RGB box)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .clipToBounds()
                    .background(ObsidianBlack)
                    .border(1.dp, GlassBorder.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                    .testTag("video_player_viewport"),
                contentAlignment = Alignment.Center
            ) {
                if (activeVideoUri != null) {
                    ContentFrame(
                        player = exoPlayer,
                        surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                    )

                    // Subtle center play indicator when paused
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isPlaying,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(ObsidianBlack.copy(alpha = 0.65f))
                                .border(
                                    width = 1.5.dp,
                                    brush = Brush.linearGradient(listOf(NeonPurple, ElectricBlue)),
                                    shape = CircleShape
                                )
                                .clickable { exoPlayer.play() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_video_play_pause),
                                tint = TextPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Top-right fullscreen toggle overlay
                    IconButton(
                        onClick = { isFullscreen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(ObsidianBlack.copy(alpha = 0.58f))
                            .border(1.dp, GlassBorder.copy(alpha = 0.5f), CircleShape)
                            .testTag("video_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.cd_video_fullscreen),
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    // Futuristic Placeholder when no video is selected
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        NeonPurple.copy(alpha = 0.22f),
                                        DeepCosmicPurple.copy(alpha = 0.9f),
                                        ObsidianBlack
                                    )
                                )
                            )
                            .padding(16.dp)
                            .testTag("video_empty_placeholder"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(ElectricBlue.copy(alpha = 0.14f))
                                .border(1.dp, ElectricBlue.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SlowMotionVideo,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.video_box_placeholder_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.video_box_placeholder_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 3. Playback, Progress, Volume & Fullscreen Controls
            if (activeVideoUri != null) {
                VideoControlsPanel(
                    isPlaying = isPlaying,
                    isMuted = isMuted,
                    volume = volume,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isFullscreen = false,
                    onTogglePlayPause = {
                        if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    onToggleMute = { isMuted = !isMuted },
                    onVolumeChange = { newVol ->
                        volume = newVol
                        if (newVol > 0f && isMuted) isMuted = false
                    },
                    onSeekTo = { targetMs ->
                        exoPlayer.seekTo(targetMs)
                        positionMs = targetMs
                    },
                    onToggleFullscreen = { isFullscreen = true }
                )
            }

            // 4. Dynamic Upload / Replace / Clear / Restore Action Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonPurple,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("upload_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.video_box_upload_video),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (activeVideoUri != null) {
                    OutlinedButton(
                        onClick = onClearVideo,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.video_box_clear_video),
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (mediaConfig.customLogoUri != null ||
                    mediaConfig.customVideoUri != null ||
                    mediaConfig.isVideoCleared
                ) {
                    OutlinedButton(
                        onClick = onRestoreDefaults,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("restore_default_media_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.video_box_restore_default),
                            color = ElectricBlue,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }

    // Seamless Fullscreen Video Dialog
    if (isFullscreen && activeVideoUri != null) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(40.dp)
                                    .widthIn(min = 40.dp, max = 100.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, ElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!mediaConfig.customLogoUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = mediaConfig.customLogoUri,
                                        contentDescription = stringResource(R.string.cd_brand_logo),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_uploaded_brand_logo),
                                        contentDescription = stringResource(R.string.cd_brand_logo),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.video_box_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        IconButton(
                            onClick = { isFullscreen = false },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(GlassSurfaceHigh)
                                .border(1.dp, GlassBorder, CircleShape)
                                .testTag("video_exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = stringResource(R.string.cd_video_exit_fullscreen),
                                tint = TextPrimary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clipToBounds()
                            .border(
                                width = 2.dp,
                                brush = Brush.sweepGradient(colors = RainbowColors),
                                shape = RoundedCornerShape(20.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ContentFrame(
                            player = exoPlayer,
                            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    VideoControlsPanel(
                        isPlaying = isPlaying,
                        isMuted = isMuted,
                        volume = volume,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isFullscreen = true,
                        onTogglePlayPause = {
                            if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        onToggleMute = { isMuted = !isMuted },
                        onVolumeChange = { newVol ->
                            volume = newVol
                            if (newVol > 0f && isMuted) isMuted = false
                        },
                        onSeekTo = { targetMs ->
                            exoPlayer.seekTo(targetMs)
                            positionMs = targetMs
                        },
                        onToggleFullscreen = { isFullscreen = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoControlsPanel(
    isPlaying: Boolean,
    isMuted: Boolean,
    volume: Float,
    positionMs: Long,
    durationMs: Long,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFullscreen: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GlassSurface)
            .border(1.dp, GlassBorder.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Timeline seek bar + elapsed/total time
        val safeDuration = durationMs.coerceAtLeast(1L)
        val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatTimeMs(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Slider(
                value = progress,
                onValueChange = { fraction ->
                    if (durationMs > 0L) {
                        onSeekTo((fraction * durationMs).toLong())
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = ElectricBlue,
                    activeTrackColor = ElectricBlue,
                    inactiveTrackColor = GlassSurfaceHigh
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("video_seek_slider")
            )
            Text(
                text = formatTimeMs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }

        // Play/Pause + Volume Slider + Fullscreen controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(NeonPurple.copy(alpha = 0.24f))
                        .border(1.dp, NeonPurple.copy(alpha = 0.7f), CircleShape)
                        .testTag("video_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_video_play_pause),
                        tint = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("video_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMuted || volume == 0f) {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = stringResource(R.string.cd_video_mute_unmute),
                        tint = if (isMuted || volume == 0f) TextMuted else ElectricBlue
                    )
                }

                Slider(
                    value = if (isMuted) 0f else volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = NeonPurple,
                        activeTrackColor = NeonPurple,
                        inactiveTrackColor = GlassSurfaceHigh
                    ),
                    modifier = Modifier
                        .widthIn(min = 72.dp, max = 140.dp)
                        .testTag("video_volume_slider")
                )
            }

            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("video_controls_fullscreen_button")
            ) {
                Icon(
                    imageVector = if (isFullscreen) {
                        Icons.Rounded.FullscreenExit
                    } else {
                        Icons.Rounded.Fullscreen
                    },
                    contentDescription = stringResource(
                        if (isFullscreen) R.string.cd_video_exit_fullscreen else R.string.cd_video_fullscreen
                    ),
                    tint = TextPrimary
                )
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
