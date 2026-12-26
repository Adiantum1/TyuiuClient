package com.example.tyuiuclient

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.util.Locale

enum class AssignmentLinkKind { FILE, EDUCON_PAGE, WEB }

data class AssignmentDescriptionLink(
    val label: String,
    val url: String,
    val kind: AssignmentLinkKind,
    val fileName: String? = null,
    val modifiedAt: String? = null
)

data class AssignmentInlineLink(val start: Int, val end: Int, val link: AssignmentDescriptionLink)

data class AssignmentSubmissionFileRow(val label: String, val remainingText: String, val files: List<AssignmentDescriptionLink>)

// A server-side replacement may retain the same URL. Keep old saved versions intact.
internal fun submissionFileKey(link: AssignmentDescriptionLink): String =
    "submission:${link.url}:${link.modifiedAt.orEmpty()}"

data class AssignmentComment(val author: String?, val date: String?, val text: String)

data class AssignmentComments(
    val label: String,
    val count: Int?,
    val available: List<AssignmentComment>,
    val officialUrl: String?
)

/**
 * The Moodle page is untrusted markup. Extract only text, explicitly validated links and
 * the public comment-widget state; never execute page HTML, Javascript or comment actions.
 */
internal object AssignmentPageParser {
    private const val EDUCON_HOST = "educon2.tyuiu.ru"
    private val commentTemplate = Regex("""___(?:picture|name|time|content)___""", RegexOption.IGNORE_CASE)
    private val countPattern = Regex("""(?:комментар(?:ии|ий|иев)?|comments?)\s*\(\s*(\d{1,9})\s*\)""", RegexOption.IGNORE_CASE)
    private val blockTags = setOf("p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6",
        "blockquote", "ul", "ol", "li", "table", "tr", "pre", "dl", "dt", "dd")
    private val fileSuffix = Regex("""\.[A-Za-z0-9]{1,10}$""")

    fun parse(html: String, pageUrl: String): AssignmentDetail {
        // Set the base from the actual requested assignment so relative pluginfile links
        // resolve correctly, while still applying the scheme/host checks below.
        val doc = Jsoup.parse(html, pageUrl)
        val title = doc.selectFirst("#region-main h2")?.let(::visibleText)?.ifBlank { null } ?: "Задание"

        val body = StringBuilder()
        val inline = mutableListOf<AssignmentInlineLink>()
        val files = linkedMapOf<String, AssignmentDescriptionLink>()

        fun rememberFile(link: AssignmentDescriptionLink) {
            val previous = files[link.url]
            if (previous == null || previous.modifiedAt == null && link.modifiedAt != null) files[link.url] = link
        }
        fun newLine() {
            while (body.isNotEmpty() && body.last() == ' ') body.deleteCharAt(body.lastIndex)
            if (body.isNotEmpty() && body.last() != '\n') body.append('\n')
        }
        fun appendText(raw: String) {
            var text = raw.replace(Regex("""[\s\u00A0]+"""), " ")
            if (body.isEmpty() || body.last().isWhitespace()) text = text.trimStart()
            body.append(text)
        }

        // Include explicit intro-attachment containers even when a Moodle skin places
        // them next to the intro instead of inside it. Never inspect submission files here.
        val candidates = doc.select("#intro, #introattachments, .introattachments, .assign-introattachments")
        val roots = candidates.filter { candidate -> candidates.none { other -> other !== candidate && other in candidate.parents() } }
        for (root in roots) {
            val clean = root.clone()
            cleanMarkup(clean)

            // Moodle's file tree contains a filename link followed by a sibling modified time.
            // These are attachment cards, not prose, so remove both after collecting metadata.
            for (fileBlock in clean.select(".fileuploadsubmission").toList()) {
                val time = fileBlock.nextElementSibling()?.takeIf { it.hasClass("fileuploadsubmissiontime") }
                    ?: fileBlock.selectFirst(".fileuploadsubmissiontime, time")
                val modified = time?.let(::visibleText)?.takeIf(String::isNotBlank)
                val links = fileBlock.select("a[href]").mapNotNull { anchor ->
                    linkFor(anchor, pageUrl, modified, attachmentWidget = true)
                }
                val attachmentLinks = links.filter { it.kind == AssignmentLinkKind.FILE }
                attachmentLinks.forEach(::rememberFile)
                // A Moodle file-tree wrapper also contains UI controls (e.g. portfolio
                // buttons). Once its real attachment is extracted, do not flatten it.
                if (attachmentLinks.isNotEmpty()) {
                    time?.remove()
                    fileBlock.remove()
                }
            }

            val attachmentRoot = root.id().equals("introattachments", ignoreCase = true) ||
                root.hasClass("introattachments") || root.hasClass("assign-introattachments")
            if (attachmentRoot) {
                val remaining = clean.select("a[href]").mapNotNull {
                    linkFor(it, pageUrl, attachmentDate(it), attachmentWidget = true)
                }
                remaining.filter { it.kind == AssignmentLinkKind.FILE }.forEach(::rememberFile)
                // The explicit attachment area is not prose. Its file cards already
                // carry real labels and dates, so no empty bullets/date-only text.
                if (remaining.all { it.kind == AssignmentLinkKind.FILE }) continue
            }

            fun visit(node: Node) {
                when (node) {
                    is TextNode -> appendText(node.wholeText)
                    is Element -> {
                        val tag = node.normalName()
                        if (tag == "br" || tag == "hr") { newLine(); return }
                        if (tag == "a") {
                            val link = linkFor(node, pageUrl, attachmentDate(node), attachmentWidget = attachmentRoot)
                            if (link != null) {
                                if (link.kind == AssignmentLinkKind.FILE) rememberFile(link)
                                if (attachmentRoot && link.kind == AssignmentLinkKind.FILE) return
                                // Preserve inline link text in context; Compose will style this range
                                // and route clicks through the typed link, not raw HTML.
                                val start = body.length
                                appendText(link.label)
                                val end = body.length
                                if (end > start) inline.add(AssignmentInlineLink(start, end, link))
                                return
                            }
                        }
                        if (tag == "li" && node.text().isBlank() && node.select("a[href]").isEmpty()) return
                        if (tag in blockTags) newLine()
                        if (tag == "li") appendText("• ")
                        node.childNodes().forEach(::visit)
                        if (tag == "td" || tag == "th") appendText(" ")
                        if (tag in blockTags) newLine()
                    }
                }
            }
            // In a separate attachment-only tree omit obsolete file modification nodes;
            // their metadata was associated with the link above.
            if (attachmentRoot) clean.select(".fileuploadsubmissiontime").remove()
            visit(clean)
            newLine()
        }
        val description = body.toString().trimEnd()

        val rows = mutableListOf<Pair<String, String>>()
        val comments = mutableListOf<AssignmentComments>()
        val submissionFileRows = mutableListOf<AssignmentSubmissionFileRow>()
        for (tr in doc.select(".submissionstatustable table tr, .feedback table tr")) {
            val cells = tr.children().filter { it.normalName() == "th" || it.normalName() == "td" }
            if (cells.size < 2) continue
            val label = visibleText(cells[0])
            if (label.isBlank()) continue
            val value = cells[1]
            val commentWidget = value.selectFirst(".comment-link, .comment-link-count, .showcommentsnonjs, .comment-list, .comment-ctrl, #cmt-tmpl")
            val commentLabel = label.lowercase(Locale.ROOT).let { it.contains("комментар") || it.contains("comment") }
            if (commentWidget != null || commentLabel &&
                (commentTemplate.containsMatchIn(value.text()) || countPattern.containsMatchIn(value.text()))) {
                comments.add(parseComments(label, value, pageUrl))
            } else {
                val submissionRow = tr.closest(".submissionstatustable") != null && tr.closest(".feedback") == null
                val fileRow = if (submissionRow && !commentLabel) parseSubmissionFiles(label, value, pageUrl) else null
                if (fileRow != null) submissionFileRows.add(fileRow)
                else rows.add(label to visibleText(value))
            }
        }

        return AssignmentDetail(title, description, rows, pageUrl,
            AssignmentInfoParser.fromMoodle(doc, rows), files.values.toList(),
            inline.filter { it.start >= 0 && it.end <= description.length && it.end > it.start },
            comments, submissionFileRows)
    }

    private fun parseSubmissionFiles(label: String, cell: Element, pageUrl: String): AssignmentSubmissionFileRow? {
        val lower = label.lowercase(Locale.ROOT)
        if (lower.contains("feedback") || lower.contains("отзыв") || lower.contains("комментар") || lower.contains("comment")) return null
        val fileRow = lower.contains("файл") || lower.contains("file submission") || lower.contains("submission files")
        val clean = cell.clone()
        cleanMarkup(clean)
        val files = linkedMapOf<String, AssignmentDescriptionLink>()
        // A Moodle submission link identifies the component/file area or belongs to the
        // explicit student-file row. Never accept arbitrary links in comments or feedback.
        for (anchor in clean.select("a[href]").toList()) {
            val url = safeHttpUrl(anchor.attr("href"), pageUrl) ?: continue
            val path = url.encodedPath.lowercase(Locale.ROOT)
            if (!isTrustedEducon(url) || !(path == "/pluginfile.php" || path.startsWith("/pluginfile.php/"))) continue
            val explicitSubmission = path.contains("/assignsubmission_file/") ||
                url.queryParameter("file")?.contains("/assignsubmission_file/", ignoreCase = true) == true
            if (!fileRow && !explicitSubmission) continue
            // Explicit known foreign Moodle file areas must not be presented as student work.
            if (path.contains("/introattachment/") || path.contains("/assignfeedback_") ||
                path.contains("/comment/")) continue
            val link = linkFor(anchor, pageUrl, attachmentDate(anchor), attachmentWidget = true)
                ?.takeIf { it.kind == AssignmentLinkKind.FILE && !it.fileName.isNullOrBlank() } ?: continue
            files[link.url] = link
            val widget = anchor.closest(".fileuploadsubmission")
            if (widget != null && widget.select("a[href]").size == 1) {
                widget.nextElementSibling()?.takeIf { it.hasClass("fileuploadsubmissiontime") }?.remove()
                widget.remove()
            } else {
                anchor.closest("li")?.takeIf { it.select("a[href]").size == 1 }
                    ?.select(".fileuploadsubmissiontime, time, .filemodified")?.remove()
                anchor.remove()
            }
        }
        return files.values.toList().takeIf { it.isNotEmpty() }?.let {
            AssignmentSubmissionFileRow(label, visibleText(clean), it)
        }
    }

    private fun attachmentDate(anchor: Element): String? {
        val widget = anchor.closest(".fileuploadsubmission")
        val next = widget?.nextElementSibling()?.takeIf { it.hasClass("fileuploadsubmissiontime") }
        val own = widget?.selectFirst(".fileuploadsubmissiontime, time")
        val nearby = anchor.closest("li")?.let { li ->
            if (li.select("a[href]").size == 1) li.selectFirst(".fileuploadsubmissiontime, time, .filemodified") else null
        }
        return (next ?: own ?: nearby)?.let(::visibleText)?.takeIf(String::isNotBlank)
    }

    private fun safeHttpUrl(raw: String, pageUrl: String): HttpUrl? {
        val value = raw.trim()
        if (value.isBlank() || value.startsWith("#") || value.any { it.isISOControl() } || value.contains(92.toChar()) ||
            value.startsWith("@@PLUGINFILE@@", ignoreCase = true) || value.startsWith("@@DRAFTFILE@@", ignoreCase = true)) return null
        val explicitScheme = Regex("""^([A-Za-z][A-Za-z0-9+.-]*):""").find(value)?.groupValues?.get(1)
        if (explicitScheme != null && explicitScheme.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
        val parsed = pageUrl.toHttpUrlOrNull()?.resolve(value) ?: value.toHttpUrlOrNull() ?: return null
        if (parsed.scheme !in setOf("http", "https") || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        return parsed
    }

    private fun isTrustedEducon(url: HttpUrl) =
        url.isHttps && url.host == EDUCON_HOST && url.port == 443

    private fun isEduconFile(url: HttpUrl, attachmentWidget: Boolean): Boolean {
        if (!isTrustedEducon(url)) return false
        val path = url.encodedPath.lowercase(Locale.ROOT)
        return path == "/pluginfile.php" || path.startsWith("/pluginfile.php/") ||
            path == "/draftfile.php" || path.startsWith("/draftfile.php/") ||
            path == "/mod/resource/view.php" ||
            (attachmentWidget && path.startsWith("/mod/assign/") && fileSuffix.containsMatchIn(url.pathSegments.lastOrNull().orEmpty()))
    }

    private fun linkFor(anchor: Element, pageUrl: String, modified: String? = null,
                        attachmentWidget: Boolean = false): AssignmentDescriptionLink? {
        val url = safeHttpUrl(anchor.attr("href"), pageUrl) ?: return null
        val kind = when {
            isEduconFile(url, attachmentWidget) -> AssignmentLinkKind.FILE
            isTrustedEducon(url) -> AssignmentLinkKind.EDUCON_PAGE
            else -> AssignmentLinkKind.WEB
        }
        // Never send an external URL to the logged-in HTTP download client. Browser
        // links are opened by the user's explicit tap, with no app session credentials.
        val text = visibleText(anchor).ifBlank { anchor.attr("title").trim() }
        val pathName = url.queryParameter("file")?.substringAfterLast('/')?.takeIf { fileSuffix.containsMatchIn(it) }
            ?: url.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() && !it.endsWith(".php", true) && fileSuffix.containsMatchIn(it) }
        val fileName = if (kind == AssignmentLinkKind.FILE) (pathName ?: text.takeIf { fileSuffix.containsMatchIn(it) }) else null
        val label = text.ifBlank { fileName ?: if (kind == AssignmentLinkKind.FILE) "Файл Educon" else "Открыть ссылку" }
        return AssignmentDescriptionLink(label, url.toString(), kind, fileName, modified)
    }

    private fun parseComments(label: String, cell: Element, pageUrl: String): AssignmentComments {
        val clean = cell.clone()
        // The real Moodle template is a hidden #cmt-tmpl populated by JS later, not a comment.
        clean.select("#cmt-tmpl, template, script, style, .comment-area, .comment-delete, .comment-pagination, [id^=comment-action-]").remove()
        // The real list may be already rendered inside a collapsed widget; don't
        // discard it merely because its parent is collapsed. Only known real messages
        // are extracted below, with their own text sanitized.
        val counts = clean.select(".comment-link-count").mapNotNull { it.text().trim().toIntOrNull()?.takeIf { n -> n >= 0 } }
        val declared = counts.singleOrNull()
            ?: countPattern.find(clean.select(".comment-link").text())?.groupValues?.get(1)?.toIntOrNull()
            ?: countPattern.find(visibleText(clean))?.groupValues?.get(1)?.toIntOrNull()
        val actual = clean.select(".comment-list .comment-message, [id^=comment-list-] .comment-message").mapNotNull { message ->
            val text = message.selectFirst(".text, .comment-content")?.let(::visibleText).orEmpty()
            if (text.isBlank() || commentTemplate.containsMatchIn(text)) return@mapNotNull null
            val author = message.selectFirst(".comment-message-meta .user, .user")?.let(::visibleText)
                ?.takeIf { it.isNotBlank() && !commentTemplate.containsMatchIn(it) }
            val date = message.selectFirst(".comment-message-meta .time, .time")?.let(::visibleText)
                ?.takeIf { it.isNotBlank() && !commentTemplate.containsMatchIn(it) }
            AssignmentComment(author, date, text)
        }
        val official = cell.selectFirst("a.showcommentsnonjs[href]")?.let { safeHttpUrl(it.attr("href"), pageUrl) }
            ?.takeIf(::isTrustedEducon)?.toString() ?: pageUrl.toHttpUrlOrNull()?.takeIf(::isTrustedEducon)?.toString()
        return AssignmentComments(label, declared?.takeIf { it >= actual.size }, actual, official)
    }

    private fun cleanMarkup(root: Element) {
        root.select("script, style, template, noscript, iframe, object, embed, form, input, textarea, button, select, [hidden], [aria-hidden=true], .accesshide, .sr-only, .d-none, .hidden, .comment-delete").remove()
        root.select("[style]").filter { element ->
            val style = element.attr("style").replace(Regex("""\s+"""), "").lowercase(Locale.ROOT)
            style.contains("display:none") || style.contains("visibility:hidden")
        }.forEach { it.remove() }
    }

    private fun visibleText(element: Element): String {
        val clean = element.clone()
        cleanMarkup(clean)
        return clean.text().replace(commentTemplate, "").trim()
    }
}
