package com.Lia.assistant.ui.screens.forge

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.ui.theme.LocalNovaColors
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeneratedSiteView(
    html: String,
    phase: ForgePhase,
    onFinalPagePainted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val lowRam = remember(ctx) { isLowRamDevice(ctx) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedLen by remember { mutableIntStateOf(0) }
    var lastRefreshMs by remember { mutableLongStateOf(0L) }
    var finalTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(phase, html.length) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (phase == ForgePhase.BUILDING) {
            if (lowRam) return@LaunchedEffect
            val now = System.currentTimeMillis()
            val grown = html.length - lastLoadedLen
            if (html.isNotBlank() && grown >= 4096 && (now - lastRefreshMs) >= 1500L) {
                lastLoadedLen = html.length
                lastRefreshMs = now
                wv.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
            }
        } else if (phase == ForgePhase.DONE && !finalTriggered && html.isNotBlank()) {
            finalTriggered = true
            lastLoadedLen = html.length
            wv.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
            // Safety fallback if onPageFinished takes longer than 2.5 s
            delay(2500L)
            onFinalPagePainted()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    // IMPORTANT: Never wrap AndroidView in AnimatedVisibility or graphicsLayer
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
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setGeolocationEnabled(false)
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri = request?.url ?: return false
                        val scheme = uri.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            if (uri.host == "localhost") return false
                            try {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(uri.toString()))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (_: Exception) {
                            }
                            return true
                        }
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (phase == ForgePhase.DONE) {
                            view?.postVisualStateCallback(1L, object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    onFinalPagePainted()
                                }
                            })
                        }
                    }
                }
                webViewRef = this
                if (html.isNotBlank()) {
                    loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
                }
            }
        }
    )
}
