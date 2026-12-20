package dev.garden.reader.ui

import dev.garden.reader.data.Article
import org.junit.Assert.*
import org.junit.Test

class AuthorDesignTest {
    private val a = Article("a","Compose","A","Glass","2025",views=5,comments=2)
    private val b = Article("b","UI","A","Android","2026",likes=10,views=2)
    private val posts = listOf(a,b)

    @Test fun sortNullLast() {
        assertEquals(b,authorPosts(posts,"",PostOrder.Latest).first())
        assertEquals(a,authorPosts(posts,"",PostOrder.Views).first())
        assertEquals(b,authorPosts(posts,"",PostOrder.Likes).first())
        assertEquals(a,authorPosts(posts,"",PostOrder.Comments).first())
        assertEquals(a,posts.first())
    }
    @Test fun search() {
        assertEquals(listOf(a),authorPosts(posts," GLASS ",PostOrder.Views))
        assertEquals(listOf(b),authorPosts(posts,"ui",PostOrder.Latest))
        assertTrue(authorPosts(posts,"missing",PostOrder.Comments).isEmpty())
    }
    @Test fun palette() {
        assertNull(dominantTone(intArrayOf(-1,0x00ff0000)))
        assertEquals(0xfff01010.toInt(),dominantTone(intArrayOf(0xffff0000.toInt(),0xffff0001.toInt(),0xff00ff00.toInt())))
    }
}
