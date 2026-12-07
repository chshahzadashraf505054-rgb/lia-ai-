package com.Lia.assistant.ui.screens.forge

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.webkit.WebViewAssetLoader
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

fun isLowRamDevice(ctx: Context): Boolean {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    return am.isLowRamDevice
}

private fun Int.toHexCss(): String = String.format("#%06X", 0xFFFFFF and this)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ForgeWebGlScene(
    state: ForgeUiState,
    revealRequested: Boolean,
    onRevealFinished: () -> Unit,
    onWebGlFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var sceneReady by remember { mutableStateOf(false) }

    val themeJson = remember(colors, reducedMotion) {
        JSONObject()
            .put("background", colors.background.toArgb().toHexCss())
            .put("backgroundTop", colors.backgroundGradientTop.toArgb().toHexCss())
            .put("accent", colors.accent.toArgb().toHexCss())
            .put("accentSecondary", colors.accentSecondary.toArgb().toHexCss())
            .put("lotus", colors.lotus.toArgb().toHexCss())
            .put("lagoon", colors.lagoon.toArgb().toHexCss())
            .put("textPrimary", colors.textPrimary.toArgb().toHexCss())
            .put("surface", colors.surface.toArgb().toHexCss())
            .put("reducedMotion", reducedMotion)
            .put("lowRam", isLowRamDevice(ctx))
            .toString()
    }

    val assetLoader = remember(ctx) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
            .build()
    }

    // Push state diffs every 60 ms
    LaunchedEffect(sceneReady, state.phase, state.stage, state.progress, state.metrics.chars, state.logSeq) {
        if (!sceneReady) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        delay(60L)
        val payload = JSONObject()
            .put("stageIndex", state.stage.index)
            .put("progress", state.progress.toDouble())
            .put("power", (0.3 + state.progress * 0.7).coerceIn(0.2, 1.0))
            .put("sectionsCount", state.sections.size)
            .put("log", JSONArray(state.log.takeLast(4)))
            .put("failed", state.phase == ForgePhase.FAILED)
            .toString()
        wv.evaluateJavascript("window.Forge && window.Forge.update($payload);", null)
        if (state.phase == ForgePhase.FAILED) {
            wv.evaluateJavascript("window.Forge && window.Forge.triggerFail();", null)
        }
    }

    LaunchedEffect(sceneReady, revealRequested) {
        if (sceneReady && revealRequested) {
            webViewRef?.evaluateJavascript("window.Forge && window.Forge.triggerReveal();", null)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewRef?.let { wv ->
                wv.evaluateJavascript("window.Forge && window.Forge.dispose();", null)
                wv.destroy()
            }
            webViewRef = null
        }
    }

    // IMPORTANT: Never wrap this AndroidView in AnimatedVisibility or graphicsLayer
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(colors.background.toArgb())
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportZoom(false)
                }

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onReady() {
                            post { sceneReady = true }
                        }

                        @JavascriptInterface
                        fun onRevealFinished() {
                            post { onRevealFinished() }
                        }

                        @JavascriptInterface
                        fun onWebGLFailed(reason: String?) {
                            post { onWebGlFailed() }
                        }
                    },
                    "ForgeBridge"
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        return true // Nothing else may load
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript("window.Forge && window.Forge.init($themeJson);", null)
                    }
                }

                webViewRef = this
                loadUrl("https://appassets.androidplatform.net/assets/forge/forge.html")
            }
        }
    )
}
