package dev.garden.reader.features

import org.junit.Assert.*
import org.junit.Test

class FeaturePoliciesTest {
    @Test fun webCommentLinkUsesSiteAnchorAndRejectsExternalHosts() {
        val url = "https://www.cnblogs.com/cmt/articles/19246558"
        assertEquals("$url#!comments", CommentTarget.webUrl("$url#section"))
        assertEquals("$url?foo=1#!comments", CommentTarget.webUrl("$url?foo=1"))
        assertEquals("https://news.cnblogs.com/n/123/", CommentTarget.webUrl("https://news.cnblogs.com/n/123/"))
        assertNull(CommentTarget.webUrl("https://www.cnblogs.com.example.com/cmt/p/123"))
    }
    @Test fun officialCommentPagingAndArticleRoutes() {
        val target = requireNotNull(CommentTarget.from("https://www.cnblogs.com/cmt/articles/19246558"))
        assertEquals("/blogs/cmt/posts/19246558/comments?pageIndex=1&pageSize=20", target.pagePath(1))
        assertEquals("/news/123/comments?pageIndex=2&pageSize=20", CommentTarget("/news/123/comments", true).pagePath(2))
        assertTrue(runCatching { target.pagePath(0) }.isFailure)
        assertTrue(runCatching { CommentTarget("/users", false).pagePath(1) }.isFailure)
    }
    @Test fun blogCommentPath() {
        assertEquals("/blogs/alice/posts/123/comments", CommentTarget.from("https://www.cnblogs.com/alice/p/123.html")?.path)
    }
    @Test fun modernPostPath() {
        assertEquals("/blogs/alice/posts/123/comments", CommentTarget.from("https://www.cnblogs.com/alice/p/123/a-title")?.path)
    }
    @Test fun legacyPostPath() {
        assertEquals("/blogs/alice/posts/123/comments", CommentTarget.from("https://www.cnblogs.com/alice/archive/2020/01/02/123.html")?.path)
    }
    @Test fun newsHasOwnCommentEndpoint() {
        assertEquals(CommentTarget("/news/123/comments", true), CommentTarget.from("https://news.cnblogs.com/n/123/"))
    }
    @Test fun cannotLeakCredentialToForeignHost() {
        listOf("http://www.cnblogs.com/a/p/123", "https://www.cnblogs.com.evil.com/a/p/123",
            "https://user@www.cnblogs.com/a/p/123", "https://www.cnblogs.com:444/a/p/123",
            "https://kb.cnblogs.com/page/123/", "https://news.cnblogs.com/n/not-a-number").forEach { assertNull(CommentTarget.from(it)) }
    }
    @Test fun versionsCompareNumerically() {
        assertTrue(ReleaseVersion.newer("v1.10.0", "1.4.0"))
        assertTrue(ReleaseVersion.newer("2.0.0", "1.99.99"))
        assertTrue(ReleaseVersion.newer("1.4.1", "1.4.0"))
    }
    @Test fun noDowngradeOrDuplicate() {
        assertFalse(ReleaseVersion.newer("1.4.0", "1.4.0"))
        assertFalse(ReleaseVersion.newer("1.3.9", "1.4.0"))
    }
    @Test fun malformedVersionNotAnUpgrade() {
        listOf("next", "v1.5.0-beta", "1.5", "99999999999999999999.0.0").forEach { assertFalse(ReleaseVersion.newer(it, "1.4.0")) }
    }
}
