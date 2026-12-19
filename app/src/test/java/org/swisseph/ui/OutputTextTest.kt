package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class OutputTextTest {
    @Test
    fun `tabs, long lines and warnings`() {
        val source = "a\tb\n" + "x".repeat(2500) + "\nwarning: using Moshier eph.\n\n"
        val out = OutputText.of(source)
        assertEquals(source, out.text)
        assertEquals("a       b", out.lines[0])
        assertEquals(listOf(9, 2000, 500, 27), out.lines.map { it.length })
        assertEquals(2000, out.widest)
        assertEquals(listOf("warning: using Moshier eph."), out.warnings)
    }
}
