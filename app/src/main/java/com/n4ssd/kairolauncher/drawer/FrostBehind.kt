package com.n4ssd.kairolauncher.drawer

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View

/**
 * Frosted glass for a bar that lies over the list: what [list] last drew under [bar], blurred, then [face] as its tint.
 * [list] and [bar] are children of the same view.
 */
@android.annotation.TargetApi(31)
internal class FrostBehind(
    private val face: Drawable,
    private val bar: View,
    private val list: View,
    private val page: () -> RenderNode?,
    private val corner: Float,
    dp: Float,
) : Drawable() {
    private val blurred =
        RenderNode("frost").apply {
            setRenderEffect(RenderEffect.createBlurEffect(14 * dp, 14 * dp, Shader.TileMode.CLAMP))
        }
    private val shape = Path()
    private var opacity = 255

    override fun draw(canvas: Canvas) {
        val b = bounds
        val under = page()
        if (under != null && opacity > 0 && canvas.isHardwareAccelerated && !b.isEmpty) {
            blurred.setPosition(b)
            blurred.alpha = opacity / 255f
            val c = blurred.beginRecording()
            try {
                c.translate(list.x - bar.x, list.y - bar.y)
                c.drawRenderNode(under)
            } finally {
                blurred.endRecording()
            }
            shape.rewind()
            shape.addRoundRect(RectF(b), corner, corner, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(shape)
            canvas.drawRenderNode(blurred)
            canvas.restore()
        }
        face.bounds = b
        face.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {
        if (opacity == alpha) return
        opacity = alpha
        face.alpha = alpha
        invalidateSelf()
    }

    override fun getAlpha() = opacity

    override fun setColorFilter(colorFilter: ColorFilter?) {
        face.colorFilter = colorFilter
    }

    override fun getPadding(padding: android.graphics.Rect) = face.getPadding(padding)

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
