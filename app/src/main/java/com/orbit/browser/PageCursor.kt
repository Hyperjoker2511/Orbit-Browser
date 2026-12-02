package com.orbit.browser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Patch 2.7 — the page cursor, Jio-browser style.
 *
 * What the research found (2026-12-02): JioPages / JioSphere TV has an
 * INBUILT cursor — "use your android tv remote Dpad as a cursor to surf
 * any website easily" — a ROUND cursor that appears automatically on
 * pages, moved by the D-pad, OK clicks where it points; the top chrome
 * (search box etc.) stays D-pad focus navigation. That is the model
 * Orbit follows here. Jio's own cursor is buggy (users report it sticks
 * in corners and the app closes); Orbit does one thing better — at an
 * edge the page scrolls instead of the cursor sticking.
 *
 * Why this is NOT 2.5's cursor again: 2.5 moved its cursor through
 * ViewModel StateFlows (every move recomposed the screen — the lag on
 * the 2 GB box) and steered it with a mode-driver LaunchedEffect that
 * kept re-requesting focus (the prime suspect for the
 * IllegalStateException that crashed YouTube). This one does neither:
 * the position lives in a plain `remember` state in [BrowserScreen],
 * the cursor reads it only through an `offset` lambda (a deferred
 * read — moving the cursor re-lays-out a tiny Canvas, it never
 * recomposes the screen or the WebView), and focus is a single
 * FocusRequester on the page Box, requested once on entry (Right from
 * the rail) and once after a tap that did not land in a text field.
 * No flows, no mode driver, no focus loop.
 */

/** The cursor is a round dot, Jio-style: white fill, black rim. */
const val CURSOR_SIZE_DP = 28

/** One arrow press moves the cursor this far. */
const val CURSOR_STEP_DP = 48

/** The black rim around the white dot. */
const val CURSOR_RIM_DP = 2

/**
 * Pure cursor geometry — JVM-testable, no Android framework calls.
 * All distances are pixels; [marginPx] is the cursor radius, so the
 * whole dot stays on screen (the centre never gets closer to an edge
 * than its own radius).
 */
object CursorMath {

    /**
     * Move [position] one [stepPx] in [direction], clamped to [bounds]
     * (minus [marginPx] on every side). Returns the new position and
     * whether an edge was hit — i.e. the move was clamped, so the
     * caller should scroll the page in that direction instead.
     */
    fun move(
        position: Offset,
        direction: Key,
        stepPx: Float,
        bounds: IntSize,
        marginPx: Float,
    ): Pair<Offset, Boolean> {
        val next = when (direction) {
            Key.DirectionUp -> position.copy(y = position.y - stepPx)
            Key.DirectionDown -> position.copy(y = position.y + stepPx)
            Key.DirectionLeft -> position.copy(x = position.x - stepPx)
            Key.DirectionRight -> position.copy(x = position.x + stepPx)
            else -> position
        }
        val clamped = Offset(
            x = next.x.coerceIn(marginPx, (bounds.width - marginPx).toFloat()),
            y = next.y.coerceIn(marginPx, (bounds.height - marginPx).toFloat()),
        )
        return clamped to (clamped != next)
    }

    /** Scroll delta (px) for an edge hit in [direction]. */
    fun scrollFor(direction: Key, stepPx: Float): Pair<Float, Float> = when (direction) {
        Key.DirectionUp -> 0f to -stepPx
        Key.DirectionDown -> 0f to stepPx
        Key.DirectionLeft -> -stepPx to 0f
        Key.DirectionRight -> stepPx to 0f
        else -> 0f to 0f
    }

    /** The centre of [bounds] — where the cursor appears on entry. */
    fun centre(bounds: IntSize): Offset =
        Offset(bounds.width / 2f, bounds.height / 2f)
}

/**
 * The round cursor, drawn over the page.
 *
 * [positionProvider] is a lambda, not a value: the position is read
 * inside the `offset` lambda (layout phase), so moving the cursor
 * never recomposes anything — that deferred read is what keeps it
 * from lagging the way 2.5's did.
 */
@Composable
fun PageCursor(
    positionProvider: () -> Offset,
    modifier: Modifier = Modifier,
) {
    val radiusPx = with(LocalDensity.current) { (CURSOR_SIZE_DP.dp / 2).toPx() }
    Canvas(
        modifier = modifier
            .size(CURSOR_SIZE_DP.dp)
            .offset {
                val p = positionProvider()
                IntOffset(
                    (p.x - radiusPx).roundToInt(),
                    (p.y - radiusPx).roundToInt(),
                )
            },
    ) {
        drawCircle(color = Color.White, radius = size.minDimension / 2f)
        drawCircle(
            color = Color.Black,
            radius = size.minDimension / 2f - CURSOR_RIM_DP.dp.toPx() / 2,
            style = Stroke(width = CURSOR_RIM_DP.dp.toPx()),
        )
    }
}
