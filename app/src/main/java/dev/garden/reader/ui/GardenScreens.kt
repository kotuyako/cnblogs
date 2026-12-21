package dev.garden.reader.ui

import android.os.Build
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.garden.reader.GardenState
import dev.garden.reader.GardenViewModel
import dev.garden.reader.account.AccountState
import dev.garden.reader.data.Article
import dev.garden.reader.data.Channel
import dev.garden.reader.features.ScrollChrome

internal val homeCategories = listOf(Channel.HOME to "最新", Channel.VIEWS to "阅读榜",
    Channel.DIGGS to "推荐榜", Channel.PICKED to "精华", Channel.KNOWLEDGE to "知识库")

@Composable
fun GardenHome(state: GardenState, model: GardenViewModel, account: AccountState, onLogin: () -> Unit,
    modifier: Modifier = Modifier, onAuthor: (Article) -> Unit = {}) {
    var destination by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf(Channel.HOME) }
    var homeQuery by rememberSaveable { mutableStateOf("") }
    var newsQuery by rememberSaveable { mutableStateOf("") }
    var savedQuery by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    val homeScroll = rememberLazyListState()
    val newsScroll = rememberLazyListState()
    val flashScroll = rememberLazyListState()
    val questionScroll = rememberLazyListState()
    val savedScroll = rememberLazyListState()
    val settingsScroll = rememberLazyListState()
    var headerVisible by remember { mutableStateOf(true) }
    var navigationVisible by remember { mutableStateOf(true) }
    var headerHeight by remember { mutableIntStateOf(0) }
    val headerFraction by animateFloatAsState(if (destination == 0 && !headerVisible) 1f else 0f,
        spring(dampingRatio = .9f, stiffness = 450f), label = "home toolbar collapse")
    val content = rememberGlassBackdrop()
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val density = LocalDensity.current
    val scrollChrome = remember(destination, density) {
        val direction = ScrollChrome(with(density) { 18.dp.toPx() })
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) direction.update(consumed.y)?.let { reveal ->
                    headerVisible = reveal
                    navigationVisible = reveal
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(destination) { headerVisible = true; navigationVisible = true }
    val activeScroll = when (destination) { 1 -> newsScroll; 2 -> flashScroll; 3 -> questionScroll; 4 -> settingsScroll; 5 -> savedScroll; else -> homeScroll }
    LaunchedEffect(activeScroll) {
        snapshotFlow { activeScroll.firstVisibleItemIndex == 0 && activeScroll.firstVisibleItemScrollOffset < 8 }.collect { atTop ->
            if (atTop) { headerVisible = true; navigationVisible = true }
        }
    }
    val topInset = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottomInset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val query = when (destination) { 1 -> newsQuery; 2 -> savedQuery; else -> homeQuery }
    val setQuery: (String) -> Unit = { when (destination) { 1 -> newsQuery = it; 2 -> savedQuery = it; else -> homeQuery = it } }
    val desiredChannel = if (destination == 1) Channel.NEWS else category
    LaunchedEffect(destination, category) {
        if (destination == 0) model.selectChannel(desiredChannel)
    }
    val categoryScope = rememberCoroutineScope()
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().nestedScroll(scrollChrome).recordGlassBackdrop(content).background(MaterialTheme.colorScheme.background)) {
            if (destination == 4) {
                SettingsList(state, account, settingsScroll, topInset + 20.dp, bottomInset + 116.dp,
                    onLogin, { settingsPage = it })
            } else if (destination in 1..3) {
                CommunityScreen(destination, model, account, activeScroll, topInset, bottomInset, onLogin,
                    searching && destination != 1, { searching = false })
            } else {
                FeedList(state, model, if (destination == 5) 2 else destination, desiredChannel, query,
                    activeScroll,
                    topInset + if (destination == 0) 72.dp else 70.dp, bottomInset + 120.dp, onAuthor)
            }
        }
        // The veil begins at y=0, including the status bar. Controls float above the same feathered layer.
        EdgeVeil(content, true, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(topInset + 68.dp))
        GestureBarVeil(content, Modifier.align(Alignment.BottomCenter))
        if (destination == 0) Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { headerHeight = it.height }
            .graphicsLayer { translationY = -(headerHeight + 16.dp.toPx()) * headerFraction.coerceIn(0f, 1f) }
            .then(if (headerFraction >= .99f) Modifier.clearAndSetSemantics { } else Modifier)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (destination == 0) {
                GlassSegments(homeCategories.map { it.second }, homeCategories.indexOfFirst { it.first == category },
                    { index ->
                        val next = homeCategories[index].first
                        if (category != next) { category = next; categoryScope.launch { homeScroll.scrollToItem(0) } }
                    }, content,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).fillMaxWidth())
            }
        }
        AnimatedVisibility(!keyboard && navigationVisible, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Row(Modifier.navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FloatingNavigation(destination.coerceAtMost(4), { searching = false; destination = it }, content, Modifier.weight(1f))
                GlassIconButton(Icons.Outlined.Search,
                    when (destination) { 1 -> "搜索新闻"; 2 -> "筛选闪存"; 3 -> "筛选博问"; 5 -> "搜索收藏"; else -> "搜索文章" },
                    { searching = true }, Modifier.size(54.dp), content)
            }
        }
        if (searching && settingsPage == null && destination !in 2..3) PredictiveGlassLayer(onDismiss = { searching = false }) { back ->
            SiteSearchScreen(destination == 1, model, onLogin, back, saved = destination == 5, onAuthor = onAuthor)
        }
        settingsPage?.let { page ->
            key(page) { PredictiveGlassLayer(onDismiss = { settingsPage = null }) { back ->
                if (page == "收藏") {
                    val savedLayer = rememberGlassBackdrop()
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        Box(Modifier.fillMaxSize().recordGlassBackdrop(savedLayer)) {
                            FeedList(state,model,2,category,"",savedScroll,topInset+78.dp,bottomInset+92.dp,onAuthor)
                        }
                        Row(Modifier.statusBarsPadding().padding(14.dp),verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack,"返回我的",back,backdrop=savedLayer)
                            Text("我的收藏",Modifier.padding(start=14.dp),style=MaterialTheme.typography.titleLarge)
                        }
                        GlassIconButton(Icons.Outlined.Search,"搜索收藏",{ searching=true },
                            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(18.dp),savedLayer)
                        if (searching) PredictiveGlassLayer(onDismiss={ searching=false }) { leave ->
                            SiteSearchScreen(false,model,onLogin,leave,saved=true,onAuthor=onAuthor)
                        }
                    }
                } else SettingsDetail(page, state, model, account, onLogin, back)
            } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedList(state: GardenState, model: GardenViewModel, destination: Int, channel: Channel, query: String,
    scroll: LazyListState, top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp,
    onAuthor: (Article) -> Unit) {
    val saved = destination == 2
    val matches = state.channel == channel
    val source = if (saved) state.bookmarks else if (matches) state.articles else emptyList()
    val articles = remember(source, query) { source.filter {
        query.isBlank() || "${it.title} ${it.author} ${it.summary}".contains(query.trim(), true)
    } }
    val refreshing = !saved && (state.loading || !matches)
    val savedUrls = remember(state.bookmarks) { state.bookmarks.mapTo(hashSetOf()) { it.url } }
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(refreshing, { if (!saved) model.refresh() }, Modifier.fillMaxSize(), state = pull,
        indicator = {
            if (!saved && (refreshing || pull.distanceFraction > 0f)) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = top + 4.dp)) {
                    FeedRefreshIndicator(refreshing, pull.distanceFraction)
                }
            }
        }) {
        LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(0.dp)) {
            if (query.isNotBlank()) item { Text("“$query” · ${articles.size} 篇匹配", Modifier.padding(6.dp), fontSize = 13.sp) }
            if (!saved && matches && state.error != null) item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("网页内容暂未更新", fontWeight = FontWeight.SemiBold)
                        Text(state.error, fontSize = 13.sp)
                        GlassButton("重新加载", model::refresh)
                    }
                }
            }
            if (articles.isEmpty()) item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (refreshing) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.MenuBook, null, Modifier.size(30.dp))
                        Text(if (refreshing) "正在读取博客园网页…" else if (query.isNotBlank()) "没有匹配的文章" else "这里还没有文章")
                        Text(if (saved) "收藏的文章会留在这里" else "可下拉刷新重试", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(articles, key = { it.url }) { article ->
                ArticleListRow(article, article.url in savedUrls,
                    { model.open(article) }, if (destination == 0) null else ({ model.bookmark(article) }), { onAuthor(article) })
            }
            if (!saved && state.hasMore && query.isBlank()) item {
                GlassButton(if (state.loadingMore) "正在读取下一页…" else "加载下一页", model::more,
                    Modifier.fillMaxWidth(), enabled = !state.loading && !state.loadingMore)
            }

        }
    }
}

@Composable
internal fun ArticleListRow(article: Article, saved: Boolean, open: () -> Unit,
    bookmark: (() -> Unit)?, author: (() -> Unit)? = null, section: Int = 0) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=14.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(article.title,fontSize=17.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold,
                    maxLines=if(section==2) 16 else 3,overflow=TextOverflow.Ellipsis)
                if(article.summary.isNotBlank() && article.summary != article.title) Text(article.summary,fontSize=14.sp,lineHeight=21.sp,
                    maxLines=2,overflow=TextOverflow.Ellipsis,color=colors.onSurfaceVariant)
            }
            article.image?.takeIf { it.isNotBlank() }?.let {
                NativeImage(it,null,Modifier.size(78.dp).clip(RoundedCornerShape(10.dp)),crop=true)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            NativeAvatar(article.avatar,article.author,Modifier.size(26.dp),onClick=author)
            Column(Modifier.weight(1f).clickable(enabled=author!=null) { author?.invoke() }) {
                Text(article.author,fontSize=12.sp,lineHeight=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(article.published.isNotBlank()) Text(article.published,fontSize=11.sp,lineHeight=15.sp,
                    color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if (section == 3) Text("${article.comments ?: "—"} 回答",fontSize=13.sp,color=colors.onSurfaceVariant)
            else if (section != 2) ArticleStatistics(article)
            if(bookmark!=null) IconButton(bookmark) {
                Icon(if(saved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                    if(saved) "取消收藏" else "收藏",Modifier.size(21.dp))
            }
        }
    }
    HorizontalDivider(thickness=.5.dp,color=colors.onSurface.copy(alpha=.10f))
}

@Composable
private fun Statistic(icon: ImageVector, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, null, Modifier.size(13.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(if (value >= 10000) "${value / 1000 / 10f}万" else value.toString(), fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun GlassInput(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    password: Boolean = false, focus: FocusRequester? = null, secureInput: Boolean = password, onDone: () -> Unit = {}) {
    GlassPanel(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        BasicTextField(value, onValue, modifier = Modifier.fillMaxWidth().padding(18.dp)
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = label },
            singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
                else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secureInput) androidx.compose.ui.text.input.KeyboardType.Password
                else androidx.compose.ui.text.input.KeyboardType.Text, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onDone() }), decorationBox = { inner ->
                Box { if (value.isBlank()) Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() }
            })
    }
}

@Composable
private fun SearchGlass(query: String, setQuery: (String) -> Unit, close: () -> Unit, backdrop: GlassBackdrop, title: String) {
    BackHandler(onBack = close)
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .12f)).clickable { close() }
        .statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp), contentAlignment = Alignment.TopCenter) {
        GlassPanel(Modifier.fillMaxWidth().padding(top = 12.dp), backdrop, RoundedCornerShape(32.dp), onClick = {}) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                GlassInput(query, setQuery, "输入标题、作者或关键词", focus = focus, onDone = { manager.clearFocus(); close() })
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton("清除", { setQuery(""); close() }, Modifier.weight(1f), backdrop)
                    GlassButton("查看结果", { manager.clearFocus(); close() }, Modifier.weight(1f), backdrop, selected = true)
                }
            }
        }
    }
}

@Composable
private fun SettingsList(state: GardenState, account: AccountState, scroll: LazyListState,
    top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp, onLogin: () -> Unit, open: (String) -> Unit) {
    val theme = when(state.theme) {
        "light" -> "浅色"
        "dark" -> if(state.pureBlack) "纯黑" else "深色"
        else -> if(state.pureBlack) "系统 · 夜间纯黑" else "跟随系统"
    }
    val collapsePx = with(LocalDensity.current) { 58.dp.toPx() }
    val collapse = remember(scroll,collapsePx) { derivedStateOf {
        if (scroll.firstVisibleItemIndex>0) 1f else (scroll.firstVisibleItemScrollOffset/collapsePx).coerceAtMost(1f)
    } }
    val accountClick = { if(account.signedIn) open("账号") else onLogin() }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text("我的", Modifier.padding(start=4.dp).graphicsLayer {
                transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0f,.5f)
                scaleX=1f-.34f*collapse.value
                scaleY=scaleX
                alpha=1f-collapse.value
            },fontSize=34.sp,lineHeight=46.sp,fontWeight=FontWeight.SemiBold)
        }
        item { SettingsGroup {
            Row(Modifier.fillMaxWidth().clickable(onClick=accountClick).padding(18.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                NativeAvatar(account.avatar,account.displayName ?: "账号",Modifier.size(50.dp),onClick=accountClick)
                Text(account.displayName ?: if(account.checking) "正在验证账号…" else "登录博客园",
                    Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.outline)
            }
        } }
        item { SectionLabel("应用") }
        item { SettingsGroup {
            SettingRow(Icons.Outlined.Bookmarks, "我的收藏", null, { open("收藏") }); GroupDivider()
            SettingRow(Icons.Outlined.Palette, "外观", null, { open("外观") }, trailing={ SettingValue(theme) }); GroupDivider()
            SettingRow(Icons.AutoMirrored.Outlined.MenuBook, "阅读", null, { open("阅读") }, trailing={ SettingValue("${state.fontSize.toInt()} sp") }); GroupDivider()
            SettingRow(Icons.Outlined.AutoAwesome, "AI 总结", null, { open("AI 总结") }); GroupDivider()
            SettingRow(Icons.Outlined.Insights, "阅读统计", null, { open("阅读统计") }); GroupDivider()
            SettingRow(Icons.Outlined.SystemUpdate, "检查更新", null, { open("检查更新") }); GroupDivider()
            SettingRow(Icons.Outlined.Info, "关于", null, { open("关于") })
        } }
    }
}

@Composable
private fun SettingsDetail(page: String, state: GardenState, model: GardenViewModel, account: AccountState,
    onLogin: () -> Unit, onBack: () -> Unit) {
    val ambient = rememberGlassBackdrop(); val content = rememberGlassBackdrop()
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    var confirmLogout by remember { mutableStateOf(false) }
    val limit = with(LocalDensity.current) { 136.dp.toPx() }
    var pull by remember(page) { mutableFloatStateOf(0f) }
    val stretch by animateFloatAsState(pull / limit, spring(stiffness = 500f))
    val coverScroll = remember(page, limit) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (page != "账号" || source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
                pull = (pull + available.y * .6f).coerceAtMost(limit)
                return Offset(0f, available.y)
            }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull <= 0 || available.y >= 0) return Offset.Zero
                val delta = available.y.coerceAtLeast(-pull)
                pull += delta
                return Offset(0f, delta)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pull = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        LiquidBackdrop(Modifier.fillMaxSize().recordGlassBackdrop(ambient))
        LazyColumn(Modifier.fillMaxSize().nestedScroll(coverScroll).recordGlassBackdrop(content)
            .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = if (page == "账号") 0.dp else top + 110.dp, bottom = bottom + 40.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)) {
            if (page != "账号") item { Text(page, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 14.dp), fontSize = 36.sp, fontWeight = FontWeight.Bold) }
            if (page == "AI 总结") item { SummarySettings() }
            if (page == "阅读统计") item { ReadingStatistics(ambient) }
            if (page == "外观") {
                item { SectionLabel("外观") }
                item { GlassGroup(ambient) {
                    SettingRow(Icons.Outlined.Contrast, "主题", "跟随系统会自动切换浅色与深色主题。", {})
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "系统", "light" to "浅色", "dark" to "深色").forEach { (key, label) ->
                            GlassButton(label, { model.theme(key) }, Modifier.weight(1f), ambient, selected = state.theme == key)
                        }
                    }
                    GroupDivider()
                    SettingRow(Icons.Outlined.DarkMode, "纯黑夜间模式", "深色时使用纯黑背景；浅色模式不受影响。",
                        { model.pureBlack(!state.pureBlack) }, trailing = {
                            GlassToggle(state.pureBlack, ambient, "纯黑夜间模式") { model.pureBlack(it); true }
                        })
                    GroupDivider()
                    SettingRow(Icons.Outlined.Palette, "莫奈取色", if (Build.VERSION.SDK_INT >= 31) "使用系统壁纸动态配色" else "当前系统使用默认配色",
                        { model.dynamicColor(!state.dynamicColor) }, trailing = {
                            GlassToggle(state.dynamicColor, ambient, "莫奈取色") { model.dynamicColor(it); true }
                        })
                } }
            }
            if (page == "阅读") {
                item { SectionLabel("正文") }
                item { GlassGroup(ambient) {
                    SettingRow(Icons.Outlined.TextFields, "阅读字号", "${state.fontSize.toInt()} sp", {})
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GlassButton("−", { model.fontSize((state.fontSize - 2).coerceAtLeast(14f)) }, backdrop = ambient, enabled = state.fontSize > 14)
                        Text("保持好奇，持续分享。", Modifier.weight(1f), fontSize = state.fontSize.sp, lineHeight = (state.fontSize * 1.7).sp)
                        GlassButton("+", { model.fontSize((state.fontSize + 2).coerceAtMost(26f)) }, backdrop = ambient, enabled = state.fontSize < 26)
                    }
                } }
            }
            if (page == "检查更新") item { UpdatePreferences(ambient) }
            if (page == "账号") {
                item {
                    val name = account.displayName ?: "我的账号"
                    Box(Modifier.fillMaxWidth().height(top + 246.dp + 136.dp * stretch).clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))) {
                        PortraitCover(account.avatar, name, Modifier.matchParentSize())
                        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = .24f), Color.Black.copy(alpha = .78f)))))
                        Column(Modifier.align(Alignment.BottomCenter).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ZoomAvatar(account.avatar, name, Modifier.size(104.dp + 112.dp * stretch))
                            Text(name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("本地收藏  ·  ${state.bookmarks.size}", color = Color.White.copy(alpha = .86f))
                        }
                    }
                }
                item { GlassGroup(ambient) {
                    ProfileInformation(account)
                    GroupDivider()
                    SettingRow(Icons.Outlined.Refresh, "刷新账号", null, model::refreshAccount)
                    GroupDivider()
                    SettingRow(Icons.Outlined.Logout, if (confirmLogout) "确认退出登录" else "退出登录", "退出账号和评论，保留本地收藏", {
                        if (confirmLogout) { model.logout(); onBack() } else confirmLogout = true
                    })
                } }
                if (!account.signedIn) item { GlassButton("验证账号", onLogin, Modifier.fillMaxWidth(), ambient) }
            }
            if (page == "关于") {
                item { GlassPanel(Modifier.fillMaxWidth(), ambient, RoundedCornerShape(36.dp)) {
                    val colors = MaterialTheme.colorScheme
                    Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(colors.primary.copy(alpha = .26f), colors.tertiary.copy(alpha = .14f), Color.Transparent)
                    )).padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val link = "https://github.com/${dev.garden.reader.features.ReleaseUpdates.REPOSITORY}"
                    GlassPanel(Modifier.size(78.dp), shape = CircleShape) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CnblogsMark(Modifier.size(48.dp)) }
                    }
                    Text("博客园", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("v${dev.garden.reader.features.ReleaseUpdates.VERSION}", Modifier.clip(CircleShape)
                        .background(colors.primaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                        color = colors.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                    val annotated = androidx.compose.ui.text.buildAnnotatedString {
                        pushLink(androidx.compose.ui.text.LinkAnnotation.Clickable(link) {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
                            try {
                                context.startActivity(android.content.Intent(intent).setPackage("com.github.android"))
                            } catch (_: android.content.ActivityNotFoundException) {
                                runCatching { context.startActivity(intent) }
                            }
                        })
                        append(link)
                        pop()
                    }
                    Text(annotated, color = MaterialTheme.colorScheme.primary)
                } } }
            }
        }
        EdgeVeil(content, true, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(top + if (page == "账号") 12.dp else 112.dp))
        GestureBarVeil(content, Modifier.align(Alignment.BottomCenter))
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回我的", onBack,
                backdrop = if (page == "关于") ambient else content)
        }
    }
}

@Composable private fun SectionLabel(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .75f))
}
@Composable private fun GlassGroup(backdrop: GlassBackdrop, content: @Composable ColumnScope.() -> Unit) {
    GlassPanel(Modifier.fillMaxWidth(), backdrop, RoundedCornerShape(32.dp)) { Column(Modifier.fillMaxWidth(), content = content) }
}
@Composable private fun GroupDivider() {
    HorizontalDivider(Modifier.padding(start = 63.dp, end = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
}
@Composable private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer), content = content)
}
@Composable private fun SettingValue(value:String) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(value, fontSize=14.sp, color=MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Outlined.ChevronRight,null,Modifier.size(20.dp),MaterialTheme.colorScheme.outline)
    }
}

@Composable private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, click: () -> Unit,
    trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 20.dp, vertical = 19.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, Modifier.size(27.dp), MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) Text(subtitle, fontSize = 12.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) trailing() else Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun GlassToggle(checked: Boolean, backdrop: GlassBackdrop, label: String, change: (Boolean) -> Boolean) {
    var rejectedRevision by remember { mutableIntStateOf(0) }
    key(rejectedRevision) {
        io.github.neoruaa.glasmio.ui.GlasmioSwitch(
            checked = checked,
            // The lens previews changes before the app accepts them. Recreate only for a
            // rejected/pending permission change so it cannot look enabled without permission.
            onCheckedChange = { if (it != checked && !change(it)) rejectedRevision++ },
            modifier = Modifier.sizeIn(minHeight = 48.dp).semantics {
                contentDescription = label
                stateDescription = if (checked) "已开启" else "已关闭"
            },
            backdrop = backdrop,
            onTintColor = MaterialTheme.colorScheme.primary,
        )
    }
}
