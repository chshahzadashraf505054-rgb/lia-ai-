package com.Lia.assistant.ui.screens.forge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeStage
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaShapes
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.NovaVoiceTypography
import com.Lia.assistant.ui.theme.depthSurface

@Composable
fun ForgeHud(
    state: ForgeUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(state.stage) {
        if (state.phase == ForgePhase.BUILDING) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(NovaSpacing.lg)
    ) {
        // Top Prompt Chip
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .depthSurface(shape = NovaShapes.Pill, elevation = 10.dp)
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm)
        ) {
            Text(
                text = state.prompt.ifBlank { "Website Forge" },
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bottom Quiet Status Card
        NovaGlassCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
            elevation = 14.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (reducedMotion) {
                        Text(
                            text = if (state.phase == ForgePhase.FAILED) "Build Failed" else state.stage.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (state.phase == ForgePhase.FAILED) colors.error else colors.accent
                        )
                    } else {
                        AnimatedContent(
                            targetState = if (state.phase == ForgePhase.FAILED) "Build Failed" else state.stage.label,
                            transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
                            label = "forgeStageLabel"
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (state.phase == ForgePhase.FAILED) colors.error else colors.accent
                            )
                        }
                    }
                    state.error?.let { err ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                }

                Text(
                    text = "${(state.progress * 100).toInt().coerceIn(0, 100)}%",
                    style = NovaVoiceTypography.heroPercent,
                    color = colors.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(NovaSpacing.md))

            // Six-segment stage track
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeStage.entries.forEach { st ->
                    val active = st.index <= state.stage.index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    state.phase == ForgePhase.FAILED && st.index == state.stage.index -> colors.error
                                    active -> colors.accent
                                    else -> colors.surfaceBorder
                                }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(NovaSpacing.md))

            // Four stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatPill("Size", "${"%.1f".format(state.metrics.chars / 1024f)} KB")
                StatPill("Sections", state.metrics.sections.toString())
                StatPill("Speed", "${state.metrics.tokensPerSec.toInt()} tok/s")
                StatPill("Time", "${state.metrics.elapsedSec}s")
            }

            Spacer(modifier = Modifier.height(NovaSpacing.md))

            if (state.phase == ForgePhase.FAILED || state.phase == ForgePhase.CANCELLED) {
                Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaButton(
                        text = "Back",
                        style = NovaButtonStyle.SECONDARY,
                        onClick = onBack,
                        modifier = Modifier.weight(1f)
                    )
                    NovaButton(
                        text = "Retry",
                        style = NovaButtonStyle.PRIMARY,
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("forge_retry_button")
                    )
                }
            } else {
                NovaButton(
                    text = "Cancel Build",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forge_cancel_button")
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    val colors = LocalNovaColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
    }
}
