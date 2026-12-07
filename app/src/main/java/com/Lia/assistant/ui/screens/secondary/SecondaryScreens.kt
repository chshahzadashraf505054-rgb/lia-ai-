package com.Lia.assistant.ui.screens.secondary

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.Lia.assistant.BuildConfig
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.license.AccessKeySection
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.EchoGuard
import com.Lia.assistant.voice.VoiceLatencyTracker
import com.Lia.assistant.voice.VoiceSessionManager

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val permissions = remember(refreshTick) {
        buildList {
            add(Triple("Microphone", Manifest.permission.RECORD_AUDIO, "Required for real-time voice conversations"))
            add(Triple("Contacts", Manifest.permission.READ_CONTACTS, "Resolve contact names when calling or messaging"))
            add(Triple("Phone Calls", Manifest.permission.CALL_PHONE, "Start calls directly (otherwise opens dialer)"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Triple("Notifications", Manifest.permission.POST_NOTIFICATIONS, "Show active voice session & Forge alerts"))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = NovaSpacing.xl)
    ) {
        NovaTopBar(title = "Permissions", onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = NovaSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            permissions.forEach { (label, perm, desc) ->
                val granted = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED
                NovaGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!granted) permLauncher.launch(perm)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (granted) colors.lagoon else colors.error)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Text(
                            text = if (granted) "Granted" else "Tap to Grant",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (granted) colors.lagoon else colors.accent
                        )
                    }
                }
            }

            NovaButton(
                text = "Open App Settings",
                style = NovaButtonStyle.SECONDARY,
                onClick = { openAppSettings(ctx) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("permissions_open_settings_button")
            )
        }
    }
}

private fun openAppSettings(ctx: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", ctx.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(intent)
}

@Composable
fun ProfileScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    var userNameInput by remember(appState.userName) { mutableStateOf(appState.userName) }
    var assistantNameInput by remember(appState.assistantName) { mutableStateOf(appState.assistantName) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = NovaSpacing.xl)
    ) {
        NovaTopBar(title = "Profile", onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = NovaSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.lg)
        ) {
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Your Name", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    NovaTextField(
                        value = userNameInput,
                        onValueChange = { userNameInput = it },
                        placeholder = "How should ${appState.assistantName} address you?",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Companion Name", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    NovaTextField(
                        value = assistantNameInput,
                        onValueChange = { assistantNameInput = it },
                        placeholder = AssistantBrand.NAME,
                        modifier = Modifier.fillMaxWidth()
                    )
                    NovaButton(
                        text = "Save Profile",
                        onClick = {
                            appState.applyUserName(userNameInput)
                            appState.applyAssistantName(assistantNameInput)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            AccessKeySection()
        }
    }
}

@Composable
fun PrivacyScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = NovaSpacing.xl)
    ) {
        NovaTopBar(title = "Privacy", onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = NovaSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("On-Device Key & Preferences", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        "Your Gemini API key, personality preferences, and chat history stay stored privately on your phone. Prompts, audio, and generated HTML are never logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local Conversation History", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        "${appState.conversations.size} saved conversations on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    NovaButton(
                        text = "Clear Saved History",
                        style = NovaButtonStyle.SECONDARY,
                        onClick = { appState.clearAllConversations() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = NovaSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NovaTopBar(title = "About", onBack = onBack)
        Spacer(modifier = Modifier.height(NovaSpacing.lg))

        LiaOrb3D(
            state = NovaOrbState.IDLE,
            size = 120.dp,
            amplitude = 0.1f,
            style = appState.orbStyle,
            assistantName = appState.assistantName
        )

        Spacer(modifier = Modifier.height(NovaSpacing.md))
        Text(
            text = AssistantBrand.FULL_NAME,
            style = MaterialTheme.typography.displaySmall,
            color = colors.textPrimary
        )
        Text(
            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(NovaSpacing.xl))

        Column(
            modifier = Modifier.padding(horizontal = NovaSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Design & Craft", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        "Designed around 'a pearl of light in the night' — deep indigo skies, warm marigold accents, and GPU-shaded 3D presence.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Open-Source Licenses", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        "Typography: Instrument Serif & Manrope (SIL Open Font License 1.1, bundled in assets/licenses). 3D Engine: Three.js r160 (MIT).",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun DebugScreen(onBack: () -> Unit) {
    val colors = LocalNovaColors.current
    val state by VoiceSessionManager.state.collectAsState()
    val personality by VoiceSessionManager.currentPersonality.collectAsState()
    val configuredLang by VoiceSessionManager.currentLanguage.collectAsState()
    val detectedLang by VoiceSessionManager.detectedLanguage.collectAsState()
    val vadActive by VoiceSessionManager.vadActive.collectAsState()
    val muted by VoiceSessionManager.muted.collectAsState()
    val latency by VoiceLatencyTracker.latestTurn.collectAsState()
    val reconnects by VoiceLatencyTracker.reconnectCount.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = NovaSpacing.xl)
    ) {
        NovaTopBar(title = "Voice Pipeline Debugger", onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = NovaSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebugRow("Connection State", state.label)
                    DebugRow("Personality", personality.displayName)
                    DebugRow("Configured Language", configuredLang.displayName)
                    DebugRow("Detected Language", detectedLang.name)
                    DebugRow("VAD Active", if (vadActive) "Yes" else "No")
                    DebugRow("User Muted", if (muted) "Muted" else "Live")
                    DebugRow("EchoGuard Mic Mute", if (EchoGuard.isMicMuted()) "Guarded" else "Open")
                    DebugRow("Reconnect Count", reconnects.toString())
                }
            }
            NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Per-Turn Latency", style = MaterialTheme.typography.titleMedium, color = colors.accent)
                    DebugRow("Speech -> First Byte", latency.speechToFirstByteMs?.let { "${it} ms" } ?: "—")
                    DebugRow("Speech -> Turn Complete", latency.speechToTurnCompleteMs?.let { "${it} ms" } ?: "—")
                    DebugRow("Response Span", latency.responseSpanMs?.let { "${it} ms" } ?: "—")
                }
            }
        }
    }
}

@Composable
private fun DebugRow(label: String, value: String) {
    val colors = LocalNovaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
    }
}
