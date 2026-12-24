package com.n4ssd.kairolauncher.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/** A ground whose halo goes up with the page it is behind. */
interface Scrolling {
    var shift: Float
}

/**
 * The mat ground the mark is sunk in: a night blue going down to near black, a soft halo above the mark, a fine grain.
 * [dp] is the screen's density.
 */
class MarkBackdrop(private val dp: Float) : Drawable(), Scrolling {
    override var shift = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    /** The middle of the mark, in the ground's own pixels; unset, the halo sits toward the top right. */
    private var atX = Float.NaN
    private var atY = Float.NaN

    /** How much of the halo shows, 0 to 1. */
    var light = 1f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    fun centre(x: Float, y: Float) {
        if (x == atX && y == atY) return
        atX = x
        atY = y
        invalidateSelf()
    }

    private val ground = Paint(Paint.DITHER_FLAG)
    private val halo = Paint(Paint.DITHER_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val grain =
        Paint().apply {
            shader = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            alpha = 4
        }
    private val move = Matrix()
    private var glow: RadialGradient? = null

    /** The halo's widest reach, across. */
    private var reach = 1f

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        // Two levels under the colours asked for: the grain gives them back.
        ground.shader =
            LinearGradient(0f, 0f, 0f, bounds.height().toFloat(), 0xFF0E0E15.toInt(), 0xFF04040A.toInt(), Shader.TileMode.CLAMP)
        reach = 850f * minOf(bounds.width(), bounds.height()) / 1122f
        val stops = FloatArray(11) { it / 10f }
        val colors = IntArray(11) { i -> (if (i == 10) 0 else (255 * exp(-(2.5f * stops[i]) * (2.5f * stops[i]))).roundToInt()) shl 24 or 0x111213 }
        glow = RadialGradient(0f, 0f, reach.coerceAtLeast(1f), colors, stops, Shader.TileMode.CLAMP)
        halo.shader = glow
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRect(b, ground)
        val x = if (atX.isNaN()) b.width() * 0.8f else atX
        val y = (if (atY.isNaN()) b.height() * 0.15f else atY) - 14f * dp - shift
        if (light > 0f) {
            // Taller than wide, as the light falls.
            move.setScale(1f, 460f / 340f)
            move.postTranslate(b.left + x, b.top + y)
            glow?.setLocalMatrix(move)
            halo.alpha = (light.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawRect(b, halo)
        }
        canvas.drawRect(b, grain)
    }

    override fun setAlpha(alpha: Int) {
        ground.alpha = alpha
    }

    override fun setColorFilter(filter: android.graphics.ColorFilter?) {
        ground.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        val noise: Bitmap by lazy {
            val side = 192
            val random = Random(5)
            val pixels = IntArray(side * side) { random.nextInt(256).let { g -> (0xFF shl 24) or (g shl 16) or (g shl 8) or g } }
            Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
        }
    }
}
