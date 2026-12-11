package dev.garden.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FloatingNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val selectedKeys = mutableListOf<Int>()

    private fun showNavigation() {
        compose.setContent {
            GardenTheme(theme = "light", dynamicColor = false) {
                var destination by remember { mutableIntStateOf(0) }
                val backdrop = rememberGlassBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().recordGlassBackdrop(backdrop)
                        .background(MaterialTheme.colorScheme.background))
                    FloatingNavigation(
                        destination,
                        { selectedKeys += it; destination = it },
                        backdrop,
                        Modifier.align(Alignment.BottomCenter).padding(18.dp),
                    )
                }
            }
        }
    }

    @Test fun dragCommitsNewsOnlyOnRelease() {
        showNavigation()
        val bar = compose.onNodeWithTag("garden-floating-navigation")
        bar.performTouchInput {
            down(Offset(width * .125f, center.y))
            moveTo(Offset(width * .375f, center.y))
        }
        compose.runOnIdle { assertTrue(selectedKeys.isEmpty()) }
        bar.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(1), selectedKeys) }
        compose.onNodeWithContentDescription("新闻").assertIsSelected()
    }

    @Test fun cancelledDragKeepsHomeAndSemanticTapStillWorks() {
        showNavigation()
        compose.onNodeWithTag("garden-floating-navigation").performTouchInput {
            down(Offset(width * .125f, center.y))
            moveTo(Offset(width * .625f, center.y))
            cancel()
        }
        compose.runOnIdle { assertTrue(selectedKeys.isEmpty()) }
        compose.onNodeWithContentDescription("首页").assertIsSelected()
        compose.onNodeWithContentDescription("收藏").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(2), selectedKeys) }
    }
}
