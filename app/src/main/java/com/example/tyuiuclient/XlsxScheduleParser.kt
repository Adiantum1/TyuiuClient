package com.example.tyuiuclient

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object XlsxScheduleParser {

    private data class MergeRange(val minR: Int, val minC: Int, val maxR: Int, val maxC: Int)
    private data class SheetData(
        val name: String,
        val cells: Map<Pair<Int, Int>, String>,
        val merges: List<MergeRange>,
        val maxRow: Int,
        val maxCol: Int
    )

    private fun readSheets(xlsxBytes: ByteArray): List<SheetData> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) entries[entry.name] = zis.readBytes()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(ByteArrayInputStream(it)) }.orEmpty()
        val rels = entries["xl/_rels/workbook.xml.rels"]?.let { parseRels(ByteArrayInputStream(it)) }.orEmpty()
        val sheetsMeta = entries["xl/workbook.xml"]?.let { parseWorkbook(ByteArrayInputStream(it)) }.orEmpty()
        return sheetsMeta.mapNotNull { (name, rId) ->
            if (name == "!") return@mapNotNull null
            val target = rels[rId] ?: return@mapNotNull null
            val path = if (target.startsWith("/")) target.drop(1) else "xl/$target"
            val sheetBytes = entries[path] ?: return@mapNotNull null
            parseSheet(name, ByteArrayInputStream(sheetBytes), sharedStrings)
        }
    }

    private fun findTimeColumn(sheet: SheetData, row: Int, groupCol: Int): Int =
        (groupCol - 1 downTo 1).firstOrNull {
            sheet.cells[row to it]?.contains("время", ignoreCase = true) == true
        } ?: -1

    fun parse(xlsxBytes: ByteArray, groupName: String): List<DaySchedule> {
        for (sheet in readSheets(xlsxBytes)) {
            for (r in 1..minOf(20, sheet.maxRow)) {
                for (c in 1..sheet.maxCol) {
                    val v = sheet.cells[r to c]?.trim() ?: continue
                    if (normalizeGroup(v) == normalizeGroup(groupName)) {
                        val timeCol = findTimeColumn(sheet, r, c)
                        if (timeCol == -1) error("Не найден столбец 'Время' для группы '$groupName'")
                        return parseGroup(sheet, c, timeCol, r)
                    }
                }
            }
        }
        error("Группа '$groupName' не найдена в файле расписания")
    }

    /**
     * All recognizable group columns in a weekly workbook, independent of the user's group.
     * Each sheet is decoded once; time/day/week/subgroup interpretation matches personal schedules.
     */
    fun parseAllGroups(xlsxBytes: ByteArray): Map<String, List<DaySchedule>> {
        val results = linkedMapOf<String, List<DaySchedule>>()
        for (sheet in readSheets(xlsxBytes)) {
            for (row in 1..minOf(20, sheet.maxRow)) {
                if ((1..sheet.maxCol).none { sheet.cells[row to it]?.contains("время", true) == true }) continue
                for (col in 1..sheet.maxCol) {
                    val label = sheet.cells[row to col]?.trim().orEmpty().replace(Regex("""\s+"""), " ")
                    // Group identifiers have a letter prefix, a dash and a two-digit admission year.
                    if (!Regex("""(?iu)^[а-яёa-z].*[-–—]\s*\d{2}(?:[-–—\s(]|$).*""").matches(label)) continue
                    val timeCol = findTimeColumn(sheet, row, col)
                    if (timeCol < 1 || results.keys.any { normalizeGroup(it) == normalizeGroup(label) }) continue
                    val days = parseGroup(sheet, col, timeCol, row)
                    if (days.any { it.slots.isNotEmpty() }) results[label] = days
                }
            }
        }
        return results
    }

    private fun parseGroup(ws: SheetData, groupCol: Int, timeCol: Int, headerRow: Int): List<DaySchedule> {
        val mergedLookup = mutableMapOf<Pair<Int, Int>, Pair<MergeRange, String>>()
        for (m in ws.merges) {
            val topVal = ws.cells[m.minR to m.minC].orEmpty()
            for (rr in m.minR..m.maxR) {
                for (cc in m.minC..m.maxC) {
                    mergedLookup[rr to cc] = m to topVal
                }
            }
        }

        fun getCell(r: Int, c: Int): Triple<String, Int, Int> {
            val merged = mergedLookup[r to c]
            return if (merged != null) {
                val (m, v) = merged
                Triple(v, m.maxR - m.minR + 1, m.maxC - m.minC + 1)
            } else {
                Triple(ws.cells[r to c].orEmpty(), 1, 1)
            }
        }

        val daysSet = setOf("ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА")
        val timeRegex = Regex("""\d{1,2}[.:]\d{2}\s*[-–—]\s*\d{1,2}[.:]\d{2}""")
        val result = mutableListOf<DaySchedule>()
        var currentDay: String? = null
        var currentSlots = mutableListOf<TimeSlot>()

        var r = headerRow + 1
        while (r <= ws.maxRow) {
            val gVal = getCell(r, groupCol).first.trim().uppercase()
            if (gVal in daysSet) {
                if (currentDay != null) {
                    result.add(DaySchedule(currentDay, currentSlots))
                }
                currentDay = gVal
                currentSlots = mutableListOf()
                r++
                continue
            }

            val tVal = ws.cells[r to timeCol]?.trim()
            if (currentDay != null && tVal != null && timeRegex.containsMatchIn(tVal)) {
                val entriesList = mutableListOf<Lesson>()
                for ((wLabel, rr) in listOf("odd" to r, "even" to r + 1)) {
                    val (v1Raw, rspan1, cspan1) = getCell(rr, groupCol)
                    val (v2Raw, rspan2, _) = getCell(rr, groupCol + 1)
                    val v1 = v1Raw.replace(Regex("\\s+"), " ").trim()
                    val v2 = v2Raw.replace(Regex("\\s+"), " ").trim()

                    if (v1.isEmpty() && v2.isEmpty()) continue

                    if (cspan1 >= 2 || (v1.isNotEmpty() && v1 == v2)) {
                        entriesList.add(Lesson(if (rspan1 >= 2) "both" else wLabel, "all", v1))
                    } else {
                        if (v1.isNotEmpty()) entriesList.add(Lesson(if (rspan1 >= 2) "both" else wLabel, "1", v1))
                        if (v2.isNotEmpty()) entriesList.add(Lesson(if (rspan2 >= 2) "both" else wLabel, "2", v2))
                    }
                }
                val unique = entriesList.distinct()
                if (unique.isNotEmpty()) {
                    currentSlots.add(TimeSlot(tVal, unique))
                }
                r += 2
                continue
            }
            r++
        }
        if (currentDay != null) {
            result.add(DaySchedule(currentDay, currentSlots))
        }
        return result
    }

    private fun newParser(input: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        return factory.newPullParser().apply { setInput(input, "UTF-8") }
    }

    private fun parseSharedStrings(input: InputStream): List<String> {
        val list = mutableListOf<String>()
        val parser = newParser(input)
        var inSi = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseRels(input: InputStream): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = newParser(input)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (id != null && target != null) map[id] = target
            }
            event = parser.next()
        }
        return map
    }

    private fun parseWorkbook(input: InputStream): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val parser = newParser(input)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name")
                val rId = parser.getAttributeValue(null, "r:id")
                if (name != null && rId != null) list.add(name to rId)
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheet(name: String, input: InputStream, sharedStrings: List<String>): SheetData {
        val cells = mutableMapOf<Pair<Int, Int>, String>()
        val merges = mutableListOf<MergeRange>()
        var maxRow = 0
        var maxCol = 0

        val parser = newParser(input)
        var currentRef: String? = null
        var currentType: String? = null
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "c" -> {
                        currentRef = parser.getAttributeValue(null, "r")
                        currentType = parser.getAttributeValue(null, "t")
                    }
                    "v" -> {
                        val ref = currentRef
                        if (ref != null) {
                            val raw = parser.nextText()
                            val text = if (currentType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            } else raw
                            val (r, c) = parseCellRef(ref)
                            cells[r to c] = text
                            if (r > maxRow) maxRow = r
                            if (c > maxCol) maxCol = c
                        }
                    }
                    "t" -> {
                        val ref = currentRef
                        if (ref != null && currentType == "inlineStr") {
                            val (r, c) = parseCellRef(ref)
                            cells[r to c] = parser.nextText()
                            if (r > maxRow) maxRow = r
                            if (c > maxCol) maxCol = c
                        }
                    }
                    "mergeCell" -> {
                        val ref = parser.getAttributeValue(null, "ref") ?: ""
                        val parts = ref.split(":")
                        if (parts.size == 2) {
                            val (r1, c1) = parseCellRef(parts[0])
                            val (r2, c2) = parseCellRef(parts[1])
                            merges.add(MergeRange(r1, c1, r2, c2))
                        }
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "c") {
                    currentRef = null
                    currentType = null
                }
            }
            event = parser.next()
        }
        return SheetData(name, cells, merges, maxRow, maxCol)
    }

    private fun parseCellRef(ref: String): Pair<Int, Int> {
        var col = 0
        var i = 0
        while (i < ref.length && ref[i].isLetter()) {
            col = col * 26 + (ref[i].uppercaseChar() - 'A' + 1)
            i++
        }
        val row = ref.substring(i).toIntOrNull() ?: 0
        return row to col
    }
    private fun normalizeGroup(s: String): String =
        s.lowercase().replace(Regex("[\\s\\-–—_]"), "")
}