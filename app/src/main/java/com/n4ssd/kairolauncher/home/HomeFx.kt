package com.n4ssd.kairolauncher.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.view.View
import android.view.ViewGroup
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.icons.snapshot
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Three effects of the home screen, each with its own setting, all still when Android's animations are off: the wave
 * from a tap on an empty spot, the rings when the charger is plugged in, and an icon removed from home going to dust.
 */

private fun MainActivity.plays(key: String) = looks.on(key) && ValueAnimator.areAnimatorsEnabled()

private fun run(ms: Long, done: () -> Unit, frame: (Float) -> Unit): ValueAnimator =
    ValueAnimator.ofFloat(0f, ms.toFloat()).apply {
        duration = ms
        interpolator = null
        addUpdateListener { frame(it.animatedValue as Float) }
        addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = done()
            },
        )
        start()
    }

/** A layer over home for one effect: it takes no touch and removes itself when its [ms] are over. */
private fun MainActivity.layer(ms: Long, draw: (Canvas, Float) -> Unit) {
    var at = 0f
    val v =
        object : View(this) {
            override fun onDraw(canvas: Canvas) = draw(canvas, at)
        }
    root.addView(v, ViewGroup.LayoutParams(-1, -1))
    run(ms, { root.post { root.removeView(v) } }) {
        at = it
        v.invalidate()
    }
}

private var wave: ValueAnimator? = null

private class Waved(val view: View, val ux: Float, val uy: Float, val delay: Float) {
    val tx = view.translationX
    val ty = view.translationY
    val sx = view.scaleX
    val sy = view.scaleY

    fun push(amount: Float, reach: Float) {
        view.translationX = tx + ux * amount * reach
        view.translationY = ty + uy * amount * reach
        view.scaleX = sx * (1 + amount * 0.14f)
        view.scaleY = sy * (1 + amount * 0.14f)
    }
}

/** A tap on an empty spot of home at ([x], [y]) of the root: the icons around give way as a wave passes. */
fun MainActivity.tapWave(x: Float, y: Float) {
    if (!plays("tapWave")) return
    wave?.cancel() // puts every icon back before they are measured again
    val origin = IntArray(2).also { root.getLocationInWindow(it) }
    val at = IntArray(2)
    val views =
        listOf(workspace, dock).flatMap { pager ->
            val page = pager.getChildAt(pager.current) as? ViewGroup ?: return@flatMap emptyList()
            (0 until page.childCount).map { page.getChildAt(it) }
        }
    val waved =
        views.map { v ->
            v.getLocationInWindow(at)
            val dx = at[0] - origin[0] + v.width / 2f - x
            val dy = at[1] - origin[1] + v.height / 2f - y
            val d = hypot(dx, dy).coerceAtLeast(1f)
            Waved(v, dx / d, dy / d, d / (900 * dp) * 1000)
        }
    if (waved.isEmpty()) return
    val pulse = 420f
    val total = waved.maxOf { it.delay } + pulse
    wave =
        run(total.toLong(), { waved.forEach { it.push(0f, 0f) } }) { t ->
            for (w in waved) {
                val p = ((t - w.delay) / pulse).coerceIn(0f, 1f)
                // Out, a smaller way back past rest, then still.
                w.push((sin(p * 2 * PI) * (1 - p)).toFloat(), 14 * dp)
            }
        }
}

/** The charger was plugged in while home shows: rings of light rise from the bottom edge, with the battery's level. */
fun MainActivity.chargeWave() {
    if (!plays("chargeWave") || drawerOrNull?.touchState.let { it != null && it != HomeShows.HOME }) return
    val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val label = if (scale > 0 && level >= 0) "⚡ ${level * 100 / scale} %" else "⚡"
    val green = 0x50FFBE
    val ring = Paint(Paint.ANTI_ALIAS_FLAG)
    val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    val words =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = -1
            textSize = 18 * dp
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    layer(2600) { c, t ->
        val w = c.width.toFloat()
        val h = c.height.toFloat()
        val reach = hypot(w / 2, h)
        for (k in 0..2) {
            val p = (t - k * 260) / 1500
            if (p <= 0f || p >= 1f) continue
            val r = reach * (0.08f + 0.92f * (1 - (1 - p) * (1 - p)))
            val glow = (150 * (1 - p)).toInt()
            ring.shader =
                RadialGradient(
                    w / 2,
                    h,
                    r,
                    intArrayOf(green, green, glow shl 24 or green, green),
                    floatArrayOf(0f, 0.8f, 0.93f, 1f),
                    Shader.TileMode.CLAMP,
                )
            c.drawCircle(w / 2, h, r, ring)
        }
        // The pill rises in, stays, and fades.
        val show = min(min(t / 300, (2600 - t) / 400), 1f).coerceAtLeast(0f)
        pill.color = (190 * show).toInt() shl 24 or 0x141E28
        words.alpha = (255 * show).toInt()
        val half = words.measureText(label) / 2 + 26 * dp
        val y = h - 200 * dp + 30 * dp * (1 - show)
        c.drawRoundRect(w / 2 - half, y - 24 * dp, w / 2 + half, y + 24 * dp, 24 * dp, 24 * dp, pill)
        c.drawText(label, w / 2, y - (words.ascent() + words.descent()) / 2, words)
    }
}

private class Mote(val src: Rect, val x: Float, val y: Float, val vx: Float, val vy: Float, val delay: Float)

/** [view], about to leave home, breaks into dust where it stood, swept from left to right. */
fun MainActivity.dust(view: View) {
    // A dragged icon is hidden itself: only its page has to be on screen.
    if (!plays("removeDust") || view.width <= 0 || view.height <= 0) return
    if ((view.parent as? View)?.isShown != true) return
    // Icons live on the GPU alone: photographed as a window draws them, then copied to where pixels can be read. A
    // picture that can't be taken only means no dust.
    val bitmap =
        runCatching {
                val shot = snapshot(view.width, view.height) { view.draw(it) }
                if (shot.config != Bitmap.Config.HARDWARE) shot else shot.copy(Bitmap.Config.ARGB_8888, false)
            }
            .getOrNull() ?: return
    val origin = IntArray(2).also { root.getLocationInWindow(it) }
    val at = IntArray(2).also { view.getLocationInWindow(it) }
    val left = (at[0] - origin[0]).toFloat()
    val top = (at[1] - origin[1]).toFloat()
    val cell = (5 * dp).toInt().coerceAtLeast(2)
    val motes = ArrayList<Mote>()
    for (y in 0 until bitmap.height step cell) {
        for (x in 0 until bitmap.width step cell) {
            val src = Rect(x, y, min(x + cell, bitmap.width), min(y + cell, bitmap.height))
            // Empty corners of the cell make no dust.
            if (bitmap.getPixel(src.centerX(), src.centerY()) ushr 24 == 0) continue
            motes +=
                Mote(
                    src,
                    left + x,
                    top + y,
                    (20 + Random.nextFloat() * 90) * dp,
                    (Random.nextFloat() * 130 - 95) * dp,
                    x.toFloat() / bitmap.width * 280 + Random.nextFloat() * 90,
                )
        }
    }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val dst = RectF()
    layer(1100) { c, t ->
        for (m in motes) {
            val p = ((t - m.delay) / 700).coerceIn(0f, 1f)
            if (p >= 1f) continue
            val size = m.src.width() * (1 - 0.7f * p)
            val x = m.x + m.vx * p * p
            val y = m.y + m.vy * p * p
            dst.set(x, y, x + size, y + size)
            paint.alpha = (255 * (1 - p)).toInt()
            c.drawBitmap(bitmap, m.src, dst, paint)
        }
    }
}
