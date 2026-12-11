package dev.garden.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet

@Composable
fun GlassSheet(
    title: String,
    backdrop: GlassBackdrop,
    dismiss: () -> Unit,
    visible: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    ProvideGlassBackdrop(backdrop) {
        // The library owns its modal window, drag dismissal, one Back handler and the system insets.
        GlasmioBottomSheet(
            onDismissRequest = dismiss,
            visible = visible,
            fitContent = true,
            title = title,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                content()
            }
        }
    }
}
