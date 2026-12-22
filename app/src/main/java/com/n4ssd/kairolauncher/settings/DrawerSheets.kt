package com.n4ssd.kairolauncher.settings

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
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
 * - Drawer style, background opacity & panel theme
 * - Grid columns/rows, icon size, labels & label size
 * - Drawer search position, pull-to-search & auto keyboard
 * - Sort apps inline chips + contextual Arrange apps action under Manual
 * - Fast scrollbar toggle (AA-readable disabled note under Horizontal pages)
 */

/** Drawer search bar position, pull-down-to-search, and auto keyboard consolidated into one visual row + sheet. */
fun SettingsActivity.drawerSearchRow(): View {
    val searchChoice = choiceOf("drawerSearch")!!
    val pullChoice = choiceOf("pullToSearch")!!
    val keyboardChoice = choiceOf("showKeyboard")!!

    val currentSearch = looks.str("drawerSearch")
    val currentPull = looks.on("pullToSearch")
    val currentKeyboard = looks.on("showKeyboard")
    val currentStyle = looks.drawerStyle()

    val searchIdxNow = searchChoice.values.indexOf(currentSearch).coerceAtLeast(0)

    val summary = buildList {
        add(choiceName(searchChoice, searchIdxNow))
        if (currentPull) add(getString(pullChoice.title))
        if (currentKeyboard && currentSearch != "off") add(getString(keyboardChoice.title))
    }
        .joinToString(" · ")

    val resolvedPos = resolveDrawerSearchPosition(currentSearch, currentStyle)
    val thumb =
        canvasDrawable(44f, 34f) { c, w, h ->
            drawDrawerSearchSchematic(c, w, h, resolvedPos, small = true)
        }

    return thumbRow(getString(R.string.sheet_drawer_search), summary, thumb) {
        var searchIdx = searchIdxNow
        var pullOn = currentPull
        var keyboardOn = currentKeyboard

        val cardsSlot = FrameLayout(this)
        val togglesSlot = FrameLayout(this)

        fun rebuildToggles() {
            togglesSlot.removeAllViews()
            val searchOff = searchChoice.values[searchIdx] == "off"
            val pullToggle =
                sheetToggle(
                    title = getString(pullChoice.title),
                    summary = if (pullChoice.info != 0) getString(pullChoice.info) else null,
                    checked = pullOn,
                ) { on ->
                    pullOn = on
                }
            val keyboardToggle =
                sheetToggle(
                    title = getString(keyboardChoice.title),
                    summary = if (searchOff) getString(R.string.drawer_search_off_unused) else null,
                    checked = keyboardOn,
                    enabled = !searchOff,
                ) { on ->
                    keyboardOn = on
                }
            togglesSlot.addView(sheetPanel(listOf(pullToggle, keyboardToggle)), FrameLayout.LayoutParams(-1, -2))
        }

        fun rebuildCards() {
            cardsSlot.removeAllViews()
            val items =
                searchChoice.values.mapIndexed { i, value ->
                    val pos = resolveDrawerSearchPosition(value, currentStyle)
                    VisualCardItem(
                        label = choiceName(searchChoice, i),
                        drawable =
                            canvasDrawable(62f, 44f) { c, w, h ->
                                drawDrawerSearchSchematic(c, w, h, pos, small = false)
                            },
                    )
                }
            cardsSlot.addView(
                visualCardGrid(items, searchIdx, columns = 2) { i ->
                    searchIdx = i
                    rebuildCards()
                    rebuildToggles()
                },
                FrameLayout.LayoutParams(-1, -2),
            )
        }

        rebuildCards()
        rebuildToggles()

        val body =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(cardsSlot, LinearLayout.LayoutParams(-1, -2))
                addView(
                    togglesSlot,
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = (14 * dp).roundToInt() },
                )
            }

        compositeSheet(R.string.sheet_drawer_search, body, staged = true) {
            applyChoice(searchChoice, searchChoice.values[searchIdx])
            applyChoice(pullChoice, if (pullOn) "on" else "off")
            applyChoice(keyboardChoice, if (keyboardOn) "on" else "off")
            changed()
        }
    }
}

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

/** How the drawer comes in: slides up, zooms or fades (Nova's drawer animation). */
fun SettingsActivity.drawerAnimRow(): View {
    val c = choiceOf("drawerAnim")!!
    return segmentedRow(
        title = getString(c.title),
        options = c.values.indices.map { choiceName(c, it) },
        chosen = c.values.indexOf(looks[c]).coerceAtLeast(0),
    ) { i ->
        applyChoice(c, c.values[i])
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

// ---- Private drawing helpers & live preview views ----

private fun resolveDrawerSearchPosition(search: String, style: DrawerStyle): String =
    when (search) {
        "style" -> if (style == DrawerStyle.GLASS || style == DrawerStyle.HOUSING) "bottom" else "top"
        else -> search
    }

/** Draws a tidy cols × rows grid of rounded icon squares inside a rectangle. */
private fun drawMiniGridCells(
    c: Canvas,
    paint: Paint,
    r: RectF,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    cols: Int,
    rows: Int,
    color: Int,
    radius: Float,
) {
    if (cols <= 0 || rows <= 0 || w <= 0f || h <= 0f) return
    val cw = w / cols
    val ch = h / rows
    val size = minOf(cw, ch) * 0.64f
    paint.style = Paint.Style.FILL
    paint.color = color
    for (row in 0 until rows) {
        val cy = y + (row + 0.5f) * ch
        for (col in 0 until cols) {
            val cx = x + (col + 0.5f) * cw
            r.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
            c.drawRoundRect(r, radius.coerceAtMost(size * 0.35f), radius.coerceAtMost(size * 0.35f), paint)
        }
    }
}

/** Mini drawer schematic showing the signal-orange search bar in its resolved position (top / bottom / off). */
private fun SettingsActivity.drawDrawerSearchSchematic(
    c: Canvas,
    w: Float,
    h: Float,
    resolvedPos: String,
    small: Boolean,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val r = RectF()
    val pad = (if (small) 2f else 3f) * dp
    val corner = (if (small) 5.5f else 7.5f) * dp
    val left = pad
    val top = pad
    val right = w - pad
    val bottom = h - pad
    val innerW = right - left
    val innerH = bottom - top

    paint.style = Paint.Style.FILL
    paint.color = if (small) m3.surfaceContainer else m3.surface
    r.set(left, top, right, bottom)
    c.drawRoundRect(r, corner, corner, paint)

    val gx = left + (if (small) 4f else 6f) * dp
    val gw = innerW - (if (small) 8f else 12f) * dp
    val barH = (if (small) 5f else 7f) * dp
    val gap = (if (small) 2.5f else 3.5f) * dp
    val tileColor = withAlpha(m3.onSurfaceVariant, 0xA8)
    val tileRad = (if (small) 1.6f else 2.2f) * dp

    fun drawSearchPill(y: Float) {
        paint.color = if (small) m3.onSurface else m3.signal
        r.set(gx, y, gx + gw, y + barH)
        c.drawRoundRect(r, barH / 2f, barH / 2f, paint)
        paint.color = if (small) withAlpha(m3.surface, 0xE6) else withAlpha(0xFFFFFFFF.toInt(), 0xD8)
        c.drawCircle(gx + barH * 0.55f, y + barH / 2f, barH * 0.24f, paint)
    }

    when (resolvedPos) {
        "top" -> {
            val by = top + gap
            drawSearchPill(by)
            val gridTop = by + barH + gap
            drawMiniGridCells(c, paint, r, gx, gridTop, gw, bottom - gridTop - gap, 4, 2, tileColor, tileRad)
        }
        "bottom" -> {
            val by = bottom - gap - barH
            drawMiniGridCells(c, paint, r, gx, top + gap, gw, by - top - gap * 2f, 4, 2, tileColor, tileRad)
            drawSearchPill(by)
        }
        else -> {
            drawMiniGridCells(c, paint, r, gx, top + gap, gw, innerH - gap * 2f, 4, 3, tileColor, tileRad)
        }
    }

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp
    paint.color = m3.outlineVariant
    r.set(left, top, right, bottom)
    c.drawRoundRect(r, corner, corner, paint)
}
