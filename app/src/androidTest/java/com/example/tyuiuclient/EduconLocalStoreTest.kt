package com.example.tyuiuclient

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EduconLocalStoreTest {
    @Test fun structuredCacheAndMetadataPersistPerAccount() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val firstId = "test-a-${UUID.randomUUID()}"
        val secondId = "test-b-${UUID.randomUUID()}"
        val first = EduconLocalStore(ctx, firstId)
        val second = EduconLocalStore(ctx, secondId)
        val course = CourseItem("42", "Курс", "https://educon2.tyuiu.ru/course/view.php?id=42")
        val activity = CourseActivity("Задание", "Задание", "https://educon2.tyuiu.ru/mod/assign/view.php?id=9")
        val sections = listOf(CourseSection("Раздел", listOf(activity)))
        try {
            first.saveCourses(listOf(course))
            first.saveSections(course.id, sections)
            first.setTags(courseTagKey(course), listOf(" Важное ", "важное", "Семинар"))
            first.setTags(activityTagKey(activity), listOf("Сдать"))
            first.setSort(course.id, CourseActivitySort.TITLE_DESC)
            first.setScroll(course.id, 12, 45)
            val reopened = EduconLocalStore(ctx, firstId)
            assertEquals(listOf(course), reopened.courses())
            assertEquals(sections, reopened.sections(course.id))
            assertEquals(listOf("Важное", "Семинар"), reopened.tags()[courseTagKey(course)])
            assertEquals(listOf("Сдать"), reopened.tags()[activityTagKey(activity)])
            assertEquals(CourseActivitySort.TITLE_DESC, reopened.sort(course.id))
            assertEquals(12 to 45, reopened.scroll(course.id))
            reopened.applyPortableMetadata(mapOf(courseTagKey(course) to listOf("Импорт")), mapOf(course.id to CourseActivitySort.TYPE))
            assertEquals(listOf(course), reopened.courses())
            assertEquals(sections, reopened.sections(course.id))
            assertEquals(12 to 45, reopened.scroll(course.id))
            assertEquals(listOf("Импорт"), reopened.tags()[courseTagKey(course)])
            assertEquals(CourseActivitySort.TYPE, reopened.sort(course.id))
            assertTrue(second.courses().isEmpty())
            assertTrue(second.tags().isEmpty())
            assertEquals(0 to 0, second.scroll(course.id))
        } finally {
            first.delete()
            second.delete()
        }
    }
}
