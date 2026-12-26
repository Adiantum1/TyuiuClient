package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class AssignmentSubmissionFilesTest {
    private val page = "https://educon2.tyuiu.ru/mod/assign/view.php?id=42"

    @Test fun `multiple student attachments preserve filename and modification date separately`() {
        val html = """
            <div id="region-main"><h2>Работа</h2></div>
            <div id="intro"><a href="/pluginfile.php/3/mod_assign/introattachment/0/teacher.pptx">Материалы</a></div>
            <div class="submissionstatustable"><table>
            <tr><th>Статус ответа</th><td>Отправлено</td></tr>
            <tr><th>Ответ в виде файла</th><td>
              <div class="fileuploadsubmission"><a href="/pluginfile.php/10/assignsubmission_file/submission_files/5/Answer%20one.docx?forcedownload=1"><img alt="Word">Answer one.docx</a></div>
              <div class="fileuploadsubmissiontime">10 December 2026, 14:02</div>
              <div class="fileuploadsubmission"><a href="/pluginfile.php/10/assignsubmission_file/submission_files/5/Sheet.xlsx"><img alt="Excel">Sheet.xlsx</a></div>
              <div class="fileuploadsubmissiontime">10 December 2026, 14:05</div>
            </td></tr><tr><th>Комментарии к ответу</th><td><span class="comment-link-count">0</span><div id="cmt-tmpl">___content___</div></td></tr>
            </table></div>
            <div class="feedback"><table><tr><th>Файл отзыва</th><td><a href="/pluginfile.php/10/assignfeedback_file/feedback_files/5/feedback.pdf">feedback.pdf</a></td></tr></table></div>
        """.trimIndent()
        val detail = AssignmentPageParser.parse(html, page)
        val row = detail.submissionFileRows.single()
        assertEquals("Ответ в виде файла", row.label)
        assertEquals("", row.remainingText)
        assertEquals(listOf("Answer one.docx", "Sheet.xlsx"), row.files.map { it.fileName })
        assertEquals(listOf("10 December 2026, 14:02", "10 December 2026, 14:05"), row.files.map { it.modifiedAt })
        assertTrue(row.files[0].url.endsWith("Answer%20one.docx?forcedownload=1"))
        assertEquals(2, detail.summary.attachedFileCount)
        assertEquals("Отправлено", detail.summary.submissionStatus)
        assertEquals(0, detail.comments.single().count)
        assertEquals("teacher.pptx", detail.descriptionFiles.single().fileName)
        assertTrue(detail.statusRows.any { it.second == "feedback.pdf" })
        assertFalse(detail.statusRows.any { it.first == row.label })
    }

    @Test fun `unsafe links and unrelated teacher feedback are not downloadable as student work`() {
        val html = """
            <div class="submissionstatustable"><table><tr><th>Ответ в виде файла</th><td>
              <a href="https://evil.example/pluginfile.php/1/assignsubmission_file/submission_files/2/a.docx">unsafe.docx</a>
              <a href="http://educon2.tyuiu.ru/pluginfile.php/1/assignsubmission_file/submission_files/2/b.xlsx">insecure.xlsx</a>
              <a href="javascript:alert(0)">invalid.docx</a>
              <a href="/pluginfile.php/1/mod_assign/introattachment/0/teacher.pptx">teacher.pptx</a>
              <a href="/pluginfile.php/1/assignsubmission_file/submission_files/2/valid.docx">valid.docx</a>
            </td></tr></table></div>
        """.trimIndent()
        val row = AssignmentPageParser.parse(html, page).submissionFileRows.single()
        assertEquals("valid.docx", row.files.single().fileName)
        assertTrue(row.remainingText.contains("unsafe.docx"))
        assertTrue(row.remainingText.contains("teacher.pptx"))
    }

    @Test fun `file key distinguishes replacement at same URL without discarding old copy`() {
        val file = AssignmentDescriptionLink("x.docx", "$page/../x.docx", AssignmentLinkKind.FILE, "x.docx", "first")
        assertNotEquals(submissionFileKey(file), submissionFileKey(file.copy(modifiedAt = "second")))
    }
}