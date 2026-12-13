package dev.garden.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition

// Keep the app's screen-level API, but let Glasmio own source recording and optics.
// A page records its content before drawing overlays. Cards within that source sample only
// the separate ambient source; asking a card to sample its own layer would create a cycle.
typealias GlassBackdrop = LayerBackdrop

@Composable
fun rememberGlassBackdrop(): GlassBackdrop = rememberLayerBackdrop()

fun Modifier.recordGlassBackdrop(backdrop: GlassBackdrop): Modifier =
    glassBackdropSource(backdrop).trackBackdropPosition(backdrop)

@Composable
internal fun ProvideGlassBackdrop(backdrop: GlassBackdrop?, content: @Composable () -> Unit) {
    GlasmioBackdropProvider(backdrop ?: emptyBackdrop(), content)
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = null,
    shape: Shape = ContinuousRoundedRectangle(28.dp),
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    GlassSurface(
        modifier = modifier,
        backdrop = backdrop ?: emptyBackdrop(),
        shape = shape,
        navigationSurfaceColor = when {
            selected -> colors.primaryContainer.copy(alpha = .82f)
            backdrop == null -> colors.surfaceContainerHigh
            shape == CircleShape -> Color.Transparent
            else -> null
        },
        sampleBackdrop = backdrop != null,
        onClick = onClick,
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = null,
    selected: Boolean = false,
) {
    GlassPanel(modifier.size(48.dp), backdrop, CircleShape, onClick, selected) {
        Icon(icon, description, Modifier.align(Alignment.Center).size(22.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    GlassPanel(
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { if (!enabled) disabled() },
        backdrop = backdrop,
        shape = ContinuousRoundedRectangle(20.dp),
        onClick = onClick.takeIf { enabled },
        selected = selected,
    ) {
        Text(text, Modifier.align(Alignment.Center).padding(horizontal = 18.dp, vertical = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            color = (if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                .copy(alpha = if (enabled) 1f else .38f))
    }
}

/** Ambient source remains wallpaper-aware; the AMOLED theme has no artificial glow. */
@Composable
fun LiquidBackdrop(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        drawRect(colors.background)
        if (colors.background != Color.Black) {
            val alpha = if (colors.background.luminance() < .5f) .08f else .045f
            drawRect(Brush.radialGradient(listOf(colors.primary.copy(alpha = alpha), Color.Transparent),
                center = Offset(size.width * .9f, size.height * .1f), radius = size.width.coerceAtLeast(1f)))
        }
    }
}
