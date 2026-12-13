package dev.garden.reader.features

import dev.garden.reader.data.WebContentParser
import org.json.JSONArray
import org.jsoup.Jsoup

/** Validate both documented schemas; an error object must never become an empty page. */
object OfficialCommentParser {
    fun parse(raw: String, news: Boolean = false): List<NativeComment> {
        val rows = try { JSONArray(raw) } catch (_: org.json.JSONException) {
            error("官方评论 API 未返回评论数组，不能视为暂无评论")
        }
        val idKey = if (news) "commentID" else "Id"
        val authorKey = if (news) "userName" else "Author"
        val bodyKey = if (news) "commentContent" else "Body"
        val dateKey = if (news) "dateAdded" else "DateAdded"
        return (0 until rows.length()).map { index ->
            val item = rows.optJSONObject(index) ?: error("官方评论 API 返回了无效评论条目")
            val id = item.opt(idKey)?.toString()?.takeIf { it.toLongOrNull()?.let { value -> value > 0 } == true }
                ?: error("评论接口返回了无效 Id")
            fun text(key: String) = (item.opt(key) as? String).orEmpty()
            check(item.opt(bodyKey) is String && item.opt(authorKey) is String && item.opt(dateKey) is String) {
                "评论接口返回了未知 JSON 字段，未将其当作空评论"
            }
            NativeComment(id, text(authorKey), text(dateKey).replace('T', ' ').take(19),
                Jsoup.parse(text(bodyKey)).apply { select("script, style, iframe").remove() }.text(),
                WebContentParser.imageUrl(text(if (news) "faceUrl" else "FaceUrl"), "https://api.cnblogs.com/"),
                if (news) null else text("AuthorUrl").takeIf { it.isNotBlank() },
                item.optInt(if (news) "floor" else "Floor").takeIf { it > 0 })
        }
    }
}
