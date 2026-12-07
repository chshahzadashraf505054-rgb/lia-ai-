package com.Lia.assistant.ui.screens.forge

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.forge.ForgePhase

@Composable
fun ForgeScreen(
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state by ForgeController.state.collectAsState()
    val lowRam = remember(ctx) { isLowRamDevice(ctx) }
    var webGlFailed by remember { mutableStateOf(false) }
    var paintedDone by remember(state.buildId) { mutableStateOf(false) }
    var revealed by remember(state.buildId) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        ForgeController.isForgeScreenVisible = true
        onDispose {
            ForgeController.isForgeScreenVisible = false
        }
    }

    // Immersive mode while BUILDING
    DisposableEffect(state.phase) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (state.phase == ForgePhase.BUILDING && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val htmlToPreview = remember(state.phase, state.file, state.metrics.chars) {
        val f = state.file
        if (state.phase == ForgePhase.DONE && f != null && f.exists()) {
            f.readText()
        } else {
            ForgeController.partialHtml()
        }
    }

    LaunchedEffect(state.phase, paintedDone, webGlFailed, lowRam) {
        if (state.phase == ForgePhase.DONE && paintedDone && (webGlFailed || lowRam)) {
            revealed = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (revealed && state.phase == ForgePhase.DONE) {
            GeneratedSiteView(
                html = htmlToPreview,
                phase = state.phase,
                onFinalPagePainted = { paintedDone = true },
                modifier = Modifier.fillMaxSize()
            )
            ResultToolbar(
                file = state.file,
                onBack = onBack,
                onRebuild = { ForgeController.retry(ctx) },
                onEdit = { change -> ForgeController.edit(ctx, change) },
                onOpenSaved = { file -> ForgeController.openSaved(file) },
                onDelete = { file ->
                    ForgeController.deleteWebsite(file)
                    onBack()
                }
            )
        } else {
            // Keep sandboxed preview off-screen / underneath during DONE paint check
            if (state.phase == ForgePhase.DONE && htmlToPreview.isNotBlank()) {
                GeneratedSiteView(
                    html = htmlToPreview,
                    phase = state.phase,
                    onFinalPagePainted = { paintedDone = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (lowRam || webGlFailed) {
                ForgeFallbackScene(state = state, modifier = Modifier.fillMaxSize())
            } else {
                ForgeWebGlScene(
                    state = state,
                    revealRequested = state.phase == ForgePhase.DONE && paintedDone,
                    onRevealFinished = { revealed = true },
                    onWebGlFailed = { webGlFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            ForgeHud(
                state = state,
                onCancel = {
                    ForgeController.cancel()
                    onBack()
                },
                onRetry = { ForgeController.retry(ctx) },
                onBack = onBack
            )
        }
    }
}
