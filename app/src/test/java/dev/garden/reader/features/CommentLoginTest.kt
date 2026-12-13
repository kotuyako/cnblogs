package dev.garden.reader.features

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentLoginTest {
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
