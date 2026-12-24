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

/** A ground whose light goes up with the page it is behind. */
interface Scrolling {
    var shift: Float
}

/**
 * The ground the mark is sunk in, as [style] has it: satin graphite, the darker ground under glass, or the near black of
 * the OLED; by [day] a near white with a hint of [color], the same under every style. Lit softly from the top left, with
 * a fine grain.
 */
class MarkBackdrop(private val style: MarkStyle, private val color: MarkColor, private val day: Boolean) : Drawable(), Scrolling {
    override var shift = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    /** How much of the light from the corner shows, 0 to 1. */
    var light = 1f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    private val ground = Paint(Paint.DITHER_FLAG)
    private val halo = Paint(Paint.DITHER_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val grain =
        Paint().apply {
            shader = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            alpha = if (this@MarkBackdrop.style == MarkStyle.MAT) 7 else 4
        }
    private val move = Matrix()
    private var glow: RadialGradient? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        // The colours of the reference, top and bottom, and its light from the corner.
        val (top, bottom, lit) =
            if (day)
                when (color) {
                    MarkColor.VIOLET -> Triple(0xFFEEEFF6, 0xFFEBECF3, 0x0A0906)
                    MarkColor.JADE -> Triple(0xFFEDEFF3, 0xFFE8EAF0, 0x090807)
                    MarkColor.ROUGE -> Triple(0xFFEAECF2, 0xFFE6E8EF, 0x0C0A08)
                    MarkColor.CORAIL -> Triple(0xFFECEEF5, 0xFFEAECF4, 0x0C0B08)
                    MarkColor.ARDOISE -> Triple(0xFFECEFF6, 0xFFE5E8F1, 0x0A0906)
                    MarkColor.TAUPE -> Triple(0xFFEBECF1, 0xFFE7E8ED, 0x090807)
                }
            else
                when (style) {
                    MarkStyle.MAT -> Triple(0xFF33333F, 0xFF2B2B36, 0x1D1D21)
                    MarkStyle.GLASS -> Triple(0xFF1B1B25, 0xFF13131C, 0x10101A)
                    MarkStyle.OLED -> Triple(0xFF100F19, 0xFF09090F, 0x08080C)
                }
        ground.shader = LinearGradient(0f, 0f, 0f, bounds.height().toFloat(), top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
        val reach = minOf(bounds.width(), bounds.height()).coerceAtLeast(1) * 1.1f
        val stops = FloatArray(11) { it / 10f }
        val colors = IntArray(11) { i -> (if (i == 10) 0 else (255 * exp(-(2.2f * stops[i]) * (2.2f * stops[i]))).roundToInt()) shl 24 or lit }
        glow = RadialGradient(0f, 0f, reach, colors, stops, Shader.TileMode.CLAMP)
        halo.shader = glow
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRect(b, ground)
        if (light > 0f) {
            move.setTranslate(b.left.toFloat(), b.top - shift)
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
