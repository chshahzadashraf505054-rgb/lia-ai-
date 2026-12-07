package com.Lia.assistant.forge

import java.io.File

enum class ForgePhase {
    IDLE,
    BUILDING,
    DONE,
    FAILED,
    CANCELLED
}

enum class ForgeStage(val label: String, val index: Int, val baseProgress: Float) {
    CONCEIVING("Conceiving Architecture", 0, 0.08f),
    STRUCTURE("Drafting Structure", 1, 0.24f),
    STYLING("Weaving Styles", 2, 0.44f),
    VISUALS("Sculpting 3D Visuals", 3, 0.65f),
    MOTION("Choreographing Motion", 4, 0.84f),
    POLISH("Final Polish", 5, 0.96f)
}

data class ForgeMetrics(
    val chars: Int = 0,
    val sections: Int = 0,
    val elapsedSec: Int = 0,
    val tokensPerSec: Float = 0f
)

data class ForgeUiState(
    val phase: ForgePhase = ForgePhase.IDLE,
    val prompt: String = "",
    val isEdit: Boolean = false,
    val stage: ForgeStage = ForgeStage.CONCEIVING,
    val progress: Float = 0f,
    val metrics: ForgeMetrics = ForgeMetrics(),
    val sections: List<String> = emptyList(),
    val log: List<String> = emptyList(),
    val logSeq: Long = 0L,
    val buildId: Long = 0L,
    val file: File? = null,
    val error: String? = null
)

sealed class ForgeStartResult(val spokenMessage: String) {
    object Started : ForgeStartResult("Opening the Website Forge.")
    object MissingKey : ForgeStartResult("Please add your Gemini API key in Settings first.")
    object Offline : ForgeStartResult("You appear to be offline. Connect to the internet and try again.")
    object Busy : ForgeStartResult("A website build is already in progress.")
    object NothingToEdit : ForgeStartResult("Open or generate a website first before editing.")
}
