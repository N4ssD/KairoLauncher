package com.n4ssd.kairolauncher.home

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.os.Build
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import com.n4ssd.kairolauncher.MainActivity

/**
 * Home as layers that move together: [move] sinks the pages and the dock back (the fluid long press), and [opening] and
 * [returning] give an app opening and closing its depth, with a blur and a dim (see [applyDepth]). The wallpaper follows
 * on Android 12+ ([WallpaperManager.setWallpaperZoomOut]); a wallpaper that ignores it stays still. With animations off
 * everything jumps.
 */
class HomeMotion(private val a: MainActivity) {
    private companion object {
        /** How long home takes to sink behind an app and to come back. */
        const val DEPTH_MS = 450L
    }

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

    private fun wanted() = a.looks.on("appZoom") && a.looks.str("launchAnim") != "none"

    /** How far home sits behind the app opening: 0 at rest, 1 under it. */
    private var depth = 0f
    private var scrim: android.graphics.drawable.ColorDrawable? = null
    private var blurred = -1

    /**
     * Home sinks into depth: its layers move by different amounts (pages and icons most, the dock a little less and a
     * touch lower, the wallpaper least), it blurs and dims a little. Blur is RenderEffect (Android 12+, as the drawer's),
     * only with "Blur home behind panels" on and not in battery saver; the radius moves in whole steps so the effect is
     * rebuilt only when it changes.
     */
    private fun applyDepth(d: Float) {
        depth = d
        // The whole screen, not only home's pages: an app opened from the drawer or from a folder sinks what it leaves.
        val c = a.root
        val s = 1f - 0.05f * d
        c.scaleX = s
        c.scaleY = s
        // The dock recedes less than the pages: net 0.98, and sits a little low.
        val dockBox = a.dockBox
        dockBox.scaleX = 1f + 0.03f * d
        dockBox.scaleY = 1f + 0.03f * d
        dockBox.translationY = 8 * a.dp * d
        zoomWallpaper(s)
        if (Build.VERSION.SDK_INT >= 31) {
            val r =
                if (d > 0f && a.looks.on("blur") && a.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode != true)
                    (kotlin.math.round(12 * d) * a.dp).toInt()
                else 0
            if (r != blurred) {
                blurred = r
                c.setRenderEffect(
                    if (r > 0) android.graphics.RenderEffect.createBlurEffect(r.toFloat(), r.toFloat(), android.graphics.Shader.TileMode.CLAMP)
                    else null,
                )
            }
        }
        val dim = scrim ?: android.graphics.drawable.ColorDrawable(0xFF080A10.toInt()).also {
            val decor = a.window.decorView as ViewGroup
            it.setBounds(0, 0, decor.width, decor.height)
            decor.overlay.add(it)
            scrim = it
        }
        dim.alpha = (255 * 0.28f * d).toInt()
        if (d == 0f) {
            (a.window.decorView as ViewGroup).overlay.remove(dim)
            scrim = null
        }
    }

    private fun depthTo(target: Float, ms: Long, ease: TimeInterpolator) {
        anim?.cancel()
        val from = depth
        if (!ValueAnimator.areAnimatorsEnabled()) {
            applyDepth(target)
            return
        }
        anim =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ms
                interpolator = ease
                addUpdateListener { applyDepth(from + (target - from) * it.animatedValue as Float) }
                start()
            }
    }

    /** An app is opening from home: home sinks into depth behind it. */
    fun opening() {
        if (!wanted()) return
        away = true
        depthTo(1f, DEPTH_MS, DecelerateInterpolator(1.6f))
        // A launch that never took home away (split screen, a refusal): home comes back by itself.
        a.content.postDelayed({ if (away && a.resumed) returning() }, 1600)
    }

    /** Back on home: the blur lifts, the light returns and the layers settle, as slowly as they went. */
    fun returning() {
        if (!away) return
        away = false
        depthTo(0f, DEPTH_MS, AccelerateDecelerateInterpolator())
    }
}
