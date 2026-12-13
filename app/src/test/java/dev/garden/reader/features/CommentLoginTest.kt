package dev.garden.reader.features

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentLoginTest {
    @Test fun privateCommunityRoutesAndPaging() {
        assertEquals("https://q.cnblogs.com/list/myquestion", Community.start(3, 4))
        assertEquals(7, Community.labels(2).indices.map { Community.start(2, it) }.distinct().size)
        val url = Community.flashUrl(5, 2)
        assertEquals(true, url.contains("IngListType=mycomment&PageIndex=2"))
        val page = Community.parse(2, """<li><a href="/u/test/">作者</a><span id="body_123">闪存正文</span></li>""", url, 2)
        assertEquals("闪存正文", page.articles.single().title)
    }
    @Test fun canonicalAuthorAndCommunityPages() {
        val a = AuthorRef("leikooo", "leikooo", null)
        assertEquals("https://www.cnblogs.com/leikooo", a.publicPage(1))
        assertEquals("https://www.cnblogs.com/leikooo?page=2", a.publicPage(2))
        val q = Community.parse(3, """<div class="one_entity"><div class="answercount"><span class="diggnum">2</span></div>
            <h2 class="news_entry"><a href="/q/7">问题</a></h2></div><div id="pager"><a href="/list/unsolved?page=2">2</a></div>""",
            Community.start(3, 0), 1)
        assertEquals(2, q.articles.single().comments)
        assertEquals("https://q.cnblogs.com/list/unsolved?page=2", q.next)
    }
    @Test fun authorPageKeepsMultiplePostsOnSameDay() {
        val page = AuthorParser.parse("""
            <div class="day">
            <div class="postTitle"><a href="/alice/p/11">One</a></div><div class="postDesc">2026-01-01 11:00</div>
            <div class="postTitle"><a href="/alice/p/12">Two</a></div><div class="postDesc">2026-01-01 12:00</div>
            <div class="postTitle"><a href="/bob/p/13">Other</a></div></div>
            <a href="/alice?page=2">下一页</a>
        """, AuthorRef("alice", "Alice", null), 1)
        assertEquals(listOf("One", "Two"), page.articles.map { it.title })
        assertEquals("https://www.cnblogs.com/alice?page=2", page.next)
    }
    @Test fun readsIndexedCommentsWithoutLegacyCss() {
        val rows = PublicCommentParser.parse("""
            <section><a id="a_comment_author_52">甲</a><time>13:59</time>
            <p id="comment_body_52">一条<strong>评论</strong><script>ignored()</script></p></section>
            <section><a id="a_comment_author_53">乙</a><p id="comment_body_53">回复</p></section>
        """, "https://www.cnblogs.com/cmt/")
        assertEquals(listOf("甲", "乙"), rows.map { it.author })
        assertEquals(listOf("一条评论", "回复"), rows.map { it.body })
        assertEquals("13:59", rows.first().date)
    }
    @Test fun onlyOfficialHttpsLoginCanNavigate() {
        assertEquals(LoginRoute.LOGIN, loginRoute("https://account.cnblogs.com/signin?returnUrl=%2F"))
        assertEquals(LoginRoute.RETURN, loginRoute("https://www.cnblogs.com/"))
        listOf("https://account.cnblogs.com.evil.example/", "http://account.cnblogs.com/",
            "https://account.cnblogs.com@evil.example/", "https://www.cnblogs.com/cmt/",
            "https://account.cnblogs.com:8443/", "javascript:alert(1)", "file:///etc/hosts",
            "https://evil.example@account.cnblogs.com/").forEach {
            assertEquals(it, LoginRoute.BLOCK, loginRoute(it))
        }
    }
}
