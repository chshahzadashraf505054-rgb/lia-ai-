package com.Lia.assistant.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.license.AccessKeyBanner
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.fx.rememberDeviceTilt
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.NovaVoiceTypography
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.voice.VoiceSessionManager
import java.util.Calendar
import kotlin.math.abs

private data class TrySayingPrompt(
    val title: String,
    val phrase: String,
    val isForge: Boolean = false
)

@Composable
fun HomeScreen(
    appState: NovaAppState,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenQuickActions: () -> Unit,
    onRunForgePrompt: (String) -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomInset = LocalBottomBarInset.current
    val orbState by VoiceSessionManager.state.collectAsState()
    val amplitude by VoiceSessionManager.amplitude.collectAsState()
    val tilt by rememberDeviceTilt()

    val greeting = remember(appState.userName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val part = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        val suffix = appState.userName.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""
        "$part$suffix"
    }

    val prompts = remember(appState.assistantName) {
        listOf(
            TrySayingPrompt("Website Forge", "${appState.assistantName}, ek cafe ki website banao", isForge = true),
            TrySayingPrompt("Open Apps", "YouTube kholo"),
            TrySayingPrompt("Voice Call", "Mummy ko call karo"),
            TrySayingPrompt("Quick Chat", "Aaj ka weather kaisa lag raha hai?")
        )
    }

    val rowState = rememberLazyListState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val heroOrbSize = (maxWidth * 0.55f).coerceIn(170.dp, 260.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = bottomInset + NovaSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Layer 4 Header: floating glass logo & profile circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .depthSurface(shape = CircleShape, elevation = 6.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = appState.assistantName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onOpenQuickActions,
                        modifier = Modifier
                            .size(48.dp)
                            .depthSurface(shape = CircleShape, elevation = 6.dp)
                            .testTag("home_quick_actions_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Quick Actions",
                            tint = colors.accent
                        )
                    }
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier
                            .size(48.dp)
                            .depthSurface(shape = CircleShape, elevation = 6.dp)
                            .testTag("home_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Profile",
                            tint = colors.textPrimary
                        )
                    }
                }
            }

            AccessKeyBanner(onOpenProfile = onOpenProfile)

            Spacer(modifier = Modifier.height(NovaSpacing.lg))

            // Time-based serif greeting
            Text(
                text = greeting,
                style = MaterialTheme.typography.displayMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = NovaSpacing.lg)
                    .graphicsLayer {
                        if (!reducedMotion) {
                            translationX = tilt.x * 4f
                            translationY = tilt.y * 4f
                        }
                    }
            )

            Spacer(modifier = Modifier.height(NovaSpacing.md))

            // Layer 3: Hero 3D Orb (~55% width)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenVoice)
                    .testTag("home_hero_orb"),
                contentAlignment = Alignment.Center
            ) {
                LiaOrb3D(
                    state = orbState,
                    size = heroOrbSize,
                    amplitude = amplitude,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName
                )
            }

            Text(
                text = "Tap me to talk",
                style = NovaVoiceTypography.captionItalic,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(NovaSpacing.xl))

            // Layer 4: Talk & Type pill buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.xl),
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md)
            ) {
                NovaButton(
                    text = "Talk",
                    icon = Icons.Rounded.Mic,
                    style = NovaButtonStyle.PRIMARY,
                    onClick = onOpenVoice,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_talk_button")
                )
                NovaButton(
                    text = "Type",
                    icon = Icons.Rounded.ChatBubbleOutline,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = onOpenChat,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_type_button")
                )
            }

            Spacer(modifier = Modifier.height(NovaSpacing.xl))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Try saying",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                NovaButton(
                    text = "Quick Actions",
                    style = NovaButtonStyle.TEXT,
                    onClick = onOpenQuickActions
                )
            }

            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md)
            ) {
                itemsIndexed(prompts) { index, item ->
                    val offsetFromFirst = (index - rowState.firstVisibleItemIndex).toFloat()
                    val rotY = if (reducedMotion) 0f else (offsetFromFirst * -3f).coerceIn(-6f, 6f)
                    NovaGlassCard(
                        modifier = Modifier
                            .width(210.dp)
                            .graphicsLayer {
                                rotationY = rotY
                                cameraDistance = 12f * density
                                alpha = (1f - abs(rotY) * 0.02f).coerceIn(0.85f, 1f)
                            },
                        onClick = {
                            if (item.isForge) {
                                onRunForgePrompt(item.phrase)
                            } else {
                                onOpenVoice()
                            }
                        }
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "\"${item.phrase}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
