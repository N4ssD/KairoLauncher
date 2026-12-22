package com.n4ssd.kairolauncher.icons

import android.view.Choreographer
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.hypot

/** One icon's liquid skin: a grid of points, each a small spring that the finger pulls on ([LiquidFx]). */
class LiquidMesh {
    val ox = FloatArray(POINTS)
    val oy = FloatArray(POINTS)
    val vx = FloatArray(POINTS)
    val vy = FloatArray(POINTS)
    /** The mesh's points as the canvas wants them, filled in as the icon is drawn. */
    val verts = FloatArray(POINTS * 2)
    internal val sx = FloatArray(POINTS)
    internal val sy = FloatArray(POINTS)

    companion object {
        /** Cells per side: 8 x 8 bends an icon's edge smoothly and costs little to draw. */
        const val N = 8
        const val POINTS = (N + 1) * (N + 1)
    }
}

/**
 * The liquid effect (Settings > Visual effects): where a finger moves over home, the icons near it stretch towards it
 * as if their edge were a membrane, and spring back when it leaves. It runs only while a finger is down or an icon is
 * still settling, one frame callback at a time, so at rest it costs nothing; it is off in battery saver and with
 * animations off.
 */
object LiquidFx : Choreographer.FrameCallback {
    /** The icons as pictures for the mesh, by drawable and size: made once, as a window draws them (see [pictureOf]). */
    private data class Key(val icon: android.graphics.drawable.Drawable, val s: Int)

    private val pictures = android.util.LruCache<Key, android.graphics.Bitmap>(48)
    private val failed = HashSet<Key>()

    /** [icon] as a [s] px picture, or null when it isn't made yet (it is, at most one a frame, see [prepare]). */
    fun cached(icon: android.graphics.drawable.Drawable, s: Int): android.graphics.Bitmap? = pictures.get(Key(icon, s))

    /**
     * Makes [img]'s picture now. Hardware icons (Android 15+) can't be drawn on a bitmap's own canvas, which left the
     * icon blank while it was stretched, so it goes through the renderer a window uses (see [snapshot]).
     */
    fun prepare(img: IconImage): Boolean {
        val s = minOf(img.width, img.height)
        val icon = img.icon
        val key = Key(icon, s)
        if (s <= 0 || key in failed) return false
        if (pictures.get(key) != null) return true
        val old = android.graphics.Rect(icon.bounds)
        val bmp =
            runCatching {
                    snapshot(s, s) {
                        icon.setBounds(0, 0, s, s)
                        icon.draw(it)
                    }
                }
                .getOrNull()
        icon.bounds = old
        if (bmp == null) failed += key else pictures.put(key, bmp)
        return bmp != null
    }

    /** The setting, read when home comes back to the front. */
    var enabled = false

    private val images = ArrayList<IconImage>()
    private var fx = 0f
    private var fy = 0f
    private var touching = false
    private var running = false
    private var last = 0L
    private val at = IntArray(2)

    fun register(i: IconImage) {
        images += i
    }

    fun unregister(i: IconImage) {
        images -= i
        i.liquid = null
    }

    /** Every touch on home, before it is dispatched; [free] is false while something else owns the finger (a drag). */
    fun touch(ev: MotionEvent, free: Boolean, canRun: Boolean) {
        if (!enabled) return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_MOVE -> {
                touching = free && canRun
                if (touching) {
                    fx = ev.rawX
                    fy = ev.rawY
                    start()
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> touching = false
        }
    }

    /**
     * An impact on [img]'s edge from the direction ([dirX], [dirY]) (a folder icon as the apps arrive in it): the side
     * facing that way is dented inward, then the membrane springs back and trembles. Works whatever the setting says.
     */
    fun poke(img: IconImage, dirX: Float, dirY: Float) {
        val s = minOf(img.width, img.height)
        if (s <= 0 || !img.isAttachedToWindow) return
        val len = hypot(dirX, dirY).takeIf { it > 1e-3f } ?: return
        if (!prepare(img)) return
        val ux = dirX / len
        val uy = dirY / len
        val m = img.liquid ?: LiquidMesh().also { img.liquid = it }
        val v0 = 380f * img.resources.displayMetrics.density
        val n = LiquidMesh.N
        for (i in 0..n) for (j in 0..n) {
            val p = i * (n + 1) + j
            val facing = ((j / n.toFloat() - 0.5f) * ux + (i / n.toFloat() - 0.5f) * uy) * 2f
            val w = facing.coerceAtLeast(0f)
            m.vx[p] -= ux * v0 * w
            m.vy[p] -= uy * v0 * w
        }
        img.invalidate()
        start()
    }

    private fun start() {
        if (running) return
        running = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val dt = if (last == 0L) 1f / 60f else ((frameTimeNanos - last) / 1e9f).coerceIn(0.001f, 1f / 30f)
        last = frameTimeNanos
        var busy = touching
        var budget = 1 // pictures made this frame: one is a few milliseconds, so a sweep over many icons doesn't stall
        for (img in images) {
            val s = minOf(img.width, img.height)
            var mesh = img.liquid
            if (s <= 0 || !img.isShown) {
                if (mesh != null) img.liquid = null
                continue
            }
            img.getLocationOnScreen(at)
            val dens = img.resources.displayMetrics.density
            val reach = 110f * dens
            val cx = at[0] + img.width / 2f
            val cy = at[1] + img.height / 2f
            val dist = hypot(fx - cx, fy - cy)
            // Ahead of the finger, so the picture is ready when it arrives; an icon without one just isn't stretched.
            if (touching && mesh == null && budget > 0 && dist < reach * 2.2f && cached(img.icon, s) == null) {
                budget--
                prepare(img)
            }
            val near = touching && dist < reach + s * 0.7f && cached(img.icon, s) != null
            if (mesh == null && !near) continue
            if (mesh == null) mesh = LiquidMesh().also { img.liquid = it }
            if (step(mesh, s, cx, cy, dt, touching, reach, dens)) busy = true
            else img.liquid = null
            img.invalidate()
        }
        if (busy) Choreographer.getInstance().postFrameCallback(this)
        else {
            running = false
            last = 0L
        }
    }

    /** One step of the springs; false once the icon is back at rest. */
    private fun step(m: LiquidMesh, s: Int, cx: Float, cy: Float, dt: Float, pull: Boolean, reach: Float, dens: Float): Boolean {
        val n = LiquidMesh.N
        val k = 200f
        val c = 8f
        val strength = 5200f * dens
        val cap = 0.7f * s
        for (i in 0..n) for (j in 0..n) {
            val p = i * (n + 1) + j
            val bx = (j / n.toFloat() - 0.5f) * s
            val by = (i / n.toFloat() - 0.5f) * s
            var ax = -k * m.ox[p] - c * m.vx[p]
            var ay = -k * m.oy[p] - c * m.vy[p]
            if (pull) {
                val dx = fx - (cx + bx + m.ox[p])
                val dy = fy - (cy + by + m.oy[p])
                val d = hypot(dx, dy) + 1e-3f
                val w = (1f - d / reach).coerceAtLeast(0f)
                val f = w * w * strength
                ax += dx / d * f
                ay += dy / d * f
            }
            m.vx[p] += ax * dt
            m.vy[p] += ay * dt
            m.ox[p] += m.vx[p] * dt
            m.oy[p] += m.vy[p] * dt
            val len = hypot(m.ox[p], m.oy[p])
            if (len > cap) {
                m.ox[p] *= cap / len
                m.oy[p] *= cap / len
            }
        }
        // The membrane's tension: each point leans on its neighbours, so the edge bends instead of tearing.
        var moving = false
        for (i in 0..n) for (j in 0..n) {
            val p = i * (n + 1) + j
            val up = (maxOf(i - 1, 0)) * (n + 1) + j
            val down = (minOf(i + 1, n)) * (n + 1) + j
            val left = i * (n + 1) + maxOf(j - 1, 0)
            val right = i * (n + 1) + minOf(j + 1, n)
            m.sx[p] = 0.5f * m.ox[p] + 0.125f * (m.ox[up] + m.ox[down] + m.ox[left] + m.ox[right])
            m.sy[p] = 0.5f * m.oy[p] + 0.125f * (m.oy[up] + m.oy[down] + m.oy[left] + m.oy[right])
        }
        for (p in 0 until LiquidMesh.POINTS) {
            m.ox[p] = m.sx[p]
            m.oy[p] = m.sy[p]
            if (abs(m.ox[p]) > 0.4f || abs(m.oy[p]) > 0.4f || abs(m.vx[p]) > 3f || abs(m.vy[p]) > 3f) moving = true
        }
        return moving || pull
    }
}
