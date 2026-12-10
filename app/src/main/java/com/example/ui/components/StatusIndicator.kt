package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppState
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmMagenta

@Composable
fun StatusIndicator(
    appState: AppState,
    activeToolLabel: String?,
    modifier: Modifier = Modifier
) {
    val label = when (appState) {
        AppState.IDLE -> stringResource(R.string.status_idle)
        AppState.CONNECTING -> stringResource(R.string.status_connecting)
        AppState.LISTENING -> stringResource(R.string.status_listening)
        AppState.THINKING -> stringResource(R.string.status_thinking)
        AppState.SPEAKING -> stringResource(R.string.status_speaking)
        AppState.HAPPY -> stringResource(R.string.status_happy)
        AppState.DISCONNECTED -> stringResource(R.string.status_disconnected)
    }

    val dotColor by animateColorAsState(
        targetValue = when (appState) {
            AppState.IDLE -> EmeraldGlow
            AppState.CONNECTING -> AmberGlow
            AppState.LISTENING -> ElectricBlue
            AppState.THINKING -> NeonPurple
            AppState.SPEAKING -> ElectricBlue
            AppState.HAPPY -> WarmMagenta
            AppState.DISCONNECTED -> TextMuted
        },
        label = "status_dot_color"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(GlassSurface)
                .border(1.dp, GlassBorder, RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 9.dp)
                .testTag("status_indicator_pill"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }

        AnimatedVisibility(
            visible = !activeToolLabel.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Text(
                text = activeToolLabel.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(GlassSurface.copy(alpha = 0.75f))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
                    .testTag("active_tool_badge")
            )
        }
    }
}
