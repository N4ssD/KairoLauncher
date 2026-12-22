package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.applyTransform
import com.n4ssd.kairolauncher.home.pageTransform
import com.n4ssd.kairolauncher.icons.shapePath
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The preview in the settings header: the first [rows] rows of every home page, with the user's own icons in the icon
 * shape they chose, that swipe with the page effect they chose, and the page dots under them.
 */
internal fun SettingsActivity.heroPreview(cols: Int, rows: Int, pages: Int): View {
    val items = home.pageLayout.items
    val apps =
        items
            .filter { it.y < rows && it.x < cols && it.widgetId < 0 && !it.folder && it.action.isEmpty() && it.shortcutId.isEmpty() }
            .mapNotNull { i -> home.repo.app(i)?.let { Triple(i.page, i.y * cols + i.x, it) } }
            .associate { (p, cell, app) -> (p to cell) to app }
    val dots = HeroDots(this, pages, m3.onSurface)
    val pager =
        HeroPager(
            this,
            cols,
            rows,
            pages,
            looks.str("scrollEffect"),
            shapePath(looks.str("shape"), Rect(0, 0, 100, 100)),
            m3.onSurface,
            iconAt = { page, cell, redraw -> apps[page to cell]?.let { a -> home.repo.iconLater(a) { redraw() } } },
            onPosition = { dots.position = it },
        )
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(pager, LinearLayout.LayoutParams(-1, -2))
        addView(dots, LinearLayout.LayoutParams(-1, -2))
    }
}

/** Home pages side by side that follow a finger, each moved by [pageTransform] exactly as the real home screen does. */
private class HeroPager(
    context: Context,
    val cols: Int,
    val rows: Int,
    private val pages: Int,
    private val effect: String,
    val slot: Path,
    val ink: Int,
    private val iconAt: (page: Int, cell: Int, redraw: () -> Unit) -> Drawable?,
    private val onPosition: (Float) -> Unit,
) : ViewGroup(context) {
    private val d = resources.displayMetrics.density
    val gap = 7 * d
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var dragging = false
    private var settle: ValueAnimator? = null

    init {
        for (p in 0 until pages) addView(Page(context, p))
    }

    fun cellFor(w: Int) = minOf((w - gap * (cols - 1)) / cols, 40 * d)

    fun icon(page: Int, cell: Int, redraw: () -> Unit) = iconAt(page, cell, redraw)

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val h = (rows * cellFor(w) + (rows - 1) * gap).toInt()
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).layout(i * (r - l), 0, (i + 1) * (r - l), b - t)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (width == 0) return
        for (i in 0 until childCount) getChildAt(i).applyTransform(pageTransform(effect, (i * width - l) / width.toFloat()))
        onPosition(l / width.toFloat())
    }

    private fun snap(target: Int) {
        settle?.cancel()
        settle =
            ValueAnimator.ofInt(scrollX, target * width).apply {
                duration = 280
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
                start()
            }
    }

    override fun onDetachedFromWindow() {
        settle?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (pages < 2 || width == 0) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settle?.cancel()
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                dragging = false
                tracker = VelocityTracker.obtain().also { it.addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(ev)
                if (!dragging && abs(ev.x - downX) > slop && abs(ev.x - downX) > abs(ev.y - downY)) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) scrollTo((scrollX - (ev.x - lastX)).roundToInt().coerceIn(0, (pages - 1) * width), 0)
                lastX = ev.x
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                tracker?.apply {
                    addMovement(ev)
                    computeCurrentVelocity(1000)
                    val pos = scrollX / width.toFloat() - xVelocity * 0.0002f
                    recycle()
                    snap(pos.roundToInt().coerceIn(0, pages - 1))
                }
                tracker = null
            }
        }
        return true
    }

    /** One home page: the first rows of its grid, an empty slot drawn as the icon shape. */
    private class Page(context: Context, private val page: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val faces = HashMap<Int, Drawable>()
        private val pager get() = parent as HeroPager

        override fun onDraw(canvas: Canvas) {
            val p = pager
            val cell = p.cellFor(width)
            val left = (width - (cell * p.cols + p.gap * (p.cols - 1))) / 2
            paint.color = (p.ink and 0xFFFFFF) or 0x1C000000
            for (r in 0 until p.rows)
                for (c in 0 until p.cols) {
                    val x = left + c * (cell + p.gap)
                    val y = r * (cell + p.gap)
                    val key = r * p.cols + c
                    val face =
                        faces[key]
                            ?: p.icon(page, key) { invalidate() }?.let { it.constantState?.newDrawable(resources)?.mutate() ?: it }
                                ?.also { faces[key] = it }
                    if (face != null) {
                        face.setBounds(x.toInt(), y.toInt(), (x + cell).toInt(), (y + cell).toInt())
                        face.draw(canvas)
                    } else {
                        canvas.save()
                        canvas.translate(x, y)
                        canvas.scale(cell / 100f, cell / 100f)
                        canvas.drawPath(p.slot, paint)
                        canvas.restore()
                    }
                }
        }
    }
}

/** The page dots; the dot of the page in view is long, and the length moves with [position] while a page is dragged. */
private class HeroDots(context: Context, private val pages: Int, private val ink: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val d = resources.displayMetrics.density

    var position = 0f
        set(v) {
            field = v
            invalidate()
        }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), (18 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val n = pages.coerceAtMost(9)
        val widths = FloatArray(n) { (7 + 11 * (1 - abs(it - position)).coerceIn(0f, 1f)) * d }
        var x = (width - widths.sum() - (n - 1) * 5 * d) / 2
        for (i in 0 until n) {
            val on = (1 - abs(i - position)).coerceIn(0f, 1f)
            paint.color = (ink and 0xFFFFFF) or ((0x80 + (0x7F * on).toInt()) shl 24)
            box.set(x, height - 9 * d - 3.5f * d + 4 * d, x + widths[i], height - 9 * d + 3.5f * d + 4 * d)
            canvas.drawRoundRect(box, 3.5f * d, 3.5f * d, paint)
            x += widths[i] + 5 * d
        }
    }
}
