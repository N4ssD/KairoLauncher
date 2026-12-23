package com.n4ssd.kairolauncher.drawer

import android.animation.ValueAnimator
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * What a search found, on one surface: a row for each result, in one column, or in two side by side on a wide screen.
 * It is only as tall as its rows (the host places it against the search bar), and scrolls when they don't fit, so
 * nothing is ever drawn over anything else.
 *
 * [show] takes the columns top to bottom. A row keeps its key from one keystroke to the next, so it can be handed back
 * through [old] and glides from where it was to where it now is.
 */
internal class SearchList(context: Context, private val fromBottom: Boolean) : ScrollView(context) {
    private val row = LinearLayout(context)
    private var shown = mapOf<Any, View>()

    init {
        isVerticalScrollBarEnabled = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength((24 * resources.displayMetrics.density).toInt())
        addView(row, LayoutParams(-1, -2))
        visibility = View.GONE
    }

    /** The view shown under [key] now, for the next search to use again. */
    fun old(key: Any): View? = shown[key]

    fun show(columns: List<List<Pair<Any, View>>>, glide: Boolean) {
        // Where each row is on the screen now, to glide from.
        val was = HashMap<Any, Int>()
        if (glide && isShown) for ((k, v) in shown) was[k] = screenTop(v)
        row.removeAllViews()
        val next = HashMap<Any, View>()
        for (column in columns) {
            val box =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    for ((key, view) in column) {
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.animate().cancel()
                        view.translationY = 0f
                        view.alpha = 1f
                        addView(view, rowParams())
                        next[key] = view
                    }
                }
            row.addView(
                box,
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    gravity = if (fromBottom) android.view.Gravity.BOTTOM else android.view.Gravity.TOP
                },
            )
        }
        shown = next
        viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    viewTreeObserver.removeOnPreDrawListener(this)
                    // The best result sits by the bar: at the bottom, when the bar is there.
                    scrollTo(0, if (fromBottom) maxOf(0, row.height - height) else 0)
                    if (was.isNotEmpty() && ValueAnimator.areAnimatorsEnabled()) glideFrom(was)
                    return true
                }
            },
        )
    }

    /** Each row keeps clear of the card's edges, its highlight with it. */
    private fun rowParams(): LinearLayout.LayoutParams {
        val inset = (6 * resources.displayMetrics.density).toInt()
        return LinearLayout.LayoutParams(-1, -2).apply { setMargins(inset, 0, inset, 0) }
    }

    private fun screenTop(v: View): Int {
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        return at[1]
    }

    private fun glideFrom(was: Map<Any, Int>) {
        for ((key, v) in shown) {
            val before = was[key]
            if (before == null) v.alpha = 0f else v.translationY = (before - screenTop(v)).toFloat()
            v.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(EASE).start()
        }
    }

    private companion object {
        val EASE = PathInterpolator(0.2f, 0f, 0f, 1f)
    }
}
