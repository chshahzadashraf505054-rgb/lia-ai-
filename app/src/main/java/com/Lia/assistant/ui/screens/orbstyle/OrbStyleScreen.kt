package com.Lia.assistant.ui.screens.orbstyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaOrb
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun OrbStyleScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val scope = rememberCoroutineScope()
    val styles = NovaOrbStyle.entries
    val initialIndex = styles.indexOf(appState.orbStyle).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { styles.size })

    var previewState by remember { mutableStateOf(NovaOrbState.IDLE) }

    LaunchedEffect(pagerState.currentPage) {
        val chosen = styles[pagerState.currentPage]
        if (chosen != appState.orbStyle) {
            appState.applyOrbStyle(chosen)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NovaTopBar(title = "Orb Style", onBack = onBack)

        Spacer(modifier = Modifier.height(NovaSpacing.md))

        // Large live preview
        val amp = when (previewState) {
            NovaOrbState.SPEAKING -> 0.55f
            NovaOrbState.LISTENING -> 0.25f
            else -> 0.08f
        }
        LiaOrb3D(
            state = previewState,
            size = 210.dp,
            amplitude = amp,
            style = appState.orbStyle,
            assistantName = appState.assistantName
        )

        Spacer(modifier = Modifier.height(NovaSpacing.md))

        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            listOf(NovaOrbState.IDLE, NovaOrbState.LISTENING, NovaOrbState.SPEAKING).forEach { st ->
                val selected = previewState == st
                FilterChip(
                    selected = selected,
                    onClick = { previewState = st },
                    label = { Text(st.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accent.copy(alpha = 0.22f),
                        selectedLabelColor = colors.accent,
                        labelColor = colors.textSecondary
                    ),
                    modifier = Modifier.testTag("orb_preview_${st.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(NovaSpacing.lg))

        // 7-style coverflow carousel with +-35 deg tilt
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 76.dp),
            pageSpacing = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            val style = styles[page]
            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val absOffset = abs(offset).coerceIn(0f, 1f)
            val rotY = if (reducedMotion) 0f else (offset * 35f).coerceIn(-35f, 35f)
            val scale = 1f - absOffset * 0.14f

            NovaGlassCard(
                modifier = Modifier
                    .width(220.dp)
                    .graphicsLayer {
                        rotationY = rotY
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - absOffset * 0.35f
                        cameraDistance = 12f * density
                    }
                    .testTag("orb_style_card_${style.name.lowercase()}"),
                borderColor = if (pagerState.currentPage == page) colors.accent else colors.surfaceBorder,
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(page) }
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NovaOrb(
                        state = previewState,
                        size = 84.dp,
                        amplitude = amp,
                        style = style,
                        assistantName = appState.assistantName
                    )
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (pagerState.currentPage == page) colors.accent else colors.textPrimary
                    )
                    Text(
                        text = style.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(NovaSpacing.lg))
    }
}
