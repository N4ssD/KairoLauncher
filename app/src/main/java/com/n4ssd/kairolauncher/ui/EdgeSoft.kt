package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * A scrolling page soft at the top: under the bar, what scrolls blurs more and more and melts into the one background
 * behind, with no veil and no line. The bottom is left whole; cards rise into place as they come in.
 * [strength], 0 to 1, is how much of it shows.
 */
class EdgeSoft(context: Context, private val scroll: ScrollView, private val content: ViewGroup, private val strength: Float) :
    FrameLayout(context) {
    private val dp = resources.displayMetrics.density

    /** The height of the bar the page runs under. */
    var head = 0
        set(value) {
            if (field == value) return
            field = value
            moved()
        }

    /** Where the page starts showing, under what is laid over the top of it: cards near there fade. */
    var topAt = 0

    private val melt = Melt(dp).also { it.strength = strength }
    private val moves = Matrix()
    private val rising = HashSet<View>()
    /** How far the cards rise and settle: 1 as always, 0 while they are asked to stay put ([calm]). */
    private var lively = 1f
    private var calmed = false
    private var calming: ValueAnimator? = null

    init {
        addView(scroll, LayoutParams(-1, -1))
        setWillNotDraw(false)
    }

    /** To be told of each scroll and each layout: the edges and the cards follow. */
    fun moved() {
        val view = scroll.getChildAt(0) ?: return
        val left = view.height + scroll.paddingTop + scroll.paddingBottom - scroll.height - scroll.scrollY
        melt.above = (scroll.scrollY / (46 * dp)).coerceIn(0f, 1f)
        rise(left)
        invalidate()
    }

    /** The cards come to rest where they are laid out and stay there, or go back to settling as they scroll in. */
    fun calm(on: Boolean) {
        if (on == calmed) return
        calmed = on
        calming?.cancel()
        calming =
            ValueAnimator.ofFloat(lively, if (on) 0f else 1f).apply {
                duration = 250
                addUpdateListener {
                    lively = it.animatedValue as Float
                    moved()
                }
                start()
            }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        moved()
    }

    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** The cards near an edge sit a little low and small, and settle as they're scrolled into the page; only the top fades them. */
    private fun rise(left: Int) {
        if (Build.VERSION.SDK_INT < 29 || height == 0 || !ValueAnimator.areAnimatorsEnabled()) return
        // Near the page's end nothing more can be scrolled up: what's there settles all the same.
        val ending = smooth(1f - left / (150 * dp))
        val seen = HashSet<View>()
        fun walk(v: View, offset: Float) {
            if (v.visibility != View.VISIBLE) return
            val top = offset + v.top
            if (v is LinearLayout && v.orientation == LinearLayout.VERTICAL && v.background == null && v.tag != SHEET_STAGE) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i), top)
                return
            }
            if (v.tag == SHEET_STAGE) return
            val bottom = top + v.height
            val low = maxOf(smooth((height - 20 * dp - top) / (150 * dp)), ending)
            val high = 1f - (1f - smooth((bottom - topAt - 46 * dp) / (132 * dp))) * melt.above
            val part = 1f - strength * lively * 0.75f * (1f - high)
            val size = 1f - strength * lively * 0.07f * (1f - minOf(low, high))
            if (part >= 1f && size >= 1f) return
            moves.reset()
            moves.postScale(size, size, v.width / 2f, v.height / 2f)
            moves.postTranslate(0f, strength * lively * 30 * dp * (1f - low))
            v.animationMatrix = moves
            v.transitionAlpha = part
            seen += v
        }
        walk(content, scroll.paddingTop - scroll.scrollY.toFloat())
        for (v in rising) if (v !in seen) still(v)
        rising.clear()
        rising += seen
    }

    @android.annotation.TargetApi(29)
    private fun still(v: View) {
        v.animationMatrix = null
        v.transitionAlpha = 1f
    }

    override fun dispatchDraw(canvas: Canvas) {
        melt.top = MeltEdge(head * 0.66f, head + 66 * dp, head * 0.4f, head + 90 * dp)
        melt.draw(canvas, width, height) { super.dispatchDraw(it) }
        pinned(canvas)
    }

    /** A preview pinned under the bar stays whole over the soft edge. */
    private fun pinned(canvas: Canvas) {
        val stage = content.findViewWithTag<View>(SHEET_STAGE) ?: return
        if (stage.translationY <= 0.5f) return
        var x = 0f
        var y = 0f
        var v: View = stage
        while (v !== this) {
            x += v.x - (v.parent as View).scrollX
            y += v.y - (v.parent as View).scrollY
            v = v.parent as View
        }
        canvas.save()
        canvas.translate(x, y)
        stage.draw(canvas)
        canvas.restore()
    }
}

/**
 * The same settling of rows for a list that can't be wrapped, a sheet's choices: at whichever edge more can be scrolled
 * to, a row sits a little small and faint, and comes to rest as it is scrolled in.
 */
internal fun riseRows(scroller: ViewGroup, strength: Float) {
    if (Build.VERSION.SDK_INT < 29 || scroller.height == 0 || !ValueAnimator.areAnimatorsEnabled()) return
    val rows = (if (scroller is ScrollView) scroller.getChildAt(0) as? ViewGroup else scroller) ?: return
    val shift = if (scroller is ScrollView) scroller.scrollY else 0
    val reach = 56 * scroller.resources.displayMetrics.density
    val up = scroller.canScrollVertically(-1)
    val down = scroller.canScrollVertically(1)
    for (i in 0 until rows.childCount) {
        val v = rows.getChildAt(i)
        // A preview held at the top stays whole.
        if (v.tag == SHEET_STAGE) continue
        val top = (v.top - shift).toFloat()
        val high = if (up) ((top + v.height) / reach).coerceIn(0f, 1f) else 1f
        val low = if (down) ((scroller.height - top) / reach).coerceIn(0f, 1f) else 1f
        val part = minOf(high, low)
        val size = 1f - strength * 0.07f * (1f - part)
        v.animationMatrix = Matrix().apply { postScale(size, size, v.width / 2f, v.height / 2f) }
        v.transitionAlpha = 1f - strength * 0.75f * (1f - part)
    }
}
