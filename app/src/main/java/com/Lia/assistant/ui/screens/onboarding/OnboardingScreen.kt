package com.Lia.assistant.ui.screens.onboarding

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.NovaVoiceTypography
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val badge: String,
    val orbState: NovaOrbState
)

@Composable
fun OnboardingScreen(
    appState: NovaAppState,
    onFinish: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val scope = rememberCoroutineScope()

    val pages = listOf(
        OnboardingPage(
            title = "A pearl of light in the night",
            subtitle = "Talk to ${appState.assistantName} in Hindi, Hinglish, or English with real-time voice and natural interruption.",
            badge = "Voice-First Companion",
            orbState = NovaOrbState.IDLE
        ),
        OnboardingPage(
            title = "10 personalities, your name",
            subtitle = "Switch between Normal, Friendly, Teacher, Developer, Funny, or Nautanki — live mid-conversation.",
            badge = "Adaptive Persona",
            orbState = NovaOrbState.SPEAKING
        ),
        OnboardingPage(
            title = "Phone actions & Website Forge",
            subtitle = "Open apps, call contacts, prepare messages, or watch ${appState.assistantName} forge a live 3D website in seconds.",
            badge = "Hands-Free Utility",
            orbState = NovaOrbState.THINKING
        ),
        OnboardingPage(
            title = "Private by design",
            subtitle = "Your Gemini API key stays locally on your device. No hidden servers, no clutter, always under your control.",
            badge = "Protected & Local",
            orbState = NovaOrbState.LISTENING
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = NovaSpacing.xl, vertical = NovaSpacing.lg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            NovaButton(
                text = "Skip",
                style = NovaButtonStyle.TEXT,
                onClick = {
                    appState.applyHasOnboarded(true)
                    onFinish()
                },
                modifier = Modifier.testTag("onboarding_skip_button")
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            val item = pages[page]
            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val parallaxShift = if (reducedMotion) 0f else pageOffset * 48f

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(230.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (page) {
                        0 -> LiaOrb3D(
                            state = item.orbState,
                            size = 200.dp,
                            amplitude = 0.15f,
                            style = appState.orbStyle,
                            assistantName = appState.assistantName
                        )
                        1 -> {
                            LiaOrb3D(
                                state = item.orbState,
                                size = 165.dp,
                                amplitude = 0.42f,
                                style = appState.orbStyle,
                                assistantName = appState.assistantName
                            )
                            Box(
                                modifier = Modifier
                                    .offset(x = 68.dp, y = (-56).dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                        }
                        2 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy((-28).dp)) {
                                LiaOrb3D(
                                    state = NovaOrbState.THINKING,
                                    size = 132.dp,
                                    amplitude = 0.28f,
                                    style = appState.orbStyle,
                                    assistantName = appState.assistantName
                                )
                                LiaOrb3D(
                                    state = NovaOrbState.LISTENING,
                                    size = 132.dp,
                                    amplitude = 0.28f,
                                    style = appState.orbStyle,
                                    assistantName = appState.assistantName
                                )
                            }
                        }
                        else -> {
                            Canvas(modifier = Modifier.size(220.dp)) {
                                drawCircle(
                                    color = colors.lagoon.copy(alpha = 0.45f),
                                    radius = size.minDimension * 0.45f,
                                    style = Stroke(width = 3.dp.toPx())
                                )
                            }
                            LiaOrb3D(
                                state = item.orbState,
                                size = 165.dp,
                                amplitude = 0.25f,
                                style = appState.orbStyle,
                                assistantName = appState.assistantName
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(NovaSpacing.xl))

                Column(
                    modifier = Modifier.graphicsLayer {
                        translationX = parallaxShift * 0.6f
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = item.badge.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(NovaSpacing.sm))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(NovaSpacing.md))
                    Text(
                        text = item.subtitle,
                        style = NovaVoiceTypography.captionItalic,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Page indicator dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = NovaSpacing.md),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pages.size) { index ->
                val active = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .height(8.dp)
                        .size(width = if (active) 24.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else colors.surfaceBorder)
                )
            }
        }

        val isLast = pagerState.currentPage == pages.lastIndex
        NovaButton(
            text = if (isLast) "Get Started" else "Continue",
            onClick = {
                if (isLast) {
                    appState.applyHasOnboarded(true)
                    onFinish()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_next_button")
        )
    }
}
