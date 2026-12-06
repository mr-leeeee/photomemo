package com.vibe.photomemo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import com.vibe.photomemo.data.Entry
import org.junit.Rule
import org.junit.Test

/** 사진 보기의 손가락 동작: 좌우 넘김과 확대 시 넘김 잠금. */
class PhotoViewerTest {

    @get:Rule
    val rule = createComposeRule()

    private val entries = listOf(entry("1"), entry("2"))

    private fun entry(id: String) = Entry(
        id = id,
        photo = "$id.jpg",
        takenAt = 0L,
        recordedAt = 0L,
    )

    private fun show() {
        rule.setContent { PhotoViewer(entries = entries, startIndex = 0, onDismiss = {}) }
        rule.waitForIdle()
    }

    @Test
    fun swipeMovesToNextPhoto() {
        show()
        rule.onNodeWithText("1 / 2").assertExists()

        rule.onNode(isDialog()).performTouchInput { swipeLeft() }
        rule.waitForIdle()

        rule.onNodeWithText("2 / 2").assertExists()
    }

    @Test
    fun pinchZoomsInAndBlocksPaging_ThenZoomOutRestoresPaging() {
        show()
        val dialog = rule.onNode(isDialog())

        dialog.performTouchInput {
            pinch(
                start0 = center - Offset(120f, 0f),
                end0 = center - Offset(400f, 0f),
                start1 = center + Offset(120f, 0f),
                end1 = center + Offset(400f, 0f),
            )
        }
        rule.waitForIdle()
        dialog.performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("1 / 2").assertExists()

        dialog.performTouchInput {
            pinch(
                start0 = center - Offset(400f, 0f),
                end0 = center - Offset(60f, 0f),
                start1 = center + Offset(400f, 0f),
                end1 = center + Offset(60f, 0f),
            )
        }
        rule.waitForIdle()
        dialog.performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("2 / 2").assertExists()
    }
}
