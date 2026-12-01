package com.orbit.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2.1 unit tests — TV safe area + compact sizes + visible focus.
 *
 * The 0.2.0 TV test (2026-12-01, video) showed the layout running past
 * both screen edges on the Jio box (overscan) with oversized base sizes,
 * and no visible D-pad focus anywhere. These tests lock the fixed sizes
 * so a later patch cannot silently grow them back.
 */
class Patch21Test {

    @Test
    fun `TV safe margin is large enough to survive overscan`() {
        // TVs crop roughly 5% per edge; 28dp clears it on a 1080p TV.
        assertEquals(28, OrbitTokens.TV_SAFE_MARGIN_DP)
        assertTrue(OrbitTokens.TV_SAFE_MARGIN_DP > 0)
    }

    @Test
    fun `rail fits inside the safe area`() {
        // 248dp rail + 28dp margin overflowed the screen; 200dp fits.
        assertEquals(200, OrbitTokens.RAIL_WIDTH_DP)
        assertTrue(OrbitTokens.RAIL_WIDTH_DP < 248)
    }

    @Test
    fun `start page clock and tiles are compact`() {
        // 64sp clock and 80dp tiles were huge on the TV.
        assertEquals(48, OrbitTokens.START_CLOCK_SP)
        assertTrue(OrbitTokens.START_CLOCK_SP < 64)
        assertEquals(64, OrbitTokens.SPEED_DIAL_TILE_DP)
        assertTrue(OrbitTokens.SPEED_DIAL_TILE_DP < 80)
    }
}
