package dev.garden.reader.ui

import androidx.compose.material.icons.outlined.Inbox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.garden.reader.GardenViewModel
import dev.garden.reader.account.AccountState
import dev.garden.reader.data.Article
import dev.garden.reader.features.*
import kotlinx.coroutines.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunityScreen(section: Int, model: GardenViewModel, account: AccountState,
    scroll: LazyListState, top: Dp, bottom: Dp, login: () -> Unit, filtering: Boolean, closeFilter: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val behind = rememberGlassBackdrop()
    var tab by rememberSaveable(section) { mutableIntStateOf(0) }
    var query by remember(section, filtering) { mutableStateOf("") }
    val signed = !(section == 2 || section == 3 && tab == 4) || account.siteVerified
    var rows by remember(section, tab, signed, account.revision) { mutableStateOf(emptyList<Article>()) }
    var cursor by remember(section, tab, signed, account.revision) { mutableStateOf<String?>(null) }
    var page by remember(section, tab, signed, account.revision) { mutableIntStateOf(1) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(section, tab, signed, account.revision) { mutableStateOf<String?>(null) }
    var detail by remember(section, tab, signed, account.revision) { mutableStateOf<Article?>(null) }
    LaunchedEffect(section, tab, signed, account.revision, refresh, page) {
        busy = false
        if (!signed) return@LaunchedEffect
        busy = true
        error = null
        val url = if (page == 1) Community.start(section, tab) else cursor ?: run { busy = false; return@LaunchedEffect }
        try {
            val result = withContext(Dispatchers.IO) { Community.load(section, tab, url, page) }
            val merged = (if (page == 1) result.articles else rows + result.articles).distinctBy { it.url }
            cursor = if (page > 1 && merged.size == rows.size) null else result.next
            rows = merged
            if (page == 1) scroll.scrollToItem(0)
        } catch (cancel: CancellationException) { throw cancel }
        catch (e: Exception) { error = e.message ?: "网络连接失败" }
        finally { busy = false }
    }
    BackHandler(filtering) { closeFilter() }
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(busy && page == 1, { if (!busy) { page = 1; refresh++ } },
            Modifier.fillMaxSize().recordGlassBackdrop(behind).background(colors.background)) {
            LazyColumn(Modifier.fillMaxSize(), state = scroll,
                contentPadding = PaddingValues(14.dp, top + (if (filtering) 146.dp else 76.dp), 14.dp, bottom + 112.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (!signed) item { GlassButton(if (section == 2) "登录博客园查看闪存" else "登录查看我的问题", login, Modifier.fillMaxWidth()) }
                if (busy && page == 1) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                val shown = rows.filter { query.isBlank() || (it.title + it.summary + it.author).contains(query.trim(), true) }
                if (signed && !busy && error == null && shown.isEmpty()) item {
                    Column(Modifier.fillParentMaxSize(.95f), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(androidx.compose.material.icons.Icons.Outlined.Inbox, null,
                            Modifier.size(76.dp), tint = colors.primary.copy(alpha = .55f))
                        Text(when {
                            query.isNotBlank() -> "已加载内容中没有匹配项"
                            section == 3 && tab == 4 -> "还没有提出问题"
                            else -> "暂无内容"
                        }, Modifier.padding(16.dp))
                    }
                }
                items(shown, key = { it.url }) { row ->
                    GlassPanel(Modifier.fillMaxWidth(), onClick = { if (section == 1) model.open(row) else detail = row }) {
                        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (section == 1) row.image?.let { NativeImage(it, null, Modifier.size(74.dp).clip(RoundedCornerShape(12.dp)), true) }
                            if (section == 3) Column(Modifier.border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp)).padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(row.comments?.toString() ?: "—", color = colors.primary, fontWeight = FontWeight.Bold)
                                Text("回答", fontSize = 12.sp)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                if (section == 2) AuthorLine(row)
                                Text(row.title, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = if (section == 2) 16 else 2, overflow = TextOverflow.Ellipsis)
                                if (section == 3) {
                                    Text(row.summary, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                                    AuthorLine(row)
                                }
                                if (section == 1) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.published.takeLast(11), Modifier.weight(1f), fontSize = 11.sp)
                                    ArticleStatistics(row)
                                }
                            }
                        }
                    }
                }
                if (error != null) item {
                    Text(error.orEmpty(), color = colors.error)
                    if (section == 2 || section == 3 && tab == 4) TextButton(login) { Text("重新验证账号") }
                    GlassButton("重试", { refresh++ })
                } else if (cursor != null) item {
                    GlassButton(if (busy) "加载中…" else "加载更多", { page++ }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            }
        }
        Column(Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
            GlassSegments(Community.labels(section), tab, { tab = it }, behind, Modifier.fillMaxWidth(), scrollable = section != 1)
            if (filtering) Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f).background(colors.surface), singleLine = true,
                    placeholder = { Text("筛选已加载内容") })
                TextButton(closeFilter) { Text("取消") }
            }
        }
        detail?.let { selected ->
            var replies by remember(selected) { mutableStateOf<List<String>?>(null) }
            LaunchedEffect(selected) {
                replies = if (section == 2) emptyList() else withContext(Dispatchers.IO) {
                    try { Community.answers(selected.url) } catch (e: java.io.IOException) { listOf("读取失败，请返回重试") }
                    catch (e: IllegalStateException) { listOf(e.message.orEmpty()) }
                }
            }
            BackHandler { detail = null }
            Surface(Modifier.fillMaxSize()) {
                LazyColumn(contentPadding = PaddingValues(18.dp, top + 8.dp, 18.dp, bottom + 110.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item { Spacer(Modifier.height(60.dp)) }
                    item { AuthorLine(selected); Text(selected.title, style = MaterialTheme.typography.titleLarge) }
                    if (replies == null) item { LinearProgressIndicator() }
                    itemsIndexed(replies.orEmpty()) { index, body ->
                        if (index > 0) HorizontalDivider()
                        Text(body, lineHeight = 26.sp)
                    }
                }
                Box(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
                    GlassButton("返回", { detail = null }, backdrop = behind)
                }
            }
        }
    }
}

@Composable
private fun AuthorLine(row: Article) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NativeAvatar(row.avatar, row.author, Modifier.size(32.dp))
        Text(row.author, Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
        Text(row.published.takeLast(11), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
