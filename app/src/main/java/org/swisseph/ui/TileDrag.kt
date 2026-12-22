package org.swisseph.ui

import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.toOffset
import org.swisseph.data.CommandRow

/**
 * The list after the item at [from] took the place of the one at [to]; null if nothing moves or the two are of
 * different groups (a pinned tile stays among the pinned).
 */
internal fun <T> moved(list: List<T>, from: Int, to: Int, group: (T) -> Any?): List<T>? {
    if (from !in list.indices || to !in list.indices || from == to) return null
    if (group(list[from]) != group(list[to])) return null
    return list.toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Stage 6: the user's own tiles are dragged by touch, by the handle (a long press is "Edit", the author 21.12.2026).
 * While a finger holds a tile the order lives here; the memory gets it once, when the finger lets go.
 * All the offsets are those of the grid's viewport, so a scroll during the drag needs no correction.
 */
@Stable
internal class TileDrag(private val grid: LazyGridState) {
    /** the order shown while dragging; null = the one from the memory */
    var order by mutableStateOf<List<CommandRow>?>(null)
        private set
    var key by mutableStateOf<Any?>(null)
        private set
    private var start by mutableStateOf(Offset.Zero)
    private var delta by mutableStateOf(Offset.Zero)
    /** the tile under the finger: a move happens on entering another, not again and again inside it */
    private var over: Any? = null

    private fun info(k: Any?): LazyGridItemInfo? = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k }

    /** the shift that keeps the dragged tile under the finger while the grid places it anew */
    fun offset(k: Any): Offset =
        if (k != key) Offset.Zero else info(k)?.let { start + delta - it.offset.toOffset() } ?: Offset.Zero

    fun begin(k: Any, shown: List<CommandRow>) {
        val i = info(k) ?: return
        key = k; start = i.offset.toOffset(); delta = Offset.Zero; over = null; order = shown
    }

    /**
     * The finger moved by [by]; [keyOf] gives a tile's key in the grid. Near the top or the bottom ([edge] px)
     * the grid scrolls.
     */
    fun drag(by: Offset, edge: Float, keyOf: (CommandRow) -> Any) {
        val k = key ?: return
        val list = order ?: return
        delta += by
        val dragged = info(k) ?: return
        val centre = start + delta + Offset(dragged.size.width / 2f, dragged.size.height / 2f)
        val info = grid.layoutInfo
        when {
            centre.y < info.viewportStartOffset + edge && by.y < 0 -> grid.dispatchRawDelta(by.y)
            centre.y > info.viewportEndOffset - edge && by.y > 0 -> grid.dispatchRawDelta(by.y)
        }
        val under = info.visibleItemsInfo.firstOrNull {
            it.key != k &&
                centre.x >= it.offset.x && centre.x < it.offset.x + it.size.width &&
                centre.y >= it.offset.y && centre.y < it.offset.y + it.size.height
        }?.key
        if (under == over) return
        over = under
        if (under == null) return
        val from = list.indexOfFirst { keyOf(it) == k }
        val to = list.indexOfFirst { keyOf(it) == under }
        moved(list, from, to) { it.pinned }?.let { order = it }
    }

    /** the order to keep, or null if it did not change */
    fun end(): List<CommandRow>? {
        val result = order
        key = null; delta = Offset.Zero; over = null
        return result
    }

    /** the memory has the new order (or nothing changed): the grid shows the memory again */
    fun settle() { order = null }
}
