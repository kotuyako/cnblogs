package dev.garden.reader.ui

import android.content.Intent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.geometry.Offset
import dev.garden.reader.features.ScrollChrome
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.withLink
import dev.garden.reader.features.ReaderNavigation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.garden.reader.GardenState
import dev.garden.reader.GardenViewModel
import dev.garden.reader.data.NativeBlock
import dev.garden.reader.data.NativeDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(state: GardenState, model: GardenViewModel, onBack: () -> Unit, onLogin: () -> Unit,
    onAuthor: (dev.garden.reader.data.Article) -> Unit = {}, visible: Boolean = true,
    onCommentAuthor: (dev.garden.reader.features.AuthorRef) -> Unit = {}) {
    val article = state.selected ?: return
    val account by model.account.state.collectAsStateWithLifecycle()
    val backdrop = rememberGlassBackdrop()
    val scroll = rememberLazyListState()
    val summaryBackdrop = rememberGlassBackdrop()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val chapterOffset = with(density) { -(WindowInsets.statusBars.getTop(this) + 66.dp.roundToPx()) }
    val accent = Color(0xFFD32B2B)
    val menu = remember(article.url) { LiquidMenu() }
    val toc = menu.origin != null
    var comments by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    val summary = remember(article.url, state.body) { ArticleSummary() }
    val summaryScope = key(article.url, state.body) { rememberCoroutineScope() }
    var parseError by remember(state.body) { mutableStateOf(false) }
    val blocks by produceState<List<NativeBlock>>(emptyList(), state.body) {
        value = try {
            withContext(Dispatchers.Default) { state.body?.let(NativeDocument::parse).orEmpty() }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { parseError = true; emptyList() }
    }
    val pictures = remember(blocks) { blocks.mapIndexedNotNull { index,b ->
        b.source?.takeIf { b.kind == "image" }?.let { index to it }
    }.toMap() }
    val gallery = remember(pictures) { pictures.values.toList() }
    val tables = remember(blocks) {
        var group = 0
        blocks.map { block ->
            if (block.tableRow?.first == true) group++
            group
        }
    }
    val tableScrolls = remember(blocks) { mutableMapOf<Int, androidx.compose.foundation.ScrollState>() }
    TrackReading(article.url, visible && !state.bodyLoading && state.bodyError == null && blocks.isNotEmpty() && !toc && !comments)
    val direction = remember(scroll,density) {
        val detector = ScrollChrome(with(density) { 16.dp.toPx() })
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) detector.update(consumed.y)?.let { chrome = it }
                if (!scroll.canScrollBackward) chrome = true
                return Offset.Zero
            }
        }
    }
    val bottomInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val topInset = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LiquidBackdrop(Modifier.fillMaxSize().recordGlassBackdrop(summaryBackdrop))
        LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().nestedScroll(direction)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val up = waitForUpOrCancellation()
                    if (up != null && up.uptimeMillis-down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                        (up.position-down.position).getDistance() < viewConfiguration.touchSlop) chrome = true
                }
            }.recordGlassBackdrop(backdrop)
            .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(bottom = 118.dp + bottomInset)) {
            item(key = "title") {
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 76.dp, bottom = 18.dp)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Text(article.title, Modifier.padding(start = 20.dp, end = 20.dp).authorTitle(article.url,true),
                            fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NativeAvatar(article.avatar, article.author, Modifier.size(40.dp)) { onAuthor(article) }
                        Column(Modifier.weight(1f).clickable { onAuthor(article) }) {
                            Text(article.author,fontSize=15.sp,fontWeight=FontWeight.Medium)
                            Text(article.published.take(19),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (blocks.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        SummaryCard(summary, summaryBackdrop) { summary.toggle(summaryScope, context, state.body.orEmpty()) }
                    }
                }
            }
            if (state.bodyLoading) item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
                }
            }
            (state.bodyError ?: if (parseError) "正文格式异常，请重试" else null)?.let { error -> item(key = "error") {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(error)
                    if (!account.siteVerified && article.url.startsWith("https://news.cnblogs.com/"))
                        GlassButton("登录博客园", onLogin)
                    GlassButton("重新加载", { model.open(article) })
                }
            } }
            itemsIndexed(blocks, key = { index, _ -> "block-$index" }) { index, block ->
                val openLink: (String) -> Unit = { link ->
                    val target = ReaderNavigation.target(link, article.url, blocks)
                    if (target != null) {
                        scope.launch { scroll.animateScrollToItem(target, chapterOffset) }
                    } else if (link.startsWith("#")) {
                        android.widget.Toast.makeText(context, "正文没有提供该章节锚点", android.widget.Toast.LENGTH_SHORT).show()
                    } else dev.garden.reader.data.ContentParser.safeWebUrl(link)?.let { url ->
                        // Explicitly tapped ordinary links use the system; no WebView is embedded.
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                    }
                }
                val table = block.tableRow
                if (table != null) {
                    val horizontal = remember(tableScrolls, tables[index]) {
                        tableScrolls.getOrPut(tables[index]) { androidx.compose.foundation.ScrollState(0) }
                    }
                    ArticleTableRow(table, horizontal, state.fontSize, openLink)
                } else if (index in pictures) {
                    NativeImage(pictures.getValue(index), block.caption, Modifier.fillMaxWidth().padding(20.dp),
                        gallery = gallery, start = pictures.keys.indexOf(index))
                } else NativeArticleBlock(block, state.fontSize,
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), openLink)
            }
            if (!state.bodyLoading && state.bodyError == null && blocks.isNotEmpty()) item(key = "end") {
                Text("— 全文完 · 内容版权归原作者所有 —", Modifier.fillMaxWidth().padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
            if (!state.bodyLoading && state.bodyError == null && blocks.isNotEmpty() &&
                dev.garden.reader.features.CommentTarget.from(article)?.news == false) item(key = "official-comments") {
                ArticleCommentsPreview(article, model.account, { comments = true }, onLogin)
            }
        }
        EdgeVeil(backdrop, true, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(topInset + 62.dp))
        GestureBarVeil(backdrop, Modifier.align(Alignment.BottomCenter))
        AnimatedVisibility(chrome || toc, Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it }, exit = slideOutVertically { -it }) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp),
                horizontalArrangement=Arrangement.SpaceBetween) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack,"返回文章列表",onBack,backdrop=backdrop)
                GlassPanel(Modifier.size(44.dp).graphicsLayer { alpha = if(menu.origin == Origin.Aa) 0f else 1f },backdrop,androidx.compose.foundation.shape.CircleShape) {
                    with(menu) { Trigger(Origin.Aa,"阅读设置") { Text("Aa",fontSize=18.sp,fontWeight=FontWeight.Medium) } }
                }
            }
        }
        val full = chrome || toc
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=16.dp,vertical=8.dp)) {
            GlassPanel(Modifier.animateContentSize(spring(.9f,450f),alignment=Alignment.BottomCenter),
                backdrop, androidx.compose.foundation.shape.CircleShape) {
                Row(Modifier.height(if(full) 58.dp else 46.dp).padding(horizontal=6.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    TextButton({ comments = true },Modifier.widthIn(max=134.dp)) {
                        Icon(Icons.Outlined.ChatBubbleOutline,null,Modifier.size(19.dp))
                        Text(article.comments?.let { "评论 $it" } ?: "评论",Modifier.padding(start=6.dp),maxLines=1,
                            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (!full) IconButton({ chrome=true }) { Icon(Icons.Outlined.ExpandLess,"展开工具栏") }
                    else {
                    val saved = state.bookmarks.any { it.url == article.url }
                    IconButton({ model.bookmark(article) }) {
                        Icon(if (saved) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            if (saved) "取消收藏" else "收藏", tint = if (saved) accent else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
                    }, "分享文章")) }) { Icon(Icons.Outlined.IosShare, "分享") }
                    with(menu) { Trigger(Origin.More,"更多") { Icon(Icons.Outlined.MoreHoriz, "更多") } }
                    }
                }
            }
        }
        menu.Host(backdrop) { screen ->
            when (screen) {
                Origin.More -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp)) {
                    TextButton({menu.enter(Origin.Contents)},Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.FormatListBulleted,null)
                        Text("文章目录",Modifier.weight(1f).padding(start=12.dp))
                        Icon(Icons.Outlined.ChevronRight,null)
                    }
                    TextButton({menu.enter(Origin.Aa)},Modifier.fillMaxWidth()) {
                        Text("Aa",fontSize=18.sp)
                        Text("阅读设置",Modifier.weight(1f).padding(start=12.dp))
                        Icon(Icons.Outlined.ChevronRight,null)
                    }
                    HorizontalDivider()
                    TextButton({ menu.close(); scope.launch { scroll.animateScrollToItem(0) } },Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.VerticalAlignTop,null)
                        Text("回到顶部",Modifier.weight(1f).padding(start=12.dp))
                    }
                }
                Origin.Aa -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    TextButton(menu::back) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回")
                        Text("阅读字号", Modifier.padding(start=8.dp))
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,
                        verticalAlignment=Alignment.CenterVertically) {
                        TextButton({model.fontSize(state.fontSize-1f)},enabled=state.fontSize>14f) { Text("A−",fontSize=16.sp) }
                        Text("${state.fontSize.toInt()} sp",fontSize=state.fontSize.sp)
                        TextButton({model.fontSize(state.fontSize+1f)},enabled=state.fontSize<26f) { Text("A+",fontSize=22.sp) }
                    }
                    TextButton({model.fontSize(17f)},Modifier.fillMaxWidth()) { Text("恢复默认") }
                }
                Origin.Contents -> LazyColumn(Modifier.fillMaxWidth().heightIn(max=410.dp).padding(horizontal=18.dp),
                    contentPadding=PaddingValues(vertical=10.dp)) {
                    item { TextButton(menu::back) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回")
                        Text("文章目录",Modifier.padding(start=8.dp))
                    } }
                    if (blocks.none { it.kind == "heading" }) item {
                        Text("这篇文章没有章节标题",Modifier.padding(vertical=16.dp))
                    }
                    blocks.forEachIndexed { index, block -> if(block.kind=="heading") item {
                        Text(block.text,Modifier.fillMaxWidth().clickable {
                            menu.close()
                            scope.launch { scroll.animateScrollToItem(ReaderNavigation.blockItem(index),chapterOffset) }
                        }.padding(start=((block.level-1).coerceIn(0,5)*10).dp,top=14.dp,bottom=14.dp))
                    } }
                }
                else -> Unit
            }
        }
        if (comments) CommentsSheet(article, model.account, backdrop, onLogin,
            { comments=false }, onCommentAuthor, visible)
    }
}

@Composable
private fun ArticleTableRow(row: dev.garden.reader.data.NativeTableRow, scroll: androidx.compose.foundation.ScrollState,
    fontSize: Float, onLink: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = if (row.first) 23.dp else 0.dp, topEnd = if (row.first) 23.dp else 0.dp,
        bottomStart = if (row.last) 23.dp else 0.dp, bottomEnd = if (row.last) 23.dp else 0.dp)
    val grid = colors.outline.copy(alpha = .33f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp)
        .padding(top = if (row.first) 12.dp else 0.dp, bottom = if (row.last) 12.dp else 0.dp)
        .clip(shape).background(colors.surfaceContainerLow)) {
        val width = maxOf(maxWidth, (row.widths.size.coerceAtMost(48) * 112).dp)
        Row(Modifier.horizontalScroll(scroll).width(width).height(IntrinsicSize.Min)) {
            var index = 0
            row.cells.forEach { cell ->
                val firstCell = index == 0
                val weight = row.widths.drop(index).take(cell.columns).sum().coerceAtLeast(1f)
                index += cell.columns
                val styled = buildAnnotatedString {
                    cell.spans.forEach { span ->
                        val style = SpanStyle(color = if (span.code) colors.tertiary else if (span.link != null) colors.primary else colors.onSurface,
                            fontFamily = if (span.code) FontFamily.Monospace else null,
                            fontWeight = if (span.bold || cell.header) FontWeight.SemiBold else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null)
                        if (!span.link.isNullOrBlank() && span.text.isNotEmpty()) withLink(LinkAnnotation.Clickable(span.link, TextLinkStyles(style = style),
                            { onLink(span.link) })) { append(span.text) }
                        else withStyle(style) { append(span.text) }
                    }
                }
                Box(Modifier.weight(weight).fillMaxHeight().heightIn(min = 48.dp)
                    .then(if (cell.header) Modifier.background(colors.surfaceContainerHighest) else Modifier)
                    .drawBehind {
                        val stroke = .5.dp.toPx()
                        if (!firstCell) drawLine(grid, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(0f,size.height),stroke)
                        if (!row.last) drawLine(grid, androidx.compose.ui.geometry.Offset(0f,size.height-stroke), androidx.compose.ui.geometry.Offset(size.width,size.height-stroke),stroke)
                    }.padding(horizontal = 14.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(styled, fontSize = fontSize.coerceAtLeast(16f).sp, lineHeight = (fontSize * 1.5f).sp)
                }
            }
            if (index < row.widths.size) Spacer(Modifier.weight(row.widths.drop(index).sum()).fillMaxHeight().border(.5.dp, grid))
        }
    }
}

@Composable
internal fun NativeArticleBlock(block: NativeBlock, fontSize: Float, modifier: Modifier, onLink: ((String) -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    if (block.kind == "code") { NativeCodeBlock(block, fontSize, modifier); return }
    if (block.kind == "image") {
        NativeImage(block.source ?: return, block.caption.ifBlank { "文章配图" }, modifier.clip(RoundedCornerShape(5.dp)))
        return
    }
    if (block.kind == "rule") { HorizontalDivider(modifier.padding(vertical = 12.dp)); return }
    val text = buildAnnotatedString {
        block.spans.forEach { span ->
            val style = SpanStyle(fontWeight = if (span.bold) FontWeight.Bold else null,
                fontStyle = if (span.italic) FontStyle.Italic else null,
                fontFamily = if (span.code) FontFamily.Monospace else null,
                color = if (span.link != null) colors.primary else Color.Unspecified,
                background = if (span.code) colors.surfaceContainer else Color.Unspecified)
            if (!span.link.isNullOrBlank() && span.text.isNotEmpty() && onLink != null) {
                withLink(LinkAnnotation.Clickable(span.link, TextLinkStyles(style = style), { onLink(span.link) })) { append(span.text) }
            } else withStyle(style) { append(span.text) }
        }
    }
    val code = block.kind in setOf("code", "table")
    val decoration = when {
        code -> Modifier.clip(RoundedCornerShape(10.dp)).background(colors.surfaceContainerLow)
            .horizontalScroll(rememberScrollState()).padding(14.dp)
        block.kind == "quote" -> Modifier.background(colors.onSurface.copy(alpha = .13f), RoundedCornerShape(5.dp)).padding(16.dp)
        else -> Modifier
    }
    SelectionContainer(modifier) {
        Text(text, decoration, fontSize = when {
            code -> (fontSize - 3).sp
            block.kind == "heading" -> (fontSize + (5 - block.level).coerceAtLeast(0)).sp
            else -> fontSize.sp
        }, lineHeight = (fontSize * 30f / 17f).sp,
            fontFamily = if (code) FontFamily.Monospace else FontFamily.Default,
            fontWeight = if (block.kind == "heading") FontWeight.Bold else FontWeight.Normal,
            color = colors.onSurface, letterSpacing = if (code) 0.sp else 0.3.sp)
    }
}
