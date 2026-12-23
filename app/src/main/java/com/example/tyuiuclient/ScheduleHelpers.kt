package com.example.tyuiuclient

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class ParsedLesson(
    val subject: String,
    val type: String?,
    val teacher: String?,
    val room: String?
)

data class DashboardLessonInfo(
    val status: String?,
    val time: String?,
    val lessons: List<ParsedLesson>,
    val todayCount: Int
)

fun parseLessonText(raw: String): ParsedLesson {
    val clean = raw.replace(Regex("""\s+"""), " ").trim()
    val roomMatch = Regex("""ауд\.?\s*([^\s,;]+(?:\s*\([^)]+\))?)""", RegexOption.IGNORE_CASE).find(clean)
    val room = roomMatch?.groupValues?.get(1)?.trim()
    val withoutRoom = if (roomMatch != null) clean.removeRange(roomMatch.range).trim() else clean

    val typeMatch = Regex("""\((лек|лаб|пр|сем|зач|экз)[^)]*\)""", RegexOption.IGNORE_CASE).find(withoutRoom)
    if (typeMatch != null) {
        val subject = withoutRoom.substring(0, typeMatch.range.first).trim().ifEmpty { clean }
        val type = typeMatch.value.removePrefix("(").removeSuffix(")").trim()
        val teacher = withoutRoom.substring(typeMatch.range.last + 1).trim().ifEmpty { null }
        return ParsedLesson(subject = subject, type = type, teacher = teacher, room = room)
    }

    return ParsedLesson(subject = withoutRoom.ifEmpty { clean }, type = null, teacher = null, room = room)
}

fun getDashboardLessonInfo(
    schedule: List<DaySchedule>,
    now: LocalTime = LocalTime.now(),
    today: LocalDate = LocalDate.now()
): DashboardLessonInfo {
    val dow = today.dayOfWeek.value
    if (dow !in 1..6 || schedule.isEmpty()) {
        return DashboardLessonInfo(null, null, emptyList(), 0)
    }

    val day = schedule.getOrNull(dow - 1) ?: return DashboardLessonInfo(null, null, emptyList(), 0)

    val acadYearStart = if (today.monthValue >= 9) {
        LocalDate.of(today.year, 9, 1)
    } else {
        LocalDate.of(today.year - 1, 9, 1)
    }
    val firstMonday = acadYearStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val parity = if (ChronoUnit.WEEKS.between(firstMonday, currentMonday) % 2L == 0L) "odd" else "even"

    val todaySlots = day.slots.mapNotNull { slot ->
        val filtered = slot.lessons.filter { it.week == "both" || it.week == parity }
        if (filtered.isEmpty()) null else slot.copy(lessons = filtered)
    }

    val timeRegex = Regex("""(\d{2})\.(\d{2})\s*-\s*(\d{2})\.(\d{2})""")
    for (slot in todaySlots) {
        val m = timeRegex.find(slot.time) ?: continue
        val start = runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }.getOrNull() ?: continue
        val end = runCatching { LocalTime.of(m.groupValues[3].toInt(), m.groupValues[4].toInt()) }.getOrNull() ?: continue

        if (!now.isBefore(start) && now.isBefore(end)) {
            return DashboardLessonInfo(
                status = "Сейчас идёт",
                time = slot.time,
                lessons = slot.lessons.map { parseLessonText(it.raw) },
                todayCount = todaySlots.size
            )
        }
        if (now.isBefore(start)) {
            return DashboardLessonInfo(
                status = "Следующая пара",
                time = slot.time,
                lessons = slot.lessons.map { parseLessonText(it.raw) },
                todayCount = todaySlots.size
            )
        }
    }

    return DashboardLessonInfo(null, null, emptyList(), todaySlots.size)
}

fun findCurrentLessonCourses(
    courses: List<CourseItem>,
    schedule: List<DaySchedule>,
    now: LocalTime = LocalTime.now(),
    today: LocalDate = LocalDate.now()
): List<CourseItem> {
    if (courses.isEmpty() || schedule.isEmpty()) return emptyList()

    val info = getDashboardLessonInfo(schedule, now, today)
    if (info.status != "Сейчас идёт" || info.lessons.isEmpty()) return emptyList()

    val stopWords = setOf(
        "для", "курс", "курса", "офо", "зфо", "спо", "всех", "или", "при", "под",
        "направлений", "подготовки", "технических", "основы", "язык", "языка"
    )

    fun normalize(s: String): String =
        s.lowercase()
            .replace('ё', 'е')
            .replace(Regex("""[^а-яa-z0-9]+"""), " ")
            .trim()

    fun stems(s: String): List<String> =
        normalize(s)
            .split(" ")
            .filter { it.length >= 3 && it !in stopWords && !it.all(Char::isDigit) }
            .map { if (it.length > 5) it.take(5) else it }
            .distinct()

    fun scoreMatch(subjectRaw: String, courseTitleRaw: String): Int {
        val subj = normalize(subjectRaw)
        val title = normalize(courseTitleRaw)
        if (subj.isBlank() || title.isBlank()) return 0

        var score = 0
        if (title == subj) score += 100
        else if (title.contains(subj) && subj.length >= 4) score += 60
        else if (subj.contains(title) && title.length >= 4) score += 50

        val subjStems = stems(subjectRaw)
        val titleStems = stems(courseTitleRaw)
        if (subjStems.isNotEmpty() && titleStems.isNotEmpty()) {
            val matched = subjStems.count { st ->
                titleStems.any { ts -> ts == st || ts.startsWith(st) || st.startsWith(ts) }
            }
            if (matched > 0) {
                score += matched * 20
                if (matched == subjStems.size) score += 25
            }
        }

        if (score > 0 && (title.contains("входной контроль") || title.contains("диагностик"))) {
            score -= 25
        }
        return score
    }

    val bestScores = mutableMapOf<String, Int>()
    for (lesson in info.lessons) {
        val ranked = courses
            .map { it to scoreMatch(lesson.subject, it.title) }
            .filter { it.second >= 20 }
            .sortedByDescending { it.second }

        val topScore = ranked.firstOrNull()?.second ?: continue
        // Берём лучший курс (и близкие по совпадению, если у предмета 2 курса в Educon)
        for ((course, sc) in ranked.take(2)) {
            if (sc >= topScore - 15) {
                bestScores[course.id] = maxOf(bestScores[course.id] ?: 0, sc)
            }
        }
    }

    return courses
        .filter { it.id in bestScores }
        .sortedByDescending { bestScores[it.id] ?: 0 }
}