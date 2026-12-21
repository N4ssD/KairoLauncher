package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.accepts
import com.n4ssd.kairolauncher.model.takesAlpha

/** Counts how many portable settings differ from their defaults (what a saved backup carries to another phone). */
fun shareableStyleCount(value: (Choice) -> String): Int = LOOKS.count { choice ->
    value(choice).let { v -> v != choice.default && choice.shareable(v) }
}

/**
 * Only portable, recognised settings count. App and shortcut actions carry a device's profile ID. A colour is opaque
 * #RRGGBB, unless the colour editor lets it be see-through.
 */
private fun Choice.shareable(value: String) =
    !value.startsWith("app:") &&
        !value.startsWith("shortcut:") &&
        !value.startsWith("url:") &&
        (!value.startsWith("#") || value.length == 7 || (takesAlpha && value.length == 9)) &&
        accepts(value)
