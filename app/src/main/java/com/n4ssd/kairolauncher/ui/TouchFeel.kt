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
import android.view.ViewGroup
import android.graphics.drawable.RippleDrawable
import android.view.animation.PathInterpolator
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.icons.IconView
import com.n4ssd.kairolauncher.model.Looks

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
 * Every button gives under the finger and springs back, with the press spring of the motion library the app borrows
 * from (SPRING_PRESS: stiffness 500, damping 30, mass 0.6). One hook for all of them: the activity (and each dialog)
 * hands its touches here, and the clickable view under the finger that wears a ripple (buttons, chips, tiles) is
 * scaled: small round buttons to 0.90, chips and pills to 0.95, bigger tiles to 0.97 (the library's whileTap values).
 * Rows (their own marker), home icons, sliders, fields and the segmented controls (their own squeeze) are left alone.
 * "Motion of switches and selectors" set to off turns it off with the rest.
 */
object PressSpring {
    /** A view that has its own press motion carries this tag so the hook leaves it alone. */
    fun skip(v: View) = v.setTag(com.n4ssd.kairolauncher.R.id.no_press, true)

    private const val STIFFNESS = 500.0
    private const val DAMPING = 30.0
    private const val MASS = 0.6
    private const val SPAN = 0.45

    /** Position of a spring released from 0 towards 1 at [t] seconds (underdamped, as SPRING_PRESS is). */
    private fun step(t: Double): Double {
        val wn = Math.sqrt(STIFFNESS / MASS)
        val z = DAMPING / (2 * Math.sqrt(STIFFNESS * MASS))
        val wd = wn * Math.sqrt(1 - z * z)
        return 1 - Math.exp(-z * wn * t) * (Math.cos(wd * t) + z / Math.sqrt(1 - z * z) * Math.sin(wd * t))
    }

    private var held: View? = null

    fun touch(root: View, ev: MotionEvent, looks: Looks) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                release()
                if (!ValueAnimator.areAnimatorsEnabled() || ControlMotion.mode(looks) == ControlMotion.OFF) return
                val v = find(root, ev.rawX, ev.rawY) ?: return
                held = v
                glide(v, target(v))
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> release()
        }
    }

    private fun release() {
        val v = held ?: return
        held = null
        glide(v, 1f)
    }

    private fun glide(v: View, to: Float) {
        (v.getTag(com.n4ssd.kairolauncher.R.id.press_anim) as? ValueAnimator)?.cancel()
        val from = v.scaleX
        v.setTag(
            com.n4ssd.kairolauncher.R.id.press_anim,
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (SPAN * 1000).toLong()
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener {
                    val k = from + (to - from) * step(it.animatedFraction * SPAN).toFloat()
                    v.scaleX = k
                    v.scaleY = k
                }
                start()
            },
        )
    }

    /** The whileTap scale for a view of this size. */
    private fun target(v: View): Float {
        val dp = v.resources.displayMetrics.density
        return when {
            v.width <= 64 * dp && v.height <= 64 * dp -> 0.90f
            v.height <= 64 * dp -> 0.95f
            else -> 0.97f
        }
    }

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
        return v.width <= screen.widthPixels * 0.85f && v.height <= 200 * screen.density
    }
}

/** Hands a dialog's touches to [PressSpring] too: a dialog is a window of its own, the activity never sees them. */
fun KairoActivity.pressDialog(d: android.app.Dialog) {
    val w = d.window ?: return
    val base = w.callback
    w.callback =
        object : android.view.Window.Callback by base {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                PressSpring.touch(w.decorView, event, looks)
                return base.dispatchTouchEvent(event)
            }
        }
}
