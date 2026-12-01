package com.orbit.browser

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration

/**
 * True when the device reports itself as a television (leanback UI mode).
 * Used for the TV safe-area margin (Patch 2.1): TVs crop the edges of the
 * picture (overscan), so TV layouts keep a margin; phones do not crop.
 */
fun Context.isTv(): Boolean {
    val uiMode = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}
