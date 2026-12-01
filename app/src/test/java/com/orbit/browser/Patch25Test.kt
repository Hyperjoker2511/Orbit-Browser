package com.orbit.browser

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2.5 — the virtual cursor. The movement math is pure (CursorMath)
 * so it runs on the JVM; the ViewModel state is plain StateFlows.
 * The overlay itself and the WebView tap/scroll need a device, so the
 * box test proves them (move, edge scroll, OK tap, Back escape).
 */
class Patch25Test {

    @Test
    fun `cursor mode is off by default`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.cursorMode.value)
    }

    @Test
    fun `setCursorMode toggles the mode`() {
        val viewModel = BrowserViewModel()
        viewModel.setCursorMode(true)
        assertTrue(viewModel.cursorMode.value)
        viewModel.setCursorMode(false)
        assertFalse(viewModel.cursorMode.value)
    }

    @Test
    fun `setCursorPosition stores the position`() {
        val viewModel = BrowserViewModel()
        viewModel.setCursorPosition(Offset(100f, 200f))
        assertEquals(Offset(100f, 200f), viewModel.cursorPosition.value)
    }

    @Test
    fun `cursor moves freely inside the area with no scroll`() {
        val result = CursorMath.move(
            position = Offset(100f, 100f),
            dx = 48f, dy = 48f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(148f, 148f), result.position)
        assertEquals(Offset.Zero, result.scroll)
    }

    @Test
    fun `cursor clamps at the right edge and scrolls instead`() {
        val result = CursorMath.move(
            position = Offset(1000f, 100f),
            dx = 48f, dy = 0f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(1000f, 100f), result.position)
        assertEquals(Offset(48f, 0f), result.scroll)
    }

    @Test
    fun `cursor clamps at the left edge and scrolls instead`() {
        val result = CursorMath.move(
            position = Offset(0f, 100f),
            dx = -48f, dy = 0f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(0f, 100f), result.position)
        assertEquals(Offset(-48f, 0f), result.scroll)
    }

    @Test
    fun `cursor clamps at the bottom edge and scrolls down`() {
        val result = CursorMath.move(
            position = Offset(100f, 500f),
            dx = 0f, dy = 48f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(100f, 500f), result.position)
        assertEquals(Offset(0f, 48f), result.scroll)
    }

    @Test
    fun `moving away from an edge does not scroll`() {
        val result = CursorMath.move(
            position = Offset(1000f, 100f),
            dx = -48f, dy = 0f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(952f, 100f), result.position)
        assertEquals(Offset.Zero, result.scroll)
    }

    @Test
    fun `a diagonal move at a corner scrolls both ways`() {
        val result = CursorMath.move(
            position = Offset(1000f, 500f),
            dx = 48f, dy = 48f,
            maxX = 1000f, maxY = 500f,
        )
        assertEquals(Offset(1000f, 500f), result.position)
        assertEquals(Offset(48f, 48f), result.scroll)
    }
}
