package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class EduconTagEditorTest {
    @Test fun trimsAndAddsMultipleTagsWithoutChangingOriginalCase() {
        val result = addEduconTagDraft(listOf("Важное"), " важное, Сдать,  Семинар по истории ")
        assertNull(result.error)
        assertEquals(listOf("Важное", "Сдать", "Семинар по истории"), result.tags)
    }

    @Test fun blankDraftLeavesExistingTagsIntact() {
        val existing = listOf("Конспект")
        assertEquals(existing, addEduconTagDraft(existing, ", , ").tags)
    }

    @Test fun limitRejectsNewTagsWithoutDroppingOldOnes() {
        val existing = (1..EDUCON_MAX_TAGS).map { "Тег $it" }
        val result = addEduconTagDraft(existing, "Ещё один")
        assertNotNull(result.error)
        assertEquals(existing, result.tags)
        assertNull(addEduconTagDraft(existing, "тег 1").error)
    }

    @Test fun overlongNewTagRejectedWithoutChangingExisting() {
        val existing = listOf("Сдать")
        val result = addEduconTagDraft(existing, "x".repeat(EDUCON_MAX_NEW_TAG_LENGTH + 1))
        assertNotNull(result.error)
        assertEquals(existing, result.tags)
    }
}
