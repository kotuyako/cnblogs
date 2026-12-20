package dev.garden.reader.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class LiquidMenuTest {
    private fun bounds(source: Rect, t: Float) =
        liquidBounds(source, 340f, 410f, t, 32f, 724f, 8f, 352f)

    @Test fun bothAnchorsReturnExactly() {
        for (y in listOf(40f, 670f)) {
            val button = Rect(284f,y,328f,y+44)
            assertEquals(button, bounds(button, 0f))
            assertEquals(button, bounds(button, -0.02f))
            assertEquals(340f,bounds(button,1f).width,.001f)
            assertEquals(410f,bounds(button,1f).height,.001f)
            assertEquals(bounds(button,1.02f),bounds(button,1.5f))
            for (step in 0..100) {
                val rect=bounds(button,step/100f)
                assertTrue(rect.left>=8f && rect.right<=352.01f)
                assertEquals(if(y<100) y else y+44, if(y<100) rect.top else rect.bottom,.001f)
            }
        }
    }

    @Test fun interruptedCloseRetainsSubpageAndAnchor() {
        val menu=LiquidMenu()
        menu.toggle(Origin.More)
        menu.enter(Origin.Contents)
        repeat(100) {
            menu.close()
            menu.toggle(Origin.More)
            menu.settled()
            assertTrue(menu.open)
            assertEquals(Origin.More,menu.origin)
            assertEquals(Origin.Contents,menu.child)
        }
        menu.back()
        assertNull(menu.child)
        assertTrue(menu.open)
        menu.back()
        assertFalse(menu.open)
        menu.settled()
        assertNull(menu.origin)
    }

    @Test fun directAaDoesNotRequireTwoBackPresses() {
        val menu=LiquidMenu()
        menu.toggle(Origin.Aa)
        menu.back()
        assertFalse(menu.open)
        menu.settled()
        menu.toggle(Origin.Author)
        assertEquals(Origin.Author,menu.origin)
    }
}
