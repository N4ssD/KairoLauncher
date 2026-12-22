package com.n4ssd.kairolauncher.home

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.os.Build
import com.n4ssd.kairolauncher.MainActivity

/**
 * Home sinking back as one layer: [move] is the fluid long press, which scales the pages and the dock down about the
 * pressed icon. The wallpaper follows on Android 12+ ([WallpaperManager.setWallpaperZoomOut]); a wallpaper that ignores
 * it stays still. With animations off everything jumps.
 */
class HomeMotion(private val a: MainActivity) {
    private var anim: ValueAnimator? = null
    private var lastZoom = -1f

    /**
     * Moves home to [scale] and [alpha] over [ms]; a move already running is taken over from where it is. Home scales
     * about [around] (a point of the screen) when given, so that the icon pressed stays under the menu that opens from
     * it; otherwise about its centre.
     */
    fun move(scale: Float, alpha: Float, ms: Long, ease: TimeInterpolator, around: android.view.View? = null) {
        anim?.cancel()
        val c = a.content
        val s0 = c.scaleX
        val a0 = c.alpha
        if (around != null && c.width > 0) {
            val me = IntArray(2).also(c::getLocationOnScreen)
            val at = IntArray(2).also(around::getLocationOnScreen)
            c.pivotX = at[0] - me[0] + around.width / 2f
            c.pivotY = at[1] - me[1] + around.height / 2f
        }
        if (ms <= 0 || !ValueAnimator.areAnimatorsEnabled()) {
            set(scale, alpha)
            if (scale == 1f) centre()
            return
        }
        anim =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ms
                interpolator = ease
                addUpdateListener {
                    val f = it.animatedValue as Float
                    set(s0 + (scale - s0) * f, a0 + (alpha - a0) * f)
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            if (scale == 1f && anim === animation) centre()
                        }
                    }
                )
                start()
            }
    }

    /** Back to scaling about its centre, which is what the pivot is when nothing has set it. */
    private fun centre() {
        val c = a.content
        if (Build.VERSION.SDK_INT >= 28) c.resetPivot() else {
            c.pivotX = c.width / 2f
            c.pivotY = c.height / 2f
        }
    }

    private fun set(scale: Float, alpha: Float) {
        val c = a.content
        c.scaleX = scale
        c.scaleY = scale
        c.alpha = alpha.coerceIn(0f, 1f)
        zoomWallpaper(scale)
    }

    /** The wallpaper only zooms out: it follows home sinking back, and rests at 1. */
    private fun zoomWallpaper(scale: Float) {
        if (Build.VERSION.SDK_INT < 31) return
        val z = ((1f - scale) * 4f).coerceIn(0f, 1f)
        if (kotlin.math.abs(z - lastZoom) < 0.01f && z != 0f) return
        lastZoom = z
        // Not in the public SDK stubs: reached by name, and a phone without it keeps the wallpaper still.
        runCatching {
            WallpaperManager::class.java
                .getMethod("setWallpaperZoomOut", android.os.IBinder::class.java, Float::class.javaPrimitiveType)
                .invoke(WallpaperManager.getInstance(a), a.window.decorView.windowToken, z)
        }
    }
}
