package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.ui.popBadge
import com.n4ssd.kairolauncher.paintBadge
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.PARENT
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.screenBadge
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
import com.n4ssd.kairolauncher.model.SEARCH_GROUP
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.LOOK
import com.n4ssd.kairolauncher.model.HOME
import com.n4ssd.kairolauncher.model.BADGES
import com.n4ssd.kairolauncher.model.BAR_WAS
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
import com.n4ssd.kairolauncher.ui.glidingCard
import com.n4ssd.kairolauncher.ui.beforeDraw
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.settings.card
import com.n4ssd.kairolauncher.settings.cardParams
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.markEmblem
import com.n4ssd.kairolauncher.ui.MarkColor
import com.n4ssd.kairolauncher.ui.DropButton
import com.n4ssd.kairolauncher.ui.EdgeSoft
import kotlin.math.abs
import android.view.animation.PathInterpolator

/**
 * The settings row that opens the panel [target]: its sign, its name and what it holds. [tint] colours the sign, on
 * [tile] at night, as the categories beside it.
 */
fun SettingsActivity.panelRow(target: String, tint: Int = m3.primary, ink: Int = m3.onPrimaryContainer, tile: Int? = null): View {
    val (title, sign) = ENTRIES.getValue(target)
    val holds = HOLDS[target]?.let(::getString) ?: TABS.getValue(target).joinToString(" · ") { getString(it.name) }
    return listItem(symbol(sign, ink), getString(title), holds, tonalIcon = true, tint = tint, tile = tile) {
        openPanel(target, null, this)
    }
}

/** Opens the window [target] on the tab holding [focus], over [behind] when there is a page to go back to. */
internal fun SettingsActivity.openPanel(target: String, focus: String?, behind: SettingsActivity?) {
    reopened = true
    PanelActivity.behind = behind?.let { WeakReference(it) }
    startActivity(Intent(this, PanelActivity::class.java).putExtra("target", target).putExtra("focus", focus))
}

private val TITLES =
    mapOf(
        PANEL_SEARCH to R.string.panel_search,
        PANEL_DOCK to R.string.group_dock,
        PANEL_ICONS to R.string.panel_look_home,
        PANEL_DRAWER to R.string.group_drawer,
        PANEL_FOLDER to R.string.panel_folders,
        PANEL_NOW to R.string.panel_now,
        PANEL_THEME to R.string.panel_theme,
        PANEL_APPICONS to R.string.panel_app_icons,
        PANEL_ANIM to R.string.panel_animations,
        PANEL_MENU to R.string.panel_long_menu,
        PANEL_HOME_PAGES to R.string.panel_home_pages,
        PANEL_WIDGETS to R.string.panel_widgets,
        PANEL_BEHAVIOR to R.string.panel_behavior,
        PANEL_FIND to R.string.panel_find_query,
        PANEL_BADGES to R.string.group_badges,
        PANEL_BAR to R.string.panel_settings_bar,
        PANEL_SOUND to R.string.panel_sounds,
        PANEL_STATUS to R.string.sec_status,
    )

/** Each panel's row on its settings page: its name and its sign. */
private val ENTRIES =
    mapOf(
        PANEL_SEARCH to (R.string.sheet_home_search_bar to "search"),
        PANEL_ICONS to (R.string.panel_look_home to "apps"),
        PANEL_THEME to (R.string.panel_theme to "palette"),
        PANEL_APPICONS to (R.string.panel_app_icons to "apps"),
        PANEL_ANIM to (R.string.panel_animations to "play"),
        PANEL_MENU to (R.string.panel_long_menu to "rows_list"),
        PANEL_HOME_PAGES to (R.string.panel_home_pages to "carousel"),
        PANEL_WIDGETS to (R.string.panel_widgets to "widgets"),
        PANEL_BEHAVIOR to (R.string.panel_behavior to "gesture"),
        PANEL_BADGES to (R.string.group_badges to "badge"),
        PANEL_BAR to (R.string.panel_settings_bar to "settings"),
        PANEL_SOUND to (R.string.panel_sounds to "speaker"),
        PANEL_STATUS to (R.string.sec_status to "window"),
    )

/** Windows of one tab say what they hold here. */
private val HOLDS =
    mapOf(
        PANEL_MENU to R.string.holds_long_menu,
        PANEL_HOME_PAGES to R.string.holds_home_pages,
        PANEL_WIDGETS to R.string.holds_widgets,
        PANEL_BEHAVIOR to R.string.holds_behavior,
        PANEL_BAR to R.string.holds_settings_bar,
        PANEL_SOUND to R.string.holds_sounds,
        // The clock can only be taken off before Android 17.
        PANEL_STATUS to
            if (android.os.Build.VERSION.SDK_INT < 37) R.string.holds_status_bar_clock else R.string.holds_status_bar,
    )

/** The settings pages that are a panel instead. */
private val PANEL_PAGES =
    mapOf(
        DOCK_GROUP to PANEL_DOCK,
        DRAWER to PANEL_DRAWER,
        FOLDERS to PANEL_FOLDER,
        NOW to PANEL_NOW,
        BADGES to PANEL_BADGES,
        SEARCH_GROUP to PANEL_FIND,
    )

/** The extra that opens the settings on one page only: Back closes it. */
internal const val ONE_PAGE = "onePage"

/** The name of the window that sets [key], if one does. */
internal fun windowTitle(key: String): Int? = windowOf(key)?.let(TITLES::get)

/** True when [page] was opened elsewhere: its panel, or, from a panel, a settings page of its own. */
internal fun SettingsActivity.leftForPanel(page: String, focus: String?): Boolean {
    val target = focus?.let(::windowOf) ?: PANEL_PAGES[page]
    when {
        target != null -> {
            // Nothing to show underneath, or the page below would only send back here.
            val alone = this.page == null || PARENT[this.page] == page
            openPanel(target, focus, if (alone) null else this)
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

/** What dims home behind a window. */
private const val DIM = 0x66000000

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
        "popupStyle", "popupItems", "wiggle", "searchEngine", "orientation", "wallpaperScroll", "scrollEffect",
    )

/** The icon pack is picked among what's installed, so it has no list of values of its own. */
private val PACK = Choice(LOOK, "iconPack", R.string.set_iconPack, "", listOf(""))

/** What changes the colours of the window itself. */
private val THEME_KEYS = setOf("accent", "nightMode", "nightStart", "nightEnd", "drawerTheme")

/** Rows that draw themselves again: drawing the whole window over them would only make them blink. */
private val SELF_DRAWN =
    setOf(
        "iconPack", "themedIcons", "autogen", "shape", "reshape", "normalize", "iconShadow", "legacyIcons",
        "badges", "badgePos", "badgeShape", "badgeSize", "badgeColor", "glassBadge", "badgeRoll",
    )

/** Switches that change what else the window shows. */
private val REDRAWING = setOf("searchBar", "webSearch")

/** The windows with nothing on home to step aside for. */
private val NO_EYE = setOf(PANEL_THEME, PANEL_ANIM, PANEL_MENU, PANEL_BEHAVIOR, PANEL_FIND, PANEL_BAR, PANEL_SOUND, PANEL_STATUS)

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

        /** [page] was made again: if the one under the window is gone, it is this one now. */
        internal fun replaced(page: SettingsActivity) {
            val was = behind ?: return
            if (page !is PanelActivity && was.get()?.isDestroyed != false) behind = WeakReference(page)
        }
    }

    private var target = PANEL_SEARCH
    private var tab = 0
    private val before = HashMap<Choice, String>()
    private var dockPageBefore = 0
    private var packBefore = ""
    private var pagesBefore = 1 to 0
    private var nowTitleBefore: String? = null
    private var placeBefore: String? = null
    private var preview: PanelPreview? = null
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
        target = intent.getStringExtra("target") ?: PANEL_SEARCH
        // Folded, unfolded or turned: the window comes back on the same tab, for the screen now in front.
        tab = state?.getInt("tab") ?: 0
        // Everything as it was, for ✕: the settings, the pack and the pages.
        for (c in LOOKS) before[c] = looks[c]
        packBefore = looks[PACK]
        pagesBefore = home.pageLayout.pages to home.pageLayout.defaultPage
        // A setting found by the search opens on its tab.
        intent.getStringExtra("focus")?.takeIf { state == null }?.let { key ->
            tab = TABS.getValue(target).indexOfFirst { t -> t.keys.any { key in covers(it) } }.coerceAtLeast(0)
        }
        // Made again (a fold, a turn): the window is where it was, unless it had stepped aside for the real screen.
        inPlace = state != null && !state.getBoolean("away")
        if (inPlace) {
            below = 0f
            tall = state?.getFloat("tall", 1f) ?: 1f
        }
        dockPageBefore = store.data.getInt(DEFAULT_DOCK_PAGE, 0)
        nowTitleBefore = store.data.getString(NOW_TITLE, null)
        placeBefore = looks.raw(BAR_WAS)
        // Still the same screen (turned, dark mode): ✕ goes back to what was there when the window opened.
        if (state?.getString("screen") == store.screen.name) recall(state)
        root = FrameLayout(this).apply { clipChildren = false }
        // The shape put up while home loaded stays until the window is drawn over it.
        shell?.let {
            (it.parent as ViewGroup).removeView(it)
            root.addView(it)
            shell = null
        }
        edgeToEdge()
        setContentView(root)
        followBars(root) { changed ->
            if (changed || sheet == null)
                root.post {
                    // Other bars while the window is coming into place: it comes into place with them.
                    if (inPlace && changed && rising?.isStarted == true) {
                        rising?.cancel()
                        rising = null
                    }
                    if (!inPlace || changed || sheet == null) draw()
                }
        }
        // In place, drawn once: a second panel would show at once, over the one still coming in.
        root.post { if (!inPlace || sheet == null) draw() }
        return true
    }

    /** The window draws under both system bars, which stay clear. */
    @Suppress("DEPRECATION")
    private fun edgeToEdge() {
        // The panel moves by itself (see draw); the window doesn't animate as well.
        overridePendingTransition(0, 0)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    /** Keeps the bars' sizes as [view] is told them, then says whether they changed. */
    private fun followBars(view: View, then: (Boolean) -> Unit) {
        view.setOnApplyWindowInsetsListener { _, ins ->
            // As if the bars were there: hiding the status bar over the real screen must not move anything.
            val (top, bottom) =
                if (android.os.Build.VERSION.SDK_INT >= 30)
                    ins.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars()).let { it.top to it.bottom }
                else
                    @Suppress("DEPRECATION")
                    (ins.stableInsetTop to ins.stableInsetBottom)
            val changed = top != insetTop || bottom != insetBottom
            insetTop = top
            insetBottom = bottom
            then(changed)
            ins
        }
    }

    /**
     * The dimming and the window's empty shape, its handle and its title, where the window stands: home is loaded behind
     * them for the new screen, and is never seen bare.
     */
    override fun cover(state: Bundle?) {
        if (state == null || state.getBoolean("away") || shell != null) return
        target = intent.getStringExtra("target") ?: PANEL_SEARCH
        val share = state.getFloat("tall", 1f)
        val empty =
            sheetShape().apply {
                addView(handle(), LinearLayout.LayoutParams(px(40), px(4)).apply { gravity = Gravity.CENTER_HORIZONTAL })
                addView(heading())
            }
        val cover =
            object : FrameLayout(this) {
                override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                    val across = minOf(MeasureSpec.getSize(widthSpec), px(520))
                    val up = ((MeasureSpec.getSize(heightSpec) - insetTop) * share).roundToInt()
                    empty.layoutParams.width = across
                    empty.layoutParams.height = up
                    super.onMeasure(widthSpec, heightSpec)
                }
            }
        cover.addView(View(this).apply { setBackgroundColor(DIM) }, FrameLayout.LayoutParams(-1, -1))
        cover.addView(empty, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM))
        followBars(cover) { changed -> if (changed) cover.requestLayout() }
        edgeToEdge()
        setContentView(cover)
        shell = cover
    }

    /** The window's surface: rounded at the top, down to the screen's edge. */
    private fun sheetShape() =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(8), px(14), 0)
            background =
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(m3.surfaceContainer)
                    val r = 28 * dp
                    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                }
        }

    private fun handle() = View(this).apply { background = rounded(m3.outline, 2 * dp) }

    /** The title, and room under it for the screen these settings are for. */
    private fun heading() =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4), px(6), 0, px(6))
            addView(text(getString(TITLES.getValue(target)), 19f, m3.onSurface, medium = true))
        }

    /**
     * Folded, unfolded or turned: handled here (see the manifest), so the window never leaves the screen. Made again by
     * Android it would be taken away first, and home seen in between.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Not built yet (what covers home fits the new screen by itself), or on its way out.
        if (waiting || leaving || isFinishing) return
        val state = Bundle().also(::onSaveInstanceState)
        // What was put up for the screen it was on.
        leaveReal()
        for (a in listOf(rising, sizing, gliding)) a?.cancel()
        rising = null
        closeDialogs()
        sheet = null
        preview = null
        controls = null
        keep = 0
        below = 1f
        // Stepped aside for the real screen: nothing of it stays up, and it rises again once built.
        if (state.getBoolean("away")) setContentView(View(this))
        again(state)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        // Nothing built yet: what was given is passed on by the settings screen.
        if (waiting) return
        out.putInt("tab", tab)
        out.putString("screen", store.screen.name)
        out.putBundle("before", Bundle().apply { for ((c, v) in before) putString(c.key, v) })
        out.putString("packBefore", packBefore)
        out.putInt("pagesBefore", pagesBefore.first)
        out.putInt("defaultPageBefore", pagesBefore.second)
        out.putInt("dockPageBefore", dockPageBefore)
        out.putString("nowTitleBefore", nowTitleBefore)
        out.putString("placeBefore", placeBefore)
        // How much of the screen the window took, and whether it had made way for the real one.
        sheet?.takeIf { it.height > 0 }?.let { out.putFloat("tall", it.height.toFloat() / (root.height - insetTop)) }
        out.putBoolean("away", shield != null)
    }

    private fun recall(state: Bundle) {
        val was = state.getBundle("before") ?: return
        for (c in LOOKS) was.getString(c.key)?.let { before[c] = it }
        packBefore = state.getString("packBefore") ?: packBefore
        placeBefore = state.getString("placeBefore")
        pagesBefore = state.getInt("pagesBefore", pagesBefore.first) to state.getInt("defaultPageBefore", pagesBefore.second)
        dockPageBefore = state.getInt("dockPageBefore", dockPageBefore)
        nowTitleBefore = state.getString("nowTitleBefore")
    }

    /** A setting was saved: the picture follows, and the controls that don't move by themselves are drawn again. */
    override fun applied(c: Choice?) {
        if (c != null && c.key in THEME_KEYS) {
            MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.stale = true
            recolor()
        }
        preview?.invalidate()
        // Steppers and switches carry their own motion, and drawing them again would start it over.
        if (
            c == null ||
                !(c.key in SELF_DRAWN || stepped(c) || (toggle(c) && c.key !in REDRAWING) || c.key in listOf("pageMargin", "dockPadding"))
        )
            root.post { draw() }
    }

    /** Back from granting notification access: the badges window says so. */
    override fun onResume() {
        super.onResume()
        if (target == PANEL_BADGES && sheet != null) root.post { draw() }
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

    private var leaving = false

    /** The window slides away and the dimming clears, then it is gone: it leaves as it came. */
    private fun leave() {
        if (leaving || isFinishing) return
        leaving = true
        rising?.cancel()
        sizing?.cancel()
        val panel = sheet ?: return gone()
        // Nothing else answers on the way out.
        root.addView(View(this).apply { isClickable = true }, FrameLayout.LayoutParams(-1, -1))
        val from = panel.translationY
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 240
            interpolator = PathInterpolator(0.4f, 0f, 1f, 1f)
            addUpdateListener {
                val t = it.animatedValue as Float
                panel.translationY = from + (panel.height - from) * t
                scrim?.alpha = 1f - t
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = gone()
                },
            )
            start()
        }
    }

    private fun gone() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun cancel() {
        if (leaving) return
        for ((c, v) in before) if (looks[c] != v) looks[c] = v
        // After the bar's own place, which going back to "off" notes again.
        placeBefore?.let { if (looks.raw(BAR_WAS) != it) looks[BAR_WAS] = it }
        if (looks[PACK] != packBefore) looks[PACK] = packBefore
        if (home.pageLayout.pages to home.pageLayout.defaultPage != pagesBefore)
            home.editLayout(redraw = false) { it.withPages(pagesBefore.first).withDefault(pagesBefore.second) }
        if (store.data.getInt(DEFAULT_DOCK_PAGE, 0) != dockPageBefore)
            store.data.edit().putInt(DEFAULT_DOCK_PAGE, dockPageBefore).apply()
        if (store.data.getString(NOW_TITLE, null) != nowTitleBefore)
            store.data.edit().putString(NOW_TITLE, nowTitleBefore).apply()
        MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.stale = true
        leave()
    }

    /** Back from the real screen returns to the settings; from the settings it cancels. */
    override fun handleBack() = if (waiting) finish() else if (shield != null) glide(0f) else cancel()

    override fun onStop() {
        super.onStop()
        leaveReal()
    }

    override fun backPreview(progress: Float) {}

    override fun backPreviewEnd(animated: Boolean) {}

    private fun px(v: Int) = (v * dp).roundToInt()

    private fun draw() {
        if (waiting || root.height == 0 || leaving) return
        val scrolled = maxOf(controls?.scrollY ?: 0, keep)
        // Rows never laid out have no place to slide from, after a fold.
        val old = (controls?.getChildAt(0) as? ViewGroup)?.takeIf { !inPlace || it.isLaidOut }
        val picture = preview
        root.removeAllViews()
        val dim =
            View(this).apply {
                setBackgroundColor(DIM)
                contentDescription = getString(R.string.cancel)
                setOnClickListener { cancel() }
            }
        scrim = dim
        dim.alpha = 1f - below.coerceIn(0f, 1f)
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
        val panel = panel()
        root.addView(
            panel,
            FrameLayout.LayoutParams(minOf(root.width, px(520)), -2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                // Never under the status bar.
                topMargin = insetTop
            },
        )
        if (picture != null) preview?.follow(picture)
        // Before it is seen, not after: a window shown at its top first, then scrolled, blinks at every choice.
        controls?.let { s ->
            root.beforeDraw {
                s.scrollTo(0, scrolled)
                if (old != null) settle(old, s.getChildAt(0) as ViewGroup)
            }
        }
        sheet = panel
        // How far down the panel still is is kept apart from the view: the insets draw it again while it rises.
        panel.translationY = below * root.height
        shield?.let {
            root.addView(it)
            panel.post { setReal(real) }
        }
        if (rising == null) rising = if (inPlace) arrive(panel) else rise()
    }

    /** The window comes up from the bottom edge, as it does when opened. */
    private fun rise() =
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 450
            interpolator = OvershootInterpolator(1.1f)
            addUpdateListener {
                below = it.animatedValue as Float
                if (shield == null) scrim?.alpha = 1f - below.coerceIn(0f, 1f)
                sheet?.let { s -> s.translationY = below * (if (s.height > 0) s.height else root.height) }
            }
            start()
        }

    /**
     * After a fold or a turn the window is already there: what is in it comes in under its title, and its top glides
     * from where it stood to where the new screen puts it.
     */
    private fun arrive(panel: LinearLayout): ValueAnimator {
        val header = panel.getChildAt(0) as ViewGroup
        val row = header.getChildAt(1) as ViewGroup
        val title = row.getChildAt(0) as ViewGroup
        fun after(group: ViewGroup, first: Int) = (first until group.childCount).map(group::getChildAt)
        // Everything but the handle and the title, which were there all along.
        val fresh = after(panel, 1) + after(row, 1) + after(title, 1)
        val room = root.height - insetTop
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(minOf(root.width, px(520)), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(room, View.MeasureSpec.AT_MOST),
        )
        val height = panel.measuredHeight
        val extra = (room * tall).roundToInt() - height
        fun at(t: Float) {
            for (v in fresh) v.alpha = t
            if (extra > 0) panel.minimumHeight = height + (extra * (1 - t)).roundToInt()
            else panel.translationY = -extra * (1 - t)
        }
        at(0f)
        return ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { at(it.animatedValue as Float) }
            start()
        }
    }

    /** The rows of [list] by what they are called; two of a name are told apart by their order. */
    private fun named(list: ViewGroup): Map<String, View> {
        fun name(v: View): String? =
            v.contentDescription?.toString()
                ?: (v as? TextView)?.text?.toString()
                ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { name(g.getChildAt(it)) } }
        val times = HashMap<String, Int>()
        return (0 until list.childCount).map(list::getChildAt).associateBy { v ->
            val n = name(v).orEmpty()
            val k = times.getOrDefault(n, 0)
            times[n] = k + 1
            "$n $k"
        }
    }

    /** The window drawn again: the rows [old] had slide to their place in [rows], new ones come in, the others fade out. */
    private fun settle(old: ViewGroup, rows: ViewGroup) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val was = named(old)
        val now = named(rows)
        for ((name, v) in now) {
            val from = was[name]
            if (from == null) {
                v.alpha = 0f
                v.translationY = -px(12).toFloat()
            } else v.translationY = from.top - old.paddingTop + from.translationY - (v.top - rows.paddingTop)
            if (from == null || v.translationY != 0f)
                v.animate().alpha(1f).translationY(0f).setDuration(320).setInterpolator(PathInterpolator(0.3f, 0f, 0.1f, 1f))
        }
        for ((name, v) in was) if (name !in now) {
            old.removeView(v)
            rows.overlay.add(v)
            v.animate().alpha(0f).setDuration(160).withEndAction { rows.overlay.remove(v) }
        }
    }

    private var sheet: View? = null

    /** How much of the picture was folded away when the tab changed: the next one opens folded as much. */
    private var keep = 0
    private var rising: ValueAnimator? = null
    private var sizing: ValueAnimator? = null
    private var below = 1f

    /** Made again with the window up: it is shown in place, not brought up from the edge. */
    private var inPlace = false
    /** The share of the screen the window took before it was made again. */
    private var tall = 1f
    private var shell: View? = null

    private fun panel(): LinearLayout {
        val tabs = TABS.getValue(target)
        val shown = PanelPreview(this@PanelActivity, target) { tab }
        val reduceButton =
            if (shown.allRows <= 2) null
            else DropButton(this, m3.onSurface, shown.reduced) {}.apply { contentDescription = getString(R.string.preview_reduce) }
        return sheetShape().apply {
            // Under the buttons: down to the screen's edge.
            val edge = px(10) + insetBottom
            foreground = SearchBeam(this, 28 * dp, 2 * dp)
            isClickable = true
            val sheet = this
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(handle(), LinearLayout.LayoutParams(px(40), px(4)).apply { gravity = Gravity.CENTER_HORIZONTAL })
                    addView(
                        LinearLayout(context).apply {
                            gravity = Gravity.CENTER_VERTICAL
                            // The title, and under it the screen these settings are for.
                            addView(
                                heading().apply {
                                    addView(
                                        screenBadge().also { badge ->
                                            // A window has no bar: after a fold its badge takes the drop's shake alone.
                                            if (swapFrom != null)
                                                badge.postDelayed({
                                                    if (swapFrom != null && badge.isAttachedToWindow)
                                                        popBadge(badge) {
                                                            swapFrom = null
                                                            paintBadge(badge as LinearLayout, store.screen)
                                                        }
                                                }, 520)
                                        },
                                        LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(3) },
                                    )
                                },
                                LinearLayout.LayoutParams(0, -2, 1f),
                            )
                            reduceButton?.let { addView(it, LinearLayout.LayoutParams(px(44), px(44))) }
                            // Only where home shows what is set.
                            if (target !in NO_EYE) addView(eyeButton(), LinearLayout.LayoutParams(px(44), px(44)))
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
                    turn(it) { gone, scrolled, new, rows -> dropIn(gone, scrolled, new, rows) }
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
            val room = root.height - insetTop - getChildAt(0).let(::tall) - (if (tabs.size > 1) tall(segments) + px(10) else 0) - px(8 + 6) - foot - edge
            // The controls have theirs first, down to a picture that can still be read; the picture takes the rest. A
            // picture of rows takes what its rows need, leaving the controls enough to be scrolled through.
            fun pictureFor(all: Boolean) =
                if (shown.allRows == 0) (room - tallest).coerceIn(minOf(px(150), room / 2), px(280))
                else {
                    val rows = if (all) shown.allRows else minOf(2, shown.allRows)
                    shown.natural(inside, rows).coerceIn(minOf(px(110), room / 2), maxOf(px(110), room - px(190)))
                }
            var picture = pictureFor(!shown.reduced)
            val tabbed = tabs.size > 1
            val segmentsHeight = if (tabbed) tall(segments) else 0
            val gap = if (tabbed) px(10) else 0
            fun viewFor(height: Int) = minOf(tallest, px(520), maxOf(0, room - height)) + foot + edge
            // Scrolling folds the picture down to this, and the controls get what it leaves.
            fold = (picture - px(96)).coerceAtLeast(0)
            var head = picture + gap + segmentsHeight + px(6)
            val view = viewFor(picture)
            val was = minOf(maxOf(controls?.scrollY ?: 0, keep), fold)
            val top =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(m3.surfaceContainer)
                    isClickable = true
                    setPadding(0, 0, 0, px(6))
                    addView(shown, LinearLayout.LayoutParams(-1, picture - was))
                    if (tabbed) addView(segments, LinearLayout.LayoutParams(-1, -2).apply { topMargin = gap })
                }
            var dock: View? = null
            // The controls scroll under the picture and the tabs, one for one with the finger, and behind the buttons.
            var edges: EdgeSoft? = null
            /** Where the rows start showing: under the picture, as folded as it is, and the tabs. */
            fun edgeAt(scrolled: Int) {
                val at = head - scrolled.coerceIn(0, fold)
                edges?.head = at
                edges?.topAt = at
            }
            val scroll =
                object : ScrollView(context) {
                    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
                        super.onScrollChanged(l, t, oldl, oldt)
                        val height = picture - t.coerceIn(0, fold)
                        if (shown.layoutParams.height != height) {
                            shown.layoutParams = shown.layoutParams.apply { this.height = height }
                        }
                        edgeAt(t)
                        edges?.moved()
                        dock?.invalidate()
                    }
                }
            scroll.isVerticalScrollBarEnabled = false
            rows.setPadding(0, head, 0, foot + edge)
            // A short tab opened on a folded picture keeps it folded.
            rows.minimumHeight = head + view + was
            scroll.addView(rows)
            controls = scroll
            val stage = SwipeStage(context, tabs.size > 1, { controls?.getChildAt(0) }, { tab == 0 }, { tab == tabs.lastIndex }, ::swipeTab)
            if (looks.on("barFade")) edges = EdgeSoft(context, scroll, rows, looks.int("barFadeAlpha") / 100f)
            edgeAt(was)
            stage.addView(edges ?: scroll, FrameLayout.LayoutParams(-1, -1))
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
                head = height + gap + segmentsHeight + px(6)
                val view = viewFor(height)
                shown.layoutParams = shown.layoutParams.apply { this.height = height - scroll.scrollY.coerceIn(0, fold) }
                rows.setPadding(0, head, 0, foot + edge)
                rows.minimumHeight = head + view
                footed.layoutParams = footed.layoutParams.apply { this.height = head + view }
                edgeAt(scroll.scrollY)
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

    /** Draws the tab [to]; [arrive] gets the old rows, how far up they were and the new ones, to move between them. */
    private fun turn(to: Int, arrive: (View, Int, ScrollView, ViewGroup) -> Unit) {
        val old = controls
        val gone = old?.getChildAt(0)
        val scrolled = old?.scrollY ?: 0
        tab = to
        controls = null
        keep = minOf(scrolled, fold)
        draw()
        val kept = keep
        keep = 0
        val new = controls
        val rows = new?.getChildAt(0) as? ViewGroup
        if (gone != null && new != null && rows != null) arrive(gone, scrolled - kept, new, rows)
    }

    /** A swipe to the next tab ([step] 1) or the one before (-1): the rows go the way of the finger. */
    private fun swipeTab(step: Int) {
        val to = tab + step
        val tabs = TABS.getValue(target)
        if (to !in tabs.indices) return
        root.tick()
        val names = tabs.map { getString(it.name) }
        PickMemory.remember(names, tab, to)
        turn(to) { gone, scrolled, new, rows ->
            if (!ValueAnimator.areAnimatorsEnabled()) return@turn
            val away = root.width * 0.4f * step
            (gone.parent as? ViewGroup)?.removeView(gone)
            new.overlay.add(gone)
            gone.translationY = -scrolled.toFloat()
            gone.animate().translationX(-away).alpha(0f).setDuration(200).withEndAction { new.overlay.remove(gone) }
            rows.translationX = away
            rows.alpha = 0f
            rows.animate().translationX(0f).alpha(1f).setDuration(300).setInterpolator(DecelerateInterpolator(1.6f))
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
                    if (moved > 90 * dp) leave()
                    else {
                        if (abs(moved) < ViewConfiguration.get(this).scaledTouchSlop) v.performClick()
                        sheet.animate().translationY(0f).setDuration(260).setInterpolator(OvershootInterpolator(2f))
                    }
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
                leave()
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
            "@mode" -> return nightModeRows(list)
            "@panelsTheme" -> return panelsThemeRows(list)
            "@accent" -> return accentRows(list)
            "@markStyle" -> return markStyleRows(list)
            "@markColor" -> return markColorRows(list)
            "@markPlace" -> return markPlaceRows(list)
            "@pack" -> return iconPackPage(list)
            "@shape" -> return iconShapeRows(list) { preview?.invalidate() }
            "@badges" -> return badgesPage(list)
            "@sounds" -> return sounds(list)
            "@statusBar" -> return statusBarRows(list)
            "@pages", "@defaultPage" -> return each(list) { settingsCategory(HOME, it, keys = listOf(key)) }
            "@tabs", "@folders", "@hidden" -> return each(list) { settingsCategory(DRAWER, it, keys = listOf(key)) }
            "@colors" -> return each(list) { settingsCategory(NOW, it, keys = listOf(key)) }
            "@nowTitle" -> return slot(list, nowTitleRow().apply { wear(this, "nowTitle") })
        }
        // Rows of several settings are the home page's own.
        if ('+' in key)
            return each(list) { settingsCategory(HOME, it, keys = listOf(key)) }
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
                        key == "markPulse" && looks.str("markStyle") != "oled" -> R.string.mark_pulse_unused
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
            c.key == "markColor" || c.values.any { it.startsWith("#") } -> block(list) { colors(this, c, value) }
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

    /** What the status bar shows, how its icons are drawn and, before Android 17, whether it keeps its clock. */
    private fun statusBarRows(list: LinearLayout) {
        val bar = choiceOf("statusBar") ?: return
        val icons = choiceOf("darkStatusIcons") ?: return
        val shown = looks[bar] != "hide"
        fun pick(c: Choice, word: Int, notes: List<Int>, note: Int, enabled: Boolean) =
            block(list) {
                addView(caption(getString(word), c.key))
                addView(
                    liquidSegments(c.values.indices.map { choiceName(c, it) }, c.values.indexOf(looks[c]), enabled) {
                        applyChoice(c, c.values[it])
                    },
                )
                addView(explained(c.key, notes, note))
            }
        val looked =
            listOf(
                R.string.status_bar_show_info, R.string.status_bar_shadow_info,
                R.string.status_bar_solid_info, R.string.status_bar_hide_info,
            )
        pick(bar, R.string.status_bar_display, looked, looked[bar.values.indexOf(looks[bar]).coerceAtLeast(0)], true)
        val inks =
            listOf(
                R.string.status_bar_icons_auto_info, R.string.status_bar_icons_light_info,
                R.string.status_bar_icons_dark_info, R.string.status_bar_hidden_unused,
            )
        val ink =
            if (!shown) R.string.status_bar_hidden_unused else inks[icons.values.indexOf(looks[icons]).coerceAtLeast(0)]
        pick(icons, R.string.status_bar_icons, inks, ink, shown)
        if (android.os.Build.VERSION.SDK_INT < 37) each(list) { settingsCategory(HOME, it, keys = listOf("hideClock")) }
    }

    /** The words last written under each choice. */
    private val said = HashMap<String, Int>()

    /**
     * What the choice made means: as tall as the longest of [words], so picking another moves nothing, and the old words
     * fade out before the new ones fade in.
     */
    private fun explained(key: String, words: List<Int>, now: Int) =
        FrameLayout(this).apply {
            fun line(word: Int) =
                text(getString(word), 13f, m3.onSurfaceVariant).apply { setPadding(px(10), px(8), px(10), 0) }
            for (word in words) addView(line(word).apply { visibility = View.INVISIBLE })
            val new = line(now)
            addView(new)
            val was = said.put(key, now)
            if (was != null && was != now && ValueAnimator.areAnimatorsEnabled()) {
                val old = line(was)
                addView(old)
                old.animate().alpha(0f).setDuration(90).withEndAction { old.visibility = View.INVISIBLE }
                new.alpha = 0f
                new.animate().alpha(1f).setStartDelay(90).setDuration(200)
            }
        }

    /** How loud Kairo is, then each of its sounds, to listen to and to switch off. */
    private fun sounds(list: LinearLayout) {
        val volume = choiceOf("soundVolume") ?: return
        fun level() = looks[volume].toInt() / 100f
        val cards = mutableListOf<View>()
        groupName(list, R.string.sounds_volume)
        val name = getString(volume.title)
        slot(
            list,
            number(
                volume.key,
                name,
                name,
                volume.values.indexOf(looks[volume]),
                volume.values.lastIndex,
                { if (it == 0) getString(R.string.sounds_muted) else volume.shown[it] },
                getString(R.string.sounds_volume_info),
            ) {
                applyChoice(volume, volume.values[it])
                preview?.logo?.hear(level())
                cards.forEach { v -> v.animate().alpha(if (it == 0) 0.5f else 1f).setDuration(180) }
            },
        )
        groupName(list, R.string.sounds_list)
        // Loaded before the button that plays it is touched.
        val drop = plop()
        for (key in SOUND_KEYS) {
            val c = choiceOf(key) ?: continue
            val row =
                sheetToggle(getString(c.title), getString(c.info), checked = looks[c] == "on") {
                    applyChoice(c, if (it) "on" else "off")
                } as LinearLayout
            // Heard even while its switch is off: that is what one listens for before switching it on.
            val listen =
                listenButton(getString(c.title)) {
                    if (key == "dropSound") drop.play(0, level()) else preview?.logo?.demo(level())
                }
            row.addView(listen, row.childCount - 1, LinearLayout.LayoutParams(px(40), px(40)).apply { marginEnd = px(12) })
            if (level() == 0f) row.alpha = 0.5f
            cards += row
            slot(list, row)
        }
        list.addView(text(getString(R.string.sounds_silent), 12.5f, m3.onSurfaceVariant).apply { setPadding(px(6), px(2), px(6), px(6)) })
    }

    /** Plays the sound [name]. */
    private fun listenButton(name: String, play: () -> Unit) =
        ImageView(this).apply {
            setImageDrawable(symbol("play", m3.onSurface, 18f))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(R.string.sounds_listen, name)
            background = pressable(frost(20 * dp), 20 * dp)
            setOnClickListener {
                tick()
                play()
            }
        }

    /**
     * A stepper's row: the sign of [key] and a short word; [name] says in full what it changes, [note] what that does.
     */
    private fun number(
        key: String,
        word: String,
        name: String,
        at: Int,
        last: Int,
        label: (Int) -> String,
        note: String? = null,
        onStep: (Int) -> Unit,
    ): View =
        listItem(
            null,
            word,
            note,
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
                                setImageDrawable(if (key == "searchLogo" && v == "kairo") markEmblem(false) else symbol(signs[v] ?: "more", ink, 28f))
                            },
                            LinearLayout.LayoutParams(px(28), px(28)),
                        )
                        addView(
                            text(names[i], 11f, ink).apply {
                                gravity = Gravity.CENTER
                                maxLines = 2
                            },
                        )
                        background = pressable(if (chosen) glidingCard(this, key, v, 16 * dp) else frost(16 * dp), 16 * dp)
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
        fun dot(color: Int, name: String, chosen: Boolean, tap: () -> Unit) {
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
        // The mark comes in its own six colours and no other.
        val own = c.key == "markColor"
        val offered =
            if (own) c.values
            else (c.values.filter { !it.startsWith("#") } + listOf("#000000", "#FFFFFF", "#1E88E5", "#8E24AA")).filter { it in c.values }.take(5)
        for (v in offered) {
            val color =
                when {
                    own -> MarkColor.of(v).light
                    v.startsWith("#") -> Color.parseColor(v)
                    else -> m3.surfaceHighest
                }
            dot(color, choiceName(c, c.values.indexOf(v)), v == value) { applyChoice(c, v) }
        }
        list.addView(dots)
        if (!own) list.addView(colorLinkRow(c, value, title = getString(R.string.panel_more_colors)) { applyChoice(c, it) })
    }

    private fun place(list: LinearLayout) {
        val c = choiceOf("searchBar") ?: return
        val value = looks[c]
        slot(
            list,
            sheetToggle(getString(R.string.panel_show_bar), checked = value != "off") { on ->
                    applyChoice(c, if (on) looks.raw(BAR_WAS) ?: "bottom" else "off")
                }
                .apply { wear(this, "searchBar") },
        )
        val places = c.values.filter { it != "off" }
        block(list) {
            tiles(this, "searchBar", places, places.map { choiceName(c, c.values.indexOf(it)) }, value) { applyChoice(c, it) }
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

/**
 * Holds a window's controls: a swipe sideways goes to the next tab or the one before, the rows following the finger;
 * at the first and last they only give a little. What scrolls sideways itself keeps its touches.
 */
private class SwipeStage(
    context: android.content.Context,
    private val tabbed: Boolean,
    private val rows: () -> View?,
    private val first: () -> Boolean,
    private val last: () -> Boolean,
    private val swipe: (Int) -> Unit,
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2
    private val far = 56 * resources.displayMetrics.density
    private var x0 = 0f
    private var y0 = 0f

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.rawX
                y0 = e.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(e.rawX - x0)
                if (tabbed && dx > slop && dx > abs(e.rawY - y0) * 1.7f) return true
            }
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val dx = e.rawX - x0
        val ends = (dx > 0 && first()) || (dx < 0 && last())
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> rows()?.translationX = dx * if (ends) 0.1f else 0.35f
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL ->
                if (e.actionMasked == MotionEvent.ACTION_UP && abs(dx) > far && !ends) swipe(if (dx < 0) 1 else -1)
                else rows()?.animate()?.translationX(0f)?.setDuration(220)?.setInterpolator(OvershootInterpolator(1.6f))
        }
        return true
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
