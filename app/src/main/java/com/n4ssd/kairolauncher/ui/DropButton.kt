package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The small button that reduces a preview to two rows and opens it again: a disc of neutral glass that, tapped, turns
 * pastel coral and squashes like a drop, with droplets thrown off it. Its chevron points where the preview will go.
 */
class DropButton(context: Context, private val ink: Int, reduced: Boolean, var onToggle: () -> Unit) :
    View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** How far through the drop's squash, 0 to 1; -1 at rest. */
    private var t = -1f

    /** 1: the chevron points up (the preview reduces), -1: down (it opens). */
    private var flip = if (reduced) -1f else 1f
    private var reduced = reduced
    private var squash: ValueAnimator? = null
    private var turn: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            this.reduced = !this.reduced
            animateTap()
            onToggle()
        }
    }

    private fun animateTap() {
        val to = if (reduced) -1f else 1f
        squash?.cancel()
        turn?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            flip = to
            t = -1f
            invalidate()
            return
        }
        squash =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 900
                interpolator = LinearInterpolator()
                addUpdateListener {
                    t = it.animatedValue as Float
                    if (t >= 1f) t = -1f
                    invalidate()
                }
                start()
            }
        turn =
            ValueAnimator.ofFloat(flip, to).apply {
                duration = 350
                addUpdateListener {
                    flip = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
    }

    override fun onDetachedFromWindow() {
        squash?.cancel()
        turn?.cancel()
        t = -1f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val side = (44 * dp).roundToInt()
        setMeasuredDimension(resolveSize(side, widthSpec), resolveSize(side, heightSpec))
    }

    private fun key(at: Float, values: FloatArray): Float {
        val stops = floatArrayOf(0f, 0.18f, 0.38f, 0.58f, 0.78f, 1f)
        val i = (1 until stops.size).firstOrNull { at <= stops[it] } ?: (stops.size - 1)
        val f = (at - stops[i - 1]) / (stops[i] - stops[i - 1])
        return values[i - 1] + (values[i] - values[i - 1]) * f
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = 10.5f * dp
        val on = t > 0f
        val rx = r * if (on) key(t, floatArrayOf(1f, 1.22f, 0.87f, 1.09f, 0.97f, 1f)) else 1f
        val ry = r * if (on) key(t, floatArrayOf(1f, 0.80f, 1.17f, 0.92f, 1.03f, 1f)) else 1f
        val lit = if (on) minOf(1f, t / 0.18f) * ((1f - t) / 0.3f).coerceIn(0f, 1f) else 0f
        val disc = RectF(cx - rx, cy - ry, cx + rx, cy + ry)

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = blend(ink and 0xFFFFFF or (0x24 shl 24), CORAL.shine and 0xFFFFFF or (0xE0 shl 24).toInt(), lit)
        paint.setShadowLayer(5 * dp, 0f, 2 * dp, 0x50000000)
        canvas.drawOval(disc, paint)
        paint.clearShadowLayer()
        paint.color = Color.WHITE
        paint.shader = LinearGradient(0f, disc.top, 0f, cy, 0x1CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawOval(disc, paint)
        paint.shader = null

        // Two deep orange crescents under the light.
        if (lit > 0f) {
            val shape = Path().apply { addOval(disc, Path.Direction.CW) }
            for ((down, strength) in listOf(0.16f to 120, 0.50f to 170)) {
                val y = cy + ry * (down - 0.35f * lit)
                val moon = Path().apply { addOval(RectF(cx - rx * 1.15f, y, cx + rx * 1.15f, y + ry * 1.5f), Path.Direction.CW) }
                val bite = Path().apply { addOval(RectF(cx - rx * 0.95f, y - ry * 0.45f, cx + rx * 0.95f, y + ry * 0.45f), Path.Direction.CW) }
                moon.op(bite, Path.Op.DIFFERENCE)
                moon.op(shape, Path.Op.INTERSECT)
                paint.color = CORAL.accent and 0xFFFFFF or ((strength * lit).roundToInt() shl 24)
                canvas.drawPath(moon, paint)
            }
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f * dp
        paint.color = blend(0x69FFFFFF, CORAL.shine and 0xFFFFFF or (0xB9 shl 24).toInt(), lit)
        canvas.drawOval(disc, paint)

        paint.style = Paint.Style.FILL
        if (on && t > 0.15f && t < 0.85f) {
            val u = (t - 0.15f) / 0.7f
            val far = r + (1f - (1f - u) * (1f - u)) * 7.4f * dp
            val alpha = (230 * minOf(1f, (1f - u) * 2f)).roundToInt()
            for (i in 0 until 6) {
                val a = (i * 60 - 90) * PI.toFloat() / 180
                paint.color =
                    if (i % 2 == 0) CORAL.shine and 0xFFFFFF or (alpha shl 24)
                    else CORAL.accent and 0xFFFFFF or ((alpha * 0.8f).roundToInt() shl 24)
                canvas.drawCircle(cx + cos(a) * far, cy + sin(a) * far, 1.15f * dp * (1f - 0.5f * u), paint)
            }
        }

        val half = 3.2f * dp
        val rise = 1.6f * dp * flip
        val chevron =
            Path().apply {
                moveTo(cx - half, cy + rise)
                lineTo(cx, cy - rise)
                lineTo(cx + half, cy + rise)
            }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * dp
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = 0x6E783C1E
        canvas.save()
        canvas.translate(0f, 0.6f * dp)
        canvas.drawPath(chevron, paint)
        canvas.restore()
        paint.color = blend(ink, Color.WHITE, lit)
        canvas.drawPath(chevron, paint)
    }
}
