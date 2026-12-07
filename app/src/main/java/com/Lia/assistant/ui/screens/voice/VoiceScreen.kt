package com.Lia.assistant.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaVoiceVisualizer
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaShapes
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.NovaVoiceTypography
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager

@Composable
fun VoiceScreen(
    appState: NovaAppState,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current

    val orbState by VoiceSessionManager.state.collectAsState()
    val amplitude by VoiceSessionManager.amplitude.collectAsState()
    val muted by VoiceSessionManager.muted.collectAsState()
    val statusText by VoiceSessionManager.statusText.collectAsState()
    val lastError by VoiceSessionManager.lastError.collectAsState()
    val isActive by VoiceSessionManager.isActive.collectAsState()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasKey by remember { mutableStateOf(ApiKeyStore.hasKey(ctx)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasMicPermission = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMicPermission && ApiKeyStore.hasKey(ctx)) {
            VoiceForegroundService.start(ctx)
        }
    }

    LaunchedEffect(Unit) {
        hasKey = ApiKeyStore.hasKey(ctx)
        hasMicPermission = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (hasMicPermission && hasKey) {
            if (!isActive) {
                VoiceForegroundService.start(ctx)
            }
        } else if (!hasMicPermission) {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    // IMPORTANT: Do NOT stop VoiceForegroundService on dispose so session continues in background!

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val orbSize = (maxWidth * 0.70f).coerceIn(220.dp, 280.dp)
        val displayState = when {
            !hasKey || !hasMicPermission -> NovaOrbState.ERROR
            else -> orbState
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = NovaSpacing.xl, vertical = NovaSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = appState.personality.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.lg)
            ) {
                Box(
                    modifier = Modifier.size(orbSize + 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    NovaVoiceVisualizer(
                        amplitude = amplitude,
                        isSpeaking = displayState == NovaOrbState.SPEAKING,
                        barCount = 48,
                        modifier = Modifier.size(orbSize + 40.dp)
                    )
                    LiaOrb3D(
                        state = displayState,
                        size = orbSize,
                        amplitude = amplitude,
                        style = appState.orbStyle,
                        assistantName = appState.assistantName
                    )
                }

                val caption = when {
                    !hasKey -> "Gemini API key is required for voice."
                    !hasMicPermission -> "Microphone permission is needed to talk."
                    lastError != null && displayState == NovaOrbState.ERROR -> lastError ?: "Connection issue"
                    else -> statusText
                }
                Text(
                    text = caption,
                    style = NovaVoiceTypography.captionItalic,
                    color = if (displayState == NovaOrbState.ERROR) colors.error else colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (!hasKey) {
                    NovaButton(
                        text = "Add API Key in Settings",
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("voice_open_settings_button")
                    )
                } else if (!hasMicPermission) {
                    NovaButton(
                        text = "Grant Microphone Access",
                        onClick = {
                            val perms = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            permissionLauncher.launch(perms)
                        },
                        modifier = Modifier.testTag("voice_grant_mic_button")
                    )
                }
            }

            // Frosted bottom control row: Mute, Stop (large, red-tinted), Close
            Row(
                modifier = Modifier
                    .depthSurface(shape = NovaShapes.Pill, elevation = 12.dp)
                    .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xl),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { VoiceSessionManager.toggleMute() },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (muted) colors.accent.copy(alpha = 0.22f) else colors.surfaceRaised)
                        .testTag("voice_mute_button")
                ) {
                    Icon(
                        imageVector = if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (muted) "Unmute microphone" else "Mute microphone",
                        tint = if (muted) colors.accent else colors.textPrimary
                    )
                }

                IconButton(
                    onClick = {
                        VoiceForegroundService.stop(ctx)
                        onClose()
                    },
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.error.copy(alpha = 0.24f))
                        .testTag("voice_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop voice session",
                        tint = colors.error,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceRaised)
                        .testTag("voice_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Minimize voice mode",
                        tint = colors.textPrimary
                    )
                }
            }
        }
    }
}
