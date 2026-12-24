package com.n4ssd.kairolauncher.home

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.TextUtils
import android.view.View
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.homeScreen
import com.n4ssd.kairolauncher.model.labelOrder
import com.n4ssd.kairolauncher.ui.markDay
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.palette

/**
 * Whether the panels would be dark in the night mode [mode], unless they keep a theme of their own ([panels]: "auto",
 * "dark" or "light"). [phone]: the phone is in dark mode; [now]: Kairo is, for the modes that go by the time.
 */
fun quickDark(mode: String, panels: String, phone: Boolean, now: Boolean): Boolean =
    when {
        panels == "dark" -> true
        panels == "light" || mode == "off" -> false
        mode == "on" -> true
        mode == "system" -> phone
        else -> now
    }

/**
 * What the picks of Make it yours give, before they are applied: home with a folder and a menu open over the wallpaper,
 * and the drawer beside it, in the theme's own colours with the phone's own apps. [show] glides to other picks.
 */
@SuppressLint("ViewConstructor")
class QuickPreview(private val a: MainActivity) : View(a) {
    /** The colours of a panel: its face, a card on it, its text and the theme's accent. */
    private class Shades(val face: Int, val card: Int, val ink: Int, val accent: Int) {
        fun to(o: Shades, t: Float) =
            Shades(blend(face, o.face, t), blend(card, o.card, t), blend(ink, o.ink, t), blend(accent, o.accent, t))
    }

    private val dp = a.dp
    private var from: Shades? = null
    private var to: Shades? = null
    private var style = ""

    /** How far the last change has come, 0 to 1. */
    private var t = 1f
    private var glide: ValueAnimator? = null

    private val apps: List<App> =
        a.store.strings("hidden").let { hidden ->
            a.repo.apps.values.filter { it.key !in hidden }.sortedWith(compareBy(labelOrder()) { a.repo.label(it) })
        }
            .take(APPS)
    private val icons = arrayOfNulls<Drawable>(apps.size)

    /** Kairo's copy of the wallpaper when it has one; its colours stand in for it otherwise. */
    private var picture: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rim =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp
            color = if (a.markDay) 0x2614161D else 0x33FFFFFF
        }
    private val box = RectF()
    private val clip = Path()
    private val source = Rect()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        apps.forEachIndexed { i, app ->
            icons[i] =
                a.repo.iconLater(app, { isAttachedToWindow || !isLaidOut }) {
                    icons[i] = own(it)
                    invalidate()
                }?.let(::own)
        }
        val screen = a.homeScreen()
        val context = a.applicationContext
        Thread {
                val copy = runCatching { WallpaperCopy.load(context, screen)?.soft }.getOrNull() ?: return@Thread
                post {
                    picture = copy
                    invalidate()
                }
            }
            .start()
    }

    /** A copy with its own bounds: the drawer and home draw the same icon at theirs. */
    private fun own(d: Drawable) = d.constantState?.newDrawable(resources)?.mutate() ?: d

    private fun shades(accent: String, mode: String): Shades {
        val phone =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = quickDark(mode, a.looks.str("drawerTheme"), phone, a.night)
        val p = palette(a, dark, accent, a.looks.colors(dark))
        return Shades(p.surface, p.raised, p.onSurface, p.signal)
    }

    /** Shows the theme [accent] in the night mode [mode], with the drawer as [drawer]. */
    fun show(accent: String, mode: String, drawer: String) {
        val next = shades(accent, mode)
        // From where the last change had got to, so quick taps never jump.
        from = from?.let { f -> to?.let { f.to(it, t) } } ?: next
        to = next
        style = drawer
        glide?.cancel()
        if (!isLaidOut || !ValueAnimator.areAnimatorsEnabled()) {
            t = 1f
            invalidate()
            return
        }
        glide =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260
                addUpdateListener {
                    t = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
    }

    override fun onDetachedFromWindow() {
        glide?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val c =
            (if (Build.VERSION.SDK_INT >= 27) wallpaperColors() else null)
                ?: intArrayOf(0xFF33404E.toInt(), 0xFF1E232B.toInt())
        sky = LinearGradient(0f, 0f, 0f, h.toFloat(), c, null, Shader.TileMode.CLAMP)
    }

    private var sky: Shader? = null

    @android.annotation.TargetApi(27)
    private fun wallpaperColors(): IntArray? =
        runCatching { WallpaperManager.getInstance(a).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }
            .getOrNull()
            ?.let { c -> listOfNotNull(c.primaryColor, c.secondaryColor ?: c.primaryColor, c.tertiaryColor) }
            ?.map { it.toArgb() }
            ?.toIntArray()

    override fun onDraw(canvas: Canvas) {
        val s = from?.to(to ?: return, t) ?: return
        val pane = (width - GAP * dp) / 2
        inPane(canvas, 0f, pane) { home(canvas, s, pane, height.toFloat()) }
        inPane(canvas, pane + GAP * dp, pane) { drawer(canvas, s, pane, height.toFloat()) }
    }

    /** Draws [content] in a rounded pane [w] wide at [left], with a hairline rim. */
    private fun inPane(canvas: Canvas, left: Float, w: Float, content: () -> Unit) {
        canvas.save()
        canvas.translate(left, 0f)
        box.set(0f, 0f, w, height.toFloat())
        clip.rewind()
        clip.addRoundRect(box, 16 * dp, 16 * dp, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        content()
        canvas.restore()
        box.inset(dp / 2, dp / 2)
        canvas.drawRoundRect(box, 15.5f * dp, 15.5f * dp, rim)
        canvas.restore()
    }

    private fun fill(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        paint.color = color
        box.set(l, t, r, b)
        canvas.drawRoundRect(box, radius, radius, paint)
    }

    private fun words(canvas: Canvas, res: Int, x: Float, y: Float, room: Float, color: Int, align: Paint.Align) {
        text.color = color
        text.textAlign = align
        val s = TextUtils.ellipsize(a.getString(res), text, room, TextUtils.TruncateAt.END)
        canvas.drawText(s, 0, s.length, x, y, text)
    }

    private val text =
        android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11 * dp
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    /** The [i]th app, [side] px wide; a quiet tile until its icon is there. */
    private fun icon(canvas: Canvas, i: Int, cx: Float, cy: Float, side: Float) {
        val d = icons.getOrNull(i)
        val h = side / 2
        if (d == null) return fill(canvas, cx - h, cy - h, cx + h, cy + h, side * 0.28f, 0x33808080)
        // Drawn at its own size and scaled: a layered icon's parts have fixed sizes.
        val n = d.intrinsicWidth.coerceAtLeast(1)
        canvas.save()
        canvas.translate(cx - h, cy - h)
        canvas.scale(side / n, side / n)
        d.setBounds(0, 0, n, n)
        d.draw(canvas)
        canvas.restore()
    }

    private fun home(canvas: Canvas, s: Shades, w: Float, h: Float) {
        val b = picture
        if (b != null) {
            // The middle of the wallpaper, filling the pane.
            val f = maxOf(w / b.width, h / b.height)
            val cw = (w / f / 2).toInt()
            val ch = (h / f / 2).toInt()
            source.set(b.width / 2 - cw, b.height / 2 - ch, b.width / 2 + cw, b.height / 2 + ch)
            box.set(0f, 0f, w, h)
            paint.color = 0xFF000000.toInt()
            canvas.drawBitmap(b, source, box, paint)
        } else {
            paint.color = 0xFF000000.toInt()
            paint.shader = sky
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }
        val m = 10 * dp
        // An open folder.
        val folder = h * 0.5f
        fill(canvas, m, m, w - m, folder, 14 * dp, s.card)
        words(canvas, R.string.folder, w / 2, m + 16 * dp, w - 4 * m, s.ink, Paint.Align.CENTER)
        val side = minOf(22 * dp, (w - 4 * m) / 4)
        val row = (m + 22 * dp + folder) / 2
        for (i in 0 until 3) icon(canvas, i, w * (i + 1) / 4, row, side)
        // An app held, with its menu.
        val top = folder + 8 * dp
        val left = maxOf(w * 0.4f, 3 * m + side)
        icon(canvas, 3, (left + m) / 2, (top + h - m) / 2, side)
        fill(canvas, left, top, w - m, h - m, 12 * dp, s.card)
        val line = (h - m - top) / 2
        val room = w - m - left - 16 * dp
        words(canvas, R.string.edit, left + 9 * dp, top + line * 0.5f + 5 * dp, room, s.ink, Paint.Align.LEFT)
        words(canvas, R.string.widgets, left + 9 * dp, top + line * 1.4f + 5 * dp, room, s.accent, Paint.Align.LEFT)
    }

    private fun drawer(canvas: Canvas, s: Shades, w: Float, h: Float) {
        fill(canvas, 0f, 0f, w, h, 0f, s.face)
        val m = 10 * dp
        val bar = 16 * dp
        // The housing and glass drawers have their search at the bottom, within reach of the thumb.
        val low = style == "housing" || style == "glass"
        val at = if (low) h - m - bar else m
        fill(canvas, m, at, w - m, at + bar, bar / 2, s.card)
        fill(canvas, m + 7 * dp, at + bar / 2 - 3 * dp, m + 13 * dp, at + bar / 2 + 3 * dp, 3 * dp, s.accent)
        val faint = s.ink and 0xFFFFFF or (0xA6 shl 24)
        fill(canvas, m + 18 * dp, at + bar / 2 - 2 * dp, w * 0.55f, at + bar / 2 + 2 * dp, 2 * dp, faint)
        val top = if (low) m else m + bar + 6 * dp
        val dots = if (style == "pages") 10 * dp else 0f
        val bottom = (if (low) at - 6 * dp else h - m) - dots
        if (style == "list") {
            val rows = 4
            val step = (bottom - top) / rows
            for (i in 0 until rows) {
                val y = top + step * (i + 0.5f)
                icon(canvas, i, m + 9 * dp, y, minOf(18 * dp, step * 0.8f))
                fill(canvas, m + 26 * dp, y - 2.5f * dp, w * (0.62f + 0.09f * (i % 3)), y + 2.5f * dp, 2.5f * dp, faint)
            }
            return
        }
        val cols = 4
        val rows = if (style == "pages") 3 else 4
        val cw = (w - 2 * m) / cols
        val ch = (bottom - top) / rows
        val side = minOf(22 * dp, cw * 0.8f, ch * 0.82f)
        for (i in 0 until cols * rows) {
            icon(canvas, i, m + cw * (i % cols + 0.5f), top + ch * (i / cols + 0.5f), side)
        }
        if (dots == 0f) return
        val y = h - m + dp
        for (i in 0 until 3) {
            val x = w / 2 + (i - 1) * 9 * dp
            val half = if (i == 0) 4 * dp else 2 * dp
            fill(canvas, x - half, y - 2 * dp, x + half, y + 2 * dp, 2 * dp, if (i == 0) s.accent else faint)
        }
    }

    private companion object {
        /** The apps drawn: a drawer of four rows of four. */
        const val APPS = 16

        /** Between the two panes, in dp. */
        const val GAP = 10
    }
}
