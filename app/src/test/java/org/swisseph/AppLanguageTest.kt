package org.swisseph

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    /** a language of the menu without texts, or texts nobody can choose */
    @Test
    fun theLanguagesOfTheMenuAreThoseOfTheTexts() {
        val res = File("src/main/res")
        val texts = res.listFiles { f -> File(f, "strings.xml").exists() }!!.map { it.name.removePrefix("values").removePrefix("-").ifEmpty { "en" } }
        val config = Regex("<locale android:name=\"(.+?)\"").findAll(File(res, "xml/locales_config.xml").readText()).map { it.groupValues[1] }
        assertEquals(texts.sorted(), AppLanguage.TAGS.sorted())
        assertEquals(AppLanguage.TAGS, config.toList())
    }

    @Test
    fun eachIsCalledAsItCallsItself() =
        assertEquals(listOf("English", "Українська", "Deutsch", "Français", "Italiano"), AppLanguage.TAGS.map(AppLanguage::nameOf))
}
