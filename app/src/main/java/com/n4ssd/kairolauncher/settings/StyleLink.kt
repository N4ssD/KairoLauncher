package com.n4ssd.kairolauncher.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.text.InputType
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.granted
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.accepts
import com.n4ssd.kairolauncher.model.actionName
import com.n4ssd.kairolauncher.model.choiceValueName
import com.n4ssd.kairolauncher.model.isSchedule
import com.n4ssd.kairolauncher.model.normalizeSettingValue
import com.n4ssd.kairolauncher.model.scheduleName
import com.n4ssd.kairolauncher.model.takesAlpha
import com.n4ssd.kairolauncher.ui.field
import com.n4ssd.kairolauncher.ui.text
import java.util.Base64
import org.json.JSONObject
import org.json.JSONTokener

private const val DESIGNER = "https://kairo.invalid/design/"
private const val MAX_PAYLOAD = 8192
private val styleUrl = Regex("https://kairo\\.invalid/design/?#s=([A-Za-z0-9_-]+)")

/** Counts how many portable settings differ from their defaults and would be encoded in [styleLink]. */
fun shareableStyleCount(value: (Choice) -> String): Int = LOOKS.count { choice ->
    value(choice).let { v -> v != choice.default && choice.shareable(v) }
}

/** A Designer #s link holds a UTF-8 JSON object encoded as unpadded URL-safe Base64. */
fun styleLink(value: (Choice) -> String): String {
    val settings = JSONObject()
    for (choice in LOOKS) {
        val v = value(choice)
        if (v != choice.default && choice.shareable(v)) settings.put(choice.key, v)
    }
    return DESIGNER + "#s=" + Base64.getUrlEncoder().withoutPadding().encodeToString(settings.toString().toByteArray())
}

/**
 * Only portable, recognised settings can be shared or applied. App and shortcut actions carry a device's profile ID. A
 * colour is opaque #RRGGBB, unless the colour editor lets it be see-through.
 */
private fun Choice.shareable(value: String) =
    !value.startsWith("app:") &&
        !value.startsWith("shortcut:") &&
        !value.startsWith("url:") &&
        (!value.startsWith("#") || value.length == 7 || (takesAlpha && value.length == 9)) &&
        accepts(value)

/** Null means an unreadable link; an empty map is a readable link with no supported changes. Never fetches the URL. */
fun readStyleLink(text: String): Map<String, String>? {
    val url = text.trim()
    if (url.length > DESIGNER.length + 3 + MAX_PAYLOAD) return null
    val payload = styleUrl.matchEntire(url)?.groupValues?.get(1) ?: return null
    if (payload.length > MAX_PAYLOAD) return null
    val settings =
        runCatching {
            val bytes = Base64.getUrlDecoder().decode(payload)
            val parser = JSONTokener(bytes.decodeToString(throwOnInvalidSequence = true))
            (parser.nextValue() as? JSONObject)?.takeIf { parser.nextClean() == '\u0000' }
        }
            .getOrNull() ?: return null
    return buildMap {
        for (choice in LOOKS) {
            val value =
                normalizeSettingValue(
                    choice.key,
                    when (val raw = settings.opt(choice.key)) {
                        true -> "on"
                        false -> "off"
                        is String,
                        is Number -> raw.toString()
                        else -> continue
                    },
                )
            if (choice.shareable(value)) put(choice.key, value)
        }
    }
}





