package com.n4ssd.kairolauncher.ui

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassBreakTest {
    private val pane = roundedOutline(69f, 77f, 302.5f, 314.5f, 42f)

    @Test
    fun thePiecesMakeUpTheWholePane() {
        repeat(200) { seed ->
            val random = Random(seed)
            val blow = Spot(107f + random.nextFloat() * 157f, 115f + random.nextFloat() * 161f)
            val shards = GlassBreak(blow, pane, random).shards
            assertTrue("${shards.size} pieces", shards.size in 25..110)
            // No hole and hardly any overlap, wherever the blow lands.
            assertEquals("seed $seed", area(pane), shards.map { area(it.outline) }.sum(), area(pane) * 0.03f)
            shards.flatMap { it.outline }.forEach {
                assertTrue(it.x in 68.9f..302.6f && it.y in 76.9f..314.6f)
            }
        }
    }

    @Test
    fun aPieceOutsideThePaneIsGone() {
        assertTrue(clipped(listOf(Spot(0f, 0f), Spot(20f, 0f), Spot(0f, 20f)), pane).size < 3)
    }

    @Test
    fun timeSlowsWithoutAJump() {
        var last = 0f
        for (i in 1..2100) {
            val now = slowed(i / 1000f)
            assertTrue("at $i ms", now - last in 0.0001f..0.0013f)
            last = now
        }
    }
}
