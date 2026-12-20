package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PresetEditingTest {
    private fun generateSuggestedName(baseName: String, existingNames: Set<String>): String {
        val cleanBase = baseName.replace(Regex("""\s*\(\d+\)$"""), "").trim()
        if (cleanBase !in existingNames) {
            return cleanBase
        }
        var index = 1
        while (true) {
            val candidate = "$cleanBase ($index)"
            if (candidate !in existingNames) {
                return candidate
            }
            index++
        }
    }

    @Test
    fun generatesNumberingWhenNameExists() {
        val existing = setOf("Зоря Альдебаран")
        val suggested = generateSuggestedName("Зоря Альдебаран", existing)
        assertEquals("Зоря Альдебаран (1)", suggested)
    }

    @Test
    fun incrementsNumberingWhenConsecutiveNamesExist() {
        val existing = setOf("Зоря Альдебаран", "Зоря Альдебаран (1)", "Зоря Альдебаран (2)")
        val suggested = generateSuggestedName("Зоря Альдебаран (1)", existing)
        assertEquals("Зоря Альдебаран (3)", suggested)
    }

    @Test
    fun keepsBaseNameWhenNameIsUnique() {
        val existing = setOf("Інша зоря")
        val suggested = generateSuggestedName("Зоря Альдебаран", existing)
        assertEquals("Зоря Альдебаран", suggested)
    }
}
