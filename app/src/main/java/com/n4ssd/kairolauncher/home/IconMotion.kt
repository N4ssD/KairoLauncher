package com.n4ssd.kairolauncher.home

import android.animation.ValueAnimator
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Surface
import android.view.animation.LinearInterpolator
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.icons.IconImage
import com.n4ssd.kairolauncher.icons.IconView
import kotlin.math.PI
import kotlin.math.sin

/** What an icon is drawn with on top of its normal look: grown or shrunk, lifted, lit, or ringed by a ripple. */
class MotionState {
    var scale = 1f
    /** Lift, as a fraction of the icon's size (negative is up). */
    var lift = 0f
    var glow = 0f
    /** A ripple's progress, 0 (none) to 1 (gone). */
    var ring = 0f
    val active
        get() = scale != 1f || lift != 0f || glow != 0f
}

/**
 * Optional life in the icons (Settings > Look & feel > Icon animations). Every mode is off by default and each has its
 * own strength setting. One timer moves all the icons that are shown, and it stops when home isn't in front, when the
 * system's animations are off, and in battery saver, so nothing runs for nothing.
 */
class IconMotion(private val a: MainActivity) : SensorEventListener {
    private val shown = ArrayList<java.lang.ref.WeakReference<IconImage>>()
    private var mode = "off"
    private var power = 1f
    private var timer: ValueAnimator? = null
    private var tiltX = 0f
    private var tiltY = 0f
    private var sensors: SensorManager? = null

    private fun enabledSystem() =
        ValueAnimator.areAnimatorsEnabled() && a.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true

    /** Reads the settings; called each time home is built, so a change shows at once. */
    fun refresh() {
        stop()
        shown.clear()
        mode = a.looks.str("iconAnim")
        power = a.looks.int("iconAnimPower") / 50f
    }

    /** Puts [view]'s icon in motion if the settings ask for it for this kind of icon. */
    fun attach(view: IconView, folder: Boolean) {
        val target = a.looks.str("iconAnimTarget")
        if (mode == "off" || power <= 0f || (target == "apps" && folder) || (target == "folders" && !folder)) return
        view.image.motion = MotionState()
        shown += java.lang.ref.WeakReference(view.image)
    }

    fun start() {
        if (mode == "off" || shown.isEmpty() || timer != null || !enabledSystem()) return
        if (mode == "tilt") {
            sensors =
                (a.getSystemService(android.content.Context.SENSOR_SERVICE) as? SensorManager)?.also {
                    it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { s ->
                        it.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
                    }
                }
            return
        }
        timer =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (3200 / (0.6f + 0.4f * power)).toLong()
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { tick(it.animatedFraction) }
                start()
            }
    }

    fun stop() {
        timer?.cancel()
        timer = null
        sensors?.unregisterListener(this)
        sensors = null
        shown.forEach { it.get()?.let(::rest) }
    }

    private fun rest(image: IconImage) {
        image.motion?.let {
            it.scale = 1f
            it.lift = 0f
            it.glow = 0f
        }
        image.rotationX = 0f
        image.rotationY = 0f
        image.invalidate()
    }

    private fun tick(t: Float) {
        val it = shown.iterator()
        while (it.hasNext()) {
            val image = it.next().get()
            if (image == null || !image.isAttachedToWindow) {
                if (image == null) it.remove()
                continue
            }
            val m = image.motion ?: continue
            // Each icon a little out of step with its neighbours.
            val phase = (System.identityHashCode(image) % 997) / 997f
            val w = sin(2 * PI * (t + phase)).toFloat()
            when (mode) {
                "breathe" -> m.scale = 1f + 0.05f * power * w
                "float" -> m.lift = -0.05f * power * (0.5f + 0.5f * w)
                "glow" -> m.glow = power.coerceAtMost(2f) * (0.5f + 0.5f * w) / 2f
            }
            image.invalidate()
        }
    }

    /** Tilt: the icons lean with the phone, as if they were a little in front of the screen. */
    override fun onSensorChanged(e: SensorEvent) {
        val g = 9.8f
        var x = e.values[0]
        var y = e.values[1]
        @Suppress("DEPRECATION")
        when (a.windowManager.defaultDisplay.rotation) {
            Surface.ROTATION_90 -> x = y.also { y = -x }
            Surface.ROTATION_270 -> x = -y.also { y = x }
            Surface.ROTATION_180 -> {
                x = -x
                y = -y
            }
        }
        // Smoothed, so the icons glide instead of trembling.
        tiltX += (-(x / g) - tiltX) * 0.15f
        tiltY += ((y / g - 0.6f) - tiltY) * 0.15f
        val max = 22f * power
        for (ref in shown) {
            val image = ref.get() ?: continue
            if (!image.isAttachedToWindow) continue
            image.rotationY = (tiltX * max).coerceIn(-max, max)
            image.rotationX = (tiltY * max).coerceIn(-max, max)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /** What a touch does to the icon ([IconView] was tapped): a bounce or a ripple, as the setting says. */
    fun touched(view: IconView) {
        val kind = a.looks.str("touchAnim")
        if (kind == "off" || !ValueAnimator.areAnimatorsEnabled()) return
        val image = view.image
        val m = image.motion ?: MotionState().also { image.motion = it }
        val strength = a.looks.int("iconAnimPower") / 50f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (kind == "bounce") 520L else 560L
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedFraction
                if (kind == "bounce") {
                    // Squash, then a rebound that settles: a damped spring.
                    val spring = (Math.exp(-5.0 * t) * Math.cos(2 * PI * 2.2 * t)).toFloat()
                    m.scale = (1f - 0.12f * strength.coerceAtLeast(0.4f) * spring).coerceIn(0.7f, 1.25f)
                    m.lift = -0.08f * strength.coerceAtLeast(0.4f) * sin(PI * t).toFloat() * (1f - t)
                } else {
                    m.ring = t
                }
                image.invalidate()
            }
            addListener(
                object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        m.ring = 0f
                        if (kind == "bounce") {
                            m.scale = 1f
                            m.lift = 0f
                        }
                        image.invalidate()
                    }
                },
            )
            start()
        }
    }
}
