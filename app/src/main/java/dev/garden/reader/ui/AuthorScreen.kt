package dev.garden.reader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.garden.reader.AuthorViewModel
import dev.garden.reader.account.GardenAccountSession
import dev.garden.reader.data.Article
import dev.garden.reader.features.*
import kotlinx.coroutines.*

internal enum class PostOrder(val label: String) { Latest("最新发布"), Views("阅读最多"), Likes("推荐最多"), Comments("评论最多") }

internal fun authorPosts(source: List<Article>, query: String, order: PostOrder): List<Article> {
    val term = query.trim()
    val matches = if (term.isEmpty()) source else source.filter {
        it.title.contains(term,true) || it.summary.contains(term,true)
    }
    return when(order) {
        PostOrder.Latest -> matches.sortedByDescending { it.published }
        PostOrder.Views -> matches.sortedByDescending { it.views }
        PostOrder.Likes -> matches.sortedByDescending { it.likes }
        PostOrder.Comments -> matches.sortedByDescending { it.comments }
    }
}

private enum class Panel { Search, Actions, Sort }

internal data class AuthorTransition(val scope: SharedTransitionScope, val detailUrl: String?)
internal val LocalAuthorTransition = staticCompositionLocalOf<AuthorTransition?> { null }

@Composable
internal fun Modifier.authorTitle(url: String, detail: Boolean): Modifier {
    val transition = LocalAuthorTransition.current ?: return this
    return with(transition.scope) {
        this@authorTitle.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState("post:$url"),
            visible = (transition.detailUrl == url) == detail,
            boundsTransform = { _, _ -> spring(dampingRatio=.9f, stiffness=430f) })
    }
}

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
    val scroll = rememberLazyListState()
    val backdrop = rememberGlassBackdrop()
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val colors = MaterialTheme.colorScheme
    val name = state.articles.firstOrNull { it.author.isNotBlank() }?.author ?: author.name.ifBlank { author.blog }
    val avatar = state.articles.firstNotNullOfOrNull { it.avatar } ?: author.avatar
    val photo by produceState<android.graphics.Bitmap?>(null,avatar) {
        value = try { avatar?.let { portrait(it) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
    val tint by produceState(colors.primary,photo,colors.primary) {
        val image = photo
        value = if (image == null) colors.primary else withContext(Dispatchers.Default) {
            val samples = IntArray(24*24) { i ->
                image.getPixel((i%24)*image.width/24, (i/24)*image.height/24)
            }
            dominantTone(samples)?.let { Color(it) } ?: colors.primary
        }
    }
    val glow by animateColorAsState(tint, spring(stiffness = 120f))
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(PostOrder.Latest) }
    val posts = remember(state.articles, query, order) { authorPosts(state.articles,query,order) }
    val scope = rememberCoroutineScope()
    val search = panel == Panel.Search
    fun dismiss() { if (search) query = ""; panel = null }
    BackHandler(panel != null) { dismiss() }
    val pull = rememberPullToRefreshState()
    val stretch = animateFloatAsState(pull.distanceFraction.coerceAtMost(1.6f),
        spring(dampingRatio=.74f,stiffness=450f))
    val profileHeight = 110.dp
    val listTop = top + 66.dp
    val details = listOfNotNull(state.profile?.title, state.profile?.subtitle)
        .filter { it.isNotBlank() && !it.equals(name,true) && !it.equals(author.blog,true) }.distinct()
    val infoHeight = if (details.isEmpty()) 0.dp else 52.dp
    val travel = profileHeight + infoHeight
    val density = LocalDensity.current
    val distance = with(density) { travel.toPx() }
    val collapse = remember(scroll,distance) { derivedStateOf {
        if (scroll.firstVisibleItemIndex > 0) 1f else (scroll.firstVisibleItemScrollOffset/distance).coerceIn(0f,1f)
    } }
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        val screen = maxWidth
        val menuLimit = (maxHeight-listTop-travel-56.dp).coerceAtLeast(112.dp)
        PullToRefreshBox(state.refreshing, model::refresh, Modifier.fillMaxSize(), state=pull, indicator={}) {
            Box(Modifier.fillMaxSize().recordGlassBackdrop(backdrop).background(colors.background)) {
                Box(Modifier.fillMaxWidth().height(listTop+310.dp).graphicsLayer {
                    alpha = 1f - .78f * collapse.value
                }.drawWithCache {
                    val wash = Brush.radialGradient(listOf(glow.copy(alpha=.32f),glow.copy(alpha=.11f),Color.Transparent),
                        center=Offset(size.width*.18f,size.height*.28f),radius=size.height*.72f)
                    onDrawBehind { drawRect(wash) }
                })
                LazyColumn(state=scroll, modifier=Modifier.fillMaxSize().graphicsLayer {
                    translationY = stretch.value * 42.dp.toPx()
                },contentPadding=PaddingValues(start=18.dp,end=18.dp,top=listTop,bottom=bottom+48.dp)) {
                    item("profile") {
                        Column(Modifier.height(travel)) {
                            Spacer(Modifier.height(profileHeight))
                            if (details.isNotEmpty()) Text(details.joinToString(" · "),Modifier.graphicsLayer {
                                alpha = (1f - collapse.value * 2).coerceAtLeast(0f)
                            },fontSize=14.sp,lineHeight=21.sp,color=colors.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                        }
                    }
                    item("section") { Spacer(Modifier.height(56.dp)) }
                    if (presentation.stale) item { Text("本次刷新失败，显示上次读取的资料") }
                    state.profileError?.let { error -> item("profileError") {
                        RetryLine("资料读取失败：$error","重试资料",model::refresh)
                    } }
                    if (!state.refreshing && state.error == null && posts.isEmpty()) item("empty") {
                        Text(if (query.isBlank()) "暂无公开文章" else "已加载文章中没有匹配项",
                            Modifier.padding(vertical=24.dp),color=colors.onSurfaceVariant)
                    }
                    items(posts,key={it.url},contentType={"post"}) { post ->
                        AuthorPost(post) { open(post) }
                    }
                    state.error?.let { error -> item("postError") {
                        RetryLine("文章读取失败：$error","重试文章") {
                            if ((state.failedPage ?: 1)>1) model.more() else model.refresh()
                        }
                    } }
                    if (state.loadingMore) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else if (state.hasMore && state.error == null) item {
                        TextButton(model::more,Modifier.fillMaxWidth(),enabled=!state.refreshing) { Text("加载下一页") }
                    }
                }
            }
        }
        EdgeVeil(backdrop,true,Modifier.align(Alignment.TopCenter).fillMaxWidth().height(listTop+8.dp))
        val expanded by animateFloatAsState(if(search) 1f else 0f,spring(.84f,460f))
        val compact by remember(collapse) { derivedStateOf { collapse.value > .94f } }
        var zoom by remember { mutableStateOf(false) }
        if (zoom && avatar != null) androidx.compose.ui.window.Dialog({zoom=false}) {
            PortraitCover(avatar,name,Modifier.fillMaxWidth().aspectRatio(1f).clickable { zoom=false },true)
        }
        // Keep the same portrait and label alive across the two positions.
        val center = ((screen - 168.dp)/2).coerceAtLeast(52.dp)
        val room = (screen - 122.dp).coerceAtLeast(40.dp)
        Box(Modifier.offset {
            val f = collapse.value
            IntOffset((18.dp + (center - 18.dp)*f).roundToPx(),
                (listTop + 20.dp - 86.dp*f + 42.dp*stretch.value).roundToPx())
        }.size(68.dp).graphicsLayer {
            scaleX=1f-.55f*collapse.value; scaleY=scaleX; alpha=1f-expanded
        }) {
            if (!search) GlassPanel(Modifier.fillMaxSize(),backdrop,CircleShape,
                onClick={zoom=photo!=null}) {
                val image = photo
                if (image == null) Icon(Icons.Outlined.AccountCircle,name,Modifier.align(Alignment.Center).size(48.dp))
                else Image(image.asImageBitmap(),name,Modifier.fillMaxSize().padding(3.dp).clip(CircleShape),
                    contentScale=androidx.compose.ui.layout.ContentScale.Crop)
            }
        }
        if (!search) {
            Text(name,Modifier.offset {
                val f=collapse.value
                IntOffset((102.dp+(center-46.dp)*f).roundToPx(),(listTop+24.dp-72.dp*f+42.dp*stretch.value).roundToPx())
            }.width(if(compact) ((screen-120.dp-center)/.68f).coerceIn(40.dp,room) else room)
                .graphicsLayer {
                    transformOrigin=TransformOrigin(0f,.5f)
                    scaleX=1f-.32f*collapse.value;scaleY=scaleX
                    alpha=1f-expanded
                },fontSize=24.sp,lineHeight=30.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("@${author.blog}",Modifier.offset {
                IntOffset(102.dp.roundToPx(),(listTop+58.dp-72.dp*collapse.value+42.dp*stretch.value).roundToPx())
            }.width(room).graphicsLayer { alpha=(1f-collapse.value*2).coerceAtLeast(0f) },
                color=colors.onSurfaceVariant,fontSize=14.sp,fontWeight=FontWeight.Normal,maxLines=1)
        }
        Row(Modifier.fillMaxWidth().offset {
            IntOffset(0,(listTop + travel*(1f-collapse.value)+42.dp*stretch.value).roundToPx())
        }.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
            val heading = state.profile?.postCount?.let { "文章  $it" } ?: "文章"
            if (compact) GlassPanel(Modifier.height(44.dp),backdrop,CircleShape) {
                Text(heading,Modifier.padding(horizontal=14.dp),fontWeight=FontWeight.Medium)
            } else Text(heading,Modifier.padding(start=2.dp),fontSize=19.sp,fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            GlassPanel(Modifier.height(44.dp),backdrop,CircleShape) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(order.label,Modifier.padding(start=14.dp),fontSize=13.sp)
                    LensIcon(Icons.Outlined.Sort,"排序") { panel=Panel.Sort }
                }
            }
        }
        val menu = panel == Panel.Actions || panel == Panel.Sort
        if (menu) Box(Modifier.fillMaxSize().clickable(interactionSource=null,indication=null) { dismiss() })
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=10.dp),
            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            GlassPanel(Modifier.size(44.dp),backdrop,CircleShape) {
                LensIcon(Icons.AutoMirrored.Outlined.ArrowBack,"返回") { if(panel!=null) dismiss() else back() }
            }
            GlassPanel(Modifier.width(92.dp+(screen-180.dp)*expanded).height(44.dp),backdrop,CircleShape) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(search) {
                        val focus=remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        BasicTextField(query,{query=it},Modifier.weight(1f).padding(start=16.dp).focusRequester(focus),
                            singleLine=true,cursorBrush=SolidColor(colors.primary),
                            textStyle=MaterialTheme.typography.bodyMedium.copy(color=colors.onSurface),
                            decorationBox={ inner -> Box { if(query.isEmpty()) Text("搜索已加载文章",fontSize=14.sp,color=colors.onSurfaceVariant);inner() } })
                        LensIcon(Icons.Outlined.Close,"关闭搜索") { dismiss() }
                    } else {
                        LensIcon(Icons.Outlined.Search,"搜索") {
                            panel=Panel.Search
                            scope.launch { scroll.animateScrollToItem(1) }
                        }
                        LensIcon(Icons.Outlined.MoreHoriz,"更多") { panel=if(menu) null else Panel.Actions }
                    }
                }
            }
        }
        if (state.refreshing || pull.distanceFraction>0f) Box(Modifier.align(Alignment.TopCenter).padding(top=listTop)) {
            FeedRefreshIndicator(state.refreshing,pull.distanceFraction)
        }
        // Keep the menu contents and anchor stable during its exit spring.
        var sortMenu by remember { mutableStateOf(panel == Panel.Sort) }
        LaunchedEffect(panel) { if (menu) sortMenu = panel == Panel.Sort }
        AnimatedVisibility(menu,Modifier.align(Alignment.TopEnd).padding(end=16.dp).offset {
            IntOffset(0,(listTop+if(sortMenu) travel*(1f-collapse.value)+50.dp else 0.dp).roundToPx())
        },enter=scaleIn(spring(.79f,440f),.38f,TransformOrigin(.92f,0f))+fadeIn(),
            exit=scaleOut(targetScale=.55f,transformOrigin=TransformOrigin(.92f,0f))+fadeOut()) {
            GlassPanel(Modifier.width(202.dp).heightIn(max=menuLimit),backdrop,RoundedCornerShape(26.dp)) {
                Column(Modifier.padding(8.dp).verticalScroll(rememberScrollState())) {
                    if(sortMenu) {
                        Text("已加载文章排序",Modifier.padding(12.dp),style=MaterialTheme.typography.labelMedium)
                        PostOrder.entries.forEach { option ->
                            TextButton({
                                order=option;dismiss()
                                scope.launch { scroll.animateScrollToItem(1) }
                            },Modifier.fillMaxWidth()) {
                                Text(option.label,Modifier.weight(1f))
                                if(order==option) Icon(Icons.Outlined.Check,null)
                            }
                        }
                    } else {
                        TextButton({dismiss(); model.refresh()},Modifier.fillMaxWidth()) { Text("刷新主页") }
                        TextButton({
                            dismiss()
                            context.startActivity(android.content.Intent.createChooser(
                                android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,author.url)
                                },"分享博客"))
                        },Modifier.fillMaxWidth()) { Text("分享博客") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RetryLine(message:String,label:String,retry:()->Unit) {
    Column { Text(message,color=MaterialTheme.colorScheme.error); TextButton(retry) { Text(label) } }
}

@Composable
private fun LensIcon(icon:ImageVector,label:String,click:()->Unit) {
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val force=animateFloatAsState(if(pressed) 1f else 0f,spring(.56f,620f))
    Box(Modifier.size(44.dp).graphicsLayer {
        scaleX=1f-.06f*force.value; scaleY=1f-.15f*force.value
        translationY=force.value*1.dp.toPx()
    }.clip(CircleShape).drawWithCache {
        val shine=Brush.radialGradient(listOf(Color.White.copy(alpha=.42f),Color.Transparent),
            Offset(size.width*.35f,size.height*.15f),size.height)
        onDrawBehind { drawRect(shine,alpha=force.value.coerceIn(0f,1f)) }
    }.clickable(interaction,null,role=androidx.compose.ui.semantics.Role.Button,onClick=click),
        contentAlignment=Alignment.Center) { Icon(icon,label,Modifier.size(23.dp)) }
}

@Composable
private fun AuthorPost(article:Article,click:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick=click).padding(vertical=16.dp)) {
        Text(article.title,Modifier.authorTitle(article.url,false),fontSize=17.sp,lineHeight=25.sp,fontWeight=FontWeight.Medium,
            maxLines=3,overflow=TextOverflow.Ellipsis)
        if(article.summary.isNotBlank()) Text(article.summary,Modifier.padding(top=6.dp),fontSize=14.sp,
            lineHeight=21.sp,fontWeight=FontWeight.Normal,maxLines=2,overflow=TextOverflow.Ellipsis,
            color=colors.onSurfaceVariant)
        Row(Modifier.padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(article.published,Modifier.weight(1f),fontSize=12.sp,maxLines=1,
                overflow=TextOverflow.Ellipsis,color=colors.onSurfaceVariant)
            ArticleStatistics(article)
        }
    }
    HorizontalDivider(thickness=.5.dp,color=colors.onSurface.copy(alpha=.09f))
}

internal fun dominantTone(samples:IntArray):Int? {
    val bins=IntArray(512)
    var best=-1
    for (pixel in samples) {
        if (pixel ushr 24 < 160) continue
        val r=pixel shr 16 and 255
        val g=pixel shr 8 and 255
        val b=pixel and 255
        if(maxOf(r,g,b)-minOf(r,g,b)<22) continue
        val bin=(r shr 5)*64+(g shr 5)*8+(b shr 5)
        bins[bin]++
        if(best<0 || bins[bin]>bins[best]) best=bin
    }
    if(best<0) return null
    return 0xff101010.toInt() or ((best shr 6) shl 21) or (((best shr 3) and 7) shl 13) or ((best and 7) shl 5)
}
