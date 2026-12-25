package com.n4ssd.kairolauncher.icons

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** A faint shape and the lines over it, ready to draw. */
private class Duo(val faint: Path, val lines: Path)

private val parsed = HashMap<String, Duo>()

/** [DUOTONE]'s paths are only M, L, C and Z with whole numbers: read them without the SVG grammar. */
private fun pathOf(data: String) =
    Path().apply {
        var i = 0
        fun number(): Float {
            while (data[i] == ' ') i++
            val minus = data[i] == '-'
            if (minus) i++
            var v = 0
            while (i < data.length && data[i] in '0'..'9') v = v * 10 + (data[i++] - '0')
            return (if (minus) -v else v).toFloat()
        }
        while (i < data.length) {
            when (data[i++]) {
                'M' -> moveTo(number(), number())
                'L' -> lineTo(number(), number())
                'C' -> cubicTo(number(), number(), number(), number(), number(), number())
                else -> close()
            }
        }
    }

private fun duotone(name: String): Duo? =
    parsed[name] ?: DUOTONE[name]?.let { (faint, lines) -> Duo(pathOf(faint), pathOf(lines)).also { parsed[name] = it } }

/** How much of the ink the faint shape of a two-tone sign keeps. */
private const val FAINT = 0.28f

/**
 * Kairo's signs, two-tone: a faint shape under round lines. Most are Phosphor's ([DUOTONE]); the simple marks and the
 * small diagrams of Kairo's own settings are drawn here on a 24-unit grid with 2-unit strokes, in the same manner.
 */
class Symbol(private val name: String, private val color: Int, private val size: Int) : Drawable() {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private var opacity = 255
    private var ink = color
    private val tmpRect = RectF()
    private val tmpPath = Path()
    private lateinit var c: Canvas

    override fun getIntrinsicWidth() = size

    override fun getIntrinsicHeight() = size

    private fun stroke() {
        paint.style = Paint.Style.STROKE
    }

    private fun fill() {
        paint.style = Paint.Style.FILL
    }

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        stroke()
        c.drawLine(x1, y1, x2, y2, paint)
    }

    private fun circle(x: Float, y: Float, r: Float) {
        faint { c.drawCircle(x, y, r, paint) }
        stroke()
        c.drawCircle(x, y, r, paint)
    }

    private fun dot(x: Float, y: Float, r: Float = 1.7f) {
        fill()
        c.drawCircle(x, y, r, paint)
    }

    private fun rect(l: Float, t: Float, r: Float, b: Float, rad: Float, filled: Boolean = false) {
        tmpRect.set(l, t, r, b)
        if (filled) fill()
        else {
            faint { c.drawRoundRect(tmpRect, rad, rad, paint) }
            stroke()
        }
        c.drawRoundRect(tmpRect, rad, rad, paint)
    }

    private fun arc(l: Float, t: Float, r: Float, b: Float, start: Float, sweep: Float) {
        stroke()
        tmpRect.set(l, t, r, b)
        c.drawArc(tmpRect, start, sweep, false, paint)
    }

    private fun poly(vararg p: Float, close: Boolean = false, filled: Boolean = false) {
        tmpPath.rewind()
        tmpPath.moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) tmpPath.lineTo(p[i], p[i + 1])
        if (close) tmpPath.close()
        if (filled) fill() else stroke()
        c.drawPath(tmpPath, paint)
    }

    private fun path(filled: Boolean = false, build: Path.() -> Unit) {
        if (filled) fill() else stroke()
        tmpPath.rewind()
        tmpPath.build()
        c.drawPath(tmpPath, paint)
    }

    private fun eye() {
        path {
            moveTo(2f, 12f)
            quadTo(12f, 2.5f, 22f, 12f)
            quadTo(12f, 21.5f, 2f, 12f)
            close()
        }
        circle(12f, 12f, 3f)
    }

    private fun drawDuotone(canvas: Canvas, duo: Duo) {
        canvas.save()
        canvas.scale(24f / 256f, 24f / 256f)
        paint.style = Paint.Style.FILL
        val alpha = paint.alpha
        paint.alpha = (alpha * FAINT).toInt()
        canvas.drawPath(duo.faint, paint)
        paint.alpha = alpha
        canvas.drawPath(duo.lines, paint)
        canvas.restore()
    }

    /** The faint shape inside one of the diagrams drawn here. */
    private inline fun faint(shape: () -> Unit) {
        val alpha = paint.alpha
        paint.alpha = (alpha * FAINT).toInt()
        paint.style = Paint.Style.FILL
        shape()
        paint.alpha = alpha
    }

    override fun draw(canvas: Canvas) {
        c = canvas
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        paint.color = ink
        paint.alpha = (ink ushr 24) * opacity / 255
        // The back arrow points the way back: right in right-to-left languages.
        if (name == "back" && layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, 12f, 12f)
        val duo = duotone(name)
        if (duo != null) drawDuotone(canvas, duo) else
        when (name) {
            "add" -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }
            "close" -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            "back" -> {
                line(19f, 12f, 5f, 12f)
                poly(11f, 6f, 5f, 12f, 11f, 18f)
            }
            "right" -> poly(9f, 6f, 15f, 12f, 9f, 18f)
            "up" -> {
                line(12f, 19f, 12f, 5f)
                poly(6f, 11f, 12f, 5f, 18f, 11f)
            }
            "down" -> {
                line(12f, 5f, 12f, 19f)
                poly(6f, 13f, 12f, 19f, 18f, 13f)
            }
            "check" -> poly(5f, 12.5f, 10f, 17.5f, 19f, 7f)
            "more" -> {
                dot(12f, 5f)
                dot(12f, 12f)
                dot(12f, 19f)
            }
            "drag" -> for (x in listOf(9f, 15f)) for (y in listOf(6f, 12f, 18f)) dot(x, y, 1.6f)
            "none" -> {
                circle(12f, 12f, 8f)
                line(6.5f, 17.5f, 17.5f, 6.5f)
            }
            "shape_rect" -> rect(3f, 8f, 21f, 16f, 0f)
            "shape_rounded" -> rect(4f, 6f, 20f, 18f, 5f)
            "shape_pill" -> rect(3f, 8f, 21f, 16f, 4f, filled = true)
            "shape_square" -> rect(4f, 4f, 20f, 20f, 2f)
            "shape_disc" -> dot(12f, 12f, 8f)
            "shape_card" -> {
                rect(3f, 6f, 21f, 18f, 3f)
                line(3f, 11f, 21f, 11f)
            }
            "border" -> circle(12f, 12f, 8f)
            "platform" -> {
                circle(12f, 9f, 4f)
                arc(3f, 6f, 21f, 20f, 0f, 180f)
            }
            "glass" -> {
                rect(3f, 8f, 21f, 16f, 4f)
                line(8f, 14f, 11f, 10f)
                line(13f, 14f, 15f, 11f)
            }
            "corner" ->
                path {
                    moveTo(4f, 20f)
                    lineTo(4f, 11f)
                    quadTo(4f, 4f, 11f, 4f)
                    lineTo(20f, 4f)
                }
            "shadow" -> {
                rect(4f, 4f, 17f, 17f, 3f)
                poly(20f, 9f, 20f, 20f, 9f, 20f)
            }
            "screen_top", "screen_bottom", "screen_above", "screen_below" -> {
                rect(5f, 2f, 19f, 22f, 3f)
                val y = when (name) { "screen_top" -> 4.5f; "screen_bottom" -> 12f; "screen_above" -> 14.5f; else -> 18f }
                rect(8f, y, 16f, y + 2f, 1f, filled = true)
                if (name != "screen_top") line(8f, if (name == "screen_below") 16f else 18.5f, 16f, if (name == "screen_below") 16f else 18.5f)
            }
            "screen_right" -> {
                rect(5f, 2f, 19f, 22f, 3f)
                rect(14f, 6f, 16.5f, 18f, 1f, filled = true)
            }
            else -> dot(12f, 12f, 4f)
        }
        canvas.restore()
    }

    /** A new ink for the same sign: the search's magnifier turns from white to the bar's colour. */
    override fun setTint(tintColor: Int) {
        ink = tintColor
        invalidateSelf()
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha
        invalidateSelf()
    }

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Required override") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
