package com.n4ssd.kairolauncher.home

import android.animation.ValueAnimator
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.Screen

/**
 * Folding or unfolding rebuilds home on the other screen. So it doesn't jump, the old screen's icons are remembered as
 * fractions of the screen as it goes ([remember]); the new home then plays them gliding from there to their place on the
 * new grid, the ones the old screen didn't show fading in ([play]).
 */
object FoldMotion {
    private class Memory(val screen: Screen, val at: Long, val spots: Map<String, RectF>)

    private var last: Memory? = null
    private const val MAX_AGE_MS = 8000L
    private const val GLIDE_MS = 420L
    private val curve = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    /** What an item is called across screens: its place differs from one to the other, never this. Null: no motion. */
    private fun Item.moveKey(): String? =
        when {
            isApp -> "$pkg/$cls/$user"
            folder -> "f:$label:${children.size}"
            isShortcut -> "s:$user/$pkg/$shortcutId"
            isAction -> "a:$action:$label"
            else -> null
        }

    /** Home is going: where each icon on show stands, as fractions of the window. */
    fun remember(a: MainActivity) {
        // A glide that can't be prepared is no reason to fail while home is being torn down.
        runCatching { rememberSpots(a) }
    }

    private fun rememberSpots(a: MainActivity) {
        if (!a.hasRoot) return
        val w = a.root.width.toFloat()
        val h = a.root.height.toFloat()
        if (w <= 0 || h <= 0) return
        val spots = HashMap<String, RectF>()
        for ((item, v) in a.views) {
            val key = item.moveKey() ?: continue
            if (!v.isLaidOut || v.width <= 0 || !v.isShown) continue
            val r = a.homeMenus.screenRect(v)
            spots[key] = RectF(r.left / w, r.top / h, r.right / w, r.bottom / h)
        }
        last = Memory(a.store.screen, System.currentTimeMillis(), spots)
    }

    /**
     * Once home is laid out on the new screen, and before its first frame is drawn: sets each icon where it was and
     * glides it home. Nothing is played when the screen didn't change, or nothing was remembered.
     */
    fun play(a: MainActivity) {
        val mem = last ?: return
        last = null
        if (mem.screen == a.store.screen || System.currentTimeMillis() - mem.at > MAX_AGE_MS) return
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val decor = a.window.decorView
        var tries = 0
        decor.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val ready = a.hasRoot && a.root.width > 0 && a.views.values.any { it.isLaidOut && it.width > 0 }
                    if (!ready && ++tries < 30) return true
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    // A glide that fails is no reason to fail the unfolding: the icons just stay where they belong.
                    if (ready && !a.isDestroyed) runCatching { start(a, mem) }.onFailure { settle(a) }
                    return true
                }
            },
        )
    }

    /** Puts every icon back as it is at rest, after a glide that could not be played. */
    private fun settle(a: MainActivity) {
        for (v in a.views.values.toList()) {
            v.animate().cancel()
            v.translationX = 0f
            v.translationY = 0f
            v.scaleX = 1f
            v.scaleY = 1f
            v.alpha = 1f
        }
    }

    private fun start(a: MainActivity, mem: Memory) {
        val w = a.root.width.toFloat()
        val h = a.root.height.toFloat()
        // Icons leave their cell for a while: the parents must not cut them off.
        val unclipped = ArrayList<Pair<ViewGroup, Boolean>>()
        fun release(v: View) {
            var p = v.parent as? ViewGroup
            while (p != null) {
                if (unclipped.none { it.first === p }) {
                    unclipped += p to p.clipChildren
                    p.clipChildren = false
                }
                p = p.parent as? ViewGroup
            }
        }
        var longest = 0L
        for ((item, v) in a.views.entries.toList()) {
            if (!v.isLaidOut || v.width <= 0 || !v.isShown) continue
            release(v)
            val from = item.moveKey()?.let { mem.spots[it] }
            if (from != null) {
                val now = a.homeMenus.screenRect(v)
                val dx = from.centerX() * w - now.exactCenterX()
                val dy = from.centerY() * h - now.exactCenterY()
                val s = (from.width() * w / v.width).coerceIn(0.5f, 2f)
                v.translationX = dx
                v.translationY = dy
                v.scaleX = s
                v.scaleY = s
                v.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(GLIDE_MS)
                    .setInterpolator(curve)
                    .start()
                longest = maxOf(longest, GLIDE_MS)
            } else {
                // Not on the old screen: it comes in once the others are on their way.
                v.alpha = 0f
                v.animate().alpha(1f).setStartDelay(180).setDuration(260).start()
                longest = maxOf(longest, 440L)
            }
        }
        a.root.postDelayed({ unclipped.forEach { (p, c) -> p.clipChildren = c } }, longest + 60)
    }
}
