package com.n4ssd.kairolauncher.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import com.n4ssd.kairolauncher.MainActivity
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The long-press menu coming out of its icon as a drop of liquid: a blob at the icon swells into the menu's shape while
 * three small drops cross to it, all of one tint, blurred and cut hard so they run together (Android 12 and later).
 * The real menu fades in over the last of it, and the liquid is gone.
 */
internal class GooReveal(private val a: MainActivity, private val from: Rect, private val to: RectF, tint: Int) :
    View(a) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }
    private val rect = RectF()
    private var t = 0f

    init {
        val blur = RenderEffect.createBlurEffect(7 * a.dp, 7 * a.dp, Shader.TileMode.DECAL)
        val contrast =
            ColorMatrixColorFilter(
                ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 22f, -9f * 255f)),
            )
        setRenderEffect(RenderEffect.createColorFilterEffect(contrast, blur))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = from.exactCenterX()
        val cy = from.exactCenterY()
        val r0 = minOf(from.width(), from.height()) * 0.36f
        val e = SPREAD.getInterpolation(t)
        // From a small square at the icon to the menu's own bounds; its corners round off as it opens.
        rect.set(
            cx - r0 + (to.left - cx + r0) * e,
            cy - r0 + (to.top - cy + r0) * e,
            cx + r0 + (to.right - cx - r0) * e,
            cy + r0 + (to.bottom - cy - r0) * e,
        )
        val corner = r0 + (24 * a.dp - r0) * e
        canvas.drawRoundRect(rect, corner, corner, paint)
        // Three drops leave the icon one after the other, cross to the menu and are taken in by it.
        val tx = to.centerX()
        val ty = to.centerY()
        val span = hypot(tx - cx, ty - cy)
        for (i in 0 until 3) {
            val q = ((t * 1.6f) - i * 0.16f).coerceIn(0f, 1f)
            if (q <= 0f || q >= 1f) continue
            val along = SPREAD.getInterpolation(q) * 0.9f
            val sway = (i - 1) * 26 * a.dp * sin(Math.PI.toFloat() * q) * (a.dp * 40 / maxOf(span, 1f)).coerceAtMost(1f)
            val nx = (ty - cy) / maxOf(span, 1f)
            val ny = -(tx - cx) / maxOf(span, 1f)
            canvas.drawCircle(cx + (tx - cx) * along + nx * sway, cy + (ty - cy) * along + ny * sway, 11 * a.dp * (1 - q * 0.6f), paint)
        }
    }

    /** Plays the reveal over [parent] under [card], which fades in as it ends; the liquid removes itself. */
    fun play(parent: ViewGroup, card: View) {
        parent.addView(this, 0, ViewGroup.LayoutParams(-1, -1))
        card.alpha = 0f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380
            addUpdateListener {
                t = it.animatedValue as Float
                invalidate()
                card.alpha = ((t - 0.45f) / 0.4f).coerceIn(0f, 1f)
                alpha = (1f - (t - 0.8f) / 0.2f).coerceIn(0f, 1f)
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        card.alpha = 1f
                        parent.removeView(this@GooReveal)
                    }
                },
            )
            start()
        }
    }

    private companion object {
        val SPREAD = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    }
}
