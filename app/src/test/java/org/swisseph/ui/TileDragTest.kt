package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** stage 6: the order of the user's tiles after a drag by touch or "Earlier" / "Later" */
class TileDragTest {
    private data class Tile(val name: String, val pinned: Boolean)

    private val a = Tile("a", true)
    private val b = Tile("b", true)
    private val c = Tile("c", false)
    private val d = Tile("d", false)
    private val e = Tile("e", false)
    private val tiles = listOf(a, b, c, d, e)

    @Test
    fun aTileTakesThePlaceOfAnotherForwardAndBack() {
        assertEquals(listOf(a, b, d, e, c), moved(tiles, 2, 4) { it.pinned })
        assertEquals(listOf(a, b, e, c, d), moved(tiles, 4, 2) { it.pinned })
        assertEquals(listOf(b, a, c, d, e), moved(tiles, 0, 1) { it.pinned })
    }

    @Test
    fun aPinnedTileStaysAmongThePinned() {
        assertNull(moved(tiles, 1, 2) { it.pinned })
        assertNull(moved(tiles, 2, 1) { it.pinned })
    }

    @Test
    fun nothingMovesOutsideTheListOrOntoItself() {
        assertNull(moved(tiles, 3, 3) { it.pinned })
        assertNull(moved(tiles, -1, 2) { it.pinned })
        assertNull(moved(tiles, 4, 5) { it.pinned })
    }

    /** the tropical and sidereal halves start on a line of their own, after any row of the user's tiles */
    @Test
    fun theRestOfTheLastLineOfTheUsersTiles() {
        assertEquals(0, mineRowRest(emptyList(), 2))
        assertEquals(1, mineRowRest(listOf(1, 1, 1), 2))
        assertEquals(0, mineRowRest(listOf(1, 1), 2))
        assertEquals(0, mineRowRest(listOf(2, 1, 1), 2))
        // a wide tile that does not fit after one narrow goes to the next line
        assertEquals(0, mineRowRest(listOf(1, 2), 2))
        assertEquals(2, mineRowRest(listOf(1, 1, 2, 1, 1), 4))
        assertEquals(2, mineRowRest(listOf(1, 1, 1, 2), 4))
        assertEquals(0, mineRowRest(listOf(2, 2), 1))
    }
}
