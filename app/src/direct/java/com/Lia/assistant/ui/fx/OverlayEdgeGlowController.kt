package com.Lia.assistant.ui.fx

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.View
import android.view.WindowManager

object OverlayEdgeGlowController {
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    fun show(context: Context) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return
        if (overlayView != null) return
        val wm = appCtx.getSystemService(WindowManager::class.java) ?: return
        val view = View(appCtx).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(18, Color.parseColor("#AA8B5CF6"))
            }
            isClickable = false
            isFocusable = false
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        runCatching {
            wm.addView(view, params)
            windowManager = wm
            overlayView = view
        }
    }

    fun hide() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
        windowManager = null
    }
}
