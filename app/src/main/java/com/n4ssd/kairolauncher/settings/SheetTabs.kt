package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.ui.ControlMotion
import com.n4ssd.kairolauncher.ui.housingFace
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.well
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a sheet's tab bar and its pages share. Most sheets are built again when a tab is picked, which would lose any
 * animation, so the pick leaves where it came from here and the bar and the pages built next start from there. A bar
 * built just before a deck (the usual order) hands the deck its pick, so a swipe on the pages picks a tab too.
 */
internal object TabMemory {
    private var from = -1
    private var to = -1
    private var at = 0L
    private var barFresh = false
    private var deckFresh = false
    var pending: Pending? = null

    class Pending(val bar: SheetTabBar, val chosen: Int, val count: Int, val onPick: (Int) -> Unit)

    fun remember(fromTab: Int, toTab: Int) {
        from = fromTab
        to = toTab
        at = SystemClock.uptimeMillis()
        barFresh = true
        deckFresh = true
    }

    /** The tab the last pick left, for the bar built now, if that pick just led to [now]; asked once. */
    fun barCameFrom(now: Int): Int? = take(now, barFresh).also { if (it != null) barFresh = false }

    /** The same, for the pages built now. */
    fun deckCameFrom(now: Int): Int? = take(now, deckFresh).also { if (it != null) deckFresh = false }

    private fun take(now: Int, fresh: Boolean) =
        from.takeIf { fresh && to == now && from != now && SystemClock.uptimeMillis() - at < 1500 }
}

/**
 * Recessed-well + raised-key tab bar for 2-tab composite sheets (e.g. Grid | Padding, Size | Font & color).
 * Deliberately styled differently from [segmentedControl] so two pill bars never look identical on one sheet. The key
 * slides to the tab picked as "Controls motion" says (see [ControlMotion]), and follows a swipe on the [deck] under it.
 */
fun SettingsActivity.sheetTabs(
    tabs: List<String>,
    chosen: Int,
    deck: TabDeck? = null,
    onPick: (Int) -> Unit,
): View {
    val bar = SheetTabBar(this, tabs, chosen, onPick)
    if (deck != null) deck.bind(bar, onPick) else TabMemory.pending = TabMemory.Pending(bar, chosen, tabs.size, onPick)
    return bar
}

/**
 * Fixed-height container for multi-tab bottom sheets: measures every tab page (`measureAllChildren = true`) and shows
 * one, so switching tabs never resizes or shifts the sheet under the user's finger even when tabs differ in content
 * height. The pages slide when the tab changes and follow a sideways swipe. [paired]: it goes with the tab bar built
 * just before (false when the bar is built after it, then given the deck).
 */
fun SettingsActivity.sheetTabDeck(pages: List<View>, active: Int, paired: Boolean = true): TabDeck {
    val deck = TabDeck(this, pages, active)
    if (paired)
        TabMemory.pending?.takeIf { it.count == pages.size && it.chosen == active }?.let {
            deck.bind(it.bar, it.onPick)
            TabMemory.pending = null
        }
    return deck
}

internal class SheetTabBar(
    private val a: SettingsActivity,
    labels: List<String>,
    private val chosen: Int,
    onPick: (Int) -> Unit,
) : FrameLayout(a) {
    private val count = labels.size
    private val row = LinearLayout(a)
    private val texts = ArrayList<TextView>()
    private val face: Drawable =
        if (a.m3.housing) a.housingFace(a.m3.raised, 11 * a.dp) else a.rounded(a.m3.raised, 11 * a.dp)
    private val mode = ControlMotion.mode(a.looks)
    private var fromPos = chosen.toFloat()
    private var t = 1f
    private var dragPos: Float? = null

    private val pill =
        object : View(a) {
            override fun onDraw(canvas: Canvas) {
                if (row.childCount == 0) return
                val (l, r) = ends()
                // The edges are the bar's coordinates; this view starts inside the bar's padding.
                face.setBounds((l - left).roundToInt(), row.top - top, (r - left).roundToInt(), row.bottom - top)
                face.draw(canvas)
            }
        }

    init {
        val p = (4 * a.dp).roundToInt()
        background = if (a.m3.housing) a.well(14 * a.dp) else a.rounded(a.m3.well, 14 * a.dp)
        setPadding(p, p, p, p)
        addView(pill, LayoutParams(-1, -1))
        row.isBaselineAligned = false
        labels.forEachIndexed { i, label ->
            val selected = i == chosen
            val tv =
                a.text(label, 14f, if (selected) a.m3.onSurface else a.m3.onSurfaceVariant, medium = selected).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = (48 * a.dp).roundToInt()
                    setPadding((8 * a.dp).roundToInt(), (4 * a.dp).roundToInt(), (8 * a.dp).roundToInt(), (4 * a.dp).roundToInt())
                    background = a.pressable(null, 11 * a.dp)
                    isSelected = selected
                    accessibilityDelegate =
                        object : View.AccessibilityDelegate() {
                            override fun onInitializeAccessibilityNodeInfo(
                                v: View,
                                info: android.view.accessibility.AccessibilityNodeInfo,
                            ) {
                                super.onInitializeAccessibilityNodeInfo(v, info)
                                info.isSelected = selected
                            }
                        }
                    setOnClickListener {
                        if (i != chosen) {
                            tick()
                            TabMemory.remember(chosen, i)
                            onPick(i)
                        }
                    }
                }
            texts += tv
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
        addView(row, LayoutParams(-1, -2))
        TabMemory.barCameFrom(chosen)?.let { came ->
            if (mode != ControlMotion.OFF && ValueAnimator.areAnimatorsEnabled()) {
                fromPos = came.toFloat()
                t = 0f
                post {
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = ControlMotion.millis(mode)
                        addUpdateListener {
                            t = it.animatedValue as Float
                            update()
                        }
                        start()
                    }
                }
            }
        }
    }

    /** The key follows a swipe: [pos] is the tab it is over, 1.5 halfway between the second and the third; null to let go. */
    fun drag(pos: Float?) {
        dragPos = pos?.coerceIn(-0.25f, count - 0.75f)
        update()
    }

    private fun update() {
        recolor()
        pill.invalidate()
    }

    private fun edgeLeft(pos: Float): Float = edge(pos, false)

    private fun edgeRight(pos: Float): Float = edge(pos, true)

    private fun edge(pos: Float, right: Boolean): Float {
        val i = pos.toInt().coerceIn(0, count - 1)
        val j = (i + 1).coerceAtMost(count - 1)
        val f = pos - i
        fun of(k: Int) = row.getChildAt(k).let { (if (right) it.right else it.left) + row.left }.toFloat()
        return of(i) + (of(j) - of(i)) * f
    }

    private fun ends(): Pair<Float, Float> {
        if (row.childCount == 0) return 0f to 0f
        dragPos?.let { return edgeLeft(it) to edgeRight(it) }
        if (t >= 1f) return edgeLeft(chosen.toFloat()) to edgeRight(chosen.toFloat())
        val (low, high) = ControlMotion.ends(mode, t, chosen > fromPos)
        val l0 = edgeLeft(fromPos)
        val r0 = edgeRight(fromPos)
        val l1 = edgeLeft(chosen.toFloat())
        val r1 = edgeRight(chosen.toFloat())
        return (l0 + (l1 - l0) * low) to (r0 + (r1 - r0) * high)
    }

    private fun recolor() {
        if (row.childCount == 0) return
        val (l, r) = ends()
        texts.forEachIndexed { i, tv ->
            val mid = row.getChildAt(i).let { (it.left + it.right) / 2f + row.left }
            tv.setTextColor(if (mid in l..r) a.m3.onSurface else a.m3.onSurfaceVariant)
        }
    }
}

/** The pages of a sheet's tabs, one shown, the others kept measured: see [sheetTabDeck]. */
class TabDeck internal constructor(
    private val a: SettingsActivity,
    private val pages: List<View>,
    var active: Int,
) : FrameLayout(a) {
    private var bar: SheetTabBar? = null
    private var onPick: ((Int) -> Unit)? = null
    private var busy = false
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    /** The touch began on a slider or a sideways list, which keep their own drags. */
    private var onDraggable = false
    private var velocity: VelocityTracker? = null
    private val slop = ViewConfiguration.get(a).scaledTouchSlop
    private val mode = ControlMotion.mode(a.looks)

    init {
        measureAllChildren = true
        pages.forEach { addView(it, LayoutParams(-1, -2)) }
        showOnly(active)
        TabMemory.deckCameFrom(active)?.let { came ->
            if (mode != ControlMotion.OFF && ValueAnimator.areAnimatorsEnabled()) post { glide(came, active) }
        }
    }

    internal fun bind(bar: SheetTabBar, onPick: (Int) -> Unit) {
        this.bar = bar
        this.onPick = onPick
    }

    /** Shows page [i], sliding to it from the one shown (as "Controls motion" says). */
    fun show(i: Int) {
        val from = active
        active = i
        if (from != i && mode != ControlMotion.OFF && ValueAnimator.areAnimatorsEnabled()) glide(from, i) else showOnly(i)
    }

    private fun showOnly(i: Int) {
        pages.forEachIndexed { k, page ->
            val shown = k == i
            page.visibility = if (shown) View.VISIBLE else View.INVISIBLE
            page.translationX = 0f
            page.importantForAccessibility =
                if (shown) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    private fun glide(from: Int, to: Int) {
        val w = width.toFloat().takeIf { it > 0 } ?: return showOnly(to)
        val dir = if (to > from) 1f else -1f
        pages[from].visibility = View.VISIBLE
        pages[to].visibility = View.VISIBLE
        busy = true
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ControlMotion.millis(mode)
            addUpdateListener {
                val p = ControlMotion.glide(mode, it.animatedValue as Float)
                pages[from].translationX = -dir * w * p
                pages[to].translationX = dir * w * (1 - p)
            }
            addListener(
                object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        busy = false
                        showOnly(active)
                    }
                },
            )
            start()
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (pages.size < 2 || busy) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                dragging = false
                onDraggable = draggableAt(this, e.x, e.y)
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(e) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(e)
                val dx = e.x - downX
                if (!dragging && !onDraggable && abs(dx) > slop && abs(dx) > abs(e.y - downY) * 1.5f) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
        }
        return dragging
    }

    /** Whether a slider or a sideways scroller lies under ([x], [y]) in [group]'s own coordinates. */
    private fun draggableAt(group: android.view.ViewGroup, x: Float, y: Float): Boolean {
        for (i in group.childCount - 1 downTo 0) {
            val child = group.getChildAt(i)
            if (child.visibility != View.VISIBLE) continue
            val cx = x + group.scrollX - child.left - child.translationX
            val cy = y + group.scrollY - child.top - child.translationY
            if (cx < 0 || cy < 0 || cx > child.width || cy > child.height) continue
            if (child is android.widget.SeekBar || child is android.widget.HorizontalScrollView) return true
            if (child is android.view.ViewGroup && draggableAt(child, cx, cy)) return true
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!dragging) return false
        velocity?.addMovement(e)
        val w = width.toFloat().coerceAtLeast(1f)
        val dx = e.x - downX
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> follow(dx, w)
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                velocity?.computeCurrentVelocity(1000)
                val vx = velocity?.xVelocity ?: 0f
                val offset = shown(dx, w)
                val next = active + if (offset < 0) 1 else -1
                val go =
                    e.actionMasked == MotionEvent.ACTION_UP &&
                        next in pages.indices &&
                        (abs(offset) > w * 0.3f || (abs(vx) > 900f && (vx < 0) == (offset < 0)))
                settle(offset, if (go) -Math.signum(offset) * w else 0f, w, if (go) next else active)
            }
        }
        return true
    }

    /** How far the finger has really taken the page: it resists at the first and the last. */
    private fun shown(dx: Float, w: Float): Float {
        val atEnd = (dx < 0 && active == pages.lastIndex) || (dx > 0 && active == 0)
        return if (atEnd) dx * 0.25f else dx
    }

    private fun follow(dx: Float, w: Float) {
        val offset = shown(dx, w)
        pages.forEachIndexed { k, page -> if (k != active) page.visibility = View.INVISIBLE }
        pages[active].translationX = offset
        val next = active + if (offset < 0) 1 else -1
        if (next in pages.indices) {
            pages[next].visibility = View.VISIBLE
            pages[next].translationX = offset + if (offset < 0) w else -w
        }
        bar?.drag(active - offset / w)
    }

    /** From [from] px of drag to [to] px (a whole page, or back), landing on [target]. */
    private fun settle(from: Float, to: Float, w: Float, target: Int) {
        busy = true
        val moved = to != 0f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ControlMotion.millis(mode)
            addUpdateListener {
                val p = ControlMotion.glide(mode, it.animatedValue as Float)
                val offset = from + (to - from) * p
                pages[active].translationX = offset
                val next = active + if (from < 0) 1 else -1
                if (next in pages.indices) pages[next].translationX = offset + if (from < 0) w else -w
                bar?.drag(active - offset / w)
            }
            addListener(
                object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        busy = false
                        active = target
                        showOnly(target)
                        bar?.drag(null)
                        if (moved) onPick?.invoke(target)
                    }
                },
            )
            start()
        }
    }
}
