package dev.garden.reader.features

import dev.garden.reader.data.*
import org.jsoup.Jsoup
import java.net.URI

object Community {
    fun labels(section: Int) = when (section) {
        1 -> listOf("最新", "推荐", "热门", "本周热门")
        2 -> listOf("全站", "新回应", "关注", "我的", "提到我")
        else -> listOf("待解决", "高分", "零回答", "已解决")
    }
    fun start(section: Int, index: Int) = when (section) {
        1 -> "https://news.cnblogs.com/" + listOf("", "n/recommend", "n/digg?type=today", "n/digg?type=week")[index]
        2 -> "https://ing.cnblogs.com/"
        else -> "https://q.cnblogs.com/" + listOf("", "list/highscore", "list/noanswer", "list/solved")[index]
    }

    fun load(section: Int, index: Int, url: String, page: Int): WebsitePage {
        val host = URI(start(section, index)).host
        if (section == 2) {
            val html = CommentSession.statuses(url)
            if (page == 1 && index != 0) {
                val link = Jsoup.parse(html, url).select("a[href]").firstOrNull {
                    it.text().trim() in listOf(listOf("全站"), listOf("新回应","最新回应"), listOf("关注","我关注的"),
                        listOf("我的","我的闪存"), listOf("提到我","提到我的","@我"))[index]
                }?.absUrl("href")?.takeIf { URI(it).host == host && it.startsWith("https://") && it != url }
                    ?: error("站点没有提供该分类入口")
                return parse(section, CommentSession.statuses(link), link, page)
            }
            return parse(section, html, url, page)
        }
        val (status, html) = PublicHttp.get(url, host)
        check(status == 200) { "列表请求失败（HTTP $status）" }
        return parse(section, html, url, page)
    }

    fun parse(section: Int, html: String, url: String, page: Int): WebsitePage {
        val doc = Jsoup.parse(html, url)
        val host = URI(url).host
        val rows = when (section) {
            1 -> doc.select(".news_block")
            2 -> doc.select("[id^=ing_body_], [id^=feed_body_], .ing_body, .feed_body")
            else -> doc.select(".one_entity")
        }
        val items = rows.mapNotNull { row ->
            if (section == 2) {
                val card = row.closest(".feed_item, .ing_item, li, [id^=feed_item_]") ?: row.parent() ?: return@mapNotNull null
                val link = card.selectFirst("a[href*=/status/]")?.absUrl("href")
                val body = row.text().trim().ifBlank { return@mapNotNull null }
                return@mapNotNull Article(link ?: url + "#" + row.id().ifBlank { body.hashCode().toString() },
                    body, card.selectFirst("a[href*=/u/]")?.text().orEmpty(), body,
                    card.selectFirst(".ing_time, .feed_time, a[href*=/status/]")?.text().orEmpty(),
                    avatar = card.selectFirst("img")?.absUrl("src"))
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
        check(items.isNotEmpty() || doc.text().contains("暂无")) { "未识别到列表内容，请稍后重试" }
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
