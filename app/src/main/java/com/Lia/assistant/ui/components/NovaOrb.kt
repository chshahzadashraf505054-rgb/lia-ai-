package com.Lia.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class FibonacciPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val phase: Float
)

@Composable
fun NovaOrb(
    state: NovaOrbState,
    size: Dp = 180.dp,
    amplitude: Float = 0f,
    style: NovaOrbStyle = NovaOrbStyle.NOVA,
    assistantName: String = AssistantBrand.NAME,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current

    val coreColor: Color
    val rimColor: Color
    val haloColor: Color
    when (state) {
        NovaOrbState.IDLE -> {
            coreColor = colors.lotus
            rimColor = Color(0xFF9E7BFF)
            haloColor = Color(0xFF6B4FE8)
        }
        NovaOrbState.LISTENING -> {
            coreColor = colors.lagoon
            rimColor = Color(0xFF7AF2E8)
            haloColor = colors.lagoon
        }
        NovaOrbState.THINKING -> {
            coreColor = colors.accent
            rimColor = colors.lotus
            haloColor = Color(0xFF8B5CF6)
        }
        NovaOrbState.SPEAKING -> {
            coreColor = colors.accent
            rimColor = colors.lotus
            haloColor = colors.accentSecondary
        }
        NovaOrbState.CONNECTING -> {
            coreColor = colors.accentSecondary
            rimColor = colors.accent
            haloColor = colors.accent
        }
        NovaOrbState.ERROR -> {
            coreColor = colors.error
            rimColor = colors.error.copy(alpha = 0.6f)
            haloColor = colors.error
        }
    }

    val smoothAmp by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "orbAmp"
    )

    val breathScale: Float
    val rotationDeg: Float
    val listenPulse: Float
    if (reducedMotion) {
        breathScale = 1f
        rotationDeg = 0f
        listenPulse = 0.3f
    } else {
        val inf = rememberInfiniteTransition(label = "novaOrbCanvas")
        val breathPhase by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breath"
        )
        breathScale = 1f + sin(breathPhase) * 0.035f

        val rotDuration = when (state) {
            NovaOrbState.THINKING -> 2600
            NovaOrbState.CONNECTING -> 1100
            else -> 9000
        }
        val rot by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = rotDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotation"
        )
        rotationDeg = rot

        val pulse by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "listenPulse"
        )
        listenPulse = pulse
    }

    val archerPoints = remember {
        val n = 400
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        List(n) { i ->
            val y = 1f - (i.toFloat() / (n - 1)) * 2f
            val r = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            FibonacciPoint(
                x = cos(theta) * r,
                y = y,
                z = sin(theta) * r,
                phase = (i % 19) * 0.33f
            )
        }
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "$assistantName status: ${state.label}"
            }
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val minDim = this.size.minDimension
        val baseRadius = minDim * 0.30f * breathScale * (1f + smoothAmp * 0.14f)

        // Outer radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    haloColor.copy(alpha = 0.42f + smoothAmp * 0.25f),
                    haloColor.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.50f
            ),
            radius = minDim * 0.50f,
            center = Offset(cx, cy)
        )

        // Two expanding fading rings while LISTENING
        if (state == NovaOrbState.LISTENING) {
            repeat(2) { ringIdx ->
                val p = (listenPulse + ringIdx * 0.5f) % 1f
                val r = baseRadius + p * (minDim * 0.18f)
                drawCircle(
                    color = colors.lagoon.copy(alpha = (1f - p) * 0.55f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Rotating 100-degree arc while CONNECTING
        if (state == NovaOrbState.CONNECTING) {
            val arcR = baseRadius * 1.24f
            drawArc(
                color = colors.accent,
                startAngle = rotationDeg,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(cx - arcR, cy - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Pulse ring for ERROR
        if (state == NovaOrbState.ERROR) {
            val r = baseRadius * (1.15f + listenPulse * 0.15f)
            drawCircle(
                color = colors.error.copy(alpha = 0.65f - listenPulse * 0.45f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        if (style == NovaOrbStyle.ARCHER) {
            val radY = rotationDeg * (PI / 180.0).toFloat()
            val cosY = cos(radY)
            val sinY = sin(radY)
            val sphereR = baseRadius * 1.08f

            for (pt in archerPoints) {
                val rx = pt.x * cosY - pt.z * sinY
                val rz = pt.x * sinY + pt.z * cosY
                val jitter = 1f + smoothAmp * 0.18f * sin(pt.phase + radY * 3f)
                val px = cx + rx * sphereR * jitter
                val py = cy + pt.y * sphereR * jitter
                val depth = ((rz + 1f) * 0.5f).coerceIn(0f, 1f)
                val alpha = 0.16f + depth * 0.80f
                val dotRadius = (1.1.dp.toPx() + depth * 1.9.dp.toPx()) * (1f + smoothAmp * 0.25f)
                val dotColor = if (depth > 0.65f) coreColor else rimColor
                drawCircle(
                    color = dotColor.copy(alpha = alpha),
                    radius = dotRadius,
                    center = Offset(px, py)
                )
            }
        } else {
            // Core sphere
            val coreColors = when (style) {
                NovaOrbStyle.AURORA -> listOf(Color.White.copy(alpha = 0.85f), colors.lagoon, haloColor)
                NovaOrbStyle.PLASMA -> listOf(Color.White.copy(alpha = 0.9f), colors.lotus, colors.accentSecondary)
                NovaOrbStyle.GLASS -> listOf(Color.White.copy(alpha = 0.55f), rimColor.copy(alpha = 0.45f), haloColor.copy(alpha = 0.65f))
                else -> listOf(Color(0xFFFFF8EB), coreColor, rimColor)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = coreColors,
                    center = Offset(cx - baseRadius * 0.28f, cy - baseRadius * 0.28f),
                    radius = baseRadius * 1.35f
                ),
                radius = baseRadius,
                center = Offset(cx, cy)
            )

            if (style == NovaOrbStyle.GLASS) {
                val hlR = baseRadius * 0.80f
                drawArc(
                    color = Color.White.copy(alpha = 0.72f),
                    startAngle = -145f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(cx - hlR, cy - hlR),
                    size = Size(hlR * 2f, hlR * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Orbiting particles
            val particleCount = if (state == NovaOrbState.ERROR || style == NovaOrbStyle.MINIMAL) {
                0
            } else {
                when (style) {
                    NovaOrbStyle.ENERGY -> 8
                    NovaOrbStyle.PLASMA -> 6
                    NovaOrbStyle.GLASS -> 3
                    else -> 5
                }
            }
            for (i in 0 until particleCount) {
                val angleDeg = rotationDeg + i * (360f / particleCount)
                val angleRad = angleDeg * (PI / 180.0).toFloat()
                val orbitR = baseRadius * (1.28f + (i % 2) * 0.12f)
                val px = cx + cos(angleRad) * orbitR
                val py = cy + sin(angleRad) * orbitR * 0.82f
                drawCircle(
                    color = if (i % 2 == 0) colors.accent else rimColor,
                    radius = (2.5.dp + (i % 2).dp).toPx(),
                    center = Offset(px, py)
                )
            }
        }
    }
}
