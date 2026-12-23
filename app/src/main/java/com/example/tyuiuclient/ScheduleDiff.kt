package com.example.tyuiuclient

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class LessonDiffType { ADDED, REMOVED, CHANGED }

data class LessonChange(
    val dayName: String,
    val time: String,
    val week: String,
    val subgroup: String,
    val type: LessonDiffType,
    val oldRaw: String = "",
    val newRaw: String = ""
)

data class ScheduleDiffData(
    val updatedAt: Long,
    val changes: List<LessonChange>
)

/**
 * Элемент для отрисовки внутри дня (обычная пара или с меткой диффа).
 */
data class DisplayLessonItem(
    val time: String,
    val week: String,
    val subgroup: String,
    val raw: String,
    val diffType: LessonDiffType? = null,
    val oldRaw: String = ""
)

object ScheduleDiffEngine {

    private fun norm(s: String): String = s.trim().replace(Regex("""\s+"""), " ").lowercase()

    fun compute(oldSchedule: List<DaySchedule>, newSchedule: List<DaySchedule>): List<LessonChange> {
        if (oldSchedule.isEmpty() || newSchedule.isEmpty()) return emptyList()

        val oldByDay = oldSchedule.associateBy { norm(it.dayName) }
        val newByDay = newSchedule.associateBy { norm(it.dayName) }
        val allDays = (oldByDay.keys + newByDay.keys).distinct()

        val result = mutableListOf<LessonChange>()

        for (dayKey in allDays) {
            val oldDay = oldByDay[dayKey]
            val newDay = newByDay[dayKey]
            val displayDayName = newDay?.dayName ?: oldDay?.dayName ?: continue

            val oldSlots = oldDay?.slots.orEmpty().associateBy { norm(it.time) }
            val newSlots = newDay?.slots.orEmpty().associateBy { norm(it.time) }
            val allTimes = (oldSlots.keys + newSlots.keys).distinct()

            for (timeKey in allTimes) {
                val oldSlot = oldSlots[timeKey]
                val newSlot = newSlots[timeKey]
                val displayTime = newSlot?.time ?: oldSlot?.time ?: continue

                val oldByBucket = oldSlot?.lessons.orEmpty().groupBy { it.week to it.subgroup }
                val newByBucket = newSlot?.lessons.orEmpty().groupBy { it.week to it.subgroup }
                val buckets = (oldByBucket.keys + newByBucket.keys).distinct()

                for (bucket in buckets) {
                    val (week, subgroup) = bucket
                    val oldList = oldByBucket[bucket].orEmpty().map { it.raw }.toMutableList()
                    val newList = newByBucket[bucket].orEmpty().map { it.raw }.toMutableList()

                    // Убираем точные совпадения
                    val iter = oldList.iterator()
                    while (iter.hasNext()) {
                        val oldRaw = iter.next()
                        val matchIdx = newList.indexOfFirst { norm(it) == norm(oldRaw) }
                        if (matchIdx >= 0) {
                            iter.remove()
                            newList.removeAt(matchIdx)
                        }
                    }

                    // То, что осталось с обеих сторон в том же слоте -> ИЗМЕНЕНО
                    val pairsCount = minOf(oldList.size, newList.size)
                    for (i in 0 until pairsCount) {
                        result += LessonChange(
                            dayName = displayDayName,
                            time = displayTime,
                            week = week,
                            subgroup = subgroup,
                            type = LessonDiffType.CHANGED,
                            oldRaw = oldList[i],
                            newRaw = newList[i]
                        )
                    }

                    // Лишнее в старом -> УБРАЛИ
                    for (i in pairsCount until oldList.size) {
                        result += LessonChange(
                            dayName = displayDayName,
                            time = displayTime,
                            week = week,
                            subgroup = subgroup,
                            type = LessonDiffType.REMOVED,
                            oldRaw = oldList[i]
                        )
                    }

                    // Лишнее в новом -> ДОБАВИЛИ
                    for (i in pairsCount until newList.size) {
                        result += LessonChange(
                            dayName = displayDayName,
                            time = displayTime,
                            week = week,
                            subgroup = subgroup,
                            type = LessonDiffType.ADDED,
                            newRaw = newList[i]
                        )
                    }
                }
            }
        }
        return result
    }

    /**
     * Собирает плоский список карточек для выбранного дня с учётом фильтров и удалённых пар.
     * weekFilter: "all" / "both" / "odd" / "even"
     * subgroupFilter: "all" / "1" / "2"
     */
    fun buildDayItems(
        day: DaySchedule,
        changes: List<LessonChange>,
        weekFilter: String,
        subgroupFilter: String
    ): List<DisplayLessonItem> {
        fun matchesFilters(week: String, subgroup: String): Boolean {
            val weekOk = weekFilter == "all" || weekFilter == "both" || week == "both" || week == weekFilter
            val subOk = subgroupFilter == "all" || subgroup == "all" || subgroup == subgroupFilter
            return weekOk && subOk
        }

        val dayChanges = changes.filter { norm(it.dayName) == norm(day.dayName) }
        val items = mutableListOf<DisplayLessonItem>()

        // 1. Текущие пары из расписания (подцепляем ADDED / CHANGED)
        for (slot in day.slots) {
            for (lesson in slot.lessons) {
                if (!matchesFilters(lesson.week, lesson.subgroup)) continue

                val matchedChange = dayChanges.firstOrNull { ch ->
                    (ch.type == LessonDiffType.ADDED || ch.type == LessonDiffType.CHANGED) &&
                            norm(ch.time) == norm(slot.time) &&
                            ch.week == lesson.week &&
                            ch.subgroup == lesson.subgroup &&
                            norm(ch.newRaw) == norm(lesson.raw)
                }

                items += DisplayLessonItem(
                    time = slot.time,
                    week = lesson.week,
                    subgroup = lesson.subgroup,
                    raw = lesson.raw,
                    diffType = matchedChange?.type,
                    oldRaw = matchedChange?.oldRaw.orEmpty()
                )
            }
        }

        // 2. Убранные пары (их уже нет в day.slots, подмешиваем из диффа)
        for (ch in dayChanges) {
            if (ch.type != LessonDiffType.REMOVED) continue
            if (!matchesFilters(ch.week, ch.subgroup)) continue
            items += DisplayLessonItem(
                time = ch.time,
                week = ch.week,
                subgroup = ch.subgroup,
                raw = ch.oldRaw,
                diffType = LessonDiffType.REMOVED,
                oldRaw = ch.oldRaw
            )
        }

        return items.sortedBy { it.time }
    }
}

object ScheduleDiffStorage {
    private fun file(context: Context): File = File(context.filesDir, "schedule_diff.json")

    fun load(context: Context): ScheduleDiffData? {
        val f = file(context)
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val arr = o.getJSONArray("changes")
            val list = List(arr.length()) { i ->
                val c = arr.getJSONObject(i)
                LessonChange(
                    dayName = c.getString("dayName"),
                    time = c.getString("time"),
                    week = c.getString("week"),
                    subgroup = c.getString("subgroup"),
                    type = LessonDiffType.valueOf(c.getString("type")),
                    oldRaw = c.optString("oldRaw", ""),
                    newRaw = c.optString("newRaw", "")
                )
            }
            if (list.isEmpty()) null else ScheduleDiffData(o.optLong("updatedAt", 0L), list)
        }.getOrNull()
    }

    fun save(context: Context, data: ScheduleDiffData) {
        val arr = JSONArray()
        data.changes.forEach { c ->
            arr.put(JSONObject().apply {
                put("dayName", c.dayName)
                put("time", c.time)
                put("week", c.week)
                put("subgroup", c.subgroup)
                put("type", c.type.name)
                put("oldRaw", c.oldRaw)
                put("newRaw", c.newRaw)
            })
        }
        val root = JSONObject().apply {
            put("updatedAt", data.updatedAt)
            put("changes", arr)
        }
        file(context).writeText(root.toString())
    }

    fun clear(context: Context) {
        val f = file(context)
        if (f.exists()) f.delete()
    }
}

@Composable
fun ScheduleDiffBanner(
    changes: List<LessonChange>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (changes.isEmpty()) return
    val added = changes.count { it.type == LessonDiffType.ADDED }
    val changed = changes.count { it.type == LessonDiffType.CHANGED }
    val removed = changes.count { it.type == LessonDiffType.REMOVED }

    val summary = buildList {
        if (added > 0) add("+$added доб.")
        if (changed > 0) add("~$changed изм.")
        if (removed > 0) add("-$removed убр.")
    }.joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Изменения: $summary",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = onClear,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Скрыть", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun DiffLessonCard(
    item: DisplayLessonItem,
    bgMode: Int,
    modifier: Modifier = Modifier
) {
    val baseSurface = if (bgMode == 0) TechColors.SurfaceSolid else TechColors.Surface

    val containerColor = when (item.diffType) {
        LessonDiffType.REMOVED -> Color(0xFF3A1418) // приглушённый красный фон
        else -> baseSurface
    }

    val border: BorderStroke = when (item.diffType) {
        LessonDiffType.REMOVED -> BorderStroke(1.5.dp, Color(0xFFD32F2F))
        LessonDiffType.CHANGED -> BorderStroke(1.5.dp, Color(0xFF4CAF50))
        LessonDiffType.ADDED -> BorderStroke(1.5.dp, Color(0xFFFFCA28))
        null -> techCardBorder()
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = border,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.time,
                        style = MaterialTheme.typography.labelLarge,
                        color = when (item.diffType) {
                            LessonDiffType.REMOVED -> Color(0xFFEF9A9A)
                            LessonDiffType.ADDED -> Color(0xFFFFD54F)
                            LessonDiffType.CHANGED -> Color(0xFF81C784)
                            null -> MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.Bold
                    )

                    if (item.diffType == LessonDiffType.CHANGED) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF4CAF50).copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "NEW",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color(0xFF81C784),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                when (item.diffType) {
                    LessonDiffType.CHANGED -> {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        textDecoration = TextDecoration.LineThrough
                                    )
                                ) {
                                    append(item.oldRaw)
                                }
                                withStyle(
                                    SpanStyle(
                                        color = Color(0xFF66BB6A),
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append("  →  ")
                                }
                                withStyle(
                                    SpanStyle(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    )
                                ) {
                                    append(item.raw)
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    LessonDiffType.REMOVED -> {
                        Text(
                            text = item.raw,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFCDD2).copy(alpha = 0.55f),
                            textDecoration = TextDecoration.LineThrough
                        )
                    }

                    else -> {
                        Text(
                            text = item.raw,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Для убранной пары: красная линия другого оттенка по центру + надпись «Убрали»
            if (item.diffType == LessonDiffType.REMOVED) {
                Box(
                    modifier = Modifier.matchParentSize(),
                    contentAlignment = Alignment.Center
                ) {
                    HorizontalDivider(
                        thickness = 2.dp,
                        color = Color(0xFFFF6B6B)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF5C151B),
                        border = BorderStroke(1.dp, Color(0xFFFF6B6B))
                    ) {
                        Text(
                            text = "Убрали",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFFEBEE),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}