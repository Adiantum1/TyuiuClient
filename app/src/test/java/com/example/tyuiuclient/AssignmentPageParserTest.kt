package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class AssignmentPageParserTest {
    private val page = "https://educon2.tyuiu.ru/mod/assign/view.php?id=42"

    @Test fun screenshotFixtureKeepsRealPptxAttachmentAndHidesZeroCommentTemplate() {
        val html = """
            <main id="region-main"><h2>Postcards. London and Its Sights</h2>
              <div id="intro"><ul><li><div>
                <div class="fileuploadsubmission"><img alt=""><a href="/pluginfile.php/12/mod_assign/introattachment/0/Postcards_London%20and%20Its%20Sights.pptx?forcedownload=1">Postcards_London and Its Sights.pptx</a></div>
                <div class="fileuploadsubmissiontime">21 April 2026, 11:13</div>
              </div></li></ul></div>
              <div class="submissionstatustable"><table>
                <tr><th>Файлы ответа</th><td>—</td></tr>
                <tr><th>Комментарии к ответу</th><td>
                  <div id="cmt-tmpl" style="display:none"><div class="comment-message"><span class="user">___picture_____name___</span> - <span class="time">___time___</span><div class="text">___content___</div></div></div>
                  <a class="showcommentsnonjs" href="/mod/assign/view.php?id=42&amp;nonjscomment=c1">Отобразить комментарии</a>
                  <a class="comment-link" href="#">Комментарии (<span class="comment-link-count">0</span>)</a>
                  <div class="comment-ctrl"><ul class="comment-list"><li class="first"></li></ul><div class="comment-area"><textarea></textarea><a>Сохранить комментарий</a> | <a>Отмена</a></div></div>
                </td></tr>
              </table></div>
            </main>
        """.trimIndent()
        val detail = AssignmentPageParser.parse(html, page)
        assertEquals("Postcards. London and Its Sights", detail.title)
        assertTrue(detail.description.isBlank())
        val file = detail.descriptionFiles.single()
        assertEquals("Postcards_London and Its Sights.pptx", file.fileName)
        assertEquals("21 April 2026, 11:13", file.modifiedAt)
        assertEquals(AssignmentLinkKind.FILE, file.kind)
        assertEquals("https://educon2.tyuiu.ru/pluginfile.php/12/mod_assign/introattachment/0/Postcards_London%20and%20Its%20Sights.pptx?forcedownload=1", file.url)
        val comment = detail.comments.single()
        assertEquals(0, comment.count)
        assertTrue(comment.available.isEmpty())
        assertFalse(detail.statusRows.toString().contains("___"))
        assertFalse(detail.statusRows.toString().contains("Сохранить комментарий"))
        assertEquals(0, detail.summary.attachedFileCount)
    }

    @Test fun proseKeepsClickableInlineRangesButUnsafeSchemesStayPlainText() {
        val html = """
            <div id="intro"><p>Прочитайте <a href="/course/view.php?id=7">материалы курса</a> перед занятием.</p>
            <p>Сайт: <a href="https://example.test/lesson">пример</a>. <a href="javascript:alert(1)">скрипт</a>
            <a href="file:///private.txt">локальный файл</a> <a href="data:text/html;base64,abc">данные</a>
            <a href="https://user:pass@educon2.tyuiu.ru/pluginfile.php/a.pdf">пароль</a>
            <a href="https://educon2.tyuiu.ru.evil.test/pluginfile.php/a.pdf">внешний файл</a>
            <a href="/pluginfile.php/12/mod_assign/intro/lesson.pdf">PDF</a>.</p><script>malicious()</script></div>
        """.trimIndent()
        val detail = AssignmentPageParser.parse(html, page)
        assertTrue(detail.description.contains("Прочитайте материалы курса перед занятием."))
        assertTrue(detail.description.contains("скрипт"))
        assertFalse(detail.description.contains("malicious"))
        val links = detail.descriptionInlineLinks
        assertEquals(listOf("материалы курса", "пример", "внешний файл", "PDF"), links.map { it.link.label })
        links.forEach { assertEquals(it.link.label, detail.description.substring(it.start, it.end)) }
        assertEquals(AssignmentLinkKind.EDUCON_PAGE, links[0].link.kind)
        assertEquals("https://educon2.tyuiu.ru/course/view.php?id=7", links[0].link.url)
        assertEquals(AssignmentLinkKind.WEB, links[1].link.kind)
        assertEquals(AssignmentLinkKind.WEB, links[2].link.kind)
        assertEquals(AssignmentLinkKind.FILE, links[3].link.kind)
        assertEquals("lesson.pdf", detail.descriptionFiles.single().fileName)
    }

    @Test fun dynamicNonzeroCommentsLinkToMoodleWithoutFabricatingMessages() {
        val html = """
            <div class="submissionstatustable"><table><tr><th>Submission comments</th><td>
              <a class="showcommentsnonjs" href="/mod/assign/view.php?id=42&amp;nonjscomment=abc">Show comments</a>
              <a class="comment-link" href="#">Comments (<span class="comment-link-count">3</span>)</a>
              <div class="comment-ctrl" style="display:none"><ul class="comment-list"><li class="first"></li></ul></div>
            </td></tr></table></div>
        """.trimIndent()
        val result = AssignmentPageParser.parse(html, page).comments.single()
        assertEquals(3, result.count)
        assertTrue(result.available.isEmpty())
        assertEquals("https://educon2.tyuiu.ru/mod/assign/view.php?id=42&nonjscomment=abc", result.officialUrl)
    }

    @Test fun realLoadedCommentsAreRetainedEvenIfWidgetIsCollapsed() {
        val html = """
            <div class="submissionstatustable"><table><tr><th>Комментарий к ответу</th><td>
              <div id="cmt-tmpl"><div class="comment-message"><div class="text">___content___</div></div></div>
              <a class="comment-link" href="#">Комментарии (2)</a>
              <div class="comment-ctrl" style="display:none"><ul class="comment-list">
                <li><div class="comment-message"><div class="comment-message-meta"><span class="user">Преподаватель</span> - <span class="time">21 April 2026, 12:00</span></div>
                <div class="text">Принято.<div class="comment-delete">Удалить</div></div></div></li>
                <li><div class="comment-message"><div class="text">Доработайте слайд.</div></div></li>
              </ul><div class="comment-area"><a>Сохранить комментарий</a></div></div>
            </td></tr></table></div>
        """.trimIndent()
        val result = AssignmentPageParser.parse(html, page).comments.single()
        assertEquals(2, result.count)
        assertEquals(listOf("Принято.", "Доработайте слайд."), result.available.map { it.text })
        assertEquals("Преподаватель", result.available[0].author)
        assertEquals("21 April 2026, 12:00", result.available[0].date)
        assertEquals(page, result.officialUrl)
    }

    @Test fun descriptionFilesAndFeedbackAreNotStudentSubmissionFiles() {
        val html = """
            <div id="intro"><p>Задание</p></div>
            <div id="introattachments"><ul><li><a href="/pluginfile.php/1/mod_assign/introattachment/0/teacher.docx">teacher.docx</a>
            <time>21 April 2026, 11:13</time></li></ul></div>
            <div class="submissionstatustable"><table>
             <tr><th>Файлы ответа</th><td><a href="/pluginfile.php/1/assignsubmission_file/submission_files/3/student.docx">student.docx</a></td></tr>
             <tr><th>Комментарии к файлам</th><td><a href="/pluginfile.php/1/assignsubmission_file/submission_files/3/comment.docx">comment.docx</a></td></tr>
            </table></div>
            <div class="feedback"><table><tr><th>Отзыв</th><td>Проверьте оформление.</td></tr></table></div>
        """.trimIndent()
        val detail = AssignmentPageParser.parse(html, page)
        assertEquals("Задание", detail.description)
        assertEquals("teacher.docx", detail.descriptionFiles.single().fileName)
        assertEquals("21 April 2026, 11:13", detail.descriptionFiles.single().modifiedAt)
        assertEquals(1, detail.summary.attachedFileCount)
        assertTrue(detail.statusRows.any { it == ("Отзыв" to "Проверьте оформление.") })
    }

    @Test fun unknownCommentCountIsNotAssumedZeroAndUntrustedOfficialLinkIsRejected() {
        val html = """
            <div class="submissionstatustable"><table><tr><th>Комментарии к ответу</th><td>
            <a class="showcommentsnonjs" href="https://evil.test/mod/assign/view.php?id=42">Отобразить комментарии</a>
            <div class="comment-area">Отмена</div></td></tr></table></div>
        """.trimIndent()
        val result = AssignmentPageParser.parse(html, page).comments.single()
        assertNull(result.count)
        assertTrue(result.available.isEmpty())
        assertEquals(page, result.officialUrl)
    }
    @Test fun unresolvedFilePlaceholdersAreNeverReplacedWithGuessedUrls() {
        val html = """<div id="intro"><a href="@@PLUGINFILE@@/missing.pptx">Файл</a></div>"""
        val detail = AssignmentPageParser.parse(html, page)
        assertEquals("Файл", detail.description)
        assertTrue(detail.descriptionInlineLinks.isEmpty())
        assertTrue(detail.descriptionFiles.isEmpty())
    }

    @Test fun identicalRealCommentTextsRemainSeparateMessages() {
        val html = """<div class="submissionstatustable"><table><tr><th>Комментарии к ответу</th><td>
            <a class="comment-link">Комментарии (2)</a><ul class="comment-list">
            <li><div class="comment-message"><div class="text">Да</div></div></li>
            <li><div class="comment-message"><div class="text">Да</div></div></li>
            </ul></td></tr></table></div>"""
        val result = AssignmentPageParser.parse(html, page).comments.single()
        assertEquals(2, result.count)
        assertEquals(listOf("Да", "Да"), result.available.map { it.text })
    }
}
