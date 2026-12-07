package com.Lia.assistant.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaShapes
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.voice.VoiceSessionManager

object NovaRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CHAT = "chat"
    const val CHAT_WITH_ID = "chat?convId={convId}"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val VOICE = "voice"
    const val QUICK_ACTIONS = "quick_actions"
    const val PROFILE = "profile"
    const val PERSONALITY = "personality"
    const val ORB_STYLE = "orb_style"
    const val PRIVACY = "privacy"
    const val PERMISSIONS = "permissions"
    const val ABOUT = "about"
    const val DEBUG = "debug"
    const val FORGE = "forge"

    fun chatRoute(convId: String? = null): String {
        return if (convId.isNullOrBlank()) CHAT else "chat?convId=$convId"
    }

    val BOTTOM_BAR_ROUTES = setOf(HOME, CHAT, CHAT_WITH_ID, HISTORY, SETTINGS)
}

@Composable
fun LiaBottomNavigation(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onOpenVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val haptic = LocalHapticFeedback.current
    val voiceState by VoiceSessionManager.state.collectAsState()
    val voiceActive by VoiceSessionManager.isActive.collectAsState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.md),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .depthSurface(shape = NovaShapes.Pill, elevation = 14.dp)
                .padding(horizontal = NovaSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavPillItem(
                label = "Home",
                selected = currentRoute == NovaRoutes.HOME,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                tag = "nav_home",
                onClick = { onNavigate(NovaRoutes.HOME) }
            )
            NavPillItem(
                label = "Chat",
                selected = currentRoute?.startsWith(NovaRoutes.CHAT) == true,
                selectedIcon = Icons.Rounded.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                tag = "nav_chat",
                onClick = { onNavigate(NovaRoutes.CHAT) }
            )
            Spacer(modifier = Modifier.width(64.dp))
            NavPillItem(
                label = "History",
                selected = currentRoute == NovaRoutes.HISTORY,
                selectedIcon = Icons.Rounded.History,
                unselectedIcon = Icons.Outlined.History,
                tag = "nav_history",
                onClick = { onNavigate(NovaRoutes.HISTORY) }
            )
            NavPillItem(
                label = "Settings",
                selected = currentRoute == NovaRoutes.SETTINGS,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                tag = "nav_settings",
                onClick = { onNavigate(NovaRoutes.SETTINGS) }
            )
        }

        // Raised center Talk Orb docked in the floating bar
        Box(
            modifier = Modifier
                .offset(y = (-14).dp)
                .size(62.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = colors.accentGlow,
                    spotColor = colors.accentGlow
                )
                .clip(CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        colors = if (voiceActive && voiceState == NovaOrbState.LISTENING) {
                            listOf(colors.lagoon, colors.accent)
                        } else {
                            listOf(colors.accent, colors.accentSecondary)
                        }
                    )
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenVoice()
                }
                .testTag("nav_talk_orb"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Talk to Lia",
                tint = colors.onAccent,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun NavPillItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(NovaShapes.Small)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = if (selected) colors.accent else colors.textSecondary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.accent else colors.textSecondary
        )
    }
}
