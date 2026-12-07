package com.Lia.assistant.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class NovaColorScheme(
    val background: Color,
    val backgroundGradientTop: Color,
    val surface: Color,
    val surfaceGlass: Color,
    val surfaceBorder: Color,
    val surfaceRaised: Color,
    val accent: Color,
    val accentSecondary: Color,
    val accentGlow: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val userBubble: Color,
    val assistantBubble: Color,
    val depthShadow: Color,
    val rimLight: Color,
    val lagoon: Color,
    val lotus: Color
)

val DarkNovaColors = NovaColorScheme(
    background = Color(0xFF06050E),
    backgroundGradientTop = Color(0xFF15113A),
    surface = Color(0xFF17143A),
    surfaceGlass = Color(0xCC1B1742),
    surfaceBorder = Color(0x33EEE9FF),
    surfaceRaised = Color(0xFF221E4D),
    accent = Color(0xFFFFB547),
    accentSecondary = Color(0xFFFF8A3D),
    accentGlow = Color(0x55FFB547),
    onAccent = Color(0xFF1A1002),
    textPrimary = Color(0xFFEEE9FF),
    textSecondary = Color(0xFFA7A0CC),
    textTertiary = Color(0xFF77709E),
    success = Color(0xFF3FE0D0),
    warning = Color(0xFFFFB547),
    error = Color(0xFFFF7A85),
    userBubble = Color(0xFF2C223B),
    assistantBubble = Color(0xCC1A163D),
    depthShadow = Color(0x6604030C),
    rimLight = Color(0x44EEE9FF),
    lagoon = Color(0xFF3FE0D0),
    lotus = Color(0xFFFF6FAE)
)

val LightNovaColors = NovaColorScheme(
    background = Color(0xFFF3F0FB),
    backgroundGradientTop = Color(0xFFE5DDF7),
    surface = Color(0xFFFFFFFF),
    surfaceGlass = Color(0xEBFFFFFF),
    surfaceBorder = Color(0x2215112E),
    surfaceRaised = Color(0xFFFBF9FF),
    accent = Color(0xFFB86A00),
    accentSecondary = Color(0xFFCC5800),
    accentGlow = Color(0x33B86A00),
    onAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF15112E),
    textSecondary = Color(0xFF4D4670),
    textTertiary = Color(0xFF7B749C),
    success = Color(0xFF0A877B),
    warning = Color(0xFFB86A00),
    error = Color(0xFFC62839),
    userBubble = Color(0xFFFFF2DF),
    assistantBubble = Color(0xF0FFFFFF),
    depthShadow = Color(0x2415112E),
    rimLight = Color(0xCCFFFFFF),
    lagoon = Color(0xFF0FA396),
    lotus = Color(0xFFD94184)
)
