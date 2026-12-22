package com.n4ssd.kairolauncher.home

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.os.Build
import android.view.animation.OvershootInterpolator
import com.n4ssd.kairolauncher.MainActivity

/**
 * Home as one piece that sinks back and returns: the pages and the dock ([MainActivity.content]) scale and fade, and the
 * wallpaper follows (Android 12+, [WallpaperManager.setWallpaperZoomOut]; a wallpaper that ignores it stays still). Used
 * by the fluid long press and by an app opening and closing ("appZoom"). With animations off it jumps.
 */
class HomeMotion(private val a: MainActivity) {
    private var anim: ValueAnimator? = null
    private var lastZoom = -1f

    /** Home left for an app and not yet back: the way back has something to undo. */
    private var away = false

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

    private fun wanted() =
        a.looks.on("appZoom") && a.looks.str("launchAnim") != "none" && a.drawerOrNull?.visible != true && a.overlay == null

    /** An app is opening from home: home sinks back and fades behind it. */
    fun opening() {
        if (!wanted()) return
        away = true
        centre()
        move(0.92f, 0f, 260, android.view.animation.AccelerateDecelerateInterpolator())
        // A launch that never took home away (split screen, a refusal): home comes back by itself.
        a.content.postDelayed({ if (away && a.resumed) returning() }, 1600)
    }

    /** Back on home: it comes forward from behind with a small bounce, wallpaper with it. */
    fun returning() {
        if (!away) return
        away = false
        move(1f, 1f, 450, OvershootInterpolator(1.5f))
    }
}
