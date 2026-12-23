package com.n4ssd.kairolauncher.ui

import android.animation.Keyframe
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The foot of a settings window: what scrolls, and under it a strip of its own with two small buttons, so that they never
 * hide a setting. A tap squashes the button like a drop of water and throws a few droplets of its colour.
 *
 * [glass] is the face of a button, [line] its edge.
 */
class GlassDock(context: Context, private val glass: Int, private val line: Int) : FrameLayout(context) {
    private class Key(val view: ImageView, val color: Int) {
        /** How far its droplets have flown, 0 to 1; -1 when there are none. */
        var splash = -1f
    }

    /** Room under the buttons, down to the screen's edge. */
    var lift = 0

    private val d = resources.displayMetrics.density
    private val keys = mutableListOf<Key>()
    private var busy = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
    }

    /** What the buttons sit under; it stops [strip] short of the bottom and fades out there. */
    fun over(content: View, strip: Int) {
        content.isVerticalFadingEdgeEnabled = true
        content.setFadingEdgeLength((24 * d).roundToInt())
        // A frame of its own cuts what scrolls at its edge: this one lets the droplets fly out.
        val frame = FrameLayout(context)
        frame.addView(content, LayoutParams(-1, -1))
        addView(frame, LayoutParams(-1, -1).apply { bottomMargin = strip })
    }

    /** A button at the [end] or the start; [act] runs once its drop has been seen. */
    fun key(icon: Drawable, color: Int, label: CharSequence, end: Boolean, act: () -> Unit) {
        val view = ImageView(context)
        view.setImageDrawable(icon)
        view.scaleType = ImageView.ScaleType.CENTER
        view.contentDescription = label
        // The glass is smaller than what can be touched.
        val face =
            GradientDrawable().apply {
                cornerRadius = 17 * d
                setColor(glass)
                setStroke(d.roundToInt(), line and 0xFFFFFF or (0x40 shl 24))
            }
        val side = (INSET_X * d).roundToInt()
        val top = (INSET_Y * d).roundToInt()
        view.background = InsetDrawable(face, side, top, side, top)
        view.setPadding(0, 0, 0, 0)
        // It has its own press motion.
        PressSpring.skip(view)
        val key = Key(view, color)
        view.setOnClickListener { tap(key, act) }
        keys += key
        val place =
            LayoutParams((60 * d).roundToInt(), (48 * d).roundToInt(), Gravity.BOTTOM or if (end) Gravity.END else Gravity.START)
        place.bottomMargin = lift
        addView(view, place)
    }

    private fun tap(key: Key, act: () -> Unit) {
        if (busy) return
        busy = true
        var done = false
        val run = {
            if (!done) {
                done = true
                busy = false
                act()
            }
        }
        if (!ValueAnimator.areAnimatorsEnabled()) return run()
        fun frames(vararg at: Pair<Float, Float>) = at.map { Keyframe.ofFloat(it.first, it.second) }.toTypedArray()
        android.animation.ObjectAnimator.ofPropertyValuesHolder(
            key.view,
            PropertyValuesHolder.ofKeyframe(
                View.SCALE_X,
                *frames(0f to 1f, .18f to 1.3f, .38f to .82f, .58f to 1.13f, .78f to .95f, 1f to 1f),
            ),
            PropertyValuesHolder.ofKeyframe(
                View.SCALE_Y,
                *frames(0f to 1f, .18f to .72f, .38f to 1.24f, .58f to .9f, .78f to 1.05f, 1f to 1f),
            ),
        )
            .apply {
                duration = 750
                addUpdateListener {
                    // The droplets are drawn here, not by the button.
                    val t = (it.currentPlayTime - 120) / 650f
                    key.splash = if (t in 0f..1f) t else -1f
                    invalidate()
                    if (it.currentPlayTime >= 480) run()
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            key.splash = -1f
                            invalidate()
                            run()
                        }
                    },
                )
                start()
            }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        for (k in keys) droplets(canvas, k)
    }

    private fun droplets(canvas: Canvas, k: Key) {
        val t = k.splash
        if (t < 0f) return
        val out = DecelerateInterpolator().getInterpolation(t)
        val far = if (out < .3f) out / .3f * .7f else if (out < .55f) .7f + (out - .3f) / .25f * .3f else (1 - out) / .45f
        val size = if (out < .3f) 1f + out / .3f * .2f else if (out < .55f) 1.2f - (out - .3f) / .25f * .4f else .4f + (1 - out) / .45f * .4f
        val alpha = if (out < .3f) out / .3f else if (out < .55f) 1f else (1 - out) / .45f
        paint.color = k.color
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        val x = (k.view.left + k.view.right) / 2f
        val y = (k.view.top + k.view.bottom) / 2f
        repeat(6) {
            val a = (it * 60 - 90) * PI / 180
            canvas.drawCircle(x + (cos(a) * 36 * d * far).toFloat(), y + (sin(a) * 30 * d * far).toFloat(), 4 * d * size, paint)
        }
    }

    private companion object {
        const val INSET_X = 6
        const val INSET_Y = 7
    }
}
