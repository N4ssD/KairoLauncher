package com.n4ssd.kairolauncher.icons

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Choreographer
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** A spring from [x] toward [to], stepped in small slices so that a long frame does not blow it up. */
private class Sprung(private val stiffness: Float, private val damping: Float) {
    var x = 0f
    var v = 0f
    var to = 0f

    fun step(dt: Float) {
        val h = dt / 8
        repeat(8) {
            v += (stiffness * (to - x) - damping * v) * h
            x += v * h
        }
        if (abs(v) < 0.02f && abs(to - x) < 0.002f) {
            x = to
            v = 0f
        }
    }

    val rest get() = x == to && v == 0f
}

/**
 * The sign of a row, alive: its thin-line drawing ([LiveArt]) moves when the row is touched. It sinks under the finger,
 * then lights and plays. With a [tile] it is a bubble that fills with its colour, a ring spreading from the touch;
 * without one the drawing itself takes [accent] for as long as it moves.
 */
class LiveSign(
    private val name: String,
    private val ink: Int,
    private val size: Int,
    private val dp: Float,
    private val accent: Int,
    private val tile: Tile? = null,
    /** What the sign is for: a row built again while it plays takes the movement over. */
    private val key: String? = null,
) : Drawable() {
    /** A bubble's colour at rest, its colour alight, and the size of the drawing in it. */
    class Tile(val rest: Int, val full: Int, val sign: Int)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val clip = Path()
    private val press = Sprung(520f, 21f)
    private val lit = Sprung(230f, 29f)
    private val morph = Sprung(210f, 21f)
    private var began = 0L
    private var rippled = 0L
    private var last = 0L
    private var running = false
    private var opacity = 255

    private val frame =
        object : Choreographer.FrameCallback {
            override fun doFrame(nanos: Long) {
                val now = SystemClock.uptimeMillis()
                val dt = min(0.033f, (now - last) / 1000f)
                last = now
                if (began != 0L) {
                    val t = (now - began) / 1000f
                    val length = LiveArt.length(name)
                    if (t > length - 0.25f) lit.to = 0f
                    if (name in MORPHS && t > MORPH_HELD) morph.to = 0f
                    if (t > maxOf(length, if (name in MORPHS) MORPH_HELD else 0f)) began = 0L
                }
                press.step(dt)
                lit.step(dt)
                morph.step(dt)
                invalidateSelf()
                if (began != 0L || rippled != 0L && now - rippled < RIPPLE || !press.rest || !lit.rest || !morph.rest)
                    Choreographer.getInstance().postFrameCallback(this)
                else {
                    running = false
                    rippled = 0L
                }
            }
        }

    init {
        if (key != null) {
            shown.getOrPut(key) { ArrayList() }.apply {
                removeAll { it.get() == null }
                add(WeakReference(this@LiveSign))
            }
            played[key]?.let { at ->
                val t = (SystemClock.uptimeMillis() - at) / 1000f
                if (t < LiveArt.length(name) - 0.25f) {
                    began = at
                    lit.x = 1f
                    lit.to = 1f
                    if (name in MORPHS) {
                        morph.x = 1f
                        morph.to = 1f
                    }
                    run()
                }
            }
        }
    }

    private fun run() {
        if (running) return
        running = true
        last = SystemClock.uptimeMillis()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    /** Lights and plays, from the start. */
    fun play() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val now = SystemClock.uptimeMillis()
        // The same touch heard twice (the row, then the setting it changed) plays once.
        if (began != 0L && now - began < 150) return
        began = now
        lit.to = 1f
        if (name in MORPHS) morph.to = 1f
        if (key != null) played[key] = now
        run()
        invalidateSelf()
    }

    override fun isStateful() = true

    private var down = false

    override fun onStateChange(state: IntArray): Boolean {
        val pressed = state.any { it == android.R.attr.state_pressed }
        if (pressed == down) return false
        down = pressed
        if (!ValueAnimator.areAnimatorsEnabled()) return false
        press.to = if (pressed) 1f else 0f
        // A short tap still sinks: it is given the push the finger had no time to.
        if (!pressed && press.x < 0.5f) press.v += 9f
        if (pressed && tile != null) rippled = SystemClock.uptimeMillis()
        run()
        return true
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val glow = lit.x.coerceIn(0f, 1f)
        val shrink = 1 - 0.13f * press.x
        canvas.save()
        canvas.scale(shrink, shrink, cx, cy)
        val t = if (began == 0L) -1f else (SystemClock.uptimeMillis() - began) / 1000f
        val moving = if (t > LiveArt.length(name)) -1f else t
        var drawn = size
        var color = mix(ink, accent, glow)
        if (tile != null) {
            drawn = tile.sign
            // The drawing turns white only once the bubble is deep enough to carry it, and quickly: fading both
            // together would leave a grey drawing on a half-lit bubble.
            val k = ((glow - 0.6f) / 0.2f).coerceIn(0f, 1f)
            color = mix(ink, -1, k * k * (3 - 2 * k))
            box.set(b)
            val round = 12 * dp
            fill.color = faded(mix(tile.rest, tile.full, glow))
            if (glow > 0.02f) fill.setShadowLayer(9 * dp * glow, 0f, 4 * dp * glow, (tile.full and 0xFFFFFF) or ((115 * glow).roundToInt() shl 24))
            else fill.clearShadowLayer()
            canvas.drawRoundRect(box, round, round, fill)
            val since = if (rippled == 0L) RIPPLE else SystemClock.uptimeMillis() - rippled
            if (since < RIPPLE) {
                val k = 1 - (1 - since / RIPPLE.toFloat()).pow(3)
                clip.rewind()
                clip.addRoundRect(box, round, round, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clip)
                fill.clearShadowLayer()
                fill.style = Paint.Style.STROKE
                fill.strokeWidth = 1.5f * dp
                fill.color = faded((0x9A98A2) or (((1 - k) * 230).roundToInt() shl 24))
                canvas.drawCircle(b.left + b.width() * 0.6f, b.top + b.height() * 0.6f, b.width() * 0.7f * (0.15f + 1.1f * k), fill)
                fill.style = Paint.Style.FILL
                canvas.restore()
            }
        }
        canvas.translate(cx - drawn / 2f, cy - drawn / 2f)
        canvas.scale(drawn / 24f, drawn / 24f)
        paint.color = faded(color)
        LiveArt.draw(canvas, paint, name, morph.x, moving)
        canvas.restore()
    }

    private fun faded(color: Int) = (color and 0xFFFFFF) or (((color ushr 24) * opacity / 255) shl 24)

    private fun mix(a: Int, b: Int, k: Float): Int {
        if (k <= 0f) return a
        fun channel(shift: Int): Int {
            val from = a ushr shift and 0xFF
            return (from + ((b ushr shift and 0xFF) - from) * k).roundToInt() shl shift
        }
        return channel(24) or channel(16) or channel(8) or channel(0)
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha
        invalidateSelf()
    }

    override fun getAlpha() = opacity

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth() = size

    override fun getIntrinsicHeight() = size

    companion object {
        /** The signs that become something else and stay so a moment: an eye shuts, a moon turns into a sun. */
        private val MORPHS = setOf("show", "hide", "theme", "folder")

        private const val MORPH_HELD = 1.4f
        private const val RIPPLE = 480L

        private val played = HashMap<String, Long>()
        private val shown = HashMap<String, ArrayList<WeakReference<LiveSign>>>()

        /** Plays the signs on screen worn for [key], the setting that has just changed. */
        fun play(key: String) {
            shown[key]?.mapNotNull { it.get() }?.filter { it.callback != null }?.forEach { it.play() }
        }
    }
}
