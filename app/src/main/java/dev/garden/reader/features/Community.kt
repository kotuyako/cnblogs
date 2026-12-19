package dev.garden.reader.features

import dev.garden.reader.data.*
import org.jsoup.Jsoup
import java.net.URI

object Community {
    fun labels(section: Int) = when (section) {
        1 -> listOf("最新", "推荐", "热门", "本周热门")
        2 -> listOf("全站", "新回应", "关注", "我的", "提到我", "我回应", "回复我")
        else -> listOf("待解决", "高分", "零回答", "已解决", "我的问题")
    }
    fun start(section: Int, index: Int) = when (section) {
        1 -> "https://news.cnblogs.com/" + listOf("", "n/recommend", "n/digg?type=today", "n/digg?type=week")[index]
        2 -> flashUrl(index, 1)
        else -> "https://q.cnblogs.com/" + listOf("", "list/highscore", "list/noanswer", "list/solved", "list/myquestion")[index]
    }

    fun load(section: Int, index: Int, url: String, page: Int): WebsitePage {
        val host = URI(start(section, index)).host
        if (section == 2 || (section == 3 && index == 4)) {
            val raw = CommentSession.community(url)
            val result = parse(section, raw, url, page)
            return if (section == 2 && result.articles.size >= 20)
                result.copy(next = flashUrl(index, page + 1)) else result
        }
        val (status, html) = PublicHttp.get(url, host)
        check(status == 200) { "列表请求失败（HTTP $status）" }
        return parse(section, html, url, page)
    }

    fun flashUrl(index: Int, page: Int): String {
        require(page > 0)
        val type = listOf("all", "recentcomment", "following", "my", "mention", "mycomment", "comment")[index]
        return "https://ing.cnblogs.com/ajax/ing/GetIngList?IngListType=$type&PageIndex=$page&PageSize=20&Tag="
    }

    fun parse(section: Int, html: String, url: String, page: Int): WebsitePage {
        val content = if (section == 2 && html.trimStart().startsWith("{")) {
            val json = org.json.JSONObject(html)
            listOf("html","Html","data","Data","result").mapNotNull { json.opt(it) as? String }
                .firstOrNull { it.contains("<") } ?: error("闪存响应未包含列表，请重新验证账号")
        } else html
        val doc = Jsoup.parse(content, url)
        val host = URI(url).host
        val rows = when (section) {
            1 -> doc.select(".news_block")
            2 -> doc.select("[id^=body_], [id^=ing_body_], [id^=feed_body_], .ing_body, .feed_body, .ing_content, .feed_content, .comment_body, [id^=comment_body_]")
            else -> doc.select(".one_entity")
        }
        val items = rows.mapNotNull { row ->
            if (section == 2) {
                val card = row.closest(".feed_item, .ing_item, .feed, li, [id^=feed_item_], [id^=ing_item_]") ?: row.parent() ?: return@mapNotNull null
                val link = card.selectFirst("a[href*=/status/]")?.absUrl("href")
                val body = row.text().trim().ifBlank { return@mapNotNull null }
                return@mapNotNull Article(link?.takeIf { it.isNotBlank() } ?: url + "#" + row.id().ifBlank { body.hashCode().toString() },
                    body, card.selectFirst(".ing_author, .feed_author, a[href*=/u/]")?.text().orEmpty(), body,
                    card.selectFirst(".ing_time, .feed_time, a[href*=/status/]")?.text().orEmpty(),
                    avatar = card.selectFirst("img.avatar, .feed_avatar img, .ing_avatar img, a[href*=/u/] img")?.absUrl("src"))
            }
            val link = row.selectFirst(".news_entry a[href]") ?: return@mapNotNull null
            val href = link.absUrl("href")
            if (!href.startsWith("https://$host/") || link.text().isBlank()) return@mapNotNull null
            fun count(css: String) = Regex("[0-9]+").find(row.select(css).text().replace(",", ""))?.value?.toIntOrNull()
            val news = section == 1
            val date = if (news) Regex("[0-9]{4}-[0-9]{2}-[0-9]{2} +[0-9]{2}:[0-9]{2}")
                .find(row.select(".entry_footer").text())?.value.orEmpty() else row.select(".date").attr("title")
            Article(href, link.text(), row.select(if (news) ".entry_footer > a" else ".news_contributor").first()?.text().orEmpty(),
                row.select(".entry_summary, .news_summary").text(), date,
                image = row.selectFirst(".entry_summary img")?.absUrl("src"),
                avatar = row.selectFirst(".author img")?.absUrl("src"),
                views = count(".view"), comments = count(if (news) ".entry_footer a[href*=comment]" else ".answercount .diggnum"),
                likes = if (news) count(".diggnum") else null)
        }.distinctBy { it.url }
        check(items.isNotEmpty() || (section == 3 && url.contains("/list/myquestion") && doc.select(".one_entity").isEmpty() && doc.title().contains("博问")) || doc.text().contains("还没有") || doc.text().contains("暂无") || doc.text().contains("没有找到")) { "站点未返回可识别的列表（${html.length} 字符），请刷新或验证登录" }
        val next = doc.select("#pager a, .pager a, a[rel=next]").firstOrNull {
            it.text().trim() in setOf((page+1).toString(), "下一页", ">")
        }?.absUrl("href")?.takeIf { it.startsWith("https://$host/") && it != url }
        return WebsitePage(items, next)
    }

    fun answers(url: String): List<String> {
        val (code, html) = PublicHttp.get(url, "q.cnblogs.com")
        check(code == 200) { "博问 HTTP $code" }
        val doc = Jsoup.parse(html)
        val question = doc.selectFirst("#qes_content") ?: error("无法读取问题正文")
        return listOf(question.wholeText().trim()) + doc.select(".q_answeritem").map {
            it.select(".answer_author").text() + "\n" + it.select(".q_content").text()
        }
    }
}
