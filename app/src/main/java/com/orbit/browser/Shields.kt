package com.orbit.browser

import android.content.Context
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Orbit Shields (Patch 2) — Brave-style list-based ad/tracker blocking.
 *
 * How it works: the WebView asks [ShieldsEngine.shouldBlock] for every
 * subresource request (see [OrbitWebViewHost]). A blocked request gets an
 * empty response, so the ad/tracker never loads and never phones home.
 * The main frame is NEVER blocked — only subresources — so a page itself
 * always loads.
 *
 * Honest scope: this is a curated host + pattern list drawn from the
 * well-known EasyList / EasyPrivacy / uBlock filter lists — the same
 * sources Brave's blocker compiles in. It is NOT the full EasyList
 * (tens of thousands of rules, including element hiding, which a WebView
 * cannot do). What it blocks: known ad servers, analytics, trackers and
 * the ad servers behind most video ads (DoubleClick, Google syndication).
 * What it does not block: ads served from the same host as the content
 * (e.g. YouTube in-stream ads come from googlevideo.com, the same host
 * as the video itself — blocking that host would break playback).
 * The UI says "Ads & trackers blocked", never "all ads blocked".
 *
 * HTTPS upgrade: main-frame http:// navigations are retried as https://
 * (Brave's HTTPS-Only behaviour, best-effort). If the https version fails
 * to load, Orbit falls back to the original http:// URL once, so a site
 * without https still opens.
 */

/** A request is blocked when its host matches, or its URL contains a pattern. */
object ShieldsEngine {

    /**
     * Known ad / analytics / tracker hosts. A request is blocked when its
     * host equals one of these, or is a subdomain of one (ends with ".<host>").
     * The site itself is never in this list: google.com, youtube.com,
     * googlevideo.com (YouTube playback) and facebook.com (the site) are
     * deliberately NOT here — only their ad/tracking endpoints are.
     */
    private val BLOCKED_HOSTS = setOf(
        // Google ads + analytics + tag manager.
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adservice.google.com",
        "ads.google.com",
        "ads.youtube.com",
        "2mdn.net",
        // Meta (ad + pixel endpoints only — facebook.com itself is not blocked).
        "facebook.net",
        // Amazon ads.
        "amazon-adsystem.com",
        "advertising.amazon.com",
        "ads.amazon.com",
        // Microsoft.
        "clarity.ms",
        "bat.bing.com",
        "ads.microsoft.com",
        // X / Twitter.
        "analytics.twitter.com",
        "ads-api.twitter.com",
        "ads.twitter.com",
        // TikTok.
        "analytics.tiktok.com",
        "ads.tiktok.com",
        // Yahoo.
        "ads.yahoo.com",
        // Other analytics / session recorders / A-B testing.
        "hotjar.com",
        "mixpanel.com",
        "segment.com",
        "amplitude.com",
        "scorecardresearch.com",
        "quantserve.com",
        "optimizely.com",
        "vwo.com",
        "crazyegg.com",
        "inspectlet.com",
        "mouseflow.com",
        "luckyorange.com",
        "fullstory.com",
        "logrocket.com",
        "newrelic.com",
        "nr-data.net",
        "mc.yandex.ru",
        "hs-scripts.com",
        "hs-analytics.net",
        "krxd.net",
        "bluekai.com",
        // Ad exchanges / networks / video-ad servers.
        "outbrain.com",
        "taboola.com",
        "criteo.com",
        "adnxs.com",
        "adsrvr.org",
        "moatads.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "openx.net",
        "pubmatic.com",
        "rubiconproject.com",
        "smartadserver.com",
        "adform.net",
        "adtechus.com",
        "serving-sys.com",
        "flashtalking.com",
        "mediamath.com",
        "sharethrough.com",
        "connexity.com",
        "lkqd.net",
        "spotxchange.com",
        "tremorhub.com",
        "adroll.com",
    )

    /**
     * URL substrings (lowercase) that mark a request as an ad/tracker even
     * when the host itself is not on the list (e.g. an ad path on a CDN).
     * Kept narrow on purpose: broad words like "/track" or "pixel" would
     * catch legitimate pages and files.
     */
    private val BLOCKED_PATTERNS = listOf(
        "/pagead/",
        "doubleclick",
        "googlesyndication",
        "/adservice",
        "adsystem",
        "/ads/",
        "adnxs",
        "adsrvr",
        "moatads",
        "/gtm.js",
        "/gtag/js",
        "/analytics.js",
        "facebook.com/tr",
        "/fbevents.js",
    )

    /** True when this URL is a known ad / tracker request. */
    fun shouldBlock(url: String): Boolean {
        val lower = url.lowercase()
        val host = hostOf(lower) ?: return false
        if (BLOCKED_HOSTS.any { host == it || host.endsWith(".$it") }) return true
        // "ads." subdomains are ad servers by convention (ads.example.org).
        if (host.startsWith("ads.")) return true
        return BLOCKED_PATTERNS.any { lower.contains(it) }
    }

    /** The host of a URL, lowercased, without port or user info — null if unparseable. */
    fun hostOf(url: String): String? {
        // Not a web URL (no scheme) — e.g. the internal "orbit:start" page.
        if (!url.contains("://")) return null
        return try {
            var rest = url.substringAfter("://", "")
            if (rest.isEmpty()) return null
            rest = rest.substringBefore('/')
            rest = rest.substringAfter('@') // strip user:pass@
            rest = rest.substringBefore(':') // strip :port
            val host = rest.trim().lowercase()
            if (host.isEmpty()) null else host
        } catch (e: Exception) {
            null
        }
    }

    /**
     * HTTPS upgrade for a main-frame navigation: "http://x" becomes
     * "https://x". Returns null for anything that is not an http:// URL
     * (https already, internal pages like orbit:start, other schemes).
     */
    fun upgradeToHttps(url: String): String? {
        if (url.startsWith("http://", ignoreCase = true)) {
            return "https://" + url.substring("http://".length)
        }
        return null
    }

    /** The empty response handed back for a blocked request. */
    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
}

/**
 * Per-site Shields on/off, persisted. Default is ON for every site; the
 * user turns Shields off for one site from the shield panel, and that
 * choice survives restarts. The per-site toggle also disables the HTTPS
 * upgrade for that site.
 */
interface ShieldsPrefs {
    fun isEnabled(host: String): Boolean
    fun setEnabled(host: String, enabled: Boolean)
}

/** In-memory prefs (tests, and the default when no storage is available). */
class InMemoryShieldsPrefs : ShieldsPrefs {
    private val disabled = mutableSetOf<String>()
    override fun isEnabled(host: String): Boolean = !disabled.contains(host)
    override fun setEnabled(host: String, enabled: Boolean) {
        if (enabled) disabled.remove(host) else disabled.add(host)
    }
}

/** SharedPreferences-backed prefs (the real app). */
class SharedPrefsShieldsPrefs(context: Context) : ShieldsPrefs {
    private val prefs = context.getSharedPreferences("orbit_shields", Context.MODE_PRIVATE)

    override fun isEnabled(host: String): Boolean = prefs.getBoolean(host, true)

    override fun setEnabled(host: String, enabled: Boolean) {
        prefs.edit().putBoolean(host, enabled).apply()
    }
}
