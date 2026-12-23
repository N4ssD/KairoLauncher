package com.n4ssd.kairolauncher.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.home.frost
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Four effects after motion-ui (github.com/Rkj0123/motion-ui-skill, MIT, see THIRD_PARTY_NOTICES.md), with its springs,
 * timings and curves: the toast of animated-toast-stack, the unfolding of center-morph-modal, success-check and the
 * light of spotlight-card. Each has its own setting, and all stand still when Android's animations are off.
 */

/** A spring's step response [s] seconds after it was let go: 0 at the start, 1 at rest. */
internal fun spring(s: Float, stiffness: Float, damping: Float, mass: Float): Float {
    val w0 = sqrt(stiffness / mass)
    val zeta = damping / (2 * sqrt(stiffness * mass))
    if (zeta >= 1f) return 1 - (1 + w0 * s) * exp(-w0 * s)
    val wd = w0 * sqrt(1 - zeta * zeta)
    return 1 - exp(-zeta * w0 * s) * (cos(wd * s) + zeta * w0 / wd * sin(wd * s))
}

/** motion-ui's EASE_OUT. */
private val easeOut
    get() = PathInterpolator(0.16f, 1f, 0.3f, 1f)

/** Runs [frame] with the seconds gone by, for [ms]; [done] once, at the end or when cancelled. */
private fun clock(ms: Long, done: () -> Unit = {}, frame: (Float) -> Unit): ValueAnimator =
    ValueAnimator.ofFloat(0f, ms / 1000f).apply {
        duration = ms
        interpolator = null
        addUpdateListener { frame(it.animatedValue as Float) }
        addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = done()
            },
        )
        start()
    }

private fun KairoActivity.setting(key: String) = looks.on(key) && ValueAnimator.areAnimatorsEnabled()

/** The glass the pill and the card are made of: the launcher's frost on home, a near-solid face elsewhere. */
private fun KairoActivity.glassFace(v: View, radius: Float) {
    if (this is MainActivity) frost(v, radius)
    else v.background = rounded(m3.surfaceHigh.withAlpha(94), radius, m3.onSurface.withAlpha(14), dp / 2)
    v.elevation = 8 * dp
}

/** A short message as a glass pill, or a success as a card with a drawn check. */
object Messages {
    private class Note(val text: String, val success: Boolean, val until: Long)

    // Kept past the activity that said it: settings often close (or home rebuilds) right after.
    private var last: Note? = null
    private var shown = java.lang.ref.WeakReference<View>(null)

    /** False when the message is left to Android's own toast: the setting is off, or a dialog would cover it. */
    fun show(a: KairoActivity, text: String, success: Boolean = false): Boolean {
        val on = a.setting(if (success) "successCheck" else "toastGlass")
        if (!on || !a.hasRoot || a.dialogs.any { it.isShowing }) return false
        val stay = if (success) 2400L else (2000L + text.length * 30L).coerceAtMost(4500L)
        val note = Note(text, success, SystemClock.uptimeMillis() + stay)
        last = note
        present(a, note)
        return true
    }

    /** The next screen of Kairo shows what the one before had no time to. */
    fun resume(a: KairoActivity) {
        val note = last ?: return
        if (!a.hasRoot || note.until - SystemClock.uptimeMillis() < 500) return
        a.root.post { if (!a.isFinishing && last === note) present(a, note) }
    }

    private fun present(a: KairoActivity, note: Note) {
        (shown.get()?.parent as? ViewGroup)?.removeView(shown.get())
        val v = if (note.success) card(a, note.text) else pill(a, note.text)
        shown = java.lang.ref.WeakReference(v)
        val left = note.until - SystemClock.uptimeMillis()
        v.postDelayed({ leave(a, v, 0f) }, left.coerceAtLeast(0))
    }

    private fun pill(a: KairoActivity, text: String): View {
        val dp = a.dp
        val pill =
            LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (20 * dp).toInt(), (12 * dp).toInt())
                addView(
                    TextView(a).apply {
                        this.text = "✓"
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(onColor(a.m3.primary))
                        background = a.rounded(a.m3.primary, 11 * dp)
                    },
                    LinearLayout.LayoutParams((22 * dp).toInt(), (22 * dp).toInt()),
                )
                addView(
                    TextView(a).apply {
                        this.text = text
                        textSize = 14f
                        maxLines = 3
                        setTextColor(a.m3.onSurface)
                        setPadding((10 * dp).toInt(), 0, 0, 0)
                    },
                )
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
        a.glassFace(pill, 24 * dp)
        val bars = a.root.rootWindowInsets?.systemWindowInsetBottom ?: 0
        // On home, clear of the dock.
        val up = bars + ((if (a is MainActivity) 120 else 32) * dp).toInt()
        a.root.addView(
            pill,
            FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = up
                leftMargin = (24 * dp).toInt()
                rightMargin = (24 * dp).toInt()
            },
        )
        // In: up 22, from 0.96, out of a blur, on the stack's spring.
        fun pose(p: Float) {
            pill.translationY = 22 * dp * (1 - p)
            pill.scaleX = 0.96f + 0.04f * p
            pill.scaleY = pill.scaleX
            pill.alpha = p.coerceIn(0f, 1f)
            blur(pill, 10 * dp * (1 - p))
        }
        pose(0f)
        clock(600, { pose(1f) }) { pose(spring(it, 420f, 34f, 0.75f)) }
        swipeAway(a, pill)
        return pill
    }

    private fun blur(v: View, radius: Float) {
        if (Build.VERSION.SDK_INT < 31) return
        v.setRenderEffect(if (radius < 1f) null else RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL))
    }

    /** Thrown sideways (72 dp, or a flick), it goes that way. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun swipeAway(a: KairoActivity, v: View) {
        var x0 = 0f
        var speed: VelocityTracker? = null
        v.setOnTouchListener { _, e ->
            val raw = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = e.rawX
                    speed = VelocityTracker.obtain()
                    speed?.addMovement(raw)
                }
                MotionEvent.ACTION_MOVE -> {
                    speed?.addMovement(raw)
                    v.translationX = e.rawX - x0
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    speed?.computeCurrentVelocity(1000)
                    val vx = speed?.xVelocity ?: 0f
                    speed?.recycle()
                    speed = null
                    val dx = e.rawX - x0
                    if (abs(dx) > 72 * a.dp || abs(vx) > 520 * a.dp) {
                        last = null
                        leave(a, v, if (dx < 0) -1f else 1f)
                    } else v.animate().translationX(0f).setDuration(180).setInterpolator(easeOut).start()
                }
            }
            raw.recycle()
            true
        }
    }

    /** Out: 32 aside, smaller, into a blur, 180 ms. */
    private fun leave(a: KairoActivity, v: View, side: Float) {
        val parent = v.parent as? ViewGroup ?: return
        val x = v.translationX
        val from = v.alpha
        val to = if (side == 0f) 32f else side * 96f
        val curve = easeOut
        clock(180, { parent.removeView(v) }) {
            val p = curve.getInterpolation(it / 0.18f)
            v.translationX = x + to * a.dp * p
            v.scaleX = 1 - 0.04f * p
            v.scaleY = v.scaleX
            v.alpha = from * (1 - p)
            blur(v, 8 * a.dp * p)
        }
    }

    private fun card(a: KairoActivity, text: String): View {
        val dp = a.dp
        val check = CheckView(a)
        val card =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((28 * dp).toInt(), (16 * dp).toInt(), (28 * dp).toInt(), (22 * dp).toInt())
                addView(check, LinearLayout.LayoutParams((140 * dp).toInt(), (140 * dp).toInt()))
                addView(
                    TextView(a).apply {
                        this.text = text
                        textSize = 15f
                        gravity = Gravity.CENTER
                        setTextColor(a.m3.onSurface)
                    },
                )
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setOnClickListener {
                    last = null
                    leave(a, this, 0f)
                }
            }
        a.glassFace(card, 34 * dp)
        a.root.addView(card, FrameLayout.LayoutParams((240 * dp).toInt(), -2, Gravity.CENTER))
        card.alpha = 0f
        card.animate().alpha(1f).setDuration(160).start()
        check.play()
        card.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
        )
        return card
    }

    /** success-check: an emerald disc springs in turning, its ripple spreads once, and the tick draws itself. */
    private class CheckView(a: KairoActivity) : View(a) {
        private val dp = a.dp
        private var t = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tick = Path()
        private val part = Path()

        fun play() {
            clock(900) {
                t = it
                invalidate()
            }
        }

        override fun onDraw(c: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = 40 * dp
            val ripple = easeOut.getInterpolation((t / 0.8f).coerceIn(0f, 1f))
            paint.style = Paint.Style.FILL
            paint.color = EMERALD.withAlpha((30 * 0.8f * (1 - ripple)).roundToInt())
            c.drawCircle(cx, cy, r * (0.8f + ripple), paint)
            val pop = spring(t, 300f, 18f, 0.8f)
            c.save()
            c.scale(pop, pop, cx, cy)
            c.rotate(-30f * (1 - pop), cx, cy)
            paint.color = EMERALD
            c.drawCircle(cx, cy, r, paint)
            // M5 13l4 4L19 7 of a 24-unit box, three fifths of the disc.
            val u = r * 2 * 0.6f / 24
            fun x(v: Float) = cx + (v - 12) * u
            fun y(v: Float) = cy + (v - 12) * u
            tick.rewind()
            tick.moveTo(x(5f), y(13f))
            tick.lineTo(x(9f), y(17f))
            tick.lineTo(x(19f), y(7f))
            val drawn = easeOut.getInterpolation(((t - 0.15f) / 0.35f).coerceIn(0f, 1f))
            if (drawn > 0f) {
                val m = PathMeasure(tick, false)
                part.rewind()
                m.getSegment(0f, m.length * drawn, part, true)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f * u
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                paint.color = -1
                c.drawPath(part, paint)
            }
            c.restore()
        }
    }

    private const val EMERALD = 0xFF10B981.toInt()
}

/**
 * center-morph-modal for confirmations: the surface unfolds into the dialog (430 ms, its curve) from the button that
 * was tapped, or from its own centre when there is none, and folds back the same way.
 */
object DialogMorph {
    private val tap = Rect()
    private var tappedAt = 0L

    /** Where the last tap on a screen of Kairo landed: the button a dialog then grows from. */
    fun touch(a: KairoActivity, e: MotionEvent) {
        if (e.actionMasked != MotionEvent.ACTION_UP) return
        val hit = clickable(a.window.decorView, e.rawX.toInt(), e.rawY.toInt()) ?: return
        hit.getGlobalVisibleRect(tap)
        val at = IntArray(2)
        a.window.decorView.getLocationOnScreen(at)
        tap.offset(at[0], at[1])
        tappedAt = SystemClock.uptimeMillis()
    }

    private fun clickable(v: View, x: Int, y: Int): View? {
        if (v.visibility != View.VISIBLE || v.alpha == 0f) return null
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        if (x < at[0] || y < at[1] || x >= at[0] + v.width || y >= at[1] + v.height) return null
        if (v is ViewGroup)
            for (i in v.childCount - 1 downTo 0) clickable(v.getChildAt(i), x, y)?.let { return it }
        // A whole page taking clicks to shield what is under it is no button.
        return v.takeIf { it.isClickable && it.height < v.rootView.height / 3 }
    }

    /** Called for each dialog that stays centred, before it shows. */
    fun attach(a: KairoActivity, d: Dialog) {
        val window = d.window ?: return
        if (!a.setting("dialogMorph") || !a.hasRoot) return
        window.setWindowAnimations(com.n4ssd.kairolauncher.R.style.NoWindowAnimation)
        val decor = window.decorView
        val origin =
            Rect(tap).takeIf { SystemClock.uptimeMillis() - tappedAt < 1500 && a.dialogs.none { it.isShowing } }
        val panel = Rect()
        decor.alpha = 0f
        decor.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    decor.post {
                        val at = IntArray(2)
                        decor.getLocationOnScreen(at)
                        val inset = (24 * a.dp).toInt()
                        panel.set(at[0] + inset, at[1] + inset, at[0] + decor.width - inset, at[1] + decor.height - inset)
                        if (panel.width() <= 0 || panel.height() <= 0 || !decor.isAttachedToWindow) {
                            decor.alpha = 1f
                            return@post
                        }
                        fold(a, origin, panel, opening = true) {
                            decor.animate().alpha(1f).setDuration(110).start()
                        }
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    decor.removeOnAttachStateChangeListener(this)
                    decor.alpha = 1f
                    if (panel.isEmpty || a.isFinishing || a.isChangingConfigurations) return
                    // Another dialog taking over keeps the dim and needs no folding away.
                    a.root.post { if (a.dialogs.none { it.isShowing }) fold(a, origin, panel, opening = false) {} }
                }
            },
        )
    }

    private fun fold(a: KairoActivity, origin: Rect?, panel: Rect, opening: Boolean, done: () -> Unit) {
        val at = IntArray(2)
        a.root.getLocationOnScreen(at)
        val full = RectF(panel).apply { offset(-at[0].toFloat(), -at[1].toFloat()) }
        val small =
            origin?.let { RectF(it).apply { offset(-at[0].toFloat(), -at[1].toFloat()) } }
                // inset(48% …): a dot at the centre.
                ?: RectF(full).apply { inset(full.width() * 0.48f, full.height() * 0.48f) }
        val now = RectF()
        val round = 28 * a.dp
        val pane = View(a)
        pane.setBackgroundColor(a.m3.surfaceHigh)
        pane.outlineProvider =
            object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) =
                    o.setRoundRect(
                        now.left.roundToInt(),
                        now.top.roundToInt(),
                        now.right.roundToInt(),
                        now.bottom.roundToInt(),
                        round,
                    )
            }
        pane.clipToOutline = true
        a.root.addView(pane, FrameLayout.LayoutParams(-1, -1))
        val curve = PathInterpolator(0.2f, 0f, 0.2f, 1f)
        val ms = if (opening) 430L else 320L
        fun frame(t: Float) {
            val p = curve.getInterpolation((t * 1000 / ms).coerceIn(0f, 1f))
            val f = if (opening) p else 1 - p
            now.set(
                small.left + (full.left - small.left) * f,
                small.top + (full.top - small.top) * f,
                small.right + (full.right - small.right) * f,
                small.bottom + (full.bottom - small.bottom) * f,
            )
            pane.invalidateOutline()
            // Folding back, it fades over its last third into the button.
            if (!opening) pane.alpha = (f * 3).coerceAtMost(1f)
        }
        frame(0f)
        clock(ms, {
            done()
            // Under the dialog until its words are in.
            if (opening) pane.postDelayed({ a.root.removeView(pane) }, 120) else a.root.removeView(pane)
        }) { frame(it) }
    }
}

/**
 * spotlight-card: a soft light of the accent under the finger on [v], following on its spring (200, 15, 0.3), in and
 * out over 300 ms. Drawn as [v]'s foreground; feed it the screen's touches with [touch].
 */
class Spotlight private constructor(private val v: View, colour: Int, private val corner: Float, private val radius: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val move = Matrix()
    private val shader =
        RadialGradient(
            0f,
            0f,
            radius,
            intArrayOf(colour, colour and 0x00FFFFFF, colour and 0x00FFFFFF),
            floatArrayOf(0f, 0.8f, 1f),
            Shader.TileMode.CLAMP,
        )
    private val box = RectF()
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var tx = 0f
    private var ty = 0f
    private var glow = 0f
    private var down = false
    private var last = 0L
    private var running = false

    init {
        paint.shader = shader
    }

    fun touch(e: MotionEvent) {
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        val px = e.rawX - at[0]
        val py = e.rawY - at[1]
        val inside = px >= 0 && py >= 0 && px <= v.width && py <= v.height
        down = inside && e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL
        if (inside) {
            tx = px
            ty = py
            if (glow == 0f) {
                x = px
                y = py
                vx = 0f
                vy = 0f
            }
        }
        if (!running) {
            running = true
            last = SystemClock.uptimeMillis()
            v.postOnAnimation(::step)
        }
    }

    private fun step() {
        val now = SystemClock.uptimeMillis()
        var left = ((now - last) / 1000f).coerceAtMost(0.05f)
        last = now
        glow = (glow + (if (down) left else -left) / 0.3f).coerceIn(0f, 1f)
        while (left > 0f) {
            val dt = left.coerceAtMost(0.008f)
            vx += (200f * (tx - x) - 15f * vx) / 0.3f * dt
            vy += (200f * (ty - y) - 15f * vy) / 0.3f * dt
            x += vx * dt
            y += vy * dt
            left -= dt
        }
        invalidateSelf()
        running = v.isAttachedToWindow && (down || glow > 0f)
        if (running) v.postOnAnimation(::step)
    }

    override fun draw(canvas: Canvas) {
        if (glow <= 0f) return
        move.setTranslate(x, y)
        shader.setLocalMatrix(move)
        paint.alpha = (255 * glow).roundToInt()
        box.set(bounds)
        canvas.drawRoundRect(box, corner, corner, paint)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        /** Null when the setting is off. */
        fun on(a: KairoActivity, v: View, corner: Float): Spotlight? {
            if (!a.setting("spotlight")) return null
            val colour = blend(a.m3.primary, -1, 0.35f) and 0x00FFFFFF or 0x3D000000
            return Spotlight(v, colour, corner, 175 * a.dp).also { v.foreground = it }
        }
    }
}

/**
 * A tab's content changing, as a drop let go: the rows that leave shrink away, those that come swell into place one after
 * the other on motion-ui's SPRING_BOUNCE. [gone] is the old content, scrolled by [scrolled], drawn over [into].
 */
internal fun dropIn(gone: View, scrolled: Int, into: ViewGroup, rows: ViewGroup) {
    if (!ValueAnimator.areAnimatorsEnabled()) return
    (gone.parent as? ViewGroup)?.removeView(gone)
    into.overlay.add(gone)
    gone.translationY = -scrolled.toFloat()
    val faces = (0 until rows.childCount).map { rows.getChildAt(it) }
    val alphas = faces.map { it.alpha }
    faces.forEach { it.alpha = 0f }
    val last = minOf(faces.size, 8)
    clock(
        710L + 50L * last,
        done = {
            into.overlay.remove(gone)
            faces.forEachIndexed { j, v ->
                v.alpha = alphas[j]
                v.scaleX = 1f
                v.scaleY = 1f
            }
        },
    ) { s ->
        val out = (s / 0.14f).coerceAtMost(1f)
        gone.alpha = 1 - out
        gone.pivotX = gone.width / 2f
        gone.pivotY = scrolled + into.height / 2f
        gone.scaleX = 1 - 0.08f * out
        gone.scaleY = gone.scaleX
        faces.forEachIndexed { j, v ->
            val t = s - 0.11f - minOf(j, last) * 0.05f
            v.alpha = alphas[j] * (t / 0.1f).coerceIn(0f, 1f)
            v.pivotX = v.width / 2f
            v.pivotY = v.height / 2f
            v.scaleX = 0.7f + 0.3f * spring(t.coerceAtLeast(0f), 300f, 18f, 0.8f)
            v.scaleY = 0.7f + 0.3f * spring((t - 0.04f).coerceAtLeast(0f), 300f, 18f, 0.8f)
        }
    }
}
