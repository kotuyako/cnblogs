package dev.garden.reader.ui

import dev.garden.reader.features.ScrollChrome
import org.junit.Assert.*
import org.junit.Test

class ReaderInteractionTest {
    @Test fun commentDragStops() {
        assertEquals(.5f,commentStop(.45f,0f))
        assertEquals(0f,commentStop(.24f,0f))
        assertEquals(1f,commentStop(.85f,0f))
        assertEquals(.5f,commentStop(.91f,2f))
        assertEquals(0f,commentStop(.44f,2f))
    }
    @Test fun upwardReleaseCannotCloseHalfSheet() {
        for(i in 50..100) for(speed in -6..0)
            assertTrue(commentStop(i/100f,speed.toFloat()) >= .5f)
    }
    @Test fun listOwnsDownwardScrollUntilTop() {
        assertFalse(canDragSheet(8f,true))
        assertTrue(canDragSheet(8f,false))
        assertTrue(canDragSheet(-8f,true))
        assertEquals(.5f,commentStop(.22f,-.3f))
    }
    @Test fun steadyReadingAndReversal() {
        val chrome = ScrollChrome(16f)
        repeat(15) { assertNull(chrome.update(-1f)) }
        assertEquals(false,chrome.update(-1f))
        assertNull(chrome.update(-2f))
        assertNull(chrome.update(14f))
        assertEquals(true,chrome.update(2f))
    }
}
