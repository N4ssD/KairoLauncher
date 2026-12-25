package com.n4ssd.kairolauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.app.ActivityManager
import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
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
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.n4ssd.kairolauncher.icons.IconImage
import com.n4ssd.kairolauncher.ui.EdgeSoft
import com.n4ssd.kairolauncher.ui.LogoView
import com.n4ssd.kairolauncher.ui.PressDrop
import com.n4ssd.kairolauncher.ui.VIOLET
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
 * volume key ends it: whatever holds words dissolves into lights, and the icons come loose and fall like drops toward
 * the bottom of the phone (its accelerometer). See [SecretLayer] for how a screen falls.
 *
 * It is made to hand the phone to a child: screens can be swiped and icons thrown about, but no tap and no hold reaches
 * anything, nothing is launched, and home asks Android to pin it, so that nothing else can be got to.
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
    /** Home asked to be pinned once in this run of the secret: a "no thanks" is not asked again. */
    private var pinAsked = false

    /** Turns the secret on, and drops the screen of [a] at once. */
    fun start(a: Activity) {
        if (active) return
        leaving.forEach { it.release() }
        leaving.clear()
        active = true
        pinAsked = false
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

    /**
     * Home, in front with the secret on, asks Android to pin it (screen pinning). Only home: pinned settings could never
     * be left, being a task of their own.
     */
    fun pin(home: Activity) {
        if (!active || pinAsked || pinState(home) != ActivityManager.LOCK_TASK_MODE_NONE) return
        // Refused when the window isn't the one in front yet: asked again at the next focus.
        pinAsked = runCatching { home.startLockTask() }.isSuccess
    }

    private fun pinState(a: Activity) = (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).lockTaskModeState

    /** Ends the secret: every piece glides back to its place, and the screen is unpinned from [a]. */
    fun stop(a: Activity) {
        if (!active) return
        active = false
        if (pinState(a) == ActivityManager.LOCK_TASK_MODE_PINNED) runCatching { a.stopLockTask() }
        sensors?.unregisterListener(this)
        val all = layers.values.toList()
        layers.clear()
        leaving.clear()
        leaving.addAll(all)
        all.forEach { it.comeHome() }
    }

    /** A finger on a fallen thing takes it; true when the secret keeps the touch for itself. */
    fun touch(a: Activity, ev: MotionEvent) = active && layers[a]?.touch(ev) == true

    /** After the screen has had [ev]: whatever it was about to do on lifting the finger is called off. */
    fun after(a: Activity, ev: MotionEvent) {
        if (active && ev.actionMasked == MotionEvent.ACTION_UP) a.window.decorView.cancelPendingInputEvents()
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
 * One screen's share of the secret. Everything that isn't an icon dissolves, one after the other from the top: a card, a
 * pill or a widget fades into lights that rise, a word goes with it. Only the icons are left, and they come loose as
 * drops: the real view itself is moved, so it keeps drawing exactly as it does, stretched as it falls, squashed as it
 * lands. A hard landing splashes and makes its neighbours jump; on a tilted phone they roll. A fallen icon can be caught
 * and thrown, and a tap, there or anywhere else, only sends a wave through the icons: nothing opens. A swipe still turns
 * pages and scrolls. A shake sends everything flying, and what appears later is picked up by the next look. When the
 * secret ends the icons hop back one after the other and the lights come down to make again what had dissolved.
 */
class SecretLayer(private val a: Activity) {
    private class Piece(
        val view: View,
        val room: View,
        val surface: View,
        val w: Float,
        val h: Float,
        val bx: Float,
        val by: Float,
        /** Seconds before it lets go of its place. */
        var wait: Float,
        /** Its own colour, for the splash; none when it has none to speak of. */
        val color: Int?,
    ) {
        val r = (w + h) / 4
        var x = bx
        var y = by
        var vx = 0f
        var vy = 0f
        var rot = 0f
        /** How squashed, and how fast that is changing: a jelly's spring. */
        var q = 0f
        var qv = 0f
        /** How much of a drop it is, from 0 to 1. */
        var stretch = 0f
        var fromX = 0f
        var fromY = 0f
        var fromRot = 0f
        var delay = 0f
        var held = false
        val was = floatArrayOf(view.translationX, view.translationY, view.rotation, view.scaleX, view.scaleY)
    }

    /**
     * What isn't an icon and dissolves at [at] seconds: all of it ([whole]), or only its background when icons sit on it.
     * [rect] is where it was, in dp of the window.
     */
    private class Bubble(val view: View, val whole: Boolean, val rect: RectF, val at: Float, val sparks: Boolean) {
        var popped = false
        var restored = false
        var background: Drawable? = null
        var backgroundAlpha = 255
        val padding = intArrayOf(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
        /** How much of it still shows, from 1 to 0 while it dissolves and back up when it returns. */
        var shows = 1f
        /** When the lights have made it again, in seconds since the secret ended. */
        var backAt = 0f
    }

    /** How a container cut off its children before the secret freed them. */
    private class Clip(val children: Boolean, val padding: Boolean, val outline: Boolean, val fadeV: Boolean, val fadeH: Boolean, val over: Int)

    private val decor = a.window.decorView as ViewGroup
    private val d = a.resources.displayMetrics.density
    private val sparks = SecretSparks(a)
    private val pieces = ArrayList<Piece>()
    private val taken = IdentityHashMap<View, Piece>()
    private val bubbles = IdentityHashMap<View, Bubble>()
    private val unclipped = IdentityHashMap<ViewGroup, Clip>()
    private val worlds = IdentityHashMap<View, FloatArray>()
    private val here = IntArray(2)
    private val there = IntArray(2)
    private val seen = Rect()
    private var last = 0L
    private var born = 0L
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
    /** A finger down that has not moved yet: a tap or a hold in the making. */
    private var tapping = false
    /** The rest of this touch was called off. */
    private var swallow = false
    private var holdOff: Runnable? = null
    private val slop = ViewConfiguration.get(a).scaledTouchSlop

    private val tick =
        object : Runnable {
            override fun run() {
                if (!running) return
                val now = System.nanoTime()
                val dt = if (last == 0L) 0.016f else min(0.033f, (now - last) / 1e9f)
                last = now
                if (homing < 0) {
                    step(dt)
                    apply()
                    sparks.step(dt, gravity().first)
                } else {
                    val t = (now - homing) / 1e9f
                    if (t >= homeTime) return release()
                    glide(t)
                    restore(dt, t)
                    apply()
                    sparks.gather(dt, t)
                }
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
        born = System.nanoTime()
        decor.addView(sparks, ViewGroup.LayoutParams(-1, -1))
        decor.post(look)
        decor.postOnAnimation(tick)
    }

    private fun age() = (System.nanoTime() - born) / 1e9f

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

    private fun hasText(v: View): Boolean {
        if (v is TextView) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (hasText(v.getChildAt(i))) return true
        return false
    }

    private fun hasIcon(v: View): Boolean {
        if (isIcon(v)) return true
        if (v is ViewGroup) for (i in 0 until v.childCount) if (hasIcon(v.getChildAt(i))) return true
        return false
    }

    /**
     * What stays and falls: an app's or a folder's icon, the logo, a sign and its tile, a round button that only shows a
     * sign. Never a switch, a bar or anything with words.
     */
    private fun isIcon(v: View): Boolean {
        val w = v.width / d
        val h = v.height / d
        if (v is IconImage || v is LogoView) return min(w, h) >= 4f
        if (max(w, h) > SMALL || min(w, h) < 16f || w / h !in 0.75f..1.34f) return false
        return when (v) {
            is ImageView -> v.drawable != null
            is ViewGroup -> v.background != null && !hasText(v) && (0 until v.childCount).any { isIcon(v.getChildAt(it)) }
            is TextView -> false
            else -> v.isClickable && v.background != null
        }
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
        // Cards settling as a page scrolls would move the fallen icons with them, past the floor: they rest meanwhile.
        settle(decor, true)
        // Whatever is put on the window later stays under the lights.
        if (decor.indexOfChild(sparks) < decor.childCount - 1) sparks.bringToFront()
        for (i in 0 until decor.childCount) look(decor.getChildAt(i), sw, sh, null)
    }

    private fun settle(v: View, calm: Boolean) {
        if (v is EdgeSoft) v.calm(calm)
        else if (v is ViewGroup) for (i in 0 until v.childCount) settle(v.getChildAt(i), calm)
    }

    /** Sorts [v] out: an icon falls, the rest dissolves. [under] is what it is part of that dissolves, if any. */
    private fun look(v: View, sw: Float, sh: Float, under: Bubble?) {
        if (v === sparks || taken.containsKey(v) || v.width <= 0 || v.height <= 0) return
        if (v.id == android.R.id.statusBarBackground || v.id == android.R.id.navigationBarBackground) return
        val known = bubbles[v]
        if (known != null) again(known)
        if (!v.isShown || v.alpha <= 0.01f) return
        if (known != null) {
            if (!known.whole && v is ViewGroup) for (i in 0 until v.childCount) look(v.getChildAt(i), sw, sh, known)
            return
        }
        if (isIcon(v)) return take(v, sw, sh)
        // As big as the screen: a page or what is behind it, never one to dissolve.
        val page = v.width / d >= sw * 0.9f && v.height / d >= sh * 0.5f
        if (v !is ViewGroup) {
            // A bare spacer draws nothing to dissolve.
            if (!page && !(v.javaClass == View::class.java && v.background == null)) dissolve(v, true, sh, under)
            return
        }
        val small = !page && v.height / d < sh * 0.4f
        if (v is AppWidgetHostView || small && !hasIcon(v) && (v.background != null || hasText(v))) {
            dissolve(v, true, sh, under)
            return
        }
        val mine = if (!page && v.background != null) dissolve(v, false, sh, under) else under
        for (i in 0 until v.childCount) look(v.getChildAt(i), sw, sh, mine)
    }

    private fun dissolve(v: View, whole: Boolean, sh: Float, under: Bubble?): Bubble {
        v.getLocationInWindow(here)
        val x = here[0] / d
        val y = here[1] / d
        val at = under?.at ?: if (age() < FIRST_LOOK) (y / sh).coerceIn(0f, 1f) * CASCADE else age()
        val onScreen = v.getGlobalVisibleRect(seen)
        // What is inside a dissolving thing goes with it, without lights of its own.
        val b = Bubble(v, whole, RectF(x, y, x + v.width / d, y + v.height / d), at, under == null && onScreen)
        bubbles[v] = b
        // Off screen there is nothing to see go.
        if (!onScreen) {
            b.shows = 0f
            pop(b)
        }
        return b
    }

    /** [b] starts to dissolve: its lights rise as it fades. */
    private fun pop(b: Bubble) {
        b.popped = true
        if (!b.whole) {
            b.background = b.view.background?.mutate()
            b.backgroundAlpha = b.background?.alpha ?: 255
        }
        if (b.sparks) sparks.dissolve(b.rect)
        if (b.shows <= 0f) gone(b) else shade(b)
    }

    /** Shows [b] as far faded as it is. */
    private fun shade(b: Bubble) {
        if (!b.whole) b.background?.alpha = (b.backgroundAlpha * b.shows).toInt()
        else if (Build.VERSION.SDK_INT >= 29) b.view.transitionAlpha = b.shows
    }

    /** Faded right out: taken away, itself put back as it was for the day it returns. */
    private fun gone(b: Bubble) {
        if (b.whole) {
            b.view.visibility = View.INVISIBLE
        } else {
            b.view.background = null
            b.background?.alpha = b.backgroundAlpha
        }
        if (b.whole && Build.VERSION.SDK_INT >= 29) b.view.transitionAlpha = 1f
    }

    /** The app brought back something already dissolved: it goes again, without lights. */
    private fun again(b: Bubble) {
        if (!b.popped || b.restored || b.shows > 0f) return
        if (b.whole) {
            if (b.view.visibility == View.VISIBLE) b.view.visibility = View.INVISIBLE
        } else if (b.view.background != null) {
            b.background = b.view.background
            b.view.background = null
        }
    }

    /** [b] is on the screen again, faded as far as [Bubble.shows] says. */
    private fun putBack(b: Bubble) {
        if (b.restored) return
        b.restored = true
        if (!b.popped) return
        if (b.whole) {
            if (b.view.visibility == View.INVISIBLE) b.view.visibility = View.VISIBLE
        } else {
            // Always the case but for a background the app has put there since.
            if (b.view.background == null) b.view.background = b.background
            b.view.setPadding(b.padding[0], b.padding[1], b.padding[2], b.padding[3])
        }
        shade(b)
    }

    private fun take(v: View, sw: Float, sh: Float) {
        if (pieces.size >= MAX || !v.getGlobalVisibleRect(seen)) return
        val room = roomOf(v, sw, sh)
        val (x, y) = place(v, room)
        v.getLocationInWindow(here)
        // From the top down, each just after what was around it has dissolved.
        val wait = DROPS + if (age() < FIRST_LOOK) (here[1] / d / sh).coerceIn(0f, 1f) * CASCADE else 0f
        val p = Piece(v, room, surfaceOf(room), v.width / d, v.height / d, x, y, wait, colourOf(v))
        // Free to leave its cell and its page's bounds.
        var up = v.parent as? ViewGroup
        while (up != null) {
            if (!unclipped.containsKey(up)) {
                unclipped[up] =
                    Clip(up.clipChildren, up.clipToPadding, up.clipToOutline, up.isVerticalFadingEdgeEnabled, up.isHorizontalFadingEdgeEnabled, up.overScrollMode)
                up.clipChildren = false
                up.clipToPadding = false
                up.clipToOutline = false
                // A list's faded edges would rub out what falls through them: an invisible bar near the bottom.
                up.isVerticalFadingEdgeEnabled = false
                up.isHorizontalFadingEdgeEnabled = false
                // A list's stretch at its end is cut to the list, fallen icons and all.
                up.overScrollMode = View.OVER_SCROLL_NEVER
                up.invalidate()
            }
            up = up.parent as? ViewGroup
        }
        pieces += p
        taken[v] = p
    }

    /** An app icon's main colour, the logo's violet, a sign's tile. */
    private fun colourOf(v: View): Int? =
        when (v) {
            is IconImage -> runCatching { v.iconColor() or (0xFF shl 24) }.getOrNull()
            is LogoView -> VIOLET.accent
            else -> (v.background as? GradientDrawable)?.color?.defaultColor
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
     * One frame: what is due dissolves, the icons that have let go move under gravity, then whatever overlaps is pushed
     * apart at once and only then bounces, so nothing passes through anything however high the pile or fast the fall.
     * The bigger of two moves the less.
     */
    private fun step(dt: Float) {
        val now = age()
        for (b in bubbles.values) {
            if (!b.popped && now >= b.at) pop(b)
            if (b.popped && b.shows > 0f) {
                b.shows = (b.shows - dt / DISSOLVE).coerceAtLeast(0f)
                if (b.shows <= 0f) gone(b) else shade(b)
            }
        }
        worldsNow()
        val (gx, gy) = gravity()
        for (p in pieces) if (p.wait > 0) {
            p.wait -= dt
            // It draws itself out into a drop before it lets go.
            p.stretch = (1 - p.wait / ANTICIPATE).coerceIn(0f, 1f)
            // Never quite straight down, or they would stack in a column.
            if (p.wait <= 0) p.vx = (Math.random().toFloat() - 0.5f) * 50
        }
        val s = dt / SUB
        for (n in 0 until SUB) {
            for (p in pieces) {
                if (p.wait > 0) continue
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
                for (p in pieces) if (p.wait <= 0) walls(p)
            }
        }
        for (p in pieces) {
            p.qv += (-250 * p.q - 10 * p.qv) * dt
            p.q = (p.q + p.qv * dt).coerceIn(-0.4f, 0.4f)
            if (p.wait > 0) continue
            val falling = abs(p.vy) > AIRBORNE
            p.stretch = if (falling) (p.vy / 800f).coerceIn(0f, 1f) else p.stretch * 0.82f.pow(dt * 60)
            // Upright as it falls, rolling like a marble once it has something under it.
            if (falling) p.rot += (Math.round(p.rot / 360f) * 360f - p.rot) * 0.12f
            else p.rot += p.vx / p.r * dt * DEGREES
        }
    }

    private fun collide(p: Piece, q: Piece) {
        if (p.surface !== q.surface || p.wait > 0 || q.wait > 0) return
        val wp = worlds[p.room] ?: return
        val wq = worlds[q.room] ?: return
        val dx = q.x + wq[4] - p.x - wp[4]
        val dy = q.y + wq[5] - p.y - wp[5]
        val reach = p.r + q.r
        if (abs(dx) >= reach || abs(dy) >= reach) return
        val apart = hypot(dx, dy)
        val o = reach - apart
        if (o <= 0) return
        val nx = if (apart > 0.01f) dx / apart else 0f
        val ny = if (apart > 0.01f) dy / apart else 1f
        val pa = p.r * p.r
        val qa = q.r * q.r
        // What the finger holds does not give way.
        val mine = if (p.held) 0f else if (q.held) 1f else qa / (pa + qa)
        val theirs = 1 - mine
        p.x -= nx * o * mine
        p.y -= ny * o * mine
        q.x += nx * o * theirs
        q.y += ny * o * theirs
        val closing = (p.vx - q.vx) * nx + (p.vy - q.vy) * ny
        if (closing <= 0) return
        // A gentle touch settles; a real knock bounces and shakes both.
        val push = closing * (if (closing > SETTLE) 1 + EDGE else 1f)
        p.vx -= nx * push * mine
        p.vy -= ny * push * mine
        q.vx += nx * push * theirs
        q.vy += ny * push * theirs
        if (closing > KNOCK && shows(p.view)) knock()
        if (closing > HARD) {
            p.qv += 2
            q.qv += 2
        }
    }

    private fun walls(p: Piece) {
        val w = worlds[p.room] ?: return
        val r = p.r
        if (p.x < w[0] + r || p.x > w[2] - r) {
            val left = p.x < w[0] + r
            p.x = if (left) w[0] + r else w[2] - r
            val hit = if (left) -p.vx else p.vx
            if (hit > KNOCK && shows(p.view)) knock()
            if (hit > HARD) p.qv += 3
            if (hit > 0) p.vx = if (hit > SETTLE) -p.vx * WALL else 0f
        }
        if (p.y < w[1] + r) {
            p.y = w[1] + r
            if (p.vy < 0) p.vy = -p.vy * WALL
        }
        if (p.y > w[3] - r) {
            p.y = w[3] - r
            val v = p.vy
            if (v > SPLASH) splash(p, v)
            if (v > KNOCK && shows(p.view)) knock()
            if (v > SETTLE) p.vy = -v * EDGE else if (v > 0) p.vy = 0f
            p.vx *= 0.998f
        }
    }

    /** A drop landing hard: it squashes, spatters, and what rests nearby jumps. */
    private fun splash(p: Piece, v: Float) {
        p.qv += min(9f, v / 70)
        val wp = worlds[p.room] ?: return
        // Home's icons go on falling out of sight: nothing of them is drawn over what covers them.
        if (shows(p.view)) sparks.splash(p.x + wp[4], p.y + wp[5] + p.r, p.color ?: VIOLET.shine)
        if (v < JOLT) return
        for (q in pieces) {
            if (q === p || q.wait > 0 || q.held || q.surface !== p.surface || abs(q.vy) > AIRBORNE) continue
            val wq = worlds[q.room] ?: continue
            val dx = q.x + wq[4] - p.x - wp[4]
            val range = p.r + q.r + 30
            val apart = hypot(dx, q.y + wq[5] - p.y - wp[5])
            if (apart >= range) continue
            val f = (1 - apart / range) * v * 0.55f
            q.vy -= f
            q.vx += (if (dx >= 0) 1 else -1) * f * 0.35f
            q.qv += 3
        }
    }

    /** Whether [v] can be seen: home fades right out under the drawer and the page beside it, its icons still there. */
    private fun shows(v: View): Boolean {
        var p: View? = v
        var through = 1f
        while (p != null) {
            if (p.visibility != View.VISIBLE) return false
            through *= p.alpha
            p = p.parent as? View
        }
        return through > 0.5f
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
            if (p.held || p.wait > 0) continue
            p.qv += 4
            val up = 400 + Math.random().toFloat() * 450
            val side = (Math.random().toFloat() - 0.5f) * 600
            p.vx += ux * up - uy * side
            p.vy += uy * up + ux * side
        }
        knock()
    }

    /**
     * Catches and throws fallen icons: a finger down on one takes it, moving carries it, lifting throws it at the
     * finger's speed. Elsewhere the touch goes on to the screen, but it never gets a tap or a hold: those are called
     * off, so that nothing opens. A second finger calls everything off, and a text field gets nothing at all.
     */
    fun touch(ev: MotionEvent): Boolean {
        if (!running || homing >= 0) return false
        val x = ev.x / d
        val y = ev.y / d
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            letGo()
            endTap()
            swallow = false
            worldsNow()
            val p =
                pieces.lastOrNull {
                    val w = worlds[it.room] ?: return@lastOrNull false
                    it.wait <= 0 && shows(it.view) && hypot(it.x + w[4] - x, it.y + w[5] - y) <= it.r
                }
            downX = ev.x
            downY = ev.y
            if (p == null) {
                if (writes(decor, ev.x.toInt(), ev.y.toInt())) {
                    swallow = true
                    return true
                }
                tapping = true
                holdOff(ev)
                return false
            }
            val w = worlds[p.room] ?: return false
            grabbed = p
            p.held = true
            grabDx = p.x + w[4] - x
            grabDy = p.y + w[5] - y
            dragged = false
            speed = VelocityTracker.obtain().also { it.addMovement(ev) }
            return true
        }
        val p = grabbed
        if (p == null) return pass(ev)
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
                val tapped = !dragged
                letGo()
                if (tapped) {
                    wave(x, y)
                    p.qv += 5
                }
            }
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        return true
    }

    /** A touch that isn't on an icon; true when the screen must not have this part of it. */
    private fun pass(ev: MotionEvent): Boolean {
        if (swallow) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (hypot(ev.x - downX, ev.y - downY) > slop) endTap()
            MotionEvent.ACTION_POINTER_DOWN -> {
                endTap()
                swallow = true
                callOff(ev)
                return true
            }
            MotionEvent.ACTION_CANCEL -> endTap()
            MotionEvent.ACTION_UP -> {
                val tap = tapping
                endTap()
                if (!tap) return false
                wave(ev.x / d, ev.y / d)
                callOff(ev)
                return true
            }
        }
        return false
    }

    /** Whether a text field is under ([x], [y]), in window pixels. */
    private fun writes(v: View, x: Int, y: Int): Boolean {
        if (!v.isShown) return false
        if (v is EditText) return v.getGlobalVisibleRect(seen) && seen.contains(x, y)
        if (v is ViewGroup) for (i in 0 until v.childCount) if (writes(v.getChildAt(i), x, y)) return true
        return false
    }

    /** A finger that stays put is called off before the screen takes it for a long press. */
    private fun holdOff(down: MotionEvent) {
        val kept = MotionEvent.obtain(down)
        holdOff =
            Runnable {
                holdOff = null
                swallow = true
                tapping = false
                callOff(kept)
                kept.recycle()
            }
                .also { decor.postDelayed(it, ViewConfiguration.getLongPressTimeout() * 2L / 3) }
    }

    private fun callOff(ev: MotionEvent) {
        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
        // A button pressed flat by this finger comes back up with it.
        (a as? KairoActivity)?.let { PressDrop.touch(decor, cancel, it.looks) }
        a.window.superDispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private fun endTap() {
        tapping = false
        holdOff?.let { decor.removeCallbacks(it) }
        holdOff = null
    }

    /** A tap's wave: the icons within reach are pushed away from it. */
    private fun wave(x: Float, y: Float) {
        worldsNow()
        for (p in pieces) {
            val w = worlds[p.room] ?: continue
            if (p.wait > 0 || p.held) continue
            val dx = p.x + w[4] - x
            val dy = p.y + w[5] - y
            val apart = max(1f, hypot(dx, dy))
            if (apart > WAVE) continue
            val f = (1 - apart / WAVE) * 430
            p.vx += dx / apart * f
            p.vy += dy / apart * f - f * 0.5f
            p.qv += 4
        }
        sparks.wave(x, y)
        knock()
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
            p.q = 0f
            p.stretch = 0f
        }
    }

    /** Each dissolved thing fades back in as its lights get there. */
    private fun restore(dt: Float, t: Float) {
        for (b in bubbles.values) {
            if (t < b.backAt) continue
            putBack(b)
            if (b.shows < 1f) {
                b.shows = (b.shows + dt / DISSOLVE).coerceAtMost(1f)
                shade(b)
            }
        }
    }

    private fun apply() {
        for (p in pieces) {
            val v = p.view
            val sx = (1 + p.q * 0.45f) * (1 - 0.17f * p.stretch)
            val sy = (1 - p.q * 0.45f) * (1 + 0.3f * p.stretch)
            // Squashed on the floor, its foot stays on it.
            val floor = worlds[p.room]?.get(3)
            val sink = if (floor != null && p.y > floor - p.r - 3) p.r * (1 - sy) else 0f
            v.translationX = p.was[0] + (p.x - p.bx) * d
            v.translationY = p.was[1] + (p.y - p.by + sink) * d
            v.rotation = p.was[2] + p.rot
            v.scaleX = p.was[3] * sx
            v.scaleY = p.was[4] * sy
        }
    }

    /** The secret is over: every piece glides back to where it was, then the real screen is put back. */
    fun comeHome() {
        if (!running || homing >= 0) return
        homing = System.nanoTime()
        letGo()
        endTap()
        worldsNow()
        // What dissolved and is still where it was is made again by the lights; what had not yet just stays.
        var lastBack = 0f
        for (b in bubbles.values) {
            if (!b.popped) {
                b.restored = true
                continue
            }
            b.view.getLocationInWindow(there)
            val still = abs(there[0] / d - b.rect.left) < 6 && abs(there[1] / d - b.rect.top) < 6
            val leave = GATHER + min(b.at, CASCADE) * 0.5f
            if (b.sparks && still) sparks.gatherTo(b.rect, leave)
            // It fades in under the lights as they arrive, what is inside it together with it.
            b.backAt = leave + SecretSparks.FLIGHT * 0.6f
            lastBack = max(lastBack, b.backAt + DISSOLVE)
        }
        // Top to bottom, left to right, the whole cascade within a little over a second.
        val order = pieces.sortedWith(compareBy({ it.by }, { it.bx }))
        val gap = min(0.05f, 1.1f / max(1, order.size))
        order.forEachIndexed { i, p -> p.delay = i * gap }
        homeTime = max(HOME + gap * order.size, lastBack) + 0.25f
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
        endTap()
        pieces.forEach { put(it) }
        pieces.clear()
        taken.clear()
        bubbles.values.forEach {
            it.shows = 1f
            putBack(it)
            if (it.popped) shade(it)
        }
        bubbles.clear()
        decor.removeView(sparks)
        unclipped.forEach { (g, c) ->
            g.clipChildren = c.children
            g.clipToPadding = c.padding
            g.clipToOutline = c.outline
            g.isVerticalFadingEdgeEnabled = c.fadeV
            g.isHorizontalFadingEdgeEnabled = c.fadeH
            g.overScrollMode = c.over
            g.invalidate()
        }
        unclipped.clear()
        settle(decor, false)
    }

    companion object {
        const val G = 700f
        private const val SUB = 4
        private const val PASSES = 3
        /** How much of its speed a drop keeps off the floor or a neighbour, and off a wall. */
        private const val EDGE = 0.22f
        private const val WALL = 0.45f
        /** Slower than this (dp/s) a contact just comes to rest. */
        private const val SETTLE = 45f
        private const val AIRBORNE = 90f
        private const val HARD = 150f
        private const val SPLASH = 170f
        private const val JOLT = 260f
        private const val HOME = 0.6f
        private const val HOP = 26f
        private const val KNOCK = 520f
        private const val FLING = 1800f
        private const val MAX = 120
        private const val SMALL = 96f
        /** How long a card takes to fade into its lights, and back. */
        private const val DISSOLVE = 0.2f
        /** What dissolves goes down the screen in this many seconds, each icon letting go [DROPS] after its turn. */
        private const val CASCADE = 0.7f
        private const val DROPS = 0.32f
        private const val ANTICIPATE = 0.28f
        private const val FIRST_LOOK = 0.2f
        /** When the lights set off back, once the secret has ended. */
        private const val GATHER = 0.4f
        private const val WAVE = 110f
        private const val DEGREES = 57.3f
    }
}
