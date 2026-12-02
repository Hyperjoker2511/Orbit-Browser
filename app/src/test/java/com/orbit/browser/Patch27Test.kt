package com.orbit.browser

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Patch 2.7 — the cursor's geometry. Pure [CursorMath]: moves by one
 * step, clamps to the page (minus the cursor's own radius, so the
 * whole dot stays visible), and reports an edge hit so the caller
 * scrolls the page instead of letting the cursor stick — Jio's cursor
 * sticks in corners; Orbit's scrolls.
 */
class Patch27Test {

    private val bounds = IntSize(1000, 800)
    private val step = 48f
    private val margin = 14f

    @Test
    fun `move right by one step`() {
        val (next, edge) = CursorMath.move(Offset(100f, 100f), Key.DirectionRight, step, bounds, margin)
        assertEquals(Offset(148f, 100f), next)
        assertFalse(edge)
    }

    @Test
    fun `move left by one step`() {
        val (next, edge) = CursorMath.move(Offset(100f, 100f), Key.DirectionLeft, step, bounds, margin)
        assertEquals(Offset(52f, 100f), next)
        assertFalse(edge)
    }

    @Test
    fun `move up and down by one step`() {
        val (up, upEdge) = CursorMath.move(Offset(100f, 100f), Key.DirectionUp, step, bounds, margin)
        assertEquals(Offset(100f, 52f), up)
        assertFalse(upEdge)
        val (down, downEdge) = CursorMath.move(Offset(100f, 100f), Key.DirectionDown, step, bounds, margin)
        assertEquals(Offset(100f, 148f), down)
        assertFalse(downEdge)
    }

    @Test
    fun `left edge clamps and reports an edge hit`() {
        val (next, edge) = CursorMath.move(Offset(10f, 100f), Key.DirectionLeft, step, bounds, margin)
        assertEquals(Offset(14f, 100f), next)
        assertTrue(edge)
    }

    @Test
    fun `right edge clamps and reports an edge hit`() {
        val (next, edge) = CursorMath.move(Offset(990f, 100f), Key.DirectionRight, step, bounds, margin)
        assertEquals(Offset(986f, 100f), next)
        assertTrue(edge)
    }

    @Test
    fun `top and bottom edges clamp and report an edge hit`() {
        val (top, topEdge) = CursorMath.move(Offset(100f, 10f), Key.DirectionUp, step, bounds, margin)
        assertEquals(Offset(100f, 14f), top)
        assertTrue(topEdge)
        val (bottom, bottomEdge) = CursorMath.move(Offset(100f, 780f), Key.DirectionDown, step, bounds, margin)
        assertEquals(Offset(100f, 786f), bottom)
        assertTrue(bottomEdge)
    }

    @Test
    fun `a non-direction key leaves the cursor where it is`() {
        val (next, edge) = CursorMath.move(Offset(100f, 100f), Key.A, step, bounds, margin)
        assertEquals(Offset(100f, 100f), next)
        assertFalse(edge)
    }

    @Test
    fun `centre is the middle of the page`() {
        assertEquals(Offset(500f, 400f), CursorMath.centre(bounds))
    }

    @Test
    fun `scroll deltas point the way the cursor was heading`() {
        assertEquals(0f to -48f, CursorMath.scrollFor(Key.DirectionUp, step))
        assertEquals(0f to 48f, CursorMath.scrollFor(Key.DirectionDown, step))
        assertEquals(-48f to 0f, CursorMath.scrollFor(Key.DirectionLeft, step))
        assertEquals(48f to 0f, CursorMath.scrollFor(Key.DirectionRight, step))
    }
}
