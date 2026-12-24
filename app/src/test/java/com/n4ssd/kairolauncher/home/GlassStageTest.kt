package com.n4ssd.kairolauncher.home

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassStageTest {
    /** Held as one reads, the light comes from the top left; leaning the phone moves it, either way. */
    @Test
    fun lightFollowsThePhone() {
        val held = lightAngle(0f, 0.75f * 9.81f, 0f)
        assertEquals(-0.75 * PI, held.toDouble(), 1e-5)
        assertTrue(lightAngle(3f, 0.75f * 9.81f, 0f) > held)
        assertTrue(lightAngle(-3f, 0.75f * 9.81f, 0f) < held)
        assertTrue(lightAngle(0f, 0.75f * 9.81f, 1f) > held)
    }

    @Test
    fun blurKeepsAFlatColourAndSpreadsADot() {
        val flat = IntArray(12 * 9) { 0xFF336699.toInt() }
        boxBlur(flat, 12, 9, 3)
        assertTrue(flat.all { it == 0xFF336699.toInt() })
        val dot = IntArray(9 * 9) { 0xFF000000.toInt() }.also { it[4 * 9 + 4] = 0xFFFFFFFF.toInt() }
        boxBlur(dot, 9, 9, 1)
        assertTrue(dot[4 * 9 + 4] and 0xFF in 1..200)
        assertTrue(dot[4 * 9 + 6] and 0xFF > 0)
        assertEquals(dot[4 * 9 + 2], dot[4 * 9 + 6])
    }
}
