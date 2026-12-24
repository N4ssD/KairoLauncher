package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a task's window says while it runs, when it's done and when it failed. */
class TaskWords(val running: Int, val done: Int, val failed: Int)

/**
 * A window for something that can fail: a ring turns, then a check in a jade disc with [work]'s line under it, or a
 * cross, the reason, and a key to try again. [work] runs as the window opens (and again on a retry); [after] runs once,
 * when a window that succeeded closes. With [again], trying again closes the window and calls it instead.
 */
fun KairoActivity.taskWindow(words: TaskWords, work: () -> String, after: () -> Unit = {}, again: (() -> Unit)? = null) {
    TaskWindow(this, words, work, after, again).show()
}

/** Seconds the ring turns before the work is done, so it's seen. */
private const val TURNING = 0.9f

/** A window that dims what's behind it itself: it asks for no dim of the usual kind. */
interface OwnDim

private enum class Phase {
    RUNNING,
    DONE,
    LEAVING,
}

private class TaskWindow(
    private val a: KairoActivity,
    private val words: TaskWords,
    private val work: () -> String,
    private val after: () -> Unit,
    private val again: (() -> Unit)?,
) : Dialog(a, android.R.style.Theme_Translucent_NoTitleBar), OwnDim {
    private val dp = a.dp
    private val moving = ValueAnimator.areAnimatorsEnabled()

    private var phase = Phase.RUNNING
    private var since = 0L
    private var opened = 0L

    /** Null until the work has run; then whether it succeeded. */
    private var ok: Boolean? = null
    private var said = ""
    private var done = false
    private var buzzed = false

    /** What the window stands over: the screen, and any sheet open on it. */
    private val behind: List<View> =
        listOfNotNull<View>(a.window.decorView.findViewById(android.R.id.content)) +
            a.dialogs.filter { it.isShowing }.mapNotNull { it.window?.decorView }
    private val shade =
        View(a).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
        }
    private val glow = Glow(a)
    private val title = line(18.5f, a.m3.onSurface, true)
    private val detail = line(12.5f, a.m3.onSurfaceVariant, false)
    private val key =
        TextView(a).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setTextColor(a.m3.onSurface)
            isClickable = true
            isFocusable = true
            setOnClickListener { pressed() }
        }
    private val card =
        FrameLayout(a).apply {
            alpha = 0f
            background =
                GradientDrawable().apply {
                    cornerRadius = 30 * dp
                    setColor(a.m3.surfaceHigh and 0xFFFFFF or (0xD6 shl 24))
                    setStroke(maxOf(1, dp.roundToInt()), a.m3.onSurface and 0xFFFFFF or (0x38 shl 24))
                }
        }
    private val badge = Badge(a).apply { faded = 0f }

    private fun line(size: Float, ink: Int, strong: Boolean) =
        TextView(a).apply {
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(ink)
            maxLines = 4
            if (strong) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }

    private fun px(v: Int) = (v * dp).roundToInt()

    private val wide = minOf(px(330), a.resources.displayMetrics.widthPixels - px(28))

    private val tick =
        object : Runnable {
            override fun run() {
                if (!isShowing) return
                frame()
                card.postOnAnimation(this)
            }
        }

    @Suppress("DEPRECATION") // the bar colours, for Android before 15
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setLayout(-1, -1)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
        }
        val words =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(24), px(168), px(24), px(28))
                addView(title, LinearLayout.LayoutParams(-1, -2))
                addView(detail, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                addView(View(a), LinearLayout.LayoutParams(1, px(26)))
                addView(key, LinearLayout.LayoutParams(px(178), px(46)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            }
        card.addView(words, FrameLayout.LayoutParams(-1, -2))
        val stage =
            FrameLayout(a).apply {
                clipChildren = false
                addView(card, FrameLayout.LayoutParams(wide, -2, Gravity.CENTER_HORIZONTAL))
                // The disc stands on the card, its own view: it outlives the card on the way out.
                addView(
                    badge,
                    FrameLayout.LayoutParams(px(230), px(230), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply {
                        topMargin = px(99 - 115)
                    },
                )
            }
        setContentView(
            FrameLayout(a).apply {
                clipChildren = false
                addView(shade, FrameLayout.LayoutParams(-1, -1))
                addView(glow, FrameLayout.LayoutParams(-1, -1))
                addView(stage, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
            },
        )
        setCanceledOnTouchOutside(false)
        setOnDismissListener {
            card.removeCallbacks(tick)
            blur(0f)
            a.dialogs -= this
            if (ok == true && !done) {
                done = true
                after()
            }
        }
    }

    override fun show() {
        super.show()
        a.dialogs += this
        restart()
        opened = SystemClock.uptimeMillis()
        card.post(tick)
    }

    /** Back closes a finished window as its key would (a failure just closes); it can't stop work under way. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (phase != Phase.DONE) return
        if (ok == true) pressed() else dismiss()
    }

    /** The ring, and its words. */
    private fun restart() {
        phase = Phase.RUNNING
        since = SystemClock.uptimeMillis()
        buzzed = false
        title.setText(words.running)
        detail.text = ""
        key.visibility = View.INVISIBLE
        key.background = a.frost(23 * dp)
        key.setTextColor(a.m3.onSurface)
        attempt()
        // The ring turns from here: the work may have taken its time.
        since = SystemClock.uptimeMillis()
    }

    private fun attempt() {
        runCatching(work)
            .onSuccess {
                ok = true
                said = it
            }
            .onFailure {
                ok = false
                said = it.message.orEmpty()
            }
    }

    private fun result() {
        phase = Phase.DONE
        since = SystemClock.uptimeMillis()
        val won = ok == true
        title.setText(if (won) words.done else words.failed)
        // Hidden until the next frame fades them in: without this they flash once at full strength.
        title.alpha = 0f
        detail.alpha = 0f
        detail.text = said
        detail.visibility = if (said.isEmpty()) View.GONE else View.VISIBLE
        key.setText(if (won) R.string.done else R.string.retry)
        key.visibility = View.VISIBLE
        key.alpha = 0f
    }

    private fun pressed() {
        if (phase != Phase.DONE) return
        key.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        phase = Phase.LEAVING
        since = SystemClock.uptimeMillis()
        val hue = if (ok == true) JADE else VIOLET
        key.background =
            GradientDrawable().apply {
                cornerRadius = 23 * dp
                setColor(hue.accent)
                setStroke(maxOf(1, dp.roundToInt()), hue.shine)
            }
        key.setTextColor(Color.WHITE)
        if (!moving) if (ok == true) dismiss() else retry()
    }

    private fun retry() {
        val elsewhere = again
        if (elsewhere == null) {
            // The fallen window is gone before its words change.
            card.alpha = 0f
            badge.faded = 0f
            badge.invalidate()
            return restart()
        }
        dismiss()
        elsewhere()
    }

    private fun pw(t: Float, lasting: Float) = (t / lasting).coerceIn(0f, 1f)

    private fun out3(x: Float) = 1f - (1f - x).pow(3)

    private fun spring(x: Float) = if (x >= 1f) 1f else 1f - exp(-6f * x) * cos(9f * x)

    private fun blur(radius: Float) {
        if (Build.VERSION.SDK_INT < 31) return
        val effect = if (radius < 1f) null else RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
        behind.forEach { it.setRenderEffect(effect) }
    }

    /** Everything on screen, from the clock. */
    private fun frame() {
        val now = SystemClock.uptimeMillis()
        val t = if (moving) (now - since) / 1000f else 10f
        val age = if (moving) (now - opened) / 1000f else 10f
        if (phase == Phase.RUNNING && (now - since) / 1000f >= TURNING) return result()
        val won = ok == true

        // The screen behind: blurred and darkened while the window is there.
        var back = out3(pw(age, 0.35f))
        var light = if (phase == Phase.RUNNING) 0f else 1f
        var shown = 1f // the card
        var dx = 0f
        var dy = (1 - out3(pw(age, 0.35f))) * 27 * dp
        var size = 1f
        var tilt = 0f
        var pop = 1f // the disc
        var popAlpha = 1f
        var burst = 0f
        var ringAge = -1f

        if (phase == Phase.DONE) {
            light = out3(pw(t, 0.5f))
            if (!won && t < 0.6f) dx = sin(t * 42f) * 11 * dp * (1 - t / 0.6f)
            title.alpha = pw(t - 0.2f, 0.35f)
            title.translationY = (1 - out3(title.alpha)) * 11 * dp
            detail.alpha = pw(t - 0.35f, 0.35f)
            detail.translationY = (1 - out3(detail.alpha)) * 11 * dp
            key.alpha = pw(t - 0.55f, 0.35f)
            key.translationY = (1 - out3(key.alpha)) * 14 * dp
            if (!buzzed && t > 0.2f) {
                buzzed = true
                card.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30)
                        if (won) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT
                    else HapticFeedbackConstants.LONG_PRESS,
                )
            }
        } else if (phase == Phase.RUNNING) {
            title.alpha = 1f
            title.translationY = 0f
            ringAge = (now - opened) / 1000f
        }

        val tap = if (phase == Phase.LEAVING) pw(t, 0.3f) else 0f
        key.scaleX = 1f + 0.08f * sin(PI.toFloat() * tap)
        key.scaleY = 2f - key.scaleX
        card.pivotX = card.width / 2f
        card.pivotY = card.height / 2f
        if (phase == Phase.LEAVING) {
            val g = pw(t - 0.3f, 0.45f)
            if (won) {
                // The window shrinks into its check, which swells and bursts; then the screen comes sharp again.
                val e = g * g * (3 - 2 * g)
                card.pivotY = px(99).toFloat()
                size = 1 - 0.85f * e
                shown = 1 - e
                back *= 1 - out3(pw(t - 0.75f, 0.6f))
                light = 1 - pw(t - 0.4f, 0.6f)
                val v = pw(t - 0.6f, 0.35f)
                pop = maxOf(0.08f, (1 + 0.18f * sin(PI.toFloat() * minOf(v / 0.5f, 1f))) * (1 - maxOf(0f, v - 0.5f) * 1.8f))
                popAlpha = minOf(1f, (1 - v) * 2.5f)
                burst = pw(t - 0.78f, 0.65f)
                if (t > 1.45f || !moving) return dismiss()
            } else {
                // The window tips over and falls, and the one that's working comes back.
                val e = g * g
                size = 1 - 0.18f * e
                tilt = 9f * e
                dy = 247 * dp * e
                shown = 1 - e
                light = 1 - pw(t - 0.4f, 0.6f)
                popAlpha = shown
                pop = size
                if (t > 0.7f) {
                    opened = SystemClock.uptimeMillis() - 1000
                    return retry()
                }
            }
        } else if (phase == Phase.RUNNING && age > 1f) {
            // Back from a retry: it grows into place.
            val r = pw((now - since) / 1000f, 0.4f)
            size = 0.86f + 0.14f * spring(r)
            shown = out3(r)
            popAlpha = shown
            pop = size
        }

        shade.alpha = 0.38f * back
        blur(14 * dp * back)
        card.alpha = shown * out3(pw(age, 0.35f))
        card.scaleX = size
        card.scaleY = size
        card.rotation = tilt
        card.translationX = dx
        card.translationY = dy
        badge.translationX = dx
        badge.translationY = dy
        badge.rotation = tilt
        badge.scaleX = pop
        badge.scaleY = pop
        badge.alpha = 1f
        badge.faded = popAlpha * out3(pw(age, 0.35f))
        badge.show(ok, if (phase == Phase.RUNNING) -1f else if (phase == Phase.DONE) t else 10f, ringAge, burst)
        glow.show(
            if (won) JADE.accent else RED.accent,
            if (phase == Phase.RUNNING) 0f else 0.28f * light,
            a.window.decorView.width / 2f,
            badge,
        )
    }

    /** The light the result gives off behind the window. */
    private class Glow(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val at = IntArray(2)
        private val own = IntArray(2)
        private var color = 0
        private var strength = 0f
        private var x = 0f
        private var y = 0f

        fun show(color: Int, strength: Float, middle: Float, badge: View) {
            badge.getLocationInWindow(at)
            getLocationInWindow(own)
            this.color = color
            this.strength = strength
            x = if (width > 0) width / 2f else middle
            y = (at[1] - own[1]) + badge.height * badge.scaleY / 2f
            invalidate()
        }

        override fun onDraw(c: Canvas) {
            if (strength <= 0f) return
            val r = 227 * resources.displayMetrics.density
            val rgb = color and 0xFFFFFF
            paint.shader =
                RadialGradient(
                    x,
                    y,
                    r,
                    intArrayOf(rgb or ((255 * strength).roundToInt() shl 24), rgb or ((90 * strength).roundToInt() shl 24), rgb),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            c.drawCircle(x, y, r, paint)
        }
    }

    /** The disc on the window: the turning ring, then the check or the cross drawn in it, and what flies off it. */
    private class Badge(context: Context) : View(context) {
        private val dp = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private val whole = Path()
        private val part = Path()
        private var ok: Boolean? = null
        private var since = -1f
        private var ring = 0f
        private var burst = 0f
        var faded = 1f

        fun show(ok: Boolean?, since: Float, ring: Float, burst: Float) {
            this.ok = ok
            this.since = since
            if (ring >= 0f) this.ring = ring
            this.burst = burst
            invalidate()
        }

        private fun pw(t: Float, lasting: Float) = (t / lasting).coerceIn(0f, 1f)

        private fun out3(x: Float) = 1f - (1f - x).pow(3)

        private fun alphaOf(color: Int, a: Float) =
            color and 0xFFFFFF or ((255 * a.coerceIn(0f, 1f)).roundToInt() shl 24)

        private fun trace(c: Canvas, cx: Float, cy: Float, drawn: Float, vararg points: Pair<Float, Float>) {
            if (drawn <= 0f) return
            // Points are in the mock's units: 56 to the disc's radius.
            val u = 38 * dp / 56
            whole.rewind()
            points.forEachIndexed { i, (x, y) ->
                if (i == 0) whole.moveTo(cx + x * u, cy + y * u) else whole.lineTo(cx + x * u, cy + y * u)
            }
            val m = PathMeasure(whole, false)
            part.rewind()
            m.getSegment(0f, m.length * drawn, part, true)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 9 * u
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = alphaOf(Color.WHITE, faded)
            c.drawPath(part, paint)
        }

        override fun onDraw(c: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = 38 * dp
            paint.shader = null
            paint.pathEffect = null
            val won = ok
            if (won == null || since < 0f) {
                paint.style = Paint.Style.FILL
                paint.color = alphaOf(Color.WHITE, 0.09f * faded)
                c.drawCircle(cx, cy, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.4f * dp
                paint.color = alphaOf(Color.GRAY, 0.4f * faded)
                c.drawCircle(cx, cy, r, paint)
                paint.strokeWidth = 4 * dp
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = alphaOf(Color.WHITE, 0.92f * faded)
                box.set(cx - r + 8 * dp, cy - r + 8 * dp, cx + r - 8 * dp, cy + r - 8 * dp)
                c.drawArc(box, (ring * 400f) % 360f, 60f + 200f * abs(sin(ring * 2.4f)), false, paint)
                return
            }
            val hue = if (won) JADE else RED
            val t = since
            val x = pw(t, 0.7f)
            val grown = r * (0.72f + 0.28f * if (x >= 1f) 1f else 1f - exp(-6f * x) * cos(9f * x))
            box.set(cx - grown, cy - grown, cx + grown, cy + grown)
            paint.style = Paint.Style.FILL
            paint.color = alphaOf(hue.accent, faded)
            c.drawOval(box, paint)
            c.save()
            c.clipPath(Path().apply { addOval(box, Path.Direction.CW) })
            for ((down, strength) in listOf(0.25f to 0.43f, 0.62f to 0.63f)) {
                paint.color = alphaOf(hue.back, strength * faded)
                c.drawOval(RectF(cx - grown * 1.3f, cy + grown * down, cx + grown * 1.3f, cy + grown * (down + 1.7f)), paint)
            }
            c.restore()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.4f * dp
            paint.color = alphaOf(hue.shine, 0.8f * faded)
            c.drawOval(box, paint)
            if (won) trace(c, cx, cy, out3(pw(t - 0.15f, 0.4f)), -24f to 2f, -7f to 19f, 26f to -17f)
            else {
                trace(c, cx, cy, out3(pw(t - 0.15f, 0.22f)), -19f to -19f, 19f to 19f)
                trace(c, cx, cy, out3(pw(t - 0.35f, 0.22f)), 19f to -19f, -19f to 19f)
            }
            // Droplets thrown off a success; a single ring off a failure.
            val v = pw(t - 0.05f, 0.6f)
            if (v > 0f && v < 1f) {
                if (won) {
                    paint.style = Paint.Style.FILL
                    for (i in 0 until 8) {
                        val an = i * PI.toFloat() / 4
                        val far = r + out3(v) * 36 * dp
                        paint.color = alphaOf(if (i % 2 == 0) hue.accent else hue.shine, 1 - v)
                        c.drawCircle(cx + cos(an) * far, cy + sin(an) * far, 5 * dp * (1 - v), paint)
                    }
                } else {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 2.8f * dp
                    paint.color = alphaOf(hue.accent, 0.8f * (1 - v))
                    c.drawCircle(cx, cy, r + out3(v) * 40 * dp, paint)
                }
            }
            if (burst > 0f && burst < 1f) {
                paint.style = Paint.Style.FILL
                // The disc is shrinking: what bursts from it keeps its own size.
                c.save()
                c.scale(1f / maxOf(scaleX, 0.08f), 1f / maxOf(scaleY, 0.08f), cx, cy)
                for (i in 0 until 16) {
                    val wobble = sin(i * 12.9898f) * 0.2f
                    val an = i * 2 * PI.toFloat() / 16 + wobble
                    val far = 14 * dp + out3(burst) * (62 + 34 * abs(sin(i * 4.7f))) * dp
                    val drop = (3.5f + 4.5f * abs(sin(i * 7.3f))) * dp * (1 - burst)
                    paint.color = alphaOf(if (i % 2 == 0) hue.accent else hue.shine, 1 - burst * burst)
                    c.drawCircle(cx + cos(an) * far, cy + sin(an) * far + 75 * dp * burst * burst, drop, paint)
                }
                c.restore()
            }
        }
    }
}
