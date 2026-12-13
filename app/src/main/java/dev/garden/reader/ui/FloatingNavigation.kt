package dev.garden.reader.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.CompactBottomControlSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

private val gardenTabs = listOf(
    GlasmioTabItem(0, "首页", SfSymbol.House),
    GlasmioTabItem(1, "新闻", SfSymbol.SquareStack),
    GlasmioTabItem(2, "闪存", SfSymbol.Star),
    GlasmioTabItem(3, "博问", SfSymbol.Heart),
    GlasmioTabItem(4, "我的", SfSymbol.PersonFilled),
)

// Keep the application's own Material vectors; the semantic symbol names are only keys.
private val gardenTabIcons = GlasmioIconResolver { name ->
    when (name) {
        SfSymbol.House.systemName -> Icons.AutoMirrored.Outlined.MenuBook
        SfSymbol.SquareStack.systemName -> Icons.Outlined.Newspaper
        SfSymbol.Star.systemName -> Icons.Outlined.StarOutline
        SfSymbol.Heart.systemName -> Icons.Outlined.HelpOutline
        SfSymbol.PersonFilled.systemName -> Icons.Outlined.PersonOutline
        else -> MaterialGlasmioIconResolver.resolve(name)
    }
}

@Composable
internal fun FloatingNavigation(destination: Int, select: (Int) -> Unit, backdrop: GlassBackdrop, modifier: Modifier) {
    // The screen owns scroll-driven visibility; Glasmio owns finger tracking, cancellation,
    // lens springs and tab semantics. Don't stack a competing gesture detector over the bar.
    val expanded = remember { mutableFloatStateOf(0f) }
    ProvideGlassBackdrop(backdrop) {
        GlasmioIconProvider(resolver = gardenTabIcons) {
            GlasmioNavigationBar(
                items = gardenTabs,
                selectedKey = destination,
                onSelected = select,
                onExpand = {},
                compactProgress = expanded,
                compactSize = CompactBottomControlSize,
                modifier = modifier.fillMaxWidth().testTag("garden-floating-navigation"),
            )
        }
    }
}
