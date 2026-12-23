package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.swisseph.builder.Catalog
import org.swisseph.builder.Parser

class SwitchTaskTest {
    private fun target(line: String, kind: String) = Catalog.target(switchTo(kind, Parser.parse(line).state))

    /** a node rises and passes the meridian, but it has no occultation and no heliacal rising */
    @Test
    fun aNodeStaysTheTargetWhereItCanBe() {
        for (c in "mtABg") {
            assertEquals(c, target("-b1.1.2027 -rise -p$c -geopos30,50,0", "metr"))
            assertEquals(c, target("-b1.1.2027 -metr -p$c -geopos30,50,0", "rise"))
            assertEquals('3', target("-b1.1.2027 -rise -p$c -geopos30,50,0", "occult"))
            assertEquals('3', target("-b1.1.2027 -metr -p$c -geopos30,50,0", "hev"))
        }
        // no heliacal rising of Pluto or an asteroid: "star pluto not found"
        for (c in "9DEFGHI") {
            assertEquals(c, target("-b1.1.2027 -rise -p$c -geopos30,50,0", "occult"))
            assertEquals('3', target("-b1.1.2027 -rise -p$c -geopos30,50,0", "hev"))
        }
        assertEquals('3', target("-b1.1.2027 -rise -ps -xs433 -geopos30,50,0", "hev"))
        assertEquals('f', target("-b1.1.2027 -rise -pf -xfSirius -geopos30,50,0", "hev"))
        assertEquals('5', target("-b1.1.2027 -rise -p5 -geopos30,50,0", "occult"))
        assertEquals('1', target("-b1.1.2027 -rise -p1 -geopos30,50,0", "hev"))
        assertEquals('3', target("-b1.1.2027 -rise -p1 -geopos30,50,0", "occult"))
        assertEquals('3', target("-b1.1.2027 -rise -p0 -geopos30,50,0", "hev"))
    }
}
