package com.n4ssd.kairolauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.pow
import kotlin.math.sin

private fun random() = Math.random().toFloat()

/** A small violet light, in dp of the window: rising off what dissolved, or coming back down to make it again. */
private class Light(var x: Float, var y: Float, val r: Float, val bright: Boolean) {
    var vx = 0f
    var vy = 0f
    var phase = random() * 6.3f
    var age = 0f
    var life = 1f
    /** On the way back: where it starts and ends, and when it sets off, in seconds since the secret ended. */
    var back = false
    var fromX = 0f
    var fromY = 0f
    var toX = 0f
    var toY = 0f
    var leaves = 0f
    var alpha = 0f
}

/**
 * What the secret draws over a screen, above everything and touched by nothing: the lights that cards dissolve into, the
 * splash of a drop that lands and the wave of a tap.
 */
internal class SecretSparks(context: Context) : View(context) {
    private class Speck(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, val color: Int) {
        var life = 0.55f
    }

    private class Ring(val x: Float, val y: Float, val rx: Float, val color: Int, val max: Float, val round: Boolean) {
        var life = max
    }

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val lights = ArrayList<Light>()
    private val specks = ArrayList<Speck>()
    private val rings = ArrayList<Ring>()
    private var drew = false
    /** The halo round a light, drawn once and stretched to each light's size: a blur per light would stutter. */
    private val glow: Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader =
                RadialGradient(32f, 32f, 32f, intArrayOf(GLOW, GLOW and 0x00FFFFFF or 0x55000000, GLOW and 0x00FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            Canvas(it).drawCircle(32f, 32f, 32f, p)
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun room(rect: RectF, per: Float, most: Int) = (rect.width() * rect.height() / per).toInt().coerceIn(6, most).coerceAtMost(MOST - lights.size)

    /** [rect] (dp) dissolves into lights that rise and go out. */
    fun dissolve(rect: RectF) {
        for (i in 0 until room(rect, 230f, 80)) {
            val l = Light(rect.left + random() * rect.width(), rect.top + random() * rect.height(), 1f + random() * 1.6f, random() < 0.35f)
            l.vx = (random() - 0.5f) * 28
            l.vy = -15f - random() * 55
            l.life = 0.7f + random() * 0.5f
            lights += l
        }
    }

    /** Lights come down to make [rect] again, setting off [at] seconds after the secret ended; they take [FLIGHT]. */
    fun gatherTo(rect: RectF, at: Float) {
        for (i in 0 until room(rect, 420f, 40)) {
            val l = Light(0f, 0f, 1f + random() * 1.6f, random() < 0.35f)
            l.back = true
            l.toX = rect.left + random() * rect.width()
            l.toY = rect.top + random() * rect.height()
            l.fromX = l.toX + (random() - 0.5f) * 50
            l.fromY = l.toY - 24 - random() * 60
            l.x = l.fromX
            l.y = l.fromY
            l.leaves = at + random() * 0.08f
            lights += l
        }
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

    /** One frame while the secret is on: [gx] leans the lights with the phone. */
    fun step(dt: Float, gx: Float) {
        for (l in lights) {
            if (l.back) continue
            l.age += dt
            l.life -= dt
            l.phase += 5 * dt
            l.x += (l.vx + sin(l.phase) * 14 + gx * 0.04f) * dt
            l.y += l.vy * dt
            l.alpha = minOf(1f, l.age / 0.08f, l.life * 1.6f).coerceAtLeast(0f)
        }
        lights.removeAll { !it.back && it.life <= 0 }
        advance(dt)
    }

    /** The way back, [u] seconds after the secret ended. */
    fun gather(dt: Float, u: Float) {
        for (l in lights) {
            if (!l.back) {
                // What was still rising goes out.
                l.alpha = (l.alpha - dt * 4).coerceAtLeast(0f)
                l.y += l.vy * dt
                continue
            }
            val k = ((u - l.leaves) / FLIGHT).coerceIn(0f, 1f)
            val e = 1 - (1 - k).pow(3)
            l.x = l.fromX + (l.toX - l.fromX) * e
            l.y = l.fromY + (l.toY - l.fromY) * e
            // Seen on the way, gone as what it was part of shows again.
            l.alpha = if (k < 0.7f) (k * 4).coerceAtMost(1f) else ((1 - k) / 0.3f).coerceIn(0f, 1f)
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
        val shows = specks.isNotEmpty() || rings.isNotEmpty() || lights.any { it.alpha > 0 }
        // One frame more after the last, to wipe it.
        if (shows || drew) invalidate()
        drew = shows
    }

    override fun onDraw(canvas: Canvas) {
        for (l in lights) {
            if (l.alpha <= 0) continue
            glowPaint.alpha = (200 * l.alpha).toInt()
            val g = l.r * 4.5f
            box.set((l.x - g) * d, (l.y - g) * d, (l.x + g) * d, (l.y + g) * d)
            canvas.drawBitmap(glow, null, box, glowPaint)
            paint.style = Paint.Style.FILL
            paint.color = if (l.bright) BRIGHT else LIGHT
            paint.alpha = (255 * l.alpha).toInt()
            canvas.drawCircle(l.x * d, l.y * d, l.r * d, paint)
        }
        paint.style = Paint.Style.FILL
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
    }

    companion object {
        /** A light's way back, in seconds. */
        const val FLIGHT = 0.5f
        private const val MOST = 600
        private val GLOW = 0xFF9D6BFF.toInt()
        private val LIGHT = 0xFFA87BFF.toInt()
        private val BRIGHT = 0xFFE9DCFF.toInt()
    }
}
