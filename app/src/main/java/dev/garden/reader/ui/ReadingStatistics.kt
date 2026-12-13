package dev.garden.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.garden.reader.features.*
import java.time.LocalDate

@Composable
internal fun ReadingStatistics(backdrop: GlassBackdrop, snapshot: ReadingSnapshot? = null) {
    val context = LocalContext.current
    val data = snapshot ?: remember { ReadingStats(context).snapshot() }
    val today = LocalDate.now(); val dates = remember(today) { ReadingMath.dates(today, weeks = 18) }
    var selected by remember { mutableStateOf(today) }
    var range by remember { mutableIntStateOf(1) }
    val total = data.days.filterKeys { range == 3 || !it.isBefore(today.minusDays(listOf(7, 30, 90)[range] - 1L)) }.values.sum()
    fun duration(value: Long) = "${value / 3_600_000} 小时 ${(value / 60_000) % 60} 分钟"
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .35
    val palette = remember(dark) {
        if (dark) listOf(Color(0xFF282E39), Color(0xFF30749A), Color(0xFF2B9DD0), Color(0xFF72C8F2), Color(0xFFBDEEFF))
        else listOf(Color(0xFFE3EAF2), Color(0xFF9AD4F4), Color(0xFF56ADD8), Color(0xFF167EAF), Color(0xFF095073))
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        GlassPanel(Modifier.fillMaxWidth(), backdrop) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("阅读热力图", style = MaterialTheme.typography.titleLarge)
                Text("${dates.first().monthValue} 月 ${dates.first().dayOfMonth} 日 – ${today.monthValue} 月 ${today.dayOfMonth} 日",
                    fontSize = 12.sp, color = colors.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    dates.chunked(7).forEach { week -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        week.forEach { day ->
                            val millis = data.days[day] ?: 0
                            val color = palette[ReadingMath.level(millis)]
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(3.dp))
                                .background(if (day.isAfter(today)) Color.Transparent else color)
                                .then(if (day == selected) Modifier.border(1.5.dp, colors.onSurface, RoundedCornerShape(3.dp)) else Modifier)
                                .semantics { contentDescription = "$day 阅读 ${millis / 1000} 秒"; this.selected = day == selected }
                                .clickable(enabled = !day.isAfter(today)) { selected = day })
                        }
                    } }
                }
                val seconds = (data.days[selected] ?: 0) / 1000
                Text("$selected · ${if (seconds < 60) "$seconds 秒" else duration(seconds * 1000)}", fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text("少  ", fontSize = 11.sp)
                    (0..4).forEach { level -> Box(Modifier.padding(horizontal = 2.dp).size(12.dp).clip(RoundedCornerShape(3.dp))
                        .background(palette[level])) }
                    Text("  多", fontSize = 11.sp)
                }
            }
        }
        GlassSegments(listOf("7天", "30天", "90天", "全部"), range, { range = it }, backdrop, Modifier.fillMaxWidth())
        GlassPanel(Modifier.fillMaxWidth(), backdrop) { Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(duration(total), style = MaterialTheme.typography.headlineMedium); Text("所选时间阅读时长")
            Text("累计阅读 ${data.articles} 篇 · 阅读 ${data.days.count { it.value > 0 }} 天", style = MaterialTheme.typography.bodySmall)
            Text("今日 ${duration(data.days[today] ?: 0)} · 累计 ${duration(data.total)}", style = MaterialTheme.typography.bodySmall)
        } }
    }
}
