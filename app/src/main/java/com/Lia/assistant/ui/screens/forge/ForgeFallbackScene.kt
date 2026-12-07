package com.Lia.assistant.ui.screens.forge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ForgeFallbackScene(
    state: ForgeUiState,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current

    val angle = if (reducedMotion) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "forgeFallback")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "forgeFallbackAngle"
        )
        v
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.backgroundGradientTop, colors.background)
            )
        )
        val cx = size.width / 2f
        val cy = size.height * 0.44f
        val baseR = size.minDimension * 0.20f

        val coreColor = if (state.phase == ForgePhase.FAILED) colors.error else colors.accent
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.55f), colors.lotus.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(cx, cy),
                radius = baseR * 2.4f
            ),
            radius = baseR * 2.4f,
            center = Offset(cx, cy)
        )

        repeat(3) { idx ->
            val r = baseR * (1.0f + idx * 0.35f)
            drawCircle(
                color = (if (idx % 2 == 0) colors.accent else colors.lagoon).copy(alpha = 0.45f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
        }

        val nodeCount = 6
        val ringR = baseR * 1.9f
        for (i in 0 until nodeCount) {
            val a = angle * 0.4f + i * (2f * PI.toFloat() / nodeCount)
            val nx = cx + cos(a) * ringR
            val ny = cy + sin(a) * ringR * 0.55f
            val lit = i <= state.stage.index
            drawCircle(
                color = if (lit) colors.accent else colors.surfaceBorder,
                radius = if (lit) 7.dp.toPx() else 4.dp.toPx(),
                center = Offset(nx, ny)
            )
        }
    }
}
