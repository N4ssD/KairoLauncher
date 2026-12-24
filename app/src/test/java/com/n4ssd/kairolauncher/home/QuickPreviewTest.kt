package com.n4ssd.kairolauncher.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPreviewTest {
    @Test
    fun theModeDecidesUnlessThePanelsHaveTheirOwnTheme() {
        assertTrue(quickDark("on", "auto", phone = false, now = false))
        assertFalse(quickDark("off", "auto", phone = true, now = true))
        assertTrue(quickDark("system", "auto", phone = true, now = false))
        assertFalse(quickDark("system", "auto", phone = false, now = true))
        assertTrue(quickDark("schedule", "auto", phone = false, now = true))
        assertTrue(quickDark("off", "dark", phone = false, now = false))
        assertFalse(quickDark("on", "light", phone = true, now = true))
    }
}
