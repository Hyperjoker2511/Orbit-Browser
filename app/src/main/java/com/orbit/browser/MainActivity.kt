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
                val tab = viewModel.activeTab()
                if (tab != null && !UrlUtils.isStartPage(tab.url) && webViewHost.canGoBack(tab)) {
                    webViewHost.goBack(tab)
                    return
                }
                // Patch 2.3: focus is out in the page — bring it back to
                // the chrome (the New tab row) instead of closing the tab.
                // The address field is one Up press away; focusing it
                // directly would open the keyboard.
                if (!viewModel.focusInRail.value) {
                    newTabFocusRequester?.requestFocus()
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
