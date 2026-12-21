package com.Lia.assistant.ui.screens.forge

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private fun Int.toHexColor(): String = String.format("#%06X", 0xFFFFFF and this)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ForgeWebGlScene(
    state: ForgeUiState,
    lowRam: Boolean,
    onRevealFinished: () -> Unit,
    onSceneFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isReady by remember { mutableStateOf(false) }
    var revealedBuildId by remember { mutableStateOf(-1) }
    var failedBuildId by remember { mutableStateOf(-1) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val themeJson = remember(colors, reducedMotion, lowRam) {
        JSONObject()
            .put("background", colors.background.toArgb().toHexColor())
            .put("backgroundTop", colors.backgroundGradientTop.toArgb().toHexColor())
            .put("accent", colors.accent.toArgb().toHexColor())
            .put("accentSecondary", colors.accentSecondary.toArgb().toHexColor())
            .put("lotus", colors.lotus.toArgb().toHexColor())
            .put("lagoon", colors.lagoon.toArgb().toHexColor())
            .put("text", colors.textPrimary.toArgb().toHexColor())
            .put("surface", colors.surface.toArgb().toHexColor())
            .put("reducedMotion", reducedMotion)
            .put("lowRam", lowRam)
            .toString()
    }

    // Push state diffs throttled at ~60 ms
    LaunchedEffect(
        isReady,
        state.stage,
        state.progress,
        state.sections.size,
        state.logSeq,
        state.phase
    ) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!isReady) return@LaunchedEffect
        delay(60L)
        val payload = JSONObject()
            .put("stageIndex", state.stage.index)
            .put("progress", state.progress.toDouble())
            .put("sections", JSONArray(state.sections))
            .put("log", JSONArray(state.log.takeLast(4)))
            .put("phase", state.phase.name)
            .toString()
        wv.evaluateJavascript("window.Forge && window.Forge.setState($payload);", null)
    }

    LaunchedEffect(isReady, state.phase, state.buildId) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!isReady) return@LaunchedEffect
        when (state.phase) {
            ForgePhase.DONE -> if (revealedBuildId != state.buildId) {
                revealedBuildId = state.buildId
                wv.evaluateJavascript("window.Forge && window.Forge.reveal();", null)
            }
            ForgePhase.FAILED -> if (failedBuildId != state.buildId) {
                failedBuildId = state.buildId
                wv.evaluateJavascript("window.Forge && window.Forge.fail();", null)
            }
            else -> Unit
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
            webViewRef?.evaluateJavascript("window.Forge && window.Forge.dispose();", null)
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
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
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    setGeolocationEnabled(false)
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onReady() {
                            post { isReady = true }
                        }

                        @JavascriptInterface
                        fun onRevealFinished() {
                            post { onRevealFinished() }
                        }

                        @JavascriptInterface
                        fun onWebGLFailed() {
                            post { onSceneFailed() }
                        }
                    },
                    "ForgeBridge"
                )
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest
                    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = true

                    override fun onPageFinished(view: WebView?, url: String?) {
                        val escaped = JSONObject.quote(themeJson)
                        view?.evaluateJavascript("window.Forge && window.Forge.init($escaped);", null)
                    }
                }
                loadUrl("https://appassets.androidplatform.net/assets/forge/forge.html")
                webViewRef = this
            }
        }
    )
}
