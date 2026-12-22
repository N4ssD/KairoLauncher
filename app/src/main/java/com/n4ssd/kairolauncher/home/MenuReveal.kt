package com.n4ssd.kairolauncher.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.TargetApi
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import com.n4ssd.kairolauncher.MainActivity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a reveal needs: the long-press [card] (laid out, at [to] in the window) and its [content], the [anchor] it comes
 * out of, whether the menu sits below it ([below]) or above, the [shade] holding both, and the glass [tint] and
 * [radius] of the card.
 */
internal class RevealSpot(
    val a: MainActivity,
    val anchor: Rect,
    val to: RectF,
    val card: View,
    val content: ViewGroup,
    val shade: ViewGroup,
    val below: Boolean,
    val tint: Int,
    val radius: Float,
    /** Where the menu points at the icon, from the card's left edge. */
    val pivotX: Float,
)

/** One way for the long-press menu to come out of its icon. */
internal fun interface MenuReveal {
    fun play(s: RevealSpot)
}

/**
 * Every style of the setting "Long-press menu animation" ([com.n4ssd.kairolauncher.model.LOOKS] key `menuReveal`), by
 * its value there. A new style is an entry here, a value in that setting and its name; a test keeps both lists equal.
 */
internal val MENU_REVEALS: Map<String, MenuReveal> =
    linkedMapOf(
        "unfold" to MenuReveal(::unfoldReveal),
        "goo" to MenuReveal { s ->
            if (Build.VERSION.SDK_INT >= 31) GooReveal(s.a, s.anchor, s.to, s.tint or 0xFF000000.toInt()).play(s.shade, s.card)
            else plainReveal(s)
        },
        "plain" to MenuReveal(::plainReveal),
    )

/** The menu grows from the icon on a spring, its contents coming in over it. */
private fun plainReveal(s: RevealSpot) {
    val card = s.card
    card.pivotX = s.pivotX
    card.pivotY = if (s.below) 0f else card.height.toFloat()
    card.scaleX = 0.4f
    card.scaleY = 0.4f
    card.alpha = 0f
    card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(300).setInterpolator(OvershootInterpolator(1.4f)).start()
}

// The unfold: the card's own shape grows out of a thin strip on the icon's edge. One direction runs on a quick,
// critically damped spring, the other follows on a slower, bouncier one; the card arrives a little from the icon's
// side, and its rows come in one after the other, out of a blur.
private const val UNFOLD_SECONDS = 0.6f
private const val FAST_OMEGA = 30f
private const val SLOW_OMEGA = 16f
private const val SLOW_ZETA = 0.58f
private const val ROW_START = 0.05f
private const val ROW_GAP = 0.05f
private const val ROW_FADE = 0.18f

/** The critically damped step response at [t] seconds: 0 at rest at the start, 1 at the end. */
private fun quick(t: Float): Float = 1f - (1f + FAST_OMEGA * t) * exp(-FAST_OMEGA * t)

/** The underdamped step response at [t] seconds: it passes 1 and comes back. */
private fun bouncy(t: Float): Float {
    val damp = SLOW_ZETA * SLOW_OMEGA
    val wd = SLOW_OMEGA * sqrt(1f - SLOW_ZETA * SLOW_ZETA)
    return 1f - exp(-damp * t) * (cos(wd * t) + damp / wd * sin(wd * t))
}

private fun unfoldReveal(s: RevealSpot) {
    val card = s.card
    // A menu in separate panels has no single shape to grow.
    if (!card.clipToOutline) return plainReveal(s)
    val dp = s.a.dp
    val w = card.width
    val h = card.height
    if (w <= 0 || h <= 0) return
    val startW = minOf(20 * dp, w.toFloat())
    val startH = minOf(6 * dp, h.toFloat())
    val startLeft = (s.pivotX - startW / 2).coerceIn(0f, w - startW)
    val startTop = if (s.below) 0f else h - startH
    val heightLeads = (h - startH) >= (w - startW)
    val settle = if (s.below) -12 * dp else 12 * dp
    val rect = Rect()
    var radius = 3 * dp
    val oldProvider = card.outlineProvider
    card.clipToOutline = true
    card.outlineProvider =
        object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(rect, radius)
            }
        }
    val rows = (0 until s.content.childCount).map { s.content.getChildAt(it) }
    rows.forEach {
        it.animate().cancel()
        it.alpha = 0f
    }
    fun frame(seconds: Float) {
        val fast = quick(seconds)
        val slow = bouncy(seconds)
        val pw = if (heightLeads) slow else fast
        val ph = if (heightLeads) fast else slow
        rect.set(
            (startLeft * (1 - pw)).toInt(),
            (startTop * (1 - ph)).toInt(),
            (startLeft + startW + (w - startLeft - startW) * pw).toInt().coerceAtMost(w),
            (startTop + startH + (h - startTop - startH) * ph).toInt().coerceAtMost(h),
        )
        radius = 3 * dp + (s.radius - 3 * dp) * fast.coerceIn(0f, 1f)
        card.translationY = settle * (1f - fast.coerceIn(0f, 1f))
        card.invalidateOutline()
        rows.forEachIndexed { i, row ->
            val u = ((seconds - ROW_START - i * ROW_GAP) / ROW_FADE).coerceIn(0f, 1f)
            row.alpha = u
            row.translationY = 6 * dp * (1f - u)
            if (Build.VERSION.SDK_INT >= 31) blur(row, 10 * dp * (1f - u))
        }
    }
    frame(0f)
    val total = UNFOLD_SECONDS + rows.size * ROW_GAP
    ValueAnimator.ofFloat(0f, total).apply {
        duration = (total * 1000).toLong()
        interpolator = LinearInterpolator()
        addUpdateListener { frame(it.animatedValue as Float) }
        addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish(card, rows, oldProvider)
            },
        )
        card.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    cancel()
                }
            },
        )
        start()
    }
}

private fun finish(card: View, rows: List<View>, provider: ViewOutlineProvider) {
    card.outlineProvider = provider
    card.invalidateOutline()
    card.translationY = 0f
    rows.forEach {
        it.alpha = 1f
        it.translationY = 0f
        if (Build.VERSION.SDK_INT >= 31) blur(it, 0f)
    }
}

@TargetApi(31)
private fun blur(v: View, px: Float) {
    v.setRenderEffect(if (px < 0.5f) null else RenderEffect.createBlurEffect(px, px, Shader.TileMode.DECAL))
}
