package com.n4ssd.kairolauncher.settings

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.home.openFolder
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.DEFAULT_DOCK_PAGE
import com.n4ssd.kairolauncher.model.DOCK_PAD_X_STEPS
import com.n4ssd.kairolauncher.model.DOCK_PAD_Y_STEPS
import com.n4ssd.kairolauncher.model.PADDING_STEPS
import com.n4ssd.kairolauncher.model.dockPaddingOf
import com.n4ssd.kairolauncher.model.paddingOf
import com.n4ssd.kairolauncher.settingsCategory
import com.n4ssd.kairolauncher.ui.SearchBeam
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the editor changes. [PICK] is home with each part outlined, to touch the one to change. */
const val EDIT_PICK = "pick"
const val EDIT_SEARCH = "search"
const val EDIT_DOCK = "dock"
const val EDIT_ICONS = "icons"
const val EDIT_DRAWER = "drawer"
const val EDIT_FOLDER = "folder"

/** Opens the editor over home, on [target] and its [tab]. */
fun MainActivity.openEditor(target: String = EDIT_PICK, tab: Int = 0) {
    startActivity(Intent(this, EditorActivity::class.java).putExtra("target", target).putExtra("tab", tab))
}

/** A settings row of something changed on home itself: Settings closes and the editor opens there. */
fun SettingsActivity.editorRow(title: Int, target: String, tab: Int): View =
    listItem(null, getString(title), getString(R.string.editor_on_home)) {
        val h = home
        finishAndRemoveTask()
        h.openEditor(target, tab)
    }

/** A tab: its name and what it holds, settings' keys and the editor's own "@" rows. */
private class Tab(val name: Int, vararg val keys: String)

private val TABS =
    mapOf(
        EDIT_SEARCH to
            listOf(
                Tab(R.string.editor_place, "@place"),
                Tab(R.string.editor_shape, "searchStyle"),
                Tab(R.string.editor_logo, "searchIcons"),
                Tab(R.string.editor_color, "searchColor"),
            ),
        EDIT_DOCK to
            listOf(
                Tab(R.string.editor_back, "dockBg", "dockColor", "dockAlpha", "dockShadow"),
                Tab(R.string.editor_icons, "dockCols", "dockIconSize", "dockLabels", "@dockPadding"),
                Tab(R.string.editor_pages, "dockPages", "@dockPage", "dockPos"),
            ),
        EDIT_ICONS to
            listOf(
                Tab(R.string.editor_grid, "cols", "rows", "subgrid", "@pageMargin"),
                Tab(R.string.editor_size, "iconSize"),
                Tab(R.string.editor_names, "labels", "labelSize", "labelColor", "labelFont", "labelLines", "labelShadow"),
            ),
        EDIT_DRAWER to
            listOf(
                Tab(R.string.editor_style, "drawerStyle", "drawerTheme", "drawerAlpha", "drawerFrost"),
                Tab(R.string.editor_grid, "drawerCols", "drawerRows", "drawerGridLand", "drawerIconSize"),
                Tab(R.string.editor_names, "drawerLabels", "drawerLabelSize"),
            ),
        EDIT_FOLDER to
            listOf(
                Tab(R.string.editor_preview, "folderPreview", "folderClip", "folderFirstBig", "folderIconColor"),
                Tab(R.string.editor_back, "folderBg"),
                Tab(R.string.editor_window, "folderWindow", "folderScroll", "folderColor", "folderAlpha", "folderRadius"),
                Tab(R.string.editor_grid, "folderCols", "folderRows"),
                Tab(
                    R.string.editor_names,
                    "folderIconSize",
                    "folderNames",
                    "folderLabelSize",
                    "folderLabelFont",
                    "folderLabelColor",
                ),
            ),
    )

/** The choices drawn as round tiles, and the sign each value wears. */
private val TILES =
    mapOf(
        "dockBg" to mapOf("housing" to "▣", "glass" to "◇", "none" to "∅", "rect" to "▬", "rounded" to "●", "card" to "▤"),
        "drawerStyle" to mapOf("housing" to "▣", "glass" to "◇", "grid" to "▦", "list" to "☰", "pages" to "⋯"),
        "folderPreview" to
            mapOf("grid" to "▚", "grid3" to "▦", "stack" to "❏", "line" to "⋯", "fan" to "⌒", "radial" to "✣"),
        "folderBg" to
            mapOf(
                "none" to "∅",
                "circle" to "◍",
                "disc" to "●",
                "platform" to "⏝",
                "square" to "■",
                "squircle" to "▢",
                "icon" to "◆",
                "border" to "○",
            ),
    )

/** Which tile was chosen before the tap that redraws them, so the new one can pop. */
private var tilePicked: String? = null

/**
 * Home is changed on home: this window is see-through over it, with a small panel holding the part's settings (the same
 * controls as Settings had) and a light going round it. Home is built again as each setting changes, so what is seen is
 * the real thing. Cancel and Back put the settings back as they were.
 */
class EditorActivity : SettingsActivity() {
    private var target = EDIT_PICK
    private var tab = 0
    private var fromPick = false
    private val before = HashMap<Choice, String>()
    private var dockPageBefore = 0
    private var lastBarPlace = "bottom"

    /** Home has a change to be built with. */
    private var pending = false

    private val rebuildHome = Runnable {
        pending = false
        val h = running() ?: return@Runnable
        h.rebuild()
        h.stale = false
        root.postDelayed({
            showPart()
            follow()
        }, 60)
    }

    /** The dock or the bar may have moved with the change: the panel and the places go by where they are now. */
    private fun follow() {
        root.postDelayed({
            panelBox?.let { panel ->
                if (target == EDIT_DOCK) {
                    (panel.layoutParams as FrameLayout.LayoutParams).bottomMargin =
                        root.height - dockTop() + (8 * dp).roundToInt()
                    panel.requestLayout()
                }
            }
            for (i in 0 until root.childCount) root.getChildAt(i).invalidate()
        }, 200)
    }

    private fun running() = MainActivity.running?.get()?.takeUnless { it.isDestroyed }

    override fun buildOwn(state: Bundle?): Boolean {
        // Folded or turned: home is another one now.
        if (state != null) {
            finish()
            return true
        }
        root = FrameLayout(this)
        setContentView(root)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
            else
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        root.setOnApplyWindowInsetsListener { _, ins ->
            @Suppress("DEPRECATION")
            run {
                insetTop = ins.systemWindowInsetTop
                insetBottom = ins.systemWindowInsetBottom
            }
            root.post { draw() }
            ins
        }
        go(intent.getStringExtra("target") ?: EDIT_PICK, intent.getIntExtra("tab", 0))
        return true
    }

    private fun go(to: String, at: Int = 0) {
        fromPick = to != EDIT_PICK && target == EDIT_PICK && before.isEmpty() && root.childCount > 0
        target = to
        tab = at
        before.clear()
        for (t in TABS[to].orEmpty()) for (k in t.keys) {
            val key =
                when (k) {
                    "@place" -> "searchBar"
                    "@pageMargin" -> "pageMargin"
                    "@dockPadding" -> "dockPadding"
                    else -> k
                }
            choiceOf(key)?.let { before[it] = looks[it] }
        }
        if (to == EDIT_SEARCH) {
            choiceOf("searchBeam")?.let { before[it] = looks[it] }
            looks.str("searchBar").takeIf { it != "off" }?.let { lastBarPlace = it }
        }
        dockPageBefore = store.data.getInt(DEFAULT_DOCK_PAGE, 0)
        // Laid out once home shows its part: the outlines and slots go by where things are.
        root.post {
            showPart()
            draw(entering = true)
        }
        // Opened from Settings, home may still be settling: the outlines follow where things end up.
        if (to == EDIT_PICK || to == EDIT_SEARCH) root.postDelayed({ if (target == to && tab == 0) draw() }, 600)
    }

    /** What the target needs open on home: the drawer for its settings, a folder's window for the window's. */
    private fun showPart() {
        val h = running() ?: return
        if (target == EDIT_DRAWER) {
            h.drawer.show(keyboard = false)
        } else {
            h.drawerOrNull?.hide()
        }
        h.overlays.closeAll()
        if (target == EDIT_FOLDER && tab >= 2) h.items.firstOrNull { it.folder }?.let { h.openFolder(it) }
    }

    private fun closePart() {
        val h = running() ?: return
        h.drawerOrNull?.hide()
        h.overlays.closeAll()
    }

    /** A setting was saved: the controls that show it are drawn again, and home is built again a moment later. */
    override fun applied(c: Choice?) {
        pending = true
        root.removeCallbacks(rebuildHome)
        root.postDelayed(rebuildHome, 300)
        // Steppers and switches carry their own motion, and drawing them again would start it over.
        if (c == null || !(stepped(c) || toggle(c) || c.key in listOf("pageMargin", "dockPadding")))
            root.post { draw() }
    }

    override fun changed(reload: com.n4ssd.kairolauncher.model.Reload) = applied(null)

    override fun refresh(): Unit? {
        draw()
        return Unit
    }

    private fun cancel() {
        var undone = false
        for ((c, v) in before) if (looks[c] != v) {
            looks[c] = v
            undone = true
        }
        if (store.data.getInt(DEFAULT_DOCK_PAGE, 0) != dockPageBefore) {
            store.data.edit().putInt(DEFAULT_DOCK_PAGE, dockPageBefore).apply()
            undone = true
        }
        if (undone || pending) {
            pending = false
            root.removeCallbacks(rebuildHome)
            running()?.let {
                it.rebuild()
                it.stale = false
            }
        }
        leave()
    }

    private fun leave() {
        if (pending) {
            pending = false
            root.removeCallbacks(rebuildHome)
            running()?.let {
                it.rebuild()
                it.stale = false
            }
        }
        closePart()
        if (fromPick) go(EDIT_PICK) else close()
    }

    private fun close() {
        closePart()
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    override fun handleBack() = if (target == EDIT_PICK) close() else cancel()

    override fun backPreview(progress: Float) {}

    override fun backPreviewEnd(animated: Boolean) {}

    // ---- Drawing the window ----

    private var panelBox: LinearLayout? = null

    private fun draw(entering: Boolean = false) {
        if (root.height == 0) return
        root.removeAllViews()
        panelBox = null
        if (target == EDIT_PICK) return drawPick()
        if (target == EDIT_SEARCH && tab == 0) root.addView(Slots(), FrameLayout.LayoutParams(-1, -1))
        val panel = panel()
        panelBox = panel
        val side = (12 * dp).roundToInt()
        val params =
            FrameLayout.LayoutParams(minOf(root.width - 2 * side, (480 * dp).roundToInt()), -2).apply {
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                bottomMargin =
                    when (target) {
                        // Above the dock and in the middle of the screen, so what changes stays in sight.
                        EDIT_DOCK -> root.height - dockTop() + (8 * dp).roundToInt()
                        EDIT_SEARCH -> (root.height * 0.29f).roundToInt()
                        else -> insetBottom + side
                    }
            }
        root.addView(panel, params)
        if (entering) {
            panel.alpha = 0f
            panel.translationY = 60 * dp
            panel.animate().alpha(1f).translationY(0f).setDuration(380).setInterpolator(OvershootInterpolator(1.4f))
        }
    }

    private fun panel(): LinearLayout {
        val tabs = TABS.getValue(target)
        val pad = (10 * dp).roundToInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = rounded((m3.surfaceContainer and 0xFFFFFF) or (0xF2 shl 24), 28 * dp)
            foreground = SearchBeam(this, 28 * dp, 2 * dp)
            isClickable = true
            addView(
                liquidSegments(tabs.map { getString(it.name) }, tab, true) {
                    tab = it
                    showPart()
                    draw()
                },
            )
            val rows =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    for (k in tabs[tab].keys) rows(this, k)
                }
            val most = (root.height * if (target == EDIT_SEARCH) 0.24f else 0.32f).roundToInt()
            val scroll =
                object : ScrollView(context) {
                    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
                        super.onMeasure(
                            widthMeasureSpec,
                            MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST),
                        )
                }
            scroll.addView(rows)
            addView(scroll, LinearLayout.LayoutParams(-1, -2))
            addView(footer())
        }
    }

    private fun footer(): View =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (8 * dp).roundToInt(), 0, 0)
            addView(pill(getString(R.string.cancel), false) { cancel() })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            if (target == EDIT_SEARCH) {
                val lit = looks.on("searchBeam")
                addView(
                    pill(getString(R.string.editor_light), lit) {
                        choiceOf("searchBeam")?.let { applyChoice(it, if (lit) "off" else "on") }
                        draw()
                    },
                )
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            }
            addView(pill(getString(R.string.ok), true) { leave() })
        }

    private fun pill(label: String, filled: Boolean, onTap: () -> Unit): TextView {
        val fill = if (filled) m3.primary else m3.surfaceHighest
        return text(label, 14f, onColor(fill), medium = true).apply {
            gravity = Gravity.CENTER
            minHeight = (44 * dp).roundToInt()
            setPadding((20 * dp).roundToInt(), 0, (20 * dp).roundToInt(), 0)
            background = pressable(rounded(fill, 22 * dp), 22 * dp)
            isClickable = true
            setOnClickListener {
                tick()
                onTap()
            }
        }
    }

    // ---- The controls ----

    private fun toggle(c: Choice) = c.values.toSet() == setOf("on", "off")

    private fun stepped(c: Choice) =
        c.values.count { it.toIntOrNull() != null } >= 3 &&
            c.values.all { it.toIntOrNull() != null || it in listOf("home", "auto", "off") }

    /** What a stepper's drop shows: short, the drop is small. */
    private fun short(c: Choice, i: Int): String =
        when (val v = c.values[i]) {
            "home" -> getString(R.string.editor_same)
            "auto" -> getString(R.string.editor_auto)
            "off" -> getString(R.string.off)
            else -> c.shown.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: v
        }

    private fun caption(text: CharSequence) =
        text(text, 13f, m3.onSurfaceVariant).apply {
            setPadding((12 * dp).roundToInt(), (10 * dp).roundToInt(), (12 * dp).roundToInt(), (4 * dp).roundToInt())
        }

    private fun rows(list: LinearLayout, key: String) {
        when (key) {
            "@place" -> return place(list)
            "@pageMargin" -> return pageMargin(list)
            "@dockPadding" -> return dockPadding(list)
            "@dockPage" -> return dockPage(list)
        }
        val c = choiceOf(key) ?: return
        val value = looks[c]
        when {
            TILES[key] != null -> tiles(list, c, TILES.getValue(key))
            toggle(c) -> settingsCategory(c.group, list, keys = listOf(key))
            c.values.any { it.startsWith("#") } ->
                list.addView(colorLinkRow(c, value) { applyChoice(c, it) })
            stepped(c) ->
                list.addView(
                    stepperRow(
                        getString(c.title),
                        null,
                        c.values.indexOf(value).coerceAtLeast(0),
                        0,
                        c.values.lastIndex,
                        label = { short(c, it) },
                    ) { applyChoice(c, c.values[it]) },
                )
            c.values.size <= 4 && c.values.indices.all { choiceName(c, it).length <= 12 } -> {
                list.addView(caption(getString(c.title)))
                list.addView(
                    liquidSegments(c.values.indices.map { choiceName(c, it) }, c.values.indexOf(value), true) {
                        applyChoice(c, c.values[it])
                    },
                )
            }
            else -> settingsCategory(c.group, list, keys = listOf(key))
        }
    }

    private fun tiles(list: LinearLayout, c: Choice, signs: Map<String, String>) {
        val value = looks[c]
        val columns = if (c.values.size > 6) 4 else c.values.size
        c.values.indices.chunked(columns).forEach { line ->
            val row = LinearLayout(this)
            for (i in line) {
                val v = c.values[i]
                val chosen = v == value
                val fill = if (chosen) m3.primary else m3.surfaceHighest
                val dot =
                    text(signs[v] ?: "•", 18f, onColor(fill)).apply {
                        gravity = Gravity.CENTER
                        background = rounded(fill, 22 * dp)
                    }
                val name =
                    text(choiceName(c, i), 11f, if (chosen) m3.onSurface else m3.onSurfaceVariant).apply {
                        gravity = Gravity.CENTER
                        maxLines = 2
                    }
                row.addView(
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(0, (8 * dp).roundToInt(), 0, (4 * dp).roundToInt())
                        addView(dot, LinearLayout.LayoutParams((44 * dp).roundToInt(), (44 * dp).roundToInt()))
                        addView(name)
                        background = pressable(null, 16 * dp)
                        isClickable = true
                        contentDescription = choiceName(c, i)
                        isSelected = chosen
                        setOnClickListener {
                            if (!chosen) {
                                tick()
                                tilePicked = c.key + v
                                applyChoice(c, v)
                            }
                        }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                if (tilePicked == c.key + v) {
                    tilePicked = null
                    dot.scaleX = 0.6f
                    dot.scaleY = 0.6f
                    dot.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(OvershootInterpolator(3f))
                }
            }
            repeat(columns - line.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            list.addView(row)
        }
    }

    private fun place(list: LinearLayout) {
        val c = choiceOf("searchBar") ?: return
        list.addView(caption(getString(R.string.editor_place_hint)).apply { gravity = Gravity.CENTER })
        list.addView(
            sheetToggle(getString(R.string.editor_show_bar), checked = looks[c] != "off") { on ->
                if (!on) lastBarPlace = looks[c].takeIf { it != "off" } ?: lastBarPlace
                applyChoice(c, if (on) lastBarPlace else "off")
            },
        )
    }

    private fun steps(list: LinearLayout, title: Int, values: List<Int>, value: Int, onStep: (Int) -> Unit) {
        list.addView(
            stepperRow(
                getString(title),
                null,
                values.indexOf(value).coerceAtLeast(0),
                0,
                values.lastIndex,
                label = { "${values[it]} dp" },
            ) { onStep(values[it]) },
        )
    }

    private fun pageMargin(list: LinearLayout) {
        val c = choiceOf("pageMargin") ?: return
        fun save(change: (Triple<Int, Int, Int>) -> Triple<Int, Int, Int>) {
            val (w, t, b) = change(paddingOf(looks[c]))
            applyChoice(c, "${w}x${t}x$b")
        }
        val (w, t, b) = paddingOf(looks[c])
        steps(list, R.string.editor_pad_sides, PADDING_STEPS, w) { v -> save { it.copy(first = v) } }
        steps(list, R.string.editor_pad_top, PADDING_STEPS, t) { v -> save { it.copy(second = v) } }
        steps(list, R.string.editor_pad_bottom, PADDING_STEPS, b) { v -> save { it.copy(third = v) } }
    }

    private fun dockPadding(list: LinearLayout) {
        val c = choiceOf("dockPadding") ?: return
        val (x, y) = dockPaddingOf(looks[c])
        steps(list, R.string.editor_pad_sides, DOCK_PAD_X_STEPS, x) { v ->
            applyChoice(c, "${v}x${dockPaddingOf(looks[c]).second}")
        }
        steps(list, R.string.editor_pad_updown, DOCK_PAD_Y_STEPS, y) { v ->
            applyChoice(c, "${dockPaddingOf(looks[c]).first}x$v")
        }
    }

    private fun dockPage(list: LinearLayout) {
        val pages = looks.dockPages
        if (pages < 2) return
        list.addView(
            stepperRow(
                getString(R.string.set_defaultDockPage),
                null,
                store.data.getInt(DEFAULT_DOCK_PAGE, 0).coerceIn(0, pages - 1) + 1,
                1,
                pages,
            ) {
                store.data.edit().putInt(DEFAULT_DOCK_PAGE, it - 1).apply()
                applied(null)
            },
        )
    }

    // ---- Where things are on home ----

    private fun onScreen(v: View?): RectF? {
        if (v == null || !v.isAttachedToWindow || !v.isShown || v.width == 0) return null
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        val mine = IntArray(2)
        root.getLocationOnScreen(mine)
        val x = (at[0] - mine[0]).toFloat()
        val y = (at[1] - mine[1]).toFloat()
        return RectF(x, y, x + v.width, y + v.height)
    }

    private fun dockRect(): RectF? = running()?.takeIf { it.looks.dockOn }?.let { onScreen(it.dock) }

    private fun dockTop(): Int = dockRect()?.top?.roundToInt() ?: (root.height - insetBottom - (100 * dp).roundToInt())

    /** Where the bar goes for each place: the one it is in as home shows it, the others about where it would be. */
    private fun places(): Map<String, RectF> {
        val height = 48 * dp
        val side = 16 * dp
        fun at(top: Float) = RectF(side, top, root.width - side, top + height)
        val above = dockTop() - height - 4 * dp
        val places =
            linkedMapOf(
                "top" to at(insetTop + 8 * dp),
                "bottom" to at(above - height - 20 * dp),
                "dockAbove" to at(above),
                "dockBelow" to at(root.height - insetBottom - height - 4 * dp),
            )
        val now = looks.str("searchBar")
        onScreen(running()?.searchView)?.let { if (now in places) places[now] = it }
        return places
    }

    /** The places the bar can go, outlined: touch one, or drag the bar to it. */
    private inner class Slots : View(this@EditorActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var held: String? = null
        private var dragging: RectF? = null
        private var grab = 0f

        private fun nearest(y: Float) = places().minBy { abs(it.value.centerY() - y) }.key

        override fun onDraw(canvas: Canvas) {
            val now = looks.str("searchBar")
            val near = dragging?.let { nearest(it.centerY()) }
            val c = choiceOf("searchBar") ?: return
            for ((key, r) in places()) {
                val radius = r.height() / 2
                if (key == near) {
                    paint.style = Paint.Style.FILL
                    paint.color = (m3.primary and 0xFFFFFF) or (0x66 shl 24)
                    canvas.drawRoundRect(r, radius, radius, paint)
                }
                if (key == now) continue
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f * dp
                paint.color = 0xB3FFFFFF.toInt()
                paint.pathEffect = DashPathEffect(floatArrayOf(6 * dp, 5 * dp), 0f)
                canvas.drawRoundRect(r, radius, radius, paint)
                paint.pathEffect = null
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.textSize = 12 * resources.displayMetrics.scaledDensity
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(
                    choiceName(c, c.values.indexOf(key)),
                    r.centerX(),
                    r.centerY() - (paint.ascent() + paint.descent()) / 2,
                    paint,
                )
            }
            dragging?.let {
                paint.style = Paint.Style.FILL
                paint.color = (m3.primary and 0xFFFFFF) or (0xCC shl 24)
                canvas.drawRoundRect(it, it.height() / 2, it.height() / 2, paint)
            }
        }

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = places().entries.firstOrNull { it.value.contains(e.x, e.y) }?.key ?: return false
                    grab = e.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val from = places()[held] ?: return true
                    // Only the bar itself is dragged.
                    if (held == looks.str("searchBar") && (dragging != null || abs(e.y - grab) > 8 * dp)) {
                        dragging = RectF(from).apply { offset(0f, e.y - grab) }
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val to = dragging?.let { nearest(it.centerY()) } ?: held
                    dragging = null
                    held = null
                    val c = choiceOf("searchBar")
                    if (to != null && c != null && to != looks[c]) {
                        tick()
                        lastBarPlace = to
                        applyChoice(c, to)
                    }
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    dragging = null
                    held = null
                    invalidate()
                }
            }
            return true
        }
    }

    // ---- Choosing what to change ----

    private fun drawPick() {
        val h = running() ?: return
        fun zone(r: RectF, name: Int, to: String) {
            val label =
                text(getString(name), 12f, onColor(m3.primary), medium = true).apply {
                    gravity = Gravity.CENTER
                    background = rounded(m3.primary, 12 * dp)
                    setPadding((10 * dp).roundToInt(), (3 * dp).roundToInt(), (10 * dp).roundToInt(), (3 * dp).roundToInt())
                }
            val box =
                FrameLayout(this).apply {
                    background =
                        android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 22 * dp
                            setColor((m3.primary and 0xFFFFFF) or (0x1F shl 24))
                            setStroke((2 * dp).roundToInt(), m3.primary, 8 * dp, 6 * dp)
                        }
                    addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
                    contentDescription = getString(name)
                    setOnClickListener {
                        tick()
                        go(to)
                    }
                }
            root.addView(
                box,
                FrameLayout.LayoutParams(r.width().roundToInt(), r.height().roundToInt()).apply {
                    leftMargin = r.left.roundToInt()
                    topMargin = r.top.roundToInt()
                },
            )
            box.scaleX = 0.85f
            box.scaleY = 0.85f
            box.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(2f))
        }
        val bar = onScreen(h.searchView).takeIf { looks.str("searchBar") != "off" }
        val dock = dockRect()
        onScreen(h.workspace)?.let { w ->
            listOfNotNull(dock?.top, bar?.takeIf { it.centerY() > w.centerY() }?.top).minOrNull()?.let {
                w.bottom = minOf(w.bottom, it - 4 * dp)
            }
            bar?.takeIf { it.centerY() < w.centerY() }?.let { w.top = maxOf(w.top, it.bottom + 4 * dp) }
            w.inset(6 * dp, 0f)
            zone(w, R.string.editor_icons, EDIT_ICONS)
        }
        dock?.let { zone(it, R.string.group_dock, EDIT_DOCK) }
        bar?.let { zone(it, R.string.editor_search, EDIT_SEARCH) }
        val buttons =
            LinearLayout(this).apply {
                gravity = Gravity.CENTER
                fun add(name: Int, filled: Boolean, tap: () -> Unit) =
                    addView(
                        pill(getString(name), filled, tap),
                        LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * dp).roundToInt() },
                    )
                if (bar == null) add(R.string.editor_search, false) { go(EDIT_SEARCH) }
                if (h.items.any { it.folder }) add(R.string.editor_folders, false) { go(EDIT_FOLDER) }
                add(R.string.editor_drawer, false) { go(EDIT_DRAWER) }
                add(R.string.done, true) { close() }
            }
        val column =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(
                    text(getString(R.string.editor_pick), 13f, Color.WHITE).apply {
                        gravity = Gravity.CENTER
                        setShadowLayer(6 * dp, 0f, dp, Color.BLACK)
                        setPadding(0, 0, 0, (8 * dp).roundToInt())
                    },
                )
                addView(buttons)
            }
        root.addView(column, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
    }
}
