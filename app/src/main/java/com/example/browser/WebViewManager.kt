package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.util.Patterns
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.model.NEXTA_HOME_URL
import com.example.model.ReadableArticle
import com.example.model.SearchEngine
import com.example.model.UserBrowserSettings
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class SslPromptState(
    val tabId: String,
    val url: String,
    val errorSummary: String,
    val handler: SslErrorHandler
)

interface WebViewCallbacks {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleReceived(tabId: String, title: String)
    fun onNavigationStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onPageError(tabId: String, url: String, description: String)
    fun onSslError(prompt: SslPromptState)
    fun onDownloadRequested(url: String, userAgent: String, contentDisposition: String, mimeType: String)
    fun onFindMatchesUpdated(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int)
    fun onFileChooserRequested(callback: ValueCallback<Array<Uri>>, allowMultiple: Boolean)
    fun onGeolocationRequested(origin: String, callback: GeolocationPermissions.Callback)
    fun onTrackerBlocked(tabId: String)
    fun onCustomViewShown(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onCustomViewHidden()
}

class WebViewManager(
    private val context: Context,
    private val callbacks: WebViewCallbacks,
    private val webAdBlocker: WebAdBlocker = WebAdBlocker(context)
) {
    private val appContext = context.applicationContext
    private val webViews = ConcurrentHashMap<String, WebView>()
    private val currentPageUrls = ConcurrentHashMap<String, String>()

    @Volatile
    var adBlockerEnabled: Boolean = true

    private val defaultUserAgent: String by lazy { WebSettings.getDefaultUserAgent(appContext) }

    fun getOrCreateWebView(
        activityContext: Context,
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        settings: UserBrowserSettings
    ): WebView {
        val existing = webViews[tabId]
        if (existing != null) {
            applySettings(existing, isIncognito, isDesktopMode, settings)
            return existing
        }

        val webView = createConfiguredWebView(activityContext, tabId, isIncognito, isDesktopMode, settings)
        webViews[tabId] = webView
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(
        activityContext: Context,
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        settings: UserBrowserSettings
    ): WebView {
        return WebView(activityContext).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onBlobResolved(dataUrl: String, contentDisposition: String, mimeType: String) {
                        if (dataUrl.startsWith("data:", ignoreCase = true)) {
                            callbacks.onDownloadRequested(
                                url = dataUrl,
                                userAgent = defaultUserAgent,
                                contentDisposition = contentDisposition,
                                mimeType = mimeType
                            )
                        }
                    }
                },
                "NextaBlobBridge"
            )

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    val pageHost = currentPageUrls[tabId]?.let { urlStr ->
                        runCatching { Uri.parse(urlStr).host }.getOrNull()
                    }
                    if (webAdBlocker.shouldBlockNavigation(uri.toString(), pageHost, adBlockerEnabled)) {
                        webAdBlocker.recordBlockedRequest()
                        callbacks.onTrackerBlocked(tabId)
                        return true
                    }
                    if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data") {
                        return false
                    }
                    return try {
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appContext.startActivity(intent)
                        true
                    } catch (_: Exception) {
                        true
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val pageHost = currentPageUrls[tabId]?.let { urlStr ->
                        runCatching { Uri.parse(urlStr).host }.getOrNull()
                    }
                    if (webAdBlocker.shouldBlock(
                            requestUrl = request?.url?.toString(),
                            pageHost = pageHost,
                            isMainFrame = request?.isForMainFrame == true,
                            adBlockerEnabled = adBlockerEnabled
                        )
                    ) {
                        webAdBlocker.recordBlockedRequest()
                        callbacks.onTrackerBlocked(tabId)
                        return webAdBlocker.emptyBlockedResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safeUrl = url ?: return
                    currentPageUrls[tabId] = safeUrl
                    callbacks.onPageStarted(tabId, safeUrl)
                    view?.let {
                        callbacks.onNavigationStateChanged(tabId, it.canGoBack(), it.canGoForward())
                    }
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    val safeUrl = url ?: return
                    if (adBlockerEnabled && (safeUrl.startsWith("http://") || safeUrl.startsWith("https://"))) {
                        view?.evaluateJavascript(WebAdBlocker.COSMETIC_HIDE_ADS_JS, null)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = url ?: return
                    if (adBlockerEnabled && (safeUrl.startsWith("http://") || safeUrl.startsWith("https://"))) {
                        view?.evaluateJavascript(WebAdBlocker.COSMETIC_HIDE_ADS_JS, null)
                    }
                    val title = view?.title?.takeIf { it.isNotBlank() } ?: safeUrl
                    callbacks.onPageFinished(
                        tabId = tabId,
                        url = safeUrl,
                        title = title,
                        canGoBack = view?.canGoBack() ?: false,
                        canGoForward = view?.canGoForward() ?: false
                    )
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                            ?: "Unable to load this webpage."
                        callbacks.onPageError(
                            tabId = tabId,
                            url = request.url?.toString().orEmpty(),
                            description = desc
                        )
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    if (handler == null) return
                    val url = error?.url ?: view?.url.orEmpty()
                    val summary = when (error?.primaryError) {
                        SslError.SSL_EXPIRED -> "The security certificate has expired."
                        SslError.SSL_IDMISMATCH -> "The certificate hostname does not match this site."
                        SslError.SSL_UNTRUSTED -> "The certificate authority is not trusted."
                        SslError.SSL_DATE_INVALID -> "The certificate date is invalid."
                        else -> "This connection is not private."
                    }
                    callbacks.onSslError(SslPromptState(tabId, url, summary, handler))
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    callbacks.onProgressChanged(tabId, newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        callbacks.onTitleReceived(tabId, title)
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    val multiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                    callbacks.onFileChooserRequested(filePathCallback, multiple)
                    return true
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    if (origin != null && callback != null) {
                        callbacks.onGeolocationRequested(origin, callback)
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null && callback != null) {
                        callbacks.onCustomViewShown(view, callback)
                    }
                }

                override fun onHideCustomView() {
                    callbacks.onCustomViewHidden()
                }
            }

            setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                if (url.startsWith("blob:", ignoreCase = true)) {
                    val jsSafeUrl = JSONObject.quote(url)
                    val jsSafeDisp = JSONObject.quote(contentDisposition.orEmpty())
                    val jsSafeMime = JSONObject.quote(mimetype.orEmpty())
                    evaluateJavascript(
                        """
                        (function() {
                          fetch($jsSafeUrl).then(function(r) { return r.blob(); }).then(function(b) {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                              if (typeof reader.result === 'string' && window.NextaBlobBridge) {
                                window.NextaBlobBridge.onBlobResolved(reader.result, $jsSafeDisp, $jsSafeMime);
                              }
                            };
                            reader.readAsDataURL(b);
                          }).catch(function() {});
                        })();
                        """.trimIndent(),
                        null
                    )
                } else {
                    callbacks.onDownloadRequested(
                        url = url,
                        userAgent = userAgent.orEmpty(),
                        contentDisposition = contentDisposition.orEmpty(),
                        mimeType = mimetype.orEmpty()
                    )
                }
            }

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                callbacks.onFindMatchesUpdated(tabId, activeMatchOrdinal, numberOfMatches)
            }

            applySettings(this, isIncognito, isDesktopMode, settings)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(
        webView: WebView,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        settings: UserBrowserSettings
    ) {
        val ws = webView.settings
        ws.javaScriptEnabled = settings.javascriptEnabled
        ws.domStorageEnabled = !isIncognito
        ws.databaseEnabled = !isIncognito
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.setSupportZoom(true)
        ws.textZoom = settings.textZoomPercent.toInt().coerceIn(50, 200)
        ws.javaScriptCanOpenWindowsAutomatically = !settings.blockPopups
        ws.setSupportMultipleWindows(false)
        ws.mediaPlaybackRequiresUserGesture = false
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = isDesktopMode
        ws.cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        @Suppress("DEPRECATION")
        ws.saveFormData = !isIncognito
        ws.userAgentString = if (isDesktopMode) DESKTOP_USER_AGENT else defaultUserAgent

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ws.safeBrowsingEnabled = settings.safeBrowsingEnabled
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(!isIncognito)
        cookieManager.setAcceptThirdPartyCookies(webView, !isIncognito)
    }

    fun applySettingsToAll(
        settings: UserBrowserSettings,
        tabStates: Map<String, Pair<Boolean, Boolean>>
    ) {
        webViews.forEach { (tabId, webView) ->
            val (isIncognito, isDesktop) = tabStates[tabId] ?: (false to false)
            applySettings(webView, isIncognito, isDesktop, settings)
        }
    }

    fun loadUrl(
        tabId: String,
        url: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        settings: UserBrowserSettings
    ) {
        if (url == NEXTA_HOME_URL) return
        currentPageUrls[tabId] = url
        val wv = webViews[tabId] ?: return
        applySettings(wv, isIncognito, isDesktopMode, settings)
        val headers = if (settings.doNotTrack) mapOf("DNT" to "1") else emptyMap()
        if (headers.isNotEmpty()) {
            wv.loadUrl(url, headers)
        } else {
            wv.loadUrl(url)
        }
    }

    fun reload(tabId: String) {
        webViews[tabId]?.reload()
    }

    fun stopLoading(tabId: String) {
        webViews[tabId]?.stopLoading()
    }

    fun goBack(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            callbacks.onNavigationStateChanged(tabId, wv.canGoBack(), wv.canGoForward())
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String): Boolean {
        val wv = webViews[tabId] ?: return false
        return if (wv.canGoForward()) {
            wv.goForward()
            callbacks.onNavigationStateChanged(tabId, wv.canGoBack(), wv.canGoForward())
            true
        } else {
            false
        }
    }

    fun setDesktopMode(
        tabId: String,
        enabled: Boolean,
        isIncognito: Boolean,
        settings: UserBrowserSettings
    ) {
        val wv = webViews[tabId] ?: return
        applySettings(wv, isIncognito, enabled, settings)
        wv.reload()
    }

    fun findInPage(tabId: String, query: String) {
        val wv = webViews[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
            callbacks.onFindMatchesUpdated(tabId, 0, 0)
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        webViews[tabId]?.findNext(forward)
    }

    fun clearFindMatches(tabId: String) {
        webViews[tabId]?.clearMatches()
    }

    fun extractReadableArticle(tabId: String, onResult: (ReadableArticle?) -> Unit) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        val script = """
            (function() {
              try {
                var title = (document.querySelector('h1') && document.querySelector('h1').innerText.trim()) || document.title || '';
                var site = window.location.hostname || '';
                var metaAuthor = document.querySelector('meta[name="author"], [rel="author"]');
                var byline = metaAuthor ? (metaAuthor.getAttribute('content') || metaAuthor.innerText || '').trim() : '';
                var root = document.querySelector('article') || document.querySelector('[role="main"]') || document.querySelector('main') || document.body;
                var ignoredSelector = 'nav, footer, aside, script, style, noscript, form, [role="navigation"], [role="banner"], [role="complementary"], [aria-hidden="true"], ins.adsbygoogle, [id^="div-gpt-ad"], [id^="google_ads"], [class*="advertisement"], [class*="cookie"], [class*="consent"], [class*="taboola"], [class*="outbrain"], [class*="promo"]';
                var noisePattern = /^(advertisement|sponsored|cookie policy|accept all cookies|subscribe now|sign up for|read more:)/i;
                var nodes = root.querySelectorAll('h1, h2, h3, p, li, blockquote');
                var paras = [];
                var seen = {};
                for (var i = 0; i < nodes.length && paras.length < 120; i++) {
                  var el = nodes[i];
                  if (el.closest && el.closest(ignoredSelector)) continue;
                  var tag = el.tagName ? el.tagName.toLowerCase() : '';
                  var isHeading = (tag === 'h1' || tag === 'h2' || tag === 'h3');
                  var txt = (el.innerText || '').replace(/\s+/g, ' ').trim();
                  if ((isHeading && txt.length >= 6) || (!isHeading && txt.length >= 25)) {
                    if (noisePattern.test(txt) || seen[txt]) continue;
                    seen[txt] = true;
                    paras.push(txt);
                  }
                }
                if (paras.length === 0 && document.body && document.body.innerText) {
                  var rawLines = document.body.innerText.split('\n');
                  for (var j = 0; j < rawLines.length && paras.length < 80; j++) {
                    var line = rawLines[j].trim();
                    if (line.length >= 20 && !noisePattern.test(line) && !seen[line]) {
                      seen[line] = true;
                      paras.push(line);
                    }
                  }
                }
                return JSON.stringify({ title: title, byline: byline, site: site, paragraphs: paras });
              } catch (e) {
                return '';
              }
            })();
        """.trimIndent()

        wv.evaluateJavascript(script) { raw ->
            try {
                if (raw.isNullOrBlank() || raw == "null") {
                    onResult(null)
                    return@evaluateJavascript
                }
                val unescaped = JSONObject("{\"v\":$raw}").getString("v")
                if (unescaped.isBlank()) {
                    onResult(null)
                    return@evaluateJavascript
                }
                val obj = JSONObject(unescaped)
                val arr = obj.getJSONArray("paragraphs")
                val list = (0 until arr.length()).map { arr.getString(it) }
                onResult(
                    ReadableArticle(
                        title = obj.optString("title").ifBlank { wv.title ?: "Article" },
                        byline = obj.optString("byline"),
                        siteName = obj.optString("site"),
                        paragraphs = list
                    )
                )
            } catch (_: Exception) {
                onResult(null)
            }
        }
    }

    fun extractPageText(tabId: String, onResult: (String) -> Unit) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult("")
            return
        }
        val script = "(function(){ return (document.body && document.body.innerText) ? document.body.innerText.slice(0, 8000) : ''; })();"
        wv.evaluateJavascript(script) { raw ->
            val text = try {
                if (raw.isNullOrBlank() || raw == "null") ""
                else JSONObject("{\"v\":$raw}").getString("v")
            } catch (_: Exception) {
                ""
            }
            onResult(text)
        }
    }

    fun captureThumbnail(tabId: String): Bitmap? {
        val wv = webViews[tabId] ?: return null
        if (wv.width <= 0 || wv.height <= 0) return null
        return try {
            val targetW = 320
            val scale = targetW.toFloat() / wv.width.toFloat()
            val targetH = (wv.height * scale).toInt().coerceIn(180, 560)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun destroyTab(tabId: String, wasIncognito: Boolean) {
        currentPageUrls.remove(tabId)
        webViews.remove(tabId)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.onPause()
            if (wasIncognito) {
                wv.clearCache(true)
                wv.clearHistory()
                wv.clearFormData()
            }
            wv.loadUrl("about:blank")
            wv.destroy()
        }
    }

    fun clearIncognitoSessionData() {
        CookieManager.getInstance().removeSessionCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    fun clearBrowsingData(clearCache: Boolean, clearCookies: Boolean) {
        if (clearCache) {
            webViews.values.forEach { it.clearCache(true) }
        }
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }

    fun pauseAll() {
        webViews.values.forEach { it.onPause() }
    }

    fun resumeAll() {
        webViews.values.forEach { it.onResume() }
    }

    fun destroyAll() {
        currentPageUrls.clear()
        webViews.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.onPause()
            wv.loadUrl("about:blank")
            wv.destroy()
        }
        webViews.clear()
    }

    fun requestPinHomeScreenShortcut(context: Context, title: String, url: String): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val shortcutIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(context.packageName)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "nexta_sc_${url.hashCode()}")
            .setShortLabel(title.take(20))
            .setLongLabel(title.take(40))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(shortcutIntent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    companion object {
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun resolveInputToUrl(input: String, engine: SearchEngine): String {
            val trimmed = input.trim()
            if (trimmed.isEmpty() || trimmed == NEXTA_HOME_URL) return NEXTA_HOME_URL
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("about:", ignoreCase = true)
            ) {
                return trimmed
            }
            if (!trimmed.contains(" ") &&
                (Patterns.WEB_URL.matcher(trimmed).matches() ||
                    trimmed.startsWith("localhost", ignoreCase = true))
            ) {
                return "https://$trimmed"
            }
            return engine.buildSearchUrl(trimmed)
        }
    }
}
