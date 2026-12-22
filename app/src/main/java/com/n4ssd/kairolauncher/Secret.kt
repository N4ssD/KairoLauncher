package com.n4ssd.kairolauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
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
        layers[a] = SecretLayer(a).also { it.begin() }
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
 * One screen's share of the secret. Whatever small picture is on show (an icon, a tile, a widget, a folder) comes loose
 * and falls: the real view itself is moved, so it keeps drawing exactly as it does, only boxes that stack, bounce
 * softly off the edges of their page and each other, and squash a little on impact. Text never falls: it disappears
 * while the secret lasts. A thing falls inside its own page, so when a page is swiped away what fell stays with it.
 * The screen keeps working (touches go where the things now are), and what appears later is picked up by the next
 * look. Everything is put back when the secret ends.
 */
class SecretLayer(private val a: Activity) {
    private class Piece(val view: View, val room: View, val w: Float, val h: Float, val bx: Float, val by: Float) {
        var x = bx
        var y = by
        var vx = (Math.random().toFloat() - 0.5f) * 60
        var vy = -Math.random().toFloat() * 40
        var rot = 0f
        var qx = 0f
        var qy = 0f
        var fx = 0f
        var fy = 0f
        var fromX = 0f
        var fromY = 0f
        var fromRot = 0f
        val was = floatArrayOf(view.translationX, view.translationY, view.rotation, view.scaleX, view.scaleY)
    }

    private val decor = a.window.decorView as ViewGroup
    private val d = a.resources.displayMetrics.density
    private val pieces = ArrayList<Piece>()
    private val taken = IdentityHashMap<View, Piece>()
    private val bared = IdentityHashMap<View, Drawable>()
    private val hidden = IdentityHashMap<View, Float>()
    private val unclipped = IdentityHashMap<ViewGroup, Boolean>()
    private val worlds = IdentityHashMap<View, FloatArray>()
    private val here = IntArray(2)
    private val there = IntArray(2)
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
                if (homing < 0) step(dt)
                else if ((now - homing) / 1e9f >= HOME) return release()
                else glide((now - homing) / 1e9f / HOME)
                apply()
                decor.postOnAnimation(this)
            }
        }

    private val look =
        object : Runnable {
            override fun run() {
                if (!running || homing >= 0) return
                runCatching { scan() }
                decor.postDelayed(this, 250)
            }
        }

    fun begin() {
        decor.post(look)
        decor.postOnAnimation(tick)
    }

    /** The page a thing falls in: the nearest parent as big as a screen (the window's content when there is none). */
    private fun roomOf(v: View, sw: Float, sh: Float): View {
        var p = v.parent as? View
        while (p != null && p !== decor) {
            if (p.width / d >= sw * 0.9f && p.height / d >= sh * 0.5f) return p
            p = p.parent as? View
        }
        return decor.findViewById(android.R.id.content) ?: decor
    }

    /** Small and without any text: an icon, a tile, a folder, a dot. Widgets count whatever they hold. */
    private fun isPiece(v: View, sw: Float, sh: Float): Boolean {
        if (v is AppWidgetHostView) return true
        val w = v.width / d
        val h = v.height / d
        if (min(w, h) < 2f) return false
        if (w >= sw * 0.9f && h >= sh * 0.5f) return false
        if (v !is ViewGroup) return true
        return h <= 150f && v.childCount > 0 && !hasText(v)
    }

    private fun hasText(v: View): Boolean {
        if (v is TextView) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (hasText(v.getChildAt(i))) return true
        return false
    }

    private fun scan() {
        val sw = decor.width / d
        val sh = decor.height / d
        // Things whose place in their page changed (a list that scrolled and reused them) let go.
        for (p in pieces.toList()) {
            val v = p.view
            val moved =
                !v.isAttachedToWindow || run {
                    v.getLocationOnScreen(here)
                    p.room.getLocationOnScreen(there)
                    abs((here[0] - there[0] + v.width / 2f - v.translationX) / d - p.bx) > 6 ||
                        abs((here[1] - there[1] + v.height / 2f - v.translationY) / d - p.by) > 6
                }
            if (moved) drop(p)
        }
        if (pieces.size < MAX) look(decor, sw, sh)
    }

    private fun look(v: View, sw: Float, sh: Float) {
        if (taken.containsKey(v) || !v.isShown || v.width <= 0 || v.height <= 0 || pieces.size >= MAX) return
        if (v.id == android.R.id.statusBarBackground || v.id == android.R.id.navigationBarBackground) return
        if (v.alpha <= 0.01f) return
        if (v is TextView) {
            hidden[v] = v.alpha
            v.alpha = 0f
            return
        }
        if (isPiece(v, sw, sh)) return take(v, sw, sh)
        if (v !is ViewGroup) return
        val bg = v.background
        if (bg != null && !(v.width / d >= sw * 0.9f && v.height / d >= sh * 0.5f) && !bared.containsKey(v)) {
            bared[v] = bg
            v.background = null
        }
        for (i in 0 until v.childCount) look(v.getChildAt(i), sw, sh)
    }

    private fun take(v: View, sw: Float, sh: Float) {
        val room = roomOf(v, sw, sh)
        v.getLocationOnScreen(here)
        room.getLocationOnScreen(there)
        val p =
            Piece(
                v,
                room,
                v.width / d,
                v.height / d,
                (here[0] - there[0] + v.width / 2f - v.translationX) / d,
                (here[1] - there[1] + v.height / 2f - v.translationY) / d,
            )
        // Free to leave its cell and its page's bounds.
        var up = v.parent as? ViewGroup
        while (up != null) {
            if (!unclipped.containsKey(up)) {
                unclipped[up] = up.clipChildren
                up.clipChildren = false
            }
            up = up.parent as? ViewGroup
        }
        pieces += p
        taken[v] = p
    }

    /** [p] goes back to its place at once and is no longer ours. */
    private fun drop(p: Piece) {
        put(p)
        pieces.remove(p)
        taken.remove(p.view)
    }

    private fun put(p: Piece) {
        p.view.translationX = p.was[0]
        p.view.translationY = p.was[1]
        p.view.rotation = p.was[2]
        p.view.scaleX = p.was[3]
        p.view.scaleY = p.was[4]
    }

    @Suppress("DEPRECATION")
    private fun gravity() = SecretMode.gravity((a.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation)

    /** The part of each page that is on screen, in the page's own dp: sides are the page's, top and floor the window's. */
    private fun worldsNow() {
        decor.getLocationOnScreen(here)
        worlds.clear()
        for (p in pieces) {
            if (worlds.containsKey(p.room)) continue
            p.room.getLocationOnScreen(there)
            worlds[p.room] = floatArrayOf(0f, (here[1] - there[1]) / d, p.room.width / d, (here[1] + decor.height - there[1]) / d)
        }
    }

    private fun step(dt: Float) {
        worldsNow()
        val (gx, gy) = gravity()
        val sub = 4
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
                    if (p.room !== q.room) continue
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
                    val e = min(0.25f, o / 30f)
                    if (horizontal) {
                        p.qx = max(p.qx, e)
                        q.qx = p.qx
                    } else {
                        p.qy = max(p.qy, e)
                        q.qy = p.qy
                    }
                }
            for (p in pieces) {
                val w = worlds[p.room] ?: continue
                p.vx = (p.vx + p.fx * s) * 0.9992f
                p.vy = (p.vy + p.fy * s) * 0.9992f
                p.x += p.vx * s
                p.y += p.vy * s
                val hw = p.w / 2
                val hh = p.h / 2
                if (p.x < w[0] + hw) {
                    p.x = w[0] + hw
                    p.qx = max(p.qx, min(0.25f, abs(p.vx) / 900f))
                    p.vx = abs(p.vx) * EDGE
                }
                if (p.x > w[2] - hw) {
                    p.x = w[2] - hw
                    p.qx = max(p.qx, min(0.25f, abs(p.vx) / 900f))
                    p.vx = -abs(p.vx) * EDGE
                }
                if (p.y < w[1] + hh) {
                    p.y = w[1] + hh
                    p.vy = abs(p.vy) * EDGE
                }
                if (p.y > w[3] - hh) {
                    p.y = w[3] - hh
                    p.qy = max(p.qy, min(0.25f, abs(p.vy) / 900f))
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
            p.x = p.fromX + (p.bx - p.fromX) * e
            p.y = p.fromY + (p.by - p.fromY) * e
            p.rot = p.fromRot * (1 - e)
            p.qx = 0f
            p.qy = 0f
        }
    }

    private fun apply() {
        for (p in pieces) {
            val v = p.view
            v.translationX = (p.x - p.bx) * d
            v.translationY = (p.y - p.by) * d
            v.rotation = p.rot
            v.scaleX = 1 - p.qx + p.qy
            v.scaleY = 1 - p.qy + p.qx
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

    /** Puts the real screen back at once and ends this layer. */
    fun release() {
        if (!running) return
        running = false
        decor.removeCallbacks(look)
        decor.removeCallbacks(tick)
        pieces.forEach { put(it) }
        pieces.clear()
        taken.clear()
        hidden.forEach { (v, alpha) -> v.alpha = alpha }
        hidden.clear()
        bared.forEach { (v, bg) -> v.background = bg }
        bared.clear()
        unclipped.forEach { (g, c) -> g.clipChildren = c }
        unclipped.clear()
    }

    companion object {
        const val G = 450f
        private const val K = 6000f
        private const val C = 60f
        private const val EDGE = 0.55f
        private const val HOME = 0.9f
        private const val MAX = 120
    }
}
