package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.graphics.drawable.RippleDrawable
import android.view.animation.PathInterpolator
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.icons.IconView
import com.n4ssd.kairolauncher.model.Looks
import kotlin.math.abs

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

/**
 * Every button is a drop: it flattens under the finger and wobbles back into shape once let go (the owner's "C",
 * 2026-12-25). One hook for all of them: the activity (and each dialog) hands its touches here, and the clickable view
 * under the finger that wears a ripple (buttons, chips, tiles, a list's choices) is squashed, with the card it fills.
 * Settings rows (their own marker), home icons, sliders, fields and the segmented controls (their own squeeze) are left
 * alone. "Motion of switches and selectors" set to off turns it off with the rest.
 */
object PressDrop {
    /** A view that has its own press motion carries this tag so the hook leaves it alone. */
    fun skip(v: View) = v.setTag(com.n4ssd.kairolauncher.R.id.no_press, true)

    private const val STIFFNESS = 430f
    private const val DAMPING = 9.5f

    /** How long a press flattens at the least, ms: a quick tap is seen too. */
    private const val LEAST = 130f

    /**
     * The room around [view] to swing past its own edges: the lines and columns that hold it and would cut it there let
     * it through until [close]. Not [free] where a page scrolls, a card has its shape or home shows.
     */
    private class Room(view: View) {
        private val undo = ArrayList<() -> Unit>()
        val free = open(view)

        private fun open(view: View): Boolean {
            if (view.context is MainActivity) return false
            val more = (view.height * 0.08f).toInt()
            val aside = (view.width * 0.02f).toInt()
            var left = 0
            var top = 0
            var at = view
            while (true) {
                val holder = at.parent as? ViewGroup ?: return true
                left += at.left - holder.scrollX
                top += at.top - holder.scrollY
                if (holder.clipToPadding) {
                    undo += { holder.clipToPadding = true }
                    holder.clipToPadding = false
                }
                if (left >= aside && top >= more && left + view.width + aside <= holder.width && top + view.height + more <= holder.height)
                    return true
                val over = holder.parent as? ViewGroup
                if (over == null || scrolling(holder) || holder.clipToOutline || (0 until over.childCount).any { scrolling(over.getChildAt(it)) })
                    return false
                if (over.clipChildren) {
                    undo += { over.clipChildren = true }
                    over.clipChildren = false
                }
                at = holder
            }
        }

        private fun scrolling(v: View) =
            v is ScrollView || v is HorizontalScrollView || v.canScrollVertically(1) || v.canScrollVertically(-1) || v.canScrollHorizontally(1) || v.canScrollHorizontally(-1)

        fun close() {
            undo.forEach { it() }
            undo.clear()
        }
    }

    /** One button's motion: [flat] is 1 squashed as it is under the finger, 0 at rest, and swings past both. */
    private class Drop(var view: View) {
        var held = false
        private var flat = 0f
        private var speed = 0f
        private var age = 0f
        private var clock: ValueAnimator? = null
        private var room: Room? = null

        fun press() {
            held = true
            age = 0f
            run()
        }

        fun letGo() {
            held = false
            run()
        }

        val live
            get() = clock != null

        private fun run() {
            if (clock != null) return
            room = Room(view)
            var last = 0L
            clock =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener {
                        val now = it.currentPlayTime
                        step((now - last).coerceIn(0, 64) / 1000f)
                        last = now
                    }
                    start()
                }
        }

        private fun step(seconds: Float) {
            age += seconds * 1000
            val to = if (held || age < LEAST) 1f else 0f
            val steps = 8
            repeat(steps) {
                speed += ((to - flat) * STIFFNESS - speed * DAMPING) * seconds / steps
                flat += speed * seconds / steps
            }
            if (abs(speed) < 0.02f && abs(to - flat) < 0.003f && (held || to == 0f)) {
                flat = to
                speed = 0f
                clock?.cancel()
                clock = null
                room?.close()
            }
            show(flat)
        }

        /** The same drop in [v], made again in place of its view. */
        fun moveTo(v: View) {
            room?.close()
            view = v
            room = Room(v)
        }

        private fun show(swing: Float) {
            val free = room?.free == true
            // With nowhere to grow it only flattens: past its place its rim would be cut.
            val flat = if (free) swing else maxOf(0f, swing)
            val dp = view.resources.displayMetrics.density
            // A line as wide as its page has no room to spread, and what is tall gives no more than a tile does.
            val spread = if (!free || view.width > 4 * view.height) 0f else 0.035f
            view.scaleX = 1 + spread * flat
            view.scaleY = 1 - minOf(0.17f, 18 * dp / maxOf(1, view.height)) * flat
        }
    }

    private var held: Drop? = null

    /** The press that waits to know a tap from a scroll, and where it began. */
    private var waiting: Runnable? = null
    private var asked: View? = null
    private var downX = 0f
    private var downY = 0f

    fun touch(root: View, ev: MotionEvent, looks: Looks) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                release(false)
                if (!ValueAnimator.areAnimatorsEnabled() || ControlMotion.mode(looks) == ControlMotion.OFF) return
                val v = find(root, ev.rawX, ev.rawY) ?: return
                downX = ev.rawX
                downY = ev.rawY
                asked = v
                if (scrolls(v)) waiting = Runnable { press() }.also { v.postDelayed(it, ViewConfiguration.getTapTimeout().toLong()) }
                else press()
            }
            MotionEvent.ACTION_MOVE -> {
                val v = asked ?: return
                val slop = ViewConfiguration.get(v.context).scaledTouchSlop
                if (abs(ev.rawX - downX) > slop || abs(ev.rawY - downY) > slop) release(false)
            }
            MotionEvent.ACTION_UP -> release(true)
            MotionEvent.ACTION_CANCEL -> release(false)
        }
    }

    /** [v] takes the place of the button just tapped, made again by its page: the drop goes on wobbling in it. */
    fun carryOn(v: View) {
        val drop = last?.takeIf { it.live && !it.view.isAttachedToWindow } ?: return
        drop.moveTo(body(v))
        drop.view.setTag(com.n4ssd.kairolauncher.R.id.press_anim, drop)
    }

    private var last: Drop? = null

    private fun press() {
        waiting = null
        val v = body(asked ?: return)
        val drop = v.getTag(com.n4ssd.kairolauncher.R.id.press_anim) as? Drop ?: Drop(v)
        v.setTag(com.n4ssd.kairolauncher.R.id.press_anim, drop)
        held = drop
        last = drop
        drop.press()
    }

    /** The finger is gone, or off to scroll: a [tap] too quick to have flattened its button does now. */
    private fun release(tap: Boolean) {
        waiting?.let {
            asked?.removeCallbacks(it)
            if (tap) press()
        }
        waiting = null
        asked = null
        held?.letGo()
        held = null
    }

    /** What gives with [v]: the card it fills, whose corners would cut it otherwise, or itself. */
    private fun body(v: View): View = (v.parent as? ViewGroup)?.takeIf { it.clipToOutline && it.childCount == 1 } ?: v

    private fun scrolls(v: View): Boolean =
        generateSequence(v.parent as? ViewGroup) { it.parent as? ViewGroup }.any { it.shouldDelayChildPressedState() }

    /** The deepest clickable view under (x, y) that is a button, or null. */
    private fun find(v: View, x: Float, y: Float): View? {
        if (v.visibility != View.VISIBLE) return null
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        if (x < loc[0] || x > loc[0] + v.width || y < loc[1] || y > loc[1] + v.height) return null
        if (v is ViewGroup) {
            for (i in v.childCount - 1 downTo 0) {
                val hit = find(v.getChildAt(i), x, y)
                if (hit != null) return hit
            }
        }
        return v.takeIf { eligible(it) }
    }

    private fun eligible(v: View): Boolean {
        if (!v.isClickable || !v.isEnabled || v.getTag(com.n4ssd.kairolauncher.R.id.no_press) != null) return false
        if (v is IconView || v is android.widget.EditText || v is android.widget.SeekBar || v is Toggle) return false
        if (v.foreground is MarkerDrawable) return false
        if (v.background !is RippleDrawable && v.foreground !is RippleDrawable) return false
        val screen = v.resources.displayMetrics
        // On home a bar as wide as the screen opens into something else, with a motion of its own.
        if (v.context is MainActivity && v.width > screen.widthPixels * 0.85f) return false
        return v.height <= 200 * screen.density
    }
}

/** Hands a dialog's touches to [PressDrop] too: a dialog is a window of its own, the activity never sees them. */
fun KairoActivity.pressDialog(d: android.app.Dialog) {
    val w = d.window ?: return
    val base = w.callback
    w.callback =
        object : android.view.Window.Callback by base {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                PressDrop.touch(w.decorView, event, looks)
                return base.dispatchTouchEvent(event)
            }
        }
}
