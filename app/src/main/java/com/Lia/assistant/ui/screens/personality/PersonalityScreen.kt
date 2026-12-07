package com.Lia.assistant.ui.screens.personality

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.Personality
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun PersonalityScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        NovaTopBar(title = "Personality", onBack = onBack)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.lagoon)
            )
            Text(
                text = "Changes take effect immediately",
                style = MaterialTheme.typography.labelLarge,
                color = colors.lagoon
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(NovaSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            items(Personality.entries, key = { it.name }) { item ->
                val selected = item == appState.personality
                val scale by animateFloatAsState(
                    targetValue = if (selected && !reducedMotion) 1.04f else 1f,
                    animationSpec = spring(stiffness = 450f),
                    label = "personalityScale"
                )
                val cardAlpha = if (selected) 1f else 0.78f

                NovaGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = cardAlpha
                        }
                        .testTag("personality_card_${item.name.lowercase()}"),
                    elevation = if (selected) 16.dp else 4.dp,
                    borderColor = if (selected) colors.accent else colors.surfaceBorder,
                    onClick = { appState.applyPersonality(item) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) colors.accent.copy(alpha = 0.24f)
                                else colors.surfaceRaised
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = personalityIcon(item),
                            contentDescription = item.displayName,
                            tint = if (selected) colors.accent else colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(NovaSpacing.sm))
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) colors.accent else colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun personalityIcon(p: Personality): ImageVector {
    return when (p) {
        Personality.NORMAL -> Icons.Rounded.AutoAwesome
        Personality.FRIENDLY -> Icons.Rounded.SentimentSatisfiedAlt
        Personality.PROFESSIONAL -> Icons.Rounded.WorkOutline
        Personality.FUNNY -> Icons.Rounded.TheaterComedy
        Personality.COMPANION -> Icons.Rounded.FavoriteBorder
        Personality.GF_MODE -> Icons.Rounded.Spa
        Personality.TEACHER -> Icons.Rounded.School
        Personality.DEVELOPER -> Icons.Rounded.Code
        Personality.HUNGRY -> Icons.Rounded.Restaurant
        Personality.NAUTANKI -> Icons.Rounded.Celebration
    }
}
