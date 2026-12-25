package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import com.n4ssd.kairolauncher.SecretMode

/** One turn of the light around the search bar. */
private const val TURN_MS = 3500L

/** Thirty frames a second are enough for a light this slow, and half the battery of sixty. */
private const val FRAME_MS = 33L

/**
 * The light that goes round the rim of the search bar, after motion-ui's border beam (MIT, see THIRD_PARTY_NOTICES.md).
 * A foreground: it takes no touch, and only asks for its next frame when it has been drawn, so it rests while the bar
 * is off screen. Nothing is drawn while Android's animations are off.
 */
class SearchBeam(private val host: View, private val radius: Float, private val stroke: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val turn = Matrix()
    private var sweep: SweepGradient? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        sweep =
            SweepGradient(
                bounds.exactCenterX(),
                bounds.exactCenterY(),
                intArrayOf(0x005B8CFF, 0x005B8CFF, 0xFF5B8CFF.toInt(), 0xFFC06CFF.toInt(), -1, 0x00FFFFFF),
                floatArrayOf(0f, 0.68f, 0.82f, 0.92f, 0.985f, 1f),
            )
        paint.shader = sweep
    }

    override fun draw(canvas: Canvas) {
        // Its bar has burst (see SecretMode): no light left around nothing.
        if (SecretMode.active) return
        val sweep = sweep ?: return
        if (!ValueAnimator.areAnimatorsEnabled()) return
        turn.setRotate(
            SystemClock.uptimeMillis() % TURN_MS * 360f / TURN_MS,
            bounds.exactCenterX(),
            bounds.exactCenterY(),
        )
        sweep.setLocalMatrix(turn)
        paint.strokeWidth = stroke
        val half = stroke / 2
        val r = minOf(radius, bounds.height() / 2f)
        canvas.drawRoundRect(
            bounds.left + half,
            bounds.top + half,
            bounds.right - half,
            bounds.bottom - half,
            r,
            r,
            paint,
        )
        host.postInvalidateDelayed(FRAME_MS)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
