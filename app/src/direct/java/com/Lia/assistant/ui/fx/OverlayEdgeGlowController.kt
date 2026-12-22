package com.Lia.assistant.ui.fx

import android.content.Context
import android.view.View
import android.view.WindowManager

/**
 * Disabled per user request: no screen-edge lighting or glowing overlay effects.
 */
object OverlayEdgeGlowController {
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    fun show(context: Context) {
        hide()
    }

    fun hide() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
        windowManager = null
    }
}
