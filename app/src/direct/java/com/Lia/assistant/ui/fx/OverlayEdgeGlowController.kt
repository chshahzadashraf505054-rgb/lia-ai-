package com.Lia.assistant.ui.fx

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.Lia.assistant.data.ThemeMode
import com.Lia.assistant.ui.theme.NovaTheme

object OverlayEdgeGlowController {
    @Volatile
    private var overlayView: ComposeView? = null

    fun show(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return
        if (overlayView != null) return

        val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            val view = ComposeView(appCtx).apply {
                setContent {
                    NovaTheme(mode = ThemeMode.DARK, reducedMotion = false) {
                        ListeningEdgeGlow()
                    }
                }
            }
            wm.addView(view, params)
            overlayView = view
        } catch (_: Throwable) {
            overlayView = null
        }
    }

    fun hide(ctx: Context) {
        val view = overlayView ?: return
        overlayView = null
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeViewImmediate(view)
        } catch (_: Throwable) {
        }
    }
}
