package dev.garden.reader.features

import java.net.URI
import dev.garden.reader.data.Article

data class CommentTarget(val path: String, val news: Boolean) {
    fun pagePath(page: Int): String {
        require(page > 0)
        val route = if (news) Regex("/news/[0-9]+/comments")
            else Regex("/blogs/[A-Za-z0-9_-]+/posts/[0-9]+/comments")
        require(route.matches(path))
        return "$path?pageIndex=$page&pageSize=$PAGE_SIZE"
    }

    companion object {
        const val PAGE_SIZE = 20

        // The blog's own comment manager handles this fragment after its AJAX request.
        fun webUrl(url: String): String? {
            val target = from(url) ?: return null
            val article = url.substringBefore('#')
            return if (target.news) article else "$article#!comments"
        }
        fun from(article: Article): CommentTarget? {
            val legacy = from(article.url) ?: return null
            if (legacy.news) return legacy
            val blog = AuthorRef.validBlog(article.blogApp) ?: legacy.path.split('/')[2]
            return CommentTarget("/blogs/$blog/posts/${legacy.path.split('/')[4]}/comments", false)
        }
        fun from(url: String): CommentTarget? = runCatching {
            val u = URI(url)
            if (u.scheme != "https" || u.userInfo != null || u.port !in listOf(-1, 443)) return null
            if (u.host == "news.cnblogs.com") {
                val id = Regex("^/n/(\\d+)/?$").matchEntire(u.path)?.groupValues?.get(1) ?: return null
                CommentTarget("/news/$id/comments", true)
            } else if (u.host in listOf("www.cnblogs.com", "cnblogs.com")) {
                val segments = u.path.trim('/').split('/')
                val blog = segments.firstOrNull()?.takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) } ?: return null
                val id = (Regex("/p/(\\d+)(?:\\.html|/[^?#]*)?/?$").find(u.path)
                    ?: Regex("/articles/(\\d+)(?:\\.html|/[^?#]*)?/?$").find(u.path)
                    ?: Regex("/(\\d+)\\.html$").find(u.path))?.groupValues?.get(1) ?: return null
                CommentTarget("/blogs/$blog/posts/$id/comments", false)
            } else null
        }.getOrNull()
    }
}
