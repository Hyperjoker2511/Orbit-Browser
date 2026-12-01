package com.orbit.browser

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Patch 2.1 — visible D-pad focus. 0.2.0 had no focus indication anywhere:
 * the address field's focused border was transparent and no rail button,
 * tab row or speed-dial tile showed focus, so on a TV you could not tell
 * what you were navigating. A focused element gets a 3dp ring in the
 * theme's text colour (Zephium's rule: luminance carries state — white on
 * dark, ink on light). Border only, no layout change, transform-free.
 * Pass [color] when the surface is always dark (the start page sky) so the
 * ring stays visible in light theme too.
 */
fun Modifier.orbitFocusRing(
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color? = null,
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    val ringColor = color ?: MaterialTheme.colorScheme.onSurface
    onFocusChanged { isFocused = it.isFocused }
        .border(
            width = if (isFocused) 3.dp else 0.dp,
            color = if (isFocused) ringColor else Color.Transparent,
            shape = shape,
        )
}
