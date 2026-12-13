package dev.garden.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.garden.reader.data.Article
import dev.garden.reader.features.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommentsState(val items: List<NativeComment> = emptyList(), val page: Int = 0,
    val loading: Boolean = false, val hasMore: Boolean = false, val posting: Boolean = false,
    val error: String? = null, val failedPage: Int? = null, val notice: String? = null,
    val draft: String = "", val source: String? = null, val uncertain: Boolean = false,
    val webLoginRequired: Boolean = false, val oauthRead: Boolean = false, val siteWrite: Boolean = false)

class CommentsViewModel(private val article: Article, private val repository: CommentDataSource) : ViewModel() {
    private val target = CommentTarget.from(article)
    private val mutable = MutableStateFlow(CommentsState())
    val state = mutable.asStateFlow()
    private var readJob: Job? = null
    private var generation = 0
    private var authorization: Triple<Boolean, Long, Long>? = null
    private var readToken: String? = null
    fun useReadToken(value: String?) {
        if (state.value.posting) return
        readToken = value?.trim()?.takeIf { it.isNotEmpty() }
        mutable.update { CommentsState(draft = it.draft, uncertain = it.uncertain, oauthRead = readToken != null) }
        refresh()
    }
    override fun onCleared() { readToken = null }
    fun start(loggedIn: Boolean, revision: Long = 0, siteRevision: Long = 0) {
        val next = Triple(loggedIn, revision, siteRevision)
        if (authorization != next) {
            authorization = next
            readToken = null
            readJob?.cancel()
            generation++
            mutable.update { CommentsState(draft = it.draft, uncertain = it.uncertain || it.posting) }
            refresh()
        }
        else if (state.value.page == 0 && !state.value.loading && state.value.error == null) refresh()
    }
    fun draft(value: String) { if (!state.value.posting && value.length <= 4000) mutable.update { it.copy(draft = value) } }
    fun refresh() { if (!state.value.posting) load(1) }
    fun more() { if (state.value.hasMore && !state.value.loading && !state.value.posting) load(state.value.page + 1) }
    fun retry() { if (!state.value.loading && !state.value.posting) load(state.value.failedPage ?: 1) }
    private fun load(page: Int) {
        val destination = target ?: run { mutable.update { it.copy(error = "无法可靠识别博文 blogApp 和文章 ID") }; return }
        readJob?.cancel(); val ticket = ++generation
        mutable.update { it.copy(loading = true, error = null, failedPage = null, webLoginRequired = false) }
        readJob = viewModelScope.launch {
            try {
                val token = readToken
                val result = if (token == null) repository.read(article, destination, page)
                    else repository.readWithOAuth(destination, page, token)
                if (ticket != generation) return@launch
                mutable.update { old ->
                    val merged = (if (page == 1) result.items else old.items + result.items).distinctBy { it.id }
                    old.copy(items = merged, page = page, loading = false, source = result.source, uncertain = false,
                        siteWrite = result.siteWrite,
                        hasMore = result.hasMore && (page == 1 || merged.size > old.items.size))
                }
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) {
                if (ticket != generation) return@launch
                val status = (e as? dev.garden.reader.account.ApiRequestFailure)?.status
                if (readToken != null && status in listOf(401, 403)) {
                    readToken = null
                    mutable.update { CommentsState(draft = it.draft, uncertain = it.uncertain, failedPage = 1,
                        error = "OAuth 读取授权失效或权限不足（HTTP $status），请更新访问令牌。") }
                } else mutable.update { it.copy(loading = false, siteWrite = false,
                    error = e.message ?: "评论读取失败", failedPage = page,
                    webLoginRequired = (e as? PublicCommentFailure)?.webLoginRequired == true) }
            }
        }
    }
    fun post(loggedIn: Boolean) {
        if (state.value.posting || state.value.loading || state.value.uncertain) return
        val site = state.value.siteWrite
        if (authorization?.third != CommentSession.revision.value || CommentSession.enabled != site) return
        if (!loggedIn && !site) { mutable.update { it.copy(notice = "请先登录") }; return }
        val destination = target ?: return
        val submitted = state.value.draft.trim()
        if (submitted.isBlank()) return
        readJob?.cancel(); val ticket = ++generation
        mutable.update { it.copy(posting = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                if (site) repository.postSite(destination, submitted) else repository.post(destination, submitted)
                if (ticket != generation) return@launch
                mutable.update { it.copy(posting = false, draft = "", notice = "服务器已接受评论，正在刷新；审核或缓存可能延迟显示。") }
                load(1)
            } catch (c: CancellationException) { throw c }
            catch (e: Exception) {
                if (ticket != generation) return@launch
                mutable.update { it.copy(posting = false, uncertain = true,
                webLoginRequired = (e as? PublicCommentFailure)?.webLoginRequired == true,
                notice = "未确认发布成功：${e.message ?: "网络异常"}。请先刷新核对，勿直接重复提交。") } }
        }
    }
}
