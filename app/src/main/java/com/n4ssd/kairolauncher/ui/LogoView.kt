package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import com.n4ssd.kairolauncher.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The mark as glass that breaks where it is tapped: the first blow cracks it, the second splits it to the edges, the
 * third in a row shatters it. One time the pieces come at you slowly, turning in the light, and fall, and a new pane
 * sets itself down; the next they hang in the air and come back together; [onBreak] runs once the glass is whole again.
 * Cracks left alone fade. Each blow is heard at [volume], 0 to 1. All of it is drawn in the units of the mark's picture.
 */
@SuppressLint("ViewConstructor")
class LogoView(
    context: Context,
    private val emblem: GlassEmblem,
    private val volume: () -> Float,
    private val onBreak: () -> Unit = {},
) : View(context) {
    /** How a piece flies: its speed, across and toward the eye, the axis it tips about, and how fast it tips and turns. */
    private class Flight(
        val shard: Shard,
        val path: Path,
        val far: Float,
        val vx: Float,
        val vy: Float,
        val vz: Float,
        val axis: Float,
        val tip: Float,
        val spin: Float,
        val phase: Float,
    )

    /** A crumb of glass or a speck of its dust, from the blow. */
    private class Speck(val vx: Float, val vy: Float, val size: Float, val phase: Float)

    private var blows = 0
    private var lastBlow = 0L
    private var finger = Spot(BLOW_X, BLOW_Y)
    private var glass: GlassBreak? = null
    private var flights: List<Flight> = emptyList()
    private var specks: List<Speck> = emptyList()

    /** Seconds since the last blow, how strong the cracks show, and seconds since it shattered (below 0, it is whole). */
    private var since = 0f
    private var show = 0f
    private var broken = -1f

    /** Puts back the clipping of the parents opened for the pieces to fly past. */
    private var clips: List<() -> Unit> = emptyList()
    private var motion: ValueAnimator? = null
    private var sound: KairoSound? = null

    private val dark = Color.rgb(5, 3, 15)
    private val lit = emblem.color.light
    private val glint = emblem.color.glint
    private val pane = roundedOutline(GlassEmblem.GLASS.left, GlassEmblem.GLASS.top, GlassEmblem.GLASS.right, GlassEmblem.GLASS.bottom, GlassEmblem.GLASS_ROUND)
    private val panePath = pathOf(pane)
    private val skin = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = Runnable { animate(FADE, ::whole) { show = 1f - it / FADE } }
    private val next = Runnable { blow(level) }
    private var level = 0f
    private val breath = Breath()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { blow() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        sound = KairoSound(context, R.raw.glass_1, R.raw.glass_2, R.raw.glass_3)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(fade)
        removeCallbacks(next)
        motion?.cancel()
        whole()
        sound?.release()
        sound = null
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility") // only notes where the finger is: the tap itself is the click
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val at = floatArrayOf(event.x, event.y)
            Matrix().also { emblem.place(width.toFloat(), height.toFloat()).invert(it) }.mapPoints(at)
            val g = GlassEmblem.GLASS
            finger = Spot(at[0].coerceIn(g.left + 38f, g.right - 38f), at[1].coerceIn(g.top + 38f, g.bottom - 38f))
        }
        return super.onTouchEvent(event)
    }

    private fun pathOf(outline: List<Spot>) =
        Path().apply {
            outline.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            close()
        }

    /** Runs [each] with the seconds gone by, for [seconds]. */
    private fun animate(seconds: Float, end: () -> Unit = {}, each: (Float) -> Unit) {
        motion?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            each(seconds)
            end()
            return invalidate()
        }
        motion =
            ValueAnimator.ofFloat(0f, seconds).apply {
                duration = (seconds * 1000).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val t = it.animatedValue as Float
                    each(t)
                    if (t >= seconds) end()
                    invalidate()
                }
                start()
            }
    }

    /** Lets the volume [level] be heard, without a blow. */
    fun hear(level: Float) {
        sound?.play(0, level)
    }

    /** The three blows by themselves, to see the break and hear it at [level]. */
    fun demo(level: Float) {
        if (broken >= 0f) return
        removeCallbacks(next)
        this.level = level
        lastBlow = 0L
        finger = Spot(BLOW_X, BLOW_Y)
        blow(level)
        postDelayed(next, 520)
        postDelayed(next, 1080)
    }

    private fun blow(level: Float = volume()) {
        if (broken >= 0f || width == 0) return
        val now = SystemClock.uptimeMillis()
        if (now - lastBlow > PAUSE) blows = 0
        lastBlow = now
        removeCallbacks(fade)
        if (blows == 0) crackAt(finger)
        blows++
        sound?.play(blows - 1, level)
        performHapticFeedback(if (blows < 3) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.LONG_PRESS)
        if (blows >= 3) return shatter()
        show = 1f
        specks = List(if (blows == 1) 7 else 16) { speck(90f, 260f, 1.6f, 3.2f, 120f) }
        postDelayed(fade, PAUSE)
        animate(0.75f) { since = it }
    }

    private fun speck(slow: Float, fast: Float, small: Float, big: Float, up: Float): Speck {
        val angle = Random.nextFloat() * 2f * PI.toFloat()
        val speed = slow + Random.nextFloat() * fast
        return Speck(cos(angle) * speed, sin(angle) * speed - up, small + Random.nextFloat() * big, Random.nextFloat() * 6f)
    }

    /** The first blow settles how the pane will break; the pieces are cut from the mark as it is now. */
    private fun crackAt(spot: Spot) {
        glass = GlassBreak(spot, pane, Random)
        val side = (minOf(width, height) * 1.5f).roundToInt()
        skin.shader =
            BitmapShader(emblem.picture(side), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().also { emblem.place(side.toFloat(), side.toFloat()).invert(it) })
            }
        flights =
            glass!!.shards.map { s ->
                val far = gap(s.mid, spot)
                val near = 1f - minOf(1f, far / 190f)
                // The nearer the blow, the faster; the same throw does for both ways it breaks.
                val speed = (0.5f + near * 0.75f) * (0.7f + Random.nextFloat() * 0.6f)
                Flight(
                    s, pathOf(s.outline), far,
                    (s.mid.x - spot.x) / (far + 4f) * speed, (s.mid.y - spot.y) / (far + 4f) * speed,
                    90f + Random.nextFloat() * 520f * (0.5f + near * 0.7f),
                    Random.nextFloat() * PI.toFloat(),
                    (if (Random.nextBoolean()) 1f else -1f) * (2.5f + Random.nextFloat() * 7f),
                    (Random.nextFloat() - 0.5f) * 5f,
                    Random.nextFloat() * 6.28f,
                )
            }.sortedBy { it.vz }
    }

    private fun shatter() {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            whole()
            invalidate()
            return onBreak()
        }
        // The pieces fly past this view: its parents let them be seen, up to one that keeps to its own shape.
        clips =
            generateSequence(parent as? ViewGroup) { if (it.clipToOutline) null else it.parent as? ViewGroup }.take(3).map { p ->
                val children = p.clipChildren
                val padding = p.clipToPadding
                p.clipChildren = false
                p.clipToPadding = false
                val back = {
                    p.clipChildren = children
                    p.clipToPadding = padding
                }
                back
            }.toList()
        rewinds = !rewinds
        specks = List(54) { speck(120f, 560f, 0.7f, 1.7f, 140f) }
        emblem.glass = 0f
        broken = 0f
        // What the break sets off waits for the glass to be whole again: it may take the mark away.
        val end = {
            whole()
            onBreak()
        }
        animate(if (rewinds) 1.75f else 2.1f, end) { broken = it }
        // The pieces landing, under the finger.
        for (late in longArrayOf(420, 520, 640)) postDelayed({ performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }, late)
    }

    /** The mark as it was, and nothing left of the break. */
    private fun whole() {
        clips.forEach { it() }
        clips = emptyList()
        broken = -1f
        blows = 0
        show = 0f
        glass = null
        flights = emptyList()
        specks = emptyList()
        skin.shader = null
        emblem.glass = 1f
        emblem.zoom = 1f
        emblem.sweep = -1f
    }

    override fun onDraw(canvas: Canvas) {
        // For as long as the mark shows: the light goes round matte and glass, the OLED's breathes.
        if (!emblem.travels) breath.drive(this, emblem)
        else if (ValueAnimator.areAnimatorsEnabled()) {
            emblem.turn = (SystemClock.uptimeMillis() % TURN) / TURN.toFloat()
            postInvalidateOnAnimation()
        }
        if (broken >= 0f) comeBack(broken)
        emblem.setBounds(0, 0, width, height)
        emblem.draw(canvas)
        val g = glass ?: return
        canvas.save()
        canvas.concat(emblem.place(width.toFloat(), height.toFloat()))
        when {
            broken >= 0f -> {
                hollow(canvas, g, broken)
                if (rewinds) rewound(canvas, g, broken) else thrown(canvas, g, broken)
            }
            show > 0f -> cracked(canvas, g)
        }
        canvas.restore()
    }

    /** The glass coming back once it has shattered, [t] seconds in: a new pane sets down, or the pieces make it again. */
    private fun comeBack(t: Float) {
        if (rewinds) {
            emblem.glass = if (t > 1.16f) 1f else 0f
            emblem.sweep = (t - 1.3f) / 0.4f
            return
        }
        val f = ((t - 1.2f) / 0.62f).coerceIn(0f, 1f)
        emblem.glass = minOf(1f, f * 3.2f)
        emblem.zoom = if (f >= 1f) 1f else 1f + 0.42f * exp(-6f * f) * cos(8.5f * f)
        emblem.sweep = (t - 1.62f) / 0.46f
    }

    /** Cracked but whole: the pane gives under the blow and comes back, its pieces a little out of line. */
    private fun cracked(canvas: Canvas, g: GlassBreak) {
        val second = blows > 1
        val run = ((since / if (second) 0.24f else 0.13f).coerceAtMost(1f)).let { 1f - (1f - it).pow(3) }
        val give = (if (second) 0.032f else 0.018f) * exp(-since * 11f) * cos(since * 42f)
        ink.color = tinted(emblem.floor, show)
        canvas.drawPath(panePath, ink)
        canvas.save()
        val c = GlassEmblem.GLASS
        canvas.translate((c.centerX() - g.blow.x) * give * 1.4f, (c.centerY() - g.blow.y) * give * 1.4f)
        canvas.scale(1f - give, 1f - give, c.centerX(), c.centerY())
        canvas.save()
        canvas.clipPath(panePath)
        skin.alpha = (255 * show).roundToInt()
        canvas.drawPath(panePath, skin)
        val reach = (if (second) 300f else 80f) * run
        for (f in flights) {
            if (f.far > reach) continue
            val off = (if (second) 3f else 1.6f) * show * minOf(1f, (reach - f.far) / 50f)
            canvas.save()
            canvas.translate(f.shard.lean.x * off, f.shard.lean.y * off)
            canvas.drawPath(f.path, skin)
            // Each piece catches the light its own way.
            val tone = f.shard.tone - 0.45f
            ink.color = tinted(if (tone > 0f) Color.WHITE else dark, show * (if (second) 0.34f else 0.24f) * abs(tone))
            canvas.drawPath(f.path, ink)
            canvas.restore()
        }
        cracks(canvas, g, run, second, show, glint)
        val flash = 1f - since / 0.12f
        if (flash > 0f) shine(canvas, g.blow, 46f, tinted(Color.WHITE, flash * 0.8f), Color.TRANSPARENT)
        canvas.restore()
        canvas.restore()
        val left = 1f - since / 0.7f
        if (left <= 0f) return
        ink.color = tinted(glint, left)
        for (s in specks) {
            val x = g.blow.x + s.vx * since
            val y = g.blow.y + s.vy * since + FALL / 2f * since * since
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate((s.phase + (s.phase - 3f) * 5f * since) * DEGREES)
            canvas.scale(s.size, s.size)
            canvas.drawPath(CRUMB, ink)
            canvas.restore()
        }
    }

    /** The cracks, [run] of the way: every other one after the first blow, all of them and the rings after the second. */
    private fun cracks(canvas: Canvas, g: GlassBreak, run: Float, second: Boolean, alpha: Float, tint: Int) {
        g.rays.forEachIndexed { i, ray ->
            val first = i % 2 == 0
            val far =
                when {
                    second -> if (first) 6f else run * 6f
                    first -> (if (i % 4 == 0) 3.6f else 2.5f) * run
                    else -> 0f
                }
            for (k in 0 until ray.size - 1) {
                val part = (far - k).coerceAtMost(1f)
                if (part <= 0f) break
                val a = ray[k]
                val b = ray[k + 1]
                crack(canvas, a, a.toward(b, part), if (second) 2f - 0.2f * k else 1.7f - 0.28f * k, alpha, tint)
                // The first cracks fork.
                if (!second && k == 1 && part >= 1f) {
                    val fork = Spot(b.x + (b.y - a.y) * 0.55f + (b.x - a.x) * 0.5f, b.y - (b.x - a.x) * 0.55f + (b.y - a.y) * 0.5f)
                    crack(canvas, b, b.toward(fork, run), 0.9f, alpha * 0.8f, tint)
                }
            }
        }
        g.rings.forEachIndexed { i, r ->
            if (if (second) r.ring <= 1f + run * 2.6f else r.ring == 1 && i % 3 != 0 && run > 0.35f)
                crack(canvas, r.from, r.to, if (second) 1.35f - 0.15f * r.ring else 1f, alpha * 0.9f, tint)
        }
    }

    private fun Spot.toward(b: Spot, part: Float) = Spot(x + (b.x - x) * part, y + (b.y - y) * part)

    /** One length of crack: its shade, the glass's colour leaking in it, and an edge as bright as it faces the light. */
    private fun crack(canvas: Canvas, a: Spot, b: Spot, width: Float, alpha: Float, tint: Int) {
        val facing = abs(cos(atan2(b.y - a.y, b.x - a.x) + 0.9f))
        line.strokeWidth = width * 1.7f
        line.color = tinted(dark, alpha * 0.5f)
        canvas.drawLine(a.x + 1f, a.y + 1.2f, b.x + 1f, b.y + 1.2f, line)
        line.strokeWidth = width * 4.5f
        line.color = tinted(tint, alpha * 0.12f * (1f + facing))
        canvas.drawLine(a.x, a.y, b.x, b.y, line)
        line.strokeWidth = width
        line.color = tinted(Color.WHITE, alpha * (0.42f + 0.58f * facing))
        canvas.drawLine(a.x, a.y, b.x, b.y, line)
    }

    /** The empty plate: a shade under its edge, and the glass's light let out for a moment. */
    private fun hollow(canvas: Canvas, g: GlassBreak, t: Float) {
        val empty = 1f - emblem.glass
        if (empty > 0f) {
            canvas.save()
            canvas.clipPath(panePath)
            for ((width, shade) in EDGE_SHADES) {
                line.strokeWidth = width
                line.color = tinted(Color.BLACK, shade * empty * if (emblem.day) 1f else 2.2f)
                canvas.drawPath(panePath, line)
            }
            canvas.restore()
        }
        val out = exp(-t * 3.4f) * if (emblem.day) 0.3f else 0.62f
        if (out < 0.01f) return
        glow.xfermode = if (emblem.day) null else PorterDuffXfermode(PorterDuff.Mode.ADD)
        glow.shader =
            RadialGradient(
                g.blow.x, g.blow.y, 215f, intArrayOf(tinted(glint, out), tinted(lit, out), tinted(lit, 0f)),
                floatArrayOf(0.04f, 0.32f, 1f), Shader.TileMode.CLAMP,
            )
        canvas.drawRoundRect(GlassEmblem.PLATE, GlassEmblem.PLATE_ROUND, GlassEmblem.PLATE_ROUND, glow)
    }

    private fun shine(canvas: Canvas, at: Spot, radius: Float, from: Int, to: Int) {
        glow.xfermode = null
        glow.shader = RadialGradient(at.x, at.y, radius, from, to, Shader.TileMode.CLAMP)
        canvas.drawCircle(at.x, at.y, radius, glow)
    }

    /** Thrown at you: a burst, then slow, then down. */
    private fun thrown(canvas: Canvas, g: GlassBreak, t: Float) {
        val s = slowed(t)
        val alpha = (1f - (s - 0.62f) / 0.3f).coerceIn(0f, 1f)
        if (alpha > 0f)
            for (f in flights) {
                val z = 1f + f.vz * s * 0.0021f
                val y = CY + (f.shard.mid.y + (f.vy * 430f - 130f) * s - CY) * z + FALL / 2f * s * s
                piece(canvas, f, CX + (f.shard.mid.x + f.vx * 430f * s - CX) * z, y, z, f.tip * s, f.spin * s, f.vz * s * 0.12f, alpha)
            }
        dust(canvas, g, s)
        // The cracks light up as it goes.
        val flash = 1f - t / 0.09f
        if (flash > 0f) {
            canvas.save()
            canvas.clipPath(panePath)
            cracks(canvas, g, 1f, true, flash, Color.WHITE)
            canvas.restore()
        }
    }

    /** Thrown out, held in the air, then back into place one after the other; the cracks close last. */
    private fun rewound(canvas: Canvas, g: GlassBreak, t: Float) {
        val out = if (t < 0.42f) 1f - (1f - t / 0.42f).pow(3) else 1f + (t - 0.42f) * 0.12f
        val closing = ((t - 1.2f) / 0.5f).coerceIn(0f, 1f)
        if (closing < 1f)
            for (f in flights) {
                val from = 0.6f + (1f - minOf(1f, f.far / 190f)) * 0.2f + f.phase * 0.012f
                val back = ((t - from) / 0.42f).coerceIn(0f, 1f)
                val h = out * (1f - back * back * (3f - 2f * back)) * 0.33f
                val z = 1f + f.vz * h * 0.0024f
                val x = CX + (f.shard.mid.x + f.vx * 315f * h - CX) * z
                val y = CY + (f.shard.mid.y + f.vy * 315f * h - CY) * z
                piece(canvas, f, x, y, z, f.tip * h * 1.5f, f.spin * h * 1.3f, f.vz * h * 0.13f, 1f - closing)
            }
        dust(canvas, g, t)
        if (t <= 1f || closing >= 1f) return
        canvas.save()
        canvas.clipPath(panePath)
        cracks(canvas, g, 1f, true, ((t - 1f) / 0.16f).coerceAtMost(1f) * (1f - closing), glint)
        canvas.restore()
    }

    /** [f] at ([x], [y]), [size] times as big, tipped by [tip] and turned by [turn]: its shadow, its thickness, its face. */
    private fun piece(canvas: Canvas, f: Flight, x: Float, y: Float, size: Float, tip: Float, turn: Float, height: Float, alpha: Float) {
        val flat = cos(tip)
        val low = height.coerceAtMost(25f)
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(turn * DEGREES)
        canvas.scale(size, size)
        fun tipped(dx: Float, dy: Float, paint: Paint) {
            canvas.save()
            canvas.translate(dx, dy)
            canvas.rotate(f.axis * DEGREES)
            canvas.scale(1f, if (abs(flat) < 0.04f) 0.04f else flat)
            canvas.rotate(-f.axis * DEGREES)
            canvas.translate(-f.shard.mid.x, -f.shard.mid.y)
            canvas.drawPath(f.path, paint)
            canvas.restore()
        }
        if (low > 0.5f) {
            ink.color = tinted(Color.BLACK, 0.16f * alpha)
            tipped(low * 0.35f, low, ink)
        }
        val thick = 5.3f * sin(tip)
        if (abs(thick) > 0.25f) {
            ink.color = tinted(glint, 0.9f * alpha)
            tipped(-sin(f.axis) * thick, cos(f.axis) * thick, ink)
        }
        skin.alpha = (255 * alpha).roundToInt()
        tipped(0f, 0f, skin)
        if (flat < 0f) {
            ink.color = tinted(dark, 0.45f * alpha)
            tipped(0f, 0f, ink)
        }
        val shine = cos(tip * 2f + f.phase).coerceAtLeast(0f).pow(18)
        if (shine > 0.02f) {
            ink.color = tinted(Color.WHITE, shine * 0.8f * alpha)
            tipped(0f, 0f, ink)
        }
        line.strokeWidth = 1.1f
        line.color = tinted(glint, 0.55f * alpha)
        tipped(0f, 0f, line)
        canvas.restore()
    }

    private fun dust(canvas: Canvas, g: GlassBreak, s: Float) {
        val left = 1f - s / 0.85f
        if (left <= 0f) return
        for (d in specks) {
            ink.color = tinted(if (d.phase > 3f) Color.WHITE else glint, left * (0.45f + 0.55f * abs(sin(s * 24f + d.phase))))
            canvas.drawCircle(g.blow.x + d.vx * s, g.blow.y + d.vy * s + FALL * 0.42f * s * s, d.size, ink)
        }
    }

    private fun tinted(color: Int, alpha: Float) = color and 0xFFFFFF or ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

    private companion object {
        /** Whether the last break was one that comes back together: they take turns. */
        var rewinds = true

        /** One turn of the light, ms. */
        const val TURN = 3000L

        /** How long the glass waits for the next tap, ms, and how long its cracks take to fade, s. */
        const val PAUSE = 1400L
        const val FADE = 0.5f

        /** The middle of the glass, and where a blow with no finger lands. */
        const val CX = 185.75f
        const val CY = 195.75f
        const val BLOW_X = 215f
        const val BLOW_Y = 172f

        /** Gravity, in the picture's units. */
        const val FALL = 1500f
        const val DEGREES = 180f / PI.toFloat()
        val EDGE_SHADES = listOf(18f to 0.05f, 11f to 0.07f, 5f to 0.1f)
        val CRUMB =
            Path().apply {
                moveTo(-1f, 0.7f)
                lineTo(1f, 0.3f)
                lineTo(0f, -1f)
                close()
            }
    }
}
