package dev.garden.reader.features

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Jsoup

enum class LoginRoute { LOGIN, RETURN, BLOCK }

fun loginRoute(url: String): LoginRoute {
    val uri = runCatching { URI(url) }.getOrNull() ?: return LoginRoute.BLOCK
    if (uri.scheme != "https" || uri.rawUserInfo != null || uri.port !in listOf(-1, 443)) return LoginRoute.BLOCK
    return when (uri.host) {
        "account.cnblogs.com", "passport.cnblogs.com" -> LoginRoute.LOGIN
        "www.cnblogs.com" -> if (uri.rawPath in listOf("", "/")) LoginRoute.RETURN else LoginRoute.BLOCK
        else -> LoginRoute.BLOCK
    }
}

object CommentSession {
    val revision = MutableStateFlow(0L)
    @Volatile var enabled = false
        private set
    private var initialized = false
    private fun prefs(context: Context) = context.getSharedPreferences("comment_session", 0)
    fun init(context: Context) {
        if (!initialized) {
            enabled = prefs(context).getBoolean("use_site", false)
            initialized = true
        }
    }
    fun change(context: Context, useSite: Boolean) {
        enabled = useSite
        prefs(context).edit().putBoolean("use_site", useSite).apply()
        revision.value++
        if (!useSite) {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies(null)
        }
    }

    private const val PROFILE = "https://account.cnblogs.com/user/userinfo"

    data class SiteIdentity(val name: String, val avatar: String?, val blog: String?, val joined: String?, val seniority: String?)
    suspend fun currentUser(epoch: Long) = withContext(Dispatchers.IO) {
        val raw = request(PROFILE, epoch, "https://www.cnblogs.com/")
        val user = runCatching { JSONObject(raw) }.getOrNull() ?: error("未获得博客园账号信息")
        fun field(key: String) = (user.opt(key) as? String)?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        val home = field("homeLink")?.let { runCatching { URI(it) }.getOrNull() }
        val slug = home?.takeIf { it.host == "home.cnblogs.com" && it.userInfo == null }
            ?.path?.let { Regex("^/u/([a-zA-Z0-9_-]+)/?$").matchEntire(it)?.groupValues?.get(1) }
        val blog = AuthorRef.validBlog(field("blogApp") ?: field("BlogApp"))
            ?: AuthorRef.fromUrl(field("blogUrl") ?: field("blogLink"), "", null)?.blog
            ?: AuthorRef.validBlog(slug)
        val name = field("displayName") ?: blog ?: slug ?: error("站点未返回可识别的账号")
        val avatar = field("iconName")?.let { dev.garden.reader.data.WebContentParser.imageUrl(it, PROFILE) }
        SiteIdentity(name.take(100), avatar, blog, field("joinTime") ?: field("registerTime") ?: field("dateAdded"),
            field("seniority") ?: field("Seniority"))
    }

    private fun request(url: String, epoch: Long, referer: String, body: JSONObject? = null, csrf: String? = null): String {
        val endpoint = URL(url)
        require(endpoint.protocol == "https" && (endpoint.host in setOf("www.cnblogs.com", "news.cnblogs.com", "ing.cnblogs.com", "q.cnblogs.com") || url == PROFILE) &&
            endpoint.port == -1 && endpoint.userInfo == null)
        val cookies = CookieManager.getInstance()
        val cookie = cookies.getCookie(url)
        check(enabled && revision.value == epoch) { "评论账号已切换" }
        if (cookie.isNullOrBlank()) throw PublicCommentFailure("请重新登录博客园。", true)
        val conn = endpoint.openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 12000
            conn.readTimeout = 20000
            conn.setRequestProperty("Cookie", cookie)
            conn.setRequestProperty("Referer", referer)
            if (url == PROFILE) {
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Origin", "https://www.cnblogs.com")
            } else if (endpoint.host != "q.cnblogs.com") conn.setRequestProperty("X-Requested-With", "XMLHttpRequest")
            if (body != null) {
                conn.requestMethod = "POST"
                conn.setRequestProperty("Origin", "https://www.cnblogs.com")
                conn.setRequestProperty("RequestVerificationToken", requireNotNull(csrf))
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                val bytes = body.toString().toByteArray()
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            if (url == PROFILE && code == 204) throw PublicCommentFailure("站点未确认登录，请在评论区重新登录。", true)
            if (code in 300..399 || code == 401 || code == 403)
                throw PublicCommentFailure("登录失效或没有评论权限（HTTP $code）", true)
            check(code == 200) { "博客园评论请求失败（HTTP $code）" }
            check(enabled && revision.value == epoch) { "评论账号已切换" }
            conn.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }
                .flatMap { it.value }.forEach { cookies.setCookie(url, it) }
            return conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val size = input.read(buffer)
                    if (size < 0) break
                    check(out.size() + size <= 4194304) { "评论响应过大" }
                    out.write(buffer, 0, size)
                }
                out.toString("UTF-8")
            }
        } finally { conn.disconnect() }
    }

    internal fun community(url: String): String {
        val uri = URI(url)
        require((uri.host == "ing.cnblogs.com" && uri.rawPath == "/ajax/ing/GetIngList") ||
            (uri.host == "q.cnblogs.com" && uri.rawPath == "/list/myquestion"))
        return request(url, revision.value, "https://${uri.host}/")
    }

    suspend fun read(target: CommentTarget, page: Int): CommentPage {
        val epoch = revision.value
        return withContext(Dispatchers.IO) {
            CookieManager.getInstance().flush()
            if (target.news) {
                val id = PublicCommentProtocol.newsId(target)
                val base = "https://news.cnblogs.com/n/$id/"
                val raw = request("https://news.cnblogs.com/CommentAjax/GetComments?contentId=$id", epoch, base)
                val info = if (raw.isBlank()) request("https://news.cnblogs.com/NewsAjax/LoadDetailommentInfo?newsId=$id", epoch, base) else null
                PublicCommentProtocol.news(raw, base, info)
            } else {
                val url = PublicCommentProtocol.blogUrl(target, page)
                val base = url.substringBefore("/ajax/") + "/p/" + target.path.split('/')[4] + ".html"
                val raw = request(url, epoch, base)
                val result = PublicCommentProtocol.blog(raw, base, page)
                val form = Jsoup.parse(JSONObject(raw).optString("commentForm"))
                result.copy(siteWrite = form.selectFirst("#tbCommentBody") != null &&
                    form.selectFirst("#btn_comment_submit") != null)
            }
        }
    }

    suspend fun publish(target: CommentTarget, text: String) {
        val epoch = revision.value
        val prefix = PublicCommentProtocol.blogUrl(target, 1).substringBefore("/ajax/")
        val id = target.path.split('/')[4].toLong()
        val base = "$prefix/p/$id.html"
        require(text.length in 1..4000)
        withContext(Dispatchers.IO) {
            val csrf = Jsoup.parse(request(base, epoch, base)).selectFirst("input#antiforgery_token")
                ?.attr("value")?.takeIf { it.isNotBlank() }
                ?: throw PublicCommentFailure("未获取到发评验证信息，请重新登录后刷新。", true)
            val body = JSONObject().put("postId", id).put("body", text).put("parentCommentId", 0)
            val raw = request("$prefix/ajax/PostComment/Add.aspx", epoch, base, body, csrf)
            check(runCatching { JSONObject(raw).optBoolean("isSuccess") }.getOrDefault(false)) {
                "博客园未确认发布成功"
            }
        }
    }
}
