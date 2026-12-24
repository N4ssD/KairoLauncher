package com.n4ssd.kairolauncher.drawer

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import com.n4ssd.kairolauncher.ui.SearchBeam
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What a style of the drawer's search bar does: a [light] going round it, the bar [grows] to hold the results. */
internal class BarStyle(val light: Boolean, val grows: Boolean)

/** The drawer's search bar styles by the drawerBarStyle setting. A new one is a value there and an entry here. */
internal val BAR_STYLES =
    mapOf(
        "both" to BarStyle(light = true, grows = true),
        "light" to BarStyle(light = true, grows = false),
        "grow" to BarStyle(light = false, grows = true),
        "plain" to BarStyle(light = false, grows = false),
    )

/**
 * The drawer's search bar drawn large: while something is typed, a panel rises from the bar (or drops from it, a bar at
 * the top) as far as the results reach and holds them, with the light going round the whole of it. The results stay
 * the drawer's own list, apps, contacts, settings and web alike; this only draws behind and around them.
 *
 * [host] is the drawer, whose direct children [bar], [list] and [above] are. [list] is the area holding [grid].
 */
internal class BarPanel(
    private val host: ViewGroup,
    private val bar: View,
    private val list: ViewGroup,
    private val grid: ViewGroup,
    private val above: List<View>,
    private val below: Boolean,
    private val style: BarStyle,
    color: Int,
    ink: Int,
    private val hideBar: Boolean,
    private val dp: Float,
    /** Told when the bar's own face hides into the panel (false) and comes back. */
    private val faced: (Boolean) -> Unit,
    private val typing: () -> Boolean,
) : ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val rule = Paint().apply { this.color = ink and 0xFFFFFF or 0x1F000000 }
    private val rect = RectF()
    private val beam = if (style.light) SearchBeam(host, 24 * dp, 2 * dp) else null

    /** The panel's height now and how fast it changes, in pixels: a spring towards [target]. */
    private var height = 0f
    private var speed = 0f
    private var last = 0L
    private var drawnEdge = 0f

    fun attach() {
        host.addOnAttachStateChangeListener(this)
        if (host.isAttachedToWindow) onViewAttachedToWindow(host)
    }

    override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(this)

    override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(this)

    private val barEdge
        get() = if (below) bar.y + bar.height else bar.y

    /** How tall the panel should be: the bar alone, or all the way to the farthest result. */
    private fun target(): Float {
        if (!style.grows || !typing()) return bar.height.toFloat()
        var far = if (below) bar.y else bar.y + bar.height
        fun reach(top: Float, bottom: Float) {
            far = if (below) min(far, top) else max(far, bottom)
        }
        for (v in above) if (v.visibility == View.VISIBLE && v.height > 0) reach(v.y, v.y + v.height)
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i)
            if (v !== grid && v.visibility == View.VISIBLE && v.height > 0 && v.width > grid.width / 2)
                reach(list.y + v.y, list.y + v.y + v.height)
        }
        if (grid.visibility == View.VISIBLE) {
            val top = list.y + grid.y
            for (i in 0 until grid.childCount) {
                val row = grid.getChildAt(i)
                if (row.visibility != View.VISIBLE) continue
                reach(top + max(row.top, 0), top + min(row.bottom, grid.height))
            }
        }
        val pad = 8 * dp
        return if (below) barEdge - far + pad else far - barEdge + pad
    }

    override fun onPreDraw(): Boolean {
        if (!host.isShown || !bar.isShown || bar.height == 0) {
            height = 0f
            speed = 0f
            return true
        }
        val to = max(target(), bar.height.toFloat())
        val now = android.os.SystemClock.uptimeMillis()
        var left = min(now - last, 48L) / 1000f
        last = now
        val before = height
        if (height == 0f || !ValueAnimator.areAnimatorsEnabled()) {
            height = to
            speed = 0f
        } else {
            while (left > 0f) {
                val step = min(left, 0.008f)
                speed += (380f * (to - height) - 30f * speed) * step
                height += speed * step
                left -= step
            }
            if (abs(to - height) < 0.5f && abs(speed) < 8f) {
                height = to
                speed = 0f
            }
        }
        // A bar of the theme's own colour melts into the panel; a colour the user chose stays as the field within it.
        if (hideBar) {
            val alpha = if (height > bar.height + 1) 0 else 255
            if (bar.background?.alpha != alpha) {
                bar.background?.alpha = alpha
                faced(alpha != 0)
            }
        }
        if (height != before || height != to || barEdge != drawnEdge) host.invalidate()
        return true
    }

    /** Places the panel by the bar; false when there is nothing to draw. */
    private fun place(): Boolean {
        if (!bar.isShown || height <= 0f) return false
        drawnEdge = barEdge
        val h = max(height, bar.height.toFloat()).roundToInt()
        if (below) rect.set(bar.x, barEdge - h, bar.x + bar.width, barEdge)
        else rect.set(bar.x, barEdge, bar.x + bar.width, barEdge + h)
        return true
    }

    /** Under the results: the panel's face. */
    fun drawBehind(canvas: Canvas) {
        if (!place() || height <= bar.height + 1) return
        fill.alpha = (255 * bar.alpha).toInt()
        canvas.drawRoundRect(rect, 24 * dp, 24 * dp, fill)
        // A hairline parts the results from the field.
        canvas.drawRect(rect.left + 16 * dp, barEdge, rect.right - 16 * dp, barEdge + dp, rule)
    }

    /** Over everything: the light, once the drawer has settled. */
    fun drawAbove(canvas: Canvas) {
        val beam = beam ?: return
        if (bar.alpha < 0.99f || !place()) return
        beam.setBounds(
            rect.left.roundToInt(),
            rect.top.roundToInt(),
            rect.right.roundToInt(),
            rect.bottom.roundToInt(),
        )
        beam.draw(canvas)
    }
}
