package com.n4ssd.kairolauncher.settings

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.NOW_TITLE
import com.n4ssd.kairolauncher.home.nowTitle
import com.n4ssd.kairolauncher.model.badgeMode
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.dockBg
import com.n4ssd.kairolauncher.model.dockPaddingOf
import com.n4ssd.kairolauncher.model.drawerStyle
import com.n4ssd.kairolauncher.model.paddingOf
import com.n4ssd.kairolauncher.ui.Breath
import com.n4ssd.kairolauncher.ui.CARD_RADIUS
import com.n4ssd.kairolauncher.ui.DARK_GLASS
import com.n4ssd.kairolauncher.ui.DAY_GLASS
import com.n4ssd.kairolauncher.ui.GlassEmblem
import com.n4ssd.kairolauncher.ui.LogoView
import com.n4ssd.kairolauncher.ui.MarkBackdrop
import com.n4ssd.kairolauncher.ui.markDay
import com.n4ssd.kairolauncher.ui.markEmblem
import com.n4ssd.kairolauncher.ui.markGround
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.ui.soundVolume
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** A row's height in a picture that shows them all, in dp of the picture. */
private const val ROW = 34f

private val SAMPLES = intArrayOf(0xFFE0704A.toInt(), 0xFF3F9E8D.toInt(), 0xFF5A77B5.toInt(), 0xFFC99A3A.toInt(), 0xFF8A62A8.toInt())

/** A small picture of the part a panel changes, drawn from the settings as they are; [tab] is the panel's tab. */
internal class PanelPreview(
    private val settings: SettingsActivity,
    private val target: String,
    private val tab: () -> Int,
) : FrameLayout(settings) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val box = RectF()
    private val mark by lazy { settings.markEmblem(framed = false) }
    private val breath = Breath()

    /** The big mark and its ground as last set, so that breathing doesn't make them again at each frame. */
    private var shown: Triple<String, GlassEmblem, MarkBackdrop>? = null

    /** The mark and ground before those, while they give way to them, and since when. */
    private var gone: Triple<String, GlassEmblem, MarkBackdrop>? = null
    private var since = 0L
    private val dp = resources.displayMetrics.density
    private val looks
        get() = settings.looks
    private val prefs = settings.getSharedPreferences("panel", android.content.Context.MODE_PRIVATE)

    /** The picture of rows is down to two of them; remembered. */
    var reduced = prefs.getBoolean(target, false)
        set(value) {
            field = value
            prefs.edit().putBoolean(target, value).apply()
        }

    /** While the picture grows or shrinks, the rows stay their size and are uncovered, or covered. */
    var sliding = false

    /** The rows of the grid this picture is of; 0 when it isn't one of rows. */
    val allRows
        get() =
            when {
                target == PANEL_ICONS -> looks.rows
                target == PANEL_DRAWER && looks.drawerStyle().key != "list" -> looks.int("drawerRows")
                target == PANEL_FOLDER -> looks.str("folderRows").toIntOrNull() ?: 2
                else -> 0
            }

    private val drawn
        get() = if (reduced && !sliding) minOf(2, allRows) else allRows

    private fun widthScale(width: Int) = (width / (260 * dp)).coerceIn(1f, 1.2f)

    /** The height at which every row shown has its own room, in a picture [width] wide. */
    fun natural(width: Int, rows: Int = if (reduced) minOf(2, allRows) else allRows): Int {
        val around =
            when (target) {
                PANEL_FOLDER -> 122
                PANEL_DRAWER -> 44
                else -> 24
            }
        return ((around + rows * ROW) * dp * widthScale(width)).toInt()
    }

    /** The height of the grid: its rows' own while it slides, else what there is. */
    private fun room(there: Float, rows: Int) = if (sliding) rows * ROW * dp else there

    override fun onDraw(canvas: Canvas) {
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        clip.rewind()
        clip.addRoundRect(box, 20 * dp, 20 * dp, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        // A picture given more room is the same drawing, larger.
        val scale = if (allRows > 0) widthScale(width) else minOf(height / (150 * dp), width / (260 * dp)).coerceAtLeast(1f)
        canvas.scale(scale, scale)
        val w = width / scale
        val h = height / scale
        box.set(0f, 0f, w, h)
        // A shader is as clear as the paint's colour: the last thing drawn mustn't leave the ground see-through.
        paint.color = Color.BLACK
        paint.shader = LinearGradient(0f, 0f, w, h, 0xFF33404E.toInt(), 0xFF1E232B.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(box, paint)
        paint.shader = null
        when (target) {
            PANEL_SEARCH -> search(canvas, w, h)
            PANEL_DOCK -> dock(canvas, w, h)
            PANEL_ICONS -> icons(canvas, w, h)
            PANEL_DRAWER -> drawer(canvas, w, h)
            PANEL_FOLDER -> folder(canvas, w, h)
            PANEL_NOW -> now(canvas, w, h)
            PANEL_THEME -> theme(canvas, w, h)
            PANEL_APPICONS -> shapes(canvas, w, h)
            PANEL_ANIM -> motion(canvas, w, h)
            PANEL_MENU -> menu(canvas, w, h)
            PANEL_BADGES -> badges(canvas, w, h)
            PANEL_HOME_PAGES -> pages(canvas, w, h)
            PANEL_WIDGETS -> widgets(canvas, w, h)
            PANEL_BEHAVIOR -> behavior(canvas, w, h)
            PANEL_FIND -> find(canvas, w, h)
            PANEL_BAR -> bar(canvas, w, h)
            PANEL_STATUS -> status(canvas, w, h)
            PANEL_SOUND -> settings.markGround().apply { setBounds(0, 0, w.toInt() + 1, h.toInt() + 1) }.draw(canvas)
        }
        canvas.restore()
    }

    /** The sounds' picture is the logo itself: it breaks and is heard as at the top of the settings. */
    val logo =
        if (target != PANEL_SOUND) null
        else LogoView(settings, settings.markEmblem(framed = true), { settings.soundVolume("markSound") }).also { addView(it) }

    init {
        setWillNotDraw(false)
        if (target == PANEL_STATUS)
            setOnClickListener {
                tick()
                lightWall = !lightWall
                invalidate()
            }
        // The pieces of the logo stay in the picture.
        clipToOutline = logo != null
        outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, 20 * dp)
            }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // The picture folds as the window scrolls, and the logo with it.
        logo?.apply {
            val side = minOf((MeasureSpec.getSize(heightMeasureSpec) * 0.86f).toInt(), (150 * dp).toInt())
            layoutParams = LayoutParams(side, side, Gravity.CENTER)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /**
     * The top of the settings' first page in small, in the colours chosen: the mark where and as big as it is set, and
     * a switch in the theme's colour.
     */
    private fun theme(canvas: Canvas, w: Float, h: Float) {
        val screen = resources.displayMetrics.widthPixels.toFloat()
        val f = minOf(w / screen, h / (170 * dp))
        canvas.save()
        canvas.translate((w - screen * f) / 2f, 0f)
        canvas.scale(f, f)
        val side = 84 * dp
        val size = looks.int("markSize") / 100f
        val cx = screen - 143 * dp + side / 2 + looks.int("markX") * dp
        val cy = 31 * dp + side / 2 + looks.int("markY") * dp
        val set = listOf("markStyle", "markColor", "markPulse").joinToString { looks.str(it) }
        val (_, emblem, ground) =
            shown?.takeIf { it.first == set }
                ?: Triple(set, settings.markEmblem(framed = true), settings.markGround()).also {
                    gone = shown
                    since = SystemClock.uptimeMillis()
                    shown = it
                }
        val come = if (ValueAnimator.areAnimatorsEnabled()) (SystemClock.uptimeMillis() - since) / 280f else 1f
        if (come >= 1f) gone = null else postInvalidateOnAnimation()
        // Both of a kind, the one that comes over the one that goes.
        fun both(old: Drawable?, new: Drawable, l: Int, t: Int, r: Int, b: Int) {
            for (d in listOfNotNull(old, new)) {
                d.setBounds(l, t, r, b)
                val over = old != null && d === new
                if (over) canvas.saveLayerAlpha(2f * l - r, 2f * t - b, 2f * r - l, 2f * b - t, (come * 255).toInt())
                d.draw(canvas)
                if (over) canvas.restore()
            }
        }
        both(gone?.third, ground, 0, 0, screen.toInt(), (h / f).toInt())
        breath.drive(this, emblem)
        paint.style = Paint.Style.FILL
        paint.color = settings.m3.onSurface
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textSize = 22 * dp
        canvas.drawText(settings.getString(R.string.settings), 24 * dp, 40 * dp, paint)
        paint.color = settings.m3.onSurfaceVariant
        paint.textSize = 12 * dp
        canvas.drawText(settings.getString(R.string.version, settings.packageManager.getPackageInfo(settings.packageName, 0).versionName), 24 * dp, 70 * dp, paint)
        paint.color = settings.m3.onSurface
        paint.textSize = 34 * dp
        paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        canvas.drawText(settings.getString(R.string.app_name), 24 * dp, 108 * dp, paint)
        paint.typeface = null
        fill(canvas, 16 * dp, 132 * dp, screen - 16 * dp, 220 * dp, CARD_RADIUS * dp, if (settings.markDay) DAY_GLASS else DARK_GLASS)
        fill(canvas, 36 * dp, 150 * dp, 160 * dp, 158 * dp, 4 * dp, settings.m3.onSurfaceVariant)
        pill(canvas, screen - 84 * dp, 142 * dp, 48 * dp, true)
        canvas.translate(cx, cy)
        canvas.scale(size, size)
        val half = (side / 2).toInt()
        both(gone?.second, emblem, -half, -half, half, half)
        canvas.restore()
    }

    /** Takes over from [old], the same picture before the window was drawn again: what was changing goes on. */
    fun follow(old: PanelPreview) {
        shown = old.shown
        gone = old.gone
        since = old.since
        lightWall = old.lightWall
        old.bar.copyInto(bar)
        old.from.copyInto(from)
        aim = old.aim
        changed = old.changed
    }

    /** The status bar's picture is tried on a light or a dark wallpaper, by a tap. */
    private var lightWall = settings.looks.str("darkStatusIcons") == "on"

    /** How far the picture has gone towards: shown, shaded, painted, dark icons, clock, light wallpaper. */
    private val bar = FloatArray(6)
    private val from = FloatArray(6)
    private var aim: List<Boolean>? = null
    private var changed = 0L

    /** The top of a phone, its status bar as set: each change eases in. */
    private fun status(canvas: Canvas, w: Float, h: Float) {
        val set = looks.str("statusBar")
        val icons = looks.str("darkStatusIcons")
        val barColor = settings.m3.surface
        val dark =
            when (icons) {
                "on" -> true
                "off" -> false
                // "Auto" reads what's behind the icons: the painted bar, or the wallpaper.
                else -> if (set == "solid") onColor(barColor) == Color.BLACK else set != "shadow" && lightWall
            }
        val clock = android.os.Build.VERSION.SDK_INT >= 37 || looks.str("hideClock") == "off"
        val goal = listOf(set != "hide", set == "shadow", set == "solid", dark, clock, lightWall)
        // From where it is to where it goes, in the same short time however fast the phone draws.
        val now = SystemClock.uptimeMillis()
        if (goal != aim) {
            if (aim == null || !ValueAnimator.areAnimatorsEnabled()) {
                for (i in bar.indices) bar[i] = if (goal[i]) 1f else 0f
                changed = 0L
            } else {
                bar.copyInto(from)
                changed = now
            }
            aim = goal
        }
        val part = if (changed == 0L) 1f else ((now - changed) / 260f).coerceIn(0f, 1f)
        if (part < 1f) {
            val eased = part * part * (3 - 2 * part)
            for (i in bar.indices) bar[i] = from[i] + ((if (goal[i]) 1f else 0f) - from[i]) * eased
        } else for (i in bar.indices) bar[i] = if (goal[i]) 1f else 0f
        val (shown, shade, paintedBar, darkInk, clockIn) = bar
        val wall = bar[5]
        fun blend(from: Long, to: Long) = ArgbEvaluator().evaluate(wall, from.toInt(), to.toInt()) as Int

        val l = 14 * dp
        val r = w - 14 * dp
        val t = 12 * dp
        val b = h - 12 * dp
        val y = t + 16 * dp
        box.set(l, t, r, b)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, t, 0f, b, blend(0xFF46586C, 0xFFE6ECF2), blend(0xFF151920, 0xFFD0DBE6), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, 18 * dp, 18 * dp, paint)
        paint.shader = null
        canvas.save()
        clip.rewind()
        clip.addRoundRect(box, 18 * dp, 18 * dp, Path.Direction.CW)
        canvas.clipPath(clip)
        if (shade * shown > 0f) {
            paint.shader = LinearGradient(0f, t, 0f, y + 34 * dp, withAlpha(Color.BLACK, (0x80 * shade * shown).toInt()), 0, Shader.TileMode.CLAMP)
            canvas.drawRect(l, t, r, y + 34 * dp, paint)
            paint.shader = null
        }
        if (paintedBar * shown > 0f) {
            paint.color = withAlpha(barColor, (255 * paintedBar * shown).toInt())
            canvas.drawRect(l, t, r, y + 13 * dp, paint)
        }
        canvas.restore()
        paint.color = 0xFF101216.toInt()
        canvas.drawCircle(w / 2f, y, 4.2f * dp, paint)

        // The icons slide in from the top as they come.
        val ink = ArgbEvaluator().evaluate(darkInk, 0xFFF4F6F9.toInt(), 0xFF1C2026.toInt()) as Int
        val alpha = (255 * shown).toInt()
        val iy = y - (1 - shown) * 10 * dp
        paint.color = withAlpha(ink, (alpha * clockIn).toInt())
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = 11.5f * dp
        canvas.drawText("11:08", l + 16 * dp, iy + 4 * dp, paint)
        paint.color = withAlpha(ink, alpha)
        for (i in 0 until 4) {
            val x = r - 46 * dp + i * 3.2f * dp
            canvas.drawRoundRect(x, iy + 4.5f * dp - (3 + i * 2) * dp, x + 2 * dp, iy + 4.5f * dp, dp, dp, paint)
        }
        canvas.drawRoundRect(r - 26 * dp, iy - 4 * dp, r - 14 * dp, iy + 4 * dp, 2 * dp, 2 * dp, paint)
        canvas.drawRect(r - 14 * dp, iy - 2 * dp, r - 12.5f * dp, iy + 2 * dp, paint)

        // The home clock below shows what two clocks would look like.
        val text = blend(0xFFF4F6F9, 0xFF1F252D)
        paint.textAlign = Paint.Align.CENTER
        paint.color = text
        paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        paint.textSize = 30 * dp
        canvas.drawText("11:08", w / 2f, (y + b) / 2f + 8 * dp, paint)
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textSize = 10.5f * dp
        paint.color = withAlpha(text, 0xB0)
        val wallName = settings.getString(if (lightWall) R.string.status_bar_wall_light else R.string.status_bar_wall_dark)
        canvas.drawText(settings.getString(R.string.status_bar_try, wallName), w / 2f, b - 10 * dp, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = null
        if (part < 1f) postInvalidateOnAnimation()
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

    /** The icons inside Page padding, in the same proportion as on home; the grid's tab draws where it ends. */
    private fun icons(canvas: Canvas, w: Float, h: Float) {
        val screen = resources.displayMetrics
        val (slotW, slotH) = MainActivity.running?.get()?.pageSlot() ?: (screen.widthPixels to screen.heightPixels)
        val (x, t, b) = paddingOf(looks.str("pageMargin"))
        // Held to a quarter of the slot, as Workspace does.
        val left = w * (x * dp).toInt().coerceAtMost(slotW / 4) / slotW
        val top = h * (t * dp).toInt().coerceAtMost(slotH / 4) / slotH
        val bottom = h - h * (b * dp).toInt().coerceAtMost(slotH / 4) / slotH
        grid(canvas, left, top, w - 2 * left, room(bottom - top, drawn), looks.cols, drawn, iconSide(looks.str("iconSize")), looks.on("labels"), looks.color("labelColor"))
        if (tab() == 0) margins(canvas, 0f, 0f, w, h, left, top, w - left, bottom)
    }

    /** Where the margin of the box l, t, r, b ends: what's outside the inner one tinted, and a dashed line. */
    private fun margins(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, il: Float, it: Float, ir: Float, ib: Float) {
        val shade = 0x338AB4FF
        fill(canvas, l, t, il, b, 0f, shade)
        fill(canvas, ir, t, r, b, 0f, shade)
        fill(canvas, il, t, ir, it, 0f, shade)
        fill(canvas, il, ib, ir, b, 0f, shade)
        // With no margin the line still shows, just inside the edge.
        val edge = dp
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * dp
        paint.color = 0xFFB4C2FF.toInt()
        paint.pathEffect = DashPathEffect(floatArrayOf(5 * dp, 4 * dp), 0f)
        canvas.drawRect(maxOf(il, l + edge), maxOf(it, t + edge), minOf(ir, r - edge), minOf(ib, b - edge), paint)
        paint.pathEffect = null
        paint.style = Paint.Style.FILL
    }

    private fun dock(canvas: Canvas, w: Float, h: Float) {
        grid(canvas, 0f, 0f, w, h * 0.55f, 5, 1, 24 * dp, false, 0)
        val (padX, padY) = dockPaddingOf(looks.str("dockPadding"))
        val top = h * 0.58f
        val bottom = h - 8 * dp
        val side = 10 * dp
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
        // The dock's padding in the same proportion as on home.
        val screen = resources.displayMetrics
        val (slotW, iconsH) = MainActivity.running?.get()?.dockSlot() ?: (screen.widthPixels to (72 * dp).toInt())
        val mx = (padX * dp).toInt().coerceAtMost(slotW / 4)
        val my = (padY * dp).toInt()
        val inX = (w - 2 * side) * mx / slotW
        val inY = (bottom - top) * my / (iconsH + 2 * my)
        grid(canvas, side + inX, top + inY, w - 2 * (side + inX), bottom - top - 2 * inY, looks.dockCols, 1, iconSide(looks.str("dockIconSize")), looks.str("dockLabels") != "off", -1)
        // The dock's margins are on its icons' tab.
        if (tab() == 1) margins(canvas, side, top, w - side, bottom, side + inX, top + inY, w - side - inX, bottom - inY)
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
            "kairo" -> {
                mark.setBounds((left + 8 * dp).toInt(), (middle - 11 * dp).toInt(), (left + 30 * dp).toInt(), (middle + 11 * dp).toInt())
                mark.draw(canvas)
            }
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
        }
        // The search bar where it will sit; "style" keeps the drawer style's own place.
        val chosen = looks.str("drawerSearch")
        val place = if (chosen != "style") chosen else if (style == "glass" || style == "housing") "bottom" else "top"
        val bar = 24 * dp
        if (style != "list") {
            val top = if (place == "top") bar + 10 * dp else 0f
            val bottom = if (place == "bottom") h - bar - 10 * dp else h
            grid(canvas, 0f, top, w, room(bottom - top, drawn), looks.int("drawerCols"), drawn, iconSide(looks.str("drawerIconSize")), names, ink)
        }
        if (place == "off") return
        val at = if (place == "top") 6 * dp else h - bar - 6 * dp
        fill(canvas, 14 * dp, at, w - 14 * dp, at + bar, bar / 2, settings.m3.surfaceHighest)
        val icon = com.n4ssd.kairolauncher.icons.Symbol("search", settings.m3.primary, (14 * dp).toInt())
        icon.setBounds((24 * dp).toInt(), (at + 5 * dp).toInt(), (38 * dp).toInt(), (at + 19 * dp).toInt())
        icon.draw(canvas)
    }

    /** The Radar page: its title, then its cards, or plain lines, on its own backdrop. */
    private fun now(canvas: Canvas, w: Float, h: Float) {
        fill(canvas, 0f, 0f, w, h, 0f, alpha(settings.m3.surface, looks.int("nowAlpha")))
        if (looks.on("nowTime")) fill(canvas, 0f, 0f, w, h, 0f, 0x33FF9A4D)
        paint.color = settings.m3.onSurface
        paint.textSize = 16 * dp
        val own = settings.store.data.getString(NOW_TITLE, null)?.trim().orEmpty()
        canvas.drawText(own.ifEmpty { settings.nowTitle() }, 14 * dp, 26 * dp, paint)
        val cards = looks.str("nowStyle") == "cards"
        val step = (h - 40 * dp) / 3
        for (i in 0 until 3) {
            val top = 38 * dp + i * step
            if (cards) fill(canvas, 10 * dp, top, w - 10 * dp, top + step - 6 * dp, 10 * dp, settings.m3.surfaceHighest)
            sample(canvas, 30 * dp, top + (step - 6 * dp) / 2, minOf(step * 0.5f, 20 * dp), i)
            val middle = top + (step - 6 * dp) / 2
            fill(canvas, 48 * dp, middle - 3 * dp, w * (0.5f + 0.1f * i), middle + 3 * dp, 3 * dp, settings.m3.onSurfaceVariant)
        }
    }

    /** The folder as home shows it and its window open: one over the other, or side by side on a low picture. */
    private fun folder(canvas: Canvas, w: Float, h: Float) {
        val stacked = sliding || h > minOf(w * 0.5f, 140 * dp)
        val cx = if (stacked) w / 2 else w * 0.2f
        val cy = if (stacked) 46 * dp else h / 2
        val r = minOf(30 * dp, h * if (stacked) 0.2f else 0.3f)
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
        val rows = drawn
        val left = if (stacked) 16 * dp else w * 0.4f
        val right = w - if (stacked) 16 * dp else 12 * dp
        val top = if (stacked) minOf(92 * dp, h * 0.44f) else 14 * dp
        val bottom = if (sliding) top + rows * ROW * dp + 12 * dp else h - if (stacked) 10 * dp else 14 * dp
        val radius = (looks.str("folderRadius").toIntOrNull() ?: 28) * dp * 0.7f
        fill(canvas, left, top, right, bottom, radius, alpha(tint, looks.int("folderAlpha")))
        val ink = if (looks.str("folderLabelColor") == "system") settings.m3.onSurface else looks.color("folderLabelColor")
        grid(canvas, left + 8 * dp, top + 6 * dp, right - left - 16 * dp, bottom - top - 12 * dp, cols, rows, iconSide(looks.str("folderIconSize")), looks.str("folderNames") != "off" && tab() >= 2, ink)
    }

    private fun pill(canvas: Canvas, left: Float, top: Float, width: Float, on: Boolean) {
        val height = width / 2
        fill(canvas, left, top, left + width, top + height, height / 2, if (on) settings.m3.primary else settings.m3.outline)
        paint.color = Color.WHITE
        canvas.drawCircle(if (on) left + width - height / 2 else left + height / 2, top + height / 2, height * 0.38f, paint)
    }

    private fun sign(canvas: Canvas, name: String, cx: Float, cy: Float, side: Float, color: Int) {
        val icon = com.n4ssd.kairolauncher.icons.Symbol(name, color, side.toInt())
        icon.setBounds((cx - side / 2).toInt(), (cy - side / 2).toInt(), (cx + side / 2).toInt(), (cy + side / 2).toInt())
        icon.draw(canvas)
    }

    /** A line standing for a word. */
    private fun word(canvas: Canvas, l: Float, cy: Float, width: Float, color: Int) =
        fill(canvas, l, cy - 3 * dp, l + width, cy + 3 * dp, 3 * dp, color)

    /** The three samples of the icon shape, as made again only when one of its settings changes. */
    private var cut: Pair<String, List<Drawable>>? = null

    private fun shapes(canvas: Canvas, w: Float, h: Float) {
        val set = listOf("shape", "reshape", "normalize", "iconShadow", "legacyIcons").joinToString { looks.str(it) }
        val (_, icons) =
            cut?.takeIf { it.first == set }
                ?: (set to
                        (0..2).map {
                            settings.shapePreviewIcon(it, looks.str("shape"), looks.str("reshape"), looks.on("normalize"), looks.on("iconShadow"), looks.on("legacyIcons"))
                        })
                    .also { cut = it }
        val side = minOf(64 * dp, h * 0.55f, w / 4)
        icons.forEachIndexed { i, d ->
            val cx = w * (i + 0.5f) / 3
            d.setBounds((cx - side / 2).toInt(), ((h - side) / 2).toInt(), (cx + side / 2).toInt(), ((h + side) / 2).toInt())
            d.draw(canvas)
        }
    }

    /** What moves, moving: the icons as chosen, a tap's wave on home, a window coming up. */
    private fun motion(canvas: Canvas, w: Float, h: Float) {
        val moving = ValueAnimator.areAnimatorsEnabled()
        val t = if (moving) (SystemClock.uptimeMillis() % 2400) / 2400f else 0.35f
        val side = minOf(40 * dp, h * 0.3f)
        val kind = looks.str("iconAnim")
        for (i in 0 until 3) {
            val cx = w * (i + 1) / 4
            val cy = h / 2
            val wave = sin(2 * PI.toFloat() * t + i * 1.7f)
            canvas.save()
            if (tab() == 0)
                when (kind) {
                    "breathe" -> canvas.scale(1f + 0.1f * wave, 1f + 0.1f * wave, cx, cy)
                    "float" -> canvas.translate(0f, 7 * dp * wave)
                    "tilt" -> canvas.rotate(9 * wave, cx, cy)
                    "glow" -> fill(canvas, cx - side * 0.66f, cy - side * 0.66f, cx + side * 0.66f, cy + side * 0.66f, side * 0.4f, alpha(settings.m3.primary, (28 + 24 * wave).toInt()))
                }
            sample(canvas, cx, cy, side, i)
            canvas.restore()
        }
        if (tab() == 1 && looks.on("tapWave")) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            for (k in 0 until 2) {
                val f = (t * 2 + k * 0.5f) % 1f
                paint.color = alpha(settings.m3.primary, (80 * (1 - f)).toInt())
                canvas.drawCircle(w / 2, h / 2, side * (0.5f + 1.4f * f), paint)
            }
            paint.style = Paint.Style.FILL
        }
        if (tab() == 2) {
            // Up, held, and away again.
            val up = (minOf(t * 4, (1 - t) * 4, 1f)).coerceAtLeast(0f)
            val eased = 1 - (1 - up) * (1 - up) * (1 - up)
            val top = h - h * 0.62f * eased
            fill(canvas, w * 0.18f, top, w * 0.82f, h + 20 * dp, 18 * dp, settings.m3.surfaceContainer)
            word(canvas, w * 0.26f, top + 20 * dp, w * 0.22f, settings.m3.onSurface)
            word(canvas, w * 0.26f, top + 40 * dp, w * 0.4f, settings.m3.onSurfaceVariant)
        }
        if (moving && isShown) postInvalidateOnAnimation()
    }

    /** An icon held down, and what its menu shows. */
    private fun menu(canvas: Canvas, w: Float, h: Float) {
        val shortcuts = looks.on("popupShortcuts")
        val news = looks.on("popupNotifications")
        val buttons = looks.str("popupItems").split(",").count { it.isNotEmpty() }.coerceIn(0, 5)
        val rows = (if (shortcuts) 2 else 0) + (if (news) 1 else 0)
        val side = minOf(36 * dp, h * 0.24f)
        val row = 20 * dp
        val tall = 12 * dp + (if (buttons > 0) 28 * dp else 0f) + rows * row
        val top = maxOf(6 * dp, (h - tall - side - 8 * dp) / 2)
        val left = w / 2 - 90 * dp
        fill(canvas, left, top, left + 180 * dp, top + tall, 16 * dp, settings.m3.surfaceContainer)
        var y = top + 6 * dp
        if (buttons > 0) {
            for (i in 0 until buttons) {
                paint.color = settings.m3.surfaceHighest
                val cx = left + 180 * dp * (i + 0.5f) / buttons
                canvas.drawCircle(cx, y + 12 * dp, 11 * dp, paint)
                paint.color = settings.m3.primary
                canvas.drawCircle(cx, y + 12 * dp, 4 * dp, paint)
            }
            y += 28 * dp
        }
        for (i in 0 until rows) {
            val message = news && i == rows - 1
            paint.color = if (message) settings.m3.primary else SAMPLES[i % SAMPLES.size]
            canvas.drawCircle(left + 20 * dp, y + row / 2, 6 * dp, paint)
            word(canvas, left + 34 * dp, y + row / 2, (110 - 18 * (i % 3)) * dp, settings.m3.onSurfaceVariant)
            y += row
        }
        val cy = minOf(h - side / 2 - 4 * dp, top + tall + 8 * dp + side / 2)
        sample(canvas, w / 2, cy, side, 0)
        if (news) {
            paint.color = 0xFFE5484D.toInt()
            canvas.drawCircle(w / 2 + side * 0.45f, cy - side * 0.45f, 5 * dp, paint)
        }
    }

    /** Three apps with their counters, as set. */
    private var counted: Pair<String, List<Drawable>>? = null

    private fun badges(canvas: Canvas, w: Float, h: Float) {
        val set = listOf("badges", "badgePos", "badgeShape", "badgeSize", "badgeColor").joinToString { looks.str(it) }
        val side = minOf(60 * dp, h * 0.5f, w / 4)
        val (_, icons) =
            counted?.takeIf { it.first == set }
                ?: (set to
                        listOf(Triple(0xFF4E8F3A.toInt(), 1, 4), Triple(0xFF3B82F6.toInt(), 2, 12), Triple(0xFFE8721C.toInt(), 3, 1))
                            .mapIndexed { i, (tint, glyph, count) ->
                                val choice = choiceOf("badgeColor")!!
                                val color =
                                    if (looks.str("badgeColor") == "match") tint
                                    else if (looks.str("badgeColor").startsWith("#")) looks.color("badgeColor")
                                    else Color.parseColor(choice.default)
                                settings.badgeIconDrawable(46f, tint, glyph, looks.badgeMode(), looks.str("badgePos"), looks.str("badgeShape"), badgeScaleOf(looks.str("badgeSize")), color, count, avatar = i == 0)
                            })
                    .also { counted = it }
        val names = listOf(R.string.badge_sample_messages, R.string.badge_sample_mail, R.string.badge_sample_calendar)
        paint.color = -1
        paint.textSize = 11 * dp
        paint.textAlign = Paint.Align.CENTER
        icons.forEachIndexed { i, d ->
            val cx = w * (i + 0.5f) / 3
            d.setBounds((cx - side / 2).toInt(), ((h - side) / 2 - 8 * dp).toInt(), (cx + side / 2).toInt(), ((h + side) / 2 - 8 * dp).toInt())
            d.draw(canvas)
            canvas.drawText(settings.getString(names[i]), cx, (h + side) / 2 + 8 * dp, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    /** The home pages side by side, the default one ringed, and their indicator. */
    private fun pages(canvas: Canvas, w: Float, h: Float) {
        val layout = settings.home.pageLayout
        val n = layout.pages.coerceAtLeast(1)
        val shown = minOf(n, 5)
        val from = (layout.defaultPage - shown / 2).coerceIn(0, n - shown)
        val wide = minOf(64 * dp, (w - 20 * dp) / shown - 8 * dp)
        val tall = minOf(h - 44 * dp, wide * 1.6f)
        val start = (w - shown * (wide + 8 * dp) + 8 * dp) / 2
        val top = (h - tall - 24 * dp) / 2
        for (i in 0 until shown) {
            val l = start + i * (wide + 8 * dp)
            val main = from + i == layout.defaultPage
            if (main) fill(canvas, l - 2 * dp, top - 2 * dp, l + wide + 2 * dp, top + tall + 2 * dp, 11 * dp, settings.m3.primary)
            fill(canvas, l, top, l + wide, top + tall, 9 * dp, 0xFF2A323D.toInt())
            grid(canvas, l + 3 * dp, top + 4 * dp, wide - 6 * dp, tall - 8 * dp, 3, 3, 12 * dp, false, 0)
        }
        val kind = looks.str("indicator")
        if (kind == "none") return
        val color = if (looks.str("indicatorColor") == "system") settings.m3.primary else looks.color("indicatorColor")
        val y = top + tall + 14 * dp
        if (kind == "line") {
            val track = 90 * dp
            fill(canvas, w / 2 - track / 2, y - 2 * dp, w / 2 + track / 2, y + 2 * dp, 2 * dp, 0x40FFFFFF)
            val step = track / n
            val l = w / 2 - track / 2 + step * layout.defaultPage
            fill(canvas, l, y - 2 * dp, l + step, y + 2 * dp, 2 * dp, color)
        } else
            for (i in 0 until n) {
                val cx = w / 2 + (i - (n - 1) / 2f) * 12 * dp
                if (i == layout.defaultPage) fill(canvas, cx - 6 * dp, y - 3 * dp, cx + 6 * dp, y + 3 * dp, 3 * dp, color)
                else fill(canvas, cx - 3 * dp, y - 3 * dp, cx + 3 * dp, y + 3 * dp, 3 * dp, 0x60FFFFFF)
            }
    }

    /** A clock widget in its frame: its corners and the room around it. */
    private fun widgets(canvas: Canvas, w: Float, h: Float) {
        val around = 10 * dp * looks.int("widgetPadding") / 100f
        val round = looks.int("widgetRadius").let { if (it == 0) 10 else it } * dp
        val l = w * 0.14f
        val t = h * 0.14f
        fill(canvas, l, t, w - l, h - t, 4 * dp, 0x1AFFFFFF)
        fill(canvas, l + around, t + around, w - l - around, h - t - around, round, settings.m3.surfaceContainer)
        val style = looks.str("glanceStyle")
        paint.textAlign = Paint.Align.CENTER
        if (style != "date") {
            paint.color = settings.m3.onSurface
            paint.textSize = minOf(34 * dp, h * 0.24f)
            paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            canvas.drawText("12:30", w / 2, h / 2 + if (style == "clock") paint.textSize * 0.35f else 0f, paint)
        }
        if (style != "clock") {
            paint.color = settings.m3.onSurfaceVariant
            paint.textSize = 13 * dp
            paint.typeface = null
            val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG).format(java.util.Date())
            canvas.drawText(date, w / 2, h / 2 + if (style == "date") 4 * dp else 22 * dp, paint)
        }
        paint.typeface = null
        paint.textAlign = Paint.Align.LEFT
    }

    /** An icon being moved, or held in place when the layout is locked, and the Undo bar. */
    private fun behavior(canvas: Canvas, w: Float, h: Float) {
        val locked = looks.on("lockLayout")
        val side = minOf(32 * dp, h * 0.2f)
        for (r in 0 until 2) for (c in 0 until 4) {
            if (!locked && r == 0 && c == 1) continue
            sample(canvas, w * (c + 0.5f) / 4, h * (0.2f + r * 0.32f), side, c + r * 2)
        }
        if (locked) sign(canvas, "lock", w / 2, h * 0.36f, 40 * dp, -1)
        else {
            val big = if (looks.on("dragZoom")) 1.35f else 1.1f
            val cx = w * 0.5f
            val cy = h * 0.34f
            fill(canvas, cx - side * big / 2, cy - side * big / 2 + 8 * dp, cx + side * big / 2, cy + side * big / 2 + 8 * dp, side * 0.3f, 0x55000000)
            sample(canvas, cx, cy, side * big, 1)
        }
        if (looks.on("undoBar")) {
            fill(canvas, w * 0.16f, h - 34 * dp, w * 0.84f, h - 8 * dp, 13 * dp, settings.m3.surfaceHighest)
            word(canvas, w * 0.22f, h - 21 * dp, w * 0.28f, settings.m3.onSurfaceVariant)
            sign(canvas, "refresh", w * 0.76f, h - 21 * dp, 16 * dp, settings.m3.primary)
        }
    }

    /** A search and what it finds. */
    private fun find(canvas: Canvas, w: Float, h: Float) {
        val l = 16 * dp
        val r = w - 16 * dp
        fill(canvas, l, 8 * dp, r, 38 * dp, 15 * dp, settings.m3.surfaceHighest)
        sign(canvas, "search", l + 18 * dp, 23 * dp, 16 * dp, settings.m3.primary)
        paint.color = settings.m3.onSurface
        paint.textSize = 14 * dp
        canvas.drawText("mes", l + 34 * dp, 28 * dp, paint)
        var y = 46 * dp
        if (looks.on("searchFilters")) {
            for (i in 0 until 3) fill(canvas, l + i * 56 * dp, y, l + i * 56 * dp + 48 * dp, y + 16 * dp, 8 * dp, if (i == 0) settings.m3.primary else settings.m3.surfaceHighest)
            y += 24 * dp
        }
        val found =
            listOfNotNull(
                "apps",
                "person".takeIf { looks.on("contactSearch") },
                "settings".takeIf { looks.on("searchSettings") },
                "globe".takeIf { looks.on("webSearch") },
                "clock".takeIf { looks.on("searchRecents") },
            )
        val row = 28 * dp
        found.take(((h - y) / row).toInt().coerceAtLeast(1)).forEachIndexed { i, kind ->
            val top = y + i * row
            fill(canvas, l, top + 2 * dp, r, top + row - 2 * dp, 10 * dp, if (i == 0 && looks.on("searchBest")) alpha(settings.m3.primary, 30) else 0x14FFFFFF)
            if (kind == "apps") sample(canvas, l + 18 * dp, top + row / 2, 18 * dp, 2) else sign(canvas, kind, l + 18 * dp, top + row / 2, 16 * dp, -1)
            word(canvas, l + 36 * dp, top + row / 2, (120 - 20 * (i % 3)) * dp, settings.m3.onSurfaceVariant)
        }
    }

    /** The settings' own bar: the title, the page under it fading, the categories grouped or not. */
    private fun bar(canvas: Canvas, w: Float, h: Float) {
        fill(canvas, 0f, 0f, w, h, 0f, settings.m3.surface)
        val head = 40 * dp
        val fade = if (looks.on("barFade")) looks.int("barFadeAlpha") / 100f else 0f
        val grouped = looks.on("homeGroups")
        var y = head - 14 * dp
        var i = 0
        while (y < h) {
            val strength = 1f - fade * (1f - ((y - 8 * dp) / head).coerceIn(0f, 1f))
            fill(canvas, 14 * dp, y, w - 14 * dp, y + 24 * dp, 8 * dp, alpha(settings.m3.surfaceHighest, (100 * strength).toInt()))
            word(canvas, 26 * dp, y + 12 * dp, (90 + 20 * (i % 3)) * dp, alpha(settings.m3.onSurfaceVariant, (100 * strength).toInt()))
            y += 26 * dp + if (grouped && i % 3 == 2) 12 * dp else 0f
            i++
        }
        if (fade == 0f) fill(canvas, 0f, 0f, w, head, 0f, settings.m3.surface)
        paint.color = settings.m3.onSurface
        paint.textSize = (if (looks.on("titleExpand")) 24 else 18) * dp
        canvas.drawText(settings.getString(R.string.settings), 16 * dp, 28 * dp, paint)
    }
}
