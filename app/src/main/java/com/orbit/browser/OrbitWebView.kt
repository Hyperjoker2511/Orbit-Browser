package com.orbit.browser

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Orbit's WebView host (Patch 1).
 *
 * One [WebView] per tab, owned by the Activity (created with the Activity
 * context). Switching tabs shows that tab's WebView without reloading it.
 * The WebView reports navigation back to the [BrowserViewModel] so the
 * address bar, the tab titles and the back/forward buttons stay in sync.
 *
 * Patch 2 (Shields) wires the blocker in here: subresource requests are
 * checked against [ShieldsEngine] and blocked with an empty response;
 * main-frame http:// navigations are retried as https://, with a one-time
 * fallback to http:// if the https version fails to load.
 */
class OrbitWebViewHost(
    private val context: Context,
    private val viewModel: BrowserViewModel,
) {
    private val webViews = mutableMapOf<String, WebView>()

    /**
     * Patch 2.4 — the page URL, cached on the main thread.
     * shouldInterceptRequest runs on a background thread (WebView's
     * network pool), and calling view.url there crashed the app:
     * "A WebView method was called on thread 'ThreadPoolForeg'. All
     * WebView methods must be called on the same thread." WebView
     * methods may only be called on the main thread, so the
     * interceptor reads this cached value instead of asking the
     * WebView. Written on the main thread only (loadUrl, webViewFor,
     * page callbacks); read from any thread, hence @Volatile.
     */
    @Volatile
    private var currentPageUrl: String = ""

    /**
     * URLs upgraded http -> https by Shields, mapped back to the original
     * http URL so a failed https load can fall back once. Only ever holds
     * URLs from the current navigation (cleared on each page start).
     */
    private val httpsFallback = mutableMapOf<String, String>()

    /** The WebView for a tab, created on first use. */
    @SuppressLint("SetJavaScriptEnabled")
    fun webViewFor(tab: BrowserTab): WebView {
        return webViews.getOrPut(tab.id) {
            WebView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                // Desktop-like viewport on the TV so sites render their full layout.
                settings.userAgentString =
                    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val url = request.url.toString()
                        // Shields HTTPS upgrade: a main-frame http:// navigation is
                        // retried as https:// (unless Shields are off for this site).
                        if (request.isForMainFrame) {
                            val pageHost = ShieldsEngine.hostOf(url) ?: ""
                            if (viewModel.isShieldsEnabled(pageHost)) {
                                val upgraded = ShieldsEngine.upgradeToHttps(url)
                                if (upgraded != null) {
                                    httpsFallback[upgraded] = url
                                    view.loadUrl(upgraded)
                                    return true
                                }
                            }
                        }
                        // Stay inside Orbit for http(s) links.
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        // Shields blocking: subresources only, never the main frame.
                        // The toggle belongs to the SITE (the page's host), not the
                        // resource's host.
                        // Patch 2.4 — this runs on a background thread, so the
                        // page host comes from the cached URL, NEVER from
                        // view.url (a WebView method — calling it here
                        // crashed the app, see currentPageUrl).
                        if (!request.isForMainFrame) {
                            val pageHost = ShieldsEngine.hostOf(currentPageUrl) ?: ""
                            if (pageHost.isNotEmpty() && viewModel.isShieldsEnabled(pageHost)) {
                                val url = request.url.toString()
                                if (ShieldsEngine.shouldBlock(url)) {
                                    viewModel.addBlockedForSite(pageHost)
                                    return ShieldsEngine.emptyResponse()
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        viewModel.setLoading(true, 0)
                        // Patch 2.3 — the crash catcher: remember which
                        // page was loading, so a mid-load kill is
                        // diagnosable on the next launch.
                        CrashCatcher.markLoading(context.filesDir, url)
                        // Patch 2.4 — keep the cached page URL current
                        // (covers redirects and in-page navigations).
                        currentPageUrl = url
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        viewModel.setLoading(false, 100)
                        viewModel.setNavigationState(view.canGoBack(), view.canGoForward())
                        viewModel.onPageUrlChanged(url)
                        // Patch 2.3 — the load survived; drop the marker.
                        CrashCatcher.clearLoadMarker(context.filesDir)
                        // Patch 2.4 — the final URL after any redirects.
                        currentPageUrl = url
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        // HTTPS-upgrade fallback: the https version of a page
                        // failed to load — go back to the original http URL once.
                        if (request.isForMainFrame) {
                            val original = httpsFallback.remove(request.url.toString())
                            if (original != null) {
                                view.loadUrl(original)
                                return
                            }
                        }
                        super.onReceivedError(view, request, error)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onReceivedTitle(view: WebView, title: String) {
                        viewModel.setActiveTabTitle(title)
                    }

                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                        viewModel.setLoading(newProgress < 100, newProgress)
                        viewModel.setNavigationState(view.canGoBack(), view.canGoForward())
                    }
                }
                // Load the tab's current URL (or the start page, which loads nothing).
                if (!UrlUtils.isStartPage(tab.url)) {
                    currentPageUrl = tab.url
                    loadUrl(tab.url)
                }
            }
        }
    }

    /** Load a URL into a tab's WebView (address bar / speed dial / search). */
    fun loadUrl(tab: BrowserTab, url: String) {
        val webView = webViews[tab.id] ?: return
        if (UrlUtils.isStartPage(url)) return
        // Patch 2.4 — remember the page for the interceptor (which runs
        // on a background thread and may not ask the WebView itself).
        currentPageUrl = url
        if (webView.url != url) webView.loadUrl(url)
    }

    /**
     * Patch 2.7 — the cursor's page helpers. 2.6 removed tap/scroll
     * with the old cursor; 2.7 brings them back for the rebuilt one.
     * All WebView methods, so main thread only.
     */

    /** Tap at a point on the page (px, in the WebView's coordinates) — what OK does at the cursor. */
    fun tapAt(tab: BrowserTab, xPx: Float, yPx: Float) {
        val webView = webViews[tab.id] ?: return
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, xPx, yPx, 0)
        val up = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, xPx, yPx, 0)
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    /** Scroll the page by a delta (px) — what happens at a cursor edge instead of it sticking. */
    fun scrollPage(tab: BrowserTab, dxPx: Float, dyPx: Float) {
        webViews[tab.id]?.scrollBy(dxPx.toInt(), dyPx.toInt())
    }

    /** The tag of the page's focused element ("" when none) — tells the cursor whether the user is typing. */
    fun activeElementTag(tab: BrowserTab, onResult: (String) -> Unit) {
        val webView = webViews[tab.id] ?: return
        webView.evaluateJavascript(
            "(function(){var el=document.activeElement;return el?el.tagName:'';})()",
            { value -> onResult(value?.trim('"') ?: "") },
        )
    }

    /** Blur whatever input the page has focused, so the keyboard stays down. */
    fun blurActiveElement(tab: BrowserTab) {
        val webView = webViews[tab.id] ?: return
        webView.evaluateJavascript(
            "if(document.activeElement)document.activeElement.blur()",
            null,
        )
    }

    fun goBack(tab: BrowserTab): Boolean {
        val webView = webViews[tab.id] ?: return false
        return if (webView.canGoBack()) {
            webView.goBack()
            true
        } else false
    }

    fun goForward(tab: BrowserTab): Boolean {
        val webView = webViews[tab.id] ?: return false
        return if (webView.canGoForward()) {
            webView.goForward()
            true
        } else false
    }

    fun reload(tab: BrowserTab) {
        webViews[tab.id]?.reload()
    }

    fun canGoBack(tab: BrowserTab): Boolean = webViews[tab.id]?.canGoBack() == true

    /** Drop a tab's WebView when the tab closes. */
    fun destroyTab(tabId: String) {
        webViews.remove(tabId)?.destroy()
    }

    fun destroyAll() {
        webViews.values.forEach { it.destroy() }
        webViews.clear()
    }
}

/**
 * Shows the active tab's WebView, filling the available space.
 * When the active tab changes, the previous WebView is detached and the
 * new one is attached — no reload, the page stays as it was.
 */
@Composable
fun OrbitWebViewContainer(
    host: OrbitWebViewHost,
    activeTab: BrowserTab,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> FrameLayout(ctx) },
        update = { frame ->
            val webView = host.webViewFor(activeTab)
            if (webView.parent !== frame) {
                (webView.parent as? ViewGroup)?.removeView(webView)
                frame.removeAllViews()
                frame.addView(webView)
            }
        },
    )
}
