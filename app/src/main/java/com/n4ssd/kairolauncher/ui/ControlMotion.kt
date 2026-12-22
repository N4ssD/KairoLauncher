package com.n4ssd.kairolauncher.ui

import com.n4ssd.kairolauncher.model.Looks
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a switch's thumb, a selector's pill and the drawer's tab pill move to their new place ("Controls motion"):
 * [STRETCH], the end it moves toward goes first and the other follows; [SPRING], the whole pill moves as one on a
 * spring (the one in motion-ui-skill's segmented control); [OFF], it jumps.
 */
object ControlMotion {
    const val STRETCH = "stretch"
    const val SPRING = "spring"
    const val OFF = "off"

    fun mode(looks: Looks): String = looks.str("controlMotion")

    /** How long a move lasts in [mode], in ms (1 when it jumps). */
    fun millis(mode: String): Long =
        when (mode) {
            STRETCH -> 460
            SPRING -> 520
            else -> 1
        }

    /**
     * How far along its way each end of a move has got at [t] (0 to 1 of its time), 0 where it started and 1 where it
     * arrives: the low end's and the high end's, going [forward] (toward the high end) or not. A stretch leaves the end
     * it moves toward ahead and overshooting, the other a beat behind; a spring moves both as one.
     */
    fun ends(mode: String, t: Float, forward: Boolean): Pair<Float, Float> =
        when (mode) {
            STRETCH -> {
                val ahead = overshoot((t / 0.85f).coerceIn(0f, 1f))
                val behind = easeOut(((t - 0.15f) / 0.85f).coerceIn(0f, 1f))
                if (forward) behind to ahead else ahead to behind
            }
            SPRING -> spring(t).let { it to it }
            else -> 1f to 1f
        }

    /** How far a page or a pill has glided at [t] (0 to 1 of its time): on the spring, or at once when motion is off. */
    fun glide(mode: String, t: Float): Float = if (mode == OFF) 1f else spring(t)

    /** One value's progress, for what has no ends (a colour, a size): eased like the move. */
    fun progress(mode: String, t: Float): Float = if (mode == OFF) 1f else easeOut(t)

    fun easeOut(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)

    private fun overshoot(x: Float): Float {
        val y = x - 1
        return 1 + 2.2f * y * y * y + 1.2f * y * y
    }

    // The spring of motion-ui-skill's shared-layout glides: stiffness 360, damping 32, mass 0.6, run for half a second.
    private const val STIFFNESS = 360.0
    private const val DAMPING = 32.0
    private const val MASS = 0.6
    private const val SPAN = 0.5

    /** The spring's step response at [t] of its half second: 0 at rest at the start, 1 arrived. */
    private fun spring(t: Float): Float {
        val s = t * SPAN
        val w0 = sqrt(STIFFNESS / MASS)
        val zeta = DAMPING / (2 * sqrt(STIFFNESS * MASS))
        val x =
            if (zeta < 1) {
                val wd = w0 * sqrt(1 - zeta * zeta)
                1 - exp(-zeta * w0 * s) * (cos(wd * s) + zeta * w0 / wd * sin(wd * s))
            } else {
                val root = w0 * sqrt(zeta * zeta - 1)
                val r1 = -zeta * w0 + root
                val r2 = -zeta * w0 - root
                1 - (r2 * exp(r1 * s) - r1 * exp(r2 * s)) / (r2 - r1)
            }
        return x.toFloat()
    }
}
