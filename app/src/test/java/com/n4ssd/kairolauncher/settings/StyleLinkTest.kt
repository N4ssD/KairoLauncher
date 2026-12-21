package com.n4ssd.kairolauncher.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class StyleLinkTest {
    @Test
    fun countsOnlyPortableSettingsThatDifferFromTheirDefaults() {
        assertEquals(0, shareableStyleCount { it.default })
        assertEquals(
            1,
            shareableStyleCount { choice ->
                when (choice.key) {
                    "accent" -> "#4287F5"
                    "g_swipeDown" -> "app:example/Main/0"
                    else -> choice.default
                }
            },
        )
    }
}
