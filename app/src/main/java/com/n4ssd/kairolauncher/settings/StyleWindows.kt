package com.n4ssd.kairolauncher.settings

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.legendInk
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.nightMode
import com.n4ssd.kairolauncher.model.scheduleMinutes
import com.n4ssd.kairolauncher.model.scheduleName
import com.n4ssd.kairolauncher.model.scheduleTime
import com.n4ssd.kairolauncher.ui.GlassEmblem
import com.n4ssd.kairolauncher.ui.MarkColor
import com.n4ssd.kairolauncher.ui.MarkStyle
import com.n4ssd.kairolauncher.ui.glidingCard
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.legend
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.markDay
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.roundToInt

// The Theme window's own controls (Panels.kt): light or dark, the interface's colour and the logo.

private fun SettingsActivity.px(v: Int) = (v * dp).roundToInt()

/** The name over a group of controls. */
internal fun SettingsActivity.groupName(list: LinearLayout, name: Int) =
    list.addView(
        legend(getString(name), 12f, legendInk()).apply { setPadding(px(6), px(8), px(6), px(8)) },
    )

/** A card to touch, one of a [group]: [picture] over [name], the chosen one ticked. */
private fun SettingsActivity.choiceCard(
    group: String,
    picture: View,
    pictureWidth: Int,
    pictureHeight: Int,
    name: String,
    chosen: Boolean,
    tap: () -> Unit,
): View =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(px(6), px(8), px(6), px(8))
        background = pressable(if (chosen) glidingCard(this, group, name, 16 * dp) else frost(16 * dp), 16 * dp)
        addView(picture, LinearLayout.LayoutParams(pictureWidth, pictureHeight))
        addView(
            text((if (chosen) "✓  " else "") + name, 13f, if (chosen) m3.onSurface else m3.onSurfaceVariant, medium = chosen).apply {
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(0, px(6), 0, 0)
            },
        )
        contentDescription = name
        radioAccessibility(chosen)
        setOnClickListener {
            tick()
            if (!chosen) tap()
        }
    }

/** [cards] side by side, [across] to a line, all of a line as tall as its tallest. */
private fun SettingsActivity.cardLines(list: LinearLayout, cards: List<View>, across: Int) =
    cards.chunked(across).forEach { line ->
        list.addView(
            LinearLayout(this).apply {
                isBaselineAligned = false
                line.forEach {
                    addView(it, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(px(3), 0, px(3), 0) })
                }
                repeat(across - line.size) { addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)) }
            },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) },
        )
    }

/** A small screen, light or dark: two lines as a page would show them. */
private fun SettingsActivity.miniScreen(dark: Boolean): View =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(9), px(9), px(9), px(9))
        val ground = if (dark) Color.BLACK else 0xFFF6F7FB.toInt()
        val bar = if (dark) 0xFF2A2B31.toInt() else 0xFFE4E3EA.toInt()
        val ink = if (dark) 0xFFA9A8B4.toInt() else 0xFF55565F.toInt()
        background = rounded(ground, 12 * dp, m3.outlineVariant)
        addView(View(context).apply { background = rounded(bar, 5 * dp) }, LinearLayout.LayoutParams(-1, px(11)))
        addView(
            View(context).apply { background = rounded(ink, 3 * dp) },
            LinearLayout.LayoutParams(px(52), px(5)).apply { topMargin = px(8) },
        )
    }

/** Light or dark: the five ways as cards, and the start and end of a schedule under them. */
internal fun SettingsActivity.nightModeRows(list: LinearLayout) {
    val mode = choiceOf("nightMode") ?: return
    val start = choiceOf("nightStart") ?: return
    val end = choiceOf("nightEnd") ?: return
    val now = looks.nightMode().key
    fun pick(value: String) {
        applyChoice(mode, value)
    }
    groupName(list, R.string.theme_mode)
    cardLines(
        list,
        listOf("off" to R.string.drawerTheme_light, "on" to R.string.drawerTheme_dark).map { (value, name) ->
            choiceCard(mode.key, miniScreen(value == "on"), -1, px(52), getString(name), now == value) { pick(value) }
        },
        2,
    )
    cardLines(
        list,
        listOf("system" to R.string.night_system_short, "schedule" to R.string.theme_hours, "sun" to R.string.night_sun_short)
            .map { (value, name) ->
                val sign = ImageView(this).apply { setImageDrawable(nightModeGlyph(value, m3.onSurface)) }
                choiceCard(mode.key, sign, px(22), px(22), getString(name), now == value) { pick(value) }
            },
        3,
    )
    if (now == "schedule")
        for ((c, title) in listOf(start to R.string.set_nightStart, end to R.string.set_nightEnd)) {
            val value = looks.str(c.key)
            list.addView(
                card(listItem(null, getString(title), scheduleName(value) ?: value) { pickTime(c, value) }),
                cardParams(),
            )
        }
    val note =
        when {
            looks.str("accent") == "amoled" -> R.string.night_black_note
            now == "sun" -> R.string.night_sun_note
            now == "schedule" -> R.string.night_surface_hint
            else -> 0
        }
    if (note != 0)
        list.addView(text(getString(note), 12.5f, m3.onSurfaceVariant).apply { setPadding(px(10), 0, px(10), px(8)) })
}

/** Android's time picker, to the minute, in the phone's 12- or 24-hour clock. */
private fun SettingsActivity.pickTime(c: Choice, value: String) {
    val m = scheduleMinutes(value) ?: 0
    val dark = m3.dark
    val picker =
        android.app.TimePickerDialog(
            this,
            when {
                m3.housing -> if (dark) R.style.KairoDialogApplianceDark else R.style.KairoDialogAppliance
                else -> if (dark) R.style.KairoDialogDark else R.style.KairoDialog
            },
            { _, h, min -> applyChoice(c, scheduleTime(h * 60 + min)) },
            m / 60,
            m % 60,
            android.text.format.DateFormat.is24HourFormat(this),
        )
    // Tracked, so a rotation closes it with the activity instead of leaking its window.
    picker.setOnDismissListener { dialogs -= picker }
    dialogs += picker
    picker.show()
}

/** The drawer, the menus and the settings may stay light or dark whatever the mode says. */
internal fun SettingsActivity.panelsThemeRows(list: LinearLayout) {
    val c = choiceOf("drawerTheme") ?: return
    val values = listOf("auto", "light", "dark")
    val names = listOf(R.string.theme_follow, R.string.drawerTheme_light, R.string.drawerTheme_dark).map(::getString)
    groupName(list, R.string.theme_panels)
    list.addView(
        liquidSegments(names, values.indexOf(looks[c]).coerceAtLeast(0), true) { applyChoice(c, values[it]) },
        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) },
    )
}

/** The interface's colour, as small pictures of the look each one gives. */
internal fun SettingsActivity.accentRows(list: LinearLayout) {
    val c = choiceOf("accent") ?: return
    groupName(list, R.string.set_accent)
    list.addView(text(getString(R.string.theme_accent_note), 12.5f, m3.onSurfaceVariant).apply { setPadding(px(6), 0, px(6), px(6)) })
    list.addView(themeCards(c) { applyChoice(c, it) }, LinearLayout.LayoutParams(-1, -2))
    if (looks.str("accent") == "amoled")
        list.addView(text(getString(R.string.theme_amoled_note), 12.5f, m3.onSurfaceVariant).apply { setPadding(px(6), 0, px(6), px(8)) })
}

private fun SettingsActivity.emblem(style: String, color: String, framed: Boolean): View =
    ImageView(this).apply {
        val made = MarkStyle.entries.firstOrNull { it.name.lowercase() == style } ?: MarkStyle.GLASS
        setImageDrawable(GlassEmblem(resources, made, MarkColor.of(color), framed, false, framed && markDay))
    }

/** What the logo and its ground are made of; the OLED one may breathe. */
internal fun SettingsActivity.markStyleRows(list: LinearLayout) {
    val c = choiceOf("markStyle") ?: return
    val now = looks[c]
    groupName(list, R.string.set_markStyle)
    cardLines(
        list,
        c.values.mapIndexed { i, value ->
            choiceCard(c.key, emblem(value, looks.str("markColor"), true), -1, px(62), choiceName(c, i), now == value) { applyChoice(c, value) }
        },
        c.values.size,
    )
    val pulse = choiceOf("markPulse") ?: return
    if (now == "oled")
        list.addView(
            card(
                sheetToggle(getString(pulse.title), getString(pulse.info), checked = looks[pulse] == "on") {
                    applyChoice(pulse, if (it) "on" else "off")
                },
            ),
            cardParams(),
        )
}

/** The logo's own colour, each shown on the logo. */
internal fun SettingsActivity.markColorRows(list: LinearLayout) {
    val c = choiceOf("markColor") ?: return
    val now = looks[c]
    groupName(list, R.string.theme_logo_color)
    val tiles =
        c.values.mapIndexed { i, value ->
            val name = choiceName(c, i)
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(px(2), px(8), px(2), px(6))
                background = pressable(if (value == now) glidingCard(this, c.key, value, 14 * dp) else null, 14 * dp)
                addView(emblem("glass", value, false), LinearLayout.LayoutParams(px(36), px(36)))
                addView(
                    text(name, 10.5f, if (value == now) m3.onSurface else m3.onSurfaceVariant, medium = value == now).apply {
                        gravity = Gravity.CENTER
                        maxLines = 1
                        setPadding(0, px(4), 0, 0)
                    },
                )
                contentDescription = name
                radioAccessibility(value == now)
                setOnClickListener {
                    tick()
                    if (value != now) applyChoice(c, value)
                }
            }
        }
    list.addView(
        card(
            LinearLayout(this).apply {
                setPadding(px(4), px(4), px(4), px(4))
                tiles.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
            },
        ),
        cardParams(),
    )
}

/** Where the logo sits at the top of the settings, and how big it is. */
internal fun SettingsActivity.markPlaceRows(list: LinearLayout) {
    groupName(list, R.string.theme_logo_place)
    for (key in listOf("markX", "markY", "markSize")) {
        val c = choiceOf(key) ?: continue
        list.addView(
            card(
                stepperRow(getString(c.title), null, c.values.indexOf(looks[c]).coerceAtLeast(0), 0, c.values.lastIndex, label = { c.shown[it] }) {
                    applyChoice(c, c.values[it])
                },
            ),
            cardParams(),
        )
    }
}
