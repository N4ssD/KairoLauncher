package com.n4ssd.kairolauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The secret behind the logo in settings. Once it is on, it stays on everywhere in Kairo, screen after screen, until a
 * volume key ends it: whatever is on show comes loose and falls toward the bottom of the phone (its accelerometer),
 * bouncing softly like marshmallows. See [SecretLayer] for how a screen falls.
 */
object SecretMode : SensorEventListener {
    var active = false
        private set

    private var ax = 0f
    private var ay = SensorManager.GRAVITY_EARTH
    private var sensors: SensorManager? = null
    private val layers = HashMap<Activity, SecretLayer>()

    /** Turns the secret on, and drops the screen of [a] at once. */
    fun start(a: Activity) {
        if (active) return
        active = true
        sensors = a.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        attach(a)
    }

    /** A screen that comes to the front while the secret is on falls too. */
    fun attach(a: Activity) {
        if (!active || a.isFinishing || a.isDestroyed || layers.containsKey(a)) return
        layers[a] = SecretLayer(a).also { (a.window.decorView as ViewGroup).addView(it, ViewGroup.LayoutParams(-1, -1)) }
    }

    /** A screen leaves the front: what had come loose is put back at once. */
    fun detach(a: Activity) {
        layers.remove(a)?.release()
    }

    /** Ends the secret: every piece glides back to its place. */
    fun stop() {
        if (!active) return
        active = false
        sensors?.unregisterListener(this)
        val all = layers.values.toList()
        layers.clear()
        all.forEach { it.comeHome() }
    }

    /** Gravity in screen axes (dp/s²) for a display turned by [rotation]; the accelerometer reads the opposite. */
    fun gravity(rotation: Int): Pair<Float, Float> {
        val (x, y) =
            when (rotation) {
                Surface.ROTATION_90 -> ay to -ax
                Surface.ROTATION_180 -> -ax to -ay
                Surface.ROTATION_270 -> -ay to ax
                else -> ax to ay
            }
        val k = SecretLayer.G / SensorManager.GRAVITY_EARTH
        return -x * k to y * k
    }

    override fun onSensorChanged(e: SensorEvent) {
        ax += (e.values[0] - ax) * 0.25f
        ay += (e.values[1] - ay) * 0.25f
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
}

/**
 * One screen's share of the secret, a view over the whole window. It takes whatever small thing is on show (an icon, a
 * row of a menu, a widget) as a picture, hides the real one, and lets the picture fall: boxes that stack, bounce softly
 * off the edges and each other, and squash a little on impact. The real screen keeps working underneath (touches pass
 * through), and what appears later (a drawer opening, a page swiped to) is picked up by the next look. Cards and
 * panels lose their background so nothing is left behind. Everything is put back when the secret ends.
 */
class SecretLayer(private val a: Activity) : View(a) {
    private class Piece(val view: View, val bmp: Bitmap, val w: Float, val h: Float, val spot: IntArray) {
        var x = 0f
        var y = 0f
        var homeX = 0f
        var homeY = 0f
        var vx = 0f
        var vy = 0f
        var rot = 0f
        var qx = 0f
        var qy = 0f
        var fx = 0f
        var fy = 0f
        var fromX = 0f
        var fromY = 0f
        var fromRot = 0f
        var loose = false
    }

    private val d = resources.displayMetrics.density
    private val pieces = ArrayList<Piece>()
    private val taken = IdentityHashMap<View, Piece>()
    private val bared = IdentityHashMap<View, Drawable>()
    private val hidden = IdentityHashMap<View, Float>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val own = IntArray(2)
    private var last = 0L
    private var homing = -1L
    private var running = true

    private val tick =
        object : Runnable {
            override fun run() {
                if (!running) return
                val now = System.nanoTime()
                val dt = if (last == 0L) 0.016f else min(0.033f, (now - last) / 1e9f)
                last = now
                if (homing < 0) step(dt) else if ((now - homing) / 1e9f >= HOME) return finish()
                else glide((now - homing) / 1e9f / HOME)
                invalidate()
                postOnAnimation(this)
            }
        }

    private val look =
        object : Runnable {
            override fun run() {
                if (!running || homing >= 0) return
                runCatching { scan() }
                postDelayed(this, 250)
            }
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(look)
        postOnAnimation(tick)
    }

    override fun onTouchEvent(ev: android.view.MotionEvent) = false

    private fun isPiece(v: View, sw: Float, sh: Float): Boolean {
        if (v is AppWidgetHostView) return true
        val w = v.width / d
        val h = v.height / d
        if (min(w, h) < 2f) return false
        // A background that covers the screen stays where it is.
        if (w >= sw * 0.9f && h >= sh * 0.5f) return false
        if (v !is ViewGroup) return true
        return h <= 150f && v.childCount > 0
    }

    private fun scan() {
        val sw = width / d
        val sh = height / d
        getLocationOnScreen(own)
        // Pieces whose view moved or went (a list scrolled, a page left) let go: the picture goes on falling.
        val loc = IntArray(2)
        for (p in pieces.toList()) {
            if (p.loose) continue
            val v = p.view
            v.getLocationOnScreen(loc)
            if (!v.isAttachedToWindow || abs(loc[0] - p.spot[0]) > 6 * d || abs(loc[1] - p.spot[1]) > 6 * d) {
                p.loose = true
                restore(v)
                taken.remove(v)
            }
        }
        if (pieces.size < MAX) look(a.window.decorView, sw, sh, loc)
    }

    private fun look(v: View, sw: Float, sh: Float, loc: IntArray) {
        if (v === this || taken.containsKey(v) || !v.isShown || v.width <= 0 || v.height <= 0) return
        if (v.id == android.R.id.statusBarBackground || v.id == android.R.id.navigationBarBackground) return
        if (v.alpha <= 0.01f || pieces.size >= MAX) return
        if (isPiece(v, sw, sh)) return take(v, loc)
        if (v !is ViewGroup) return
        val bg = v.background
        if (bg != null && !(v.width / d >= sw * 0.9f && v.height / d >= sh * 0.5f) && !bared.containsKey(v)) {
            bared[v] = bg
            v.background = null
        }
        for (i in 0 until v.childCount) look(v.getChildAt(i), sw, sh, loc)
    }

    private fun take(v: View, loc: IntArray) {
        val bmp = runCatching { Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
        runCatching { v.draw(Canvas(bmp)) }.onFailure { return }
        v.getLocationOnScreen(loc)
        val p = Piece(v, bmp, v.width / d, v.height / d, loc.copyOf())
        p.x = (loc[0] - own[0] + v.width / 2f) / d
        p.y = (loc[1] - own[1] + v.height / 2f) / d
        p.homeX = p.x
        p.homeY = p.y
        p.vx = (Math.random().toFloat() - 0.5f) * 60
        p.vy = -Math.random().toFloat() * 40
        pieces += p
        taken[v] = p
        if (!hidden.containsKey(v)) hidden[v] = v.alpha
        v.alpha = 0f
    }

    private fun restore(v: View) {
        hidden.remove(v)?.let { v.alpha = it }
    }

    @Suppress("DEPRECATION")
    private fun gravity() = SecretMode.gravity((a.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation)

    private fun step(dt: Float) {
        val w = width / d
        val h = height / d
        val (gx, gy) = gravity()
        val sub = 3
        val s = dt / sub
        for (n in 0 until sub) {
            for (p in pieces) {
                p.fx = gx
                p.fy = gy
            }
            for (i in pieces.indices)
                for (j in i + 1 until pieces.size) {
                    val p = pieces[i]
                    val q = pieces[j]
                    val ox = (p.w + q.w) / 2 - abs(q.x - p.x)
                    val oy = (p.h + q.h) / 2 - abs(q.y - p.y)
                    if (ox <= 0 || oy <= 0) continue
                    val horizontal = ox < oy
                    val nx = if (horizontal) (if (q.x > p.x) 1f else -1f) else 0f
                    val ny = if (horizontal) 0f else (if (q.y > p.y) 1f else -1f)
                    val o = if (horizontal) ox else oy
                    val f = max(0f, K * o - C * ((q.vx - p.vx) * nx + (q.vy - p.vy) * ny))
                    p.fx -= nx * f
                    p.fy -= ny * f
                    q.fx += nx * f
                    q.fy += ny * f
                    val e = min(0.3f, o / 28f)
                    if (horizontal) {
                        p.qx = max(p.qx, e)
                        q.qx = p.qx
                    } else {
                        p.qy = max(p.qy, e)
                        q.qy = p.qy
                    }
                }
            for (p in pieces) {
                p.vx = (p.vx + p.fx * s) * 0.9992f
                p.vy = (p.vy + p.fy * s) * 0.9992f
                p.x += p.vx * s
                p.y += p.vy * s
                val hw = p.w / 2
                val hh = p.h / 2
                if (p.x < hw) {
                    p.x = hw
                    p.qx = max(p.qx, min(0.3f, abs(p.vx) / 900f))
                    p.vx = abs(p.vx) * EDGE
                }
                if (p.x > w - hw) {
                    p.x = w - hw
                    p.qx = max(p.qx, min(0.3f, abs(p.vx) / 900f))
                    p.vx = -abs(p.vx) * EDGE
                }
                if (p.y < hh) {
                    p.y = hh
                    p.vy = abs(p.vy) * EDGE
                }
                if (p.y > h - hh) {
                    p.y = h - hh
                    p.qy = max(p.qy, min(0.3f, abs(p.vy) / 900f))
                    p.vy = -abs(p.vy) * EDGE
                    p.vx *= 0.98f
                }
            }
        }
        val calm = 0.92f.pow(dt * 60)
        for (p in pieces) {
            p.qx *= calm
            p.qy *= calm
            p.rot += (p.vx * 0.004f - p.rot) * 0.05f
        }
    }

    private fun glide(t: Float) {
        val e = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
        for (p in pieces) {
            p.x = p.fromX + (p.homeX - p.fromX) * e
            p.y = p.fromY + (p.homeY - p.fromY) * e
            p.rot = p.fromRot * (1 - e)
            p.qx = 0f
            p.qy = 0f
        }
    }

    override fun onDraw(canvas: Canvas) {
        for (p in pieces) {
            canvas.save()
            canvas.translate(p.x * d, p.y * d)
            canvas.rotate(p.rot)
            canvas.scale(1 - p.qx + p.qy, 1 - p.qy + p.qx)
            canvas.drawBitmap(p.bmp, -p.bmp.width / 2f, -p.bmp.height / 2f, paint)
            canvas.restore()
        }
    }

    /** The secret is over: every piece glides back to where it was, then the real screen is put back. */
    fun comeHome() {
        if (!running || homing >= 0) return
        homing = System.nanoTime()
        for (p in pieces) {
            p.fromX = p.x
            p.fromY = p.y
            p.fromRot = p.rot
        }
    }

    private fun finish() {
        release()
    }

    /** Puts the real screen back at once and removes the layer. */
    fun release() {
        if (!running) return
        running = false
        removeCallbacks(look)
        removeCallbacks(tick)
        hidden.forEach { (v, alpha) -> v.alpha = alpha }
        hidden.clear()
        bared.forEach { (v, bg) -> v.background = bg }
        bared.clear()
        pieces.forEach { it.bmp.recycle() }
        pieces.clear()
        taken.clear()
        (parent as? ViewGroup)?.removeView(this)
    }

    companion object {
        const val G = 450f
        private const val K = 900f
        private const val C = 9f
        private const val EDGE = 0.55f
        private const val HOME = 0.9f
        private const val MAX = 120
    }
}
