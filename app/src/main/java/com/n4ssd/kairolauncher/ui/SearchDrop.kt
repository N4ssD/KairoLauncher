package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * A drop of glass in the screen's colour, carrying the magnifier at its left end (its middle while it is round). [lit]
 * takes it from the button's look (0) to the search bar's (1), which is dark, or pale in the light theme.
 */
class GlassDrop(private val color: Int, private val night: Boolean, private val dp: Float, private val icon: Drawable) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    var lit = 0f
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        if (box.isEmpty) return
        val r = minOf(box.width(), box.height()) / 2
        val white = android.graphics.Color.WHITE
        val black = android.graphics.Color.BLACK
        paint.shader = null
        // Its glow, in three faint rings: a shadow would not travel the same on every Android.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        for ((i, a) in intArrayOf(0x30, 0x1C, 0x0C).withIndex()) {
            val out = (2 * i + 1) * dp
            box.set(bounds)
            box.inset(-out, -out)
            paint.color = color and 0xFFFFFF or (a shl 24)
            canvas.drawRoundRect(box, r + out, r + out, paint)
        }
        box.set(bounds)
        paint.style = Paint.Style.FILL
        val top = blend(blend(color, black, 0.55f), if (night) blend(color, black, 0.84f) else blend(white, color, 0.14f), lit)
        val bottom = blend(blend(color, black, 0.2f), if (night) blend(color, black, 0.72f) else blend(white, color, 0.22f), lit)
        paint.color = black
        paint.shader = LinearGradient(0f, box.top, 0f, box.bottom, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(box, r, r, paint)
        // Light in the glass: along its upper half.
        val shine = 1 - 0.7f * lit
        paint.shader =
            LinearGradient(0f, box.top, 0f, box.centerY(), (0x55 * shine).toInt() shl 24 or 0xFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        box.inset(3 * dp, 2 * dp)
        box.bottom = box.centerY()
        canvas.drawRoundRect(box, r, r, paint)
        paint.shader = null
        box.set(bounds)
        box.inset(0.75f * dp, 0.75f * dp)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * dp
        paint.color = blend(color, white, if (night) 0.4f else 0f)
        canvas.drawRoundRect(box, r, r, paint)
        paint.style = Paint.Style.FILL
        val cx = bounds.left + r
        val cy = bounds.exactCenterY()
        val half = icon.intrinsicWidth / 2f
        icon.setTint(blend(white, if (night) white else blend(color, black, 0.45f), lit))
        icon.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        icon.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Draws the drop between the button and the bar; only there while it moves. */
private class Flight(context: Context, private val drop: GlassDrop) : View(context) {
    val at = RectF()

    override fun onDraw(canvas: Canvas) {
        drop.setBounds(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt())
        drop.draw(canvas)
    }
}

/**
 * The settings' search: the round [button] rises as a drop and spreads into the search [bar], and falls back into the
 * button. [host] holds the drop in flight; [button] is inset by [inset] px round its visible drop. [ends] is told how
 * far the bar has taken the heading's place (0 to 1).
 */
class SearchDrop(
    private val host: android.widget.FrameLayout,
    private val button: View,
    private val inset: Int,
    private val bar: View,
    private val face: () -> GlassDrop,
    private val ends: (Float) -> Unit,
) {
    private val drop = face()
    private val flight = Flight(host.context, drop)
    private val dp = host.resources.displayMetrics.density

    /** 0 the button, 1 the bar. */
    private var p = 0f
    private var clock: ValueAnimator? = null
    private val start = RectF()

    /** Whether the bar is wanted: from the tap that opens it to the one that closes it. */
    var open = false
        private set

    private fun place(v: View, into: RectF, by: Int) {
        val a = IntArray(2)
        val b = IntArray(2)
        v.getLocationInWindow(a)
        host.getLocationInWindow(b)
        val x = (a[0] - b[0] - host.paddingLeft).toFloat()
        val y = (a[1] - b[1] - host.paddingTop).toFloat()
        into.set(x + by, y + by, x + v.width - by, y + v.height - by)
    }

    fun show() {
        if (open) return
        open = true
        // Where it leaves from: the keyboard is about to move the button under it.
        if (p == 0f) place(button, start, inset)
        bar.visibility = View.VISIBLE
        bar.background = null
        run(1f, 460) {
            drop.lit = 1f
            bar.background = face().apply { lit = 1f }
            host.removeView(flight)
        }
    }

    /** [done] once the drop is the button again. */
    fun hide(done: () -> Unit) {
        if (!open) return
        open = false
        bar.background = null
        run(0f, 420) { land(done) }
    }

    private fun run(to: Float, ms: Int, then: () -> Unit) {
        clock?.cancel()
        button.visibility = View.INVISIBLE
        if (flight.parent == null) host.addView(flight, android.widget.FrameLayout.LayoutParams(-1, -1))
        val moving = ValueAnimator.areAnimatorsEnabled()
        // The flight is where the last frame left it before this one draws.
        step(p)
        clock =
            ValueAnimator.ofFloat(p, to).apply {
                duration = if (moving) (ms * kotlin.math.abs(to - p)).toLong().coerceAtLeast(60) else 0
                interpolator = LinearInterpolator()
                addUpdateListener { step(it.animatedValue as Float) }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        private var cut = false

                        override fun onAnimationCancel(a: android.animation.Animator) {
                            cut = true
                        }

                        override fun onAnimationEnd(a: android.animation.Animator) {
                            if (!cut) then()
                        }
                    },
                )
                start()
            }
    }

    /** The drop lands: a last wobble, then the button again. */
    private fun land(done: () -> Unit) {
        val home = RectF()
        clock =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (ValueAnimator.areAnimatorsEnabled()) 320 else 0
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val t = it.animatedValue as Float
                    val w = if (t >= 1f) 0f else (exp(-5 * t) * sin(3 * PI.toFloat() * t))
                    place(button, home, inset)
                    val dx = home.width() * 0.22f * w / 2
                    home.inset(-dx, dx)
                    flight.at.set(home)
                    flight.invalidate()
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        private var cut = false

                        override fun onAnimationCancel(a: android.animation.Animator) {
                            cut = true
                        }

                        override fun onAnimationEnd(a: android.animation.Animator) {
                            if (cut) return
                            button.visibility = View.VISIBLE
                            host.removeView(flight)
                            done()
                        }
                    },
                )
                start()
            }
    }

    private fun step(now: Float) {
        p = now
        val end = RectF()
        place(bar, end, 0)
        // Back down, the drop goes where the button is now.
        val from = if (open) start else RectF().also { place(button, it, inset) }
        val size = from.width()
        val at = flight.at
        if (p < TRAVEL) {
            val q = p / TRAVEL
            val s = sin(PI.toFloat() * q)
            val e = smooth(q)
            val cx = mix(from.centerX(), end.centerX(), q * q)
            val cy = mix(from.centerY(), end.centerY(), e)
            val w = size * (1 - 0.38f * s)
            val h = size * (1 + 0.9f * s)
            at.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            drop.lit = 0f
        } else {
            val q = (p - TRAVEL) / (1 - TRAVEL)
            val w = mix(size, end.width(), back(q))
            val h = mix(size, end.height(), smooth(q))
            at.set(end.centerX() - w / 2, end.centerY() - h / 2, end.centerX() + w / 2, end.centerY() + h / 2)
            drop.lit = smooth(q)
        }
        ends(((p - 0.25f) * 2.5f).coerceIn(0f, 1f))
        flight.invalidate()
    }

    private companion object {
        /** The part of the way spent rising, before the drop spreads. */
        const val TRAVEL = 0.6f

        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

        fun smooth(k: Float) = (1 - cos(PI.toFloat() * k)) / 2

        /** Past the end a little, then back. */
        fun back(k: Float) = 1 + 2.4f * (k - 1).pow(3) + 1.4f * (k - 1).pow(2)
    }
}
