package dev.garden.reader.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.ui.GlasmioScrollableTabRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl

@Composable
internal fun GlassSegments(
    labels: List<String>,
    selected: Int,
    select: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
) {
    if (labels.isEmpty()) return
    val items = remember(labels) { labels.mapIndexed { index, label -> index to label } }
    ProvideGlassBackdrop(backdrop) {
    if (scrollable) {
        // Feed labels are intentionally not squeezed into equal cells on narrow devices.
        GlassPanel(modifier, backdrop, CircleShape) {
            GlasmioScrollableTabRow(
                items = items,
                selected = selected,
                onSelected = select,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    } else {
        GlassPanel(modifier, backdrop, CircleShape) {
            GlasmioSegmentedControl(
                items = items,
                selected = selected.takeIf { it in labels.indices },
                onSelected = select,
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
            )
        }
    }
    }
}
