package com.orbit.browser

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * One browser tab (Patch 1 — basic tabs).
 * A tab remembers its URL and title; the page itself lives in the tab's
 * WebView (owned by the Activity, see [OrbitWebView]). Switching tabs
 * shows that tab's WebView without reloading it.
 */
data class BrowserTab(val id: String, val url: String, val title: String)

/**
 * Tab + navigation state for Orbit. Holds no Views — the WebViews live in
 * the Activity and report back through the setters below.
 *
 * Patch 2 adds: the rail-collapsed state (rail collapse), the Shields
 * panel state, and the per-site blocked counts. Per-site Shields on/off
 * lives in [ShieldsPrefs] (persisted); this class is the single reader
 * for it, so the WebView and the UI never disagree.
 */
class BrowserViewModel(
    private val shieldsPrefs: ShieldsPrefs = InMemoryShieldsPrefs(),
) {
    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    /** Navigation state of the active tab's WebView. */
    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _progress = MutableStateFlow(0)
    val progress: StateFlow<Int> = _progress.asStateFlow()

    /** Whether the UI is in dark theme (Zephium default is dark). */
    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    /**
     * Ads/trackers blocked in this session (the new-tab stat).
     * Real count only — 0 until Patch 2 (Shields) wires the blocker in.
     * Patch 2 increments this as requests are blocked.
     */
    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    fun addBlocked(count: Int) {
        _blockedCount.update { it + count }
    }

    /** Ads/trackers blocked on each site, by host (drives the shield panel). */
    private val _siteBlocked = MutableStateFlow<Map<String, Int>>(emptyMap())
    val siteBlocked: StateFlow<Map<String, Int>> = _siteBlocked.asStateFlow()

    /** One blocked request on a site: session total + that site's count. */
    fun addBlockedForSite(host: String) {
        _blockedCount.update { it + 1 }
        _siteBlocked.update { map -> map + (host to ((map[host] ?: 0) + 1)) }
    }

    /** Whether Shields are on for a site (default ON; the user can turn one site off). */
    fun isShieldsEnabled(host: String): Boolean = shieldsPrefs.isEnabled(host)

    fun setShieldsEnabled(host: String, enabled: Boolean) {
        shieldsPrefs.setEnabled(host, enabled)
    }

    /** The host of the active tab's page ("" on the start page). */
    fun currentHost(): String {
        val tab = activeTab() ?: return ""
        return ShieldsEngine.hostOf(tab.url) ?: ""
    }

    /** Rail collapse (Patch 2 — Zen Compact Mode, TV version). */
    private val _railCollapsed = MutableStateFlow(false)
    val railCollapsed: StateFlow<Boolean> = _railCollapsed.asStateFlow()

    fun toggleRail() {
        _railCollapsed.update { !it }
    }

    fun setRailCollapsed(collapsed: Boolean) {
        _railCollapsed.value = collapsed
    }

    /**
     * Patch 2.2 — whether D-pad focus is currently inside the rail (the
     * chrome) or out in the page. MainActivity's Back hierarchy reads
     * this: Back from the page focuses the address bar first instead of
     * closing the tab outright.
     */
    private val _focusInRail = MutableStateFlow(false)
    val focusInRail: StateFlow<Boolean> = _focusInRail.asStateFlow()

    fun setFocusInRail(inRail: Boolean) {
        _focusInRail.value = inRail
    }

    /**
     * Patch 2.5 — the virtual cursor (TV Bro style). A web page has no
     * D-pad way to move between links in a stock WebView, so Orbit
     * draws its own cursor over the page: arrows move it, OK taps
     * where it points, and it scrolls the page at the edges. The mode
     * is on while the user is working in the page, off while they are
     * in the chrome (rail) or on the start page. The position is in
     * pixels, in the page area's coordinates; Offset.Zero means "not
     * placed yet" and the overlay centres it.
     */
    private val _cursorMode = MutableStateFlow(false)
    val cursorMode: StateFlow<Boolean> = _cursorMode.asStateFlow()

    private val _cursorPosition = MutableStateFlow(Offset.Zero)
    val cursorPosition: StateFlow<Offset> = _cursorPosition.asStateFlow()

    fun setCursorMode(on: Boolean) {
        _cursorMode.value = on
    }

    fun setCursorPosition(position: Offset) {
        _cursorPosition.value = position
    }

    /** Whether the Shields panel (per-site controls) is open. */
    private val _shieldsPanelOpen = MutableStateFlow(false)
    val shieldsPanelOpen: StateFlow<Boolean> = _shieldsPanelOpen.asStateFlow()

    fun openShieldsPanel() {
        _shieldsPanelOpen.value = true
    }

    fun closeShieldsPanel() {
        _shieldsPanelOpen.value = false
    }

    init {
        newTab()
    }

    fun activeTab(): BrowserTab? {
        val id = _activeTabId.value ?: return null
        return _tabs.value.firstOrNull { it.id == id }
    }

    fun newTab() {
        val tab = BrowserTab(UUID.randomUUID().toString(), UrlUtils.START_PAGE, "New tab")
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        resetNavigationState()
    }

    fun selectTab(id: String) {
        if (_tabs.value.any { it.id == id }) {
            _activeTabId.value = id
            resetNavigationState()
        }
    }

    fun closeTab(id: String) {
        val list = _tabs.value
        if (list.size <= 1) {
            // Never close the last tab — open a fresh one instead.
            val tab = BrowserTab(UUID.randomUUID().toString(), UrlUtils.START_PAGE, "New tab")
            _tabs.value = listOf(tab)
            _activeTabId.value = tab.id
            resetNavigationState()
            return
        }
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val remaining = list - list[index]
        _tabs.value = remaining
        if (_activeTabId.value == id) {
            val next = remaining.getOrNull(index)?.id ?: remaining.last().id
            _activeTabId.value = next
            resetNavigationState()
        }
    }

    /** The active tab navigates to a new URL (address bar / link / speed dial). */
    fun navigateActive(url: String) {
        val id = _activeTabId.value ?: return
        _tabs.update { list ->
            list.map { if (it.id == id) it.copy(url = url) else it }
        }
    }

    fun setActiveTabTitle(title: String) {
        val tab = activeTab() ?: return
        val clean = title.ifBlank { UrlUtils.displayTitle(tab.url, null) }
        _tabs.update { list ->
            list.map { if (it.id == tab.id) it.copy(title = clean) else it }
        }
    }

    /** Called by the WebView when the active tab's page changes (links, redirects). */
    fun onPageUrlChanged(url: String) {
        val tab = activeTab() ?: return
        _tabs.update { list ->
            list.map { if (it.id == tab.id) it.copy(url = url) else it }
        }
    }

    fun toggleTheme() {
        _darkTheme.update { !it }
    }

    // Reported by the active tab's WebView.
    fun setNavigationState(canBack: Boolean, canForward: Boolean) {
        _canGoBack.value = canBack
        _canGoForward.value = canForward
    }

    fun setLoading(loading: Boolean, progress: Int) {
        _isLoading.value = loading
        _progress.value = progress
    }

    private fun resetNavigationState() {
        _canGoBack.value = false
        _canGoForward.value = false
        _isLoading.value = false
        _progress.value = 0
    }
}
