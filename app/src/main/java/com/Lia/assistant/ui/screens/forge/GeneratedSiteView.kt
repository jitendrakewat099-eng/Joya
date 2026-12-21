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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.Lia.assistant.ui.theme.LocalNovaColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeneratedSiteView(
    html: String,
    onPainted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedHash by remember { mutableStateOf(0) }

    LaunchedEffect(html) {
        val wv = webViewRef ?: return@LaunchedEffect
        val hash = html.hashCode()
        if (html.isNotBlank() && hash != lastLoadedHash) {
            lastLoadedHash = hash
            wv.loadDataWithBaseURL(
                "https://localhost/",
                html,
                "text/html",
                "utf-8",
                null
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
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
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    setGeolocationEnabled(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    loadWithOverviewMode = true
                    useWideViewPort = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url ?: return false
                        val scheme = url.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            if (url.host == "localhost") return false
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
                            }
                            return true
                        }
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        onPainted()
                    }
                }
                if (html.isNotBlank()) {
                    lastLoadedHash = html.hashCode()
                    loadDataWithBaseURL("https://localhost/", html, "text/html", "utf-8", null)
                }
                webViewRef = this
            }
        }
    )
}
