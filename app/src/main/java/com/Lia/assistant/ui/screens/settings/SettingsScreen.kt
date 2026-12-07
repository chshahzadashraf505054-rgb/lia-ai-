package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.ThemeMode
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaOptionPickerDialog
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.navigation.AccessibilitySettingsRows
import com.Lia.assistant.ui.navigation.FlavorRoutes
import com.Lia.assistant.ui.navigation.NovaRoutes
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun SettingsScreen(
    appState: NovaAppState,
    onNavigate: (String) -> Unit
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val bottomInset = LocalBottomBarInset.current

    var hasApiKey by remember { mutableStateOf(ApiKeyStore.hasKey(ctx)) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf(ApiKeyStore.getKey(ctx)) }

    var showNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(appState.assistantName) }

    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }

    val voices = remember { listOf("Aoede", "Kore", "Charon", "Fenrir", "Puck") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = NovaSpacing.lg)
            .padding(bottom = bottomInset + NovaSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        Spacer(modifier = Modifier.height(NovaSpacing.md))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary
        )

        // Profile Card on top with avatar over soft glow
        NovaGlassCard(
            modifier = Modifier.fillMaxWidth(),
            elevation = 6.dp,
            onClick = { onNavigate(NovaRoutes.PROFILE) }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "Profile avatar",
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appState.userName.ifBlank { "Your Profile" },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Companion: ${appState.assistantName} • ${appState.personality.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Card 1: Gemini API & Identity (depth 8 dp)
        NovaSectionHeader("Assistant & Key")
        NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevation = 8.dp) {
            NovaSettingsRow(
                icon = Icons.Rounded.Key,
                title = "Gemini API Key",
                subtitle = if (hasApiKey) "Saved locally on device" else "Required for voice, chat & Forge",
                value = if (hasApiKey) "Configured" else "Add Key",
                onClick = {
                    apiKeyInput = ApiKeyStore.getKey(ctx)
                    showApiKeyDialog = true
                },
                modifier = Modifier.testTag("settings_api_key_row")
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Edit,
                title = "Assistant Name",
                subtitle = "Rename your companion anytime",
                value = appState.assistantName,
                onClick = {
                    nameInput = appState.assistantName
                    showNameDialog = true
                },
                modifier = Modifier.testTag("settings_assistant_name_row")
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Mood,
                title = "Personality",
                subtitle = appState.personality.description,
                value = appState.personality.displayName,
                onClick = { onNavigate(NovaRoutes.PERSONALITY) },
                modifier = Modifier.testTag("settings_personality_row")
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Language,
                title = "Language",
                subtitle = appState.language.description,
                value = appState.language.displayName,
                onClick = { showLanguagePicker = true },
                modifier = Modifier.testTag("settings_language_row")
            )
        }

        // Card 2: Voice & Orb (depth 10 dp)
        NovaSectionHeader("Voice & Presence")
        NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevation = 10.dp) {
            NovaSettingsRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Voice Profile",
                subtitle = "Gemini Live prebuilt voice",
                value = appState.voiceName,
                onClick = { showVoicePicker = true }
            )
            NovaSettingsRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Orb Style",
                subtitle = appState.orbStyle.description,
                value = appState.orbStyle.displayName,
                onClick = { onNavigate(NovaRoutes.ORB_STYLE) },
                modifier = Modifier.testTag("settings_orb_style_row")
            )

            Column(modifier = Modifier.padding(horizontal = NovaSpacing.md, vertical = NovaSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text("Chat Speech Speed", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    }
                    Text("${"%.1f".format(appState.speechSpeed)}x", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                }
                Slider(
                    value = appState.speechSpeed,
                    onValueChange = { appState.applySpeechSpeed(it) },
                    valueRange = 0.6f..1.6f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text("Voice Volume", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                    }
                    Text("${(appState.voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                }
                Slider(
                    value = appState.voiceVolume,
                    onValueChange = {
                        appState.applyVoiceVolume(it)
                        com.Lia.assistant.voice.VoiceSessionManager.setVolume(it)
                    },
                    valueRange = 0.1f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
            }
        }

        // Card 3: Appearance & Accessibility (depth 12 dp)
        NovaSectionHeader("Display & Controls")
        NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevation = 12.dp) {
            NovaSettingsRow(
                icon = Icons.Rounded.Contrast,
                title = "Theme Mode",
                subtitle = "Dark night indigo, crisp light, or system",
                value = appState.themeMode.displayName,
                onClick = { showThemePicker = true },
                modifier = Modifier.testTag("settings_theme_row")
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Accessibility,
                title = "Reduced Motion",
                subtitle = "Freeze ambient shader spin and card tilt",
                checked = appState.reducedMotion,
                onCheckedChange = { appState.applyReducedMotion(it) },
                modifier = Modifier.testTag("settings_reduced_motion_row")
            )
            AccessibilitySettingsRows(
                onOpenDisclosure = { onNavigate(FlavorRoutes.ACCESSIBILITY_DISCLOSURE) }
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Bolt,
                title = "Quick Actions",
                subtitle = "One-tap triggers for voice, calls, and Forge",
                onClick = { onNavigate(NovaRoutes.QUICK_ACTIONS) }
            )
        }

        // Card 4: Permissions, Privacy, About & Debugger (depth 14 dp)
        NovaSectionHeader("System & Diagnostics")
        NovaGlassCard(modifier = Modifier.fillMaxWidth(), elevation = 14.dp) {
            NovaSettingsRow(
                icon = Icons.Rounded.Security,
                title = "Permissions",
                subtitle = "Microphone, Contacts, Phone & Notifications",
                onClick = { onNavigate(NovaRoutes.PERMISSIONS) },
                modifier = Modifier.testTag("settings_permissions_row")
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Lock,
                title = "Privacy",
                subtitle = "Local storage & zero telemetry policy",
                onClick = { onNavigate(NovaRoutes.PRIVACY) }
            )
            NovaSettingsRow(
                icon = Icons.Rounded.Info,
                title = "About ${appState.assistantName}",
                subtitle = "Edition, design system & font licenses",
                onClick = { onNavigate(NovaRoutes.ABOUT) }
            )
            NovaSettingsRow(
                icon = Icons.Rounded.BugReport,
                title = "Voice Pipeline Debugger",
                subtitle = "Live state, VAD, language & latency",
                onClick = { onNavigate(NovaRoutes.DEBUG) },
                modifier = Modifier.testTag("settings_debug_row")
            )
        }
    }

    if (showApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            containerColor = colors.surface,
            title = {
                Text("Gemini API Key", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Stored privately on this device. Never uploaded or logged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    NovaTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        placeholder = "Paste AIza... key",
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_dialog_input")
                    )
                }
            },
            confirmButton = {
                NovaButton(
                    text = "Save Key",
                    onClick = {
                        ApiKeyStore.saveKey(ctx, apiKeyInput)
                        hasApiKey = ApiKeyStore.hasKey(ctx)
                        showApiKeyDialog = false
                    },
                    modifier = Modifier.testTag("save_api_key_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = colors.surface,
            title = {
                Text("Rename Assistant", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            },
            text = {
                NovaTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = "Assistant name (e.g. Lia)",
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                NovaButton(
                    text = "Save",
                    onClick = {
                        appState.applyAssistantName(nameInput)
                        showNameDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showLanguagePicker) {
        NovaOptionPickerDialog(
            title = "Language Preference",
            options = LanguagePreference.entries,
            selected = appState.language,
            labelOf = { it.displayName },
            subtitleOf = { it.description },
            onSelect = { appState.applyLanguage(it) },
            onDismiss = { showLanguagePicker = false }
        )
    }

    if (showThemePicker) {
        NovaOptionPickerDialog(
            title = "Theme Mode",
            options = ThemeMode.entries,
            selected = appState.themeMode,
            labelOf = { it.displayName },
            onSelect = { appState.applyThemeMode(it) },
            onDismiss = { showThemePicker = false }
        )
    }

    if (showVoicePicker) {
        NovaOptionPickerDialog(
            title = "Voice Profile",
            options = voices,
            selected = appState.voiceName,
            labelOf = { it },
            onSelect = { appState.applyVoiceName(it) },
            onDismiss = { showVoicePicker = false }
        )
    }
}
