package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/** The colours a [WaveButton] takes when tapped: its fill, from [from] to [to], and its three waves. */
class Waves(val from: Int, val to: Int, val rings: IntArray)

/**
 * A round glass button, light-rimmed so that it shows on any wallpaper. Tapped, it sinks, fills with colour and sends
 * three waves out past its own bounds (its parents must not clip it).
 */
class WaveButton(
    context: Context,
    private val icon: Drawable,
    private val face: Int,
    private val waves: Waves,
    /** The disc's radius in dp; what can be touched is the whole view. */
    size: Int = 18,
) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private var motion: ValueAnimator? = null
    private val radius = size * dp

    /** What the tap is for; runs once the colour and the first wave have been seen. */
    var act: () -> Unit = {}

    init {
        PressSpring.skip(this)
        setOnClickListener { tap() }
    }

    /** Back at rest, ready for the next tap. */
    fun calm() {
        motion?.cancel()
        t = 0f
        invalidate()
    }

    private fun tap() {
        if (motion?.isRunning == true) return
        tick()
        if (!ValueAnimator.areAnimatorsEnabled()) return act()
        var done = false
        motion =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 800
                interpolator = null
                addUpdateListener {
                    t = it.animatedValue as Float
                    invalidate()
                    if (!done && t >= 0.4f) {
                        done = true
                        act()
                    }
                }
                start()
            }
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val rest = radius
        for ((i, color) in waves.rings.withIndex()) {
            val u = (t - i * 0.13f) / 0.7f
            if (t == 0f || u <= 0f || u >= 1f) continue
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(dp, 5 * dp * (1 - u))
            paint.color = color
            paint.alpha = (235 * (1 - u)).toInt()
            canvas.drawCircle(x, y, rest + (1 - (1 - u) * (1 - u)) * 58 * dp, paint)
        }
        val sunk = if (t < 0.25f) sin(PI * t / 0.25).toFloat() else 0f
        val r = rest * (1 - 0.16f * sunk)
        paint.style = Paint.Style.FILL
        paint.color = face
        canvas.drawCircle(x, y, r, paint)
        val lit = (sin(PI * t).toFloat() * 1.6f).coerceIn(0f, 1f)
        if (lit > 0f) {
            paint.shader = LinearGradient(x - r, y + r, x + r, y - r, waves.from, waves.to, Shader.TileMode.CLAMP)
            paint.alpha = (255 * lit).toInt()
            canvas.drawCircle(x, y, r, paint)
            paint.shader = null
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = 0x33FFFFFF
        canvas.drawCircle(x, y, r, paint)
        val half = (radius * 0.6f * (1 + 0.14f * sin(PI * t).toFloat())).toInt()
        icon.setBounds(x.toInt() - half, y.toInt() - half, x.toInt() + half, y.toInt() + half)
        icon.draw(canvas)
    }
}
