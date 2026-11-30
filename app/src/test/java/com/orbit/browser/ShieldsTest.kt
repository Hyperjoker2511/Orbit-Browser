package com.orbit.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2 unit tests — Shields blocking, HTTPS upgrade, per-site prefs.
 * The blocker must catch known ad/tracker hosts and never catch the
 * content hosts (YouTube playback must keep working).
 */
class ShieldsTest {

    @Test
    fun `blocks doubleclick`() {
        assertTrue(ShieldsEngine.shouldBlock("https://googleads.g.doubleclick.net/pagead/ads?x=1"))
        assertTrue(ShieldsEngine.shouldBlock("https://static.doubleclick.net/instream/ad_status.js"))
    }

    @Test
    fun `blocks googlesyndication`() {
        assertTrue(ShieldsEngine.shouldBlock("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(ShieldsEngine.shouldBlock("https://tpc.googlesyndication.com/simgad/123"))
    }

    @Test
    fun `blocks google analytics and tag manager`() {
        assertTrue(ShieldsEngine.shouldBlock("https://www.google-analytics.com/collect?v=1"))
        assertTrue(ShieldsEngine.shouldBlock("https://www.googletagmanager.com/gtm.js?id=GTM-1"))
        assertTrue(ShieldsEngine.shouldBlock("https://www.googletagmanager.com/gtag/js?id=G-1"))
    }

    @Test
    fun `blocks meta pixel`() {
        assertTrue(ShieldsEngine.shouldBlock("https://connect.facebook.net/en_US/fbevents.js"))
        assertTrue(ShieldsEngine.shouldBlock("https://www.facebook.com/tr?id=1&ev=PageView"))
    }

    @Test
    fun `blocks ad path patterns on other hosts`() {
        assertTrue(ShieldsEngine.shouldBlock("https://cdn.example.com/pagead/show_ads.js"))
        assertTrue(ShieldsEngine.shouldBlock("https://ads.example.org/banner.jpg"))
    }

    @Test
    fun `does not block ordinary sites`() {
        assertFalse(ShieldsEngine.shouldBlock("https://www.example.com/"))
        assertFalse(ShieldsEngine.shouldBlock("https://en.wikipedia.org/wiki/Orbit"))
        assertFalse(ShieldsEngine.shouldBlock("https://www.google.com/search?q=cats"))
    }

    @Test
    fun `does not block youtube playback hosts`() {
        // The video itself comes from googlevideo.com — blocking it would
        // break playback. YouTube's own pages are not ad hosts either.
        assertFalse(ShieldsEngine.shouldBlock("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(ShieldsEngine.shouldBlock("https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1"))
    }

    @Test
    fun `does not block facebook the site`() {
        assertFalse(ShieldsEngine.shouldBlock("https://www.facebook.com/someone/posts/1"))
    }

    @Test
    fun `host extraction strips port and user info`() {
        assertEquals("example.com", ShieldsEngine.hostOf("https://user:pass@example.com:8080/path"))
        assertEquals("sub.example.co.uk", ShieldsEngine.hostOf("http://sub.example.co.uk/"))
        assertNull(ShieldsEngine.hostOf(""))
    }

    @Test
    fun `http upgrades to https, https stays, internal pages stay`() {
        assertEquals(
            "https://example.com/page",
            ShieldsEngine.upgradeToHttps("http://example.com/page"),
        )
        assertNull(ShieldsEngine.upgradeToHttps("https://example.com/page"))
        assertNull(ShieldsEngine.upgradeToHttps(UrlUtils.START_PAGE))
        assertNull(ShieldsEngine.upgradeToHttps("about:blank"))
    }

    @Test
    fun `per-site prefs default on and remember off`() {
        val prefs = InMemoryShieldsPrefs()
        assertTrue(prefs.isEnabled("example.com"))
        prefs.setEnabled("example.com", false)
        assertFalse(prefs.isEnabled("example.com"))
        assertTrue(prefs.isEnabled("other.com"))
        prefs.setEnabled("example.com", true)
        assertTrue(prefs.isEnabled("example.com"))
    }
}
