package com.orbit.browser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester

/**
 * Orbit entry point (Patch 1).
 *
 * Back retreats one level, TV-style — Patch 2.2 follows Zephium's
 * Escape hierarchy (field blur → tool close → pane close → clear
 * selection): a collapsed rail comes back first, then the page's own
 * back, then focus moves from the page into the rail, and only
 * then does Back close the tab or leave the app. Before 2.2, Back from
 * a page with no history closed the tab outright — one wrong press
 * away from losing it, and on the start page it closed the tab too.
 * Patch 2.3: the focus step lands on the New tab row, not the address
 * field — focusing the field opens the keyboard, which trapped the
 * D-pad at launch in 2.2.
 * Patch 2.5: the order changed — Back leaves the page FIRST (cursor
 * off, page input blurred, focus to the rail), and only from the rail
 * does it go back in the page's history. Before 2.5, history came
 * first, so Back from a search landed on a page whose search box
 * autofocused and popped the keyboard, and there was no clean exit
 * except Home. Now it is a layered escape: page → rail → history →
 * close/exit.
 */
class MainActivity : ComponentActivity() {
    private lateinit var viewModel: BrowserViewModel
    private lateinit var webViewHost: OrbitWebViewHost

    /** Owned here so the Back hierarchy can focus the New tab row. */
    private var newTabFocusRequester: FocusRequester? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Patch 2.3 — the crash catcher goes in first: the box gives no
        // logs, so Orbit records its own crashes (see CrashCatcher).
        CrashCatcher.install(this)
        // Per-site Shields choices are persisted (Patch 2).
        viewModel = BrowserViewModel(SharedPrefsShieldsPrefs(this))
        webViewHost = OrbitWebViewHost(this, viewModel)

        // Open a link the user tapped in another app.
        intent?.data?.toString()?.let { url ->
            if (url.startsWith("http")) {
                viewModel.navigateActive(url)
            }
        }

        setContent {
            val darkTheme by viewModel.darkTheme.collectAsState()
            val host = remember { webViewHost }
            val newTabRequester = remember { FocusRequester() }
            SideEffect { newTabFocusRequester = newTabRequester }
            OrbitTheme(darkTheme = darkTheme) {
                BrowserScreen(
                    viewModel = viewModel,
                    webViewHost = host,
                    newTabFocusRequester = newTabRequester,
                )
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Patch 2: a collapsed rail is a level of its own — Back
                // brings the rail back before it goes back in the page.
                if (viewModel.railCollapsed.value) {
                    viewModel.setRailCollapsed(false)
                    return
                }
                // Patch 2.5 — the layered escape (TV browsers): Back
                // leaves the page FIRST, before it goes back in the
                // page's history. Before 2.5, history came first, so
                // Back from a search landed on a page whose search box
                // autofocused and popped the keyboard — and there was
                // no clean way out except Home. Now: page → rail →
                // history → close/exit.
                val tab = viewModel.activeTab()
                if (!viewModel.focusInRail.value) {
                    viewModel.setCursorMode(false)
                    if (tab != null) webViewHost.blurActiveElement(tab)
                    newTabFocusRequester?.requestFocus()
                    return
                }
                if (tab != null && !UrlUtils.isStartPage(tab.url) && webViewHost.canGoBack(tab)) {
                    webViewHost.goBack(tab)
                    return
                }
                if ((viewModel.tabs.value.size) > 1 && tab != null) {
                    webViewHost.destroyTab(tab.id)
                    viewModel.closeTab(tab.id)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onDestroy() {
        webViewHost.destroyAll()
        super.onDestroy()
    }
}
