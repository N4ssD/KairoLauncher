package com.n4ssd.kairolauncher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.OvershootInterpolator
import android.widget.ScrollView
import com.n4ssd.kairolauncher.KairoActivity
import kotlin.math.roundToInt

/** Where the chosen card of a group stands, whose it is, and when it left the screen (0 while it is there). */
private class Stand(val id: String, val at: Rect, var left: Long = 0)

/** By group: cards are made again with each choice, so where the last one stood is kept apart from them. */
private val stands = HashMap<String, Stand>()

/** Cards made again for a choice follow the old ones at once; later than this, ms, the page was opened anew. */
private const val AT_ONCE = 800

/**
 * [chosenCard] for [card], the one of [group] that stands for [id]: when another was chosen just before, the violet
 * glides from it to this one, as the pill of a selector does ([ControlMotion]), and [mark], its tick, pops in.
 */
fun KairoActivity.glidingCard(card: View, group: String, id: String, radius: Float, mark: View? = null): GradientDrawable {
    val face = chosenCard(radius)
    card.whenDrawn {
        val host = card.page()
        val at = Rect(0, 0, card.width, card.height).also { host.offsetDescendantRectToMyCoords(card, it) }
        val stand = Stand(id, at)
        val last = stands.put(group, stand)
        card.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    stand.left = SystemClock.uptimeMillis()
                }
            },
        )
        PressDrop.carryOn(card)
        val mode = ControlMotion.mode(looks)
        val here = last != null && (last.left == 0L || SystemClock.uptimeMillis() - last.left < AT_ONCE)
        if (last == null || last.id == id || !here || mode == ControlMotion.OFF || !ValueAnimator.areAnimatorsEnabled()) return@whenDrawn
        glide(host, last.at, at, face, chosenCard(radius), mode)
        mark?.apply {
            scaleX = 0f
            scaleY = 0f
            animate().scaleX(1f).scaleY(1f).setStartDelay(140).setDuration(260).setInterpolator(OvershootInterpolator(2f))
        }
    }
    return face
}

/** [moving] goes over [host] from [from] to [to], each side as [mode] has it, then hands over to [face] under the card. */
private fun glide(host: ViewGroup, from: Rect, to: Rect, face: GradientDrawable, moving: GradientDrawable, mode: String) {
    face.alpha = 0
    moving.bounds = from
    host.overlay.add(moving)
    fun side(a: Int, b: Int, share: Float) = (a + (b - a) * share).roundToInt()
    ValueAnimator.ofFloat(0f, 1f).apply {
        duration = ControlMotion.millis(mode)
        addUpdateListener {
            val t = it.animatedValue as Float
            val (left, right) = ControlMotion.ends(mode, t, to.left > from.left)
            val (top, bottom) = ControlMotion.ends(mode, t, to.top > from.top)
            // Going past its card at the page's edge, it is held there: the page would cut its rim.
            moving.setBounds(
                side(from.left, to.left, left).coerceAtLeast(0), side(from.top, to.top, top),
                side(from.right, to.right, right).coerceAtMost(host.width), side(from.bottom, to.bottom, bottom),
            )
            val handed = (((t - 0.7f) / 0.3f).coerceIn(0f, 1f) * 255).roundToInt()
            moving.alpha = 255 - handed
            face.alpha = handed
        }
        addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = host.overlay.remove(moving)
            },
        )
        start()
    }
}

/** What scrolls as one with this view: its page, else the whole window. */
private fun View.page(): ViewGroup {
    var v = this
    while (true) {
        val up = v.parent as? ViewGroup
        if (up == null || up is ScrollView) return v as ViewGroup
        v = up
    }
}

/** Runs [act] once this view has its place and before it is first seen there. */
private fun View.whenDrawn(act: () -> Unit) {
    if (isAttachedToWindow) return rootView.beforeDraw(act)
    addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                // Made again before it was ever seen: the next one takes over.
                v.rootView.beforeDraw { if (v.isAttachedToWindow) act() }
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        },
    )
}

/** Runs [act] once, when the window of this view, which stays in it, is laid out and about to be drawn. */
fun View.beforeDraw(act: () -> Unit) {
    val view = this
    viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                view.viewTreeObserver.removeOnPreDrawListener(this)
                act()
                // What [act] moved is laid out first: nothing is seen in between.
                return !view.isLayoutRequested
            }
        },
    )
}
