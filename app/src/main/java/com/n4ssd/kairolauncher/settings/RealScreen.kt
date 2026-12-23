package com.n4ssd.kairolauncher.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.home.NowPanel
import com.n4ssd.kairolauncher.home.closeOverlay
import com.n4ssd.kairolauncher.home.openFolder
import com.n4ssd.kairolauncher.home.showNow

/**
 * The screen as it really is, behind a settings window: the window is see-through, so home is right there, and this lifts
 * the dimming off it in a card that grows from [from], the window's picture, to the whole screen as [progress] goes to 1.
 * Home opens its drawer, a folder or Radar behind when the window sets that one.
 */
@SuppressLint("ViewConstructor")
internal class RealScreen(
    context: Context,
    private val home: MainActivity,
    private val target: String,
    private val from: RectF,
) : View(context) {
    private val dp = resources.displayMetrics.density
    private val card = Path()
    private val box = RectF()
    private val edge =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp
        }
    private var close: (() -> Unit)? = null

    var progress = 0f
        set(v) {
            field = v
            invalidate()
        }

    /** Has home open what the window sets, before it comes into sight. */
    fun show() {
        if (close != null || home.isDestroyed) return
        // What was just chosen, without waiting for home to get round to it.
        if (home.stale) {
            home.stale = false
            home.rebuild()
        }
        close = {}
        when (target) {
            PANEL_DRAWER ->
                if (home.drawerOrNull?.visible != true) {
                    home.drawer.openNow()
                    close = { home.drawerOrNull?.hide(animate = false) }
                }
            PANEL_FOLDER -> {
                val folders = home.items.filter { it.folder }
                (folders.firstOrNull { it.page == home.workspace.current } ?: folders.firstOrNull())?.let {
                    home.openFolder(it)
                    close = { home.closeOverlay(animate = false) }
                }
            }
            PANEL_NOW ->
                if (home.looks.on("nowPage")) {
                    home.showNow(slide = false)
                    (home.overlay?.view as? NowPanel)?.progress = 1f
                    close = { home.closeOverlay(animate = false) }
                }
        }
    }

    /** Home puts away what it opened: the window is back over it. */
    fun rest() {
        close?.invoke()
        close = null
    }

    override fun onDraw(canvas: Canvas) {
        val v = progress
        if (v >= 1f) return
        fun between(a: Float, b: Float) = a + (b - a) * v
        box.set(
            between(from.left, 0f),
            between(from.top, 0f),
            between(from.right, width.toFloat()),
            between(from.bottom, height.toFloat()),
        )
        val radius = 20 * dp * (1 - v)
        card.rewind()
        card.addRoundRect(box, radius, radius, Path.Direction.CW)
        canvas.save()
        if (v > 0f) canvas.clipOutPath(card)
        canvas.drawColor((((1 - v) * 0x66).toInt()) shl 24)
        canvas.restore()
        if (v > 0f) {
            edge.color = (((1 - v) * 0x55).toInt() shl 24) or 0xFFFFFF
            canvas.drawPath(card, edge)
        }
    }
}
