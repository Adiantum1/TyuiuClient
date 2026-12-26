package com.example.tyuiuclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssignmentDetailContentTest {
    @get:Rule val rule = createComposeRule()

    @Test fun resourceCardIsClickableAndZeroCommentsAreClean() {
        val url = "https://educon2.tyuiu.ru/mod/assign/view.php?id=42"
        val file = AssignmentDescriptionLink("Postcards.pptx",
            "https://educon2.tyuiu.ru/pluginfile.php/12/mod_assign/introattachment/0/Postcards.pptx",
            AssignmentLinkKind.FILE, "Postcards.pptx", "21 April 2026, 11:13")
        val detail = AssignmentDetail("Postcards", "", emptyList(), url,
            descriptionFiles = listOf(file),
            comments = listOf(AssignmentComments("Комментарии к ответу", 0, emptyList(), url)))
        var opened: AssignmentDescriptionLink? = null
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                AssignmentDetailScreen(detail, false, null, onBack = {}, onOpenWebView = { _, _ -> },
                    onOpenDescriptionLink = { opened = it })
            }
        }
        rule.onNodeWithText("Postcards.pptx").assertExists().performClick()
        rule.runOnIdle { assertEquals(file, opened) }
        rule.onNodeWithText("21 April 2026, 11:13").assertExists()
        rule.onNodeWithTag("assignment-detail-list").performScrollToNode(hasText("Нет комментариев"))
        rule.onNodeWithText("Нет комментариев").assertExists()
        rule.onNodeWithText("___content___").assertDoesNotExist()
    }
    @Test fun ownFileDownloadCallsNativeCallbackAndShowsSavedState() {
        val file = AssignmentDescriptionLink("Answer.docx",
            "https://educon2.tyuiu.ru/pluginfile.php/12/assignsubmission_file/submission_files/3/Answer.docx",
            AssignmentLinkKind.FILE, "Answer.docx", "10 December 2026")
        val detail = AssignmentDetail("Work", "", emptyList(), "https://educon2.tyuiu.ru/mod/assign/view.php?id=42",
            submissionFileRows = listOf(AssignmentSubmissionFileRow("Ответ в виде файла", "", listOf(file))))
        var requested: AssignmentDescriptionLink? = null
        var webOpened = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                AssignmentDetailScreen(detail, false, null, onBack = {}, onOpenWebView = { _, _ -> webOpened = true },
                    onOpenDescriptionLink = {}, onDownloadSubmission = {
                        requested = it
                        java.io.File("/unused/Answer.docx") // use an inert test-only result; do not open it
                    })
            }
        }
        rule.onNodeWithTag("assignment-detail-list").performScrollToNode(hasText("Скачать"))
        rule.onNodeWithText("Скачать").performClick()
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(file, requested); assertFalse(webOpened) }
        rule.onNodeWithText("Открыть", substring = false).assertExists()
        rule.onNodeWithText("Сохранено в документах").assertExists()
    }
}
