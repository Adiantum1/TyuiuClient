package com.example.tyuiuclient

internal const val EDUCON_MAX_TAGS = 12
internal const val EDUCON_MAX_NEW_TAG_LENGTH = 128

internal data class EduconTagDraftResult(val tags: List<String>, val error: String? = null)

/** Keeps personal tags case-insensitively unique, preserving the original spelling. */
internal fun addEduconTagDraft(existing: List<String>, draft: String): EduconTagDraftResult {
    val added = draft.split(',').map(String::trim).filter(String::isNotBlank)
    if (added.any { it.length > EDUCON_MAX_NEW_TAG_LENGTH })
        return EduconTagDraftResult(existing, "Тег должен быть не длиннее $EDUCON_MAX_NEW_TAG_LENGTH символов")
    val combined = (existing + added).distinctBy { it.lowercase() }
    if (combined.size > EDUCON_MAX_TAGS)
        return EduconTagDraftResult(existing, "Можно добавить не более $EDUCON_MAX_TAGS тегов")
    return EduconTagDraftResult(combined)
}
