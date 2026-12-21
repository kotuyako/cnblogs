package dev.garden.reader.ui

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.garden.reader.GardenViewModel
import dev.garden.reader.data.Article
import dev.garden.reader.features.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun SiteSearchScreen(news: Boolean, model: GardenViewModel, login: () -> Unit, back: () -> Unit, saved: Boolean = false,
    onAuthor: (Article) -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    val accountState by model.account.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val service = remember { SiteSearch(model.account) }
    val backdrop = rememberGlassBackdrop()
    val ambient = rememberGlassBackdrop()
    var input by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(if (saved) 0 else if (news) 1 else 0) }
    var titleOnly by remember { mutableStateOf(false) }
    var articles by remember { mutableStateOf(emptyList<Article>()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var recentNews by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retryNext by remember { mutableStateOf(false) }
    var cachedBodies by remember { mutableStateOf(emptyMap<String, String>()) }
    var cacheLoading by remember { mutableStateOf(false) }
    var cacheError by remember { mutableStateOf(false) }
    val resultScroll = rememberLazyListState()
    val focus = LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var job by remember { mutableStateOf<Job?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    LaunchedEffect(saved, state.bookmarks, state.selected == null) {
        if (saved && state.selected == null) {
            cacheLoading = true; cacheError = false
            try { cachedBodies = model.cachedBookmarkedText() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { cachedBodies = emptyMap(); cacheError = true }
            finally { cacheLoading = false }
        }
    }
    fun search(next: Boolean) {
        focus.clearFocus()
        keyboard?.hide()
        if (!next && (input.isNotBlank() || saved)) scope.launch { resultScroll.scrollToItem(0) }
        if (saved) { query = input.trim(); return }
        if ((!next && input.isBlank()) || next && loading) return
        job?.cancel(); generation++; val ticket = generation
        val term = if (next) query else input.trim()
        val index = if (next) page + 1 else 1
        val category = listOf("Blog", "News", "Kb")[tab]
        val useRecentCursor = next && recentNews
        loading = true; message = null; failed = false; retryNext = next
        if (!next) { articles = emptyList(); query = term; page = 0; more = false; recentNews = false}
        job = scope.launch {
            try {
                val result = service.searchPage(term, category == "News", index, category, useRecentCursor)
                if (generation == ticket) {
                    articles = (if (next) articles + result.articles else result.articles).distinctBy { it.url }
                    page = index; more = result.hasMore; recentNews = result.recentNews
                    if (result.articles.isEmpty()) message = if (result.recentNews && result.hasMore)
                        "本批没有匹配项，可以继续检索。" else if (articles.isEmpty()) "没有找到匹配结果" else "没有更多匹配结果"
                }
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) { if (ticket == generation) { message = e.message ?: "站内搜索失败"; failed = true } }
            finally { if (ticket == generation) loading = false }
        }
    }
    val shown = if (saved) BookmarkSearch.filter(state.bookmarks, query, tab, titleOnly, cachedBodies)
        else if (titleOnly && query.isNotBlank()) BookmarkSearch.filter(articles, query, titleOnly = true) else articles
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val ime = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    val header = top+76.dp
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LiquidBackdrop(Modifier.fillMaxSize().recordGlassBackdrop(ambient))
        LazyColumn(state=resultScroll, modifier=Modifier.fillMaxSize().recordGlassBackdrop(backdrop).background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = header + if(titleOnly) 118.dp else 66.dp, bottom = maxOf(bottom,ime) + 84.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (saved && cacheLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (saved && cacheError) item { Text("缓存正文不可用",color=MaterialTheme.colorScheme.error) }
            message?.let { item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    if (failed) GlassButton("重试搜索", { search(retryNext) }, backdrop = ambient, enabled = !loading)
                }
            } }
            if (shown.isEmpty() && !loading && message == null && !(saved && cacheLoading)) item {
                Column(Modifier.fillMaxWidth().padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Icon(Icons.Outlined.Inventory2, null, Modifier.size(64.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (saved && state.bookmarks.isEmpty()) "还没有收藏，文章与新闻都可以收藏" else if (saved) "没有匹配的收藏" else if(query.isNotBlank()) "没有符合筛选条件的结果" else "")
                }
            }
            items(shown, key = { it.url }) { article ->
                ArticleListRow(article, state.bookmarks.any { it.url == article.url },
                    { focus.clearFocus(); model.open(article) }, { model.bookmark(article) }, { focus.clearFocus(); onAuthor(article) })
            }
            if (loading) item { CircularProgressIndicator(Modifier.size(24.dp)) }
            if (!saved && more) item { GlassButton(if (recentNews) "继续检索更早内容" else "下一页", { search(true) }, backdrop = ambient, enabled = !loading) }
        }
        EdgeVeil(backdrop, true, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top+72.dp))
        GestureBarVeil(backdrop, Modifier.align(Alignment.BottomCenter))
        Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=top+8.dp)) {
            Surface(Modifier.fillMaxWidth(),shape=androidx.compose.foundation.shape.CircleShape,
                color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                    BasicTextField(input, { input = it.take(100) }, Modifier.weight(1f).padding(horizontal = 6.dp),
                        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(false) }),
                        decorationBox = { inner -> Box { if (input.isBlank()) Text(if (saved) "搜索自己的收藏" else "搜索",
                            color = MaterialTheme.colorScheme.onSurfaceVariant); inner() } })
                    IconButton({ titleOnly = !titleOnly }) {
                        Icon(Icons.Outlined.FilterList,"仅搜索标题",tint=if(titleOnly) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    }
                    if (input.isNotEmpty()) IconButton({
                        input = ""; query = ""; job?.cancel(); generation++; loading = false
                        articles = emptyList(); more = false; message = null; failed = false; page = 0; recentNews = false
                    }) { Icon(Icons.Outlined.Close,"清空搜索") }
                    IconButton({ search(false) }) { Icon(Icons.Outlined.Search,"执行搜索") }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start=14.dp,end=14.dp,top=header)) {
            GlassSegments(if (saved) listOf("全部", "文章", "新闻") else listOf("博客", "新闻", "知识库"), tab, { index ->
                job?.cancel(); generation++; loading = false; tab = index; articles = emptyList(); more = false; page = 0; message = null
                recentNews = false; failed = false
                if (input.isNotBlank() && !saved) search(false)
            }, backdrop, Modifier.fillMaxWidth())
            if (titleOnly) InputChip(selected=true,onClick={titleOnly=false},label={Text("仅搜索标题")},
                trailingIcon={ Icon(Icons.Outlined.Close,"移除仅搜索标题",Modifier.size(16.dp)) })
        }
    }
}
