package com.n4ssd.kairolauncher.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * The secret behind the logo: the user's app icons rain over the page like marshmallows, fall toward wherever the
 * phone's bottom is (the accelerometer), bounce softly off the edges and each other, squash a little on impact (their
 * own look is untouched), and fade away when [stop] is called (a volume key). Drawn in dp, one unit mass per icon.
 */
class SecretFall(context: Context, faces: List<Drawable>, private val onDone: () -> Unit) : View(context), SensorEventListener {
    private class Body(val face: Drawable, val r: Float) {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var qx = 0f
        var qy = 0f
        var fx = 0f
        var fy = 0f
        var entered = false
    }

    private val d = resources.displayMetrics.density
    private val bodies = faces.map { Body(it, ICON / 2) }
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var gx = 0f
    private var gy = G
    private var last = 0L
    private var fading = -1L
    private var placed = false
    var active = true
        private set

    init {
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        isClickable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (placed || w == 0) return
        placed = true
        val cols = 5
        val step = w / d / cols
        // Start above the screen in a loose grid, so they rain in.
        bodies.forEachIndexed { i, b ->
            b.x = step * (i % cols + 0.5f) + Random.nextFloat() * 8 - 4
            b.y = -ICON - (i / cols) * (ICON + 10) - Random.nextFloat() * 20
            b.vx = (Random.nextFloat() - 0.5f) * 60
            b.vy = Random.nextFloat() * 60
        }
        postOnAnimation(tick)
    }

    /** The device's gravity in screen axes, from the accelerometer (which reads the opposite of gravity). */
    @Suppress("DEPRECATION")
    override fun onSensorChanged(e: SensorEvent) {
        val x = e.values[0]
        val y = e.values[1]
        val (vx, vy) =
            when ((context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation) {
                Surface.ROTATION_90 -> y to -x
                Surface.ROTATION_180 -> -x to -y
                Surface.ROTATION_270 -> -y to x
                else -> x to y
            }
        val k = G / SensorManager.GRAVITY_EARTH
        gx += (-vx * k - gx) * 0.25f
        gy += (vy * k - gy) * 0.25f
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

    private val tick =
        object : Runnable {
            override fun run() {
                if (!active) return
                val now = System.nanoTime()
                val dt = if (last == 0L) 0.016f else min(0.033f, (now - last) / 1e9f)
                last = now
                if (fading < 0) step(dt) else if ((now - fading) / 1e9f > FADE) return finish()
                invalidate()
                postOnAnimation(this)
            }
        }

    private fun step(dt: Float) {
        val w = width / d
        val h = height / d
        val sub = 3
        val s = dt / sub
        for (n in 0 until sub) {
            for (b in bodies) {
                b.fx = gx
                b.fy = gy
            }
            for (i in bodies.indices)
                for (j in i + 1 until bodies.size) {
                    val p = bodies[i]
                    val q = bodies[j]
                    var dx = q.x - p.x
                    var dy = q.y - p.y
                    val dist = hypot(dx, dy)
                    val m = p.r + q.r
                    if (dist < m && dist > 0.01f) {
                        dx /= dist
                        dy /= dist
                        val o = m - dist
                        val f = max(0f, K * o - C * ((q.vx - p.vx) * dx + (q.vy - p.vy) * dy))
                        p.fx -= dx * f
                        p.fy -= dy * f
                        q.fx += dx * f
                        q.fy += dy * f
                        val e = min(0.3f, o / 28f)
                        p.qx = max(p.qx, abs(dx) * e)
                        p.qy = max(p.qy, abs(dy) * e)
                        q.qx = p.qx
                        q.qy = p.qy
                    }
                }
            for (b in bodies) {
                b.vx = (b.vx + b.fx * s) * 0.9992f
                b.vy = (b.vy + b.fy * s) * 0.9992f
                b.x += b.vx * s
                b.y += b.vy * s
                if (b.x < b.r) {
                    b.x = b.r
                    b.qx = max(b.qx, min(0.3f, abs(b.vx) / 900f))
                    b.vx = abs(b.vx) * EDGE
                }
                if (b.x > w - b.r) {
                    b.x = w - b.r
                    b.qx = max(b.qx, min(0.3f, abs(b.vx) / 900f))
                    b.vx = -abs(b.vx) * EDGE
                }
                // Above the screen they are still arriving: the ceiling only holds those that have come in.
                if (b.y >= b.r) b.entered = true
                if (b.entered && b.y < b.r) {
                    b.y = b.r
                    b.qy = max(b.qy, min(0.3f, abs(b.vy) / 900f))
                    b.vy = abs(b.vy) * EDGE
                }
                if (b.y > h - b.r) {
                    b.y = h - b.r
                    b.qy = max(b.qy, min(0.3f, abs(b.vy) / 900f))
                    b.vy = -abs(b.vy) * EDGE
                    b.vx *= 0.99f
                }
            }
        }
        val calm = 0.92f.pow(dt * 60)
        for (b in bodies) {
            b.qx *= calm
            b.qy *= calm
        }
    }

    override fun onDraw(canvas: Canvas) {
        val fade = if (fading < 0) 1f else 1f - ((System.nanoTime() - fading) / 1e9f / FADE).coerceIn(0f, 1f)
        for (b in bodies) {
            val half = (b.r * d).toInt()
            b.face.setBounds(-half, -half, half, half)
            b.face.alpha = (255 * fade).toInt()
            canvas.save()
            canvas.translate(b.x * d, b.y * d)
            canvas.scale(1 - b.qx + b.qy, 1 - b.qy + b.qx)
            b.face.draw(canvas)
            canvas.restore()
        }
    }

    /** Fades the icons out, then removes the view. */
    fun stop() {
        if (!active || fading >= 0) return
        fading = System.nanoTime()
    }

    /** Ends at once, with no fade (the screen is being left). */
    fun finish() {
        if (!active) return
        active = false
        sensors.unregisterListener(this)
        removeCallbacks(tick)
        (parent as? android.view.ViewGroup)?.removeView(this)
        onDone()
    }

    override fun onTouchEvent(ev: MotionEvent) = true

    override fun onDetachedFromWindow() {
        sensors.unregisterListener(this)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val ICON = 46f
        const val G = 500f
        const val K = 1500f
        const val C = 7f
        const val EDGE = 0.62f
        const val FADE = 0.5f
    }
}
