package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The mark as glass that breaks: each tap cracks it further, the third in a row shatters it, [onBreak] runs as the
 * pieces fall, and the glass makes itself whole again. Cracks left alone fade.
 */
class LogoView(context: Context, private val emblem: GlassEmblem, private val onBreak: () -> Unit) : View(context) {
    private val dp = resources.displayMetrics.density
    private var taps = 0
    private var lastTap = 0L

    /** How far the newest cracks have run, and how strong they all show. */
    private var run = 1f
    private var show = 0f
    private var motion: ValueAnimator? = null

    /** Seconds since it shattered; below 0, it is whole. */
    private var broken = -1f
    private var shards: List<Shard> = emptyList()

    private class Shard(val path: Path, val x: Float, val y: Float, val vx: Float, val vy: Float, val spin: Float)

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fade = Runnable { fadeCracks() }
    private val breath = Breath()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { tap() }
    }

    private fun tap() {
        if (broken >= 0f) return
        val now = SystemClock.uptimeMillis()
        if (now - lastTap > PAUSE) taps = 0
        lastTap = now
        taps++
        removeCallbacks(fade)
        motion?.cancel()
        performHapticFeedback(if (taps < 3) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.LONG_PRESS)
        if (taps >= 3) return shatter()
        show = 1f
        postDelayed(fade, PAUSE)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            run = 1f
            invalidate()
            return
        }
        motion = animate(0f, 1f, 130) { run = it }
    }

    private fun animate(from: Float, to: Float, ms: Long, each: (Float) -> Unit) =
        ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            interpolator = LinearInterpolator()
            addUpdateListener {
                each(it.animatedValue as Float)
                invalidate()
            }
            start()
        }

    private fun fadeCracks() {
        taps = 0
        motion =
            if (ValueAnimator.areAnimatorsEnabled()) animate(1f, 0f, 500) { show = it }
            else null.also {
                show = 0f
                invalidate()
            }
    }

    private fun gem(): RectF = RectF(GlassEmblem.GLASS).also { emblem.place(width.toFloat(), height.toFloat()).mapRect(it) }

    /** Where the finger's blow spreads from. */
    private fun impact(g: RectF) = g.left + g.width() * 0.57f to g.top + g.height() * 0.4f

    /** The point [ring] of the way out along the [i]th crack. */
    private fun point(g: RectF, i: Int, ring: Float): Pair<Float, Float> {
        val (cx, cy) = impact(g)
        val a = ANGLES[i % ANGLES.size]
        val wander = if (ring < 1f) sin(i * 7.3f + ring * 11f) * 0.12f else 0f
        val far = g.width() * ring * (1f + wander)
        return cx + cos(a + wander) * far to cy + sin(a + wander) * far
    }

    private fun shatter() {
        show = 0f
        if (!ValueAnimator.areAnimatorsEnabled() || width == 0) {
            taps = 0
            invalidate()
            onBreak()
            return
        }
        // The pieces fall past this view: its parents let them be seen.
        var p = parent
        repeat(3) {
            (p as? ViewGroup)?.clipChildren = false
            (p as? ViewGroup)?.clipToPadding = false
            p = p?.parent
        }
        val g = gem()
        val (cx, cy) = impact(g)
        fun piece(vararg at: Pair<Float, Float>): Shard {
            val path = Path()
            at.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            path.close()
            val mx = at.map { it.first }.average().toFloat().coerceIn(g.left, g.right)
            val my = at.map { it.second }.average().toFloat().coerceIn(g.top, g.bottom)
            val away = hypot(mx - cx, my - cy).coerceAtLeast(1f)
            val speed = 90f * dp * (1.2f - (away / g.width()).coerceAtMost(1f) * 0.6f)
            return Shard(path, mx, my, (mx - cx) / away * speed, (my - cy) / away * speed - 60f * dp, sin(mx + my) * 420f)
        }
        shards =
            ANGLES.indices.flatMap { i ->
                listOf(
                    piece(cx to cy, point(g, i, NEAR), point(g, i + 1, NEAR)),
                    piece(point(g, i, NEAR), point(g, i, MID), point(g, i + 1, MID), point(g, i + 1, NEAR)),
                    piece(point(g, i, MID), point(g, i, 1.6f), point(g, i + 1, 1.6f), point(g, i + 1, MID)),
                )
            }
        val picture: Bitmap = emblem.picture(width)
        fill.shader =
            BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setTranslate(0f, (height - width) / 2f) })
            }
        emblem.glass = 0f
        broken = 0f
        motion =
            animate(0f, 1.15f, 1150) {
                broken = it
                // Whole again as the last pieces go.
                val back = ((it - 0.75f) / 0.4f).coerceIn(0f, 1f)
                emblem.glass = back
                emblem.drop = (1f - back) * 36f
                if (it >= 1.15f) {
                    broken = -1f
                    taps = 0
                    shards = emptyList()
                }
            }
        postDelayed({ onBreak() }, 650)
    }

    override fun onDraw(canvas: Canvas) {
        // For as long as the mark shows: the light goes round matte and glass, the OLED's breathes.
        if (!emblem.travels) breath.drive(this, emblem)
        else if (ValueAnimator.areAnimatorsEnabled()) {
            emblem.turn = (SystemClock.uptimeMillis() % TURN) / TURN.toFloat()
            postInvalidateOnAnimation()
        }
        emblem.setBounds(0, 0, width, height)
        emblem.draw(canvas)
        if (show > 0f) cracks(canvas)
        if (broken >= 0f) pieces(canvas)
    }

    private fun cracks(canvas: Canvas) {
        val g = gem()
        val (cx, cy) = impact(g)
        val round = g.width() * GlassEmblem.GLASS_ROUND / GlassEmblem.GLASS.width()
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(g, round, round, Path.Direction.CW) })
        val path = Path()
        val first = taps < 2
        ANGLES.indices.forEach { i ->
            if (first && i % 2 != 0) return@forEach
            // The first blow's cracks stop short; the second runs them, and new ones between, to the edges.
            val ends = if (first) floatArrayOf(NEAR, MID * run.coerceAtLeast(0.3f)) else floatArrayOf(NEAR, MID, 1.6f)
            path.moveTo(cx, cy)
            ends.forEach { ring ->
                val (x, y) = point(g, i, ring)
                path.lineTo(x, y)
            }
            if (!first && run > 0.6f) {
                val (ax, ay) = point(g, i, NEAR)
                val (bx, by) = point(g, i + 1, NEAR)
                path.moveTo(ax, ay)
                path.lineTo(bx, by)
            }
        }
        line.strokeWidth = 1.6f * dp
        line.color = Color.argb((110 * show).roundToInt(), 0, 0, 20)
        canvas.save()
        canvas.translate(dp * 0.7f, dp * 0.7f)
        canvas.drawPath(path, line)
        canvas.restore()
        line.strokeWidth = 0.9f * dp
        line.color = Color.argb((225 * show).roundToInt(), 255, 255, 255)
        canvas.drawPath(path, line)
        canvas.restore()
    }

    private fun pieces(canvas: Canvas) {
        val t = broken
        val (cx, cy) = impact(gem())
        val round = gem().width() * (GlassEmblem.GLASS_ROUND - 3f) / GlassEmblem.GLASS.width()
        val whole = Path().apply { addRoundRect(gem(), round, round, Path.Direction.CW) }
        fill.alpha = ((1f - (t - 0.45f) / 0.55f).coerceIn(0f, 1f) * 255).roundToInt()
        val cut = Path()
        for (s in shards) {
            if (fill.alpha == 0) break
            canvas.save()
            canvas.translate(s.vx * t, s.vy * t + 420f * dp * t * t)
            canvas.rotate(s.spin * t, s.x, s.y)
            cut.op(s.path, whole, Path.Op.INTERSECT)
            canvas.drawPath(cut, fill)
            canvas.restore()
        }
        val flash = (1f - t / 0.22f).coerceIn(0f, 1f)
        if (flash > 0f) {
            line.style = Paint.Style.FILL
            line.color = Color.argb((230 * flash).roundToInt(), 255, 255, 255)
            canvas.drawCircle(cx, cy, gem().width() * (0.25f + t * 3f), line)
            line.style = Paint.Style.STROKE
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(fade)
        motion?.cancel()
        emblem.glass = 1f
        emblem.drop = 0f
        super.onDetachedFromWindow()
    }

    private companion object {
        /** One turn of the light, ms. */
        const val TURN = 3000L

        /** How long the glass waits for the next tap. */
        const val PAUSE = 900L

        /** How far out the first and second rings of the break are, as parts of the glass's width. */
        const val NEAR = 0.2f
        const val MID = 0.45f

        val ANGLES = floatArrayOf(-2.9f, -2.2f, -1.45f, -0.75f, -0.1f, 0.65f, 1.35f, 2.05f, 2.7f)
    }
}
