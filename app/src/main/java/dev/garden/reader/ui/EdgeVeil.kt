package dev.garden.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop

/** The gradient supplies contrast; the actual progressive filter is Glasmio's. */
@Composable
fun EdgeVeil(backdrop: GlassBackdrop, top: Boolean, modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.background
    val stops = if (top) listOf(tint.copy(alpha = .94f), tint.copy(alpha = .48f), Color.Transparent)
        else listOf(Color.Transparent, tint.copy(alpha = .45f), tint.copy(alpha = .94f))
    Box(modifier) {
        Box(Modifier.matchParentSize().progressiveBlurBackdrop(backdrop, active = true, alpha = { 1f },
            maxRadius = if (top) 12.dp else 7.dp, bottomEdge = !top))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(stops)))
    }
}

@Composable
internal fun GestureBarVeil(backdrop: GlassBackdrop, modifier: Modifier) {
    EdgeVeil(backdrop, false, modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
}
