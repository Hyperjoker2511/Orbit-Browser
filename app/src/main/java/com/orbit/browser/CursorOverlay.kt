package com.orbit.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Patch 2.5 — the virtual cursor (TV Bro style).
 *
 * A stock WebView has no D-pad way to move between links, so on a page
 * the remote's arrows did nothing useful and there was no way to select
 * anything — the user was stuck and had to press Home to leave. Orbit
 * draws its own cursor over the page instead: arrows move it, OK taps
 * where it points (the tap is sent to the WebView as a touch, so links,
 * buttons and text fields all work), and at an edge the page scrolls
 * under it. The dot IS the focus indicator — there is no focus ring
 * around the whole page.
 *
 * The overlay owns D-pad input while it has focus. Left at the left
 * edge leaves the page for the rail. The keyboard is handled outside:
 * when it opens, cursor mode turns off (BrowserScreen) so keys reach
 * the page's text field; when it closes, the mode comes back.
 */
@Composable
fun CursorOverlay(
    viewModel: BrowserViewModel,
    webViewHost: OrbitWebViewHost,
    activeTab: BrowserTab,
    cursorRequester: FocusRequester,
    newTabFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val position by viewModel.cursorPosition.collectAsState()
    val density = LocalDensity.current
    val stepPx = with(density) { OrbitTokens.CURSOR_STEP_DP.dp.toPx() }
    val dotRadiusPx = with(density) { 14.dp.toPx() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxX = constraints.maxWidth.toFloat()
        val maxY = constraints.maxHeight.toFloat()
        // Place the cursor in the middle of the page, and re-centre it
        // when the page changes (a tap on a link loads a new page).
        LaunchedEffect(activeTab.url) {
            viewModel.setCursorPosition(Offset(maxX / 2f, maxY / 2f))
        }
        val cursor = if (position == Offset.Zero) {
            Offset(maxX / 2f, maxY / 2f)
        } else {
            position
        }

        fun moveCursor(dx: Float, dy: Float) {
            val result = CursorMath.move(cursor, dx, dy, maxX, maxY)
            viewModel.setCursorPosition(result.position)
            if (result.scroll != Offset.Zero) {
                webViewHost.scrollPage(
                    activeTab,
                    result.scroll.x.roundToInt(),
                    result.scroll.y.roundToInt(),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(cursorRequester)
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> {
                            moveCursor(0f, -stepPx)
                            true
                        }
                        Key.DirectionDown -> {
                            moveCursor(0f, stepPx)
                            true
                        }
                        Key.DirectionLeft -> {
                            if (cursor.x <= stepPx) {
                                // At the left edge: leave the page, back
                                // to the rail (New tab row).
                                viewModel.setCursorMode(false)
                                newTabFocusRequester.requestFocus()
                            } else {
                                moveCursor(-stepPx, 0f)
                            }
                            true
                        }
                        Key.DirectionRight -> {
                            moveCursor(stepPx, 0f)
                            true
                        }
                        Key.DirectionCenter, Key.Enter -> {
                            webViewHost.tapAt(activeTab, cursor.x, cursor.y)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            // White dot, black rim: visible on light pages and dark ones.
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (cursor.x - dotRadiusPx).roundToInt(),
                            (cursor.y - dotRadiusPx).roundToInt(),
                        )
                    }
                    .size(28.dp)
                    .background(Color.White, CircleShape)
                    .border(2.dp, Color.Black, CircleShape),
            )
        }
    }
}

/** Pure cursor movement, so the unit test can drive it (Patch25Test). */
object CursorMath {

    data class MoveResult(val position: Offset, val scroll: Offset)

    /**
     * Move the cursor by (dx, dy) inside a (maxX, maxY) area.
     * Inside the area the cursor just moves. At an edge, pressing
     * further scrolls the page by the step instead — the cursor stays
     * clamped at the edge. That is how the user scrolls a page.
     */
    fun move(
        position: Offset,
        dx: Float,
        dy: Float,
        maxX: Float,
        maxY: Float,
    ): MoveResult {
        val newX = (position.x + dx).coerceIn(0f, maxX)
        val newY = (position.y + dy).coerceIn(0f, maxY)
        val scrollX = if (newX == position.x) dx else 0f
        val scrollY = if (newY == position.y) dy else 0f
        return MoveResult(Offset(newX, newY), Offset(scrollX, scrollY))
    }
}
