package dev.garden.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.garden.reader.AuthorViewModel
import dev.garden.reader.account.GardenAccountSession
import dev.garden.reader.data.Article
import dev.garden.reader.features.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorScreen(author: AuthorRef, account: GardenAccountSession, open: (Article) -> Unit,
    back: () -> Unit, onLogin: () -> Unit) {
    val factory = remember(author.blog, account) { object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthorViewModel(author, AuthorRepository(account)) as T
    } }
    val model: AuthorViewModel = viewModel(key = "author:${author.blog.lowercase()}", factory = factory)
    val state by model.state.collectAsStateWithLifecycle()
    val identity by account.state.collectAsStateWithLifecycle()
    LaunchedEffect(identity.loggedIn, identity.revision) { model.authorizationChanged(identity.loggedIn, identity.revision) }
    val presentation = authorProfilePresentation(state.profile, state.refreshing, state.profileError)
    var search by remember(author.blog) { mutableStateOf(false) }
    var filter by remember(author.blog) { mutableStateOf("") }
    val scroll = rememberLazyListState()
    val backdrop = rememberGlassBackdrop(); val ambient = rememberGlassBackdrop()
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val name = state.articles.firstOrNull { it.author.isNotBlank() }?.author ?: author.name
    val avatar = state.articles.firstNotNullOfOrNull { it.avatar } ?: author.avatar
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LiquidBackdrop(Modifier.fillMaxSize().recordGlassBackdrop(ambient))
        PullToRefreshBox(state.refreshing, model::refresh, Modifier.fillMaxSize()) {
            LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().recordGlassBackdrop(backdrop)
                .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 90.dp, bottom = bottom + 52.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item(key = "profile") {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(state.profile?.title?.takeIf { it.isNotBlank() } ?: name,
                            fontSize = 25.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOfNotNull("博客",state.profile?.postCount?.let { "$it 篇文章" }).forEach { tag ->
                                Surface(shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                                    Text(tag,Modifier.padding(horizontal=10.dp,vertical=5.dp),fontSize=13.sp)
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            ZoomAvatar(avatar, name, Modifier.size(80.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name.ifBlank { "昵称暂未提供" }, style = MaterialTheme.typography.headlineSmall)
                                Text("@"+author.blog, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        state.profile?.subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        if (search) GlassInput(filter,{filter=it},"搜索已加载文章")
                        if (presentation.stale) Text("以上为上次成功读取的资料，本次刷新失败。", color = MaterialTheme.colorScheme.error)
                        if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                state.profileError?.let { error -> item(key = "profileError") {
                    Text("资料读取失败：$error", color = MaterialTheme.colorScheme.error)
                    GlassButton("重试资料及首页", model::refresh, backdrop = ambient, enabled = !state.refreshing)
                } }
                state.error?.let { error -> item(key = "postError") {
                    Text("文章读取失败：$error", color = MaterialTheme.colorScheme.error)
                    GlassButton("重试文章", { if ((state.failedPage ?: 1) > 1) model.more() else model.refresh() },
                        backdrop = ambient, enabled = !state.refreshing && !state.loadingMore)
                } }
                if (!state.refreshing && state.error == null && state.page > 0 && state.articles.isEmpty()) item(key = "empty") {
                    Text("这位作者暂无公开文章", Modifier.padding(24.dp))
                }
                items(state.articles.filter { it.title.contains(filter,true) }, key = { it.url }) { article -> ArticleGlassCard(article, false, ambient, { open(article) }, null) }
                if (state.loadingMore) item(key = "loadingMore") { CircularProgressIndicator(Modifier.size(24.dp)) }
                if (state.hasMore) item(key = "more") {
                    GlassButton("加载下一页", model::more, backdrop = ambient, enabled = !state.refreshing && !state.loadingMore)
                }
            }
        }
        EdgeVeil(backdrop, true, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + 90.dp))
        GestureBarVeil(backdrop, Modifier.align(Alignment.BottomCenter))
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val tint = MaterialTheme.colorScheme.primary
            IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回",tint=tint) }
            Spacer(Modifier.weight(1f))
            IconButton({ search = !search; filter = "" }) { Icon(Icons.Outlined.Search,"搜索已加载文章",tint=tint) }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton({ menu=true }) { Icon(Icons.Outlined.MoreVert,"更多",tint=tint) }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                    DropdownMenuItem(text={Text("刷新作者主页")},onClick={ menu=false;model.refresh() })
                }
            }
        }
    }
}
