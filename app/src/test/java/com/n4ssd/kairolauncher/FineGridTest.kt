package com.n4ssd.kairolauncher

import com.n4ssd.kairolauncher.home.cellCount
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.layoutIn
import com.n4ssd.kairolauncher.model.subFor
import com.n4ssd.kairolauncher.model.subValue
import org.junit.Assert.assertEquals
import org.junit.Test

/** The quarter-cell grid: positions convert between the three precisions and read back whole. */
class FineGridTest {
    @Test
    fun settingValuesAndFactorsMatch() {
        for (v in listOf("off", "on", "fine")) assertEquals(v, subValue(subFor(v)))
        assertEquals(listOf(1, 2, 4), listOf("off", "on", "fine").map(::subFor))
        assertEquals(1, subFor("garbage"))
    }

    @Test
    fun wholeToQuarterAndBack() {
        val items = listOf(Item(0, 2, 3, 2, 1, pkg = "a"), Item(0, 0, 0, pkg = "b"))
        val fine = layoutIn(items, 1, 4)
        assertEquals(listOf(8, 12, 8, 4), fine[0].let { listOf(it.x, it.y, it.w, it.h) })
        assertEquals(items.map { listOf(it.x, it.y, it.w, it.h) }, layoutIn(fine, 4, 1).map { listOf(it.x, it.y, it.w, it.h) })
    }

    @Test
    fun halfToQuarterKeepsPositions() {
        val half = listOf(Item(0, 3, 1, 2, 2, pkg = "a"))
        val fine = layoutIn(half, 2, 4)
        assertEquals(listOf(6, 2, 4, 4), fine[0].let { listOf(it.x, it.y, it.w, it.h) })
    }

    @Test
    fun sizesReadInQuartersOfACell() {
        assertEquals("2", cellCount(8, 4))
        assertEquals("1¼", cellCount(5, 4))
        assertEquals("1½", cellCount(6, 4))
        assertEquals("¾", cellCount(3, 4))
        assertEquals("1½", cellCount(3, 2))
        assertEquals("½", cellCount(1, 2))
    }
}
