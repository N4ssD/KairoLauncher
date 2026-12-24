package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.ui.CHOSEN_INK
import com.n4ssd.kairolauncher.ui.ControlMotion
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.roundToInt

/**
 * A segmented control is drawn again with its new choice when it is picked, which would lose any animation: the pick
 * leaves the choice it left here, and the control drawn next with the same [options] starts its pill from there.
 */
internal object PickMemory {
    private val left = HashMap<String, Triple<Int, Int, Long>>()

    fun remember(options: List<String>, from: Int, to: Int) {
        left[options.joinToString("|")] = Triple(from, to, SystemClock.uptimeMillis())
    }

    /** The choice the last pick on these [options] left, if it was just now and led to [now]; asked once. */
    fun take(options: List<String>, now: Int): Int? {
        val m = left.remove(options.joinToString("|")) ?: return null
        return m.first.takeIf { m.second == now && SystemClock.uptimeMillis() - m.third < 2000 }
    }
}

/**
 * Pattern #04's bar: the chosen one is a pill that slides to the one picked as "Controls motion" says (see
 * [ControlMotion]); a label squeezes a little under the finger.
 */
internal fun SettingsActivity.liquidSegments(
    options: List<String>,
    chosen: Int,
    enabled: Boolean,
    signs: List<String>? = null,
    onPick: (Int) -> Unit,
): View {
    val fill = VIOLET.accent
    // Never taller than its labels: under a bounded height the pill's plain View would ask for all of it.
    val bar =
        object : FrameLayout(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
                super.onMeasure(
                    widthMeasureSpec,
                    if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST)
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                    else heightMeasureSpec,
                )
        }
    val labels = LinearLayout(this)
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (enabled) fill else fill and 0xFFFFFF or (0x40 shl 24) }
    val pill = RectF()
    var fromIdx = PickMemory.take(options, chosen) ?: chosen
    var t = if (fromIdx == chosen) 1f else 0f
    val texts = ArrayList<TextView>()

    fun edge(i: Int, right: Boolean) = labels.getChildAt(i).let { (if (right) it.right else it.left) + labels.left }.toFloat()

    // Where the pill's two ends are at [t]: each from where it was toward where it goes.
    var mode = ControlMotion.mode(looks)
    fun ends(): Pair<Float, Float> {
        if (labels.childCount == 0) return 0f to 0f
        val l0 = edge(fromIdx, false)
        val r0 = edge(fromIdx, true)
        val l1 = edge(chosen, false)
        val r1 = edge(chosen, true)
        if (t >= 1f) return l1 to r1
        val (low, high) = ControlMotion.ends(mode, t, chosen > fromIdx)
        return (l0 + (l1 - l0) * low) to (r0 + (r1 - r0) * high)
    }

    fun recolor() {
        val (l, r) = ends()
        texts.forEachIndexed { i, tv ->
            val mid = (edge(i, false) + edge(i, true)) / 2
            tv.setTextColor(
                when {
                    !enabled -> m3.onSurfaceVariant
                    mid in l..r -> CHOSEN_INK
                    else -> m3.onSurface
                },
            )
        }
    }

    val pillView =
        object : View(this) {
            override fun onDraw(canvas: Canvas) {
                if (labels.childCount == 0) return
                val (l, r) = ends()
                val pad = 1 * dp
                pill.set(l - left, pad, r - left, height - pad)
                canvas.drawRoundRect(pill, 20 * dp, 20 * dp, pillPaint)
            }
        }
    bar.background = frost(20 * dp)
    bar.setPadding(dp.roundToInt(), dp.roundToInt(), dp.roundToInt(), dp.roundToInt())
    bar.addView(pillView, FrameLayout.LayoutParams(-1, -1))
    labels.apply {
        isBaselineAligned = false
        gravity = Gravity.CENTER_VERTICAL
    }
    options.forEachIndexed { i, label ->
        val selected = i == chosen
        val tv =
            text(
                if (signs == null) label else tabLabel(signs[i], label.takeIf { selected }, (22 * dp).roundToInt()),
                13.5f, if (selected && enabled) CHOSEN_INK else m3.onSurface, medium = true).apply {
                gravity = Gravity.CENTER
                minimumHeight = (48 * dp).roundToInt()
                setPaddingRelative(
                    (8 * dp).roundToInt(),
                    (6 * dp).roundToInt(),
                    (8 * dp).roundToInt(),
                    (6 * dp).roundToInt(),
                )
                background = if (enabled) pressable(null, 20 * dp) else null
                isEnabled = enabled
                if (signs != null) contentDescription = label
                radioAccessibility(selected)
                if (enabled) squeezeOnTouch()
                setOnClickListener {
                    if (enabled && i != chosen) {
                        tick()
                        PickMemory.remember(options, chosen, i)
                        onPick(i)
                    }
                }
            }
        texts += tv
        labels.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, if (signs != null && selected) 2.4f else 1f))
    }
    bar.addView(labels, FrameLayout.LayoutParams(-1, -2))
    recolor()
    // The labels' places are known only once laid out: until then every label sits at 0 and all would take the pill's colour.
    labels.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> recolor() }
    if (t < 1f) {
        val live = mode != ControlMotion.OFF && ValueAnimator.areAnimatorsEnabled()
        // Starts once the bar has been laid out, when the segments know where they are.
        bar.post {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (live) ControlMotion.millis(mode) else 1
                addUpdateListener {
                    t = it.animatedValue as Float
                    recolor()
                    pillView.invalidate()
                }
                start()
            }
        }
    }
    return bar
}

/** The view squeezes to 96 % while a finger is on it (the press feedback in motion-ui-skill), unless motion is off. */
private fun View.squeezeOnTouch() {
    com.n4ssd.kairolauncher.ui.PressSpring.skip(this)
    setOnTouchListener { v, e ->
        val to =
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> 0.96f
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> 1f
                else -> null
            }
        if (to != null && ValueAnimator.areAnimatorsEnabled() && ControlMotion.mode((context as KairoActivity).looks) != ControlMotion.OFF)
            v.animate().scaleX(to).scaleY(to).setDuration(if (to < 1f) 90 else 160).setInterpolator(
                if (to < 1f) DecelerateInterpolator() else OvershootInterpolator(2f),
            ).start()
        false
    }
}
