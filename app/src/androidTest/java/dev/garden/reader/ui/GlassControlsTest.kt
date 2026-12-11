package dev.garden.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchAndSegmentsUpdateAppOwnedState() {
        compose.setContent {
            GardenTheme("dark", dynamicColor = false) {
                var enabled by remember { mutableStateOf(false) }
                var selected by remember { mutableIntStateOf(0) }
                val backdrop = rememberGlassBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().recordGlassBackdrop(backdrop)
                        .background(MaterialTheme.colorScheme.background))
                    Column {
                        GlassToggle(enabled, backdrop, "已确认开关") { enabled = it; true }
                        GlassToggle(false, backdrop, "待授权开关") { false }
                        GlassSegments(
                            labels = listOf("博客", "新闻", "知识库"),
                            selected = selected,
                            select = { selected = it },
                            backdrop = backdrop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        val confirmed = SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("已确认开关"))
        val pending = SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("待授权开关"))
        val off = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已关闭")
        val on = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已开启")
        compose.onNode(confirmed and off)
            .performClick()
        compose.onNode(confirmed and on).assertExists()
        compose.onNode(pending and off).performClick()
        compose.onNode(pending and off).assertExists()
        compose.onNodeWithText("新闻").performClick()
        compose.onNodeWithText("新闻").assertIsSelected()
    }

    @Test fun directoryRemainsMountedUntilGlasmioDismissalCompletes() {
        val opened = mutableStateOf(true)
        compose.setContent {
            GardenTheme("system", dynamicColor = false) {
                val backdrop = rememberGlassBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().recordGlassBackdrop(backdrop)
                        .background(MaterialTheme.colorScheme.background))
                    GlassSheet("文章目录", backdrop, { opened.value = false }, visible = opened.value) {
                        Text("正文的章节")
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("正文的章节").assertExists()
        compose.runOnIdle { opened.value = false }
        compose.waitForIdle()
        compose.onNodeWithText("正文的章节").assertDoesNotExist()
    }
}
