package com.n4ssd.kairolauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import com.n4ssd.kairolauncher.icons.IconImage
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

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
    /** Layers still gliding home after [stop]: a new start puts them back first. */
    private val leaving = ArrayList<SecretLayer>()
    private var shakenAt = 0L

    /** Turns the secret on, and drops the screen of [a] at once. */
    fun start(a: Activity) {
        if (active) return
        leaving.forEach { it.release() }
        leaving.clear()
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
        leaving.clear()
        leaving.addAll(all)
        all.forEach { it.comeHome() }
    }

    /** A finger on a fallen thing takes it; true when the secret keeps the touch for itself. */
    fun touch(a: Activity, ev: MotionEvent) = active && layers[a]?.touch(ev) == true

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
        // A shake: the reading jumps well away from the gravity it has settled on.
        val jolt = hypot(e.values[0] - ax, e.values[1] - ay)
        if (jolt > SHAKE && SystemClock.uptimeMillis() - shakenAt > 400) {
            shakenAt = SystemClock.uptimeMillis()
            layers.values.forEach { it.toss() }
        }
        ax += (e.values[0] - ax) * 0.25f
        ay += (e.values[1] - ay) * 0.25f
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit

    private const val SHAKE = 11f
}

/**
 * One screen's share of the secret. Icons, small tiles and widgets come loose one by one and fall: the real view itself
 * is moved, so it keeps drawing exactly as it does, only boxes that stack, bounce softly off the edges of their page and
 * each other, and squash a little on impact. Text never falls: on home and in the drawer it disappears while the secret
 * lasts, in settings it stays where it is so the menu can still be read. A thing falls inside its own page, so when a
 * page is swiped away what fell stays with it. A fallen thing can be caught and thrown; a tap on it still opens it, and
 * the rest of the screen keeps working. A shake sends everything flying, hard knocks tick under the finger, and what
 * appears later is picked up by the next look. When the secret ends everything hops back home one after the other.
 */
class SecretLayer(private val a: Activity) {
    private class Piece(val view: View, val room: View, val surface: View, val w: Float, val h: Float, val bx: Float, val by: Float) {
        var x = bx
        var y = by
        var vx = (Math.random().toFloat() - 0.5f) * 60
        var vy = -Math.random().toFloat() * 40
        var rot = 0f
        var qx = 0f
        var qy = 0f
        var fromX = 0f
        var fromY = 0f
        var fromRot = 0f
        var delay = 0f
        var held = false
        val was = floatArrayOf(view.translationX, view.translationY, view.rotation, view.scaleX, view.scaleY)
    }

    /** How a container cut off its children before the secret freed them. */
    private class Clip(val children: Boolean, val padding: Boolean, val outline: Boolean, val fadeV: Boolean, val fadeH: Boolean)

    private val menu = a is SettingsActivity
    private val decor = a.window.decorView as ViewGroup
    private val d = a.resources.displayMetrics.density
    private val pieces = ArrayList<Piece>()
    private val taken = IdentityHashMap<View, Piece>()
    private val bared = IdentityHashMap<View, Drawable>()
    private val hidden = IdentityHashMap<View, Float>()
    private val unclipped = IdentityHashMap<ViewGroup, Clip>()
    private val worlds = IdentityHashMap<View, FloatArray>()
    private val here = IntArray(2)
    private val there = IntArray(2)
    private var last = 0L
    private var homing = -1L
    private var running = true
    private var homeTime = 0f
    private var knockedAt = 0L
    private var grabbed: Piece? = null
    private var grabDx = 0f
    private var grabDy = 0f
    private var downX = 0f
    private var downY = 0f
    private var dragged = false
    private var speed: VelocityTracker? = null
    private val slop = ViewConfiguration.get(a).scaledTouchSlop

    private val tick =
        object : Runnable {
            override fun run() {
                if (!running) return
                val now = System.nanoTime()
                val dt = if (last == 0L) 0.016f else min(0.033f, (now - last) / 1e9f)
                last = now
                if (homing < 0) step(dt)
                else {
                    val t = (now - homing) / 1e9f
                    if (t >= homeTime) return release()
                    glide(t)
                }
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

    /**
     * What falls, one by one: an icon, a widget, a small picture, or a small tile with a background and no text. Never a
     * container of several things (the dock is its icons, not one block), a bar, or an empty spacer, which would be an
     * invisible obstacle.
     */
    private fun isPiece(v: View): Boolean {
        if (v is AppWidgetHostView) return true
        val w = v.width / d
        val h = v.height / d
        if (min(w, h) < 4f) return false
        if (v is IconImage) return true
        if (max(w, h) > SMALL) return false
        if (v is ViewGroup) return v.background != null && v.childCount > 0 && !hasText(v)
        return v.javaClass != View::class.java || v.background != null
    }

    private fun hasText(v: View): Boolean {
        if (v is TextView) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (hasText(v.getChildAt(i))) return true
        return false
    }

    /**
     * What a thing can bump into: everything on the same surface. Home's pages and dock are one, so their icons meet;
     * the drawer over them is another, so what fell on home underneath is no hidden obstacle there.
     */
    private fun surfaceOf(room: View): View {
        val home = (a as? MainActivity)?.let { runCatching { it.content }.getOrNull() } ?: return room
        var v: View? = room
        while (v != null) {
            if (v === home) return home
            v = v.parent as? View
        }
        return room
    }

    /** Where [v] is laid out, as the dp of its centre in [room], leaving out what the secret itself does to it. */
    private fun place(v: View, room: View): Pair<Float, Float> {
        var x = v.left + v.width / 2f
        var y = v.top + v.height / 2f
        var p = v.parent as? View
        while (p != null && p !== room) {
            x += p.left + p.translationX - p.scrollX
            y += p.top + p.translationY - p.scrollY
            p = p.parent as? View
        }
        if (p == null) {
            // The fallback room is not above [v] (a window of its own shape): measure on screen instead.
            v.getLocationOnScreen(here)
            room.getLocationOnScreen(there)
            return (here[0] - there[0] + v.width / 2f - v.translationX) / d to
                (here[1] - there[1] + v.height / 2f - v.translationY) / d
        }
        return (x - room.scrollX) / d to (y - room.scrollY) / d
    }

    private fun scan() {
        val sw = decor.width / d
        val sh = decor.height / d
        // Things whose place in their page changed (a list that scrolled and reused them) let go.
        for (p in pieces.toList()) {
            val v = p.view
            val moved =
                !v.isAttachedToWindow || place(v, p.room).let { (x, y) -> abs(x - p.bx) > 6 || abs(y - p.by) > 6 }
            if (moved) drop(p)
        }
        if (pieces.size < MAX) look(decor, sw, sh)
    }

    private fun look(v: View, sw: Float, sh: Float) {
        if (taken.containsKey(v) || !v.isShown || v.width <= 0 || v.height <= 0 || pieces.size >= MAX) return
        if (v.id == android.R.id.statusBarBackground || v.id == android.R.id.navigationBarBackground) return
        if (v.alpha <= 0.01f) return
        if (v is TextView) {
            if (!menu) {
                hidden[v] = v.alpha
                v.alpha = 0f
            }
            return
        }
        if (isPiece(v)) return take(v, sw, sh)
        if (v !is ViewGroup) return
        val bg = v.background
        if (!menu && bg != null && !(v.width / d >= sw * 0.9f && v.height / d >= sh * 0.5f) && !bared.containsKey(v)) {
            bared[v] = bg
            v.background = null
        }
        for (i in 0 until v.childCount) look(v.getChildAt(i), sw, sh)
    }

    private fun take(v: View, sw: Float, sh: Float) {
        val room = roomOf(v, sw, sh)
        val (x, y) = place(v, room)
        val p = Piece(v, room, surfaceOf(room), v.width / d, v.height / d, x, y)
        // Free to leave its cell and its page's bounds.
        var up = v.parent as? ViewGroup
        while (up != null) {
            if (!unclipped.containsKey(up)) {
                unclipped[up] =
                    Clip(up.clipChildren, up.clipToPadding, up.clipToOutline, up.isVerticalFadingEdgeEnabled, up.isHorizontalFadingEdgeEnabled)
                up.clipChildren = false
                up.clipToPadding = false
                up.clipToOutline = false
                // A list's faded edges would rub out what falls through them: an invisible bar near the bottom.
                up.isVerticalFadingEdgeEnabled = false
                up.isHorizontalFadingEdgeEnabled = false
                up.invalidate()
            }
            up = up.parent as? ViewGroup
        }
        pieces += p
        taken[v] = p
    }

    /** [p] goes back to its place at once and is no longer ours. */
    private fun drop(p: Piece) {
        put(p)
        if (grabbed === p) letGo()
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

    /**
     * The part of each page that is on screen, in the page's own dp: sides are the page's, top and floor the window's,
     * inside the status and navigation bars so nothing lands behind them.
     */
    @Suppress("DEPRECATION")
    private fun worldsNow() {
        decor.getLocationOnScreen(here)
        val top = decor.rootWindowInsets?.systemWindowInsetTop ?: 0
        val floor = decor.height - (decor.rootWindowInsets?.systemWindowInsetBottom ?: 0)
        worlds.clear()
        for (p in pieces) {
            if (worlds.containsKey(p.room)) continue
            p.room.getLocationOnScreen(there)
            worlds[p.room] = floatArrayOf(
                    0f,
                    (here[1] + top - there[1]) / d,
                    p.room.width / d,
                    (here[1] + floor - there[1]) / d,
                    (there[0] - here[0]) / d,
                    (there[1] - here[1]) / d,
                )
        }
    }

    /**
     * One frame: everything moves under gravity, then whatever overlaps is pushed apart at once and only then bounces,
     * so nothing passes through anything however high the pile or fast the fall. The bigger of two moves the less.
     */
    private fun step(dt: Float) {
        worldsNow()
        val (gx, gy) = gravity()
        val s = dt / SUB
        for (n in 0 until SUB) {
            for (p in pieces) {
                if (p.held) {
                    p.vx = 0f
                    p.vy = 0f
                    continue
                }
                p.vx = (p.vx + gx * s) * 0.999f
                p.vy = (p.vy + gy * s) * 0.999f
                p.x += p.vx * s
                p.y += p.vy * s
            }
            for (pass in 0 until PASSES) {
                for (i in pieces.indices)
                    for (j in i + 1 until pieces.size) collide(pieces[i], pieces[j])
                for (p in pieces) walls(p)
            }
        }
        val calm = 0.92f.pow(dt * 60)
        for (p in pieces) {
            p.qx *= calm
            p.qy *= calm
            p.rot += (p.vx * 0.004f - p.rot) * 0.05f
        }
    }

    private fun collide(p: Piece, q: Piece) {
        if (p.surface !== q.surface) return
        val wp = worlds[p.room] ?: return
        val wq = worlds[q.room] ?: return
        val dx = q.x + wq[4] - p.x - wp[4]
        val ox = (p.w + q.w) / 2 - abs(dx)
        if (ox <= 0) return
        val dy = q.y + wq[5] - p.y - wp[5]
        val oy = (p.h + q.h) / 2 - abs(dy)
        if (oy <= 0) return
        val flat = ox < oy
        val nx = if (flat) (if (dx >= 0) 1f else -1f) else 0f
        val ny = if (flat) 0f else (if (dy >= 0) 1f else -1f)
        val o = if (flat) ox else oy
        val pa = p.w * p.h
        val qa = q.w * q.h
        // What the finger holds does not give way.
        val mine = if (p.held) 0f else if (q.held) 1f else qa / (pa + qa)
        val theirs = 1 - mine
        p.x -= nx * o * mine
        p.y -= ny * o * mine
        q.x += nx * o * theirs
        q.y += ny * o * theirs
        val closing = (p.vx - q.vx) * nx + (p.vy - q.vy) * ny
        if (closing <= 0) return
        // A gentle touch settles; a real knock bounces and squashes both.
        val push = closing * (if (closing > SETTLE) 1 + EDGE else 1f)
        p.vx -= nx * push * mine
        p.vy -= ny * push * mine
        q.vx += nx * push * theirs
        q.vy += ny * push * theirs
        if (closing > KNOCK) knock()
        if (closing > SETTLE) {
            val e = min(0.25f, closing / 900f)
            if (flat) {
                p.qx = max(p.qx, e)
                q.qx = max(q.qx, e)
            } else {
                p.qy = max(p.qy, e)
                q.qy = max(q.qy, e)
            }
        }
    }

    private fun walls(p: Piece) {
        val w = worlds[p.room] ?: return
        val hw = p.w / 2
        val hh = p.h / 2
        if (p.x < w[0] + hw || p.x > w[2] - hw) {
            val left = p.x < w[0] + hw
            p.x = if (left) w[0] + hw else w[2] - hw
            val hit = if (left) -p.vx else p.vx
            if (hit > KNOCK) knock()
            if (hit > SETTLE) p.qx = max(p.qx, min(0.25f, hit / 900f))
            if (hit > 0) p.vx = if (hit > SETTLE) -p.vx * EDGE else 0f
        }
        if (p.y < w[1] + hh) {
            p.y = w[1] + hh
            if (p.vy < 0) p.vy = -p.vy * EDGE
        }
        if (p.y > w[3] - hh) {
            p.y = w[3] - hh
            if (p.vy > KNOCK) knock()
            if (p.vy > SETTLE) {
                p.qy = max(p.qy, min(0.25f, p.vy / 900f))
                p.vy = -p.vy * EDGE
            } else if (p.vy > 0) p.vy = 0f
            p.vx *= 0.99f
        }
    }

    /** A small tick for a hard knock, not more often than the hand can tell apart. */
    private fun knock() {
        val now = SystemClock.uptimeMillis()
        if (now - knockedAt < 120) return
        knockedAt = now
        decor.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A shake: everything is thrown up, away from wherever down is now. */
    fun toss() {
        if (!running || homing >= 0) return
        val (gx, gy) = gravity()
        val g = hypot(gx, gy)
        val ux = if (g > 1f) -gx / g else 0f
        val uy = if (g > 1f) -gy / g else -1f
        for (p in pieces) {
            if (p.held) continue
            val up = 400 + Math.random().toFloat() * 450
            val side = (Math.random().toFloat() - 0.5f) * 600
            p.vx += ux * up - uy * side
            p.vy += uy * up + ux * side
        }
        knock()
    }

    /**
     * Catches and throws fallen things: a finger down on one takes it, moving carries it, lifting throws it at the
     * finger's speed. A tap that never moved opens it, as it would have. Widgets are left to their own touches.
     */
    fun touch(ev: MotionEvent): Boolean {
        if (!running || homing >= 0) return false
        val x = ev.x / d
        val y = ev.y / d
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            letGo()
            worldsNow()
            val p =
                pieces.lastOrNull {
                    val w = worlds[it.room] ?: return@lastOrNull false
                    it.view !is AppWidgetHostView && it.view.isShown &&
                        // Only what has left its place: a thing still at home is touched as usual.
                        hypot(it.x - it.bx, it.y - it.by) > 12f &&
                        abs(it.x + w[4] - x) <= it.w / 2 && abs(it.y + w[5] - y) <= it.h / 2
                } ?: return false
            val w = worlds[p.room] ?: return false
            grabbed = p
            p.held = true
            grabDx = p.x + w[4] - x
            grabDy = p.y + w[5] - y
            downX = ev.x
            downY = ev.y
            dragged = false
            speed = VelocityTracker.obtain().also { it.addMovement(ev) }
            return true
        }
        val p = grabbed ?: return false
        speed?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (hypot(ev.x - downX, ev.y - downY) > slop) dragged = true
                val w = worlds[p.room] ?: return true
                p.x = x + grabDx - w[4]
                p.y = y + grabDy - w[5]
            }
            MotionEvent.ACTION_UP -> {
                speed?.computeCurrentVelocity(1000)
                p.vx = ((speed?.xVelocity ?: 0f) / d).coerceIn(-FLING, FLING)
                p.vy = ((speed?.yVelocity ?: 0f) / d).coerceIn(-FLING, FLING)
                val tapped = !dragged && ev.eventTime - ev.downTime < ViewConfiguration.getLongPressTimeout()
                letGo()
                if (tapped) {
                    var v: View? = p.view
                    while (v != null && !v.isClickable) v = v.parent as? View
                    v?.performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        return true
    }

    private fun letGo() {
        grabbed?.held = false
        grabbed = null
        speed?.recycle()
        speed = null
    }

    /** Each piece in its turn hops back to its place. [t] is the time since the secret ended. */
    private fun glide(t: Float) {
        for (p in pieces) {
            val k = ((t - p.delay) / HOME).coerceIn(0f, 1f)
            val e = 1 - (1 - k).pow(3)
            p.x = p.fromX + (p.bx - p.fromX) * e
            p.y = p.fromY + (p.by - p.fromY) * e - sin(PI.toFloat() * k) * HOP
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
        letGo()
        // Top to bottom, left to right, the whole cascade within a little over a second.
        val order = pieces.sortedWith(compareBy({ it.by }, { it.bx }))
        val gap = min(0.05f, 1.1f / max(1, order.size))
        order.forEachIndexed { i, p -> p.delay = i * gap }
        homeTime = HOME + gap * order.size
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
        letGo()
        decor.removeCallbacks(look)
        decor.removeCallbacks(tick)
        pieces.forEach { put(it) }
        pieces.clear()
        taken.clear()
        hidden.forEach { (v, alpha) -> v.alpha = alpha }
        hidden.clear()
        bared.forEach { (v, bg) -> v.background = bg }
        bared.clear()
        unclipped.forEach { (g, c) ->
            g.clipChildren = c.children
            g.clipToPadding = c.padding
            g.clipToOutline = c.outline
            g.isVerticalFadingEdgeEnabled = c.fadeV
            g.isHorizontalFadingEdgeEnabled = c.fadeH
            g.invalidate()
        }
        unclipped.clear()
    }

    companion object {
        const val G = 450f
        private const val SUB = 4
        private const val PASSES = 3
        private const val EDGE = 0.5f
        /** Slower than this (dp/s) a contact just comes to rest. */
        private const val SETTLE = 45f
        private const val HOME = 0.6f
        private const val HOP = 26f
        private const val KNOCK = 420f
        private const val FLING = 1800f
        private const val MAX = 120
        private const val SMALL = 96f
    }
}
