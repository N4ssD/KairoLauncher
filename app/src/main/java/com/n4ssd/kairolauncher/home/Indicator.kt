package com.n4ssd.kairolauncher.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.n4ssd.kairolauncher.ui.blend
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

internal data class IndicatorSpacing(val lineSeg: Float, val dotStep: Float, val pillGap: Float)

/** Clamps indicator geometry to [width] (with 16 dp side inset) so many-page drawers never clip or jump. */
internal fun indicatorSpacing(width: Float, count: Int, d: Float): IndicatorSpacing {
    val avail = (width - 32 * d).coerceAtLeast(0f)
    val n = maxOf(2, count)
    val lineSeg = minOf(24 * d, if (avail > 0f) avail / n else 24 * d)
    val dotStep = minOf(14 * d, if (avail > 0f) avail / (n - 1) else 14 * d)
    val baseTotal = 6 * d * n + 12 * d
    val pillGap = if (avail > 0f) ((avail - baseTotal) / (n - 1)).coerceIn(0f, 6 * d) else 6 * d
    return IndicatorSpacing(lineSeg, dotStep, pillGap)
}

/** Page indicator under the home pages or horizontal drawer pages: signal dots, dots, a sliding line or a liquid drop. */
class Indicator(
    context: Context,
    count: Int,
    private val style: String,
    private val color: Int,
    private val signal: Int = color,
    private val shadow: Boolean = true,
    private val collapseWhenSingle: Boolean = true,
) : View(context) {
    /** Temporarily hides and collapses the indicator (e.g. while drawer search replaces the pager). */
    var suppressed = false
        set(v) {
            if (field != v) {
                field = v
                updateVisibility()
            }
        }

    /** Pages shown; with one there's nothing to show, collapsing when [collapseWhenSingle] else keeping its slot. */
    var count = count
        set(v) {
            field = v
            updateVisibility()
            invalidate()
        }

    private fun updateVisibility() {
        visibility =
            when {
                suppressed -> GONE
                count > 1 -> VISIBLE
                collapseWhenSingle -> GONE
                else -> INVISIBLE
            }
    }

    init {
        updateVisibility()
    }

    var position = 0f
        set(v) {
            field = v
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = context.resources.displayMetrics.density
    private val rect = RectF()
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        if (count < 2) return
        val cy = height / 2f
        val spacing = indicatorSpacing(width.toFloat(), count, d)
        if (style == "line") {
            val seg = spacing.lineSeg
            val left = (width - seg * count) / 2
            paint.color = color and 0x55FFFFFF
            canvas.drawRoundRect(rect.apply { set(left, cy - d, left + seg * count, cy + d) }, d, d, paint)
            paint.color = color
            canvas.drawRoundRect(
                rect.apply { set(left + seg * position, cy - 1.5f * d, left + seg * (position + 1), cy + 1.5f * d) },
                d,
                d,
                paint,
            )
            return
        }
        if (style == "liquid") {
            if (shadow) paint.setShadowLayer(2 * d, 0f, 0.75f * d, 0x4D000000)
            drawLiquidIndicator(canvas, width / 2f, cy, count, position, color, spacing.dotStep, cy, paint, path)
            if (shadow) paint.clearShadowLayer()
            return
        }
        if (style == "plain" || style == "signal") {
            // A row of equal dots like a speaker grille; the current page's dot lights up: in full label colour, or in
            // the signal colour. A soft shadow under each keeps them crisp on any wallpaper, as it does for the labels.
            val r = 3 * d
            val step = spacing.dotStep
            val left = width / 2f - step * (count - 1) / 2
            if (shadow) paint.setShadowLayer(2 * d, 0f, 0.75f * d, 0x4D000000)
            for (i in 0 until count) {
                val near = (1 - kotlin.math.abs(position - i)).coerceIn(0f, 1f)
                paint.color =
                    blend(color and 0xFFFFFF or 0x80000000.toInt(), if (style == "plain") color else signal, near)
                canvas.drawCircle(left + step * i, cy, r, paint)
            }
            if (shadow) paint.clearShadowLayer()
            return
        }
        // M3-style dots: the current page stretches into a pill.
        val dot = 6 * d
        val activeExtra = 12 * d
        val gap = spacing.pillGap
        val widths = List(count) { i -> dot + activeExtra * (1 - kotlin.math.abs(position - i)).coerceIn(0f, 1f) }
        var x = (width - widths.sum() - gap * (count - 1)) / 2
        for (i in 0 until count) {
            val near = (widths[i] - dot) / activeExtra
            paint.color = color
            paint.alpha = (110 + 145 * near).toInt()
            canvas.drawRoundRect(
                rect.apply { set(x, cy - dot / 2, x + widths[i], cy + dot / 2) },
                dot / 2,
                dot / 2,
                paint,
            )
            x += widths[i] + gap
        }
    }
}

private fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Smooth minimum: two distance fields merge into one blob where they come within [k] of each other. */
private fun melt(a: Float, b: Float, k: Float): Float {
    val h = maxOf(k - abs(a - b), 0f) / k
    return minOf(a, b) - h * h * k / 4
}

/**
 * The liquid page indicator. While the page changes, a drop stretches towards the next dot, merges with it through a
 * thin neck, then lets go of the old one; it follows the finger, and overscroll pulls it against the edge. The outline
 * is found column by column on a blended distance field, so the neck and the dots it swallows stay smooth.
 * [step] is the distance between dots, [maxHalf] the room above and below [cy].
 */
internal fun drawLiquidIndicator(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    count: Int,
    position: Float,
    color: Int,
    step: Float,
    maxHalf: Float,
    paint: Paint,
    path: Path,
) {
    if (count < 2) return
    val u = step / 14f
    val rBase = 4.5f * u
    val rDot = 3f * u
    val stretch = 0.3f
    val left = cx - step * (count - 1) / 2
    val over = if (position < 0f) position else if (position > count - 1) position - (count - 1) else 0f
    val q = position.coerceIn(0f, (count - 1).toFloat())
    val i = minOf(count - 2, floor(q).toInt())
    val f = q - i
    var a = left + step * (i + smooth((f - stretch) / (1 - stretch)))
    var b = left + step * (i + smooth(f / (1 - stretch)))
    if (over < 0f) a += over * 18f * u else b += over * 18f * u
    val s = ((b - a) / step).coerceIn(0f, 1f)
    val r = rBase * (1 - 0.2f * s)
    val neck = r * (1 - 0.72f * s)
    val k = (0.2f + 4f * s) * u
    val kDot = 3.5f * u
    val dotX = FloatArray(count)
    val dotR = FloatArray(count)
    var nd = 0
    var x0 = a - r
    var x1 = b + r
    paint.style = Paint.Style.FILL
    for (j in 0 until count) {
        val x = left + step * j
        val dist = if (x < a) a - x else if (x > b) x - b else 0f
        val near = smooth(1 - (dist - r - rDot) / kDot)
        if (near > 0f && dist > 0f) {
            dotX[nd] = x
            dotR[nd] = rDot * near
            nd++
            x0 = minOf(x0, x - rDot)
            x1 = maxOf(x1, x + rDot)
        }
        paint.color = color
        paint.alpha = ((0.5f + 0.5f * near) * 255).toInt()
        canvas.drawCircle(x, cy, rDot, paint)
    }
    fun field(x: Float, y: Float): Float {
        var v = melt(hypot(x - a, y) - r, hypot(x - b, y) - r, k)
        v = melt(v, hypot(x - x.coerceIn(a, b), y) - neck, k)
        for (n in 0 until nd) v = melt(v, hypot(x - dotX[n], y) - dotR[n], kDot)
        return v
    }
    x0 -= 1f
    x1 += 1f
    val cols = ceil((x1 - x0) / (0.25f * u)).toInt().coerceIn(8, 600)
    val ys = FloatArray(cols + 1)
    for (m in 0..cols) {
        val x = x0 + (x1 - x0) * m / cols
        var lo = 0f
        var hi = minOf(8f * u, maxHalf)
        if (field(x, 0f) < 0f) {
            repeat(11) {
                val y = (lo + hi) / 2
                if (field(x, y) < 0f) lo = y else hi = y
            }
        }
        ys[m] = lo
    }
    // A contour must begin with moveTo: lineTo on an empty path starts from the canvas corner and draws a long streak.
    path.rewind()
    path.moveTo(x0, cy - ys[0])
    for (m in 1..cols) path.lineTo(x0 + (x1 - x0) * m / cols, cy - ys[m])
    for (m in cols downTo 0) path.lineTo(x0 + (x1 - x0) * m / cols, cy + ys[m])
    path.close()
    paint.color = color
    canvas.drawPath(path, paint)
}
