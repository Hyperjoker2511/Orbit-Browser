package com.orbit.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2 unit tests — rail collapse state, Shields panel state, and
 * per-site blocked counts in the ViewModel.
 */
class BrowserViewModelTest {

    @Test
    fun `rail starts visible and toggles`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.railCollapsed.value)
        viewModel.toggleRail()
        assertTrue(viewModel.railCollapsed.value)
        viewModel.toggleRail()
        assertFalse(viewModel.railCollapsed.value)
    }

    @Test
    fun `setRailCollapsed sets the state directly`() {
        val viewModel = BrowserViewModel()
        viewModel.setRailCollapsed(true)
        assertTrue(viewModel.railCollapsed.value)
        viewModel.setRailCollapsed(false)
        assertFalse(viewModel.railCollapsed.value)
    }

    @Test
    fun `shields panel starts closed and opens`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.shieldsPanelOpen.value)
        viewModel.openShieldsPanel()
        assertTrue(viewModel.shieldsPanelOpen.value)
        viewModel.closeShieldsPanel()
        assertFalse(viewModel.shieldsPanelOpen.value)
    }

    @Test
    fun `blocked counts accumulate per site and in total`() {
        val viewModel = BrowserViewModel()
        assertEquals(0, viewModel.blockedCount.value)
        viewModel.addBlockedForSite("example.com")
        viewModel.addBlockedForSite("example.com")
        viewModel.addBlockedForSite("other.com")
        assertEquals(3, viewModel.blockedCount.value)
        assertEquals(2, viewModel.siteBlocked.value["example.com"])
        assertEquals(1, viewModel.siteBlocked.value["other.com"])
    }

    @Test
    fun `shields on by default per site, toggle sticks`() {
        val viewModel = BrowserViewModel()
        assertTrue(viewModel.isShieldsEnabled("example.com"))
        viewModel.setShieldsEnabled("example.com", false)
        assertFalse(viewModel.isShieldsEnabled("example.com"))
        assertTrue(viewModel.isShieldsEnabled("other.com"))
    }

    @Test
    fun `current host is empty on the start page`() {
        val viewModel = BrowserViewModel()
        assertEquals("", viewModel.currentHost())
        viewModel.navigateActive("https://www.example.com/page")
        assertEquals("www.example.com", viewModel.currentHost())
    }
}
