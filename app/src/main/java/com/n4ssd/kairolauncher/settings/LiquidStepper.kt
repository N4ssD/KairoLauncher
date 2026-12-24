package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sign

/**
 * The `− value +` stepper, liquid: the two buttons and the value are drops of one liquid that merge. At the lowest
 * value the minus drop sinks into the value's, at the highest the plus does, and the value's drop stretches to take its
 * place; the number rolls up or down as it changes. Everything is laid out in the 48-unit box of the design this
 * follows (216 × 48), scaled to the row.
 */
private const val BOX_W = 216f
private const val BOX_H = 48f

/** How long the value's drop wobbles (s), and how many points draw its outline then. */
private const val WAVE_END = 1.1f
private const val WAVE_POINTS = 96

/** Where the drops sit for [value], in the box: minus's left, value's left and width, plus's left. All are 48 high. */
private fun dropsFor(value: Int, min: Int, max: Int): FloatArray {
    val atMin = value <= min
    val atMax = value >= max
    val minusX = if (atMin) 32f else 0f
    val plusX = if (atMax) 136f else 168f
    return when {
        atMin && atMax -> floatArrayOf(minusX, 0f, 216f, plusX)
        atMin -> floatArrayOf(minusX, 0f, 152f, plusX)
        atMax -> floatArrayOf(minusX, 64f, 152f, plusX)
        else -> floatArrayOf(minusX, 64f, 88f, plusX)
    }
}

/**
 * A stepper that is rebuilt as it is tapped (its row is drawn again with the new value) would lose its animation: the
 * tap leaves the value it left here, and the stepper drawn next for the same [key] starts from it.
 */
private object StepMemory {
    private val left = HashMap<String, Pair<Int, Long>>()

    fun remember(key: String, value: Int) {
        left[key] = value to SystemClock.uptimeMillis()
    }

    /** What the last tap on [key] left, if it was just now; asked once. */
    fun take(key: String): Int? =
        left.remove(key)?.takeIf { SystemClock.uptimeMillis() - it.second < 2000 }?.first
}

/** A stepper over [min]..[max] showing [label] of the value; [onStep] gets the new value after a tap. */
internal fun SettingsActivity.liquidStepper(
    key: String,
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    label: (Int) -> String,
    decreaseLabel: String,
    increaseLabel: String,
    onStep: (Int) -> Unit,
): View = LiquidStepper(this, key, value, min, max, enabled, label, decreaseLabel, increaseLabel, onStep)

private class LiquidStepper(
    private val a: SettingsActivity,
    private val key: String,
    private var value: Int,
    private val min: Int,
    private val max: Int,
    private val enabled: Boolean,
    private val label: (Int) -> String,
    decreaseLabel: String,
    increaseLabel: String,
    private val onStep: (Int) -> Unit,
) : FrameLayout(a) {
    private val unit = 36f * a.dp / BOX_H
    private val pad = (8 * a.dp).roundToInt()
    private val eio = PathInterpolator(0.22f, 1.3f, 0.71f, 1f)
    private val easeOut = PathInterpolator(0.23f, 1f, 0.32f, 1f)

    /** The drops now: minus's left, value's left and width, plus's left, in box units. */
    private val now = FloatArray(4)
    private var moving: ValueAnimator? = null

    /** Seconds into the value's wobble ([WAVE_END] at rest), and which way it was stepped. */
    private var waveAt = WAVE_END
    private var waveDir = 1f
    private var waving: ValueAnimator? = null

    private val liquid =
        object : View(a) {
            // Tinted with the accent: in the settings' own tone the drops all but vanished against the card.
            private val rest = blend(a.m3.surfaceHighest, a.m3.primary, 0.3f)
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rest }
            private val rect = RectF()

            private val path = Path()

            /** The value's drop while it wobbles: squashed and stretched like elastic, a ripple running round it. */
            private fun wavy(canvas: Canvas) {
                val t = waveAt
                val fade = exp(-4.2f * t)
                val swing = fade * sin(2f * PI.toFloat() * 2.6f * t)
                val r = BOX_H / 2
                val straight = (now[2] - BOX_H).coerceAtLeast(0f)
                val half = straight / 2
                val arc = PI.toFloat() * r
                val length = 2 * straight + 2 * arc
                val cx = now[1] + now[2] / 2 + waveDir * 7f * swing
                path.rewind()
                for (i in 0 until WAVE_POINTS) {
                    val u = i * length / WAVE_POINTS
                    val x: Float
                    val y: Float
                    val nx: Float
                    val ny: Float
                    if (u < straight) {
                        x = u - half
                        y = -r
                        nx = 0f
                        ny = -1f
                    } else if (u < straight + arc) {
                        val g = -PI.toFloat() / 2 + (u - straight) / r
                        nx = cos(g)
                        ny = sin(g)
                        x = half + r * nx
                        y = r * ny
                    } else if (u < 2 * straight + arc) {
                        x = half - (u - straight - arc)
                        y = r
                        nx = 0f
                        ny = 1f
                    } else {
                        val g = PI.toFloat() / 2 + (u - 2 * straight - arc) / r
                        nx = cos(g)
                        ny = sin(g)
                        x = -half + r * nx
                        y = r * ny
                    }
                    val ripple = fade * 5.5f * sin(i * 8f * PI.toFloat() / WAVE_POINTS - waveDir * t * 26f)
                    val px = pad + (cx + (x + nx * ripple) * (1 + 0.2f * swing)) * unit
                    val py = pad + (r + (y + ny * ripple) * (1 - 0.3f * swing)) * unit
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, paint)
            }

            override fun onDraw(canvas: Canvas) {
                fun drop(x: Float, w: Float) {
                    rect.set(pad + x * unit, pad.toFloat(), pad + (x + w) * unit, pad + BOX_H * unit)
                    canvas.drawRoundRect(rect, BOX_H / 2 * unit, BOX_H / 2 * unit, paint)
                }
                paint.color = blend(rest, RED.accent, lit[0])
                drop(now[0], BOX_H)
                paint.color = rest
                if (waveAt < WAVE_END) wavy(canvas) else drop(now[1], now[2])
                paint.color = blend(rest, JADE.accent, lit[1])
                drop(now[3], BOX_H)
            }
        }

    /** How lit the minus and the plus drops are: red as minus is pressed, jade as plus is, fading once let go. */
    private val lit = floatArrayOf(0f, 0f)
    private val fades = arrayOfNulls<ValueAnimator>(2)

    private val minus = button(0, "−", decreaseLabel) { step(-1) }
    private val plus = button(1, "+", increaseLabel) { step(1) }

    private fun light(side: Int, on: Boolean) {
        fades[side]?.cancel()
        if (!on && ValueAnimator.areAnimatorsEnabled()) {
            fades[side] =
                ValueAnimator.ofFloat(lit[side], 0f).apply {
                    duration = 520
                    startDelay = 90
                    addUpdateListener {
                        lit[side] = it.animatedValue as Float
                        liquid.invalidate()
                    }
                    start()
                }
        } else {
            lit[side] = if (on) 1f else 0f
            liquid.invalidate()
        }
    }

    private val rolls =
        List(2) {
            a.text("", 16f, a.m3.onSurface, medium = true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                alpha = 0f
            }
        }
    private var shown = 0

    init {
        clipChildren = false
        // Blurred and thresholded, the drops run together where they touch; before Android 12 they stay apart.
        if (Build.VERSION.SDK_INT >= 31) {
            val blur = RenderEffect.createBlurEffect(8f * unit, 8f * unit, Shader.TileMode.DECAL)
            val contrast =
                ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 22f, -9f * 255f)
                    )
                )
            liquid.setRenderEffect(RenderEffect.createColorFilterEffect(contrast, blur))
        }
        val full = LayoutParams((BOX_W * unit).roundToInt() + 2 * pad, (BOX_H * unit).roundToInt() + 2 * pad)
        addView(liquid, full)
        for (tv in rolls) addView(tv, LayoutParams((BOX_W * unit).roundToInt() + 2 * pad, full.height))
        addView(minus)
        addView(plus)
        if (!enabled) alpha = 0.5f

        val from = StepMemory.take(key)?.takeIf { it != value } ?: value
        val target = value
        value = from
        place(dropsFor(from, min, max))
        rolls[0].text = label(from)
        rolls[0].alpha = 1f
        hide(minus, from <= min, false)
        hide(plus, from >= max, false)
        describe()
        if (from != target) {
            // The tap that led here was on the stepper this one replaces: its drop carries on fading.
            val side = if (target > from) 1 else 0
            light(side, true)
            post {
                setValue(target)
                light(side, false)
            }
        }
    }

    private fun button(side: Int, glyph: String, description: String, onTap: () -> Unit): TextView =
        object : TextView(a) {
            override fun setPressed(pressed: Boolean) {
                if (pressed == isPressed) return super.setPressed(pressed)
                super.setPressed(pressed)
                light(side, pressed)
                if (!ValueAnimator.areAnimatorsEnabled()) return
                if (pressed) animate().scaleX(0.94f).scaleY(0.94f).setDuration(120).setInterpolator(DecelerateInterpolator()).start()
                else animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(2.5f)).start()
            }
        }.apply {
            text = glyph
            textSize = 20f
            setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                    intArrayOf(Color.WHITE, a.m3.onSurface),
                ),
            )
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            gravity = Gravity.CENTER
            contentDescription = description
            layoutParams = LayoutParams((BOX_H * unit).roundToInt() + 2 * pad, (BOX_H * unit).roundToInt() + 2 * pad)
            setOnClickListener { onTap() }
        }

    /** Puts every drop, and what rides on it, where [at] says. */
    private fun place(at: FloatArray) {
        at.copyInto(now)
        minus.translationX = now[0] * unit
        plus.translationX = now[3] * unit
        val centre = now[1] + now[2] / 2
        for (tv in rolls) tv.translationX = (centre - BOX_W / 2) * unit
        liquid.invalidate()
    }

    private fun hide(b: View, hidden: Boolean, animate: Boolean) {
        b.isEnabled = enabled && !hidden
        b.isClickable = enabled && !hidden
        b.importantForAccessibility = if (hidden) IMPORTANT_FOR_ACCESSIBILITY_NO else IMPORTANT_FOR_ACCESSIBILITY_YES
        val to = if (hidden) 0f else 1f
        b.animate().cancel()
        if (animate && ValueAnimator.areAnimatorsEnabled()) b.animate().alpha(to).setDuration(150).setInterpolator(easeOut).start()
        else b.alpha = to
    }

    private fun describe() {
        contentDescription = label(value)
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    private fun step(by: Int) {
        val next = (value + by).coerceIn(min, max)
        if (!enabled || next == value) return
        tick()
        StepMemory.remember(key, value)
        setValue(next)
        onStep(next)
    }

    /** The value changes: the drops move to their new places, the buttons fade in or out, the number rolls. */
    private fun setValue(next: Int) {
        val direction = sign((next - value).toFloat())
        value = next
        val from = now.copyOf()
        val to = dropsFor(next, min, max)
        moving?.cancel()
        if (ValueAnimator.areAnimatorsEnabled()) {
            moving =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 600
                    interpolator = eio
                    addUpdateListener {
                        val t = it.animatedValue as Float
                        place(FloatArray(4) { i -> from[i] + (to[i] - from[i]) * t })
                    }
                    start()
                }
        } else place(to)
        wobble(direction)
        hide(minus, next <= min, true)
        hide(plus, next >= max, true)
        roll(next, direction)
        describe()
    }

    /** The value's drop and its number wobble like elastic and settle. */
    private fun wobble(direction: Float) {
        waving?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) return
        waveDir = direction
        waving =
            ValueAnimator.ofFloat(0f, WAVE_END).apply {
                duration = (WAVE_END * 1000).toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    waveAt = it.animatedValue as Float
                    val swing = if (waveAt < WAVE_END) exp(-4.2f * waveAt) * sin(2f * PI.toFloat() * 2.6f * waveAt) else 0f
                    for (tv in rolls) {
                        tv.scaleX = 1 + 0.22f * swing
                        tv.scaleY = 1 - 0.26f * swing
                    }
                    liquid.invalidate()
                }
                start()
            }
    }

    /** The new number comes in from below when it grows and from above when it shrinks, the old one leaves the other way. */
    private fun roll(next: Int, direction: Float) {
        val leaving = rolls[shown]
        shown = 1 - shown
        val entering = rolls[shown]
        entering.text = label(next)
        entering.animate().cancel()
        leaving.animate().cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            entering.alpha = 1f
            entering.translationY = 0f
            leaving.alpha = 0f
            return
        }
        val distance = direction * 0.32f * entering.height
        entering.translationY = distance
        entering.alpha = 0.35f
        entering.animate().translationY(0f).alpha(1f).setDuration(180).setInterpolator(easeOut).start()
        leaving.animate().translationY(-distance).alpha(0f).setDuration(120).setInterpolator(easeOut).start()
    }
}
