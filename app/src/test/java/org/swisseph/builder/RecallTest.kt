package org.swisseph.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** stage 6: what a run leaves to remember */
class RecallTest {
    private fun line(s: CommandState) = Writer.write(s).joinToString(" ")

    @Test
    fun aRunGivesItsPlaceAndMoment() {
        val found = Recall.of("swetest -eswe -b1.1.2027 -ut12 -p0 -n7 -geopos30.52,50.45,180")
        assertEquals(Place(30.52, 50.45, 180.0), found.place)
        assertEquals("-b1.1.2027 -ut12", found.momentArgs)
    }

    @Test
    fun theCalendarAndTheScaleBelongToTheMoment() {
        assertEquals("-b1.1.1500jul -ut12:30", Recall.of("-b1.1.1500jul -ut12:30 -p0").momentArgs)
        assertEquals("-bj2451545.5", Recall.of("-bj2451545.5 -p0").momentArgs)
        assertEquals("-b1.1.2000 -t6", Recall.of("-b1.1.2000 -t6 -p0").momentArgs)
    }

    @Test
    fun nothingWorthKeeping() {
        val found = Recall.of("-p0 -fPL")
        assertNull(found.place)
        assertNull(found.momentArgs)
        assertNull(Recall.of("-b+20 -p0").momentArgs)
    }

    @Test
    fun aRememberedMomentReplacesOnlyTheMoment() {
        val s = Parser.parse("-b1.1.2000 -ut12 -p0 -n7 -geopos30.52,50.45,180").state
        val args = Recall.of("-b5.6.1990 -ut3:15 -p1").momentArgs!!
        assertEquals("-b5.6.1990 -ut3:15 -p0 -n7 -geopos30.52,50.45,180", line(Recall.withMoment(s, args)))
        assertEquals("-b1.1.2000 -ut12 -p0 -n7 -geopos1,2,3", line(Recall.withPlace(s, Place(1.0, 2.0, 3.0))))
    }
}
