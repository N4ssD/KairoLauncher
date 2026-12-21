package com.n4ssd.kairolauncher.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which screen of a foldable home is on, and what each screen keeps for itself (Screens.kt). */
class ScreensTest {
    @Test
    fun theTwoScreensOfAFoldableAreTold() {
        // Galaxy Z Fold: the cover screen is about 370 dp across its smallest side, the inner one about 700.
        assertEquals(Screen.COVER, screenFor(370))
        assertEquals(Screen.INNER, screenFor(707))
    }

    @Test
    fun aPhoneIsTheCoverScreen() {
        assertEquals(Screen.COVER, screenFor(360))
        assertEquals(Screen.COVER, screenFor(411))
        // Even the widest phones stay under the inner screen's threshold.
        assertEquals(Screen.COVER, screenFor(INNER_MIN_DP - 1))
    }

    @Test
    fun theThresholdBelongsToTheInnerScreen() {
        assertEquals(Screen.INNER, screenFor(INNER_MIN_DP))
    }

    @Test
    fun anUnknownWidthIsTheCoverScreen() {
        // Configuration.SMALLEST_SCREEN_WIDTH_DP_UNDEFINED is 0.
        assertEquals(Screen.COVER, screenFor(0))
    }

    @Test
    fun theInnerGridStartsBiggerThanTheDefaultOne() {
        for ((key, value) in INNER_DEFAULTS) {
            val choice = LOOKS_BY_KEY.getValue(key)
            assertTrue("$key: $value is not one of its values", value in choice.values)
            assertTrue("$key: the inner default must be bigger", value.toInt() > choice.default.toInt())
        }
    }

    @Test
    fun everyPerScreenSettingExists() {
        // A key that isn't a setting would be stored for the inner screen and never read back.
        for (key in SCREEN_KEYS) assertTrue("$key is not a setting", key in LOOKS_BY_KEY)
        assertFalse("colours are shared by both screens", "labelColor" in SCREEN_KEYS)
    }
}
