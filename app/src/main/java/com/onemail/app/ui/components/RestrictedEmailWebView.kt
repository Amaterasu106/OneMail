package com.onemail.app.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.onemail.app.util.EmailHtmlSanitizer

/**
 * Play-Protect hardened restricted WebView for rendering sanitized HTML email bodies:
 * - JavaScript strictly disabled
 * - File, content, and cross-origin file URL access disabled
 * - Safe Browsing enabled & MIXED_CONTENT_NEVER_ALLOW enforced
 * - Remote image loading controlled via blockRemoteImages toggle
 * - Inline cid: images resolved via cidToDataUri
 * - Responsive mobile width & automatic WRAP_CONTENT height
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RestrictedEmailWebView(
    rawHtml: String,
    plainTextFallback: String,
    isDarkMode: Boolean,
    fontSizeSp: Float,
    blockRemoteImages: Boolean,
    cidToDataUri: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val wrappedHtml = remember(
        rawHtml,
        plainTextFallback,
        isDarkMode,
        fontSizeSp,
        blockRemoteImages,
        cidToDataUri
    ) {
        val sanitized = EmailHtmlSanitizer.sanitize(rawHtml)
        EmailHtmlSanitizer.wrapForWebView(
            sanitizedHtml = sanitized,
            plainTextFallback = plainTextFallback,
            isDarkMode = isDarkMode,
            fontSizeSp = fontSizeSp,
            blockRemoteImages = blockRemoteImages,
            cidToDataUri = cidToDataUri
        )
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setBackgroundColor(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = true
                setInitialScale(0)

                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    domStorageEnabled = false
                    builtInZoomControls = false
                    displayZoomControls = false
                    useWideViewPort = false
                    loadWithOverviewMode = false
                    layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        safeBrowsingEnabled = true
                    }
                    blockNetworkLoads = blockRemoteImages
                    loadsImagesAutomatically = !blockRemoteImages
                }

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.post { view.requestLayout() }
                        view?.postDelayed({ view.requestLayout() }, 250)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url ?: return true
                        val scheme = url.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https" || scheme == "mailto" || scheme == "tel") {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                            }
                        }
                        return true
                    }
                }
            }
        },
        update = { webView ->
            webView.settings.blockNetworkLoads = blockRemoteImages
            webView.settings.loadsImagesAutomatically = !blockRemoteImages
            webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            val contentHash = wrappedHtml.hashCode()
            if (webView.tag != contentHash) {
                webView.tag = contentHash
                webView.loadDataWithBaseURL(
                    "https://onemail.invalid/",
                    wrappedHtml,
                    "text/html",
                    "utf-8",
                    null
                )
            }
        }
    )
}
