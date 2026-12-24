package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.home.nowTitle
import com.n4ssd.kairolauncher.model.NOW
import com.n4ssd.kairolauncher.settingsCategory
import com.n4ssd.kairolauncher.home.NOW_TITLE
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.home.NOW_MEDIA_HIDDEN
import com.n4ssd.kairolauncher.home.csv
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.normalizeUrlInput
import com.n4ssd.kairolauncher.model.searchTemplate
import com.n4ssd.kairolauncher.panel
import com.n4ssd.kairolauncher.ui.field
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.legend
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.well
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.wear

/**
 * Search and Now page settings UI (docs/SETTINGS-PATTERNS.md).
 *
 * - [searchEngineRow]: inline wrapping choice chips for all 7 search engines with AA-readable gating when Web search is
 *   turned off.
 * - [nowPage]: master Now page toggle, unified Cards panel (recessed & gated when Now page is off), and a calm outside
 *   footnote for card auto-hiding and drag-to-reorder.
 */
fun SettingsActivity.searchEngineRow(): View {
    val c = choiceOf("searchEngine")!!
    val webOn = looks.on("webSearch")
    // The last chip is a custom engine (Nova's custom search URL), named by its site once one is set.
    val custom = searchTemplate(looks[c])
    val options =
        c.values.indices.map { choiceName(c, it) } +
            (custom?.let { android.net.Uri.parse(it).host?.removePrefix("www.") } ?: getString(R.string.engine_custom))
    val chosen = if (custom != null) c.values.size else c.values.indexOf(looks[c]).coerceAtLeast(0)
    val gateNote = if (!webOn) text(getString(R.string.search_engine_unused), 13f, m3.onSurfaceVariant) else null
    return wrappingChipsRow(
            title = getString(c.title),
            options = options,
            chosen = chosen,
            enabled = webOn,
            footer = gateNote,
        ) { i ->
            if (i < c.values.size) {
                applyChoice(c, c.values[i])
                changed(c.reload)
            } else
                askSearchTemplate(custom.orEmpty()) {
                    applyChoice(c, it)
                    changed(c.reload)
                }
        }
        .apply {
            tag = c.key
        }
}

/** Asks for a custom engine's web address, with %s where the query goes. One that can't be used stays to be fixed. */
private fun SettingsActivity.askSearchTemplate(current: String, onPicked: (String) -> Unit) {
    val input =
        field(current, getString(R.string.engine_custom_hint)).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSelection(length())
        }
    val box =
        FrameLayout(this).apply {
            val p = (24 * dp).roundToInt()
            setPadding(p, (12 * dp).roundToInt(), p, (4 * dp).roundToInt())
            addView(input, FrameLayout.LayoutParams(-1, -2))
            addView(
                text(getString(R.string.engine_custom_info), 13f, m3.onSurfaceVariant),
                FrameLayout.LayoutParams(-1, -2).apply { topMargin = (64 * dp).roundToInt() },
            )
        }
    val d =
        sheet()
            .setTitle(R.string.engine_custom_title)
            .setView(box)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
    d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val code = "url:" + normalizeUrlInput(input.text.toString())
        if (searchTemplate(code) == null) toast(getString(R.string.engine_custom_invalid))
        else {
            d.dismiss()
            onPicked(code)
        }
    }
}

internal val NOW_CARD_KEYS = listOf("nowClock", "nowMedia", "nowCalendar", "nowContacts", "nowApps")

/** The Radar page's cards, greyed while the page is off, and how to order them. */
internal fun SettingsActivity.nowCardRows(list: LinearLayout) {
    val nowOn = looks.on("nowPage")
    if (!nowOn) list.addView(text(getString(R.string.now_cards_unused), 13f, m3.onSurfaceVariant))
    for (key in NOW_CARD_KEYS) {
        val c = choiceOf(key)!!
        val summary = if (c.info != 0) getString(c.info) else null
        val row =
            sheetToggle(getString(c.title), summary, checked = looks[c] == "on", enabled = nowOn) { on ->
                applyChoice(c, if (on) "on" else "off")
            }
        wear(row, key)
        list.addView(card(row), cardParams())
        if (key == "nowMedia") hiddenMediaRow(nowOn)?.let { list.addView(card(it), cardParams()) }
    }
    list.addView(
        text(getString(R.string.now_cards_info), 13f, m3.onSurfaceVariant).apply {
            setPadding((12 * dp).roundToInt(), (6 * dp).roundToInt(), (12 * dp).roundToInt(), (8 * dp).roundToInt())
        },
    )
}

/** Apps the media card was told not to show (from its hold menu), as chips: a tap shows that app's media again. */
private fun SettingsActivity.hiddenMediaRow(enabled: Boolean): View? {
    val hidden = csv(store.data.getString(NOW_MEDIA_HIDDEN, null))
    if (hidden.isEmpty()) return null
    val names = hidden.map { pkg ->
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg)
    }
    val footer = text(getString(R.string.now_media_hidden_info), 13f, m3.onSurfaceVariant)
    return wrappingChipsRow(getString(R.string.now_media_hidden), names, -1, enabled, footer) { i ->
        store.data.edit().putString(NOW_MEDIA_HIDDEN, (hidden - hidden[i]).joinToString(",")).apply()
        refresh()
    }
}

/** The title at the top of the Now page: a row showing it, and a window to write another ("Reset" brings the greeting back). */
fun SettingsActivity.nowTitleRow(): View {
    val own = store.data.getString(NOW_TITLE, null)?.trim().orEmpty()
    return listItem(
        symbol("show", m3.onPrimaryContainer),
        getString(R.string.set_nowTitle),
        own.ifEmpty { getString(R.string.nowTitle_default, nowTitle()) },
        tonalIcon = true,
    ) {
        val input = field(own, nowTitle())
        val box =
            LinearLayout(this).apply {
                setPadding((24 * dp).toInt(), (8 * dp).toInt(), (24 * dp).toInt(), 0)
                addView(input, LinearLayout.LayoutParams(-1, -2))
            }
        sheet()
            .setTitle(R.string.set_nowTitle)
            .setView(box)
            .setPositiveButton(R.string.ok) { _, _ ->
                store.data.edit().putString(NOW_TITLE, input.text.toString().trim()).apply()
                changed()
            }
            .setNeutralButton(R.string.reset) { _, _ ->
                store.data.edit().remove(NOW_TITLE).apply()
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
        input.requestFocus()
    }
}
