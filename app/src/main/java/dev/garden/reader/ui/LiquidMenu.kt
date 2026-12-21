package dev.garden.reader.ui

import androidx.compose.animation.*
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import io.github.neoruaa.glasmio.glass.GlassSurface
import kotlin.math.roundToInt

internal enum class Origin { More, Contents, Aa, Author, Sort }

internal class LiquidMenu {
    var origin by mutableStateOf<Origin?>(null)
        private set
    var open by mutableStateOf(false)
        private set
    var child by mutableStateOf<Origin?>(null)
        private set
    val anchors = mutableStateMapOf<Origin, Rect>()
    fun toggle(button: Origin) {
        if (origin != null && origin != button) { close(); return }
        if (origin == null) { origin = button; child = null }
        open = !open
    }
    fun enter(page: Origin) { if (open) child = page }
    fun back() { if (child != null) child = null else close() }
    fun close() { open = false }
    fun settled() { if (!open) { origin = null; child = null } }
}

internal fun liquidBounds(source: Rect, width: Float, height: Float, progress: Float,
    top: Float, bottom: Float, left: Float, right: Float): Rect {
    val t = progress.coerceIn(0f, 1.02f)
    // The first few frames stretch vertically before the sides catch up.
    val w = source.width + (width - source.width) * (t - .56f*t*(1-t))
    val h = source.height + (height - source.height) * t
    val x = (source.right - w).coerceIn(left, maxOf(left,right-w))
    val y = (if (source.center.y < (top+bottom)/2) source.top else source.bottom-h)
        .coerceIn(top, maxOf(top,bottom-h))
    return Rect(x,y,x+w,y+h)
}

@Composable
internal fun LiquidMenu.Trigger(button: Origin, label: String, modifier: Modifier = Modifier,
    icon: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size = animateFloatAsState(if (pressed) .94f else 1f, if (pressed) tween(80) else spring(.82f,420f))
    Box(modifier.height(44.dp).widthIn(min=44.dp).onGloballyPositioned {
        val point = it.positionInRoot()
        anchors[button] = Rect(point, it.size.toSize())
    }.graphicsLayer {
        alpha = if (origin == button) 0f else 1f
        scaleX=size.value; scaleY=size.value
    }.clickable(source,null,role=Role.Button,onClickLabel=label) { toggle(button) },
        contentAlignment=Alignment.Center) { icon() }
}

@Composable
internal fun LiquidMenu.Host(backdrop: GlassBackdrop, page: @Composable (Origin) -> Unit) {
    val button = origin ?: return
    val anchor = anchors[button] ?: return
    BackHandler { if (open) back() else toggle(button) }
    val progress = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        snapshotFlow { open }.collect { show ->
            launch { reveal.animateTo(if(show) 1f else 0f, if(show) tween(132,48) else tween(92)) }
            launch {
                progress.animateTo(if(show) 1f else 0f,
                    if(show) spring(.77f,485f,.001f) else spring(.89f,565f,.001f))
                if (!show) settled()
            }
        }
    }
    val target = child ?: button
    var root by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }
        .clickable(null,null,onClickLabel="关闭菜单") { close() }) {
        val density=LocalDensity.current
        val start=anchor.translate(-root)
        val top=minOf(WindowInsets.statusBars.getTop(density).toFloat(),start.top)
        val bottom=maxOf(constraints.maxHeight-WindowInsets.navigationBars.getBottom(density).toFloat(),start.bottom)
        val pad=with(density){ 8.dp.toPx() }
        val right=constraints.maxWidth-pad
        val limit=with(density){ (bottom-top-2*pad).toDp().coerceAtLeast(48.dp) }
        fun pageWidth(screen: Origin)=minOf(maxWidth-16.dp,when(screen) {
            Origin.Contents -> 340.dp
            Origin.More -> 208.dp
            Origin.Aa -> 264.dp
            Origin.Author -> 200.dp
            Origin.Sort -> 218.dp
        })
        var measured by remember { mutableStateOf(IntSize.Zero) }
        // Geometry changes only invalidate this lens. Text always measures at the destination width.
        val lens by remember(start,top,bottom,right,pad) { derivedStateOf {
            val end=measured
            liquidBounds(start,end.width.toFloat(),end.height.toFloat(),
                if(measured==IntSize.Zero) 0f else progress.value,top,bottom,pad,right)
        } }
        val t = progress.value.coerceIn(0f,1f)
        val radius = 22.dp + 6.dp*t + 80.dp*t*(1f-t)
        val shape = RoundedCornerShape(radius)
        val surface = MaterialTheme.colorScheme.surface
        GlassSurface(
            modifier=Modifier.offset { IntOffset(lens.left.roundToInt(),lens.top.roundToInt()) }
                .requiredSize(with(density){lens.width.toDp()},with(density){lens.height.toDp()})
                .shadow(5.dp*t,shape,ambientColor=Color.Black.copy(.13f),spotColor=Color.Black.copy(.12f))
                .clip(shape).clickable(null,null) { },
            backdrop=backdrop, sampleBackdrop=true, shape=shape, frostRadius=24.dp,
            navigationSurfaceColor=surface.copy(alpha=.08f+.48f*t),
            opticalHighlightBoost=.12f+.22f*t, refractionAmount=4.dp+5.dp*t,
            contentAlignment=Alignment.TopStart
        ) {
            AnimatedContent(target,modifier=Modifier.wrapContentSize(Alignment.TopStart,unbounded=true)
                .onSizeChanged { measured=it }.graphicsLayer {
                    alpha=reveal.value
                    translationX=(1f-alpha)*12.dp.toPx()
                    translationY=(1f-alpha)*(if(start.center.y < (top+bottom)/2) -10.dp else 10.dp).toPx()
                },transitionSpec={
                    val direction=if(targetState==button) -1 else 1
                    (slideInHorizontally(spring(.86f,460f)) { direction*it/3 } + fadeIn(tween(160)))
                        .togetherWith(slideOutHorizontally(spring(.86f,460f)) { -direction*it/3 } + fadeOut(tween(120)))
                        .using(SizeTransform(clip=false) { _,_ -> spring(.86f,460f) })
                }) { screen ->
                Box(Modifier.width(pageWidth(screen)).heightIn(max=limit)) {
                    page(screen)
                }
            }
            if (!open || t < .8f) {
                Box(Modifier.matchParentSize().clickable(null,null) { toggle(button) },
                    contentAlignment=Alignment.Center) {
                    Text(when(button) {
                        Origin.Aa -> "Aa"
                        Origin.Sort -> "≡"
                        else -> "•••"
                    },Modifier.graphicsLayer { alpha=(1f-3f*t).coerceAtLeast(0f) })
                }
            }
        }
    }
}
