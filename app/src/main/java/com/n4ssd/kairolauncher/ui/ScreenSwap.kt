package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** How long after a drop lands its badge is still shaking, in seconds. */
private const val SHAKE = 0.8f

/** The wobble of a badge [a] seconds after a drop hit it: squashed at once, then ringing down. */
private fun wobble(badge: View, a: Float) {
    val w = if (a < 0f || a >= SHAKE) 0f else (exp(-a * 6f) * cos(a * 22f))
    badge.pivotX = badge.width / 2f
    badge.pivotY = badge.height / 2f
    badge.scaleX = 1 + 0.22f * w
    badge.scaleY = 1 - 0.28f * w
}

/** [badge] alone takes a drop's shake, [swap] (its new name and colour) done as it starts. */
fun popBadge(badge: View, swap: () -> Unit) {
    swap()
    ValueAnimator.ofFloat(0f, SHAKE).apply {
        duration = (SHAKE * 1000).toLong()
        interpolator = LinearInterpolator()
        addUpdateListener { wobble(badge, it.animatedValue as Float) }
        start()
    }
}

/**
 * The screen's colour as a bar down the left edge of the settings, with its glow beside it. After a fold or an unfold
 * ([play]) a wave runs from its middle and leaves it in the other screen's colour; as the wave passes the badge's
 * height a drop leaves the bar for the badge, which takes its new name as the drop lands. Nothing runs at rest, and
 * touches go through it.
 */
class ScreenEdgeView(context: Context, private var color: Int) : View(context) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val oval = RectF()
    private var from = color
    private var time = -1f
    private var clock: ValueAnimator? = null
    private var badge: () -> View? = { null }
    private var land: (() -> Unit)? = null
    private var landedAt = -1f
    private var glows = HashMap<Int, LinearGradient>()
    private val at = IntArray(2)
    private val mine = IntArray(2)

    /** Where the badge is, in this view's own pixels: left, top, right, bottom. */
    private val goal = RectF()

    /** [before] is the colour the bar had; [badge] finds the page's badge, [landed] gives it its new name. */
    fun play(before: Int, badge: () -> View?, landed: () -> Unit) {
        clock?.cancel()
        from = before
        this.badge = badge
        land = landed
        landedAt = -1f
        time = 0f
        clock =
            ValueAnimator.ofFloat(0f, END).apply {
                duration = (END * 1000).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    time = it.animatedValue as Float
                    step()
                }
                start()
            }
        invalidate()
    }

    /** The bar keeps the colour it had until [play]. */
    fun hold(before: Int) {
        from = before
        time = 0f
        invalidate()
    }

    private fun step() {
        val tag = badge()
        if (tag != null && tag.width > 0) {
            // Its place, not its shake: a scaled view reports its drawn corner.
            val sx = tag.scaleX
            val sy = tag.scaleY
            tag.scaleX = 1f
            tag.scaleY = 1f
            tag.getLocationInWindow(at)
            getLocationInWindow(mine)
            val x = (at[0] - mine[0]).toFloat()
            val y = (at[1] - mine[1]).toFloat()
            goal.set(x, y, x + tag.width, y + tag.height)
            tag.scaleX = sx
            tag.scaleY = sy
        }
        val since = time - landing()
        if (landedAt < 0 && since >= 0) {
            landedAt = time
            land?.invoke()
            land = null
        }
        badge()?.let { wobble(it, if (landedAt < 0) -1f else time - landedAt) }
        if (time >= END) rest()
        invalidate()
    }

    private fun rest() {
        time = -1f
        clock = null
        land?.invoke()
        land = null
        badge()?.let { wobble(it, -1f) }
        invalidate()
    }

    /** When the wave's front reaches the badge's height, in seconds. */
    private fun leaving(): Float {
        val mid = height / 2f
        val far = mid + 60 * dp
        return WAVE * (abs(mid - goal.centerY()) / far).coerceIn(0f, 1f)
    }

    private fun landing() = leaving() + FLIGHT

    override fun onDetachedFromWindow() {
        clock?.cancel()
        if (time >= 0) rest()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val t = time
        if (t < 0) return bar(canvas, color, 0f, 0f)
        val mid = height / 2f
        val front = minOf(1f, t / WAVE) * (mid + 60 * dp)
        val swell = if (t < FADED) 14 * dp * (1 - t / FADED) else 0f
        // Outside the front the old colour, inside it the new one.
        canvas.save()
        if (front > 0) {
            if (android.os.Build.VERSION.SDK_INT >= 26) canvas.clipOutRect(0f, mid - front, width.toFloat(), mid + front)
        }
        bar(canvas, from, front, swell)
        canvas.restore()
        if (front > 0) {
            canvas.save()
            canvas.clipRect(0f, mid - front, width.toFloat(), mid + front)
            bar(canvas, color, front, swell)
            canvas.restore()
        }
        drop(canvas, t)
    }

    /** The bar and its glow, bulging by [swell] at [front] from the middle. */
    private fun bar(canvas: Canvas, c: Int, front: Float, swell: Float) {
        val w = 6 * dp
        val h = height.toFloat()
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = c
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.color = android.graphics.Color.WHITE
        paint.shader =
            glows.getOrPut(c) {
                LinearGradient(
                    w, 0f, GLOW * dp, 0f,
                    intArrayOf(c and 0xFFFFFF or (0x99 shl 24), c and 0xFFFFFF or (0x2E shl 24), c and 0xFFFFFF),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
        canvas.drawRect(w, 0f, GLOW * dp, h, paint)
        paint.shader = null
        if (swell <= 0.5f) return
        val mid = h / 2
        val spread = 22 * dp
        for ((out, alpha) in HALO) {
            path.rewind()
            path.moveTo(0f, 0f)
            var y = 0f
            val step = 4 * dp
            while (y <= h + step) {
                val d = (abs(y - mid) - front) / spread
                val bump = if (abs(d) < 3) exp(-d * d) else 0f
                path.lineTo(w + swell * bump + out * dp * bump, y)
                y += step
            }
            path.lineTo(0f, y)
            path.close()
            paint.color = c and 0xFFFFFF or (alpha shl 24)
            canvas.drawPath(path, paint)
        }
    }

    /** The drop on its way to the badge, then the ring it makes there. */
    private fun drop(canvas: Canvas, t: Float) {
        if (goal.isEmpty) return
        val start = leaving()
        val y = goal.centerY()
        val k = (t - start) / FLIGHT
        if (k > 0f && k < 1f && landedAt < 0) {
            val x0 = 6 * dp
            val x = x0 + (goal.left + 6 * dp - x0) * k * k
            val r = 7 * dp
            val tail = sin(k * Math.PI.toFloat()) * 34 * dp
            path.rewind()
            path.moveTo(x - tail, y)
            path.quadTo(x, y - r * 1.3f, x, y - r)
            oval.set(x - r, y - r, x + r, y + r)
            path.arcTo(oval, -90f, 180f)
            path.quadTo(x, y + r * 1.3f, x - tail, y)
            path.close()
            paint.color = color
            canvas.drawPath(path, paint)
        }
        val a = if (landedAt < 0) -1f else t - landedAt
        if (a >= 0f && a < 0.45f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.color = color and 0xFFFFFF or (((1 - a / 0.45f) * 180).toInt() shl 24)
            val wide = goal.width() / 2 + a * 40 * dp
            val tall = goal.height() / 2 + 1 * dp + a * 26 * dp
            oval.set(goal.centerX() - wide, y - tall, goal.centerX() + wide, y + tall)
            canvas.drawOval(oval, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private companion object {
        /** How wide the glow is, the bar included, in dp. */
        const val GLOW = 22f

        /** Seconds: the wave's run to the ends, the swell's fade, the drop's flight, the whole show. */
        const val WAVE = 0.7f
        const val FADED = 1.1f
        const val FLIGHT = 0.3f
        const val END = 1.8f

        val HALO = arrayOf(9 to 0x29, 4 to 0x40, 0 to 0xFF)
    }
}
