package dev.garden.reader.features

import dev.garden.reader.data.WebContentParser
import org.junit.Assert.assertEquals
import org.junit.Test

class Reader179Test {
    @Test fun publicCategoryPages() {
        assertEquals("https://www.cnblogs.com/sitehome/p/2", SiteSearchParser.publicUrl("Blog",2))
        assertEquals("https://news.cnblogs.com/n/page/3/", SiteSearchParser.publicUrl("News",3))
        assertEquals("https://kb.cnblogs.com/2/", SiteSearchParser.publicUrl("Kb",2))
    }

    @Test fun knowledgeResult() {
        val html = """<div class="aiticle_item"><div class="msg_title"><a href="/page/12345/">Compose</a></div></div>"""
        assertEquals("Compose", WebContentParser.parse(html, SiteSearchParser.publicUrl("Kb",1)).articles.single().title)
    }

    @Test fun responseBody() {
        val page = Community.parse(2, """<li><div id="comment_body_42">回应内容</div></li>""", Community.flashUrl(6,1),1)
        assertEquals("回应内容", page.articles.single().title)
    }
}
