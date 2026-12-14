package dev.garden.reader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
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
    onLogin: () -> Unit, close: () -> Unit, onAuthor: (AuthorRef) -> Unit = {}, write: Boolean = false) {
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
    BackHandler(enabled = state.posting) {}
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        GlassPanel(Modifier.fillMaxWidth().padding(10.dp), backdrop, androidx.compose.foundation.shape.CircleShape) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回正文", { if (!state.posting) close() }, backdrop = backdrop)
            Column(Modifier.weight(1f)) {
                Text("评论", style = MaterialTheme.typography.titleLarge)
                Text(article.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(model::refresh, enabled = !busy) { Icon(Icons.Outlined.Refresh, "刷新评论") }
            TextButton({ menu = !menu }, enabled = !busy) { Text(if (menu) "收起" else "账号") }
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
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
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
                        Text(if (site) "使用站点账号公开发表" else "使用应用账号公开发表",
                            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                            androidx.compose.runtime.LaunchedEffect(write) { if (write) focus.requestFocus() }
                            OutlinedTextField(state.draft, model::draft, Modifier.weight(1f).focusRequester(focus), maxLines = 4,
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
