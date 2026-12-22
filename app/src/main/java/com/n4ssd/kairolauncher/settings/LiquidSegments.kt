package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.roundToInt

/**
 * A segmented control is drawn again with its new choice when it is picked, which would lose any animation: the pick
 * leaves the choice it left here, and the control drawn next with the same [options] starts its pill from there.
 */
private object PickMemory {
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
 * Pattern #04's bar: the chosen one is a pill that slides to the one picked, stretching as it goes (its leading edge
 * goes ahead and the other follows), unless "Liquid controls" is off, when it just moves.
 */
internal fun SettingsActivity.liquidSegments(
    options: List<String>,
    chosen: Int,
    enabled: Boolean,
    onPick: (Int) -> Unit,
): View {
    val fill = tabFill()
    val bar = FrameLayout(this)
    val labels = LinearLayout(this)
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (enabled) fill else m3.surfaceHighest }
    val pill = RectF()
    var fromIdx = PickMemory.take(options, chosen) ?: chosen
    var t = if (fromIdx == chosen) 1f else 0f
    val texts = ArrayList<TextView>()

    fun edge(i: Int, right: Boolean) = labels.getChildAt(i).let { (if (right) it.right else it.left) + labels.left }.toFloat()

    // Where the pill's two ends are: the end toward where it goes leaves first and overshoots, the other follows.
    fun ends(): Pair<Float, Float> {
        if (labels.childCount == 0) return 0f to 0f
        val l0 = edge(fromIdx, false)
        val r0 = edge(fromIdx, true)
        val l1 = edge(chosen, false)
        val r1 = edge(chosen, true)
        if (t >= 1f) return l1 to r1
        val ahead = overshootOut((t / 0.85f).coerceIn(0f, 1f))
        val behind = easeOut(((t - 0.15f) / 0.85f).coerceIn(0f, 1f))
        return if (chosen > fromIdx) (l0 + (l1 - l0) * behind) to (r0 + (r1 - r0) * ahead)
        else (l0 + (l1 - l0) * ahead) to (r0 + (r1 - r0) * behind)
    }

    fun recolor() {
        val (l, r) = ends()
        texts.forEachIndexed { i, tv ->
            val mid = (edge(i, false) + edge(i, true)) / 2
            tv.setTextColor(
                when {
                    !enabled -> m3.onSurfaceVariant
                    mid in l..r -> onColor(fill)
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
                pill.set(l, pad, r, height - pad)
                canvas.drawRoundRect(pill, 20 * dp, 20 * dp, pillPaint)
            }
        }
    bar.background = rounded(0, 20 * dp, if (enabled) m3.outline else m3.outlineVariant)
    bar.setPadding(dp.roundToInt(), dp.roundToInt(), dp.roundToInt(), dp.roundToInt())
    bar.addView(pillView, FrameLayout.LayoutParams(-1, -1))
    labels.apply {
        isBaselineAligned = false
        gravity = Gravity.CENTER_VERTICAL
    }
    options.forEachIndexed { i, label ->
        val selected = i == chosen
        val tv =
            text(label, 13.5f, if (selected && enabled) onColor(fill) else m3.onSurface, medium = true).apply {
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
                radioAccessibility(selected)
                setOnClickListener {
                    if (enabled && i != chosen) {
                        tick()
                        PickMemory.remember(options, chosen, i)
                        onPick(i)
                    }
                }
            }
        texts += tv
        labels.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
    }
    bar.addView(labels, FrameLayout.LayoutParams(-1, -2))
    recolor()
    if (t < 1f) {
        val liquid = looks.on("liquidControls") && ValueAnimator.areAnimatorsEnabled()
        // Starts once the bar has been laid out, when the segments know where they are.
        bar.post {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (liquid) 460 else 1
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

private fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)

private fun overshootOut(x: Float): Float {
    val y = x - 1
    return 1 + 2.2f * y * y * y + 1.2f * y * y
}
