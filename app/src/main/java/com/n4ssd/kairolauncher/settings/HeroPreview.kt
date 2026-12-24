package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.applyTransform
import com.n4ssd.kairolauncher.home.pageTransform
import com.n4ssd.kairolauncher.icons.shapePath
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.isDock
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PACKED_COLS = 5
private const val PACKED = PACKED_COLS * 2

/**
 * One thing drawn on a board: an icon ([face], known by [item]), a widget's block, or an empty slot (neither). Its place
 * is in the board's pixels.
 */
private class Spot(val box: RectF, val item: Item? = null, val face: Drawable? = null, val block: Boolean = false)

/** What a board's drawing needs: the icon shape for empty slots, and the colour they're faintly drawn in. */
private class Brush(val slot: Path, val ink: Int) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = android.content.res.Resources.getSystem().displayMetrics.density

    fun draw(canvas: Canvas, spot: Spot, box: RectF = spot.box, alpha: Float = 1f) {
        if (alpha <= 0f) return
        val face = spot.face
        if (face != null) {
            // The same drawable the home screen draws: its bounds and strength are put back after.
            val was = face.copyBounds()
            val strength = face.alpha
            face.setBounds(box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt())
            face.alpha = (255 * alpha).roundToInt()
            face.draw(canvas)
            face.alpha = strength
            face.bounds = was
            return
        }
        paint.color = ink and 0xFFFFFF or ((0x1C * alpha).roundToInt() shl 24)
        if (spot.block) {
            canvas.drawRoundRect(box, 12 * d, 12 * d, paint)
        } else {
            canvas.save()
            canvas.translate(box.left, box.top)
            canvas.scale(box.width() / 100f, box.height() / 100f)
            canvas.drawPath(slot, paint)
            canvas.restore()
        }
    }
}

/**
 * The preview in the settings header: the home screen's real grid, each icon at its place and the dock under it, that
 * swipes with the page effect chosen. Reduced, it's every icon packed five by two; the icons glide between the two.
 */
internal class HeroPreview(private val a: SettingsActivity, private val cols: Int, private val rows: Int, pages: Int) :
    FrameLayout(a) {
    private val d = resources.displayMetrics.density
    private val home: MainActivity = a.home
    private val prefs = a.getSharedPreferences("hero", Context.MODE_PRIVATE)
    var reduced = prefs.getBoolean("reduced", false)
        private set

    private val brush =
        Brush(shapePath(a.looks.str("shape"), Rect(0, 0, 100, 100)), a.m3.onSurface)
    private val items = home.pageLayout.items
    private val sub = home.sub.toFloat()
    private val docked = if (a.looks.dockOn) items.filter { it.page == -1 && it.x < a.looks.dockCols } else emptyList()

    /** Every icon, page by page in reading order, then the dock's. */
    private val icons =
        (items.filter { !isDock(it.page) && !it.isBlock }.sortedWith(compareBy({ it.page }, { it.y }, { it.x })) +
                docked.sortedBy { it.x })
            .mapNotNull { i -> home.resolve(i)?.let { i to it.second } }

    private val chunks = icons.chunked(PACKED).ifEmpty { listOf(emptyList()) }

    private val fullDots = HeroDots(a, pages, a.m3.onSurface)
    private val full =
        HeroPager(a, pages, a.looks.str("scrollEffect"), brush, { w -> gridHeight(w, cols, rows) }, ::pageSpots) {
            fullDots.position = it
        }
    private val dock = HeroBoard(a, brush, { w -> if (docked.isEmpty()) 0 else (side(w, a.looks.dockCols) + 6 * d).roundToInt() }, ::dockSpots)
    private val smallDots = HeroDots(a, chunks.size, a.m3.onSurface)
    private val small =
        HeroPager(a, chunks.size, "simple", brush, { w -> gridHeight(w, PACKED_COLS, 2) }, ::packedSpots) {
            smallDots.position = it
        }

    private val open = column(full, fullDots, dock)
    private val closed = column(small, smallDots)
    private val glide = Glide(a)
    private var t = if (reduced) 1f else 0f
    private var motion: ValueAnimator? = null

    init {
        addView(open, LayoutParams(-1, -2))
        addView(closed, LayoutParams(-1, -2))
        addView(glide, LayoutParams(-1, -1))
        settle()
    }

    private fun column(vararg views: View) =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            for (v in views) addView(v, LinearLayout.LayoutParams(-1, -2))
        }

    private fun side(width: Int, across: Int) = minOf(width / across.toFloat() - 7 * d, 40 * d)

    private fun gridHeight(width: Int, across: Int, down: Int) =
        (down * side(width, across) + (down - 1) * 9 * d).roundToInt()

    /** The box of the cell at ([x], [y]), [across] columns spread over [width]. */
    private fun cell(width: Int, across: Int, x: Float, y: Float): RectF {
        val size = side(width, across)
        val left = width.toFloat() / across * (x + 0.5f) - size / 2
        val top = y * (size + 9 * d)
        return RectF(left, top, left + size, top + size)
    }

    private fun pageSpots(page: Int, width: Int): List<Spot> {
        val taken = HashSet<Int>()
        val spots = ArrayList<Spot>()
        for (i in items.filter { it.page == page }) {
            val x = i.x / sub
            val y = i.y / sub
            if (x >= cols || y >= rows) continue
            val w = i.w / sub
            val h = i.h / sub
            for (r in y.toInt() until minOf(rows, kotlin.math.ceil(y + h).toInt()))
                for (c in x.toInt() until minOf(cols, kotlin.math.ceil(x + w).toInt())) taken += r * cols + c
            if (i.isBlock) {
                val from = cell(width, cols, x, y)
                val to = cell(width, cols, minOf(x + w, cols.toFloat()) - 1, minOf(y + h, rows.toFloat()) - 1)
                spots += Spot(RectF(from.left, from.top, to.right, to.bottom), i, block = true)
            } else {
                val face = icons.firstOrNull { it.first == i }?.second ?: continue
                spots += Spot(cell(width, cols, x, y), i, face)
            }
        }
        for (r in 0 until rows)
            for (c in 0 until cols) if (r * cols + c !in taken) spots += Spot(cell(width, cols, c.toFloat(), r.toFloat()))
        return spots
    }

    private fun dockSpots(width: Int): List<Spot> {
        val across = a.looks.dockCols
        val spots =
            docked.mapNotNull { i ->
                val face = icons.firstOrNull { it.first == i }?.second ?: return@mapNotNull null
                Spot(cell(width, across, i.x.toFloat(), 0f).apply { offset(0f, 2 * d) }, i, face)
            }
        val filled = docked.map { it.x }.toSet()
        return spots + (0 until across).filter { it !in filled }.map { Spot(cell(width, across, it.toFloat(), 0f).apply { offset(0f, 2 * d) }) }
    }

    private fun packedSpots(chunk: Int, width: Int): List<Spot> =
        chunks.getOrElse(chunk) { emptyList() }.mapIndexed { i, (item, face) ->
            Spot(cell(width, PACKED_COLS, (i % PACKED_COLS).toFloat(), (i / PACKED_COLS).toFloat()), item, face)
        }

    /** Reduces the preview, or opens it again. */
    fun toggle() {
        motion?.cancel()
        reduced = !reduced
        prefs.edit().putBoolean("reduced", reduced).apply()
        val to = if (reduced) 1f else 0f
        if (!ValueAnimator.areAnimatorsEnabled() || width == 0) {
            t = to
            settle()
            requestLayout()
            return
        }
        // Keep the icons one was looking at in view on the other side.
        if (reduced) {
            val seen = items.filter { it.page == full.page }
            small.show(chunks.indexOfFirst { c -> c.any { it.first in seen } }.coerceAtLeast(0))
        } else {
            chunks.getOrNull(small.page)?.firstOrNull { !isDock(it.first.page) }?.let { full.show(it.first.page) }
        }
        glide.prepare()
        open.visibility = INVISIBLE
        closed.visibility = INVISIBLE
        glide.visibility = VISIBLE
        motion =
            ValueAnimator.ofFloat(t, to).apply {
                duration = 460
                interpolator = PathInterpolator(0.3f, 0f, 0.1f, 1f)
                addUpdateListener {
                    t = it.animatedValue as Float
                    requestLayout()
                    glide.invalidate()
                    if (t == to) settle()
                }
                start()
            }
    }

    /** At rest, only the board in use is there, to be seen and swiped. */
    private fun settle() {
        open.visibility = if (reduced) INVISIBLE else VISIBLE
        closed.visibility = if (reduced) VISIBLE else INVISIBLE
        glide.visibility = INVISIBLE
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val exact = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        open.measure(exact, free)
        closed.measure(exact, free)
        val h = (open.measuredHeight + (closed.measuredHeight - open.measuredHeight) * t).roundToInt()
        glide.measure(exact, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }

    override fun onDetachedFromWindow() {
        motion?.cancel()
        t = if (reduced) 1f else 0f
        settle()
        super.onDetachedFromWindow()
    }

    /** The icons on their way between the two boards: the ones on both travel, the others fade. */
    private inner class Glide(context: Context) : View(context) {
        private var from: List<Spot> = emptyList()
        private var to: List<Spot> = emptyList()
        private val box = RectF()

        fun prepare() {
            val drop = (full.measuredHeight + fullDots.measuredHeight).toFloat()
            from =
                pageSpots(full.page, width) +
                    dockSpots(width).map { Spot(RectF(it.box).apply { offset(0f, drop) }, it.item, it.face, it.block) }
            to = packedSpots(small.page, width)
        }

        override fun onDraw(canvas: Canvas) {
            val there = to.associateBy { it.item }
            val moving = HashSet<Item>()
            for (s in from) {
                val end = if (s.face != null) there[s.item] else null
                if (end == null) {
                    brush.draw(canvas, s, alpha = (1 - t * 1.6f).coerceIn(0f, 1f))
                    continue
                }
                s.item?.let(moving::add)
                box.set(
                    s.box.left + (end.box.left - s.box.left) * t,
                    s.box.top + (end.box.top - s.box.top) * t,
                    s.box.right + (end.box.right - s.box.right) * t,
                    s.box.bottom + (end.box.bottom - s.box.bottom) * t,
                )
                brush.draw(canvas, s, box)
            }
            for (s in to) {
                if (s.item in moving) continue
                val grow = (1 - t) * 0.2f * s.box.width()
                box.set(s.box)
                box.inset(grow, grow)
                brush.draw(canvas, s, box, ((t - 0.35f) / 0.65f).coerceIn(0f, 1f))
            }
        }
    }
}

/** One still board of spots. */
private class HeroBoard(
    context: Context,
    private val brush: Brush,
    private val heightFor: (Int) -> Int,
    private val spotsFor: (Int) -> List<Spot>,
) : View(context) {
    private var spots: List<Spot> = emptyList()
    private var made = 0

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        setMeasuredDimension(w, heightFor(w))
    }

    override fun onDraw(canvas: Canvas) {
        if (made != width) {
            made = width
            spots = spotsFor(width)
        }
        for (s in spots) brush.draw(canvas, s)
    }
}

/** Boards side by side that follow a finger, each moved by [pageTransform] exactly as the real home screen does. */
private class HeroPager(
    context: Context,
    private val pages: Int,
    private val effect: String,
    brush: Brush,
    private val heightFor: (Int) -> Int,
    spotsFor: (page: Int, width: Int) -> List<Spot>,
    private val onPosition: (Float) -> Unit,
) : ViewGroup(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var dragging = false
    private var settle: ValueAnimator? = null

    /** The board in view, or the one being settled on. */
    var page = 0
        private set

    init {
        for (p in 0 until pages) addView(HeroBoard(context, brush, heightFor) { spotsFor(p, it) })
    }

    /** Puts board [target] in view without moving to it. */
    fun show(target: Int) {
        settle?.cancel()
        page = target.coerceIn(0, maxOf(0, pages - 1))
        scrollTo(page * width, 0)
        onPosition(page.toFloat())
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val h = heightFor(w)
        for (i in 0 until childCount)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).layout(i * (r - l), 0, (i + 1) * (r - l), b - t)
        if (!dragging && settle?.isRunning != true) scrollTo(page * (r - l), 0)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (width == 0) return
        for (i in 0 until childCount) getChildAt(i).applyTransform(pageTransform(effect, (i * width - l) / width.toFloat()))
        onPosition(l / width.toFloat())
    }

    private fun snap(target: Int) {
        settle?.cancel()
        page = target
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
                    dragging = false
                    snap(pos.roundToInt().coerceIn(0, pages - 1))
                }
                tracker = null
            }
        }
        return true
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
        // Past nine, the dots stand for the pages around the one in view.
        val first = (position.roundToInt() - 4).coerceIn(0, maxOf(0, pages - n))
        val at = position - first
        val widths = FloatArray(n) { (7 + 11 * (1 - abs(it - at)).coerceIn(0f, 1f)) * d }
        var x = (width - widths.sum() - (n - 1) * 5 * d) / 2
        for (i in 0 until n) {
            val on = (1 - abs(i - at)).coerceIn(0f, 1f)
            paint.color = (ink and 0xFFFFFF) or ((0x80 + (0x7F * on).toInt()) shl 24)
            box.set(x, height - 9 * d - 3.5f * d + 4 * d, x + widths[i], height - 9 * d + 3.5f * d + 4 * d)
            canvas.drawRoundRect(box, 3.5f * d, 3.5f * d, paint)
            x += widths[i] + 5 * d
        }
    }
}
