package dev.garden.reader.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
internal fun FeedRefreshIndicator(refreshing: Boolean, distance: Float) {
    val progress = distance.coerceIn(0f, 1f)
    val angle = if (refreshing) {
        val transition = rememberInfiniteTransition(label = "feed refresh")
        val rotation by transition.animateFloat(0f, 360f,
            infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Restart), label = "refresh arrow")
        rotation
    } else progress * 220f
    Box(Modifier.size(36.dp).graphicsLayer {
        alpha = if (refreshing) 1f else progress
        scaleX = if (refreshing) 1f else .72f + .28f * progress
        scaleY = scaleX
        translationY = if (refreshing) 0f else (-10).dp.toPx() * (1f - progress)
    }.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Refresh, if (refreshing) "正在刷新" else "下拉刷新",
            Modifier.size(19.dp).graphicsLayer { rotationZ = angle }, tint = MaterialTheme.colorScheme.primary)
    }
}
