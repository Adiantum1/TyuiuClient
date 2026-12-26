package com.example.tyuiuclient

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class AssignmentInfoParserTest {
    @Test fun gradedZeroNotUnknown() {
        val summary = AssignmentInfoParser.fromGrade(GradeItem("Работа", "0,00", "0–10,00", "0%", false))
        assertEquals("0,00", summary.points)
        assertEquals("10,00", summary.maximum)
        assertNull(summary.attachedFileCount)
        assertEquals("0,00 / 10,00", summary.pointsLabel)
    }
    @Test fun ungradedPreservesMaximum() {
        val summary = AssignmentInfoParser.fromGrade(GradeItem("Работа", "-", "0–20", "-", false))
        assertNull(summary.points)
        assertEquals("— / 20", summary.pointsLabel)
    }
    @Test fun draftWithFileIsNotSubmitted() {
        val doc = Jsoup.parse("""<div class="submissionstatustable"><table>
            <tr><th>Статус ответа</th><td>Черновик</td></tr>
            <tr><th>Файлы ответа</th><td><a href="/pluginfile.php/123/assignsubmission_file/submission_files/45/a.pdf">a.pdf</a></td></tr>
            </table></div>""")
        val summary = AssignmentInfoParser.fromMoodle(doc, listOf("Статус ответа" to "Черновик"))
        assertEquals(1, summary.attachedFileCount)
        assertEquals("Черновик", summary.submissionStatus)
        assertNull(summary.points)
    }
    @Test fun submittedDoesNotProveFileAttachment() {
        val doc = Jsoup.parse("""<div class="submissionstatustable"><table>
            <tr><th>Submission status</th><td>Submitted for grading</td></tr>
            </table></div>""")
        val summary = AssignmentInfoParser.fromMoodle(doc, listOf("Submission status" to "Submitted for grading"))
        assertNull(summary.attachedFileCount)
        assertEquals("Submitted for grading", summary.submissionStatus)
    }
    @Test fun explicitFileRowWithoutFiles() {
        val doc = Jsoup.parse("""<div class="submissionstatustable"><table>
            <tr><th>Файлы ответа</th><td>—</td></tr></table></div>""")
        assertEquals(0, AssignmentInfoParser.fromMoodle(doc, emptyList()).attachedFileCount)
    }
    @Test fun sameNamedGradesMatchedByActivityId() {
        val activity = CourseActivity("Реферат", "Задание", "https://educon2.tyuiu.ru/mod/assign/view.php?id=42")
        val unrelated = GradeItem("Реферат", "2", "0–5", "", false, "https://educon2.tyuiu.ru/mod/assign/view.php?id=43")
        val correct = GradeItem("Реферат", "0", "0–10", "", false, "/mod/assign/view.php?id=42")
        val match = AssignmentInfoParser.forActivity(activity, listOf(unrelated, correct))
        assertEquals("0 / 10", match?.pointsLabel)
    }
}
