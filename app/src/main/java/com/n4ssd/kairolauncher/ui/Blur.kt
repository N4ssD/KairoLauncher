package com.n4ssd.kairolauncher.ui

import android.view.View
import android.view.ViewGroup
import com.n4ssd.kairolauncher.MainActivity

private var semFailed = false

/** The radius and tint each view is blurred with, for [BlurPane] to take over. */
private val blurred = java.util.WeakHashMap<View, Pair<Int, Int>>()

/** Samsung's view blur: SemBlurInfo.Builder(mode), its setters and build(), and View.semSetBlurInfo. */
private class SemBlur(
    val builder: java.lang.reflect.Constructor<*>,
    val mode: Int,
    val radius: java.lang.reflect.Method,
    val color: java.lang.reflect.Method,
    val corner: java.lang.reflect.Method,
    val build: java.lang.reflect.Method,
    val set: java.lang.reflect.Method,
)

// ponytail: One UI's private API through reflection (One UI turns Android's own cross-window blur off). If an update
// renames it, SEM_BLUR is null and panels fall back to the denser tint.
private val SEM_BLUR: SemBlur? by lazy {
    runCatching {
        val info = Class.forName("android.view.SemBlurInfo")
        val b = Class.forName("android.view.SemBlurInfo\$Builder")
        SemBlur(
            b.getConstructor(Int::class.javaPrimitiveType),
            info.getField("BLUR_MODE_WINDOW").getInt(null),
            b.getMethod("setRadius", Int::class.javaPrimitiveType),
            b.getMethod("setBackgroundColor", Int::class.javaPrimitiveType),
            b.getMethod("setBackgroundCornerRadius", Float::class.javaPrimitiveType),
            b.getMethod("build"),
            View::class.java.getMethod("semSetBlurInfo", info),
        )
    }
        .getOrNull()
}

/**
 * Frosts this view on Samsung phones: what's behind it, wallpaper included, blurred by [radius] px under a [tint],
 * clipped to [corner]. [radius] 0 removes it. Does nothing elsewhere.
 */
fun View.semBlur(radius: Int, tint: Int, corner: Float) {
    if (semFailed) return
    val s = SEM_BLUR ?: return
    if (radius <= 0) blurred.remove(this) else blurred[this] = radius to tint
    runCatching {
        s.set.invoke(
            this,
            if (radius <= 0) null
            else
                s.builder.newInstance(s.mode).let {
                    s.radius.invoke(it, radius)
                    s.color.invoke(it, tint)
                    s.corner.invoke(it, corner)
                    s.build.invoke(it)
                },
        )
    }
        .onFailure { semFailed = true }
}

/** Whether this phone can blur what's behind a single view at all (Samsung's view blur), the Blur setting aside. */
val MainActivity.canViewBlur
    get() = SEM_BLUR != null && !semFailed && !getSystemService(android.os.PowerManager::class.java).isPowerSaveMode

/** True when a single view (a menu card, the dock) can blur what's behind it: Samsung's view blur. */
val MainActivity.viewBlur
    get() = looks.on("blur") && canViewBlur

/**
 * Stands in for [card]'s blur while its shape is animated. Samsung's blur covers a view's whole layout bounds, whatever
 * its outline clips: a window growing out of an icon showed its full-size blur before itself. So the blur moves to a
 * pane under the card, whose bounds [frame] moves with the shape, and [end] hands it back.
 */
class BlurPane private constructor(private val card: View, private val host: ViewGroup, private val radius: Int, private val tint: Int) {
    private val pane = View(card.context)
    private val box = android.graphics.Rect()
    private var round = -1f

    init {
        card.semBlur(0, 0, 0f)
        // A layout pass would put the pane back to nothing: it takes its place again.
        pane.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        host.addView(pane, host.indexOfChild(card), ViewGroup.LayoutParams(0, 0))
    }

    /** The shape now, in the card's parent's coordinates. */
    fun frame(left: Int, top: Int, right: Int, bottom: Int, corner: Float, alpha: Float) {
        box.set(left, top, right, bottom)
        place()
        pane.alpha = alpha
        // The corner is part of the blur's description: rebuilt only when it has moved by a pixel or more.
        if (kotlin.math.abs(corner - round) >= 1f) {
            round = corner
            pane.semBlur(radius, tint, corner)
        }
    }

    private fun place() {
        pane.left = box.left
        pane.top = box.top
        pane.right = box.right
        pane.bottom = box.bottom
    }

    fun end(corner: Float) {
        card.semBlur(radius, tint, corner)
        pane.semBlur(0, 0, 0f)
        host.removeView(pane)
    }

    companion object {
        /** Null when [card] isn't blurred. */
        fun under(card: View): BlurPane? {
            val (radius, tint) = blurred[card] ?: return null
            val host = card.parent as? ViewGroup ?: return null
            return BlurPane(card, host, radius, tint)
        }
    }
}
