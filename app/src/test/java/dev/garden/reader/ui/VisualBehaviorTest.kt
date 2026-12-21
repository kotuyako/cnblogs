package dev.garden.reader.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class VisualBehaviorTest {
    @Test fun waitForFinalDisplayedCharacter() {
        assertFalse(summaryFinished(true, "正文", "正文"))
        assertFalse(summaryFinished(false, "正文", "正"))
        assertFalse(summaryFinished(false, "", ""))
        assertTrue(summaryFinished(false, "正文", "正文"))
    }

    @Test fun heightLeadsWidthAndReturnsToAnchor() {
        val button = Rect(300f,40f,344f,84f)
        fun frame(t:Float) = liquidBounds(button,208f,208f,t,20f,700f,8f,352f)
        assertTrue(frame(.4f).height > frame(.4f).width)
        assertEquals(208f,frame(1f).width,.01f)
        assertEquals(button,frame(0f))
        for (i in 0..100) assertEquals(344f,frame(i/100f).right,.01f)
    }
}
