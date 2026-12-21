package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.animation.PathInterpolator

/**
 * What a touched settings row shows (the "Marker"): a bar of the accent colour grows on its left edge and the row
 * lights up, then both fade when the finger lifts. A foreground that follows the view's pressed state.
 */
class MarkerDrawable(private val accent: Int, private val dp: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f
    private var anim: ValueAnimator? = null
    private val box = RectF()

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val pressed = state.any { it == android.R.attr.state_pressed }
        val to = if (pressed) 1f else 0f
        if (to == progress && anim == null) return false
        anim?.cancel()
        anim =
            ValueAnimator.ofFloat(progress, to).apply {
                duration = if (pressed) 120 else 260
                interpolator = PathInterpolator(0.3f, 0.9f, 0.3f, 1f)
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidateSelf()
                }
                start()
            }
        return true
    }

    override fun draw(canvas: Canvas) {
        if (progress <= 0.01f) return
        val b = bounds
        // The row lights up.
        paint.style = Paint.Style.FILL
        paint.color = (accent and 0xFFFFFF) or ((0x26 * progress).toInt() shl 24)
        box.set(b)
        canvas.drawRoundRect(box, 12 * dp, 12 * dp, paint)
        // The bar grows from the middle of the left edge.
        val h = b.height() * (0.25f + 0.5f * progress)
        val x = b.left + 3 * dp
        box.set(x, b.exactCenterY() - h / 2, x + 3 * dp, b.exactCenterY() + h / 2)
        paint.color = (accent and 0xFFFFFF) or ((255 * progress).toInt() shl 24)
        canvas.drawRoundRect(box, 2 * dp, 2 * dp, paint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
