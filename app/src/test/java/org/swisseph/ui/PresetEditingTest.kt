package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PresetEditingTest {
    @Test
    fun generatesNumberingWhenNameExists() {
        val existing = setOf("Зоря Альдебаран")
        val suggested = CliViewModel.generateSuggestedPresetName("Зоря Альдебаран", existing, emptySet())
        assertEquals("Зоря Альдебаран (1)", suggested)
    }

    @Test
    fun incrementsNumberingWhenConsecutiveNamesExist() {
        val existing = setOf("Зоря Альдебаран", "Зоря Альдебаран (1)", "Зоря Альдебаран (2)")
        val suggested = CliViewModel.generateSuggestedPresetName("Зоря Альдебаран (1)", existing, emptySet())
        assertEquals("Зоря Альдебаран (3)", suggested)
    }

    @Test
    fun keepsBaseNameWhenNameIsUnique() {
        val existing = setOf("Інша зоря")
        val suggested = CliViewModel.generateSuggestedPresetName("Зоря Альдебаран", existing, emptySet())
        assertEquals("Зоря Альдебаран", suggested)
    }
}
