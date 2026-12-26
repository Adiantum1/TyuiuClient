package com.example.tyuiuclient

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EduconTagModeTest {
    @get:Rule val rule = createComposeRule()

    @Test fun courseToolbarTagModeAndNormalNavigationAreSeparate() {
        val course = CourseItem("42", "Тестовый курс", "https://educon2.tyuiu.ru/course/view.php?id=42")
        var tags by mutableStateOf<Map<String, List<String>>>(emptyMap())
        var opened = 0
        var hidden = 0
        rule.setContent {
            MaterialTheme {
                CoursesScreen(
                    courses = listOf(course), tags = tags,
                    onChangeTags = { key, values -> tags = tags + (key to values) },
                    schedule = emptyList(), recentCourseIds = emptyList(), hiddenIds = emptySet(),
                    onToggleHide = { hidden++ }, isLoading = false, errorText = null,
                    onBack = {}, onRefresh = {}, onOpenCourse = { opened++ }
                )
            }
        }
        rule.onNodeWithText(course.title).performClick()
        rule.runOnIdle { assertEquals(1, opened) }
        rule.onNodeWithContentDescription("Редактировать теги").performClick()
        rule.onNodeWithText("Режим тегов").assertExists()
        rule.onNodeWithText(course.title).performClick()
        rule.onNodeWithTag("educonTagInput").performTextInput("Важное")
        rule.onNodeWithContentDescription("Добавить тег").performClick()
        rule.onNodeWithText("Сохранить").performClick()
        rule.onNodeWithText("#Важное").assertExists()
        rule.runOnIdle { assertEquals(1, opened); assertEquals(listOf("Важное"), tags[courseTagKey(course)]) }
        rule.onNodeWithText("Готово").performClick()
        rule.onNodeWithText(course.title).performClick()
        rule.runOnIdle { assertEquals(2, opened) }
        rule.onNodeWithContentDescription("Скрыть курсы").performClick()
        rule.onNodeWithContentDescription("Скрыть").performClick()
        rule.runOnIdle { assertEquals(1, hidden) }
    }

    @Test fun courseContentTagModeWorksForResourcesAndCourseItself() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = EduconLocalStore(ctx, "tag-mode-test-${UUID.randomUUID()}")
        val course = CourseItem("9", "Курс", "https://educon2.tyuiu.ru/course/view.php?id=9")
        val resource = CourseActivity("Лекция PDF", "Файл", "https://educon2.tyuiu.ru/mod/resource/view.php?id=3")
        var tags by mutableStateOf<Map<String, List<String>>>(emptyMap())
        var show by mutableStateOf(true)
        var opened = 0
        try {
            rule.setContent {
                MaterialTheme {
                    if (show) CourseDetailScreen(
                        course = course, sections = listOf(CourseSection("Раздел", listOf(resource))), store = store,
                        tags = tags, onChangeTags = { key, values -> tags = tags + (key to values) },
                        grades = emptyList(), summaries = emptyMap(), statusLoading = false, statusError = null,
                        onCheckStatuses = {}, isLoading = false, errorText = null, onBack = {}, onRefresh = {},
                        onOpenActivity = { opened++ }
                    )
                }
            }
            rule.onNodeWithText(resource.title).performClick()
            rule.runOnIdle { assertEquals(1, opened) }
            rule.onNodeWithContentDescription("Редактировать теги").performClick()
            rule.onNodeWithText(resource.title).performClick()
            rule.onNodeWithTag("educonTagInput").performTextInput("Лекция")
            rule.onNodeWithText("Сохранить").performClick()
            rule.onNodeWithText("#Лекция").assertExists()
            rule.runOnIdle { assertEquals(listOf("Лекция"), tags[activityTagKey(resource)]); assertEquals(1, opened) }
            rule.onNodeWithText("Теги курса").performClick()
            rule.onNodeWithTag("educonTagInput").performTextInput("Курс")
            rule.onNodeWithText("Сохранить").performClick()
            rule.runOnIdle { assertEquals(listOf("Курс"), tags[courseTagKey(course)]) }
            rule.onNodeWithText("Готово").performClick()
            rule.onNodeWithText(resource.title).performClick()
            rule.runOnIdle { assertEquals(2, opened) }
        } finally {
            rule.runOnIdle { show = false }
            rule.waitForIdle()
            store.delete()
        }
    }
}
