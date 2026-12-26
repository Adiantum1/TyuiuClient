package com.example.tyuiuclient

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test

class SecondaryToolbarSpacingTest {
    @Test fun listPaddingDoesNotDuplicateToolbarGap() {
        for (inset in listOf(SecondaryCompactInset, SecondaryMediumInset, SecondaryWideInset)) {
            val padding = secondaryListPadding(inset)
            assertEquals(0f, padding.calculateTopPadding().value, 0f)
            assertEquals(inset.value, padding.calculateLeftPadding(LayoutDirection.Ltr).value, 0f)
            assertEquals(inset.value, padding.calculateRightPadding(LayoutDirection.Ltr).value, 0f)
            assertEquals(inset.value, padding.calculateBottomPadding().value, 0f)
        }
    }

    @Test fun filesMajorGapMatchesTheirSideInset() {
        assertEquals(16f, SecondaryWideInset.value, 0f)
        assertEquals(SecondaryWideInset, SecondaryMajorGap)
    }
}
