package dev.garden.reader.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.garden.reader.CommentsViewModel
import dev.garden.reader.account.GardenAccountSession
import dev.garden.reader.data.Article
import dev.garden.reader.features.*
import kotlinx.coroutines.launch

@Composable
private fun commentsModel(article: Article, account: GardenAccountSession): CommentsViewModel {
    val context = LocalContext.current
    val factory = remember(article.url, article.blogApp, account) { object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = CommentsViewModel(article, Comments(account)) as T
    } }
    val model: CommentsViewModel = viewModel(key = "comments:${article.blogApp}:${article.url}", factory = factory)
    val identity by account.state.collectAsStateWithLifecycle()
    val epoch by CommentSession.revision.collectAsStateWithLifecycle()
    LaunchedEffect(identity.loggedIn, identity.revision, epoch) {
        CommentSession.init(context)
        model.start(identity.loggedIn, identity.revision, epoch)
    }
    return model
}

@Composable
internal fun ArticleCommentsPreview(article: Article, account: GardenAccountSession, open: () -> Unit, login: () -> Unit) {
    val model = commentsModel(article, account)
    val state by model.state.collectAsStateWithLifecycle()
    GlassPanel(Modifier.fillMaxWidth().padding(18.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("文章评论", style = MaterialTheme.typography.titleLarge)
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.items.take(2).forEach {
                Text(it.author, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(it.body, maxLines = 3)
            }
            when {
                state.webLoginRequired -> Text("登录博客园后查看讨论")
                state.error != null -> Text("暂时无法加载，请进入评论页重试")
                state.page > 0 && state.items.isEmpty() -> Text("还没有评论")
            }
            GlassButton("进入评论区", open, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun CommentsSheet(article: Article, account: GardenAccountSession, backdrop: GlassBackdrop,
    onLogin: () -> Unit, close: () -> Unit, onAuthor: (AuthorRef) -> Unit = {}, active: Boolean = true) {
    val model = commentsModel(article, account)
    val state by model.state.collectAsStateWithLifecycle()
    val identity by account.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val target = remember(article) { CommentTarget.from(article) }
    var menu by remember { mutableStateOf(false) }
    val accountScope = rememberCoroutineScope()
    val busy = state.loading || state.posting
    val site = CommentSession.enabled
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyboard = androidx.compose.ui.platform.LocalFocusManager.current
    val posting by rememberUpdatedState(state.posting)
    val expanded = remember { Animatable(0f) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var closing by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun move(targetHeight: Float) {
        if (closing || (posting && targetHeight == 0f)) return
        val from = drag ?: expanded.value
        closing = targetHeight == 0f
        if (targetHeight < 1f) keyboard.clearFocus()
        settle?.cancel()
        settle = accountScope.launch {
            expanded.snapTo(from)
            drag = null
            expanded.animateTo(targetHeight, spring(.9f,450f))
            if (targetHeight == 0f) close()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        LaunchedEffect(Unit) { move(if(maxHeight<520.dp) 1f else .5f) }
        val compact = maxHeight < 350.dp
        val height = constraints.maxHeight.coerceAtLeast(1).toFloat()
        val velocityLimit = with(density) { 620.dp.toPx() }
        val currentHeight by rememberUpdatedState(height)
        val connection = remember(velocityLimit) {
            object : NestedScrollConnection {
                fun shift(delta: Float): Float {
                    if (closing || posting || delta == 0f || !canDragSheet(delta,list.canScrollBackward)) return 0f
                    val before = drag ?: expanded.value
                    val after = (before-delta/currentHeight).coerceIn(.04f,1f)
                    if (before == after) return 0f
                    settle?.cancel()
                    drag = after
                    return (before-after)*currentHeight
                }
                fun finish(velocity: Float) {
                    val fraction = drag ?: return
                    move(commentStop(fraction,velocity/velocityLimit))
                }
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (source == NestedScrollSource.UserInput && available.y < 0) Offset(0f,shift(available.y)) else Offset.Zero
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (source == NestedScrollSource.UserInput && available.y > 0) Offset(0f,shift(available.y)) else Offset.Zero
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (drag == null) return Velocity.Zero
                    val pass = drag == 1f && available.y < 0
                    finish(available.y)
                    return if (pass) Velocity.Zero else Velocity(0f,available.y)
                }
            }
        }
        androidx.activity.compose.PredictiveBackHandler(enabled = active) { events ->
            val before = drag ?: expanded.value
            try {
                events.collect { if (!posting && !closing) {
                    settle?.cancel()
                    drag = before*(1f-it.progress)
                } }
                if (!posting) move(0f)
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (!closing && drag != null) move(before)
                throw e
            }
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha=.22f))
            .clickable(null,null,onClickLabel="关闭评论") { move(0f) })
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart=28.dp,topEnd=28.dp)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .layout { measurable, constraints ->
                val h = (height*(drag ?: expanded.value)).toInt().coerceIn(0,constraints.maxHeight)
                val placeable = measurable.measure(constraints.copy(minHeight=h,maxHeight=h))
                layout(placeable.width,h) { placeable.place(0,0) }
            }.clip(shape).background(colors.background)
            .pointerInput(Unit) { awaitPointerEventScope { while(true) awaitPointerEvent() } }
            .navigationBarsPadding()) {
        Column(Modifier.fillMaxWidth().draggable(rememberDraggableState { connection.shift(it) },
            Orientation.Vertical,onDragStopped={connection.finish(it)})) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top=8.dp).size(42.dp,5.dp)
            .background(colors.outlineVariant,androidx.compose.foundation.shape.CircleShape))
        GlassPanel(Modifier.fillMaxWidth().padding(if(compact) 2.dp else 10.dp), backdrop, androidx.compose.foundation.shape.CircleShape) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton(Icons.Outlined.Close, "关闭评论", { move(0f) }, backdrop = backdrop)
            Column(Modifier.weight(1f)) {
                Text("评论", style = MaterialTheme.typography.titleLarge)
                if (!compact) Text(article.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(model::refresh, enabled = !busy) { Icon(Icons.Outlined.Refresh, "刷新评论") }
            TextButton({ menu = !menu }, enabled = !busy) { Text(if (menu) "收起" else "账号") }
        }
        }
        }
        if (menu) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row {
                    if (site) TextButton({ accountScope.launch { account.logout() }; menu = false }) { Text("退出账号和评论") }
                    else TextButton(onLogin) { Text("账号状态") }
                }
            }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f).fillMaxWidth().nestedScroll(connection), state=list, contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.page > 0) item {
                Text("已加载 ${state.items.size} 条", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
            itemsIndexed(state.items, key = { _, row -> row.id }) { index, row ->
                CommentCard(row, index, onAuthor)
            }
            if (state.page > 0 && state.items.isEmpty() && !busy && state.error == null) item {
                Text("还没有评论，来分享你的想法吧。", Modifier.padding(vertical = 32.dp))
            }
            if (state.hasMore && state.error == null) item {
                GlassButton("加载更多评论", model::more, Modifier.fillMaxWidth(), enabled = !busy)
            }
        }
        GlassPanel(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), backdrop) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                state.error?.let {
                    Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                    if (target != null) TextButton(model::retry, enabled = !busy) { Text("重新加载") }
                }
                when {
                    target == null -> Unit
                    state.oauthRead -> Text("临时授权仅读取评论")
                    state.webLoginRequired || (!site && !identity.loggedIn) ->
                        GlassButton("登录博客园", onLogin, Modifier.fillMaxWidth())
                    site && !state.siteWrite -> if (!busy && state.error == null) Text("站点未提供可用的评论表单，当前仅可阅读。")
                    else -> {
                        if (!compact) Text(if (site) "使用站点账号公开发表" else "使用应用账号公开发表",
                            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(state.draft, model::draft, Modifier.weight(1f).onFocusChanged {
                                if (it.isFocused) move(1f)
                            }, maxLines = if(compact) 1 else 4,
                                shape = MaterialTheme.shapes.large, enabled = !state.posting,
                                placeholder = { Text("写下你的评论…") })
                            TextButton({ model.post(identity.loggedIn) },
                                enabled = !busy && !state.uncertain && state.draft.isNotBlank()) {
                                Text(if (state.posting) "发送中" else "发布")
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

internal fun canDragSheet(delta: Float, canScrollBack: Boolean) = delta < 0f || !canScrollBack

internal fun commentStop(fraction: Float, velocity: Float) = when {
    velocity < -1f -> 1f
    velocity < 0f && fraction < .30f -> .5f
    velocity > 1f && fraction < .5f -> 0f
    velocity > 1f -> .5f
    fraction < .30f -> 0f
    fraction < .75f -> .5f
    else -> 1f
}

@Composable
private fun CommentCard(row: NativeComment, index: Int, onAuthor: (AuthorRef) -> Unit) {
    val author = remember(row) { row.authorRef() }
    GlassPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NativeAvatar(row.avatar, row.author, Modifier.size(42.dp), onClick = author?.let { ref -> { onAuthor(ref) } })
                Column(Modifier.weight(1f).clickable(enabled = author != null) { author?.let(onAuthor) }) {
                    Text(row.author, style = MaterialTheme.typography.titleMedium)
                    if (row.date.isNotBlank()) Text(row.date, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("#${row.floor ?: (index + 1)}", style = MaterialTheme.typography.labelMedium)
            }
            SelectionContainer { Text(row.body, fontSize = 16.sp, lineHeight = 26.sp) }
        }
    }
}
