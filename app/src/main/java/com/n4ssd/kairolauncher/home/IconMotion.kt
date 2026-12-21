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
    /** This icon's own effect (breathe, float, glow or tilt), which an app can set apart from the others. */
    var mode = "off"
    var scale = 1f
    /** Lift, as a fraction of the icon's size (negative is up). */
    var lift = 0f
    var glow = 0f
    /** A ripple's progress, 0 (none) to 1 (gone). */
    var ring = 0f
    /** Where the icon sits on its page, 0 to 1, so neighbours move one after the other like a wave (-1: not yet known). */
    var phase = -1f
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

    /**
     * Puts [view]'s icon in motion if the settings ask for it for this kind of icon. An app ([key]) can have its own
     * effect, or "off", or "on" (the setting's effect even when it is limited to the chosen apps).
     */
    fun attach(view: IconView, folder: Boolean, key: String = "") {
        val target = a.looks.str("iconAnimTarget")
        val own = if (key.isEmpty()) "" else appAnim(a, key)
        if (own == "off" || power <= 0f) return
        val effect =
            when {
                own in APP_EFFECTS -> own
                own == "on" -> mode
                target == "chosen" || (target == "apps" && folder) || (target == "folders" && !folder) -> return
                else -> mode
            }
        if (effect == "off") return
        view.image.motion = MotionState().also { it.mode = effect }
        shown += java.lang.ref.WeakReference(view.image)
    }

    private var leanTimer: ValueAnimator? = null

    fun start() {
        val modes = shown.mapNotNull { it.get()?.motion?.mode }
        if (modes.isEmpty() || (timer != null || leanTimer != null) || !enabledSystem()) return
        if ("tilt" in modes) {
            sensors =
                (a.getSystemService(android.content.Context.SENSOR_SERVICE) as? SensorManager)?.also {
                    it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { s ->
                        it.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
                    }
                }
            // The sensor only says where to lean; every frame the icons move a part of the way there, so the tilt
            // glides at the screen's rate instead of stepping at the sensor's.
            leanTimer =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1000L
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener { leanTick() }
                    start()
                }
        }
        if (modes.any { it != "tilt" })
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
        leanTimer?.cancel()
        leanTimer = null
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
            if (image == null) {
                it.remove()
                continue
            }
            if (!image.isShown || !image.isLaidOut) continue
            val m = image.motion ?: continue
            if (m.mode == "tilt") continue
            // A wave across the page: each icon a little behind its neighbour on the left and above.
            if (m.phase < 0f) m.phase = phaseOf(image)
            val w = sin(2 * PI * (t - m.phase)).toFloat()
            when (m.mode) {
                "breathe" -> m.scale = 1f + 0.05f * power * w
                "float" -> m.lift = -0.05f * power * (0.5f + 0.5f * w)
                "glow" -> m.glow = power.coerceAtMost(2f) * (0.5f + 0.5f * w) / 2f
            }
            image.invalidate()
        }
    }

    private fun phaseOf(image: IconImage): Float {
        val cell = image.parent as? android.view.View ?: return 0f
        val page = cell.parent as? android.view.View ?: return 0f
        if (page.width <= 0) return 0f
        return ((cell.left + 0.6f * cell.top) / (page.width + 0.6f * page.height)).coerceIn(0f, 1f)
    }

    private var leanX = 0f
    private var leanY = 0f

    /** Every frame: the lean moves a part of the way toward what the sensor last said. */
    private fun leanTick() {
        leanX += (tiltX - leanX) * 0.2f
        leanY += (tiltY - leanY) * 0.2f
        val max = 22f * power
        for (ref in shown) {
            val image = ref.get() ?: continue
            if (!image.isShown || image.motion?.mode != "tilt") continue
            image.rotationY = (leanX * max).coerceIn(-max, max)
            image.rotationX = (leanY * max).coerceIn(-max, max)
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
        // Where to lean; [leanTick] does the gliding.
        tiltX = -(x / g)
        tiltY = y / g - 0.6f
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

/** The effects an icon can have on its own. */
val APP_EFFECTS = listOf("breathe", "float", "glow", "tilt")

/** [key]'s own icon animation: "" (follows the setting), "on", "off", or one of [APP_EFFECTS]. */
fun appAnim(a: MainActivity, key: String): String =
    synchronized(a.repo.customs) { a.repo.customs.optJSONObject(key)?.optString("anim").orEmpty() }
