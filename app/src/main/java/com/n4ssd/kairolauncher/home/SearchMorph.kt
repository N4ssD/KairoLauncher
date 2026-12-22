package com.n4ssd.kairolauncher.home

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.n4ssd.kairolauncher.MainActivity

/** Tag of home's search pill, so the morph can find it. */
const val SEARCH_PILL_TAG = "kairoSearchPill"

/**
 * The search bar widening to write in, then coming back. Tapping home's bar opens the drawer's search: a copy of the
 * pill grows into the drawer's search field, with a small bounce, so the bar seems to widen to leave room. "In place"
 * puts that field under the thumb, above the keyboard, so the bar widens where it sits; "Rise" lets it fly to the
 * field's own place. When the drawer closes the copy shrinks back into the bar, in one movement with no stop at the
 * end. The real
 * bars are hidden meanwhile and swap with the copy at each end. Off, or with no bar to start from, nothing of this runs.
 */
class SearchMorph(private val a: MainActivity) {
    private var ghost: View? = null
    private var anim: ValueAnimator? = null
    private var pill: View? = null
    private var field: View? = null

    /** The drawer was opened by the bar's tap: only then does its search field fly back to the bar on closing. */
    private var fromBar = false

    private fun on() = a.looks.str("searchMorph") != "off" && ValueAnimator.areAnimatorsEnabled()

    private fun homePill(): View? =
        a.window.decorView.findViewWithTag<View>(SEARCH_PILL_TAG)?.takeIf { it.isShown && it.width > 0 }

    private fun screen(v: View): RectF {
        val at = IntArray(2).also(v::getLocationOnScreen)
        return RectF(at[0].toFloat(), at[1].toFloat(), at[0] + v.width.toFloat(), at[1] + v.height.toFloat())
    }

    /** Everything back as it was, the copy gone: before another morph, and when one ends or is cut short. */
    private fun clear() {
        anim?.cancel()
        anim = null
        ghost?.let { (a.window.decorView as ViewGroup).overlay.remove(it) }
        ghost = null
        a.drawerOrNull?.barHeld = false
        pill?.alpha = 1f
        field?.alpha = 1f
        pill = null
        field = null
    }

    private fun place(g: View, r: RectF) {
        val w = r.width().toInt().coerceAtLeast(1)
        val h = r.height().toInt().coerceAtLeast(1)
        g.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        g.layout(r.left.toInt(), r.top.toInt(), r.left.toInt() + w, r.top.toInt() + h)
    }

    private fun run(from: RectF, target: () -> RectF, ms: Long, ease: TimeInterpolator, after: () -> Unit) {
        val g = a.searchPill(from.height())
        g.isClickable = false
        g.isFocusable = false
        g.elevation = 0f
        (a.window.decorView as ViewGroup).overlay.add(g)
        place(g, from)
        ghost = g
        anim =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ms
                interpolator = ease
                addUpdateListener {
                    val t = it.animatedValue as Float
                    val to = target()
                    fun mix(x: Float, y: Float) = x + (y - x) * t
                    place(g, RectF(mix(from.left, to.left), mix(from.top, to.top), mix(from.right, to.right), mix(from.bottom, to.bottom)))
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        private var cancelled = false

                        override fun onAnimationCancel(animation: android.animation.Animator) {
                            cancelled = true
                        }

                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (!cancelled) after()
                        }
                    }
                )
                start()
            }
    }

    /** Tap on home's bar: the drawer opens on its search, with the keyboard. */
    fun open() {
        clear()
        val p = homePill()
        if (!on() || p == null) {
            a.drawer.show(true)
            return
        }
        val from = screen(p)
        a.drawer.show(true)
        // In place: the drawer's bar sits where home's was, above the keyboard; otherwise it keeps its own place and
        // the copy flies there.
        if (a.looks.str("searchMorph") == "place") a.drawer.barAtBottom(true)
        val f = a.drawer.searchField()
        if (f == null || !a.drawer.visible) return
        fromBar = true
        pill = p
        field = f
        p.alpha = 0f
        f.alpha = 0f
        a.drawer.barHeld = true
        run(from, { if (f.width > 0 && f.isShown) screen(f) else from }, 420, OvershootInterpolator(1.1f)) {
            // The drawer's own bar takes over from the copy.
            a.drawer.barHeld = false
            f.animate().alpha(1f).setDuration(120).start()
            ghost?.animate()?.alpha(0f)?.setDuration(120)?.withEndAction { clear() }?.start()
            p.alpha = 1f
        }
    }

    /**
     * The drawer is closing: its search field shrinks into home's bar, when the bar opened it. Call before it starts to
     * leave; [animate] false when it goes at once.
     */
    fun close(animate: Boolean) {
        clear()
        val opened = fromBar
        fromBar = false
        if (!animate || !opened) return
        val p = homePill() ?: return
        val f = a.drawer.searchField()
        if (!on() || f == null || !f.isShown || f.width == 0) return
        val from = screen(f)
        pill = p
        field = f
        p.alpha = 0f
        f.alpha = 0f
        a.drawer.barHeld = true
        run(from, { screen(p) }, 380, DecelerateInterpolator(1.6f)) {
            p.alpha = 1f
            ghost?.animate()?.alpha(0f)?.setDuration(100)?.withEndAction { clear() }?.start()
        }
    }
}
