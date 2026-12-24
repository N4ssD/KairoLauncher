package com.n4ssd.kairolauncher.ui

import android.animation.Keyframe
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RecordingCanvas
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The foot of a settings window: two small glass buttons floating over what scrolls behind them. On Android 12 and up
 * that is really blurred; before, the glass is nearly solid. A tap squashes the button like a drop of water and
 * throws a few droplets of its colour.
 *
 * [back] is the window's own colour, which the blur is laid on, [glass] the face of a button.
 */
class GlassDock(context: Context, private val back: Int, private val glass: Int, private val line: Int) :
    FrameLayout(context) {
    private class Key(val view: ImageView, val color: Int, val face: GradientDrawable) {
        /** How far its droplets have flown, 0 to 1; -1 when there are none. */
        var splash = -1f
    }

    /** Room under the buttons, down to the screen's edge, that the content shows through too. */
    var lift = 0

    private val d = resources.displayMetrics.density
    private val keys = mutableListOf<Key>()
    private var scroll: View? = null
    private var busy = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = Rect()
    private val blurs by lazy {
        if (Build.VERSION.SDK_INT >= 31) Blurs(8 * d) else null
    }

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
    }

    /** What the buttons float over; it calls [invalidate] here when it scrolls, for the blur to follow. */
    fun under(content: View) {
        scroll = content
        addView(content, LayoutParams(-1, -1))
    }

    /** The glass at rest: see-through where it can be blurred. */
    private fun rest() = glass and 0xFFFFFF or ((if (Build.VERSION.SDK_INT >= 31) 0x55 else 0xEB) shl 24)

    /** A button lit in its colour while its drop moves, neutral again after. */
    private fun light(key: Key, on: Boolean) {
        key.face.setColor(if (on) key.color else rest())
        if (on) key.view.setColorFilter(Color.WHITE) else key.view.clearColorFilter()
    }

    /** A button at the [end] or the start; [act] runs once its drop has been seen. */
    fun key(icon: Drawable, color: Int, label: CharSequence, end: Boolean, act: () -> Unit) {
        val view = ImageView(context)
        view.setImageDrawable(icon)
        view.scaleType = ImageView.ScaleType.CENTER
        view.contentDescription = label
        // The glass is smaller than what can be touched.
        val face =
            GradientDrawable().apply {
                cornerRadius = 17 * d
                setColor(rest())
                setStroke(d.roundToInt(), line and 0xFFFFFF or (0x40 shl 24))
            }
        val side = (INSET_X * d).roundToInt()
        val top = (INSET_Y * d).roundToInt()
        view.background = InsetDrawable(face, side, top, side, top)
        view.setPadding(0, 0, 0, 0)
        // It has its own press motion.
        PressSpring.skip(view)
        val key = Key(view, color, face)
        view.setOnClickListener { tap(key, act) }
        keys += key
        val place =
            LayoutParams((60 * d).roundToInt(), (48 * d).roundToInt(), Gravity.BOTTOM or if (end) Gravity.END else Gravity.START)
        place.bottomMargin = lift
        addView(view, place)
    }

    private fun tap(key: Key, act: () -> Unit) {
        if (busy) return
        busy = true
        var done = false
        val run = {
            if (!done) {
                done = true
                busy = false
                act()
            }
        }
        light(key, true)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            light(key, false)
            return run()
        }
        fun frames(vararg at: Pair<Float, Float>) = at.map { Keyframe.ofFloat(it.first, it.second) }.toTypedArray()
        android.animation.ObjectAnimator.ofPropertyValuesHolder(
            key.view,
            PropertyValuesHolder.ofKeyframe(
                View.SCALE_X,
                *frames(0f to 1f, .18f to 1.3f, .38f to .82f, .58f to 1.13f, .78f to .95f, 1f to 1f),
            ),
            PropertyValuesHolder.ofKeyframe(
                View.SCALE_Y,
                *frames(0f to 1f, .18f to .72f, .38f to 1.24f, .58f to .9f, .78f to 1.05f, 1f to 1f),
            ),
        )
            .apply {
                duration = 750
                addUpdateListener {
                    // The blur and the droplets are drawn here, not by the button.
                    val t = (it.currentPlayTime - 120) / 650f
                    key.splash = if (t in 0f..1f) t else -1f
                    invalidate()
                    if (it.currentPlayTime >= 480) run()
                }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            key.splash = -1f
                            light(key, false)
                            invalidate()
                            run()
                        }
                    },
                )
                start()
            }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val content = scroll
        val blur = blurs
        if (Build.VERSION.SDK_INT >= 31 && blur != null && content != null && canvas.isHardwareAccelerated) {
            blur.draw(canvas, content, drawingTime)
            for (k in keys) drawChild(canvas, k.view, drawingTime)
        } else {
            super.dispatchDraw(canvas)
        }
        for (k in keys) droplets(canvas, k)
    }

    private fun droplets(canvas: Canvas, k: Key) {
        val t = k.splash
        if (t < 0f) return
        val out = DecelerateInterpolator().getInterpolation(t)
        val far = if (out < .3f) out / .3f * .7f else if (out < .55f) .7f + (out - .3f) / .25f * .3f else (1 - out) / .45f
        val size = if (out < .3f) 1f + out / .3f * .2f else if (out < .55f) 1.2f - (out - .3f) / .25f * .4f else .4f + (1 - out) / .45f * .4f
        val alpha = if (out < .3f) out / .3f else if (out < .55f) 1f else (1 - out) / .45f
        paint.color = k.color
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        val x = (k.view.left + k.view.right) / 2f
        val y = (k.view.top + k.view.bottom) / 2f
        repeat(6) {
            val a = (it * 60 - 90) * PI / 180
            canvas.drawCircle(x + (cos(a) * 36 * d * far).toFloat(), y + (sin(a) * 30 * d * far).toFloat(), 4 * d * size, paint)
        }
    }

    /** The pill of a button where it is now, squashed or not. */
    private fun pill(v: View, into: Rect) {
        val x = (v.left + v.right) / 2f
        val y = (v.top + v.bottom) / 2f
        val w = (v.width / 2f - INSET_X * d) * v.scaleX
        val h = (v.height / 2f - INSET_Y * d) * v.scaleY
        into.set((x - w).roundToInt(), (y - h).roundToInt(), (x + w).roundToInt(), (y + h).roundToInt())
    }

    /** The content is kept in one node, drawn once sharp and once more, blurred, behind each button. */
    @android.annotation.TargetApi(31)
    private inner class Blurs(private val radius: Float) {
        private val content = RenderNode("dock")
        private val nodes = mutableListOf<RenderNode>()

        fun draw(canvas: Canvas, child: View, time: Long) {
            content.setPosition(0, 0, width, height)
            val c: RecordingCanvas = content.beginRecording()
            drawChild(c, child, time)
            content.endRecording()
            canvas.drawRenderNode(content)
            keys.forEachIndexed { i, k ->
                if (i == nodes.size) {
                    nodes += RenderNode("key").apply { setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)) }
                }
                pill(k.view, box)
                if (box.isEmpty) return@forEachIndexed
                val node = nodes[i]
                node.setPosition(box)
                val n = node.beginRecording()
                n.drawColor(back)
                n.translate(-box.left.toFloat(), -box.top.toFloat())
                n.drawRenderNode(content)
                node.endRecording()
                path.reset()
                val r = box.height() / 2f
                path.addRoundRect(
                    box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), r, r, Path.Direction.CW,
                )
                // A soft shade keeps the glass apart from a row of the same colour.
                paint.color = back
                paint.setShadowLayer(8 * d, 0f, 3 * d, 0x73000000)
                canvas.drawPath(path, paint)
                paint.clearShadowLayer()
                canvas.save()
                canvas.clipPath(path)
                canvas.drawRenderNode(node)
                canvas.restore()
            }
        }
    }

    private companion object {
        const val INSET_X = 6
        const val INSET_Y = 7
    }
}
