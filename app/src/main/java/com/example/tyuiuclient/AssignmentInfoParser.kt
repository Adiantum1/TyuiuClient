package com.example.tyuiuclient

import org.jsoup.nodes.Document
import java.util.Locale

data class AssignmentSummary(
    val points: String? = null,
    val maximum: String? = null,
    val attachedFileCount: Int? = null,
    val submissionStatus: String? = null
) {
    val pointsLabel: String?
        get() = if (points != null || maximum != null) "${points ?: "—"} / ${maximum ?: "—"}" else null
    val attachmentLabel: String
        get() = when (attachedFileCount) {
            null -> "Файлы: нет данных"
            0 -> "Файлы: не прикреплены"
            else -> "Файлы: прикреплены ($attachedFileCount)"
        }
}

internal object AssignmentInfoParser {
    private val number = Regex("""^[+-]?\d+(?:[.,]\d+)?$""")
    private val range = Regex("""^\s*[+-]?\d+(?:[.,]\d+)?\s*[-–—]\s*([+-]?\d+(?:[.,]\d+)?)\s*$""")
    private val fraction = Regex("""^\s*([+-]?\d+(?:[.,]\d+)?)\s*/\s*([+-]?\d+(?:[.,]\d+)?)\s*$""")

    fun fromGrade(item: GradeItem): AssignmentSummary {
        val maximum = range.matchEntire(item.range)?.groupValues?.get(1)
            ?: item.range.trim().takeIf { number.matches(it) }
        val points = item.grade.trim().takeIf { number.matches(it) }
        return AssignmentSummary(points, maximum)
    }

    /** Parse only explicit Moodle submission fields; a submitted status is NOT proof of a file. */
    fun fromMoodle(doc: Document, rows: List<Pair<String, String>>): AssignmentSummary {
        val status = rows.firstOrNull { (label, _) ->
            val t = label.lowercase(Locale.ROOT)
            t.contains("статус ответа") || t.contains("состояние ответа") ||
                t.contains("статус представления") || t.contains("submission status")
        }?.second?.takeIf(String::isNotBlank)

        var attached: Int? = null
        for (row in doc.select(".submissionstatustable table tr")) {
            val cells = row.select("th, td")
            if (cells.size < 2) continue
            val label = cells[0].text().lowercase(Locale.ROOT)
            val value = cells[1]
            val commentOrFeedback = label.contains("комментар") || label.contains("comment") ||
                label.contains("feedback") || label.contains("отзыв")
            val fileRow = !commentOrFeedback && (label.contains("файл") || label.contains("file submission") ||
                label.contains("submission files"))
            // Teacher materials in #intro and comment/feedback attachments are not
            // files submitted by the student; count only explicit submission rows/URLs.
            val knownFileLinks = if (fileRow)
                value.select(".fileuploadsubmission a[href], .files a[href], a[href*=assignsubmission_file], a[href*=submission_files]")
            else if (!commentOrFeedback) value.select("a[href*=assignsubmission_file], a[href*=submission_files]")
            else org.jsoup.select.Elements()
            if (fileRow || knownFileLinks.isNotEmpty()) {
                val count = if (knownFileLinks.isNotEmpty()) knownFileLinks.size
                    else value.select("a[href*=pluginfile.php], a[href*=draftfile.php]").size
                attached = (attached ?: 0) + count
            }
        }

        val gradeText = rows.firstOrNull { (label, _) ->
            val t = label.trim().lowercase(Locale.ROOT)
            t == "оценка" || t == "балл" || t == "grade"
        }?.second.orEmpty()
        val grade = fraction.matchEntire(gradeText)
        return AssignmentSummary(
            points = grade?.groupValues?.get(1) ?: gradeText.trim().takeIf { number.matches(it) },
            maximum = grade?.groupValues?.get(2),
            attachedFileCount = attached,
            submissionStatus = status
        )
    }

    fun merge(report: AssignmentSummary?, detail: AssignmentSummary?): AssignmentSummary =
        AssignmentSummary(detail?.points ?: report?.points, detail?.maximum ?: report?.maximum,
            detail?.attachedFileCount, detail?.submissionStatus)

    fun forActivity(activity: CourseActivity, grades: List<GradeItem>): AssignmentSummary? {
        val byUrl = grades.filter { !it.isTotal && it.activityUrl == activity.url }
        val byId = grades.filter {
            !it.isTotal && it.activityUrl.isNotBlank() &&
                it.activityUrl.substringBefore('?').substringAfterLast("/mod/") ==
                    activity.url.substringBefore('?').substringAfterLast("/mod/") &&
                Regex("""[?&]id=(\d+)""").find(it.activityUrl)?.groupValues?.get(1) != null &&
                Regex("""[?&]id=(\d+)""").find(it.activityUrl)?.groupValues?.get(1) ==
                    Regex("""[?&]id=(\d+)""").find(activity.url)?.groupValues?.get(1)
        }
        val byName = grades.filter { !it.isTotal && it.activityUrl.isBlank() && it.name.trim().equals(activity.title.trim(), ignoreCase = true) }
        return (byUrl.singleOrNull() ?: byId.singleOrNull() ?: byName.singleOrNull())?.let(::fromGrade)
    }
}
