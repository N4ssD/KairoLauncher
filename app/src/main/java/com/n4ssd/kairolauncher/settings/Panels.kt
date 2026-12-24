package com.n4ssd.kairolauncher.settings

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.drawable.Drawable
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.PARENT
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.home.NOW_TITLE
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.DEFAULT_DOCK_PAGE
import com.n4ssd.kairolauncher.model.DOCK_GROUP
import com.n4ssd.kairolauncher.model.DOCK_PAD_X_STEPS
import com.n4ssd.kairolauncher.model.DOCK_PAD_Y_STEPS
import com.n4ssd.kairolauncher.model.DRAWER
import com.n4ssd.kairolauncher.model.FOLDERS
import com.n4ssd.kairolauncher.model.NOW
import com.n4ssd.kairolauncher.model.PADDING_STEPS
import com.n4ssd.kairolauncher.model.Reload
import com.n4ssd.kairolauncher.model.SEARCH_BUTTONS
import com.n4ssd.kairolauncher.model.SEARCH_LOGOS
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.dockPaddingOf
import com.n4ssd.kairolauncher.model.paddingOf
import com.n4ssd.kairolauncher.model.searchIconsValue
import com.n4ssd.kairolauncher.settingsCategory
import com.n4ssd.kairolauncher.ui.GlassDock
import com.n4ssd.kairolauncher.ui.SearchBeam
import com.n4ssd.kairolauncher.ui.Toggle
import com.n4ssd.kairolauncher.ui.dropIn
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.spring
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.semBlur
import com.n4ssd.kairolauncher.ui.Waves
import com.n4ssd.kairolauncher.ui.WaveButton
import com.n4ssd.kairolauncher.ui.tick
import java.lang.ref.WeakReference
import kotlin.math.exp
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.TITLE_TAG
import com.n4ssd.kairolauncher.ui.wear
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.chosenCard
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.settings.card
import com.n4ssd.kairolauncher.settings.cardParams
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.GlassEmblem
import com.n4ssd.kairolauncher.ui.markTint
import com.n4ssd.kairolauncher.ui.markDot
import com.n4ssd.kairolauncher.ui.DropButton
import android.view.animation.PathInterpolator

const val PANEL_SEARCH = "search"
const val PANEL_DOCK = "dock"
const val PANEL_ICONS = "icons"
const val PANEL_DRAWER = "drawer"
const val PANEL_FOLDER = "folder"
const val PANEL_NOW = "now"
const val PANEL_MARK = "mark"

/** The settings row that opens the panel [target]: its sign, its name and what its tabs hold. */
fun SettingsActivity.panelRow(target: String): View {
    val (title, sign) = ENTRIES.getValue(target)
    val holds = TABS.getValue(target).joinToString(" · ") { getString(it.name) }
    return listItem(symbol(sign, m3.onPrimaryContainer), getString(title), holds, tonalIcon = true) {
        reopened = true
        PanelActivity.behind = WeakReference(this)
        startActivity(Intent(this, PanelActivity::class.java).putExtra("target", target))
    }
}

/** A tab: its name, its sign, and what it holds: settings' keys and the panel's own "@" rows. */
private class Tab(val name: Int, val sign: String, vararg val keys: String)

private val TITLES =
    mapOf(
        PANEL_SEARCH to R.string.panel_search,
        PANEL_DOCK to R.string.group_dock,
        PANEL_ICONS to R.string.panel_icons,
        PANEL_DRAWER to R.string.group_drawer,
        PANEL_FOLDER to R.string.panel_folders,
        PANEL_NOW to R.string.panel_now,
        PANEL_MARK to R.string.panel_mark,
    )

/** Each panel's row on its settings page: its name and its sign. */
private val ENTRIES =
    mapOf(
        PANEL_SEARCH to (R.string.sheet_home_search_bar to "search"),
        PANEL_ICONS to (R.string.panel_look_home to "apps"),
        PANEL_MARK to (R.string.panel_mark to "layers"),
    )

/** The settings pages that are a panel instead. */
private val PANEL_PAGES =
    mapOf(DOCK_GROUP to PANEL_DOCK, DRAWER to PANEL_DRAWER, FOLDERS to PANEL_FOLDER, NOW to PANEL_NOW)

/** The extra that opens the settings on one page only: Back closes it. */
internal const val ONE_PAGE = "onePage"

/** True when [page] was opened elsewhere: its panel, or, from a panel, a settings page of its own. */
internal fun SettingsActivity.leftForPanel(page: String, focus: String?): Boolean {
    val target = PANEL_PAGES[page]
    when {
        target != null -> {
            reopened = true
            // Nothing to show underneath, or the page below would only send back here.
            val alone = this.page == null || PARENT[this.page] == page
            PanelActivity.behind = if (alone) null else WeakReference(this)
            startActivity(Intent(this, PanelActivity::class.java).putExtra("target", target).putExtra("focus", focus))
            if (alone) finish()
        }
        this is PanelActivity -> {
            reopened = true
            startActivity(Intent(this, SettingsActivity::class.java).putExtra("page", page).putExtra(ONE_PAGE, page))
        }
        else -> return false
    }
    return true
}

/** The eye lights violet, the way back red. */
private val EYE_WAVES = Waves(VIOLET.accent, VIOLET.shine, intArrayOf(VIOLET.accent, VIOLET.shine, VIOLET.accent))
private val BACK_WAVES = Waves(RED.accent, RED.shine, intArrayOf(RED.accent, RED.shine, RED.accent))

/** The switch beside a panel's title: the whole part on or off. */
private val MASTERS = mapOf(PANEL_DOCK to "dock", PANEL_NOW to "nowPage")

/** Rows drawn as the settings pages draw them, with their own explanations and greyed states. */
private val AS_ON_PAGES =
    setOf(
        "swipeIndicator", "dockOverlay", "dockInfinite", "dockAfterLaunch",
        "drawerSort", "frequent", "fillFromBottom", "fastScroll", "drawerInfinite", "closeAfterLaunch", "rememberPosition",
        "folderSwipe", "folderClose", "folderCloseSpeed", "folderCloseEnd", "folderKeepIcon",
        "bubbleStyle", "bubbleColors", "bubbleColor", "bubbleGlow", "bubbleMosaic", "bubbleMosaicBg",
        "nowBrief", "nowBriefSentence", "nowBriefEvents", "nowBriefAlarm", "nowBriefNotifs", "nowBriefBattery",
    )

private val TABS =
    mapOf(
        PANEL_SEARCH to
            listOf(
                Tab(R.string.panel_place, "screen_bottom", "@place", "searchBeam"),
                Tab(R.string.panel_shape, "shape_pill", "searchStyle"),
                Tab(R.string.panel_logo, "search", "@searchIcons"),
                Tab(R.string.panel_color, "palette", "searchColor"),
            ),
        PANEL_MARK to
            listOf(
                Tab(R.string.panel_place, "screen_top", "markX", "markY"),
                Tab(R.string.panel_size, "resize", "markSize"),
                Tab(R.string.panel_color, "palette", "markColor"),
            ),
        PANEL_DOCK to
            listOf(
                Tab(R.string.panel_back, "shape_card", "dockBg", "dockColor", "dockAlpha", "dockShadow"),
                Tab(R.string.panel_icons, "apps", "dockCols", "dockIconSize", "dockLabels", "@dockPadding"),
                Tab(R.string.panel_pages, "carousel", "dockPages", "@dockPage", "dockPos", "dockBehindNav"),
                Tab(R.string.panel_gestures, "gesture", "swipeIndicator", "dockOverlay", "dockInfinite", "dockAfterLaunch"),
            ),
        PANEL_ICONS to
            listOf(
                Tab(R.string.panel_grid, "apps", "cols", "rows", "subgrid", "@pageMargin"),
                Tab(R.string.panel_size, "resize", "iconSize"),
                Tab(R.string.panel_names, "letters", "labels", "labelSize", "labelColor", "labelFont", "labelLines", "labelShadow"),
            ),
        PANEL_DRAWER to
            listOf(
                Tab(R.string.panel_style, "palette", "drawerStyle", "drawerTheme", "drawerAlpha", "drawerFrost"),
                Tab(R.string.panel_grid, "apps", "drawerCols", "drawerRows", "drawerGridLand", "drawerIconSize"),
                Tab(R.string.panel_names, "letters", "drawerLabels", "drawerLabelSize"),
                Tab(R.string.panel_find, "search", "drawerSearch", "pullToSearch", "showKeyboard", "drawerBarStyle"),
                Tab(R.string.panel_opening, "play", "drawerAnim"),
                Tab(
                    R.string.panel_sort,
                    "sort",
                    "drawerSort",
                    "frequent",
                    "fillFromBottom",
                    "fastScroll",
                    "drawerInfinite",
                    "closeAfterLaunch",
                    "rememberPosition",
                ),
                Tab(R.string.panel_groups, "folders", "@tabs", "@folders", "@hidden"),
            ),
        PANEL_NOW to
            listOf(
                Tab(R.string.panel_style, "palette", "nowStyle", "nowAlpha", "@colors"),
                Tab(R.string.panel_title, "letters", "nowTime", "@nowTitle"),
                Tab(
                    R.string.panel_summary,
                    "rows_list",
                    "nowBrief",
                    "nowBriefSentence",
                    "nowBriefEvents",
                    "nowBriefAlarm",
                    "nowBriefNotifs",
                    "nowBriefBattery",
                ),
                Tab(R.string.panel_cards, "shape_card", "@nowCards"),
            ),
        PANEL_FOLDER to
            listOf(
                Tab(R.string.panel_preview, "show", "folderPreview", "folderClip", "folderFirstBig", "folderIconColor"),
                Tab(R.string.panel_back, "shape_disc", "folderBg"),
                Tab(R.string.panel_window, "window", "folderWindow", "folderGlass", "folderScroll", "folderColor", "folderAlpha", "folderRadius"),
                Tab(R.string.panel_grid, "apps", "folderCols", "folderRows"),
                Tab(
                    R.string.panel_names,
                    "letters",
                    "folderIconSize",
                    "folderNames",
                    "folderLabelSize",
                    "folderLabelFont",
                    "folderLabelColor",
                ),
                Tab(
                    R.string.panel_gestures,
                    "gesture",
                    "folderSwipe",
                    "folderClose",
                    "folderCloseSpeed",
                    "folderCloseEnd",
                    "folderKeepIcon",
                ),
                Tab(
                    R.string.panel_bubbles,
                    "dotcircle",
                    "bubbleStyle",
                    "bubbleColors",
                    "bubbleColor",
                    "bubbleGlow",
                    "bubbleMosaic",
                    "bubbleMosaicBg",
                ),
            ),
    )

/** The choices drawn as tiles, and the sign each value wears. */
private val SIGNS =
    mapOf(
        "searchBar" to
            mapOf("top" to "screen_top", "bottom" to "screen_bottom", "dockAbove" to "screen_above", "dockBelow" to "screen_below"),
        "searchStyle" to mapOf("rect" to "shape_rect", "rounded" to "shape_rounded", "pill" to "shape_pill"),
        "searchLogo" to mapOf("search" to "search", "kairo" to "kairo", "none" to "none"),
        "dockBg" to
            mapOf(
                "housing" to "shape_pill",
                "glass" to "glass",
                "none" to "none",
                "rect" to "shape_rect",
                "rounded" to "shape_rounded",
                "card" to "shape_card",
            ),
        "dockPos" to mapOf("auto" to "refresh", "bottom" to "screen_below", "right" to "screen_right"),
        "subgrid" to mapOf("off" to "shape_square", "on" to "half", "fine" to "apps_fine"),
        "drawerStyle" to mapOf("housing" to "shape_pill", "glass" to "glass", "grid" to "apps", "list" to "rows_list", "pages" to "carousel"),
        "folderPreview" to
            mapOf("grid" to "apps", "grid3" to "apps_fine", "stack" to "layers", "line" to "more", "fan" to "fan", "radial" to "radial"),
        "folderBg" to
            mapOf(
                "none" to "none",
                "circle" to "dotcircle",
                "disc" to "shape_disc",
                "platform" to "platform",
                "square" to "shape_square",
                "squircle" to "shape_rounded",
                "icon" to "apps",
                "border" to "border",
            ),
        "folderWindow" to mapOf("popup" to "window", "bottom" to "screen_below", "fullscreen" to "full"),
        "folderScroll" to mapOf("vertical" to "vertical", "horizontal" to "horizontal"),
        "drawerSearch" to mapOf("style" to "refresh", "off" to "none", "top" to "screen_top", "bottom" to "screen_bottom"),
        "drawerAnim" to mapOf("slide" to "up", "zoom" to "resize", "fade" to "half"),
        "nowStyle" to mapOf("plain" to "rows_list", "cards" to "shape_card"),
    )

/** Rows named shorter than their setting. */
private val WORDS =
    mapOf(
        "dockCols" to R.string.panel_count,
        "dockPages" to R.string.panel_pages,
        "dockAlpha" to R.string.panel_opacity,
        "drawerAlpha" to R.string.panel_opacity,
        "nowAlpha" to R.string.panel_opacity,
        "folderAlpha" to R.string.panel_opacity,
        "labelLines" to R.string.panel_lines,
        "folderRadius" to R.string.panel_corners,
        "dockShadow" to R.string.panel_shadow,
        "labelShadow" to R.string.panel_shadow,
        "labels" to R.string.panel_names,
        "drawerLabels" to R.string.panel_names,
        "dockLabels" to R.string.panel_names,
        "drawerFrost" to R.string.panel_frost,
        "searchBeam" to R.string.panel_light,
    )

/**
 * One part's settings in a panel at the bottom: a picture of the part, its tabs, the controls, and ✕ ✓ under them, with
 * a light going round. Changes are kept as they are made; ✕ and Back put them back.
 */
class PanelActivity : SettingsActivity() {
    companion object {
        /** The settings page the window was opened over, if any: it fades away for the real screen. */
        internal var behind: WeakReference<SettingsActivity>? = null
    }

    private var target = PANEL_SEARCH
    private var tab = 0
    private val before = HashMap<Choice, String>()
    private var dockPageBefore = 0
    private var nowTitleBefore: String? = null
    private var lastBarPlace = "bottom"
    private var preview: View? = null
    private var controls: ScrollView? = null

    /** How far the window has given way to the real screen: 0 the settings, 1 nothing but home. */
    private var real = 0f
    private var screen: RealScreen? = null
    private var gliding: ValueAnimator? = null
    private var scrim: View? = null
    /** Over the real screen while it shows: takes every touch, and holds the way back. */
    private var shield: FrameLayout? = null
    private var eye: WaveButton? = null

    override fun buildOwn(state: Bundle?): Boolean {
        // Folded or turned: the other screen has its own settings, so the panel closes on what was chosen.
        if (state != null) {
            finish()
            return true
        }
        target = intent.getStringExtra("target") ?: PANEL_SEARCH
        for (t in TABS.getValue(target)) for (k in t.keys) {
            val key =
                when (k) {
                    "@place" -> "searchBar"
                    "@searchIcons" -> "searchIcons"
                    "@pageMargin" -> "pageMargin"
                    "@dockPadding" -> "dockPadding"
                    else -> k
                }
            choiceOf(key)?.let { before[it] = looks[it] }
        }
        MASTERS[target]?.let { choiceOf(it) }?.let { before[it] = looks[it] }
        if (target == PANEL_NOW) for (k in NOW_CARD_KEYS) choiceOf(k)?.let { before[it] = looks[it] }
        // A setting found by the search opens on its tab.
        intent.getStringExtra("focus")?.let { key ->
            tab =
                TABS.getValue(target)
                    .indexOfFirst { t ->
                        t.keys.any { it.removePrefix("@") == key || (it == "@nowCards" && key in NOW_CARD_KEYS) }
                    }
                    .coerceAtLeast(0)
        }
        // The panel rises by itself (see draw); the window doesn't animate as well.
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        dockPageBefore = store.data.getInt(DEFAULT_DOCK_PAGE, 0)
        nowTitleBefore = store.data.getString(NOW_TITLE, null)
        looks.str("searchBar").takeIf { it != "off" }?.let { lastBarPlace = it }
        root = FrameLayout(this).apply { clipChildren = false }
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
            // As if the bars were there: hiding the status bar over the real screen must not move anything.
            val (top, bottom) =
                if (android.os.Build.VERSION.SDK_INT >= 30)
                    ins.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars()).let { it.top to it.bottom }
                else
                    @Suppress("DEPRECATION")
                    (ins.stableInsetTop to ins.stableInsetBottom)
            if (top != insetTop || bottom != insetBottom) {
                insetTop = top
                insetBottom = bottom
                root.post { draw() }
            }
            ins
        }
        root.post { draw() }
        return true
    }

    /** A setting was saved: the picture follows, and the controls that don't move by themselves are drawn again. */
    override fun applied(c: Choice?) {
        if (c?.key == "drawerTheme") recolor()
        preview?.invalidate()
        // Steppers and switches carry their own motion, and drawing them again would start it over.
        if (c == null || !(stepped(c) || (toggle(c) && c.key != "searchBar") || c.key in listOf("pageMargin", "dockPadding")))
            root.post { draw() }
    }

    override fun changed(reload: Reload) {
        MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.stale = true
        recolor()
        draw()
    }

    override fun refresh(): Unit? {
        draw()
        return Unit
    }

    private fun cancel() {
        for ((c, v) in before) if (looks[c] != v) looks[c] = v
        if (store.data.getInt(DEFAULT_DOCK_PAGE, 0) != dockPageBefore)
            store.data.edit().putInt(DEFAULT_DOCK_PAGE, dockPageBefore).apply()
        if (store.data.getString(NOW_TITLE, null) != nowTitleBefore)
            store.data.edit().putString(NOW_TITLE, nowTitleBefore).apply()
        MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.stale = true
        finish()
    }

    /** Back from the real screen returns to the settings; from the settings it cancels. */
    override fun handleBack() = if (shield != null) glide(0f) else cancel()

    override fun onStop() {
        super.onStop()
        leaveReal()
    }

    override fun backPreview(progress: Float) {}

    override fun backPreviewEnd(animated: Boolean) {}

    private fun px(v: Int) = (v * dp).roundToInt()

    private fun draw() {
        if (root.height == 0) return
        val scrolled = maxOf(controls?.scrollY ?: 0, keep)
        root.removeAllViews()
        val dim =
            View(this).apply {
                setBackgroundColor(0x66000000)
                contentDescription = getString(R.string.cancel)
                setOnClickListener { cancel() }
            }
        scrim = dim
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
        val panel = panel()
        root.addView(
            panel,
            FrameLayout.LayoutParams(minOf(root.width, px(520)), -2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                // Never under the status bar.
                topMargin = insetTop
            },
        )
        controls?.let { s -> s.post { s.scrollTo(0, scrolled) } }
        sheet = panel
        // How far down the panel still is is kept apart from the view: the insets draw it again while it rises.
        panel.translationY = below * root.height
        shield?.let {
            root.addView(it)
            panel.post { setReal(real) }
        }
        if (rising == null)
            rising =
                ValueAnimator.ofFloat(1f, 0f).apply {
                    duration = 450
                    interpolator = OvershootInterpolator(1.1f)
                    addUpdateListener {
                        below = it.animatedValue as Float
                        sheet?.let { s -> s.translationY = below * (if (s.height > 0) s.height else root.height) }
                    }
                    start()
                }
    }

    private var sheet: View? = null

    /** How much of the picture was folded away when the tab changed: the next one opens folded as much. */
    private var keep = 0
    private var rising: ValueAnimator? = null
    private var sizing: ValueAnimator? = null
    private var below = 1f

    private fun panel(): LinearLayout {
        val tabs = TABS.getValue(target)
        val shown = PanelPreview(this@PanelActivity, target) { tab }
        val reduceButton =
            if (shown.allRows <= 2) null
            else DropButton(this, m3.onSurface, shown.reduced) {}.apply { contentDescription = getString(R.string.preview_reduce) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Under the buttons: down to the screen's edge.
            val edge = px(10) + insetBottom
            setPadding(px(14), px(8), px(14), 0)
            background =
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(m3.surfaceContainer)
                    val r = 28 * dp
                    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                }
            foreground = SearchBeam(this, 28 * dp, 2 * dp)
            isClickable = true
            val sheet = this
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        View(context).apply { background = rounded(m3.outline, 2 * dp) },
                        LinearLayout.LayoutParams(px(40), px(4)).apply { gravity = Gravity.CENTER_HORIZONTAL },
                    )
                    addView(
                        LinearLayout(context).apply {
                            gravity = Gravity.CENTER_VERTICAL
                            addView(
                                text(getString(TITLES.getValue(target)), 19f, m3.onSurface, medium = true).apply {
                                    setPadding(px(4), px(10), 0, px(10))
                                },
                                LinearLayout.LayoutParams(0, -2, 1f),
                            )
                            reduceButton?.let { addView(it, LinearLayout.LayoutParams(px(44), px(44))) }
                            // The mark is on the settings, not on home: nothing to step aside for.
                            if (target != PANEL_MARK) addView(eyeButton(), LinearLayout.LayoutParams(px(44), px(44)))
                            MASTERS[target]?.let { choiceOf(it) }?.let { addView(master(it)) }
                            clipChildren = false
                        },
                    )
                    clipChildren = false
                    pulls(this, sheet)
                },
            )
            preview = shown
            pulls(shown, sheet)
            val segments =
                liquidSegments(
                    tabs.map { getString(it.name) },
                    tab,
                    true,
                    tabs.map { it.sign },
                ) {
                    val old = controls
                    val gone = old?.getChildAt(0)
                    val scrolled = old?.scrollY ?: 0
                    tab = it
                    controls = null
                    keep = minOf(scrolled, fold)
                    draw()
                    val kept = keep
                    keep = 0
                    val new = controls
                    val rows = new?.getChildAt(0) as? ViewGroup
                    if (gone != null && new != null && rows != null) dropIn(gone, scrolled - kept, new, rows)
                }
            fun rowsOf(t: Tab) =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    for (k in t.keys) rows(this, k)
                }
            val rows = rowsOf(tabs[tab])
            // Every tab gets the height of the tallest one, so changing tab leaves the panel where it is.
            val inside = minOf(root.width, px(520)) - px(28)
            val wide = View.MeasureSpec.makeMeasureSpec(inside, View.MeasureSpec.EXACTLY)
            val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            fun tall(v: View) = v.apply { measure(wide, free) }.measuredHeight
            val tallest = tabs.maxOf { tall(if (it === tabs[tab]) rows else rowsOf(it)) }
            // The buttons' height at the foot: the last control scrolls up above them.
            val foot = px(54)
            // What the screen leaves to the picture and the controls together.
            val room = root.height - insetTop - getChildAt(0).let(::tall) - tall(segments) - px(8 + 10 + 6) - foot - edge
            // The controls have theirs first, down to a picture that can still be read; the picture takes the rest. A
            // picture of rows takes what its rows need, leaving the controls enough to be scrolled through.
            fun pictureFor(all: Boolean) =
                if (shown.allRows == 0) (room - tallest).coerceIn(minOf(px(150), room / 2), px(280))
                else {
                    val rows = if (all) shown.allRows else minOf(2, shown.allRows)
                    shown.natural(inside, rows).coerceIn(minOf(px(110), room / 2), maxOf(px(110), room - px(190)))
                }
            var picture = pictureFor(!shown.reduced)
            val segmentsHeight = tall(segments)
            fun viewFor(height: Int) = minOf(tallest, px(520), maxOf(0, room - height)) + foot + edge
            // Scrolling folds the picture down to this, and the controls get what it leaves.
            fold = (picture - px(96)).coerceAtLeast(0)
            var head = picture + px(10) + segmentsHeight + px(6)
            val view = viewFor(picture)
            val was = minOf(maxOf(controls?.scrollY ?: 0, keep), fold)
            val top =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(m3.surfaceContainer)
                    isClickable = true
                    setPadding(0, 0, 0, px(6))
                    addView(shown, LinearLayout.LayoutParams(-1, picture - was))
                    addView(segments, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
                }
            var dock: View? = null
            // The controls scroll under the picture and the tabs, one for one with the finger, and behind the buttons.
            val scroll =
                object : ScrollView(context) {
                    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
                        super.onScrollChanged(l, t, oldl, oldt)
                        val height = picture - t.coerceIn(0, fold)
                        if (shown.layoutParams.height != height) {
                            shown.layoutParams = shown.layoutParams.apply { this.height = height }
                        }
                        dock?.invalidate()
                    }
                }
            scroll.isVerticalScrollBarEnabled = false
            rows.setPadding(0, head, 0, foot + edge)
            // A short tab opened on a folded picture keeps it folded.
            rows.minimumHeight = head + view + was
            scroll.addView(rows)
            controls = scroll
            val stage = FrameLayout(context)
            stage.addView(scroll, FrameLayout.LayoutParams(-1, -1))
            stage.addView(top, FrameLayout.LayoutParams(-1, -2))
            // The droplets of the buttons fly past the window's sides.
            clipChildren = false
            clipToPadding = false
            val footed = footer(stage, edge)
            dock = footed
            addView(footed, LinearLayout.LayoutParams(-1, head + view))

            /** The picture, and everything placed by its height, at [height]. */
            fun resize(height: Int) {
                picture = height
                fold = (height - px(96)).coerceAtLeast(0)
                head = height + px(10) + segmentsHeight + px(6)
                val view = viewFor(height)
                shown.layoutParams = shown.layoutParams.apply { this.height = height - scroll.scrollY.coerceIn(0, fold) }
                rows.setPadding(0, head, 0, foot + edge)
                rows.minimumHeight = head + view
                footed.layoutParams = footed.layoutParams.apply { this.height = head + view }
            }
            reduceButton?.let { button ->
                button.onToggle = {
                    shown.reduced = !shown.reduced
                    val to = pictureFor(!shown.reduced)
                    sizing?.cancel()
                    scroll.scrollTo(0, 0)
                    shown.sliding = true
                    sizing =
                        ValueAnimator.ofInt(picture, to).apply {
                            duration = if (ValueAnimator.areAnimatorsEnabled()) 420 else 0
                            interpolator = PathInterpolator(0.3f, 0f, 0.1f, 1f)
                            addUpdateListener {
                                resize(it.animatedValue as Int)
                                if (it.animatedValue == to) shown.sliding = false
                                shown.invalidate()
                            }
                            start()
                        }
                }
            }
        }
    }

    /** How far the picture can fold. */
    private var fold = 0

    private fun master(c: Choice): View {
        val toggle = Toggle(this, looks[c] == "on")
        toggle.contentDescription = getString(c.title)
        toggle.setOnClickListener {
            toggle.checked = !toggle.checked
            toggle.tick()
            applyChoice(c, if (toggle.checked) "on" else "off")
            // Once the switch has moved, what hangs on it is drawn again.
            root.postDelayed({ draw() }, 220)
        }
        return toggle
    }

    /**
     * A drag on [handle] moves [sheet]: down closes it with what was chosen kept, as ✓ does; up only gives a little,
     * like a rubber band.
     */
    private fun pulls(handle: View, sheet: View) {
        var from = 0f
        handle.setOnTouchListener { v, e ->
            val moved = e.rawY - from
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    from = e.rawY
                    sheet.animate().cancel()
                }
                MotionEvent.ACTION_MOVE ->
                    sheet.translationY = if (moved > 0) moved else -px(24) * (1 - exp(moved / px(120)))
                MotionEvent.ACTION_UP ->
                    if (moved > 90 * dp)
                        sheet.animate().translationY(sheet.height.toFloat()).setDuration(180).withEndAction { finish() }
                    else sheet.animate().translationY(0f).setDuration(260).setInterpolator(OvershootInterpolator(2f))
                MotionEvent.ACTION_CANCEL -> sheet.animate().translationY(0f).setDuration(180)
            }
            true
        }
    }

    /** The eye beside the title: the window goes out of the way of the real screen. */
    private fun eyeButton(): View {
        val button =
            WaveButton(this, symbol("show", m3.onSurface), m3.onSurface and 0xFFFFFF or (0x17 shl 24), EYE_WAVES, 15)
        button.contentDescription = getString(R.string.panel_see)
        button.act = ::enterReal
        eye = button
        return button
    }

    /**
     * The window slides away from the real screen. Only the arrow answers there: every other touch stops at the shield,
     * and the status bar is put away with its notifications.
     */
    private fun enterReal() {
        if (shield != null || isFinishing) return
        val home = MainActivity.running?.get()?.takeUnless { it.isDestroyed } ?: return
        val shown = RealScreen(home, target)
        screen = shown
        shown.show()
        val arrow = WaveButton(this, symbol("return", Color.WHITE), 0x99202028.toInt(), BACK_WAVES)
        arrow.contentDescription = getString(R.string.panel_see_back)
        arrow.act = { glide(0f) }
        val cover =
            FrameLayout(this).apply {
                isClickable = true
                clipChildren = false
                addView(
                    arrow,
                    FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP or Gravity.END).apply {
                        topMargin = insetTop + px(8)
                        marginEnd = px(14)
                    },
                )
            }
        shield = cover
        root.addView(cover, FrameLayout.LayoutParams(-1, -1))
        // Samsung frosts what's behind the arrow; elsewhere its dark face does.
        arrow.post { arrow.semBlur(40, 0x40FFFFFF, 24 * dp) }
        arrow.scaleX = 0f
        arrow.scaleY = 0f
        arrow.animate().scaleX(1f).scaleY(1f).setStartDelay(350).setDuration(300).setInterpolator(OvershootInterpolator())
        statusBar(false)
        // Only now may home show through the page below: asked any sooner, Samsung flashes it as the window opens.
        behind?.get()?.seeThrough(true)
        root.postDelayed(reveal, 120)
    }

    /** The window leaves once the page below has had the time to become see-through. */
    private val reveal = Runnable { glide(1f) }

    private fun statusBar(shown: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val bars = window.insetsController ?: return
            bars.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (shown) bars.show(android.view.WindowInsets.Type.statusBars())
            else bars.hide(android.view.WindowInsets.Type.statusBars())
        } else {
            @Suppress("DEPRECATION")
            run {
                val hide = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                val now = window.decorView.systemUiVisibility
                window.decorView.systemUiVisibility = if (shown) now and hide.inv() else now or hide
            }
        }
    }

    /** How far the window has gone: it slides down whole while the dimming and the page under it clear. */
    private fun setReal(v: Float) {
        real = v
        val veil = (1f - v * 6f).coerceAtLeast(0f)
        scrim?.alpha = veil
        behind?.get()?.fade(veil)
        sheet?.let { it.translationY = v * it.height }
    }

    /** Slides to [to] on motion-ui's SPRING_GENTLE; back at 0, home and the window are as before. */
    private fun glide(to: Float) {
        root.removeCallbacks(reveal)
        gliding?.cancel()
        val from = real
        gliding =
            ValueAnimator.ofFloat(0f, 0.7f).apply {
                duration = 700
                interpolator = null
                addUpdateListener {
                    val t = it.animatedValue as Float
                    setReal(if (t >= 0.7f) to else (from + (to - from) * spring(t, 180f, 24f, 1f)).coerceIn(0f, 1f))
                    if (t >= 0.7f && to == 0f) leaveReal()
                }
                start()
            }
    }

    /** The real screen is done with: home, the page below and the window get back what was theirs. */
    private fun leaveReal() {
        val cover = shield ?: return
        shield = null
        root.removeCallbacks(reveal)
        gliding?.cancel()
        screen?.rest()
        screen = null
        root.removeView(cover)
        statusBar(true)
        setReal(0f)
        behind?.get()?.seeThrough(false)
        eye?.calm()
    }

    /** ✕ and ✓, floating over [under]. */
    private fun footer(under: View, edge: Int): View {
        val dock = GlassDock(this, m3.surfaceContainer, m3.surfaceHighest, m3.onSurface)
        dock.under(under)
        dock.lift = edge
        dock.key(symbol("close", m3.onSurface), RED.accent, getString(R.string.cancel), false) {
            if (!isFinishing) {
                dock.tick()
                cancel()
            }
        }
        dock.key(symbol("check", m3.onSurface), JADE.accent, getString(R.string.ok), true) {
            if (!isFinishing) {
                dock.tick()
                finish()
            }
        }
        return dock
    }

    private fun toggle(c: Choice) = c.values.toSet() == setOf("on", "off")

    private fun stepped(c: Choice) =
        c.values.count { it.toIntOrNull() != null } >= 3 &&
            c.values.all { it.toIntOrNull() != null || it in listOf("home", "auto", "off") }

    /** What a stepper's drop shows: short, the drop is small. */
    private fun short(c: Choice, i: Int): String =
        when (val v = c.values[i]) {
            "home" -> getString(R.string.panel_same)
            "auto" -> getString(R.string.panel_auto)
            "off" -> getString(R.string.off)
            else -> c.shown.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: v
        }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    /** A setting's name over what picks it, wearing the sign of [key]. */
    private fun caption(text: CharSequence, key: String) =
        text(text, 15f, m3.onSurface).apply {
            tag = TITLE_TAG
            setPadding(px(10), px(8), px(10), px(8))
            wear(this, key)
        }

    /** A setting in its own card. */
    private fun slot(list: LinearLayout, row: View) = list.addView(card(row), cardParams())

    /** A setting made of several views, in one card. */
    private fun block(list: LinearLayout, build: LinearLayout.() -> Unit) =
        slot(
            list,
            column().apply {
                setPadding(px(6), px(6), px(6), px(8))
                build()
            },
        )

    /** Each row [build] adds, in a card of its own. */
    private fun each(list: LinearLayout, build: (LinearLayout) -> Unit) {
        val loose = column()
        build(loose)
        val rows = (0 until loose.childCount).map(loose::getChildAt)
        loose.removeAllViews()
        rows.forEach { slot(list, it) }
    }

    private fun rows(list: LinearLayout, key: String) {
        when (key) {
            "@place" -> return place(list)
            "@searchIcons" -> return searchIcons(list)
            "@pageMargin" -> return pageMargin(list)
            "@dockPadding" -> return dockPadding(list)
            "@dockPage" -> return dockPage(list)
            "@nowCards" -> return nowCardRows(list)
            "@tabs", "@folders", "@hidden" -> return each(list) { settingsCategory(DRAWER, it, keys = listOf(key)) }
            "@colors" -> return each(list) { settingsCategory(NOW, it, keys = listOf(key)) }
            "@nowTitle" -> return slot(list, nowTitleRow().apply { wear(this, "nowTitle") })
        }
        val c = choiceOf(key) ?: return
        if (key in AS_ON_PAGES) return each(list) { settingsCategory(c.group, it, keys = listOf(key)) }
        val value = looks[c]
        val word = WORDS[key]?.let(::getString) ?: getString(c.title)
        when {
            SIGNS[key] != null ->
                block(list) {
                    addView(caption(getString(c.title), key))
                    tiles(this, key, c.values, c.values.indices.map { choiceName(c, it) }, value) { applyChoice(c, it) }
                }
            toggle(c) -> {
                // Said, and greyed, when what it acts on is switched off.
                val unused =
                    when {
                        key == "showKeyboard" && looks.str("drawerSearch") == "off" -> R.string.drawer_search_off_unused
                        key == "dockBehindNav" && !looks.dockOn -> R.string.dock_off_unused
                        else -> 0
                    }
                val note = if (unused != 0) unused else if (key !in WORDS) c.info else 0
                slot(
                    list,
                    sheetToggle(
                            word,
                            if (note != 0) getString(note) else null,
                            checked = value == "on",
                            enabled = unused == 0,
                        ) {
                            applyChoice(c, if (it) "on" else "off")
                        }
                        .apply { wear(this, key) },
                )
            }
            c.values.any { it.startsWith("#") } -> block(list) { colors(this, c, value) }
            stepped(c) ->
                slot(
                    list,
                    number(key, word, getString(c.title), c.values.indexOf(value), c.values.lastIndex, { short(c, it) }) {
                        applyChoice(c, c.values[it])
                    },
                )
            c.values.size <= 4 && c.values.indices.all { choiceName(c, it).length <= 12 } ->
                block(list) {
                    addView(caption(getString(c.title), key))
                    addView(
                        liquidSegments(c.values.indices.map { choiceName(c, it) }, c.values.indexOf(value), true) {
                            applyChoice(c, c.values[it])
                        },
                    )
                }
            else -> each(list) { settingsCategory(c.group, it, keys = listOf(key)) }
        }
    }

    /** A stepper's row: the sign of [key] and a short word; [name] says in full what it changes. */
    private fun number(
        key: String,
        word: String,
        name: String,
        at: Int,
        last: Int,
        label: (Int) -> String,
        onStep: (Int) -> Unit,
    ): View =
        listItem(
            null,
            word,
            trailing =
                liquidStepper(
                    name,
                    at.coerceAtLeast(0),
                    0,
                    last,
                    true,
                    label,
                    getString(R.string.stepper_decrease, name),
                    getString(R.string.stepper_increase, name),
                    onStep,
                ),
            onClick = null,
        )
            .apply { wear(this, key) }

    private fun tiles(
        list: LinearLayout,
        key: String,
        values: List<String>,
        names: List<String>,
        value: String,
        onPick: (String) -> Unit,
    ) {
        val signs = SIGNS.getValue(key)
        val columns = if (values.size > 4) (if (values.size > 6) 4 else 3) else values.size
        values.indices.chunked(columns).forEach { line ->
            val row = LinearLayout(this)
            for (i in line) {
                val v = values[i]
                val chosen = v == value
                val ink = if (chosen) m3.onSurface else m3.onSurfaceVariant
                row.addView(
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(px(2), px(10), px(2), px(8))
                        addView(
                            ImageView(context).apply {
                                setImageDrawable(if (key == "searchLogo" && v == "kairo") GlassEmblem(resources, markTint()) else symbol(signs[v] ?: "more", ink, 28f))
                            },
                            LinearLayout.LayoutParams(px(28), px(28)),
                        )
                        addView(
                            text(names[i], 11f, ink).apply {
                                gravity = Gravity.CENTER
                                maxLines = 2
                            },
                        )
                        background = pressable(if (chosen) chosenCard(16 * dp) else frost(16 * dp), 16 * dp)
                        isClickable = true
                        contentDescription = names[i]
                        isSelected = chosen
                        setOnClickListener {
                            if (!chosen) {
                                tick()
                                onPick(v)
                            }
                        }
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(px(3), px(3), px(3), px(3)) },
                )
            }
            repeat(columns - line.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            list.addView(row)
        }
    }

    /** A colour as dots to touch; the last one opens the full picker. */
    private fun colors(list: LinearLayout, c: Choice, value: String) {
        list.addView(caption(getString(c.title), c.key))
        val dots = LinearLayout(this).apply { setPadding(px(8), px(4), px(8), px(6)) }
        fun dot(color: Int, name: String, chosen: Boolean, badge: Drawable?, tap: () -> Unit) {
            val view =
                object : View(this) {
                    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

                    override fun onDraw(canvas: Canvas) {
                        val r = width / 2f
                        paint.style = Paint.Style.FILL
                        paint.color = color
                        canvas.drawCircle(r, r, r - 4 * dp, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = (if (chosen) 3 else 1) * dp
                        paint.color = if (chosen) VIOLET.shine else m3.outline
                        canvas.drawCircle(r, r, r - (if (chosen) 1.5f else 4f) * dp, paint)
                        badge?.let {
                            val half = (9 * dp).toInt()
                            it.setBounds(r.toInt() - half, r.toInt() - half, r.toInt() + half, r.toInt() + half)
                            it.draw(canvas)
                        }
                    }
                }
            view.contentDescription = name
            view.isSelected = chosen
            view.setOnClickListener {
                view.tick()
                tap()
            }
            dots.addView(view, LinearLayout.LayoutParams(px(42), px(42)).apply { marginEnd = px(6) })
        }
        // The theme's own, then a few that are asked for most.
        // The mark offers all of its own colours.
        val own = c.key == "markColor"
        val offered =
            if (own) c.values
            else (c.values.filter { !it.startsWith("#") } + listOf("#000000", "#FFFFFF", "#1E88E5", "#8E24AA")).filter { it in c.values }.take(5)
        for (v in offered) {
            val color =
                when {
                    own -> markDot(v)
                    v.startsWith("#") -> Color.parseColor(v)
                    else -> m3.surfaceHighest
                }
            // The theme's dot wears the palette: in the default theme it is as blue as the blue one.
            val badge = if (v == "theme" && own) symbol("palette", 0xFFFFFFFF.toInt(), 18f) else null
            dot(color, choiceName(c, c.values.indexOf(v)), v == value, badge) { applyChoice(c, v) }
        }
        list.addView(dots)
        list.addView(colorLinkRow(c, value, title = getString(R.string.panel_more_colors)) { applyChoice(c, it) })
    }

    private fun place(list: LinearLayout) {
        val c = choiceOf("searchBar") ?: return
        val value = looks[c]
        slot(
            list,
            sheetToggle(getString(R.string.panel_show_bar), checked = value != "off") { on ->
                    if (!on) lastBarPlace = looks[c].takeIf { it != "off" } ?: lastBarPlace
                    applyChoice(c, if (on) lastBarPlace else "off")
                }
                .apply { wear(this, "searchBar") },
        )
        val places = c.values.filter { it != "off" }
        block(list) {
            tiles(this, "searchBar", places, places.map { choiceName(c, c.values.indexOf(it)) }, value) {
                lastBarPlace = it
                applyChoice(c, it)
            }
        }
    }

    /** The bar's logo as tiles, and the buttons at its end (two at most, in the order they were switched on). */
    private fun searchIcons(list: LinearLayout) {
        val c = choiceOf("searchIcons") ?: return
        val (logo, buttons) = looks[c].split(":").let { it[0] to it.getOrElse(1) { "" }.split(",").filter(String::isNotEmpty) }
        val logos = listOf(R.string.panel_logo_search, R.string.panel_logo_kairo, R.string.panel_logo_none)
        block(list) {
            addView(caption(getString(R.string.panel_logo), "searchIcons"))
            tiles(this, "searchLogo", SEARCH_LOGOS, logos.map(::getString), logo) {
                applyChoice(c, searchIconsValue(it, buttons))
            }
        }
        list.addView(text(getString(R.string.panel_buttons), 13f, m3.onSurfaceVariant).apply { setPadding(px(12), px(4), px(12), px(6)) })
        val names =
            listOf(
                "mic" to R.string.panel_button_voice,
                "sparkle" to R.string.panel_button_assistant,
                "apps" to R.string.panel_button_drawer,
            )
        SEARCH_BUTTONS.forEachIndexed { i, b ->
            val on = b in buttons
            slot(
                list,
                sheetToggle(
                    getString(names[i].second),
                    checked = on,
                    enabled = on || buttons.size < 2,
                    icon = symbol(names[i].first, m3.onSurface),
                ) { checked ->
                    applyChoice(c, searchIconsValue(logo, if (checked) buttons + b else buttons - b))
                },
            )
        }
    }

    private fun steps(list: LinearLayout, key: String, word: Int, values: List<Int>, value: Int, onStep: (Int) -> Unit) {
        slot(
            list,
            number(key, getString(word), getString(word), values.indexOf(value), values.lastIndex, { "${values[it]} dp" }) {
                onStep(values[it])
            },
        )
    }

    private fun pageMargin(list: LinearLayout) {
        val c = choiceOf("pageMargin") ?: return
        fun save(change: (Triple<Int, Int, Int>) -> Triple<Int, Int, Int>) {
            val (w, t, b) = change(paddingOf(looks[c]))
            applyChoice(c, "${w}x${t}x$b")
        }
        val (w, t, b) = paddingOf(looks[c])
        steps(list, "pageMargin", R.string.panel_pad_sides, PADDING_STEPS, w) { v -> save { it.copy(first = v) } }
        steps(list, "pageMargin", R.string.panel_pad_top, PADDING_STEPS, t) { v -> save { it.copy(second = v) } }
        steps(list, "pageMargin", R.string.panel_pad_bottom, PADDING_STEPS, b) { v -> save { it.copy(third = v) } }
    }

    private fun dockPadding(list: LinearLayout) {
        val c = choiceOf("dockPadding") ?: return
        val (x, y) = dockPaddingOf(looks[c])
        steps(list, "pageMargin", R.string.panel_pad_sides, DOCK_PAD_X_STEPS, x) { v ->
            applyChoice(c, "${v}x${dockPaddingOf(looks[c]).second}")
        }
        steps(list, "dockPadding", R.string.panel_pad_updown, DOCK_PAD_Y_STEPS, y) { v ->
            applyChoice(c, "${dockPaddingOf(looks[c]).first}x$v")
        }
    }

    private fun dockPage(list: LinearLayout) {
        val pages = looks.dockPages
        if (pages < 2) return
        slot(
            list,
            stepperRow(
                    getString(R.string.set_defaultDockPage),
                    null,
                    store.data.getInt(DEFAULT_DOCK_PAGE, 0).coerceIn(0, pages - 1) + 1,
                    1,
                    pages,
                ) {
                    store.data.edit().putInt(DEFAULT_DOCK_PAGE, it - 1).apply()
                    MainActivity.running?.get()?.takeUnless { h -> h.isDestroyed }?.stale = true
                }
                .apply { wear(this, "defaultPage") },
        )
    }
}

/** A tab's sign, with its name when it is the chosen one; the sign takes the text's colour. */
internal fun tabLabel(sign: String, name: String?, size: Int): CharSequence {
    val out = SpannableStringBuilder(" ")
    out.setSpan(SignSpan(sign, size), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    if (name != null) out.append("  ").append(name)
    return out
}

private class SignSpan(private val sign: String, private val size: Int) : android.text.style.ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        // A sign that is the whole label must give the line its height itself, or the line has none.
        if (fm != null) paint.getFontMetricsInt(fm)
        return size
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val icon = com.n4ssd.kairolauncher.icons.Symbol(sign, paint.color, size)
        val middle = y + (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        icon.setBounds(x.toInt(), (middle - size / 2f).toInt(), x.toInt() + size, (middle + size / 2f).toInt())
        icon.draw(canvas)
    }
}
