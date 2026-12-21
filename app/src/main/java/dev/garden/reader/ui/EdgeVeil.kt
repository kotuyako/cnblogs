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
import androidx.compose.ui.graphics.luminance

/** Keep underlying articles sharp; only the floating controls sample their backdrop. */
@Composable
fun EdgeVeil(backdrop: GlassBackdrop, top: Boolean, modifier: Modifier = Modifier) {
    val alpha = if (MaterialTheme.colorScheme.background.luminance() < .5f) .32f else .09f
    Box(modifier.background(Brush.verticalGradient(
        0f to Color.Black.copy(alpha=alpha),
        .45f to Color.Black.copy(alpha=alpha*.52f),
        1f to Color.Transparent
    )))
}

@Composable
internal fun GestureBarVeil(backdrop: GlassBackdrop, modifier: Modifier) {
    // Leave gesture navigation transparent without a second blur pass.
}
