package com.Lia.assistant.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaVoiceTypography
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object SplashSession {
    @Volatile
    var played: Boolean = false
}

@Composable
fun LiaSplash3D(
    assistantName: String,
    onFinished: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val progress = remember { Animatable(0f) }
    val fadeOut = remember { Animatable(1f) }

    val particles = remember {
        List(72) { i ->
            val angle = (i * 137.508f) * (PI / 180.0).toFloat()
            val dist = 0.25f + (i % 13) / 13f * 0.75f
            Triple(angle, dist, i % 2 == 0)
        }
    }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            progress.snapTo(1f)
            delay(450L)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
            )
            delay(250L)
            fadeOut.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 350)
            )
        }
        SplashSession.played = true
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeOut.value }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                SplashSession.played = true
                onFinished()
            }
            .testTag("lia_splash_3d"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(colors.backgroundGradientTop, colors.background)
                )
            )
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.maxDimension * 0.65f
            val p = progress.value

            for ((angle, dist, isMarigold) in particles) {
                // Stars streak past and condense inward toward the pearl core
                val radius = maxR * dist * (1f - p * 0.92f)
                val x = cx + cos(angle + p * 0.6f) * radius
                val y = cy + sin(angle + p * 0.6f) * radius
                val px = cx + cos(angle + p * 0.6f) * (radius + (1f - p) * 32.dp.toPx())
                val py = cy + sin(angle + p * 0.6f) * (radius + (1f - p) * 32.dp.toPx())
                val c = if (isMarigold) colors.accent else colors.lotus
                drawLine(
                    color = c.copy(alpha = (1f - p * 0.55f).coerceIn(0f, 1f)),
                    start = Offset(px, py),
                    end = Offset(x, y),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val s = 0.45f + progress.value * 0.55f
                    scaleX = s
                    scaleY = s
                    alpha = progress.value
                }
            ) {
                LiaOrb3D(
                    state = NovaOrbState.SPEAKING,
                    size = 160.dp,
                    amplitude = (1f - progress.value) * 0.45f,
                    assistantName = assistantName
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = if (assistantName.equals(AssistantBrand.NAME, ignoreCase = true)) {
                    AssistantBrand.FULL_NAME
                } else {
                    assistantName
                },
                style = MaterialTheme.typography.displayMedium,
                color = colors.textPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = ((progress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = AssistantBrand.TAGLINE,
                style = NovaVoiceTypography.captionItalic,
                color = colors.textSecondary,
                modifier = Modifier.graphicsLayer {
                    alpha = ((progress.value - 0.5f) / 0.5f).coerceIn(0f, 1f)
                }
            )
        }
    }
}
