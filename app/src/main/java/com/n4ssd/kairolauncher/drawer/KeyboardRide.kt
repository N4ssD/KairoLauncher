package com.n4ssd.kairolauncher.drawer

import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsAnimation

/**
 * Carries [host]'s bottom padding with the keyboard, frame by frame, so the search bar stays on it and the list shrinks
 * and grows along instead of jumping to where it will end up.
 *
 * The insets arrive at their final value before the keyboard moves (the host pads itself by them as usual); this puts
 * the padding back where it was and walks it there with the keyboard's own animation.
 */
@android.annotation.TargetApi(30)
internal class KeyboardRide(private val host: View) :
    WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
    /** True while the keyboard is moving: the list's height is on its way, not one to measure rows from. */
    var riding = false
        private set

    private var from = 0
    private var to = 0

    override fun onPrepare(animation: WindowInsetsAnimation) {
        if (animation.typeMask and WindowInsets.Type.ime() == 0) return
        from = host.paddingBottom
        riding = true
    }

    override fun onStart(
        animation: WindowInsetsAnimation,
        bounds: WindowInsetsAnimation.Bounds,
    ): WindowInsetsAnimation.Bounds {
        if (animation.typeMask and WindowInsets.Type.ime() != 0) {
            to = host.paddingBottom
            pad(from)
        }
        return bounds
    }

    override fun onProgress(insets: WindowInsets, running: MutableList<WindowInsetsAnimation>): WindowInsets {
        val keyboard = running.firstOrNull { it.typeMask and WindowInsets.Type.ime() != 0 }
        if (riding && keyboard != null) pad(from + ((to - from) * keyboard.interpolatedFraction).toInt())
        return insets
    }

    override fun onEnd(animation: WindowInsetsAnimation) {
        if (animation.typeMask and WindowInsets.Type.ime() == 0 || !riding) return
        riding = false
        pad(to)
        host.requestLayout()
    }

    private fun pad(bottom: Int) = host.setPadding(host.paddingLeft, host.paddingTop, host.paddingRight, bottom)
}
