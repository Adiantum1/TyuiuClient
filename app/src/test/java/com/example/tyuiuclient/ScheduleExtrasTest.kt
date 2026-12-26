package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ScheduleExtrasTest {
    @Test fun distinguishesActualExamScheduleFromTeachingCalendar() {
        assertTrue(isSessionScheduleTitle("Расписание экзаменационной сессии"))
        assertTrue(isSessionScheduleTitle("График зачётов и экзаменов"))
        assertTrue(isSessionScheduleTitle("Группа ЭПСр-25-1", "Расписание зимней сессии"))
        assertFalse(isSessionScheduleTitle("График учебного процесса"))
        assertFalse(isSessionScheduleTitle("Расписание ВО 21.12 - 26.12"))
        assertFalse(isSessionScheduleTitle("Учебный план", "Расписание сессии"))
    }

    @Test fun dateRangeChecksActualWeekAndSupportsCrossYear() {
        assertTrue(teacherSourceIncludesDate("Расписание ВО 21.12 - 26.12", LocalDate.of(2026, 12, 25)))
        assertFalse(teacherSourceIncludesDate("Расписание ВО 21.12 - 26.12", LocalDate.of(2026, 12, 28)))
        assertTrue(teacherSourceIncludesDate("Расписание 29.12–03.01", LocalDate.of(2027, 1, 1)))
        assertFalse(teacherSourceIncludesDate("Расписание 29.12.2025–03.01.2026", LocalDate.of(2027, 1, 1)))
        assertFalse(teacherSourceIncludesDate("Расписание основное", LocalDate.of(2027, 1, 1)))
    }

    @Test fun matchesTeacherSurnameAndInitials() {
        assertTrue(teacherMatches("Иванов П. С.", "иванов"))
        assertTrue(teacherMatches("Иванов П. С.", "Иванов П.С."))
        assertTrue(teacherMatches("Семёнова А. А.", "семенова"))
        assertFalse(teacherMatches("Иванов П. С.", "Петров"))
        assertFalse(teacherMatches("Иванов П. С.", ""))
        assertEquals("Иванов П. С.", teacherNameFromRaw("Физика (пр) Иванов П. С. ауд. 101"))
        assertNull(teacherNameFromRaw("Физика (пр) ауд. 101"))
    }
}
