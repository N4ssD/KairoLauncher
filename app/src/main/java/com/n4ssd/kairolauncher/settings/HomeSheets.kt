package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.ui.spPx
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.model.Screen
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.home.granted
import com.n4ssd.kairolauncher.home.drawLiquidIndicator
import com.n4ssd.kairolauncher.icons.shapePath
import com.n4ssd.kairolauncher.model.DEFAULT_PAGE_CHOICE
import com.n4ssd.kairolauncher.model.PAGES_CHOICE
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.togglesDock
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.valueName
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Consolidated Home screen & Dock settings rows and interactive bottom sheets.
 *
 * All live previews and thumbnails draw purely on Android [Canvas] / standard Views using Appliance Light / Night
 * palette tokens and shared helpers from [SettingPatterns.kt].
 */

// ---- Shared drawing helpers ----

private val DUSK_TOP = 0xFF33404E.toInt()
private val DUSK_BOTTOM = 0xFF1E232B.toInt()
private val SAMPLE_ICON_COLORS =
    intArrayOf(
        0xFFE06D44.toInt(),
        0xFF3D998A.toInt(),
        0xFF5674A8.toInt(),
        0xFFD99B38.toInt(),
        0xFF8C63A8.toInt(),
    )

private fun drawDuskBg(canvas: Canvas, w: Float, h: Float, radius: Float, paint: Paint) {
    paint.style = Paint.Style.FILL
    paint.shader = LinearGradient(0f, 0f, w, h, DUSK_TOP, DUSK_BOTTOM, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
    paint.shader = null
}

private fun drawScaledShape(canvas: Canvas, shape: Path, cx: Float, cy: Float, size: Float, color: Int, paint: Paint) {
    paint.style = Paint.Style.FILL
    paint.color = color
    canvas.save()
    canvas.translate(cx - size / 2f, cy - size / 2f)
    canvas.scale(size / 100f, size / 100f)
    canvas.drawPath(shape, paint)
    canvas.restore()
}

private fun SettingsActivity.sheetBody(vararg children: View): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val gap = (12 * dp).roundToInt()
        children.forEachIndexed { idx, child ->
            addView(
                child,
                LinearLayout.LayoutParams(-1, -2).apply { if (idx > 0) topMargin = gap },
            )
        }
    }

fun SettingsActivity.homePagesRow(): View {
    val pages = home.pageLayout.pages
    val min = PAGES_CHOICE.values.first().toInt()
    val max = PAGES_CHOICE.values.last().toInt()
    return stepperRow(
        getString(PAGES_CHOICE.title),
        null,
        value = pages.coerceIn(min, max),
        min = min,
        max = max,
    ) { v ->
        applyChoice(PAGES_CHOICE, v.toString())
        refresh()
    }
}

// ---- 5. Home: Default page stepper ----

fun SettingsActivity.homeDefaultPageRow(): View {
    val pages = home.pageLayout.pages
    val enabled = pages > 1
    val current1Based = (home.pageLayout.defaultPage + 1).coerceIn(1, pages.coerceAtLeast(1))
    val summary =
        if (enabled) getString(R.string.pages_default_summary, current1Based, pages)
        else getString(R.string.default_page_one)
    return stepperRow(
        getString(DEFAULT_PAGE_CHOICE.title),
        summary,
        value = current1Based,
        min = 1,
        max = pages.coerceAtLeast(1),
        enabled = enabled,
    ) { v ->
        applyChoice(DEFAULT_PAGE_CHOICE, (v - 1).toString())
        refresh()
    }
}

// ---- 6. Home: Page indicator ----

private fun drawIndicatorStrip(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    style: String,
    position: Float,
    count: Int,
    color: Int,
    signal: Int,
    unit: Float,
    paint: Paint,
    rect: RectF,
) {
    paint.style = Paint.Style.FILL
    when (style) {
        "none" -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * unit
            paint.color = withAlpha(color, 0x45)
            val hw = 14 * unit
            canvas.drawLine(cx - hw, cy, cx + hw, cy, paint)
            paint.style = Paint.Style.FILL
        }
        "line" -> {
            val seg = 14 * unit
            val left = cx - seg * count / 2f
            paint.color = withAlpha(color, 0x55)
            rect.set(left, cy - unit, left + seg * count, cy + unit)
            canvas.drawRoundRect(rect, unit, unit, paint)
            paint.color = color
            rect.set(left + seg * position, cy - 1.5f * unit, left + seg * (position + 1f), cy + 1.5f * unit)
            canvas.drawRoundRect(rect, unit, unit, paint)
        }
        "liquid" -> drawLiquidIndicator(canvas, cx, cy, count, position, color, 11 * unit, 6 * unit, paint, Path())
        "plain",
        "signal" -> {
            val r = 2.6f * unit
            val step = 11 * unit
            val left = cx - step * (count - 1) / 2f
            for (i in 0 until count) {
                val near = (1f - abs(position - i)).coerceIn(0f, 1f)
                paint.color = blend(withAlpha(color, 0x80), if (style == "plain") color else signal, near)
                canvas.drawCircle(left + step * i, cy, r, paint)
            }
        }
        else -> { // "dots"
            val dot = 5f * unit
            val stretch = 10f * unit
            val gap = 5f * unit
            val widths = FloatArray(count) { i -> dot + stretch * (1f - abs(position - i)).coerceIn(0f, 1f) }
            var total = gap * (count - 1)
            for (w in widths) total += w
            var x = cx - total / 2f
            for (i in 0 until count) {
                val near = (widths[i] - dot) / stretch
                paint.color = withAlpha(color, (110 + 145 * near).toInt())
                rect.set(x, cy - dot / 2f, x + widths[i], cy + dot / 2f)
                canvas.drawRoundRect(rect, dot / 2f, dot / 2f, paint)
                x += widths[i] + gap
            }
        }
    }
}

fun SettingsActivity.homeIndicatorRow(): View {
    val c = choiceOf("indicator")!!
    val colorChoice = choiceOf("indicatorColor")!!
    val curStyle = looks[c]
    val brightInk = 0xFFF2F4F7.toInt()
    // Set, the indicator's own colour draws all of it, the current page brighter; else it's ink with the accent.
    fun ownColor() = looks[colorChoice].takeIf { it != "system" }?.let { looks.color(colorChoice.key) }

    fun indicatorGraphic(style: String, wDp: Float, hDp: Float): Drawable =
        canvasDrawable(wDp, hDp) { canvas, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = RectF()
            drawDuskBg(canvas, w, h, 7 * dp, p)
            val own = ownColor()
            drawIndicatorStrip(
                canvas,
                w / 2f,
                h / 2f,
                style,
                1f,
                3,
                own ?: brightInk,
                own ?: m3.signal,
                dp * 0.85f,
                p,
                rect,
            )
        }

    fun indicatorInfo(key: String): String =
        getString(
            when (key) {
                "plain" -> R.string.indicator_plain_info
                "signal" -> R.string.indicator_signal_info
                "dots" -> R.string.indicator_dots_info
                "line" -> R.string.indicator_line_info
                "liquid" -> R.string.indicator_liquid_info
                else -> R.string.indicator_none_info
            },
        )

    return thumbRow(getString(c.title), valueName(c), indicatorGraphic(curStyle, 44f, 34f)) {
        var selectedStyle = curStyle
        var activePage = 0
        val shape = shapePath(looks.str("shape"), Rect(0, 0, 100, 100))

        val caption =
            text(getString(R.string.indicator_tap_preview, activePage + 1), 12.5f, withAlpha(Color.WHITE, 0xCC)).apply {
                gravity = Gravity.CENTER
                setPadding(0, (6 * dp).roundToInt(), 0, 0)
            }

        val stageCanvas =
            object : View(this) {
                private val p = Paint(Paint.ANTI_ALIAS_FLAG)
                private val rect = RectF()
                var pos = 0f
                    set(v) {
                        field = v
                        invalidate()
                    }

                private var anim: ValueAnimator? = null

                override fun onDetachedFromWindow() {
                    anim?.cancel()
                    anim = null
                    super.onDetachedFromWindow()
                }

                fun animateTo(target: Int) {
                    anim?.cancel()
                    anim =
                        ValueAnimator.ofFloat(pos, target.toFloat()).apply {
                            duration = 220
                            interpolator = DecelerateInterpolator(1.5f)
                            addUpdateListener { pos = it.animatedValue as Float }
                            start()
                        }
                }

                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (98 * dp).roundToInt())
                }

                override fun onDraw(canvas: Canvas) {
                    val w = width.toFloat()
                    val padX = 16 * dp
                    // Bottom home app row (4 icons)
                    val appY = 20 * dp
                    val colW = (w - padX * 2) / 4f
                    for (i in 0 until 4) {
                        val cx = padX + colW * (i + 0.5f)
                        drawScaledShape(
                            canvas,
                            shape,
                            cx,
                            appY,
                            22 * dp,
                            withAlpha(SAMPLE_ICON_COLORS[(i + activePage) % SAMPLE_ICON_COLORS.size], 0xD9),
                            p,
                        )
                    }
                    // Indicator strip
                    if (selectedStyle != "none") {
                        val own = ownColor()
                        drawIndicatorStrip(
                            canvas,
                            w / 2f,
                            48 * dp,
                            selectedStyle,
                            pos,
                            3,
                            own ?: brightInk,
                            own ?: m3.signal,
                            dp,
                            p,
                            rect,
                        )
                    }
                    // 5-icon housing dock below
                    val dockTop = 62 * dp
                    val dockBottom = 94 * dp
                    rect.set(padX * 0.6f, dockTop, w - padX * 0.6f, dockBottom)
                    p.style = Paint.Style.FILL
                    p.color = m3.surface
                    canvas.drawRoundRect(rect, 16 * dp, 16 * dp, p)
                    rect.inset(3 * dp, 3 * dp)
                    p.color = blend(m3.surface, Color.BLACK, if (m3.dark) 0.3f else 0.08f)
                    canvas.drawRoundRect(rect, 13 * dp, 13 * dp, p)
                    val dockColW = rect.width() / 5f
                    val dockCy = rect.centerY()
                    for (i in 0 until 5) {
                        drawScaledShape(
                            canvas,
                            shape,
                            rect.left + dockColW * (i + 0.5f),
                            dockCy,
                            18 * dp,
                            SAMPLE_ICON_COLORS[i],
                            p,
                        )
                    }
                }
            }

        val previewContent =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(stageCanvas, LinearLayout.LayoutParams(-1, -2))
                addView(caption, LinearLayout.LayoutParams(-1, -2))
            }

        val radioHolder = FrameLayout(this)

        val orderedKeys = c.values.filter { it != "none" } + c.values.filter { it == "none" }

        fun updateIndicatorCaption() {
            caption.text =
                if (selectedStyle == "none") getString(R.string.indicator_hidden_preview)
                else getString(R.string.indicator_tap_preview, activePage + 1)
        }
        updateIndicatorCaption()

        lateinit var rebuildList: () -> Unit
        rebuildList = {
            val items = orderedKeys.map { key ->
                val origIdx = c.values.indexOf(key).coerceAtLeast(0)
                VisualRadioItem(
                    title = choiceName(c, origIdx),
                    summary = indicatorInfo(key),
                    drawable = indicatorGraphic(key, 44f, 28f),
                )
            }
            radioHolder.removeAllViews()
            radioHolder.addView(
                visualRadioList(items, orderedKeys.indexOf(selectedStyle).coerceAtLeast(0)) { i ->
                    selectedStyle = orderedKeys[i]
                    applyChoice(c, selectedStyle)
                    updateIndicatorCaption()
                    stageCanvas.invalidate()
                    rebuildList()
                    changed()
                },
                FrameLayout.LayoutParams(-1, -2),
            )
        }
        rebuildList()

        val stage =
            sheetPreviewStage(previewContent, wallpaper = true) {
                if (selectedStyle != "none") {
                    stageCanvas.tick()
                    activePage = (activePage + 1) % 3
                    updateIndicatorCaption()
                    stageCanvas.animateTo(activePage)
                }
            }

        val colorHolder = FrameLayout(this)
        fun colorRow() {
            colorHolder.removeAllViews()
            colorHolder.addView(
                colorLinkRow(colorChoice, looks[colorChoice]) { picked ->
                    applyChoice(colorChoice, picked)
                    stageCanvas.invalidate()
                    rebuildList()
                    colorRow()
                    changed()
                },
            )
        }
        colorRow()
        compositeSheet(
            R.string.set_indicator,
            sheetBody(stage, radioHolder, sheetPanel(listOf(colorHolder))),
            staged = false,
        )
    }
}

// ---- 7. Home: Transition effect ----

private fun SettingsActivity.transitionGraphic(effect: String, wDp: Float, hDp: Float): Drawable =
    canvasDrawable(wDp, hDp) { c, w, h ->
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF()
        val pageStroke = 1.1f * dp
        val pageFill = m3.raised
        val pageTint = withAlpha(m3.signal, 0x38)
        val pageBorder = m3.onSurfaceVariant
        val accent = m3.signal

        fun drawCard(
            l: Float,
            t: Float,
            r: Float,
            b: Float,
            fill: Int = pageFill,
            border: Int = pageBorder,
            alpha: Int = 255,
        ) {
            p.style = Paint.Style.FILL
            p.color = withAlpha(fill, alpha)
            rect.set(l, t, r, b)
            c.drawRoundRect(rect, 2.5f * dp, 2.5f * dp, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = pageStroke
            p.color = withAlpha(border, alpha)
            c.drawRoundRect(rect, 2.5f * dp, 2.5f * dp, p)
        }

        fun drawQuad(
            x0: Float,
            y0: Float,
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            x3: Float,
            y3: Float,
            fill: Int,
            border: Int,
        ) {
            val path =
                Path().apply {
                    moveTo(x0, y0)
                    lineTo(x1, y1)
                    lineTo(x2, y2)
                    lineTo(x3, y3)
                    close()
                }
            p.style = Paint.Style.FILL
            p.color = fill
            c.drawPath(path, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = pageStroke
            p.color = border
            c.drawPath(path, p)
        }

        val my = h / 2f
        val mx = w / 2f
        val pw = w * 0.34f
        val ph = h * 0.66f
        val top = my - ph / 2f
        val bot = my + ph / 2f

        when (effect) {
            "simple" -> {
                drawCard(mx - pw - 2.5f * dp, top, mx - 2.5f * dp, bot)
                drawCard(mx + 2.5f * dp, top, mx + pw + 2.5f * dp, bot, pageTint, accent)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.2f * dp
                p.color = accent
                c.drawLine(mx - 4 * dp, my, mx + 4 * dp, my, p)
            }
            "cube" -> {
                val inset = 3 * dp
                drawQuad(mx - pw, top + inset, mx, top, mx, bot, mx - pw, bot - inset, pageFill, pageBorder)
                drawQuad(mx, top, mx + pw, top + inset, mx + pw, bot - inset, mx, bot, pageTint, accent)
            }
            "flip" -> {
                drawQuad(
                    mx - pw * 0.55f,
                    top + 2.5f * dp,
                    mx + pw * 0.55f,
                    top - 1 * dp,
                    mx + pw * 0.55f,
                    bot + 1 * dp,
                    mx - pw * 0.55f,
                    bot - 2.5f * dp,
                    pageTint,
                    accent,
                )
                p.style = Paint.Style.STROKE
                p.strokeWidth = dp
                p.color = withAlpha(pageBorder, 0x99)
                c.drawLine(mx, top - 2 * dp, mx, bot + 2 * dp, p)
            }
            "flipVertical" -> {
                drawQuad(
                    mx - pw * 0.85f,
                    my - ph * 0.28f,
                    mx + pw * 0.85f,
                    my - ph * 0.28f,
                    mx + pw * 0.62f,
                    my + ph * 0.32f,
                    mx - pw * 0.62f,
                    my + ph * 0.32f,
                    pageTint,
                    accent,
                )
                p.style = Paint.Style.STROKE
                p.strokeWidth = dp
                p.color = withAlpha(pageBorder, 0x99)
                c.drawLine(mx - pw, my, mx + pw, my, p)
            }
            "glass" -> {
                drawCard(mx - pw * 0.85f, top + 1.5f * dp, mx + pw * 0.25f, bot - 1.5f * dp, pageFill, pageBorder, 140)
                drawCard(mx - pw * 0.2f, top, mx + pw * 0.9f, bot, pageTint, accent, 220)
                p.style = Paint.Style.STROKE
                p.strokeWidth = dp
                p.color = withAlpha(Color.WHITE, 0xAA)
                c.drawLine(mx + 1 * dp, top + 2 * dp, mx + 5 * dp, bot - 2 * dp, p)
            }
            "accordion" -> {
                drawCard(mx - pw * 0.95f, top, mx - pw * 0.25f, bot, pageFill, pageBorder)
                drawCard(mx - pw * 0.1f, top, mx + pw * 0.95f, bot, pageTint, accent)
            }
            "cardStack" -> {
                drawCard(mx - pw * 0.55f, top + 2.5f * dp, mx + pw * 0.55f, bot - 2.5f * dp, pageFill, pageBorder, 140)
                drawCard(mx - pw * 0.1f, top, mx + pw * 0.95f, bot, pageTint, accent)
            }
            "inOut" -> {
                drawCard(mx - pw * 0.95f, top + 3 * dp, mx - 2.5f * dp, bot - 3 * dp, pageFill, pageBorder)
                drawCard(mx + 2.5f * dp, top + 3 * dp, mx + pw * 0.95f, bot - 3 * dp, pageTint, accent)
            }
            "revolvingDoor" -> {
                drawCard(mx - pw * 0.9f, top, mx + pw * 0.15f, bot, pageFill, pageBorder, 140)
                drawQuad(
                    mx - pw * 0.9f,
                    top,
                    mx + pw * 0.8f,
                    top + 3.5f * dp,
                    mx + pw * 0.8f,
                    bot - 3.5f * dp,
                    mx - pw * 0.9f,
                    bot,
                    pageTint,
                    accent,
                )
            }
            "tablet" -> {
                val inset = 2.5f * dp
                drawQuad(
                    mx - pw - 1.5f * dp,
                    top,
                    mx - 1.5f * dp,
                    top + inset,
                    mx - 1.5f * dp,
                    bot - inset,
                    mx - pw - 1.5f * dp,
                    bot,
                    pageFill,
                    pageBorder,
                )
                drawQuad(
                    mx + 1.5f * dp,
                    top + inset,
                    mx + pw + 1.5f * dp,
                    top,
                    mx + pw + 1.5f * dp,
                    bot,
                    mx + 1.5f * dp,
                    bot - inset,
                    pageTint,
                    accent,
                )
            }
            "throw" -> {
                drawCard(mx - pw * 0.9f, top, mx + pw * 0.15f, bot, pageFill, pageBorder, 150)
                c.save()
                c.rotate(18f, mx + pw * 0.3f, bot)
                drawCard(mx - 1 * dp, top, mx + pw * 0.9f, bot, pageTint, accent)
                c.restore()
            }
            "wipe" -> {
                drawCard(mx - pw * 0.85f, top, mx + pw * 0.85f, bot, pageFill, pageBorder)
                p.style = Paint.Style.FILL
                p.color = pageTint
                c.drawRect(mx, top, mx + pw * 0.85f, bot, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.6f * dp
                p.color = accent
                c.drawLine(mx, top - 1.5f * dp, mx, bot + 1.5f * dp, p)
            }
            else -> { // "zoomFade"
                drawCard(mx - pw * 0.9f, top, mx + pw * 0.9f, bot, pageFill, pageBorder, 120)
                drawCard(mx - pw * 0.48f, top + 3.5f * dp, mx + pw * 0.48f, bot - 3.5f * dp, pageTint, accent)
            }
        }
    }

fun SettingsActivity.homeTransitionRow(): View {
    val c = choiceOf("scrollEffect")!!
    val cur = looks[c]
    return thumbRow(getString(c.title), valueName(c), transitionGraphic(cur, 44f, 34f)) {
        var dlg: AlertDialog? = null
        val items =
            c.values.mapIndexed { i, key ->
                VisualRadioItem(
                    title = choiceName(c, i),
                    drawable = transitionGraphic(key, 44f, 28f),
                )
            }
        val list =
            visualRadioList(items, c.values.indexOf(cur).coerceAtLeast(0)) { i ->
                applyChoice(c, c.values[i])
                dlg?.dismiss()
                changed()
            }
        dlg = compositeSheet(R.string.set_scrollEffect, list, staged = false)
    }
}

// ---- 8. Home: Wallpaper scrolling ----

fun SettingsActivity.homeWallpaperScrollRow(): View {
    val c = choiceOf("wallpaperScroll")!!
    val options = c.values.indices.map { choiceName(c, it) }
    val chosen = c.values.indexOf(looks[c]).coerceAtLeast(0)
    return segmentedRow(
        getString(c.title),
        options,
        chosen,
        summary = getString(R.string.set_wallpaperScroll_info),
    ) { i ->
        applyChoice(c, c.values[i])
        changed()
    }
}

// ---- 9. Home: Widget frame ----

fun SettingsActivity.homeWidgetFrameRow(): View {
    val radiusChoice = choiceOf("widgetRadius")!!
    val paddingChoice = choiceOf("widgetPadding")!!
    val overlapChoice = choiceOf("widgetOverlap")!!

    val curRadius = looks.int("widgetRadius")
    val curPadding = looks.int("widgetPadding")
    val curOverlap = looks.on("widgetOverlap")

    val summary = buildString {
        append(getString(R.string.widget_frame_summary, curRadius, curPadding))
        if (curOverlap) {
            append(" · ")
            append(getString(overlapChoice.title))
        }
    }

    val thumb =
        canvasDrawable(44f, 34f) { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val dash =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = dp
                    color = m3.outline
                    pathEffect = DashPathEffect(floatArrayOf(2.5f * dp, 2 * dp), 0f)
                }
            val cell = RectF(4 * dp, 4 * dp, w - 4 * dp, h - 4 * dp)
            c.drawRoundRect(cell, 3 * dp, 3 * dp, dash)

            val padFrac = (curPadding / 200f).coerceIn(0f, 1f)
            val inset = padFrac * 5 * dp
            val card = RectF(cell.left + inset, cell.top + inset, cell.right - inset, cell.bottom - inset)
            val rad = (curRadius / 32f) * minOf(card.width(), card.height()) * 0.45f
            p.style = Paint.Style.FILL
            p.color = m3.raised
            c.drawRoundRect(card, rad, rad, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.1f * dp
            p.color = m3.onSurfaceVariant
            c.drawRoundRect(card, rad, rad, p)

            if (curOverlap) {
                val ov = RectF(w - 17 * dp, h - 15 * dp, w - 3 * dp, h - 3 * dp)
                p.style = Paint.Style.FILL
                p.color = withAlpha(m3.signal, 0x38)
                c.drawRoundRect(ov, 3 * dp, 3 * dp, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.1f * dp
                p.color = m3.signal
                c.drawRoundRect(ov, 3 * dp, 3 * dp, p)
            }
        }

    return thumbRow(getString(R.string.sheet_widget_frame), summary, thumb) {
        var radius = curRadius
        var padding = curPadding
        var overlap = curOverlap

        val preview =
            object : View(this) {
                private val p = Paint(Paint.ANTI_ALIAS_FLAG)
                private val cellDash =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.2f * dp
                        pathEffect = DashPathEffect(floatArrayOf(4 * dp, 3 * dp), 0f)
                    }
                private val overlapDash =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.4f * dp
                        pathEffect = DashPathEffect(floatArrayOf(4 * dp, 3 * dp), 0f)
                    }
                private val clockPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 24f * resources.spPx
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                private val subPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 11.5f * resources.spPx
                    }
                private val rect = RectF()
                private val cell = RectF()

                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(
                        MeasureSpec.getSize(widthMeasureSpec),
                        scaledPreviewHeight(fraction = 0.16f, minDp = 76f, maxDp = 128f),
                    )
                }

                override fun onDraw(canvas: Canvas) {
                    val w = width.toFloat()
                    val h = height.toFloat()
                    val cw = minOf(w - 32 * dp, 210 * dp)
                    val ch = (h - 24 * dp).coerceAtLeast(52 * dp)
                    val cl = (w - cw) / 2f
                    val ct = (h - ch) / 2f
                    cell.set(cl, ct, cl + cw, ct + ch)

                    cellDash.color = m3.outline
                    canvas.drawRoundRect(cell, 8 * dp, 8 * dp, cellDash)

                    val inset = (padding / 200f) * 20 * dp
                    rect.set(cell.left + inset, cell.top + inset, cell.right - inset, cell.bottom - inset)
                    val corner = minOf(radius * dp, minOf(rect.width(), rect.height()) / 2f)

                    p.style = Paint.Style.FILL
                    p.color = m3.raised
                    canvas.drawRoundRect(rect, corner, corner, p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 1.2f * dp
                    p.color = m3.outlineVariant
                    canvas.drawRoundRect(rect, corner, corner, p)

                    // Sample clock content inside widget frame
                    canvas.save()
                    canvas.clipRect(rect)
                    clockPaint.color = m3.onSurface
                    val cx = rect.left + 16 * dp
                    val cy = rect.centerY() - 2 * dp
                    canvas.drawText("11:08", cx, cy, clockPaint)
                    subPaint.color = m3.onSurfaceVariant
                    canvas.drawText(getString(R.string.sample_clock_date), cx, cy + 16 * dp, subPaint)
                    canvas.restore()

                    if (overlap) {
                        val ow = 72 * dp
                        val oh = 44 * dp
                        val ol = cell.right - ow + 10 * dp
                        val ot = cell.bottom - oh + 8 * dp
                        rect.set(ol, ot, ol + ow, ot + oh)
                        p.style = Paint.Style.FILL
                        p.color = withAlpha(m3.signal, 0x26)
                        canvas.drawRoundRect(rect, 10 * dp, 10 * dp, p)
                        overlapDash.color = m3.signal
                        canvas.drawRoundRect(rect, 10 * dp, 10 * dp, overlapDash)
                    }
                }
            }

        val controls =
            sheetPanel(
                listOf(
                    sheetSlider(
                        getString(radiusChoice.title),
                        "$radius dp",
                        radiusChoice.values.size - 1,
                        radiusChoice.values.indexOf(radius.toString()).coerceAtLeast(0),
                    ) { i, valView ->
                        radius = radiusChoice.values[i].toInt()
                        valView.text = choiceName(radiusChoice, i)
                        preview.invalidate()
                    },
                    sheetSlider(
                        getString(paddingChoice.title),
                        "$padding%",
                        paddingChoice.values.size - 1,
                        paddingChoice.values.indexOf(padding.toString()).coerceAtLeast(0),
                    ) { i, valView ->
                        padding = paddingChoice.values[i].toInt()
                        valView.text = choiceName(paddingChoice, i)
                        preview.invalidate()
                    },
                    sheetToggle(
                        getString(overlapChoice.title),
                        checked = overlap,
                    ) { checked ->
                        overlap = checked
                        preview.invalidate()
                    },
                ),
            )

        compositeSheet(
            R.string.sheet_widget_frame,
            sheetBody(sheetPreviewStage(preview, wallpaper = false), controls),
            staged = true,
        ) {
            applyChoice(radiusChoice, radius.toString())
            applyChoice(paddingChoice, padding.toString())
            applyChoice(overlapChoice, if (overlap) "on" else "off")
            changed()
        }
    }
}

// ---- 10. Home: Status bar ----

fun SettingsActivity.homeStatusBarRow(): View {
    val barChoice = choiceOf("statusBar")!!
    val darkChoice = choiceOf("darkStatusIcons")!!
    val clockChoice = choiceOf("hideClock")!!

    val canHideClock = android.os.Build.VERSION.SDK_INT < 37
    val curShown = looks[barChoice] != "hide"
    val curSolid = looks[barChoice] == "solid"
    val curShadow = looks[barChoice] == "shadow"
    val curIcons = looks[darkChoice]
    val curClock = looks[clockChoice]
    val curDark = curIcons == "on"
    val curHideClock = canHideClock && curClock != "off"
    // The solid bars' colour, as home paints them.
    val barColor = m3.surface

    val summary =
        if (!curShown) {
            getString(R.string.statusBar_hide)
        } else {
            buildString {
                append(
                    getString(
                        when (curIcons) {
                            "on" ->
                                if (curSolid) R.string.status_bar_solid_dark
                                else if (curShadow) R.string.status_bar_shadow_dark else R.string.status_bar_shown_dark
                            "off" ->
                                if (curSolid) R.string.status_bar_solid_light
                                else if (curShadow) R.string.status_bar_shadow_light
                                else R.string.status_bar_shown_light
                            else ->
                                if (curSolid) R.string.status_bar_solid_auto
                                else if (curShadow) R.string.status_bar_shadow_auto else R.string.status_bar_shown_auto
                        },
                    ),
                )
                if (curHideClock && granted(android.Manifest.permission.WRITE_SECURE_SETTINGS)) {
                    append(" · ")
                    append(
                        getString(
                            if (curClock == "page") R.string.status_bar_no_clock_page else R.string.status_bar_no_clock,
                        ),
                    )
                }
            }
        }

    val thumb =
        canvasDrawable(44f, 34f) { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (curDark) {
                p.color = 0xFFDCE2E8.toInt()
                c.drawRoundRect(0f, 0f, w, h, 7 * dp, 7 * dp, p)
            } else {
                drawDuskBg(c, w, h, 7 * dp, p)
            }
            if (curShown && curSolid) {
                p.color = barColor
                c.drawRoundRect(0f, 0f, w, 14 * dp, 7 * dp, 7 * dp, p)
                c.drawRect(0f, 7 * dp, w, 14 * dp, p)
            }
            if (curShown && curShadow) {
                p.shader = LinearGradient(0f, 0f, 0f, 16 * dp, 0x66000000, 0, Shader.TileMode.CLAMP)
                c.drawRoundRect(0f, 0f, w, 16 * dp, 7 * dp, 7 * dp, p)
                p.shader = null
            }
            // Camera punch-hole
            p.style = Paint.Style.FILL
            p.color = 0xFF121417.toInt()
            c.drawCircle(w / 2f, 8 * dp, 2 * dp, p)
            if (curShown) {
                val dark = curDark || curIcons == "auto" && curSolid && onColor(barColor) == Color.BLACK
                val ink = if (dark) 0xFF1F2329.toInt() else 0xFFF2F4F7.toInt()
                p.color = ink
                if (!curHideClock) {
                    c.drawRoundRect(5 * dp, 6.8f * dp, 14 * dp, 9.2f * dp, dp, dp, p)
                }
                c.drawCircle(w - 11.5f * dp, 8 * dp, 1.4f * dp, p)
                c.drawRoundRect(w - 8.5f * dp, 6.8f * dp, w - 4.5f * dp, 9.2f * dp, 0.8f * dp, 0.8f * dp, p)
            }
            // Subtle home clock below
            p.color = withAlpha(if (curDark) 0xFF1F2329.toInt() else Color.WHITE, 0x88)
            c.drawRoundRect(12 * dp, 18 * dp, w - 12 * dp, 24 * dp, 2 * dp, 2 * dp, p)
        }

    return thumbRow(getString(R.string.sec_status), summary, thumb) {
        var shown = curShown
        var solid = curSolid
        var shadow = curShadow
        var icons = curIcons
        var clock = curClock
        var lightWall = curDark

        // "Auto" reads what's behind the icons: the solid bar, or the preview's wallpaper.
        fun darkIcons() =
            when (icons) {
                "on" -> true
                "off" -> false
                else -> if (solid) onColor(barColor) == Color.BLACK else !shadow && lightWall
            }

        val caption =
            text("", 12.5f, m3.onSurfaceVariant).apply {
                gravity = Gravity.CENTER
                setPadding(0, (8 * dp).roundToInt(), 0, 0)
            }

        fun updateCaption() {
            val wallLabel = getString(if (lightWall) R.string.status_bar_wall_light else R.string.status_bar_wall_dark)
            caption.text = getString(R.string.status_bar_tap_preview, wallLabel)
            caption.setTextColor(if (lightWall) 0xFF2B313B.toInt() else withAlpha(Color.WHITE, 0xCC))
        }
        updateCaption()

        val stageCanvas =
            object : View(this) {
                private val p = Paint(Paint.ANTI_ALIAS_FLAG)
                private val smallText =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 11.5f * resources.spPx
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                private val bigClock =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 30f * resources.spPx
                        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                        textAlign = Paint.Align.CENTER
                    }
                private val rect = RectF()

                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (96 * dp).roundToInt())
                }

                override fun onDraw(canvas: Canvas) {
                    val w = width.toFloat()
                    val h = height.toFloat()
                    val bezelL = 14 * dp
                    val bezelR = w - 14 * dp
                    val bezelT = 2 * dp
                    val bezelB = h - 2 * dp

                    // Phone screen top slice
                    p.style = Paint.Style.FILL
                    p.shader =
                        if (lightWall) {
                            LinearGradient(
                                0f,
                                bezelT,
                                0f,
                                bezelB,
                                0xFFE6ECF2.toInt(),
                                0xFFD0DBE6.toInt(),
                                Shader.TileMode.CLAMP,
                            )
                        } else {
                            LinearGradient(0f, bezelT, 0f, bezelB, DUSK_TOP, DUSK_BOTTOM, Shader.TileMode.CLAMP)
                        }
                    rect.set(bezelL, bezelT, bezelR, bezelB)
                    canvas.drawRoundRect(rect, 18 * dp, 18 * dp, p)
                    p.shader = null

                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 1.5f * dp
                    p.color = withAlpha(if (lightWall) 0xFF1F2329.toInt() else Color.WHITE, 0x33)
                    canvas.drawRoundRect(rect, 18 * dp, 18 * dp, p)
                    p.style = Paint.Style.FILL

                    // Camera punch-hole
                    val barY = bezelT + 15 * dp
                    p.color = 0xFF101216.toInt()
                    canvas.drawCircle(w / 2f, barY, 4.2f * dp, p)

                    // Status bar icons
                    if (shown) {
                        if (shadow) {
                            p.shader =
                                LinearGradient(0f, bezelT, 0f, barY + 30 * dp, 0x66000000, 0, Shader.TileMode.CLAMP)
                            canvas.save()
                            canvas.clipRect(bezelL, bezelT, bezelR, barY + 30 * dp)
                            canvas.drawRoundRect(rect, 18 * dp, 18 * dp, p)
                            canvas.restore()
                            p.shader = null
                            p.color = 0xFF101216.toInt()
                            canvas.drawCircle(w / 2f, barY, 4.2f * dp, p)
                        }
                        if (solid) {
                            p.color = barColor
                            canvas.save()
                            canvas.clipRect(bezelL, bezelT, bezelR, barY + 10 * dp)
                            canvas.drawRoundRect(rect, 18 * dp, 18 * dp, p)
                            canvas.restore()
                            p.color = 0xFF101216.toInt()
                            canvas.drawCircle(w / 2f, barY, 4.2f * dp, p)
                        }
                        val iconInk = if (darkIcons()) 0xFF1C2026.toInt() else 0xFFF4F6F9.toInt()
                        if (!canHideClock || clock == "off") {
                            smallText.color = iconInk
                            canvas.drawText(
                                "11:08",
                                bezelL + 16 * dp,
                                barY - (smallText.ascent() + smallText.descent()) / 2f,
                                smallText,
                            )
                        }
                        // Signal bars
                        p.color = iconInk
                        val sigX = bezelR - 44 * dp
                        for (i in 0 until 4) {
                            val bh = (3f + i * 2f) * dp
                            canvas.drawRoundRect(
                                sigX + i * 3.2f * dp,
                                barY + 4.5f * dp - bh,
                                sigX + i * 3.2f * dp + 2 * dp,
                                barY + 4.5f * dp,
                                dp,
                                dp,
                                p,
                            )
                        }
                        // Battery icon
                        val batL = bezelR - 26 * dp
                        val batT = barY - 4 * dp
                        val batR = bezelR - 14 * dp
                        val batB = barY + 4 * dp
                        p.style = Paint.Style.STROKE
                        p.strokeWidth = 1.2f * dp
                        canvas.drawRoundRect(batL, batT, batR, batB, 2 * dp, 2 * dp, p)
                        p.style = Paint.Style.FILL
                        canvas.drawRoundRect(batL + 2 * dp, batT + 2 * dp, batR - 3 * dp, batB - 2 * dp, dp, dp, p)
                        canvas.drawRect(batR, barY - 2 * dp, batR + 1.8f * dp, barY + 2 * dp, p)
                    }

                    // Home clock below so duplicate-clock contrast is obvious
                    bigClock.color = if (lightWall) 0xFF1F252D.toInt() else 0xFFF4F6F9.toInt()
                    canvas.drawText("11:08", w / 2f, bezelB - 22 * dp, bigClock)
                }
            }

        val previewBox =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(stageCanvas, LinearLayout.LayoutParams(-1, -2))
                addView(caption, LinearLayout.LayoutParams(-1, -2))
            }

        val stageHolder = FrameLayout(this)

        fun rebuildStage() {
            stageHolder.removeAllViews()
            val bg =
                GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        if (lightWall) intArrayOf(0xFFE9EEF3.toInt(), 0xFFD4DEE8.toInt())
                        else intArrayOf(DUSK_TOP, DUSK_BOTTOM),
                    )
                    .apply { cornerRadius = 18 * dp }
            val pad = (12 * dp).roundToInt()
            val wrap =
                FrameLayout(this).apply {
                    background = pressable(bg, 18 * dp, if (lightWall) Color.BLACK else Color.WHITE)
                    setPadding(pad, pad, pad, pad)
                    (previewBox.parent as? FrameLayout)?.removeView(previewBox)
                    addView(previewBox, FrameLayout.LayoutParams(-1, -2))
                    setOnClickListener {
                        tick()
                        lightWall = !lightWall
                        updateCaption()
                        stageCanvas.invalidate()
                        rebuildStage()
                    }
                }
            stageHolder.addView(wrap, FrameLayout.LayoutParams(-1, -2))
        }
        rebuildStage()

        val controlsHolder = FrameLayout(this)

        lateinit var rebuildControls: () -> Unit
        rebuildControls = {
            controlsHolder.removeAllViews()
            controlsHolder.addView(
                sheetPanel(
                    listOfNotNull(
                        sheetToggle(
                            getString(R.string.status_bar_show_toggle),
                            checked = shown,
                        ) { checked ->
                            shown = checked
                            stageCanvas.invalidate()
                            rebuildControls()
                        },
                        sheetToggle(
                            getString(R.string.status_bar_shadow_toggle),
                            summary =
                                getString(
                                    if (!shown) R.string.status_bar_hidden_unused else R.string.status_bar_shadow_info,
                                ),
                            checked = shadow,
                            enabled = shown,
                        ) { checked ->
                            // Shadow and Solid are one setting's values: turning one on turns the other off.
                            shadow = checked
                            if (checked) solid = false
                            stageCanvas.invalidate()
                            rebuildControls()
                        },
                        sheetToggle(
                            getString(R.string.status_bar_solid_toggle),
                            summary =
                                getString(
                                    if (!shown) R.string.status_bar_hidden_unused else R.string.status_bar_solid_info,
                                ),
                            checked = solid,
                            enabled = shown,
                        ) { checked ->
                            solid = checked
                            if (checked) shadow = false
                            stageCanvas.invalidate()
                            rebuildControls()
                        },
                        segmentedRow(
                            getString(darkChoice.title),
                            darkChoice.values.indices.map { choiceName(darkChoice, it) },
                            darkChoice.values.indexOf(icons).coerceAtLeast(0),
                            enabled = shown,
                            summary =
                                when {
                                    !shown -> getString(R.string.status_bar_hidden_unused)
                                    icons == "auto" -> getString(R.string.status_bar_icons_auto_info)
                                    else -> null
                                },
                        ) { i ->
                            icons = darkChoice.values[i]
                            stageCanvas.invalidate()
                            rebuildControls()
                        },
                        if (canHideClock)
                            wrappingChipsRow(
                                getString(clockChoice.title),
                                clockChoice.values.indices.map { choiceName(clockChoice, it) },
                                clockChoice.values.indexOf(clock).coerceAtLeast(0),
                                enabled = shown,
                                footer =
                                    text(
                                        getString(
                                            if (!shown) R.string.status_bar_hidden_unused
                                            else R.string.set_hideClock_info,
                                        ),
                                        13f,
                                        m3.onSurfaceVariant,
                                    ),
                            ) { i ->
                                clock = clockChoice.values[i]
                                stageCanvas.invalidate()
                                rebuildControls()
                            }
                        else null,
                    ),
                ),
                FrameLayout.LayoutParams(-1, -2),
            )
        }
        rebuildControls()

        compositeSheet(
            R.string.sec_status,
            sheetBody(stageHolder, controlsHolder),
            staged = true,
        ) {
            applyChoice(barChoice, if (!shown) "hide" else if (solid) "solid" else if (shadow) "shadow" else "show")
            applyChoice(darkChoice, icons)
            if (canHideClock) applyChoice(clockChoice, clock)
            changed()
        }
    }
}

// ---- Dock: after opening an app (Nova's Automatically close and Remember position) ----

fun SettingsActivity.dockAfterLaunchRow(): View {
    val c = choiceOf("dockAfterLaunch")!!
    val v = looks[c]
    // One dock page has no first page to go back to.
    val onePage = looks.dockPages < 2
    val info =
        when {
            !looks.dockOn -> R.string.dock_off_unused
            v == "close" && !togglesDock { looks.str(it) } -> R.string.dockAfterLaunch_needs_toggle
            v == "first" && onePage -> R.string.dockAfterLaunch_first_one_page
            v == "first" -> R.string.dockAfterLaunch_first_info
            v == "close" -> R.string.dockAfterLaunch_close_info
            else -> R.string.dockAfterLaunch_stay_info
        }
    // Says why First page is greyed, unless the line above already does.
    val why =
        getString(info) +
            if (onePage && looks.dockOn && v != "first") "\n" + getString(R.string.dockAfterLaunch_first_one_page)
            else ""
    return wrappingChipsRow(
        getString(c.title),
        c.values.indices.map { choiceName(c, it) },
        c.values.indexOf(v).coerceAtLeast(0),
        enabled = looks.dockOn,
        footer = text(why, 13f, m3.onSurfaceVariant),
        disabled = if (onePage) setOf(c.values.indexOf("first")) else emptySet(),
    ) { i ->
        applyChoice(c, c.values[i])
        changed()
    }
}

// ---- 11. Home: Orientation ----

fun SettingsActivity.homeOrientationRow(): View {
    val c = choiceOf("orientation")!!
    val options = c.values.indices.map { choiceName(c, it) }
    val chosen = c.values.indexOf(looks[c]).coerceAtLeast(0)
    // Auto is SCREEN_ORIENTATION_UNSPECIFIED, which already obeys Android's rotation lock; this only says so.
    val info = if (c.values[chosen] == "auto") getString(R.string.orientation_auto_info) else null
    return segmentedRow(getString(c.title), options, chosen, summary = info) { i ->
        applyChoice(c, c.values[i])
        changed()
    }
}

// ---- Shared dock background drawing helper ----

fun SettingsActivity.homeScreenRow(): View {
    val inner = store.screen == Screen.INNER
    val name = getString(if (inner) R.string.screen_inner else R.string.screen_cover)
    val other = getString(if (inner) R.string.screen_cover else R.string.screen_inner)
    return listItem(
        symbol("dock", m3.onPrimaryContainer),
        getString(R.string.screen_editing, name),
        getString(R.string.screen_copy_from, other),
        tonalIcon = true,
    ) {
        dialog()
            .setTitle(getString(R.string.screen_copy_from, other))
            .setMessage(R.string.screen_copy_confirm)
            .setPositiveButton(R.string.screen_copy) { _, _ ->
                val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
                if (h == null) {
                    finish()
                    return@setPositiveButton
                }
                if (store.copyFromOther(h.sub, h::fit)) restartHome()
                else Toast.makeText(this, R.string.screen_copy_none, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
