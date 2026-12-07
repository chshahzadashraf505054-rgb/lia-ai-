package com.Lia.assistant.ui.fx

import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.voice.VoiceSessionManager

@Composable
fun ListeningEdgeGlow(modifier: Modifier = Modifier) {
    val state by VoiceSessionManager.state.collectAsState()
    val isActive by VoiceSessionManager.isActive.collectAsState()
    val amplitude by VoiceSessionManager.amplitude.collectAsState()
    val reducedMotion = LocalNovaReducedMotion.current

    val showGlow = isActive || state == NovaOrbState.ERROR
    val targetAlpha by animateFloatAsState(
        targetValue = if (showGlow) 1f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
        label = "edgeGlowAlpha"
    )
    if (targetAlpha <= 0.01f) return

    val targetColor = when (state) {
        NovaOrbState.SPEAKING -> Color(0xFFFF6FAE)
        NovaOrbState.ERROR -> Color(0xFFFF7A85)
        else -> Color(0xFF8B5CF6)
    }
    val glowColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
        label = "edgeGlowColor"
    )

    val pulse = if (reducedMotion) {
        0.75f
    } else {
        val inf = rememberInfiniteTransition(label = "edgePulse")
        val v by inf.animateFloat(
            initialValue = 0.55f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "edgePulseValue"
        )
        v
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val strokePx = 26.dp.toPx()
        val effectiveAlpha = (pulse + amplitude * 0.25f).coerceIn(0f, 1f) * targetAlpha
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.65f * effectiveAlpha),
                    glowColor.copy(alpha = 0.35f * effectiveAlpha),
                    glowColor.copy(alpha = 0.65f * effectiveAlpha)
                )
            ),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            style = Stroke(width = strokePx)
        )
    }
}

@Composable
fun ListeningEdgeGlowDialogHost() {
    val state by VoiceSessionManager.state.collectAsState()
    val isActive by VoiceSessionManager.isActive.collectAsState()
    if (!isActive && state != NovaOrbState.ERROR) return

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            dialogWindow?.let { win ->
                win.setDimAmount(0f)
                win.addFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                )
            }
        }
        ListeningEdgeGlow()
    }
}
