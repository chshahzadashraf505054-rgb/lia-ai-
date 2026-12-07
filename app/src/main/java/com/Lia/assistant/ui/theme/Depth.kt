package com.Lia.assistant.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaOrbState
import kotlin.math.PI
import kotlin.math.sin

val LocalBottomBarInset = compositionLocalOf { 0.dp }

private data class StarSeed(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val alpha: Float,
    val parallaxDepth: Float
)

fun Modifier.nightSky(
    state: NovaOrbState = NovaOrbState.IDLE,
    tiltX: Float = 0f,
    tiltY: Float = 0f
): Modifier = composed {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val isDark = LocalNovaDarkTheme.current

    val targetFieldColor = when (state) {
        NovaOrbState.LISTENING -> colors.lagoon.copy(alpha = if (isDark) 0.22f else 0.14f)
        NovaOrbState.SPEAKING -> colors.lotus.copy(alpha = if (isDark) 0.24f else 0.14f)
        NovaOrbState.THINKING -> colors.accent.copy(alpha = if (isDark) 0.18f else 0.10f)
        NovaOrbState.CONNECTING -> colors.accentSecondary.copy(alpha = if (isDark) 0.16f else 0.10f)
        NovaOrbState.ERROR -> colors.error.copy(alpha = if (isDark) 0.18f else 0.12f)
        NovaOrbState.IDLE -> colors.accentGlow.copy(alpha = if (isDark) 0.14f else 0.08f)
    }
    val fieldColor by animateColorAsState(
        targetValue = targetFieldColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else NovaMotion.SLOW_MS),
        label = "nightSkyField"
    )

    val stars = remember {
        List(38) { idx ->
            val s1 = sin(idx * 12.9898 + 1.0) * 43758.5453
            val s2 = sin(idx * 78.233 + 2.0) * 43758.5453
            val s3 = sin(idx * 39.425 + 3.0) * 43758.5453
            val fx = (s1 - kotlin.math.floor(s1)).toFloat()
            val fy = (s2 - kotlin.math.floor(s2)).toFloat()
            val fz = (s3 - kotlin.math.floor(s3)).toFloat()
            StarSeed(
                xFrac = fx,
                yFrac = fy * 0.78f,
                radiusDp = 0.7f + fz * 1.4f,
                alpha = 0.22f + fz * 0.5f,
                parallaxDepth = 0.35f + fz * 0.65f
            )
        }
    }

    val px = if (reducedMotion) 0f else tiltX.coerceIn(-1f, 1f)
    val py = if (reducedMotion) 0f else tiltY.coerceIn(-1f, 1f)

    drawBehind {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.backgroundGradientTop, colors.background)
            )
        )

        val fieldCenter = Offset(
            x = size.width * 0.5f + px * 16.dp.toPx(),
            y = size.height * 0.36f + py * 12.dp.toPx()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(fieldColor, Color.Transparent),
                center = fieldCenter,
                radius = size.minDimension * 0.85f
            ),
            center = fieldCenter,
            radius = size.minDimension * 0.85f
        )

        val starTint = if (isDark) colors.textPrimary else colors.accent
        for (star in stars) {
            val sx = star.xFrac * size.width + px * 8.dp.toPx() * star.parallaxDepth
            val sy = star.yFrac * size.height + py * 8.dp.toPx() * star.parallaxDepth
            drawCircle(
                color = starTint.copy(alpha = star.alpha * if (isDark) 0.75f else 0.28f),
                radius = star.radiusDp.dp.toPx(),
                center = Offset(sx, sy)
            )
        }
    }
}

fun Modifier.depthSurface(
    shape: Shape = NovaShapes.Medium,
    elevation: Dp = 8.dp,
    borderColor: Color? = null,
    backgroundColor: Color? = null
): Modifier = composed {
    val colors = LocalNovaColors.current
    val resolvedBorder = borderColor ?: colors.surfaceBorder
    val resolvedBg = backgroundColor ?: colors.surfaceGlass

    this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = colors.depthShadow,
            spotColor = colors.depthShadow,
            clip = false
        )
        .clip(shape)
        .background(resolvedBg)
        .drawBehind {
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        colors.rimLight,
                        Color.Transparent
                    )
                ),
                start = Offset(0f, 1f),
                end = Offset(size.width, 1f),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        .border(width = 1.dp, color = resolvedBorder, shape = shape)
}
