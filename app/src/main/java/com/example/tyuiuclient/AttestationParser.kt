package com.example.tyuiuclient

import android.content.Context
import jxl.Workbook
import jxl.WorkbookSettings
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.ceil

data class AttSubject(
    val name: String,
    val maxScore: Double,
    val teacher: String
)

data class AttStudent(
    val index: Int,
    val fullName: String,
    val scores: List<Double>
) {
    val totalScore: Double get() = scores.sum()
}

data class AttestationRecord(
    val id: String,
    val title: String,
    val attNumber: Int,
    val groupName: String,
    val subjects: List<AttSubject>,
    val students: List<AttStudent>,
    val importedAt: Long
)

data class GradeResult(
    val grade: Int,
    val label: String,
    val percent: Double
)

object AttestationGrading {
    fun evaluate(score: Double, maxScore: Double): GradeResult {
        if (maxScore <= 0.0) return GradeResult(2, "Неуд", 0.0)
        val pct = (score / maxScore) * 100.0
        return when {
            pct >= 91.0 -> GradeResult(5, "Отлично", pct)
            pct >= 76.0 -> GradeResult(4, "Хорошо", pct)
            pct >= 61.0 -> GradeResult(3, "Удовл.", pct)
            else -> GradeResult(2, "Неуд", pct)
        }
    }

    fun pointsNeededFor(targetPercent: Double, currentScore: Double, maxScore: Double): Double {
        val required = ceil(maxScore * (targetPercent / 100.0) * 10.0) / 10.0
        return (required - currentScore).coerceAtLeast(0.0)
    }
}

object AttestationParser {

    fun parse(bytes: ByteArray, fileName: String): AttestationRecord {
        val isZip = bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val rows = if (isZip) readXlsxGrid(bytes) else readXlsGrid(bytes)
        if (rows.isEmpty()) error("Файл пустой")

        // 1. Ищем строку с "ФИО" — в ней же лежат названия предметов
        val headerRowIdx = rows.indexOfFirst { row ->
            row.any { it.trim().equals("ФИО", ignoreCase = true) }
        }
        if (headerRowIdx < 0) error("Не найдена строка с заголовком «ФИО»")

        val headerRow = rows[headerRowIdx]
        val fioCol = headerRow.indexOfFirst { it.trim().equals("ФИО", ignoreCase = true) }

        // 2. Определяем колонки предметов (от fioCol + 1 до "по уважительной" / "пропуски")
        val subjectCols = mutableListOf<Int>()
        for (c in (fioCol + 1) until headerRow.size) {
            val cell = headerRow[c].trim()
            if (cell.isBlank()) continue
            if (cell.contains("уважительн", ignoreCase = true) ||
                cell.contains("неуважительн", ignoreCase = true) ||
                cell.contains("пропуск", ignoreCase = true)
            ) break
            subjectCols += c
        }
        if (subjectCols.isEmpty()) error("Не найдены колонки предметов")

        // 3. Ищем строку максимумов ("баллы" / "0-30")
        val maxRowIdx = ((headerRowIdx + 1) until minOf(headerRowIdx + 6, rows.size)).firstOrNull { r ->
            rows[r].getOrNull(fioCol)?.contains("балл", ignoreCase = true) == true ||
                    subjectCols.any { c -> rows[r].getOrNull(c)?.contains("-") == true }
        }

        // 4. Ищем строку преподавателей
        val teacherRowIdx = rows.indexOfLast { row ->
            row.any { it.contains("преподавател", ignoreCase = true) }
        }

        val subjects = subjectCols.map { col ->
            val name = headerRow[col].trim()
            val maxRaw = maxRowIdx?.let { rows[it].getOrNull(col) }.orEmpty()
            val maxScore = parseMaxScore(maxRaw)
            val teacher = if (teacherRowIdx > headerRowIdx) {
                rows[teacherRowIdx].getOrNull(col)?.trim().orEmpty()
            } else ""
            AttSubject(name = name, maxScore = maxScore, teacher = teacher)
        }

        // 5. Извлекаем студентов
        val dataStart = (maxRowIdx ?: headerRowIdx) + 1
        val dataEnd = if (teacherRowIdx > dataStart) teacherRowIdx else rows.size
        val students = mutableListOf<AttStudent>()

        for (r in dataStart until dataEnd) {
            val row = rows[r]
            val name = row.getOrNull(fioCol)?.trim().orEmpty()
            if (name.isBlank()) continue
            if (name.equals("часы", true) || name.equals("зет", true) || name.equals("баллы", true)) continue
            if (name.contains("преподавател", true) || name.contains("итого", true)) continue

            val idxNum = row.getOrNull(fioCol - 1)?.trim()?.toDoubleOrNull()?.toInt()
                ?: (students.size + 1)
            val scores = subjectCols.map { col ->
                parseNumber(row.getOrNull(col).orEmpty())
            }
            students += AttStudent(index = idxNum, fullName = name, scores = scores)
        }

        if (students.isEmpty()) error("В таблице не найдены студенты")

        // 6. Определяем группу и номер аттестации
        val topText = rows.take(headerRowIdx + 4).flatten().joinToString(" ")
        val groupName = Regex("""Группа\s+([А-ЯЁA-Za-z0-9-]+)""").find(topText)?.groupValues?.get(1).orEmpty()
        val attFromSheet = Regex("""(\d+)\s*атт""", RegexOption.IGNORE_CASE).find(topText)?.groupValues?.get(1)?.toIntOrNull()
        val attFromName = Regex("""(\d+)\s*атт""", RegexOption.IGNORE_CASE).find(fileName)?.groupValues?.get(1)?.toIntOrNull()
        val attNumber = attFromSheet ?: attFromName ?: 0

        val cleanName = fileName.substringBeforeLast('.')
        val title = if (attNumber > 0) "$attNumber аттестация" else cleanName.ifBlank { "Аттестация" }
        val id = if (attNumber > 0 && groupName.isNotBlank()) {
            "${groupName}_att_$attNumber"
        } else {
            cleanName.ifBlank { "att_${System.currentTimeMillis()}" }
        }

        return AttestationRecord(
            id = id,
            title = title,
            attNumber = attNumber,
            groupName = groupName,
            subjects = subjects,
            students = students,
            importedAt = System.currentTimeMillis()
        )
    }

    private fun parseMaxScore(raw: String): Double {
        val clean = raw.trim().replace(',', '.')
        // Формат "0-30" -> берём 30
        val afterDash = Regex("""-\s*(\d+(?:\.\d+)?)""").find(clean)?.groupValues?.get(1)?.toDoubleOrNull()
        if (afterDash != null) return afterDash
        return Regex("""\d+(?:\.\d+)?""").find(clean)?.value?.toDoubleOrNull() ?: 30.0
    }

    private fun parseNumber(raw: String): Double {
        val clean = raw.trim().replace(',', '.')
        return clean.toDoubleOrNull() ?: 0.0
    }

    private fun readXlsGrid(bytes: ByteArray): List<List<String>> {
        val settings = WorkbookSettings().apply {
            encoding = "Cp1251"
            setSuppressWarnings(true)
        }
        val wb = Workbook.getWorkbook(ByteArrayInputStream(bytes), settings)
        return try {
            val sheet = wb.getSheet(0)
            List(sheet.rows) { r ->
                List(sheet.columns) { c ->
                    sheet.getCell(c, r).contents.orEmpty()
                }
            }
        } finally {
            wb.close()
        }
    }

    private fun readXlsxGrid(bytes: ByteArray): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) entries[entry.name] = zis.readBytes()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?: error("Не найден лист в .xlsx")

        val rowsMap = sortedMapOf<Int, MutableMap<Int, String>>()
        var maxCol = 0

        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(sheetBytes), "UTF-8")

        var currentRef = ""
        var currentType = ""
        var inV = false
        var inT = false
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "c" -> {
                        currentRef = parser.getAttributeValue(null, "r").orEmpty()
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                    }
                    "v" -> { inV = true; textBuf.setLength(0) }
                    "t" -> { inT = true; textBuf.setLength(0) }
                }
                XmlPullParser.TEXT -> if (inV || inT) textBuf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> {
                        val raw = textBuf.toString()
                        val value = if (inV && currentType == "s") {
                            sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                        } else raw
                        val (r, c) = parseCellRef(currentRef)
                        if (r >= 0 && c >= 0) {
                            rowsMap.getOrPut(r) { mutableMapOf() }[c] = value
                            if (c > maxCol) maxCol = c
                        }
                        inV = false
                        inT = false
                    }
                }
            }
            event = parser.next()
        }

        val maxRow = rowsMap.keys.lastOrNull() ?: return emptyList()
        return List(maxRow + 1) { r ->
            val row = rowsMap[r].orEmpty()
            List(maxCol + 1) { c -> row[c].orEmpty() }
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inSi = false
        var inT = false
        val buf = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; buf.setLength(0) }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) buf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> { list += buf.toString(); inSi = false }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseCellRef(ref: String): Pair<Int, Int> {
        val m = Regex("""([A-Z]+)(\d+)""").matchEntire(ref) ?: return -1 to -1
        var col = 0
        for (ch in m.groupValues[1]) col = col * 26 + (ch - 'A' + 1)
        return (m.groupValues[2].toInt() - 1) to (col - 1)
    }
}

object AttestationStorage {
    private fun file(context: Context): File = File(context.filesDir, "attestations_cache.json")

    fun loadAll(context: Context): List<AttestationRecord> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            List(arr.length()) { i -> fromJson(arr.getJSONObject(i)) }
                .sortedWith(compareBy<AttestationRecord> { if (it.attNumber == 0) 99 else it.attNumber }.thenBy { it.importedAt })
        }.getOrDefault(emptyList())
    }

    fun saveAll(context: Context, list: List<AttestationRecord>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        file(context).writeText(arr.toString())
    }

    private fun toJson(rec: AttestationRecord): JSONObject = JSONObject().apply {
        put("id", rec.id)
        put("title", rec.title)
        put("attNumber", rec.attNumber)
        put("groupName", rec.groupName)
        put("importedAt", rec.importedAt)
        put("subjects", JSONArray().apply {
            rec.subjects.forEach { s ->
                put(JSONObject().apply {
                    put("name", s.name)
                    put("maxScore", s.maxScore)
                    put("teacher", s.teacher)
                })
            }
        })
        put("students", JSONArray().apply {
            rec.students.forEach { st ->
                put(JSONObject().apply {
                    put("index", st.index)
                    put("fullName", st.fullName)
                    put("scores", JSONArray().apply { st.scores.forEach { put(it) } })
                })
            }
        })
    }

    private fun fromJson(o: JSONObject): AttestationRecord {
        val subjArr = o.getJSONArray("subjects")
        val subjects = List(subjArr.length()) { i ->
            val s = subjArr.getJSONObject(i)
            AttSubject(s.getString("name"), s.getDouble("maxScore"), s.optString("teacher"))
        }
        val studArr = o.getJSONArray("students")
        val students = List(studArr.length()) { i ->
            val st = studArr.getJSONObject(i)
            val scArr = st.getJSONArray("scores")
            AttStudent(
                index = st.getInt("index"),
                fullName = st.getString("fullName"),
                scores = List(scArr.length()) { j -> scArr.getDouble(j) }
            )
        }
        return AttestationRecord(
            id = o.getString("id"),
            title = o.getString("title"),
            attNumber = o.optInt("attNumber", 0),
            groupName = o.optString("groupName", ""),
            subjects = subjects,
            students = students,
            importedAt = o.optLong("importedAt", 0L)
        )
    }
}