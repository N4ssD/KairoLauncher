package com.n4ssd.kairolauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.n4ssd.kairolauncher.ui.CORAL
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.STEEL
import com.n4ssd.kairolauncher.ui.VIOLET
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** A scrap of a burst bubble, in dp of the window: it flutters down, rests, fades, and can fly back where it was. */
internal class Confetto(val hx: Float, val hy: Float, val s: Float, val color: Int) {
    var x = hx
    var y = hy
    var vx = 0f
    var vy = 0f
    var a = random() * 360
    var w = (random() - 0.5f) * 800
    var phase = random() * 6.3f
    var rest = 0f
    var alpha = 1f
    var fromX = 0f
    var fromY = 0f
    /** When it leaves for home, in seconds since the secret ended; never, while it lasts. */
    var leaves = Float.MAX_VALUE
    var home = false
}

private fun random() = Math.random().toFloat()

/**
 * What the secret draws over a screen, above everything and touched by nothing: the confetti of the bubbles that burst,
 * the splash of a drop that lands, the tip of a drop in flight and the wave of a tap.
 */
internal class SecretSparks(context: Context) : View(context) {
    private class Speck(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, val color: Int) {
        var life = 0.55f
    }

    private class Ring(val x: Float, val y: Float, val rx: Float, val color: Int, val max: Float, val round: Boolean) {
        var life = max
    }

    /** A falling thing's pointed top: its centre, half size, how it is stretched and by how much. */
    private class Tip(val x: Float, val y: Float, val h: Float, val sx: Float, val sy: Float, val st: Float, val color: Int)

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = RectF()
    private val confetti = ArrayList<Confetto>()
    private val specks = ArrayList<Speck>()
    private val rings = ArrayList<Ring>()
    private val tips = ArrayList<Tip>()
    private var drew = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Scatters [rect] (dp) into confetti, added to [into] for the way back. */
    fun burst(rect: RectF, into: MutableList<Confetto>) {
        val room = MOST - confetti.size
        if (room <= 0) return
        val n = (rect.width() * rect.height() / 260f).toInt().coerceIn(6, 40).coerceAtMost(room)
        for (i in 0 until n) {
            val c =
                Confetto(
                    rect.left + random() * rect.width(),
                    rect.top + random() * rect.height(),
                    3f + random() * 4f,
                    COLOURS[(random() * COLOURS.size).toInt().coerceAtMost(COLOURS.size - 1)],
                )
            c.vx = (c.hx - rect.centerX()) * 3f + (random() - 0.5f) * 120
            c.vy = (c.hy - rect.centerY()) * 3f - 70 - random() * 140
            confetti += c
            into += c
        }
        rings += Ring(rect.centerX(), rect.centerY(), maxOf(24f, rect.width() / 2), LIGHT, 0.35f, false)
    }

    /** A drop has landed at ([x], [y]). */
    fun splash(x: Float, y: Float, color: Int) {
        rings += Ring(x, y, 32f, color, 0.45f, false)
        for (i in 0 until 4) specks += Speck(x, y - 3, (random() - 0.5f) * 230, -110 - random() * 170, 1.8f + random() * 2.2f, color)
    }

    /** The wave of a tap. */
    fun wave(x: Float, y: Float) {
        rings += Ring(x, y, 100f, Color.WHITE, 0.5f, true)
    }

    fun clearTips() = tips.clear()

    fun tip(x: Float, y: Float, h: Float, sx: Float, sy: Float, st: Float, color: Int) {
        tips += Tip(x, y, h, sx, sy, st, color)
    }

    /** One frame: [gx] leans the confetti with the phone, [floor] and [wide] (dp) are where it stops. */
    fun step(dt: Float, gx: Float, floor: Float, wide: Float) {
        for (c in confetti) {
            if (c.leaves != Float.MAX_VALUE) continue
            if (c.rest > 0) {
                c.rest += dt
                c.alpha = (1 - (c.rest - 1.6f) / 0.8f).coerceIn(0f, 1f)
                continue
            }
            c.vy += 420 * dt
            if (c.vy > 120) c.vy += (120 - c.vy) * 0.12f
            c.vx *= 0.96f.pow(dt * 60)
            c.phase += 9 * dt
            c.a += c.w * dt
            c.x = (c.x + (c.vx + sin(c.phase) * 32 + gx * 0.12f) * dt).coerceIn(2f, maxOf(2f, wide - 2))
            c.y += c.vy * dt
            if (c.y > floor - 4) {
                c.y = floor - 2 - random() * 5
                c.rest = 0.001f
            }
        }
        advance(dt)
    }

    /** The shake throws the confetti still to be seen back into the air. */
    fun toss() {
        for (c in confetti) {
            if (c.rest <= 0 || c.alpha <= 0) continue
            c.rest = 0f
            c.alpha = 1f
            c.vy = -250 - random() * 350
            c.vx = (random() - 0.5f) * 300
        }
    }

    /** [c] flies back where it came from, leaving [at] seconds after the secret ended. */
    fun send(c: Confetto, at: Float) {
        c.fromX = c.x
        c.fromY = c.y
        c.leaves = at
        c.home = false
    }

    /** The way back, [u] seconds after the secret ended. */
    fun gather(dt: Float, u: Float) {
        for (c in confetti) {
            if (c.leaves == Float.MAX_VALUE) {
                c.alpha = (c.alpha - dt * 3).coerceAtLeast(0f)
                continue
            }
            val k = ((u - c.leaves) / FLIGHT).coerceIn(0f, 1f)
            val e = if (k < 0.5f) 4 * k * k * k else 1 - (-2 * k + 2).pow(3) / 2
            c.x = c.fromX + (c.hx - c.fromX) * e
            c.y = c.fromY + (c.hy - c.fromY) * e - sin(PI.toFloat() * k) * 34
            c.a += c.w * dt * (1 - k)
            // Seen again on the way, gone once what it was part of is back.
            c.alpha = if (k < 1) (u * 3).coerceAtMost(1f) else (c.alpha - dt * 6).coerceAtLeast(0f)
            c.home = k >= 1
        }
        advance(dt)
    }

    private fun advance(dt: Float) {
        for (s in specks) {
            s.life -= dt
            s.vy += 420 * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        specks.removeAll { it.life <= 0 }
        for (r in rings) r.life -= dt
        rings.removeAll { it.life <= 0 }
        val shows = specks.isNotEmpty() || rings.isNotEmpty() || tips.isNotEmpty() || confetti.any { it.alpha > 0 }
        // One frame more after the last, to wipe it.
        if (shows || drew) invalidate()
        drew = shows
    }

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        for (t in tips) {
            paint.color = t.color
            val half = t.h * t.sx * 0.5f
            val base = t.y - t.h * t.sy * 0.88f
            path.rewind()
            path.moveTo((t.x - half) * d, base * d)
            path.quadTo(t.x * d, (base - t.h * (0.2f + 1.1f * t.st)) * d, (t.x + half) * d, base * d)
            path.close()
            canvas.drawPath(path, paint)
        }
        for (s in specks) {
            paint.color = s.color
            paint.alpha = (255 * (s.life * 2.5f).coerceIn(0f, 1f)).toInt()
            canvas.drawCircle(s.x * d, s.y * d, s.r * d, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * d
        for (r in rings) {
            val q = 1 - r.life / r.max
            paint.color = r.color
            paint.alpha = (205 * (1 - q)).toInt()
            val rx = 6 + r.rx * q
            val ry = if (r.round) rx else 3 + r.rx * q * 0.25f
            box.set((r.x - rx) * d, (r.y - ry) * d, (r.x + rx) * d, (r.y + ry) * d)
            canvas.drawOval(box, paint)
        }
        paint.style = Paint.Style.FILL
        for (c in confetti) {
            if (c.alpha <= 0) continue
            paint.color = c.color
            paint.alpha = (255 * c.alpha).toInt()
            // Turning over as it falls, flat once it rests or is home.
            val flat = if (c.rest > 0 || c.home) 1f else abs(cos(c.phase)) * 0.85f + 0.15f
            canvas.save()
            canvas.translate(c.x * d, c.y * d)
            canvas.rotate(c.a)
            canvas.drawRect(-c.s / 2 * d, -c.s * 0.35f * flat * d, c.s / 2 * d, c.s * 0.35f * flat * d, paint)
            canvas.restore()
        }
    }

    companion object {
        /** A scrap's flight back, in seconds. */
        const val FLIGHT = 0.65f
        private const val MOST = 700
        private const val LIGHT = -0x303b01
        private val COLOURS = intArrayOf(VIOLET.shine, JADE.accent, RED.accent, CORAL.accent, STEEL.accent, Color.WHITE, Color.WHITE)
    }
}
