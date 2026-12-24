package com.n4ssd.kairolauncher.ui

import com.n4ssd.kairolauncher.icons.shapeOutline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** Kairo's own icon in the icon shape: how far the shape reaches, and how big the K can be in it. */
class ShapedMarkTest {
    private fun of(shape: String) = reach(shapeOutline(shape)!!)

    @Test
    fun edgeOfACircleAndASquare() {
        assertEquals(0.5f, reachAt(of("circle"), 0f), 0.001f)
        assertEquals(0.5f, reachAt(of("circle"), (PI / 4).toFloat()), 0.001f)
        assertEquals(0.5f, reachAt(of("square"), 0f), 0.001f)
        assertEquals(0.7071f, reachAt(of("square"), (PI / 4).toFloat()), 0.001f)
        assertEquals(0.5f, reachAt(of("square"), -(PI / 2).toFloat()), 0.001f)
    }

    @Test
    fun theKShrinksOnlyWhereItWouldTouch() {
        for (shape in listOf("circle", "square", "rounded", "squircle")) assertEquals(shape, 1f, kFit(of(shape)), 0.001f)
        for (shape in listOf("pentagon", "custom:c50,c50,c50,c50")) {
            val fit = kFit(of(shape))
            assertTrue("$shape $fit", fit < 1f && fit > 0.6f)
        }
    }

    @Test
    fun everyShapeHasAnEdgeAllRound() {
        val shapes = listOf("teardrop", "pebble", "flower", "vessel", "tapered", "crop", "hexagon", "heptagon", "octagon", "custom:c30,r50,s20,r0")
        for (shape in shapes) assertTrue(shape, of(shape).all { it in 0.3f..0.72f })
    }
}
