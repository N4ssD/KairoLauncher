package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.icons.IconView
import kotlin.math.hypot
import kotlin.math.max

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

/** The ring that fills round an icon while it is held, so the time left before its menu opens can be seen. */
private class HoldRing(private val accent: Int, private val dp: Float, private val area: Rect) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val box = RectF()
    var progress = 0f
        set(v) {
            field = v
            invalidateSelf()
        }
    var fade = 1f

    override fun draw(canvas: Canvas) {
        val r = max(area.width(), area.height()) / 2f + 5 * dp
        box.set(area.exactCenterX() - r, area.exactCenterY() - r, area.exactCenterX() + r, area.exactCenterY() + r)
        paint.strokeWidth = 3 * dp
        paint.color = (0xFFFFFF) or ((0x30 * fade).toInt() shl 24)
        canvas.drawOval(box, paint)
        paint.color = (accent and 0xFFFFFF) or ((255 * fade).toInt() shl 24)
        canvas.drawArc(box, -90f, 360f * progress, false, paint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Follows a press from its first touch: over an app or folder icon a ring fills as the long-press timeout runs out
 * (the menu opens when it is full); a lifted finger, a drag or a menu already open ends it.
 */
class HoldRingTracker(private val a: KairoActivity) {
    private var ring: HoldRing? = null
    private var timer: ValueAnimator? = null
    private var down = floatArrayOf(0f, 0f)
    private var host: ViewGroup? = null

    private fun iconAt(root: View, x: Float, y: Float): IconView? {
        if (root.visibility != View.VISIBLE) return null
        if (root is IconView && root.isLongClickable && root.isShown) {
            val r = IntArray(2).also { root.image.getLocationOnScreen(it) }
            if (x >= r[0] && x <= r[0] + root.image.width && y >= r[1] && y <= r[1] + root.image.height) return root
            return null
        }
        if (root is ViewGroup) {
            for (i in root.childCount - 1 downTo 0) {
                val c = root.getChildAt(i)
                val loc = IntArray(2).also { c.getLocationOnScreen(it) }
                if (x < loc[0] || x > loc[0] + c.width || y < loc[1] || y > loc[1] + c.height) continue
                iconAt(c, x, y)?.let { return it }
            }
        }
        return null
    }

    fun onTouch(ev: MotionEvent, menuOpen: Boolean) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                end()
                if (menuOpen || !ValueAnimator.areAnimatorsEnabled()) return
                val decor = a.window.decorView as? ViewGroup ?: return
                val icon = iconAt(decor, ev.rawX, ev.rawY) ?: return
                val at = IntArray(2).also { icon.image.getLocationOnScreen(it) }
                val d = IntArray(2).also { decor.getLocationOnScreen(it) }
                val area = Rect(at[0] - d[0], at[1] - d[1], at[0] - d[0] + icon.image.width, at[1] - d[1] + icon.image.height)
                val r = HoldRing(a.m3.primary, a.dp, area)
                ring = r
                host = decor
                down = floatArrayOf(ev.rawX, ev.rawY)
                r.bounds = Rect(0, 0, decor.width, decor.height)
                decor.overlay.add(r)
                val timeout = ViewConfiguration.getLongPressTimeout().toLong()
                timer =
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = timeout
                        interpolator = android.view.animation.LinearInterpolator()
                        addUpdateListener { r.progress = it.animatedValue as Float }
                        start()
                    }
            }
            MotionEvent.ACTION_MOVE -> {
                if (ring == null) return
                val slop = ViewConfiguration.get(a).scaledTouchSlop
                if (hypot(ev.rawX - down[0], ev.rawY - down[1]) > slop) end()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> end()
        }
    }

    /** The menu is up (or the touch is over): the ring fades out. */
    fun end() {
        timer?.cancel()
        timer = null
        val r = ring ?: return
        val decor = host
        ring = null
        host = null
        if (decor == null) return
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 160
            addUpdateListener {
                r.fade = it.animatedValue as Float
                r.invalidateSelf()
            }
            addListener(
                object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        decor.overlay.remove(r)
                    }
                },
            )
            start()
        }
    }
}
