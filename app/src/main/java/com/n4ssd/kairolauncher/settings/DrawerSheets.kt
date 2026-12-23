package com.n4ssd.kairolauncher.settings

import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.model.DrawerSort
import com.n4ssd.kairolauncher.model.DrawerStyle
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.drawerOrdering
import com.n4ssd.kairolauncher.model.drawerStyle
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.well
import kotlin.math.roundToInt

/**
 * Consolidated App drawer settings rows & composite sheets:
 * - Sort apps inline chips + contextual Arrange apps action under Manual
 * - Fast scrollbar toggle (AA-readable disabled note under Horizontal pages)
 */

/** Sort apps inline wrapping chips + contextual Arrange apps tonal action row when Manual sort is active. */
fun SettingsActivity.drawerSortRow(): View {
    val sortChoice = choiceOf("drawerSort")!!
    val currentSort = looks.drawerOrdering().sort
    val chosen = sortChoice.values.indexOf(currentSort.key).coerceAtLeast(0)
    val options = sortChoice.values.indices.map { choiceName(sortChoice, it) }

    val footer: View? =
        if (currentSort == DrawerSort.MANUAL) {
            val bg = if (m3.housing) well(12 * dp) else rounded(m3.surfaceHigh, 12 * dp, m3.outlineVariant, dp)
            LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (52 * dp).roundToInt()
                val hPad = (12 * dp).roundToInt()
                val vPad = (8 * dp).roundToInt()
                setPaddingRelative(hPad, vPad, hPad, vPad)
                background = pressable(bg, 12 * dp)
                addView(
                    ImageView(context).apply {
                        setImageDrawable(symbol("drag", m3.onSurface))
                        scaleType = ImageView.ScaleType.CENTER
                    },
                    LinearLayout.LayoutParams((24 * dp).roundToInt(), (24 * dp).roundToInt()).apply {
                        marginEnd = (12 * dp).roundToInt()
                    },
                )
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(text(getString(R.string.arrange_apps), 14.5f, m3.onSurface, medium = true))
                        addView(text(getString(R.string.drawer_arrange_manual_hint), 13f, m3.onSurfaceVariant))
                    },
                    LinearLayout.LayoutParams(0, -2, 1f),
                )
                setOnClickListener {
                    tick()
                    arrangeTab("", home.drawer.tabOrderKeys(""))
                }
            }
        } else null

    return wrappingChipsRow(
        title = getString(sortChoice.title),
        options = options,
        chosen = chosen,
        footer = footer,
    ) { i ->
        applyChoice(sortChoice, sortChoice.values[i])
        changed()
    }
}

/** The frequently used row: off, apps, or apps with the shortcuts used most under them (Nova's suggested shortcuts). */
fun SettingsActivity.drawerFrequentRow(): View {
    val c = choiceOf("frequent")!!
    return wrappingChipsRow(
        title = getString(c.title),
        options = c.values.indices.map { choiceName(c, it) },
        chosen = c.values.indexOf(looks[c]).coerceAtLeast(0),
    ) { i ->
        applyChoice(c, c.values[i])
        changed()
    }
}

/** Fast scrollbar toggle; explains clearly why it is inactive under Horizontal pages without dimming text. */
fun SettingsActivity.drawerFastScrollRow(): View {
    val c = choiceOf("fastScroll")!!
    val inPages = looks.drawerStyle() == DrawerStyle.PAGES
    return sheetToggle(
        title = getString(c.title),
        summary =
            when {
                inPages -> getString(R.string.drawer_fast_scroll_pages)
                c.info != 0 -> getString(c.info)
                else -> null
            },
        checked = looks.on("fastScroll"),
        enabled = !inPages,
    ) { on ->
        applyChoice(c, if (on) "on" else "off")
    }
}
