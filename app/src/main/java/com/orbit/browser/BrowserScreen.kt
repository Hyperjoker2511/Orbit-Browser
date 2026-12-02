package com.orbit.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Orbit's main screen (Patch 1) — Zephium's layout, rebuilt for TV.
 *
 * Patch 2.2 — Zephium navigation, for real this time. Zephium has NO top
 * toolbar: every control lives in the left sidebar, top to bottom —
 * back/forward/reload, address field, new-tab button, tab list. 0.2.1 kept
 * a full-width top address bar with 48dp buttons, and the TV test showed
 * the result: only the rail toggle and the search field were reachable,
 * new tab / close / reload could not be reached at all, and everything
 * was big. So the top bar is gone: the nav row, the address field (with
 * the Shield inside it, Zephium's tray), the new-tab button and the tabs
 * all live in the rail now, at Zephium sizes (32dp buttons, 18dp icons,
 * 40dp rows, 44dp field). D-pad first: every row and button is focusable,
 * Back retreats one level (see MainActivity).
 *
 * Patch 2.3 — the launch focus moved off the address field onto the
 * New tab row: 2.2 focused the field at launch, the on-screen keyboard
 * opened immediately and trapped the D-pad there, so New tab / close
 * could not be reached at all. The keyboard now opens only when the
 * user chooses the field. The crash catcher's report is read here and
 * shown on the start page.
 *
 * Patch 2.7 — the page cursor is BACK, Jio-browser style (see
 * PageCursor.kt). 2.6 removed it because the box "has its own system
 * cursor" — wrong: the box has no cursor in plain D-pad mode, and the
 * cursor the user meant is the Jio browser's own inbuilt one (round,
 * automatic on pages, D-pad moves it, OK clicks, top chrome stays
 * D-pad). 2.5's cursor was that same idea with the wrong execution
 * (laggy + crashed), so 2.7 rebuilds it: position in local remember
 * state, moved through an offset lambda (no recomposition, no lag),
 * one FocusRequester on the page Box, no ViewModel flows, no
 * mode-driver LaunchedEffect (the two 2.5 failure modes). Right from
 * the rail enters the page with the cursor centred; Left at the left
 * edge leaves for the rail; at any other edge the page scrolls.
 * Back is still a layered escape (MainActivity): page → rail →
 * history → exit.
 *
 * @param newTabFocusRequester owned by MainActivity, so its Back
 * hierarchy can move focus to the New tab row from a web page.
 */
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    webViewHost: OrbitWebViewHost,
    newTabFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val darkTheme by viewModel.darkTheme.collectAsState()
    val canGoBack by viewModel.canGoBack.collectAsState()
    val canGoForward by viewModel.canGoForward.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val blockedCount by viewModel.blockedCount.collectAsState()
    val siteBlocked by viewModel.siteBlocked.collectAsState()
    val railCollapsed by viewModel.railCollapsed.collectAsState()
    val shieldsPanelOpen by viewModel.shieldsPanelOpen.collectAsState()
    val activeTab = tabs.firstOrNull { it.id == activeTabId }
    val currentHost = viewModel.currentHost()
    val siteBlockedCount = siteBlocked[currentHost] ?: 0
    val shieldsEnabled = currentHost.isEmpty() || viewModel.isShieldsEnabled(currentHost)
    // Whether D-pad focus is currently in the rail (the chrome) or
    // out in the page — MainActivity's Back hierarchy reads this.
    val focusInRail by viewModel.focusInRail.collectAsState()

    // Patch 2.3 — the crash catcher's report, read once at launch. Shown
    // on the start page until the user dismisses it (which clears the
    // stored files); null when the last run ended cleanly.
    val context = LocalContext.current
    val lastCrash = remember { CrashCatcher.readLastCrash(context.filesDir) }
    var crashDismissed by remember { mutableStateOf(false) }
    val crashToShow = if (crashDismissed) null else lastCrash

    // Patch 2.1 — TV safe area: TVs crop the picture edges (overscan), so
    // on a TV the whole layout sits inside a margin; phones keep edge to edge.
    val isTv = LocalContext.current.isTv()
    val safeMargin = if (isTv) OrbitTokens.TV_SAFE_MARGIN_DP.dp else 0.dp

    // Patch 2.3 — D-pad starts on the New tab row, NOT the address
    // field: 2.2 focused the field at launch and the on-screen keyboard
    // opened immediately, trapping the D-pad there — New tab / close
    // could not be reached at all. The keyboard opens only when the
    // user chooses the field. Collapsing the rail moves focus to the
    // floating expand button; expanding it moves focus back to the
    // New tab row.
    val expandRequester = remember { FocusRequester() }
    LaunchedEffect(railCollapsed) {
        if (railCollapsed) expandRequester.requestFocus()
        else newTabFocusRequester.requestFocus()
    }

    // Patch 2.7 — the page cursor (Jio-browser style). Its state lives
    // HERE, in the composition — deliberately NOT in the ViewModel:
    // 2.5 pushed every move through StateFlows and the whole screen
    // recomposed on each arrow press (the lag). The position is read
    // only by PageCursor's offset lambda, so moving it re-lays-out a
    // tiny Canvas and never touches the WebView. Visibility follows
    // the page Box's focus: entering the page shows it, leaving the
    // page (Back, Left edge) hides it.
    val density = LocalDensity.current
    val pageFocusRequester = remember { FocusRequester() }
    var cursorVisible by remember { mutableStateOf(false) }
    var cursorPosition by remember { mutableStateOf(Offset.Zero) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    val cursorStepPx = with(density) { CURSOR_STEP_DP.dp.toPx() }
    val cursorRadiusPx = with(density) { (CURSOR_SIZE_DP.dp / 2).toPx() }

    // Patch 2.7 — the page's keys, while the cursor is showing. One
    // handler, on the page Box: arrows move the cursor (and scroll the
    // page at an edge), OK taps where it points, Left at the left edge
    // leaves for the rail. The handler consumes what it handles, so
    // the WebView never sees the arrows — no focus jumping between
    // page elements, which is what 2.6 left the user with.
    fun handlePageKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val tab = viewModel.activeTab() ?: return false
        when (event.key) {
            Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {
                val (next, hitEdge) = CursorMath.move(
                    cursorPosition, event.key, cursorStepPx, pageSize, cursorRadiusPx,
                )
                if (event.key == Key.DirectionLeft && hitEdge) {
                    // Left edge: leave the page for the rail (D-pad chrome).
                    newTabFocusRequester.requestFocus()
                    return true
                }
                if (hitEdge) {
                    // At an edge the page scrolls instead of the cursor
                    // sticking in the corner (Jio's cursor sticks — Orbit scrolls).
                    val (dx, dy) = CursorMath.scrollFor(event.key, cursorStepPx)
                    webViewHost.scrollPage(tab, dx, dy)
                } else {
                    cursorPosition = next
                }
                return true
            }
            Key.DirectionCenter, Key.Enter -> {
                webViewHost.tapAt(tab, cursorPosition.x, cursorPosition.y)
                // Keep the arrows on the cursor — unless the tap landed
                // in a text field, in which case the user is typing and
                // the arrows belong to the field.
                webViewHost.activeElementTag(tab) { tag ->
                    if (tag !in listOf("INPUT", "TEXTAREA", "SELECT")) {
                        pageFocusRequester.requestFocus()
                    }
                }
                return true
            }
            else -> return false
        }
    }

    Row(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(safeMargin)
            // Patch 2.7 — Right from the rail enters the page with
            // the cursor: centre it and give the page Box focus. The
            // WebView itself is NOT focused any more (2.6 focused it
            // and the arrows just scrolled, with nothing visible to
            // follow); the cursor is the pointer, Jio-browser style.
            // Only for web pages: on the start page Right goes to the
            // speed-dial tiles by normal focus search.
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (event.key != Key.DirectionRight) return@onKeyEvent false
                val tab = viewModel.activeTab() ?: return@onKeyEvent false
                if (UrlUtils.isStartPage(tab.url)) return@onKeyEvent false
                if (!viewModel.focusInRail.value) return@onKeyEvent false
                if (pageSize.width > 0) cursorPosition = CursorMath.centre(pageSize)
                pageFocusRequester.requestFocus()
                true
            },
    ) {
        // ---- Left rail (Zephium sidebar): ALL the chrome now lives here.
        // Patch 2: collapsible (Zen Compact Mode, TV version). The rail
        // slides out to the left and fades — transform + opacity only —
        // leaving the page full-screen. Back expands it again (MainActivity).
        // ----
        AnimatedVisibility(
            visible = !railCollapsed,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .width(OrbitTokens.RAIL_WIDTH_DP.dp)
                    .fillMaxHeight()
                    .background(orbitChromeColor(darkTheme))
                    .padding(12.dp)
                    // Patch 2.2 — MainActivity's Back hierarchy needs to
                    // know whether focus is in the chrome or in the page.
                    .onFocusChanged { viewModel.setFocusInRail(it.hasFocus) },
            ) {
                // Wordmark + theme toggle.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Text(
                        text = "Orbit",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    NavButton(
                        icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = if (darkTheme) "Switch to light" else "Switch to dark",
                        onClick = { viewModel.toggleTheme() },
                    )
                }
                // Nav row (Zephium's SidebarHeader): back, forward, reload,
                // then the rail toggle at the far end.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    NavButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        enabled = canGoBack,
                        onClick = { activeTab?.let { webViewHost.goBack(it) } },
                    )
                    NavButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        enabled = canGoForward,
                        onClick = { activeTab?.let { webViewHost.goForward(it) } },
                    )
                    NavButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Reload",
                        enabled = activeTab != null && !UrlUtils.isStartPage(activeTab.url),
                        onClick = { activeTab?.let { webViewHost.reload(it) } },
                    )
                    Spacer(Modifier.weight(1f))
                    NavButton(
                        icon = Icons.Filled.ChevronLeft,
                        contentDescription = "Hide sidebar",
                        onClick = { viewModel.toggleRail() },
                    )
                }
                // Address field (Zephium's AddressField), with the Shield
                // riding inside its right end (Zephium's tray).
                AddressField(
                    activeTab = activeTab,
                    darkTheme = darkTheme,
                    siteBlockedCount = siteBlockedCount,
                    shieldsEnabled = shieldsEnabled,
                    onShieldClick = { viewModel.openShieldsPanel() },
                    onNavigate = { input ->
                        val tab = activeTab ?: return@AddressField
                        val url = UrlUtils.resolveInput(input)
                        viewModel.navigateActive(url)
                        webViewHost.loadUrl(tab, url)
                    },
                )
                Spacer(Modifier.height(8.dp))
                // New tab (Zephium's SpaceBar +): at the TOP of the tab
                // list, not the bottom — 0.2.1 buried it under every tab.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.newTab() }
                        .focusRequester(newTabFocusRequester)
                        .orbitFocusRing()
                        .padding(horizontal = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(OrbitTokens.NEW_TAB_BUTTON_DP.dp)
                            .clip(CircleShape)
                            .background(orbitRowActiveColor(darkTheme)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "New tab",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(OrbitTokens.NAV_ICON_DP.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "New tab",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Vertical tabs (Zephium's TabList).
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        TabRow(
                            tab = tab,
                            active = tab.id == activeTabId,
                            darkTheme = darkTheme,
                            onSelect = { viewModel.selectTab(tab.id) },
                            onClose = {
                                webViewHost.destroyTab(tab.id)
                                viewModel.closeTab(tab.id)
                            },
                        )
                    }
                }
            }
        }

        // ---- Main area: the page only. No top bar any more. ----
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (progress.coerceIn(0, 100)) / 100f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (activeTab == null) {
                        StartPage(
                            blockedCount = blockedCount,
                            lastCrash = crashToShow,
                            onDismissCrash = {
                                CrashCatcher.clear(context.filesDir)
                                crashDismissed = true
                            },
                            onOpenSite = { url ->
                                val tab = viewModel.activeTab() ?: return@StartPage
                                viewModel.navigateActive(url)
                                webViewHost.loadUrl(tab, url)
                            },
                        )
                    } else if (UrlUtils.isStartPage(activeTab.url)) {
                        StartPage(
                            blockedCount = blockedCount,
                            lastCrash = crashToShow,
                            onDismissCrash = {
                                CrashCatcher.clear(context.filesDir)
                                crashDismissed = true
                            },
                            onOpenSite = { url ->
                                viewModel.navigateActive(url)
                                webViewHost.loadUrl(activeTab, url)
                            },
                        )
                    } else {
                        // Patch 2.7 — the web page, with the cursor.
                        // The Box is the cursor's home: it holds focus
                        // (so the arrows reach handlePageKey), it
                        // reports its size (the cursor's bounds), and
                        // losing focus hides the cursor (Back, Left edge).
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { pageSize = it }
                                .focusable()
                                .focusRequester(pageFocusRequester)
                                .onFocusChanged { cursorVisible = it.hasFocus }
                                .onKeyEvent { event -> handlePageKey(event) },
                        ) {
                            OrbitWebViewContainer(
                                host = webViewHost,
                                activeTab = activeTab,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (cursorVisible) {
                                PageCursor(positionProvider = { cursorPosition })
                            }
                        }
                    }
                }
            }
            // Collapsed rail: the rail (and its toggle) is gone, so a
            // small floating button is the way back. Back also expands
            // the rail (MainActivity).
            if (railCollapsed) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(OrbitTokens.EXPAND_BUTTON_DP.dp)
                        .clip(CircleShape)
                        .background(orbitChromeColor(darkTheme))
                        .clickable { viewModel.setRailCollapsed(false) }
                        .focusRequester(expandRequester)
                        .orbitFocusRing(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "Show sidebar",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // ---- Shields panel (Patch 2): per-site controls for the current site. ----
        if (shieldsPanelOpen) {
            ShieldsPanel(
                host = currentHost,
                shieldsEnabled = shieldsEnabled,
                siteBlockedCount = siteBlockedCount,
                sessionBlockedCount = blockedCount,
                onToggle = { enabled ->
                    if (currentHost.isNotEmpty()) {
                        viewModel.setShieldsEnabled(currentHost, enabled)
                    }
                },
                onReload = {
                    viewModel.closeShieldsPanel()
                    activeTab?.let { webViewHost.reload(it) }
                },
                onDismiss = { viewModel.closeShieldsPanel() },
            )
        }
    }
}

/**
 * Patch 2.2 — a nav button at Zephium size (32dp, 18dp icon).
 *
 * Always focusable: a switched-off button is invisible to the D-pad
 * (Compose skips disabled controls in focus search), which is exactly
 * why 0.2.1's Back / Forward / Reload could not be reached on the start
 * page. "Unavailable" is a dim tint, never disabled — pressing a dimmed
 * button does nothing.
 */
@Composable
private fun NavButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Box(
        modifier = Modifier
            .size(OrbitTokens.NAV_BUTTON_DP.dp)
            .clip(CircleShape)
            .clickable { if (enabled) onClick() }
            .orbitFocusRing(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(OrbitTokens.NAV_ICON_DP.dp),
        )
    }
}

/**
 * Patch 2.2 — the address field, in the rail (Zephium's AddressField).
 * At rest it shows the site name only; while editing it shows the full
 * URL. The Shield rides inside the field's right end (Zephium's tray:
 * it acts on the page the field names), as its own focus stop.
 */
@Composable
private fun AddressField(
    activeTab: BrowserTab?,
    darkTheme: Boolean,
    siteBlockedCount: Int,
    shieldsEnabled: Boolean,
    onShieldClick: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    // Patch 2.3 — the field owns its own requester now: nothing focuses
    // it on launch any more (that opened the keyboard and trapped the
    // D-pad), so MainActivity no longer needs to reach it.
    val addressRequester = remember { FocusRequester() }
    // Patch 2.5 — hide the keyboard when the user presses Go: they are
    // done typing and the page is about to load, so the keyboard must
    // not linger over it.
    val keyboardController = LocalSoftwareKeyboardController.current
    // Keep the shown text in sync with the page: site name at rest, full
    // URL while editing.
    LaunchedEffect(activeTab?.url) {
        text = activeTab?.let {
            if (fieldFocused) UrlUtils.displayUrl(it.url) else UrlUtils.displayHost(it.url)
        } ?: ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("Search or enter an address", fontSize = 14.sp) },
        singleLine = true,
        // Zephium's field is a centred pill, not a rectangle (Patch 1.1).
        shape = RoundedCornerShape(50),
        textStyle = TextStyle(fontSize = 14.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = {
            keyboardController?.hide()
            onNavigate(text)
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = orbitAddressColor(darkTheme),
            unfocusedContainerColor = orbitAddressColor(darkTheme),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
        ),
        trailingIcon = {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onShieldClick)
                    .orbitFocusRing(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Shields",
                        tint = if (shieldsEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    if (siteBlockedCount > 0) {
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = siteBlockedCount.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        // Patch 2.1: the field's own focused border is transparent, so
        // the focus ring is the visible signal (see orbitFocusRing).
        modifier = Modifier
            .fillMaxWidth()
            .height(OrbitTokens.ADDRESS_FIELD_HEIGHT_DP.dp)
            .focusRequester(addressRequester)
            .onFocusChanged { state ->
                fieldFocused = state.isFocused
                text = activeTab?.let {
                    if (state.isFocused) UrlUtils.displayUrl(it.url)
                    else UrlUtils.displayHost(it.url)
                } ?: ""
            }
            .orbitFocusRing(RoundedCornerShape(50)),
    )
}

/**
 * Shields panel (Patch 2) — the per-site controls for the page showing.
 * Shows the site, whether Shields are on for it, how many ads/trackers
 * were blocked on this site (and this session), and a reload so a toggle
 * takes effect immediately. Honest wording: list-based blocking of known
 * ads & trackers, not "all ads".
 */
@Composable
private fun ShieldsPanel(
    host: String,
    shieldsEnabled: Boolean,
    siteBlockedCount: Int,
    sessionBlockedCount: Int,
    onToggle: (Boolean) -> Unit,
    onReload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (host.isEmpty()) "Shields" else "Shields for $host",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (shieldsEnabled) "Shields on" else "Shields off",
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = shieldsEnabled,
                        onCheckedChange = onToggle,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Ads & trackers blocked on this site: $siteBlockedCount",
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Blocked this session: $sessionBlockedCount",
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Blocks known ads & trackers from a list " +
                        "drawn from EasyList, EasyPrivacy and uBlock. " +
                        "Turning Shields off for a site also turns off " +
                        "HTTPS upgrade for that site.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onReload) {
                Text("Reload page")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun TabRow(
    tab: BrowserTab,
    active: Boolean,
    darkTheme: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    // Patch 2.2 — the close button appears only while the row (or the
    // button itself) has focus, Zephium-style. Moving through tabs is
    // one stop per row instead of two, and the row stays 40dp tall.
    // NOTE: hasFocus, not isFocused — when focus moves onto the close
    // button the row itself is no longer "focused" but still has focus,
    // and the button must stay visible.
    var rowHasFocus by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(OrbitTokens.TAB_ROW_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) orbitRowActiveColor(darkTheme) else Color.Transparent)
            .clickable(onClick = onSelect)
            .onFocusChanged { rowHasFocus = it.hasFocus }
            .orbitFocusRing(RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
    ) {
        Text(
            text = tab.title,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (rowHasFocus) {
            Box(
                modifier = Modifier
                    .size(OrbitTokens.NAV_BUTTON_DP.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .orbitFocusRing(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close tab",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
