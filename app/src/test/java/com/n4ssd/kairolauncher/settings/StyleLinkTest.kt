package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.valueLabel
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

    @Test
    fun customIconShapeIsNamedCustom() {
        val custom = "custom:s35,s35,s35,s35"
        val shapeChoice = LOOKS.first { it.key == "shape" }
        assertEquals("Custom", shapeChoice.valueLabel(custom) { if (it == R.string.shape_custom) "Custom" else "?$it" })
    }
}
