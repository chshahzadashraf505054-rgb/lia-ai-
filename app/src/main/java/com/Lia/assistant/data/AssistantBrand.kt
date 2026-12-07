package com.Lia.assistant.data

object AssistantBrand {
    const val NAME = "Lia"
    const val FULL_NAME = "Lia AI"
    const val TAGLINE = "Your Intelligent AI Companion"
}

enum class ThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class NovaOrbStyle(val displayName: String, val description: String) {
    NOVA("Nova", "Luminous pearl sphere with orbiting starlight"),
    AURORA("Aurora", "Flowing polar ribbons and soft atmospheric glow"),
    PLASMA("Plasma", "High-energy core with six orbiting arcs"),
    GLASS("Glass", "Refractive crystal shell with crisp specular rim"),
    ENERGY("Energy", "Eight high-velocity particles around an active core"),
    MINIMAL("Minimal", "Calm, distraction-free breathing sphere"),
    ARCHER("Archer", "400-point Fibonacci sphere reacting to your voice")
}

enum class NovaOrbState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    CONNECTING("Connecting"),
    ERROR("Error")
}
