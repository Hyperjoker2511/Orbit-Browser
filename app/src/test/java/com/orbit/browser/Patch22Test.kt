package com.orbit.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2.2 unit tests — Zephium navigation in the rail.
 *
 * The 0.2.1 TV test (2026-12-01) showed the top address bar's 48dp
 * buttons were too big and its Back / Forward / Reload could not be
 * reached at all (disabled = skipped by D-pad focus), new tab was
 * buried at the bottom of the rail, and there was no way back from a
 * web page to the chrome. These tests lock the Zephium sizes and the
 * new focus/Back behaviour so a later patch cannot silently regress them.
 */
class Patch22Test {

    @Test
    fun `nav buttons are Zephium size, not 48dp`() {
        // Zephium: 28px buttons, 16px icons; Orbit uses 32dp/18dp so
        // they still read from the couch. 48dp was the 0.2.1 complaint.
        assertEquals(32, OrbitTokens.NAV_BUTTON_DP)
        assertEquals(18, OrbitTokens.NAV_ICON_DP)
        assertTrue(OrbitTokens.NAV_BUTTON_DP < 48)
    }

    @Test
    fun `tab rows are one stop and Zephium height`() {
        // Zephium rows are 36px; 40dp keeps one stop per row at TV size.
        assertEquals(40, OrbitTokens.TAB_ROW_HEIGHT_DP)
        assertTrue(OrbitTokens.TAB_ROW_HEIGHT_DP <= 40)
    }

    @Test
    fun `address field is compact`() {
        // Zephium's field is 34px; 44dp is the TV-readable compromise,
        // still well under the 64dp top bar it replaces.
        assertEquals(44, OrbitTokens.ADDRESS_FIELD_HEIGHT_DP)
        assertTrue(OrbitTokens.ADDRESS_FIELD_HEIGHT_DP < 56)
    }

    @Test
    fun `new tab button is Zephium size`() {
        // Zephium's new-tab button is a 30px circle at the top of the
        // tab list; Orbit's is 32dp, at the top of the rail.
        assertEquals(32, OrbitTokens.NEW_TAB_BUTTON_DP)
    }

    @Test
    fun `displayHost shows the site name only`() {
        assertEquals("example.com", UrlUtils.displayHost("https://www.example.com/some/page"))
        assertEquals("example.com", UrlUtils.displayHost("https://example.com"))
        assertEquals("sub.example.co.uk", UrlUtils.displayHost("http://sub.example.co.uk:8080/a"))
        assertEquals("", UrlUtils.displayHost(UrlUtils.START_PAGE))
    }

    @Test
    fun `focusInRail starts false and can be set`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.focusInRail.value)
        viewModel.setFocusInRail(true)
        assertTrue(viewModel.focusInRail.value)
        viewModel.setFocusInRail(false)
        assertFalse(viewModel.focusInRail.value)
    }
}
