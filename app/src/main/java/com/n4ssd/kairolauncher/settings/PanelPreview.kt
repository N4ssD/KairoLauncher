package com.n4ssd.kairolauncher.settings

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.model.dockBg
import com.n4ssd.kairolauncher.model.dockPaddingOf
import com.n4ssd.kairolauncher.model.drawerStyle

private val SAMPLES = intArrayOf(0xFFE0704A.toInt(), 0xFF3F9E8D.toInt(), 0xFF5A77B5.toInt(), 0xFFC99A3A.toInt(), 0xFF8A62A8.toInt())

/** A small picture of the part a panel changes, drawn from the settings as they are; [tab] is the panel's tab. */
internal class PanelPreview(
    private val settings: SettingsActivity,
    private val target: String,
    private val tab: () -> Int,
) : View(settings) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val box = RectF()
    private val dp = resources.displayMetrics.density
    private val looks
        get() = settings.looks

    override fun onDraw(canvas: Canvas) {
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        clip.rewind()
        clip.addRoundRect(box, 20 * dp, 20 * dp, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        // A tall picture is the same drawing, larger.
        val scale = minOf(height / (150 * dp), width / (260 * dp)).coerceAtLeast(1f)
        canvas.scale(scale, scale)
        val w = width / scale
        val h = height / scale
        box.set(0f, 0f, w, h)
        paint.shader = LinearGradient(0f, 0f, w, h, 0xFF33404E.toInt(), 0xFF1E232B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(box, paint)
        paint.shader = null
        when (target) {
            PANEL_SEARCH -> search(canvas, w, h)
            PANEL_DOCK -> dock(canvas, w, h)
            PANEL_ICONS ->
                grid(canvas, 0f, 0f, w, h, looks.cols, 3, iconSide(looks.str("iconSize")), looks.on("labels"), looks.color("labelColor"))
            PANEL_DRAWER -> drawer(canvas, w, h)
            PANEL_FOLDER -> folder(canvas, w, h)
        }
        canvas.restore()
    }

    private fun fill(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        box.set(l, t, r, b)
        canvas.drawRoundRect(box, radius, radius, paint)
    }

    private fun alpha(color: Int, percent: Int) = (color and 0xFFFFFF) or ((percent.coerceIn(0, 100) * 255 / 100) shl 24)

    /** An icon's side in the picture, from the size setting in dp ("home" follows the home screen's). */
    private fun iconSide(value: String): Float =
        (value.toIntOrNull() ?: looks.str("iconSize").toIntOrNull() ?: 64) * dp * 0.42f

    private fun sample(canvas: Canvas, cx: Float, cy: Float, side: Float, i: Int) =
        fill(canvas, cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2, side * 0.28f, SAMPLES[i % SAMPLES.size])

    private fun grid(
        canvas: Canvas,
        left: Float,
        top: Float,
        w: Float,
        h: Float,
        cols: Int,
        rows: Int,
        wanted: Float,
        names: Boolean,
        ink: Int,
    ) {
        val cw = w / cols
        val ch = h / rows
        val side = minOf(wanted, cw * 0.8f, ch * 0.66f)
        for (r in 0 until rows) for (c in 0 until cols) {
            val cx = left + (c + 0.5f) * cw
            val cy = top + r * ch + ch * if (names) 0.42f else 0.5f
            sample(canvas, cx, cy, side, c + r * 2)
            if (names) fill(canvas, cx - side / 2, cy + side / 2 + 3 * dp, cx + side / 2, cy + side / 2 + 6 * dp, 2 * dp, ink)
        }
    }

    private fun dock(canvas: Canvas, w: Float, h: Float) {
        grid(canvas, 0f, 0f, w, h * 0.55f, 5, 1, 24 * dp, false, 0)
        val (padX, padY) = dockPaddingOf(looks.str("dockPadding"))
        val top = h * 0.58f - padY * dp * 0.2f
        val bottom = h - 8 * dp - padY * dp * 0.2f
        val side = 10 * dp + padX * dp * 0.3f
        val kind = looks.dockBg().key
        if (kind != "none") {
            val color = if (looks.str("dockColor") == "system") settings.m3.surfaceHighest else looks.color("dockColor")
            val radius =
                when (kind) {
                    "rect" -> 0f
                    "card" -> 10 * dp
                    "rounded" -> 18 * dp
                    else -> (bottom - top) / 2
                }
            if (looks.on("dockShadow")) fill(canvas, side, top + 4 * dp, w - side, bottom + 4 * dp, radius, 0x55000000)
            fill(canvas, side, top, w - side, bottom, radius, alpha(color, if (kind == "glass") looks.int("dockAlpha") / 2 else looks.int("dockAlpha")))
        }
        grid(canvas, side, top, w - 2 * side, bottom - top, looks.dockCols, 1, iconSide(looks.str("dockIconSize")), looks.str("dockLabels") != "off", -1)
    }

    private fun search(canvas: Canvas, w: Float, h: Float) {
        val place = looks.str("searchBar")
        val bar = 30 * dp
        val gap = 6 * dp
        val dockH = 36 * dp
        var dockTop = h - dockH - gap
        if (place == "dockBelow") dockTop -= bar + gap
        val barTop =
            when (place) {
                "top" -> gap
                "bottom" -> dockTop - bar - 2 * gap - 8 * dp
                "dockAbove" -> dockTop - bar - gap
                else -> h - bar - gap
            }
        val first = if (place == "top") bar + 2 * gap else 0f
        val last = if (place == "bottom" || place == "dockAbove") barTop else dockTop
        grid(canvas, 0f, first, w, maxOf(0f, last - first), 4, if (last - first > 80 * dp) 2 else 1, 22 * dp, false, 0)
        fill(canvas, 12 * dp, dockTop, w - 12 * dp, dockTop + dockH, dockH / 2, 0x1FFFFFFF)
        grid(canvas, 12 * dp, dockTop, w - 24 * dp, dockH, 5, 1, 22 * dp, false, 0)
        if (place == "off") return
        val radius =
            when (looks.str("searchStyle")) {
                "rect" -> 0f
                "rounded" -> 8 * dp
                else -> bar / 2
            }
        val left = 12 * dp
        val right = w - 12 * dp
        val color = if (looks.str("searchColor") == "system") settings.m3.surface else looks.color("searchColor")
        if (looks.on("searchBeam")) fill(canvas, left - 2 * dp, barTop - 2 * dp, right + 2 * dp, barTop + bar + 2 * dp, radius + 2 * dp, 0xFF8B7BFF.toInt())
        fill(canvas, left, barTop, right, barTop + bar, radius, color)
        val value = looks.str("searchIcons")
        val middle = barTop + bar / 2
        fun sign(name: String, x: Float) {
            val icon = com.n4ssd.kairolauncher.icons.Symbol(name, settings.m3.primary, (18 * dp).toInt())
            icon.setBounds(x.toInt(), (middle - 9 * dp).toInt(), (x + 18 * dp).toInt(), (middle + 9 * dp).toInt())
            icon.draw(canvas)
        }
        when (value.substringBefore(":")) {
            "search" -> sign("search", left + 10 * dp)
            "kairo" -> sign("letter_k", left + 10 * dp)
        }
        value.substringAfter(":", "").split(",").filter { it.isNotEmpty() }.reversed().forEachIndexed { i, button ->
            val name = if (button == "voice") "mic" else if (button == "assistant") "sparkle" else "apps"
            sign(name, right - (28 + 26 * i) * dp)
        }
    }

    private fun drawer(canvas: Canvas, w: Float, h: Float) {
        val style = looks.drawerStyle().key
        fill(canvas, 0f, 0f, w, h, 0f, alpha(settings.m3.surface, looks.int("drawerAlpha")))
        val names = looks.on("drawerLabels")
        val ink = settings.m3.onSurface
        if (style == "list") {
            val row = h / 4
            for (i in 0 until 4) {
                sample(canvas, 30 * dp, row * (i + 0.5f), minOf(row * 0.7f, 28 * dp), i)
                if (names) fill(canvas, 58 * dp, row * (i + 0.5f) - 3 * dp, w * (0.55f + 0.08f * (i % 3)), row * (i + 0.5f) + 3 * dp, 3 * dp, ink)
            }
        } else grid(canvas, 0f, 0f, w, h, looks.int("drawerCols"), 3, iconSide(looks.str("drawerIconSize")), names, ink)
    }

    /** The folder as home shows it and its window open: one over the other, or side by side on a low picture. */
    private fun folder(canvas: Canvas, w: Float, h: Float) {
        val stacked = h > w * 0.5f
        val cx = if (stacked) w / 2 else w * 0.2f
        val cy = if (stacked) h * 0.22f else h / 2
        val r = minOf(30 * dp, h * if (stacked) 0.16f else 0.3f)
        val back = looks.str("folderBg")
        val tint = if (looks.str("folderColor") == "system") settings.m3.surfaceHighest else looks.color("folderColor")
        if (back != "none") {
            val radius =
                when (back) {
                    "circle", "disc", "border" -> r
                    "square" -> r * 0.2f
                    else -> r * 0.6f
                }
            paint.style = if (back == "border") Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = 2 * dp
            paint.color = if (back == "border") -1 else tint
            box.set(cx - r, if (back == "platform") cy else cy - r, cx + r, cy + r)
            canvas.drawRoundRect(box, radius, radius, paint)
        }
        val small = r * 0.6f
        when (looks.str("folderPreview")) {
            "stack" -> for (i in 2 downTo 0) sample(canvas, cx + (i - 1) * r * 0.22f, cy - (i - 1) * r * 0.22f, r, i)
            "line" -> for (i in 0 until 3) sample(canvas, cx + (i - 1) * small * 0.9f, cy, small * 0.8f, i)
            "fan" -> for (i in 0 until 3) sample(canvas, cx + (i - 1) * small, cy + if (i == 1) -r * 0.25f else r * 0.15f, small, i)
            "radial" ->
                for (i in 0 until 4) sample(canvas, cx + (if (i % 2 == 0) 0f else (2 - i) * r * 0.55f), cy + (if (i % 2 == 0) (i - 1) * r * 0.55f else 0f), small * 0.8f, i)
            "grid3" -> grid(canvas, cx - r * 0.8f, cy - r * 0.8f, r * 1.6f, r * 1.6f, 3, 3, r, false, 0)
            else -> grid(canvas, cx - r * 0.8f, cy - r * 0.8f, r * 1.6f, r * 1.6f, 2, 2, r, false, 0)
        }
        val cols = looks.str("folderCols").toIntOrNull() ?: 4
        val rows = (looks.str("folderRows").toIntOrNull() ?: 2).coerceAtMost(3)
        val left = if (stacked) 16 * dp else w * 0.4f
        val right = w - if (stacked) 16 * dp else 12 * dp
        val top = if (stacked) h * 0.44f else 14 * dp
        val bottom = h - if (stacked) 10 * dp else 14 * dp
        val radius = (looks.str("folderRadius").toIntOrNull() ?: 28) * dp * 0.7f
        fill(canvas, left, top, right, bottom, radius, alpha(tint, looks.int("folderAlpha")))
        val ink = if (looks.str("folderLabelColor") == "system") settings.m3.onSurface else looks.color("folderLabelColor")
        grid(canvas, left + 8 * dp, top + 6 * dp, right - left - 16 * dp, bottom - top - 12 * dp, cols, rows, iconSide(looks.str("folderIconSize")), looks.str("folderNames") != "off" && tab() >= 2, ink)
    }
}
