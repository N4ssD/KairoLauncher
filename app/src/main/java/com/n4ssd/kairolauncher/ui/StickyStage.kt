package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.ScrollView
import com.n4ssd.kairolauncher.KairoActivity

/** Marks a live preview stage; [stickStage] keeps the first one of a scrolling sheet in view, or lets it scroll away. */
const val SHEET_STAGE = "sheetStage"

private const val PIN_PREFS = "settings_ui"
private const val PIN_KEY = "sheetPinned"

/** Whether live previews stay at the top of their sheet while the choices scroll (the pin button; on by default). */
fun KairoActivity.sheetPinned(): Boolean = getSharedPreferences(PIN_PREFS, 0).getBoolean(PIN_KEY, true)

/** A pin: filled when [filled], an outline otherwise. */
private class PinGlyph(private val color: Int, private val filled: Boolean, private val size: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val body = Path().apply {
        moveTo(9f, 3f); lineTo(15f, 3f); lineTo(14f, 9f); lineTo(17f, 12f); lineTo(17f, 14f); lineTo(7f, 14f); lineTo(7f, 12f)
        lineTo(10f, 9f); close()
    }

    override fun getIntrinsicWidth() = size

    override fun getIntrinsicHeight() = size

    override fun draw(canvas: Canvas) {
        val s = bounds.width() / 24f
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(s, s)
        paint.color = color
        paint.strokeWidth = 2f
        paint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        canvas.drawPath(body, paint)
        paint.style = Paint.Style.STROKE
        canvas.drawLine(12f, 14f, 12f, 21f, paint)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * The small round pin button of a preview stage. Pinned (the default), the preview stays at the top while the choices
 * below it scroll; unpinned, it scrolls with them. One choice for every sheet, kept across sessions.
 */
fun KairoActivity.stagePinButton(): View {
    val button = ImageView(this)
    fun paint() {
        val on = sheetPinned()
        button.setImageDrawable(PinGlyph(if (on) m3.primary else m3.onSurfaceVariant, on, (16 * dp).toInt()))
        button.background = rounded(if (on) (m3.primary and 0xFFFFFF) or 0x33000000 else 0x14FFFFFF, 14 * dp)
        button.contentDescription = getString(if (on) com.n4ssd.kairolauncher.R.string.pin_on else com.n4ssd.kairolauncher.R.string.pin_off)
    }
    button.scaleType = ImageView.ScaleType.CENTER
    paint()
    button.setOnClickListener {
        getSharedPreferences(PIN_PREFS, 0).edit().putBoolean(PIN_KEY, !sheetPinned()).apply()
        paint()
        var p = button.parent
        while (p != null && p !is ScrollView) p = p.parent
        (p as? ScrollView)?.let { stickStage(it, animate = true) }
    }
    return button
}

private fun firstStage(v: View): View? {
    if (v.tag == SHEET_STAGE) return v
    if (v is ViewGroup) for (i in 0 until v.childCount) firstStage(v.getChildAt(i))?.let { return it }
    return null
}

/**
 * Applies the pin to the first preview stage inside [scroll]: pinned, it follows the scroll so it stays in view above
 * the choices; unpinned it sits in the list like any row. With [animate] it slides between the two. Safe to call at any
 * time, and after a sheet rebuilds its stage: there is only ever the one stage, moved, never a second copy.
 */
fun KairoActivity.stickStage(scroll: ScrollView, animate: Boolean = false) {
    val content = scroll.getChildAt(0) as? ViewGroup ?: return
    val stage = firstStage(content) ?: return
    // Walk up from the stage to the scroll's content: where it sits in the list, and what must not clip or hide it.
    var y = 0
    val chain = ArrayList<View>()
    var p: View = stage
    while (p !== content) {
        y += p.top
        chain += p
        val parent = p.parent as? View ?: return
        if (parent !== content) (parent as? ViewGroup)?.apply { clipChildren = false; clipToPadding = false }
        p = parent
    }
    (content as ViewGroup).clipChildren = false
    scroll.clipChildren = false
    val target = if (sheetPinned()) maxOf(0f, (scroll.scrollY + scroll.paddingTop - y - content.top).toFloat()) else 0f
    val running = animators[stage]
    fun set(v: Float) {
        stage.translationY = v
        val z = if (v > 0.5f) 6 * dp else 0f
        chain.forEach { it.translationZ = z }
    }
    if (animate) {
        running?.cancel()
        val from = stage.translationY
        // Unpinned, it goes back to its place in the list, which is above the viewport when scrolled: it slides up.
        ValueAnimator.ofFloat(from, target).apply {
            duration = 240
            interpolator = PathInterpolator(0.3f, 0.9f, 0.3f, 1f)
            addUpdateListener {
                val live = if (sheetPinned()) maxOf(0f, (scroll.scrollY + scroll.paddingTop - y - content.top).toFloat()) else 0f
                val v = it.animatedValue as Float
                set(if (it.animatedFraction >= 1f) live else v)
            }
            animators[stage] = this
            start()
        }
        return
    }
    if (running?.isRunning == true) return
    set(target)
}

private val animators = java.util.WeakHashMap<View, ValueAnimator>()

/** Keeps the preview stage of the scrolling sheet [scroll] pinned, or not, as the pin button says. */
fun KairoActivity.attachStickyStage(scroll: ScrollView) {
    scroll.setOnScrollChangeListener { _, _, _, _, _ -> stickStage(scroll) }
    scroll.viewTreeObserver.addOnGlobalLayoutListener { stickStage(scroll) }
}

/** [content] as a preview stage of its own: the pin button in a row above it, on a solid [fill] so rows scroll under it. */
fun KairoActivity.pinnedStage(content: View, fill: Int = m3.surfaceHigh): View =
    android.widget.LinearLayout(this).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        tag = SHEET_STAGE
        background = rounded(fill, 16 * dp)
        addView(
            android.widget.LinearLayout(context).apply {
                gravity = android.view.Gravity.END
                addView(stagePinButton(), android.widget.LinearLayout.LayoutParams((28 * dp).toInt(), (28 * dp).toInt()))
            },
            android.widget.LinearLayout.LayoutParams(-1, -2),
        )
        addView(content, android.widget.LinearLayout.LayoutParams(-1, -2))
    }
