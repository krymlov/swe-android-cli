package org.swisseph.runner

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandLineTest {
    private fun effective(line: String, engine: Engine = Engine.Swiss) =
        CommandLine.effective(CommandLine.parse(line), engine, "/e")

    @Test
    fun `the program name and extra blanks go away`() {
        val expected = listOf("-p2", "-b1.12.1900")
        assertEquals(expected, CommandLine.parse("swetest -p2 -b1.12.1900"))
        assertEquals(expected, CommandLine.parse("  -p2 \t\n -b1.12.1900  "))
        assertEquals(emptyList<String>(), CommandLine.parse("swetest"))
        assertEquals(emptyList<String>(), CommandLine.parse("  "))
    }

    @Test
    fun `quotes keep blanks, a lonely quote is a character`() {
        assertEquals(listOf("-xfGalactic Center", "-pf"), CommandLine.parse("""swetest "-xfGalactic Center" -pf"""))
        assertEquals(listOf("-xfGalactic Center"), CommandLine.parse("-xf'Galactic Center'"))
        assertEquals(listOf("-g\"", "-head"), CommandLine.parse("-g\" -head"))
    }

    @Test
    fun `the defaults stand in front of what was typed`() {
        assertEquals(listOf("-eswe", "-edir/e", "-testaa95"), effective("-testaa95"))
        assertEquals(listOf("-emos", "-edir/e", "-p0"), effective("-p0", Engine.Moshier))
    }

    @Test
    fun `the ephemeris and the folder of the user win`() {
        assertEquals(listOf("-edir/e", "-ejplde441.eph"), effective("-ejplde441.eph", Engine.Moshier))
        assertEquals(listOf("-eswe", "-edir/mine", "-p0"), effective("-edir/mine -p0"))
    }

    @Test
    fun `a shown line gives the same arguments when it is run again`() {
        for (line in listOf("-p0 \"-xfGalactic Center\"", "-g, -head", "'-x a\"b'", """"-g'|'" -head""", """-g'"' -x"'" -p0""", """"-xf a'"'" b"'""", "''")) {
            val args = CommandLine.parse(line)
            assertEquals(args, CommandLine.parse(CommandLine.display(args)))
        }
        assertEquals("swetest -eswe -p0", CommandLine.display(effective("-p0")))
    }
}
