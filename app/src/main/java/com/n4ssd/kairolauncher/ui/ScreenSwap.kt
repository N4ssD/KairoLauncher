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
import kotlin.math.atan2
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
 * height a drop leaves the bar for the badge, which takes its new name as the drop lands; a second drop then falls
 * from the badge to the search button, which takes the colour as it is hit. Nothing runs at rest, and touches go through
 * it.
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
    private var button: () -> View? = { null }
    private var turn: ((Float) -> Unit)? = null
    private var knock: () -> Unit = {}
    private var hitAt = -1f
    /** Whether the drop found the button on screen: it only shakes if it did. */
    private var struck = false
    private var glows = HashMap<Int, LinearGradient>()
    private val at = IntArray(2)
    private val mine = IntArray(2)

    /** Where the badge is, in this view's own pixels: left, top, right, bottom. */
    private val goal = RectF()

    /** Where the search button's visible drop is, the same way. */
    private val foot = RectF()

    /**
     * [before] is the colour the bar had; [badge] finds the page's badge, [landed] gives it its new name. [button] finds
     * the page's search button, [turned] gives it the new colour, from 0 to 1. [hit] is called as each drop lands.
     */
    fun play(
        before: Int,
        badge: () -> View?,
        landed: () -> Unit,
        button: () -> View?,
        turned: (Float) -> Unit,
        hit: () -> Unit,
    ) {
        clock?.cancel()
        from = before
        this.badge = badge
        land = landed
        this.button = button
        turn = turned
        knock = hit
        landedAt = -1f
        hitAt = -1f
        struck = false
        goal.setEmpty()
        foot.setEmpty()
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
        badge()?.takeIf { it.width > 0 }?.let { place(it, goal) }
        val since = time - landing()
        if (landedAt < 0 && since >= 0) {
            landedAt = time
            land?.invoke()
            land = null
            // Only for a drop that was seen.
            if (!goal.isEmpty) knock()
        }
        badge()?.let { wobble(it, if (landedAt < 0) -1f else time - landedAt) }
        if (landedAt >= 0) fallOnButton()
        if (time >= END) rest()
        invalidate()
    }

    /** Puts [v]'s place into [into]: its place, not its shake, as a scaled view reports its drawn corner. */
    private fun place(v: View, into: RectF) {
        val sx = v.scaleX
        val sy = v.scaleY
        v.scaleX = 1f
        v.scaleY = 1f
        v.getLocationInWindow(at)
        getLocationInWindow(mine)
        val x = (at[0] - mine[0]).toFloat()
        val y = (at[1] - mine[1]).toFloat()
        into.set(x, y, x + v.width, y + v.height)
        v.scaleX = sx
        v.scaleY = sy
    }

    /** The second drop: from the badge down to the search button. */
    private fun fallOnButton() {
        val v = button()
        if (hitAt < 0) {
            val k = (time - landedAt - PAUSE) / FALL
            val there = v != null && v.isShown && v.width > 0
            if (there) {
                place(v!!, foot)
                foot.inset(6 * dp, 6 * dp)
            }
            if (k < 0 || (there && k < 1)) return
            struck = there
            // Nothing to fall on (the search is open): the colour is there at once.
            hitAt = if (there) time else time - SPREAD
            if (there) knock()
        }
        turn?.invoke(((time - hitAt) / SPREAD).coerceIn(0f, 1f))
        if (struck) v?.let { wobble(it, time - hitAt) }
    }

    private fun rest() {
        time = -1f
        clock = null
        land?.invoke()
        land = null
        badge()?.let { wobble(it, -1f) }
        turn?.invoke(1f)
        turn = null
        button()?.let { wobble(it, -1f) }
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
        fall(canvas, t)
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
            tear(canvas, x0 + (goal.left + 6 * dp - x0) * k * k, y, 0f, k)
        }
        if (landedAt >= 0) ring(canvas, goal, t - landedAt)
    }

    /** The drop from the badge to the search button, on a curve that ends straight down, then its ring. */
    private fun fall(canvas: Canvas, t: Float) {
        if (landedAt < 0 || foot.isEmpty || button()?.isShown != true) return
        if (hitAt >= 0) {
            if (struck) ring(canvas, foot, t - hitAt)
            return
        }
        val k = (t - landedAt - PAUSE) / FALL
        if (k <= 0f) return
        val e = k * k
        val u = 1 - e
        val x0 = goal.centerX()
        val y0 = goal.bottom
        val x1 = foot.centerX()
        val y1 = foot.top + 4 * dp
        val cy = y0 + 30 * dp
        val x = u * u * x0 + 2 * u * e * x1 + e * e * x1
        val y = u * u * y0 + 2 * u * e * cy + e * e * y1
        val angle = atan2(u * (cy - y0) + e * (y1 - cy), u * (x1 - x0))
        tear(canvas, x, y, Math.toDegrees(angle.toDouble()).toFloat(), k)
    }

    /** A drop at ([x], [y]) heading [angle] degrees, its tail longest half-way ([k], 0 to 1). */
    private fun tear(canvas: Canvas, x: Float, y: Float, angle: Float, k: Float) {
        val r = 7 * dp
        val tail = sin(k * Math.PI.toFloat()) * 34 * dp
        path.rewind()
        path.moveTo(-tail, 0f)
        path.quadTo(0f, -r * 1.3f, 0f, -r)
        oval.set(-r, -r, r, r)
        path.arcTo(oval, -90f, 180f)
        path.quadTo(0f, r * 1.3f, -tail, 0f)
        path.close()
        paint.color = color
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(angle)
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    /** The ring a drop makes round [box], [a] seconds after hitting it. */
    private fun ring(canvas: Canvas, box: RectF, a: Float) {
        if (a < 0f || a >= 0.45f) return
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.color = color and 0xFFFFFF or (((1 - a / 0.45f) * 180).toInt() shl 24)
        val wide = box.width() / 2 + a * 40 * dp
        val tall = box.height() / 2 + 1 * dp + a * 26 * dp
        oval.set(box.centerX() - wide, box.centerY() - tall, box.centerX() + wide, box.centerY() + tall)
        canvas.drawOval(oval, paint)
        paint.style = Paint.Style.FILL
    }

    private companion object {
        /** How wide the glow is, the bar included, in dp. */
        const val GLOW = 22f

        /**
         * Seconds: the wave's run to the ends, the swell's fade, the first drop's flight, the badge's pause before the
         * second, its fall, the colour's spread over the button, the whole show.
         */
        const val WAVE = 0.7f
        const val FADED = 1.1f
        const val FLIGHT = 0.3f
        const val PAUSE = 0.35f
        const val FALL = 0.42f
        const val SPREAD = 0.22f
        const val END = 2.6f

        val HALO = arrayOf(9 to 0x29, 4 to 0x40, 0 to 0xFF)
    }
}
