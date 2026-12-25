package com.n4ssd.kairolauncher

import android.graphics.drawable.RippleDrawable
import com.n4ssd.kairolauncher.ui.SearchDrop
import com.n4ssd.kairolauncher.ui.ScreenEdgeView
import com.n4ssd.kairolauncher.ui.PressDrop
import com.n4ssd.kairolauncher.ui.GlassDrop
import com.n4ssd.kairolauncher.ui.KairoSound
import android.widget.TextView
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.n4ssd.kairolauncher.home.granted
import com.n4ssd.kairolauncher.home.readForReview
import com.n4ssd.kairolauncher.home.showImport
import com.n4ssd.kairolauncher.icons.SHAPES
import com.n4ssd.kairolauncher.icons.SHAPE_NAMES
import com.n4ssd.kairolauncher.icons.customCorners
import com.n4ssd.kairolauncher.icons.iconPacks
import com.n4ssd.kairolauncher.importer.ImportedBackup
import com.n4ssd.kairolauncher.importer.MAX_BACKUP_BYTES
import com.n4ssd.kairolauncher.importer.RESTORING_WIDGETS
import com.n4ssd.kairolauncher.importer.isJsonText
import com.n4ssd.kairolauncher.importer.readAtMost
import com.n4ssd.kairolauncher.model.Screen
import com.n4ssd.kairolauncher.model.homeScreen
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.model.BADGES
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.DEFAULT_PAGE_CHOICE
import com.n4ssd.kairolauncher.model.DOCK_GROUP
import com.n4ssd.kairolauncher.model.DRAWER
import com.n4ssd.kairolauncher.model.DRAWER_FOLDERS
import com.n4ssd.kairolauncher.model.FOCUS_TARGET
import com.n4ssd.kairolauncher.model.FOLDERS
import com.n4ssd.kairolauncher.model.GESTURES
import com.n4ssd.kairolauncher.model.GESTURE_KEYS
import com.n4ssd.kairolauncher.model.GROUP_TITLES
import com.n4ssd.kairolauncher.model.GroupType
import com.n4ssd.kairolauncher.model.HOME
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.LOOK
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.LOOKS_BY_KEY
import com.n4ssd.kairolauncher.model.NIGHT_MODES
import com.n4ssd.kairolauncher.model.NIGHT_MODE_NAMES
import com.n4ssd.kairolauncher.model.NOW
import com.n4ssd.kairolauncher.model.PAGES_CHOICE
import com.n4ssd.kairolauncher.model.PAGE_CHOICES
import com.n4ssd.kairolauncher.model.PAGE_KEYS
import com.n4ssd.kairolauncher.model.Reload
import com.n4ssd.kairolauncher.model.SEARCH_GROUP
import com.n4ssd.kairolauncher.model.SECTIONS
import com.n4ssd.kairolauncher.model.TABS_GROUP
import com.n4ssd.kairolauncher.model.actionName
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceValueName
import com.n4ssd.kairolauncher.model.editLayout
import com.n4ssd.kairolauncher.model.groupsFromJson
import com.n4ssd.kairolauncher.model.groupsToJson
import com.n4ssd.kairolauncher.model.importedLayout
import com.n4ssd.kairolauncher.model.isDock
import com.n4ssd.kairolauncher.model.isSchedule
import com.n4ssd.kairolauncher.model.mergedGroups
import com.n4ssd.kairolauncher.model.missingApps
import com.n4ssd.kairolauncher.model.name
import com.n4ssd.kairolauncher.model.scheduleName
import com.n4ssd.kairolauncher.settings.COLORS
import com.n4ssd.kairolauncher.settings.backupPage
import com.n4ssd.kairolauncher.settings.HeroPreview
import com.n4ssd.kairolauncher.settings.colorsLink
import com.n4ssd.kairolauncher.settings.colorsPage
import com.n4ssd.kairolauncher.settings.confirmRestoreFile
import com.n4ssd.kairolauncher.settings.dockAfterLaunchRow
import com.n4ssd.kairolauncher.settings.drawerFastScrollRow
import com.n4ssd.kairolauncher.settings.drawerFrequentRow
import com.n4ssd.kairolauncher.settings.drawerSortRow
import com.n4ssd.kairolauncher.settings.pickColor
import com.n4ssd.kairolauncher.ui.attachStickyStage
import com.n4ssd.kairolauncher.settings.foldersLink
import com.n4ssd.kairolauncher.settings.foldersPage
import com.n4ssd.kairolauncher.settings.gestureActionRow
import com.n4ssd.kairolauncher.settings.hideAppsMenu
import com.n4ssd.kairolauncher.settings.homeDefaultPageRow
import com.n4ssd.kairolauncher.settings.homeFirstRow
import com.n4ssd.kairolauncher.settings.homeIndicatorRow
import com.n4ssd.kairolauncher.settings.homeOrientationRow
import com.n4ssd.kairolauncher.settings.homePagesRow
import com.n4ssd.kairolauncher.settings.homeScreenRow
import com.n4ssd.kairolauncher.settings.homeStatusBarRow
import com.n4ssd.kairolauncher.settings.homeTransitionRow
import com.n4ssd.kairolauncher.settings.homeWallpaperScrollRow
import com.n4ssd.kairolauncher.settings.homeWidgetFrameRow
import com.n4ssd.kairolauncher.settings.lookWiggleRow
import com.n4ssd.kairolauncher.settings.popupItemsRow
import com.n4ssd.kairolauncher.settings.popupStyleRow
import com.n4ssd.kairolauncher.settings.searchEngineRow
import com.n4ssd.kairolauncher.settings.sheetToggle
import com.n4ssd.kairolauncher.settings.ONE_PAGE
import com.n4ssd.kairolauncher.settings.leftForPanel
import com.n4ssd.kairolauncher.settings.panelRow
import com.n4ssd.kairolauncher.settings.PANEL_APPICONS
import com.n4ssd.kairolauncher.settings.PANEL_THEME
import com.n4ssd.kairolauncher.settings.PANEL_ANIM
import com.n4ssd.kairolauncher.settings.PANEL_MENU
import com.n4ssd.kairolauncher.settings.PANEL_BADGES
import com.n4ssd.kairolauncher.settings.PANEL_BAR
import com.n4ssd.kairolauncher.settings.PANEL_SOUND
import com.n4ssd.kairolauncher.settings.PANEL_HOME_PAGES
import com.n4ssd.kairolauncher.settings.PANEL_WIDGETS
import com.n4ssd.kairolauncher.settings.PANEL_BEHAVIOR
import com.n4ssd.kairolauncher.settings.windowTitle
import com.n4ssd.kairolauncher.settings.PANEL_SEARCH
import com.n4ssd.kairolauncher.settings.PANEL_ICONS
import com.n4ssd.kairolauncher.settings.tabsLink
import com.n4ssd.kairolauncher.settings.tabsPage
import com.n4ssd.kairolauncher.ui.Toggle
import com.n4ssd.kairolauncher.ui.iconButton
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.legend
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.icons.LiveSign
import com.n4ssd.kairolauncher.ui.readAsSwitch
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tonalButton
import kotlin.math.roundToInt
import org.json.JSONObject
import com.n4ssd.kairolauncher.settings.cards
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.pageCard
import com.n4ssd.kairolauncher.ui.Scrolling
import com.n4ssd.kairolauncher.ui.CARD_RADIUS
import com.n4ssd.kairolauncher.ui.CHOSEN_INK
import com.n4ssd.kairolauncher.ui.chosenFace
import com.n4ssd.kairolauncher.ui.glidingCard
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.ui.wear
import com.n4ssd.kairolauncher.ui.LogoView
import com.n4ssd.kairolauncher.ui.markEmblem
import com.n4ssd.kairolauncher.ui.markGround
import com.n4ssd.kairolauncher.ui.soundVolume
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.litAccent
import com.n4ssd.kairolauncher.ui.glassMark
import com.n4ssd.kairolauncher.ui.DropButton
import com.n4ssd.kairolauncher.ui.EdgeSoft
import com.n4ssd.kairolauncher.ui.TaskWords
import com.n4ssd.kairolauncher.ui.taskWindow
import com.n4ssd.kairolauncher.ui.nightSettings
import com.n4ssd.kairolauncher.ui.pressable

// Settings: a screen of its own (SettingsActivity), as Launcher3's: categories, then one page per category. Picking a
// value opens a dialog; a change only marks home stale, and home is built again once, when it shows
// (MainActivity.onStart).

/** A settings category: its icon, its one-line description and the tint of its icon tile (one hue per theme). */
private class CategoryInfo(val icon: String, val info: Int, val tint: Int)

private const val TINT_SCREEN = 0xFF7C8CFF.toInt()
private const val TINT_STYLE = 0xFFECA06E.toInt()
private const val TINT_GESTURES = 0xFF64C8AA.toInt()

/** A theme's colours on pure black: its icon tile, the icon on it, and its section's name. */
private class NightTint(val tile: Int, val ink: Int, val label: Int)

private val NIGHT_TINTS =
    mapOf(
        TINT_SCREEN to NightTint(0xFF171E55.toInt(), 0xFFA3AFFF.toInt(), 0xFF8E9BFF.toInt()),
        TINT_STYLE to NightTint(0xFF3A1B05.toInt(), 0xFFFF9A45.toInt(), 0xFFFF9A45.toInt()),
        TINT_GESTURES to NightTint(0xFF052A20.toInt(), 0xFF35E0AE.toInt(), 0xFF35E0AE.toInt()),
    )

private val CATEGORY_INFO =
    mapOf(
        HOME to CategoryInfo("home", R.string.cat_home, TINT_SCREEN),
        DRAWER to CategoryInfo("grid2", R.string.cat_drawer, TINT_SCREEN),
        FOLDERS to CategoryInfo("folders", R.string.cat_folders, TINT_SCREEN),
        GESTURES to CategoryInfo("hand", R.string.cat_gestures, TINT_GESTURES),
        NOW to CategoryInfo("radar", R.string.cat_now, TINT_STYLE),
        SEARCH_GROUP to CategoryInfo("search", R.string.cat_search, TINT_GESTURES),
    )

// Launcher pages under settings home, beside the categories.
const val BACKUP = "Backup"
const val PERMISSIONS = "Permissions"

/** Dock sits under Home screen, as in Nova; Tabs and Folders under App drawer. */
internal val PARENT =
    mapOf(
        DOCK_GROUP to HOME,
        TABS_GROUP to DRAWER,
        DRAWER_FOLDERS to DRAWER,
    )

private fun depth(page: String) =
    when (page) {
        "" -> 0
        in PARENT -> 2
        else -> 1
    }

/** Where each settings page was scrolled when it was left for a deeper one, so back returns to the same spot. */
private val leftAt = mutableMapOf<String, Int>()

/** Where settings were when the user left them for home (see [SettingsActivity.onStop]), to open them there again. */
private class SettingsSpot(val page: String, val scroll: Int, val leftAt: Map<String, Int>, val at: Long)

private var spot: SettingsSpot? = null

/** An hour on, what was left is no longer what the user is coming back to. */
private const val SPOT_LIFETIME_MS = 60 * 60 * 1000L

/**
 * Opens settings at [page] ("" for settings home), scrolled to the setting [focus] when given, and on the backup
 * [opened] from another app (named so) when given.
 */
fun MainActivity.showSettings(
    page: String = "",
    focus: String? = null,
    opened: String? = null,
    openedFile: String? = null,
) {
    // Its own task, as in Nova and Lawnchair: in home's task the Home gesture animated home away with it (#100).
    // Cleared each time so it opens on [page], not where it was left; but a plain open ("" with nothing to focus) goes
    // back to the page and spot left for home, when Reopen settings where I left off is on.
    val left = spot?.takeIf { System.currentTimeMillis() - it.at < SPOT_LIFETIME_MS }
    val resume = looks.on("resumeSettings") && left != null && page.isEmpty() && focus == null && opened == null
    if (!resume) spot = null
    startActivity(
        Intent(this, SettingsActivity::class.java)
            .putExtra("page", page)
            .putExtra("focus", focus)
            .putExtra("opened", opened)
            .putExtra("openedFile", openedFile)
            .putExtra("resume", resume)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
}

@Suppress("DEPRECATION")
open class SettingsActivity : KairoActivity() {
    /** In the dark, settings and their windows stand on pure black ([nightSettings]). */
    override fun recolor() {
        super.recolor()
        if (m3.dark) m3 = nightSettings(looks.str("accent"), looks.colors(true))
    }

    // ponytail: reads the launcher's live state (apps, drawer, widgets) from the activity under it. Brought back alone
    // after the process died, settings just closes (onCreate); a store-backed app model would let it stand alone.
    override val home
        get() = checkNotNull(MainActivity.running?.get())

    /** The page showing ("" for settings home), its panel and its scroll. */
    var page: String? = null
    var panel: View? = null
    var scroll: ScrollView? = null
    /** Holds the page panels, inside the system bars. */
    lateinit var pages: android.widget.FrameLayout
    private var leavingForChild = false
    private var userLeft = false
    internal var pendingBackup: Pair<String, String>? = null

    /** The system bars' sizes, from the last time the window told us: pages pad themselves by them (see showPage). */
    internal var insetTop = 0
    internal var insetBottom = 0

    /** The header's preview, reduced each time settings are opened; a fold keeps what was chosen. */
    internal var heroReduced = true

    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        val h = MainActivity.running?.get()
        if (h == null || h.isDestroyed) {
            finish()
            return
        }
        if (state == null) leftAt.clear()
        heroReduced = state?.getBoolean("heroReduced", true) ?: true
        val back = if (state == null && intent.getBooleanExtra("resume", false)) spot else null
        spot = null
        back?.let { leftAt.putAll(it.leftAt) }
        store = h.store
        looks = h.looks
        recolor()
        build(h, state, back)
    }

    /** Built again where it stands, from what [state] saved: a window that stays up across a fold ([PanelActivity]). */
    protected fun again(state: android.os.Bundle) {
        val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed } ?: return finish()
        store = h.store
        looks = h.looks
        recolor()
        cover(state)
        build(h, state, null)
    }

    private fun build(h: MainActivity, state: android.os.Bundle?, back: SettingsSpot?) {
        if (!otherScreen(h)) return open(state, back)
        // Folded or unfolded: home is still the other screen's. Android loads it again once it can be seen, so a page
        // turns see-through under its own colour, a window puts up its shape, and both build once home is ready.
        waiting = true
        held = state
        val page = this !is com.n4ssd.kairolauncher.settings.PanelActivity
        if (page) {
            // Set now: changing either once the colour is up blanks the window for a moment.
            window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
            bars()
            // Only once that colour is on screen, or home would show in front of it.
            onFirstDraw { if (waiting) seeThrough(true) }
        } else cover(state)
        awaitHome(android.os.SystemClock.uptimeMillis() + HOME_WAIT) {
            open(state, back)
            // The page fades in rather than popping up, and home stays under it until it is there; a window rises by
            // itself.
            if (page && hasRoot) {
                root.alpha = 0f
                root.animate().alpha(1f).setDuration(220).withEndAction { seeThrough(false) }.start()
            }
        }
    }

    /** The bar's wave and the badge's drop, once the page can be seen: never behind the lock screen. */
    private fun playSwap() {
        val bar = edge ?: return
        val from = swapFrom ?: return
        val locked = getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
        if (locked || isFinishing) return
        bar.play(
            screenColor(from),
            badge = { panel?.findViewWithTag(SCREEN_BADGE) },
            landed = {
                swapFrom = null
                panel?.findViewWithTag<LinearLayout>(SCREEN_BADGE)?.let { paintBadge(it, store.screen) }
            },
            button = { searchDrop?.button },
            turned = { searchDrop?.recolor(screenColor(store.screen), it) },
            hit = {
                plop().play(0, soundVolume("dropSound"))
                if (looks.on("dropBuzz")) root.tick()
            },
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Folding may lock the phone: the swap then plays once it is unlocked.
        if (hasFocus && swapFrom != null) playSwap()
    }

    private fun onFirstDraw(then: () -> Unit) {
        val decor = window.decorView
        decor.viewTreeObserver.addOnPreDrawListener(
            object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    // Two frames on: by then it has reached the screen.
                    decor.postDelayed({ if (!isDestroyed) then() }, 50)
                    return true
                }
            },
        )
    }

    /** Waiting for home to be loaded for this screen ([onCreate]): nothing is built yet. */
    internal var waiting = false
        private set

    /** What [onCreate] was given, kept in case the screen changes again while waiting. */
    private var held: android.os.Bundle? = null

    /** A result that came back while waiting. */
    private var late: (() -> Unit)? = null

    private fun screenOf(h: MainActivity) = runCatching { h.store.screen }.getOrNull()

    /** Home was last built for the other screen of a foldable. Not in split screen, where the two never agree. */
    private fun otherScreen(h: MainActivity) =
        // Before Android 11 a page can't turn see-through to have home loaded; a window already is.
        (android.os.Build.VERSION.SDK_INT >= 30 || this is com.n4ssd.kairolauncher.settings.PanelActivity) &&
            !isInMultiWindowMode && screenOf(h) != homeScreen()

    private fun awaitHome(until: Long, then: () -> Unit) {
        android.os.Handler(mainLooper).postDelayed(
            {
                if (isDestroyed || isFinishing) return@postDelayed
                val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
                val screen = h?.let(::screenOf)
                val ready = screen == homeScreen() && h?.hasRoot == true && h.root.isLaidOut
                if (!ready && android.os.SystemClock.uptimeMillis() < until) return@postDelayed awaitHome(until, then)
                // Too long: what home has, as before; with no home at all there is nothing to show.
                if (h == null || screen == null) return@postDelayed finish()
                store = h.store
                looks = h.looks
                recolor()
                waiting = false
                then()
                late?.invoke()
                late = null
            },
            16,
        )
    }

    /** The screen this was built for: saved, so the next build knows the phone was folded or unfolded meanwhile. */
    private var shownScreen: Screen? = null

    /** The screen these were shown for before that, until the badge has taken the new one's name. */
    internal var swapFrom: Screen? = null

    /** The drop's sound, loaded as soon as it may be wanted. */
    private var plopSound: KairoSound? = null

    internal fun plop() = plopSound ?: KairoSound(this, R.raw.drop).also { plopSound = it }

    override fun onDestroy() {
        plopSound?.release()
        plopSound = null
        super.onDestroy()
    }

    /** The search of the page showing; only settings home has one. */
    internal var searchDrop: SearchDrop? = null

    /** The bar down the left edge of the pages; a window has none. */
    private var edge: ScreenEdgeView? = null

    /** The badge's screen: the old one until the drop from the bar lands on it. */
    internal fun badgeScreen() = swapFrom ?: store.screen

    private fun open(state: android.os.Bundle?, back: SettingsSpot?) {
        shownScreen = store.screen
        swapFrom =
            state?.getString("screen")
                ?.let { name -> Screen.entries.firstOrNull { it.name == name } }
                ?.takeIf { it != store.screen && looks.on("screenWave") && android.animation.ValueAnimator.areAnimatorsEnabled() }
        // Loaded now, to be there when the first drop lands.
        if (swapFrom != null) plop()
        if (buildOwn(state)) return
        // This page again, under a window that was over it: the window fades this one now.
        com.n4ssd.kairolauncher.settings.PanelActivity.replaced(this)
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        applyOrientation()
        // The system bars and the keyboard pad the pages; the window's surface colour runs on under them. Dialogs dim
        // the whole window (root), bars included.
        pages =
            android.widget.FrameLayout(this).apply {
                // Pages pad themselves by the bars (showPage): the page can then run on under the navigation bar and
                // fade out there, as it does under the top bar.
                setOnApplyWindowInsetsListener { _, ins ->
                    insetTop = ins.systemWindowInsetTop
                    insetBottom = ins.systemWindowInsetBottom
                    ins
                }
            }
        root =
            android.widget.FrameLayout(this).apply {
                addView(pages)
                // The screen's own colour runs down the edge of every page: which screen these settings are for.
                val bar = ScreenEdgeView(context, screenColor(store.screen))
                swapFrom?.let { bar.hold(screenColor(it)) }
                edge = bar
                addView(bar, android.widget.FrameLayout.LayoutParams(-1, -1))
            }
        setContentView(root)
        bars()
        if (android.os.Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        showPage(
            state?.getString("page") ?: back?.page ?: intent.getStringExtra("page").orEmpty(),
            state?.getInt("scroll") ?: back?.scroll ?: 0,
            restoring = state != null || back != null,
            focus = if (state == null) intent.getStringExtra("focus") else null,
        )
        val openedName = if (state == null) intent.getStringExtra("opened") else state.getString("openedName")
        val openedFile = if (state == null) intent.getStringExtra("openedFile") else state.getString("openedFile")
        if (openedName != null && openedFile != null) openBackup(openedName, openedFile)
        // After the page's own fade, when it has one.
        if (swapFrom != null) root.postDelayed({ if (!isDestroyed) playSwap() }, 260)
    }

    /** The choices left open after a pick ([STAYS_OPEN]): the page is built again with them still open. */
    internal val openChoices = HashSet<String>()

    /** A panel was opened from this page ([panelRow]). */
    var reopened = false

    /**
     * A window over this page may show the real screen: from here on home stays drawn under the page, which still looks
     * the same until [fade] takes it away. Android 11 and later.
     */
    internal fun seeThrough(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 30 && !isDestroyed) setTranslucent(on)
    }

    /** How much of this page is left in front of home, 0 to 1 (only after [seeThrough]). */
    internal fun fade(left: Float) {
        window.decorView.alpha = left
    }

    /** What a window shows while home loads for the other screen, so that home is never what is seen. */
    protected open fun cover(state: android.os.Bundle?) {}

    /** A window of its own instead of the settings pages ([PanelActivity]). */
    protected open fun buildOwn(state: android.os.Bundle?) = false

    /** [c] was just saved ([applyChoice]). */
    open fun applied(c: Choice?) {}

    /**
     * A setting changed: home is built again when it shows unless [reload] says it reads the setting when used, and
     * this page now, in the new colours and where it was.
     */
    open fun changed(reload: Reload = Reload.REBUILD) {
        val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed } ?: return finish()
        if (reload == Reload.REBUILD) h.stale = true
        applyOrientation()
        recolor()
        bars()
        refresh()
    }

    open fun refresh(): Unit? = page?.let { showPage(it, restoringTo ?: scroll?.scrollY ?: 0, restoring = true) }

    /** Where the page being built is about to be scrolled to: until it is drawn, it still reads as at the top. */
    internal var restoringTo: Int? = null

    override fun onResume() {
        super.onResume()
        leavingForChild = false
        userLeft = false
        val h = MainActivity.running?.get()
        if (h == null || h.isDestroyed) {
            finish()
            return
        }
        if (waiting) return
        // Back from a panel, which may have changed the panels' own colours.
        val searching = panel?.findViewWithTag<EditText>("settingsSearch")?.visibility == View.VISIBLE
        if (reopened) {
            reopened = false
            recolor()
            bars()
            refresh()
        }
        // Back from the Android page that grants one: show its new state. (Not on the first resume: it was just built.)
        else if ((page == PERMISSIONS || (page == "" && !searching)) && panel?.isAttachedToWindow == true)
            refresh()
    }

    override fun startActivity(intent: Intent?, options: android.os.Bundle?) {
        leavingForChild = true
        try {
            super.startActivity(intent, options)
        } catch (t: Throwable) {
            leavingForChild = false
            throw t
        }
    }

    @Deprecated("Plain Activity result API is fine without androidx")
    override fun startActivityForResult(intent: Intent?, requestCode: Int, options: android.os.Bundle?) {
        leavingForChild = true
        try {
            super.startActivityForResult(intent, requestCode, options)
        } catch (t: Throwable) {
            leavingForChild = false
            throw t
        }
    }

    /** Marks an outgoing runtime permission request so full-screen OEM permission sheets don't finish Settings. */
    internal fun requestPermissionsSafely(permissions: Array<String>, requestCode: Int) {
        leavingForChild = true
        try {
            requestPermissions(permissions, requestCode)
        } catch (t: Throwable) {
            leavingForChild = false
            throw t
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!leavingForChild) userLeft = true
    }

    override fun onStop() {
        super.onStop()
        // Settings is excluded from Recents: when the user leaves via Home/Recents instead of opening a picker or
        // system sub-screen, finish it so its ViewRootImpl and view tree aren't retained alongside MainActivity.
        // Keep Settings alive if a dialog/sheet (ColorEditor, GroupEditor, StyleLink) is open so brief switches
        // (e.g. copying a hex color or style link) don't discard unsaved edits. Where it was is kept for the next
        // opening.
        if (userLeft && !leavingForChild && !isChangingConfigurations && dialogs.isEmpty()) {
            page?.let { spot = SettingsSpot(it, scroll?.scrollY ?: 0, leftAt.toMap(), System.currentTimeMillis()) }
            finish()
        }
    }

    override fun onSaveInstanceState(out: android.os.Bundle) {
        super.onSaveInstanceState(out)
        if (waiting) {
            held?.let(out::putAll)
            return
        }
        shownScreen?.let { out.putString("screen", it.name) }
        out.putBoolean("heroReduced", heroReduced)
        page?.let {
            out.putString("page", it)
            out.putInt("scroll", scroll?.scrollY ?: 0)
        }
        pendingBackup?.let { (name, file) ->
            out.putString("openedName", name)
            out.putString("openedFile", file)
        }
    }

    override fun handleBack() {
        if (waiting) return finish()
        (panel?.tag as? Runnable)?.run() ?: finish()
    }

    /** The page slides a little towards the side it will leave by, as it does when it closes. */
    override fun backPreview(progress: Float) {
        val p = panel ?: return
        // With the search open, Back only closes it: the page stays put.
        if (p.findViewWithTag<View>("settingsSearch")?.visibility == View.VISIBLE) return
        p.animate().cancel()
        val dir = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1
        p.translationX = 24 * dp * progress * dir
        p.alpha = 1f - 0.3f * progress
    }

    override fun backPreviewEnd(animated: Boolean) {
        val p = panel ?: return
        p.animate().cancel()
        if (animated) p.animate().translationX(0f).alpha(1f).setDuration(150).start()
        else {
            p.translationX = 0f
            p.alpha = 1f
        }
    }

    /**
     * A permission a setting needs was refused. Once Android stops asking (after the second refusal), the request
     * returns at once with nothing shown, so the switch looked dead: offer Kairo's App info, where it can be allowed.
     */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val perm = permissions.firstOrNull() ?: return
        if (
            grantResults.firstOrNull() != android.content.pm.PackageManager.PERMISSION_DENIED ||
                shouldShowRequestPermissionRationale(perm)
        )
            return
        dialog()
            .setMessage(R.string.permission_blocked)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.app_info) { _, _ ->
                runCatching {
                    startActivity(
                        Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", packageName, null),
                        ),
                    )
                }
            }
            .show()
    }

    /** After a restore, an import or a reset: home starts again from what was stored, and settings closes. */
    fun restartHome() {
        MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.recreate()
        finish()
    }

    @Deprecated("Plain Activity result API is fine without androidx")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (waiting) {
            late = { onActivityResult(requestCode, resultCode, data) }
            return
        }
        val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
        if (h == null) {
            finish()
            return
        }
        if (shortcutMade(requestCode, resultCode, data)) return
        val uri = data?.data?.takeIf { resultCode == RESULT_OK } ?: return
        when (requestCode) {
            MainActivity.REQ_BACKUP -> taskWindow(
                TaskWords(R.string.backup_running, R.string.backup_saved, R.string.backup_failed_title),
                work = {
                    val bytes = store.export(h.repo.apps.values.toList()).toByteArray()
                    val out =
                        contentResolver.openOutputStream(uri, "wt") ?: throw java.io.IOException("Could not open file")
                    out.use { it.write(bytes) }
                    // A provider that took the write and kept nothing leaves a file no restore can read (#167). Its
                    // size is -1 when the provider can't say; only a known 0 counts.
                    val size = runCatching { contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } }
                    if (size.getOrNull() == 0L) throw java.io.IOException(getString(R.string.backup_empty))
                    fileName(uri)
                },
            )
            MainActivity.REQ_RESTORE -> confirmRestoreFile(uri)
            MainActivity.REQ_BACKUP_FOLDER ->
                runCatching { store.setBackupFolder(uri) }
                    .onFailure { toast(R.string.backup_folder_failed) }
                    .onSuccess {
                        refresh()
                        // The copies go there now, so a folder that can't be written says so while the user is here.
                        Thread {
                            runCatching { if (!store.autoBackups[0].exists()) store.rotateAutoBackup() }
                            val ok = store.copyAutoBackupsToFolder()
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                toast(if (ok) R.string.backup_folder_saved else R.string.backup_folder_failed)
                                refresh()
                            }
                        }
                            .start()
                    }
            // The same review (and widget) steps as the first run, over home: settings closes onto them.
            MainActivity.REQ_DOC ->
                h.readForReview(uri)?.let {
                    h.showImport(it)
                    finish()
                }
        }
    }
}

/** [focus]: a setting's key (from a search); the page opens with that row centred and briefly highlighted. */
/** The colour that stands for a screen of a foldable: blue for the cover, green for the inner one. */
fun screenColor(screen: Screen) = if (screen == Screen.INNER) 0xFF4FD1B5.toInt() else 0xFF7B8CFF.toInt()

/** The screen these settings are for ("Cover screen", "Inner screen"), in its colour, in the bar beside the title. */
internal fun SettingsActivity.screenBadge(): View =
    LinearLayout(this).apply {
        tag = SCREEN_BADGE
        gravity = Gravity.CENTER_VERTICAL
        val h = (8 * dp).toInt()
        setPadding(h, (4 * dp).toInt(), h, (4 * dp).toInt())
        addView(View(context), LinearLayout.LayoutParams((8 * dp).toInt(), (8 * dp).toInt()).apply { marginEnd = (6 * dp).toInt() })
        addView(
            TextView(context).apply {
                maxLines = 1
                textSize = 11.5f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
        )
        paintBadge(this, badgeScreen())
    }

internal const val SCREEN_BADGE = "screenBadge"

/** Gives a [screenBadge] the name and colour of [screen]. */
internal fun SettingsActivity.paintBadge(badge: LinearLayout, screen: Screen) {
    val inner = screen == Screen.INNER
    val c = screenColor(screen)
    // On black, a deep face of the screen's colour and a pale ink.
    val face = if (!m3.night) c and 0xFFFFFF or 0x22000000 else (if (inner) 0xFF06261F else 0xFF0F1644).toInt()
    val ink = if (!m3.night) c else (if (inner) 0xFF9FEBDA else 0xFFAEB8FF).toInt()
    badge.background =
        android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = 40 * dp
            setColor(face)
            setStroke((1.5f * dp).toInt(), c)
        }
    badge.getChildAt(0).background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(c) }
    (badge.getChildAt(1) as TextView).apply {
        text = getString(if (inner) R.string.screen_inner else R.string.screen_cover).replaceFirstChar { it.uppercase() }
        setTextColor(ink)
    }
}

/** How long settings wait for home to be loaded for the other screen. */
private const val HOME_WAIT = 3000L

/** The row tag a page is being opened on, so a folded section holding it opens (see [foldablePanel]). */
private var focusing: String? = null

@Suppress("DEPRECATION")
fun SettingsActivity.showPage(page: String, scroll: Int = 0, restoring: Boolean = false, focus: String? = null) {
    // Dock, drawer, folders and Radar are a panel each; the panel's own lists (tabs, colours…) are pages.
    if (leftForPanel(page, focus)) return
    focusing = focus?.let { FOCUS_TARGET[it] ?: it }
    // Page to page, the old page stays until the new one covers it.
    val old = panel
    val backward = old != null && !restoring && depth(page) < depth(this.page!!)
    val samePage = old != null && page == this.page
    if (old != null && !restoring && !backward && !samePage) this.scroll?.let { leftAt[this.page!!] = it.scrollY }
    val list =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, (16 * dp).toInt())
        }
    var search: ((String) -> Unit)? = null
    when (page) {
        "" -> search = settingsHome(list)
        COLORS -> colorsPage(list, restoring)
        BACKUP -> backupPage(list)
        PERMISSIONS -> permissionsPage(list)
        TABS_GROUP -> tabsPage(list)
        DRAWER_FOLDERS -> foldersPage(list)
        else -> settingsCategory(page, list)
    }
    val maxW = (640 * dp).roundToInt()
    val container =
        object : android.widget.FrameLayout(this) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val mode = MeasureSpec.getMode(widthMeasureSpec)
                    val w = MeasureSpec.getSize(widthMeasureSpec)
                    val clamped =
                        if (mode != MeasureSpec.UNSPECIFIED && w > maxW) MeasureSpec.makeMeasureSpec(maxW, mode)
                        else widthMeasureSpec
                    super.onMeasure(clamped, heightMeasureSpec)
                }
            }
            .apply { addView(list, android.widget.FrameLayout.LayoutParams(-1, -2)) }
    // Told of each scroll through an override: the pinned preview owns the view's scroll listener.
    var onScrolled: (Int) -> Unit = {}
    val scrollView =
        object : ScrollView(this) {
            override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
                super.onScrollChanged(l, t, oldl, oldt)
                onScrolled(t)
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            addView(container, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL))
            // A page's live preview (the badges') has the pin button too: it stays under the bar, or scrolls with the page.
            attachStickyStage(this)
        }
    val title =
        text(
                getString(
                    when (page) {
                        "" -> R.string.settings
                        COLORS -> R.string.custom_colors
                        BACKUP -> R.string.backup_restore
                        PERMISSIONS -> R.string.permissions
                        else -> GROUP_TITLES.getValue(page)
                    },
                ),
                22f,
            )
            .apply {
                setPaddingRelative((8 * dp).toInt(), 0, 0, 0)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
    // Settings home: a round search button, floating at the bottom, turns the title into the search field.
    val field = search?.let { onQuery ->
        EditText(this).apply {
            tag = "settingsSearch"
            visibility = View.GONE
            hint = getString(R.string.settings_search)
            setSingleLine()
            textSize = 18f
            setTextColor(m3.onSurface)
            setHintTextColor(m3.onSurfaceVariant)
            background = null
            setPaddingRelative((8 * dp).toInt(), 0, 0, 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            addTextChangedListener(
                object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        onQuery(s.toString())
                        scrollView.scrollTo(0, 0)
                    }

                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                },
            )
        }
    }
    // Which screen these settings are for, beside the title; out of the way while the search field is open.
    val screenTag = screenBadge()
    val ime = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
    // Set below when the title can unfold: opening the search folds it away at once.
    var foldTitle: () -> Unit = {}
    var openSearch: () -> Unit = {}
    var closeSearch: () -> Unit = {}
    var searching: () -> Boolean = { false }
    val searchRest = searchGlass()
    val searchButton = field?.let { searchFab(searchRest) { openSearch() } }
    // What the search bar holds: the field, and the cross that closes it.
    val bar =
        field?.let { f ->
            LinearLayout(this).apply {
                visibility = View.INVISIBLE
                gravity = Gravity.CENTER_VERTICAL
                // The magnifier is the bar's own drawing, at its left end.
                setPaddingRelative((36 * dp).toInt(), 0, (2 * dp).toInt(), 0)
                addView(f, LinearLayout.LayoutParams(0, -1, 1f))
                addView(
                    iconButton("close", getString(R.string.cancel), m3.onSurface) { closeSearch() },
                    LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()),
                )
            }
        }
    // Back closes an open search before it leaves the page.
    val back = Runnable {
        if (searching()) closeSearch()
        else if (page == "" || page == intent.getStringExtra(ONE_PAGE)) finish() else PARENT[page].orEmpty().let { showPage(it, leftAt[it] ?: 0) }
    }
    // How far the title is unfolded (0 folded, 1 fully shown): see below, "Unfoldable title".
    var expandF = 0f
    var collapsedMax = 0
    // "Settings" stays at the left; the screen badge sits on the same line, in the middle of the bar.
    val header =
        android.widget.FrameLayout(this).apply {
            // A minimum, not a fixed height (see place): a large font scale would cut the title off.
            val left =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding((4 * dp).toInt(), 0, 0, 0)
                    addView(iconButton("back", getString(R.string.back), m3.onSurface) { back.run() })
                    addView(title, LinearLayout.LayoutParams(-2, -2))
                }
            addView(left, android.widget.FrameLayout.LayoutParams(-1, -1, Gravity.START or Gravity.CENTER_VERTICAL))
            addView(
                screenTag,
                android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER),
            )
            // The search bar takes the title's and the badge's place, beside Back.
            bar?.let {
                addView(
                    it,
                    android.widget.FrameLayout.LayoutParams(-1, (44 * dp).toInt(), Gravity.CENTER_VERTICAL).apply {
                        marginStart = (54 * dp).toInt()
                        marginEnd = (12 * dp).toInt()
                    },
                )
            }
            // The title gives way (and shortens with an ellipsis) rather than run under the badge in the middle.
            addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
                if (field?.visibility == View.VISIBLE) return@addOnLayoutChangeListener
                val room = (r - l) / 2 - screenTag.width / 2 - (8 * dp).toInt() - (56 * dp).toInt()
                val max = maxOf(room, (48 * dp).toInt())
                collapsedMax = max
                if (expandF == 0f && title.maxWidth != max) title.maxWidth = max
            }
        }
    // Unfoldable title: when the title is cut short ("Pa…"), a tap unfolds it in full while the badge glides to its
    // right and shrinks to its dot, so nothing overlaps; a second tap folds it back. Off in a right-to-left language.
    if (looks.on("titleExpand") && resources.configuration.layoutDirection != View.LAYOUT_DIRECTION_RTL) {
        val tagDot = (screenTag as android.view.ViewGroup).getChildAt(0)
        val tagText = screenTag.getChildAt(1) as TextView
        var captured = false
        var bw0 = 0f
        var textPart = 0f
        var tagTextW = 0
        var tl = 0f
        var anim: android.animation.ValueAnimator? = null
        var target = 0f
        val gap = 8 * dp
        fun apply(f: Float) {
            expandF = f
            val hw = header.width.toFloat()
            val fullW = title.paint.measureText(title.text.toString()) + title.paddingStart + title.paddingEnd + 2 * dp
            val bwEnd = bw0 - textPart
            val room = hw - tl - bwEnd - gap * 3
            val cap = maxOf(collapsedMax.toFloat(), minOf(fullW, room))
            title.maxWidth = (collapsedMax + (cap - collapsedMax) * f).toInt()
            tagText.maxWidth = ((1f - f) * tagTextW).toInt()
            tagText.alpha = (1f - f * 1.7f).coerceIn(0f, 1f)
            (tagDot.layoutParams as LinearLayout.LayoutParams).marginEnd = ((1f - f) * 6 * dp).toInt()
            tagDot.requestLayout()
            val bw = bw0 - f * textPart
            val left1 = tl + cap + gap
            val desired = (hw - bw0) / 2f + (left1 - (hw - bw0) / 2f) * f
            screenTag.translationX = desired - (hw - bw) / 2f
        }
        fun runTo(to: Float) {
            anim?.cancel()
            target = to
            val ms = when (looks.str("titleExpandSpeed")) { "fast" -> 180L; "slow" -> 450L; else -> 280L }
            anim =
                android.animation.ValueAnimator.ofFloat(expandF, to).apply {
                    duration = if (android.animation.ValueAnimator.areAnimatorsEnabled()) (ms * kotlin.math.abs(to - expandF)).toLong().coerceAtLeast(60L) else 0L
                    interpolator = android.view.animation.PathInterpolator(0.3f, 0.9f, 0.3f, 1f)
                    addUpdateListener { apply(it.animatedValue as Float) }
                    addListener(
                        object : android.animation.AnimatorListenerAdapter() {
                            override fun onAnimationEnd(a: android.animation.Animator) {
                                if (target == 0f) {
                                    apply(0f)
                                    title.maxWidth = collapsedMax
                                    captured = false
                                }
                            }
                        },
                    )
                    start()
                }
        }
        title.isClickable = true
        title.setOnClickListener {
            if (field?.visibility == View.VISIBLE) return@setOnClickListener
            val l = title.layout
            val cut = l != null && l.lineCount > 0 && l.getEllipsisCount(l.lineCount - 1) > 0
            if (expandF == 0f && target == 0f && !cut) return@setOnClickListener
            if (!captured) {
                bw0 = screenTag.width.toFloat()
                tagTextW = tagText.width
                textPart = tagText.width + 6 * dp
                tl = ((title.parent as View).left + title.left).toFloat()
                captured = true
            }
            runTo(if (target == 0f) 1f else 0f)
        }
        foldTitle = {
            anim?.cancel()
            if (captured) {
                target = 0f
                apply(0f)
                title.maxWidth = collapsedMax
                captured = false
            }
            screenTag.translationX = 0f
            tagText.alpha = 1f
        }
    }
    val fade = looks.on("barFade")
    var soft: EdgeSoft? = null
    val panel: android.view.ViewGroup =
        if (!fade)
            android.widget.FrameLayout(this).apply {
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(header, LinearLayout.LayoutParams(-1, -2))
                        addView(scrollView, LinearLayout.LayoutParams(-1, 0, 1f))
                    },
                    android.widget.FrameLayout.LayoutParams(-1, -1),
                )
            }
        else
            android.widget.FrameLayout(this).apply {
                // The page runs under the bar, soft at both edges: nothing is laid over it.
                scrollView.clipToPadding = false
                // Home's mark stands higher than the page, beside the bar's title.
                scrollView.clipChildren = false
                container.clipChildren = false
                list.clipChildren = false
                list.clipToPadding = false
                val edges = EdgeSoft(context, scrollView, list, looks.int("barFadeAlpha") / 100f)
                soft = edges
                header.addOnLayoutChangeListener { _, _, t, _, b, _, _, _, _ ->
                    if (scrollView.paddingTop != b - t) scrollView.setPadding(0, b - t, 0, scrollView.paddingBottom)
                    edges.head = b - t
                }
                addView(edges, android.widget.FrameLayout.LayoutParams(-1, -1))
                addView(header, android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            }
    // The drop is 44 dp; its button is wider all round, for the finger and its glow.
    val halo = (6 * dp).toInt()
    val fabParams =
        android.widget.FrameLayout.LayoutParams((44 * dp).toInt() + 2 * halo, (44 * dp).toInt() + 2 * halo, Gravity.END or Gravity.BOTTOM)
            .apply { marginEnd = (24 * dp).toInt() - halo }
    searchButton?.let {
        panel.addView(it, fabParams)
        // The last row scrolls clear of the button.
        list.setPadding(0, 0, 0, (80 * dp).toInt())
    }
    var drop: SearchDrop? = null
    // The hero's mark, when it stands where the bar comes: it gives way with the heading.
    var covered: View? = null
    if (searchButton != null && bar != null && field != null) {
        val motion =
            SearchDrop(panel as android.widget.FrameLayout, searchButton, searchRest, halo, bar, { searchGlass() }) { gone ->
                title.alpha = 1 - gone
                title.translationX = -14 * dp * gone
                screenTag.alpha = 1 - gone
                screenTag.scaleX = 1 - 0.3f * gone
                screenTag.scaleY = 1 - 0.3f * gone
                covered?.alpha = 1 - gone
            }
        drop = motion
        searching = { motion.open }
        openSearch = {
            foldTitle()
            if (!motion.open) {
                val mark = panel.findViewWithTag<View>("heroMark")
                val at = IntArray(2)
                val under = IntArray(2)
                mark?.getLocationInWindow(at)
                bar.getLocationInWindow(under)
                covered = mark?.takeIf { at[1] < under[1] + bar.height && at[1] + it.height > under[1] }
            }
            field.visibility = View.VISIBLE
            bar.alpha = 0f
            motion.show()
            // What it holds comes once the drop has spread.
            bar.animate().alpha(1f).setStartDelay(380).setDuration(160).start()
            field.requestFocus()
            ime.showSoftInput(field, 0)
        }
        closeSearch = {
            ime.hideSoftInputFromWindow(field.windowToken, 0)
            bar.animate().cancel()
            bar.alpha = 0f
            if (field.text.isNotEmpty()) {
                field.setText("")
                list.alpha = 0f
                list.animate().alpha(1f).setDuration(260).start()
            }
            field.clearFocus()
            motion.hide {
                field.visibility = View.GONE
                bar.visibility = View.INVISIBLE
            }
        }
    }
    searchDrop = drop
    // [bar] is the navigation bar alone: the button never rides the keyboard, or its drop would land short of it.
    fun place(top: Int, bottom: Int, bar: Int) {
        fabParams.bottomMargin = (23 * dp).toInt() - halo + if (fade) bar else 0
        searchButton?.requestLayout()
        // Soft edges run the whole screen: the bar itself runs up under the status bar.
        panel.setPadding(0, if (fade) 0 else top, 0, if (fade) 0 else bottom)
        header.setPadding(0, if (fade) top else 0, 0, 0)
        header.minimumHeight = (64 * dp).toInt() + if (fade) top else 0
        if (fade) scrollView.setPadding(0, scrollView.paddingTop, 0, bottom)
    }
    @Suppress("DEPRECATION")
    place(insetTop, insetBottom, window.decorView.rootWindowInsets?.stableInsetBottom ?: insetBottom)
    var keyboard = false
    panel.setOnApplyWindowInsetsListener { _, ins ->
        @Suppress("DEPRECATION")
        place(ins.systemWindowInsetTop, ins.systemWindowInsetBottom, ins.stableInsetBottom)
        // The keyboard put away with nothing typed, by Back most often: the search goes with it.
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val up = ins.isVisible(android.view.WindowInsets.Type.ime())
            if (keyboard && !up && drop?.open == true && field?.text?.isEmpty() == true) closeSearch()
            keyboard = up
        }
        ins
    }
    window.navigationBarColor = if (fade || m3.sunk) android.graphics.Color.TRANSPARENT else m3.surface
    // Below Android 11 the page does not run under the status bar: it keeps the surface colour.
    window.statusBarColor =
        if ((fade || m3.sunk) && android.os.Build.VERSION.SDK_INT >= 30) android.graphics.Color.TRANSPARENT else m3.surface
    // No shade of the system's own under the navigation buttons.
    if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    // The ground the mark is sunk in; a background of the user's own has a halo of the accent instead.
    val glow: Drawable = if (m3.sunk) markGround() else pageGlow()
    panel.background = glow
    // The halo belongs to the top of the page and scrolls away with it.
    onScrolled = { y ->
        (glow as Scrolling).shift = y.toFloat()
        soft?.moved()
    }
    panel.isClickable = true
    panel.tag = back
    // Drop any previous pages still fading out so rapid navigation never leaks view trees in pages.
    for (i in pages.childCount - 1 downTo 0) {
        val child = pages.getChildAt(i)
        if (child !== old) {
            child.animate().cancel()
            pages.removeViewAt(i)
        }
    }
    pageMotion?.cancel()
    pageMotion = null
    old?.animate()?.cancel()
    // Back: the parent page goes under the current one, which slides away to uncover it.
    pages.addView(panel, if (old == null) 0 else pages.indexOfChild(old) + if (backward) 0 else 1)
    this.panel = panel
    this.page = page
    this.scroll = scrollView
    restoringTo = scroll.takeIf { it > 0 && focus == null }
    // Before the first frame, not after it (post): drawn once at the top, a rebuilt page flashed other rows.
    if (scroll > 0 || focus != null)
        scrollView.viewTreeObserver.addOnPreDrawListener(
            object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    scrollView.viewTreeObserver.removeOnPreDrawListener(this)
                    restoringTo = null
                    val target = focus?.let { FOCUS_TARGET[it] ?: it }
                    val row = target?.let { list.findViewWithTag<View>(it) }
                    if (row == null) scrollView.scrollTo(0, scroll)
                    else {
                        val r = android.graphics.Rect().also(row::getDrawingRect)
                        list.offsetDescendantRectToMyCoords(row, r)
                        scrollView.scrollTo(0, r.centerY() - scrollView.height / 2)
                        // As Android's settings: the found row lights up, then fades.
                        val lit = (row as? android.widget.FrameLayout)?.getChildAt(0) ?: row
                        lit.background?.setHotspot(lit.width / 2f, lit.height / 2f)
                        lit.isPressed = true
                        lit.postDelayed({ lit.isPressed = false }, 700)
                    }
                    return true
                }
            },
        )
    // Pages slide; Android's "Remove animations" turns this off along with the system's own transitions.
    // From the end side, mirrored in a right-to-left language.
    val side = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1f else 1f
    when {
        // The first page comes with the screen, in the system's own animation.
        old == null -> {}
        // A setting changed, or the page is refreshed: at once.
        restoring || samePage -> pages.removeView(old)
        // Depth: the page on top is opaque and slides over the other, which steps back (smaller, dimmed) and never fades.
        else -> slidePages(pages, top = if (backward) old else panel, under = if (backward) panel else old, forward = !backward, dp = dp, side = side)
    }
}

/** Held between two taps: a page tapped through quickly carries on from where it is. */
private var pageMotion: android.animation.ValueAnimator? = null

private const val DEPTH_SCALE = 0.06f
private const val DEPTH_DIM = 0.45f

private fun slidePages(pages: android.view.ViewGroup, top: View, under: View, forward: Boolean, dp: Float, side: Float) {
    val drawer = android.view.animation.PathInterpolator(0.32f, 0.72f, 0f, 1f)
    val drift = -28 * dp * side
    val width = pages.width.toFloat().coerceAtLeast(1f)
    // From where they are now, so a quick second tap does not jump.
    val topX = top.translationX
    val underX = under.translationX
    for (v in arrayOf(top, under)) {
        v.scaleX = 1f
        v.scaleY = 1f
        v.foreground = null
    }
    val dim = android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK).also { it.alpha = 0 }
    under.foreground = dim
    top.outlineProvider = android.view.ViewOutlineProvider.BOUNDS
    top.elevation = 16 * dp
    top.alpha = 1f
    if (forward) top.translationX = width * side
    else {
        under.translationX = drift
        under.scaleX = 1 - DEPTH_SCALE
        under.scaleY = 1 - DEPTH_SCALE
        dim.alpha = (255 * DEPTH_DIM).toInt()
    }
    val gone = if (forward) under else top
    val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
        duration = if (forward) 400 else 360
        interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener {
            val e = drawer.getInterpolation(it.animatedFraction)
            // "depth": 0 = the page lies flat, 1 = it has stepped back.
            val depth = if (forward) e else 1 - e
            if (forward) {
                top.translationX = width * side * (1 - e)
                under.translationX = underX + (drift - underX) * e
            } else {
                top.translationX = topX + (width * side - topX) * e
                under.translationX = drift * (1 - e)
            }
            under.scaleX = 1 - DEPTH_SCALE * depth
            under.scaleY = under.scaleX
            dim.alpha = (255 * DEPTH_DIM * depth).toInt()
        }
        addListener(
            object : android.animation.AnimatorListenerAdapter() {
                var cancelled = false

                override fun onAnimationCancel(a: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (cancelled) return
                    pages.removeView(gone)
                    for (v in arrayOf(top, under)) {
                        v.translationX = 0f
                        v.scaleX = 1f
                        v.scaleY = 1f
                        v.foreground = null
                        v.elevation = 0f
                        v.alpha = 1f
                    }
                }
            },
        )
    }
    pageMotion = anim
    anim.start()
}

/** Builds the settings home into [page]; returns the search: given a query, its matches replace the page. */
private fun SettingsActivity.settingsHome(page: LinearLayout): (String) -> Unit {
    val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val list =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // The mark in the hero stands above it: nothing on the way down may cut it.
            clipChildren = false
        }
    list.addView(hero())
    page.addView(results)
    page.addView(list)
    val search = { q: String ->
        results.removeAllViews()
        list.visibility = if (q.isBlank()) View.VISIBLE else View.GONE
        if (q.isNotBlank()) {
            val iconPack = Choice(LOOK, "iconPack", R.string.set_iconPack, "", listOf(""))
            val words = q.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val hits =
                (listOf(iconPack) + LOOKS + PAGE_CHOICES).filter { c ->
                    c.group in GROUP_TITLES &&
                        shows(c) &&
                        run {
                            val haystack =
                                listOf(c.title, c.info, GROUP_TITLES.getValue(c.group))
                                    .filter { it != 0 }
                                    .joinToString(" ") { getString(it) }
                            words.all { w -> haystack.contains(w, ignoreCase = true) }
                        }
                }
            if (hits.isEmpty())
                results.addView(
                    text(getString(R.string.settings_no_match), 15f, m3.onSurfaceVariant).apply {
                        gravity = Gravity.CENTER
                        setPadding(0, (32 * dp).toInt(), 0, 0)
                    },
                )
            else
                panel(
                    results,
                    null,
                    hits.map { c ->
                        listItem(null, getString(c.title), getString(windowTitle(c.key) ?: GROUP_TITLES.getValue(c.group))) { v ->
                            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                                .hideSoftInputFromWindow(v.windowToken, 0)
                            showPage(c.group, focus = c.key)
                        }
                    },
                )
        }
    }
    fun category(name: String) =
        CATEGORY_INFO.getValue(name).let { c ->
            val night = if (m3.night) NIGHT_TINTS[c.tint] else null
            listItem(
                symbol(c.icon, night?.ink ?: blend(c.tint, m3.onSurface, 0.55f)),
                getString(GROUP_TITLES.getValue(name)),
                getString(c.info),
                tonalIcon = true,
                tint = c.tint,
                tile = night?.tile,
            ) {
                showPage(name)
            }
        }
    // The windows of "how it looks", tinted as their group.
    fun window(target: String): View {
        val night = if (m3.night) NIGHT_TINTS[TINT_STYLE] else null
        return panelRow(target, TINT_STYLE, night?.ink ?: blend(TINT_STYLE, m3.onSurface, 0.55f), night?.tile)
    }
    val style = listOf(PANEL_APPICONS, PANEL_THEME, PANEL_ANIM, PANEL_MENU)
    if (looks.on("homeGroups")) {
        // By theme: where things sit, how they look, how they react.
        fun ink(tint: Int) = NIGHT_TINTS[tint]?.label?.takeIf { m3.night } ?: legendInk()
        panel(list, getString(R.string.theme_home), listOf(HOME, DRAWER, FOLDERS).map(::category), ink(TINT_SCREEN))
        panel(list, getString(R.string.theme_style), style.map(::window) + window(PANEL_BADGES) + category(NOW), ink(TINT_STYLE))
        panel(list, getString(R.string.theme_behaviour), listOf(GESTURES, SEARCH_GROUP).map(::category), ink(TINT_GESTURES))
    } else
        panel(
            list,
            getString(R.string.settings),
            listOf(HOME, DRAWER, FOLDERS).map(::category) + style.map(::window) +
                listOf(SEARCH_GROUP, GESTURES, NOW).map(::category) + window(PANEL_BADGES),
        )
    panel(
        list,
        getString(R.string.panel_launcher),
        listOf(
            listItem(
                symbol("globe", m3.onSurfaceVariant),
                getString(R.string.language),
                L10n.currentLanguageTag(this)?.let(L10n::nativeLanguageName) ?: getString(R.string.language_system),
                tonalIcon = true,
                tint = m3.onSurfaceVariant,
            ) {
                pickLanguage()
            },
            panelRow(PANEL_SOUND, m3.onSurfaceVariant, m3.onSurfaceVariant),
            panelRow(PANEL_BAR, m3.onSurfaceVariant, m3.onSurfaceVariant),
            listItem(
                symbol("floppy", m3.onSurfaceVariant),
                getString(R.string.backup_restore),
                getString(R.string.backup_restore_info),
                tonalIcon = true,
                tint = m3.onSurfaceVariant,
            ) {
                showPage(BACKUP)
            },
            listItem(
                symbol("shield", m3.onSurfaceVariant),
                getString(R.string.permissions),
                getString(R.string.permissions_info),
                tonalIcon = true,
                tint = m3.onSurfaceVariant,
            ) {
                showPage(PERMISSIONS)
            },
            listItem(
                symbol("homecheck", m3.onSurfaceVariant),
                getString(R.string.default_home),
                getString(
                    if (runCatching { home.launcherApps.hasShortcutHostPermission() }.getOrDefault(false))
                        R.string.default_home_is
                    else R.string.default_home_info,
                ),
                tonalIcon = true,
                tint = m3.onSurfaceVariant,
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                    .onFailure { toast(R.string.no_app_handles) }
            },
            listItem(symbol("refresh", m3.onSurfaceVariant), getString(R.string.restart), null, tonalIcon = true, tint = m3.onSurfaceVariant) {
                restartHome()
            },
            listItem(symbol("info", m3.onSurfaceVariant), getString(R.string.about), null, tonalIcon = true, tint = m3.onSurfaceVariant) {
                dialog()
                    .setTitle(R.string.app_name)
                    .setIcon(glassMark(32))
                    .setMessage(R.string.about_text)
                    .setNeutralButton(R.string.privacy_policy) { _, _ -> showPrivacyPolicy() }
                    .setPositiveButton(R.string.ok, null)
                    .show()
            },
        ),
    )
    return search
}

private fun SettingsActivity.pickLanguage() {
    val tags = L10n.availableLanguages(resources)
    val current = L10n.currentLanguageTag(this)
    val selected = if (current == null) 0 else (L10n.matchLanguageIndex(current, tags) + 1).coerceAtLeast(0)
    val labels = (listOf(getString(R.string.language_system)) + tags.map(L10n::nativeLanguageName)).toTypedArray()
    sheet()
        .setTitle(R.string.language)
        .setSingleChoiceItems(labels, selected) { d, which ->
            d.dismiss()
            val next = if (which == 0) null else tags[which - 1]
            if (next == current) return@setSingleChoiceItems
            L10n.setLanguage(this, next)
            if (android.os.Build.VERSION.SDK_INT < 33) {
                MainActivity.running?.get()?.takeUnless { it.isDestroyed }?.recreate()
                recreate()
            }
        }
        .show()
}

private val SettingsActivity.versionName
    get() = packageManager.getPackageInfo(packageName, 0).versionName

/** The settings search: a round drop of glass in the screen's colour. */
private fun SettingsActivity.searchFab(glass: GlassDrop, onClick: () -> Unit): View {
    val inset = (6 * dp).toInt()
    val oval = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.WHITE) }
    return View(this).apply {
        contentDescription = getString(R.string.settings_search)
        background =
            RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x1FFFFFFF),
                android.graphics.drawable.InsetDrawable(glass as Drawable, inset),
                android.graphics.drawable.InsetDrawable(oval, inset),
            )
        // Its own motion is the drop's.
        PressDrop.skip(this)
        setOnClickListener { onClick() }
    }
}

/** The search button's and bar's glass, in the colour of the screen being set: after a fold, the old one until its drop. */
private fun SettingsActivity.searchGlass() = GlassDrop(screenColor(badgeScreen()), m3.night, dp, symbol("search", android.graphics.Color.WHITE, 22f))

/** Each row on its own card of frosted glass, under the section's tracked legend. */
fun SettingsActivity.panel(list: LinearLayout, title: String?, rows: List<View>, ink: Int = legendInk()) {
    if (title != null)
        list.addView(
            legend(title, 11f, ink).apply {
                letterSpacing = 0.12f
                setPaddingRelative((32 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
            },
        )
    list.addView(
        cards(rows),
        LinearLayout.LayoutParams(-1, -2).apply {
            setMargins((16 * dp).toInt(), if (title == null) (8 * dp).toInt() else 0, (16 * dp).toInt(), 0)
        },
    )
}

/** The settings' ground on the user's own background: that colour, with a halo of the accent in its top right corner. */
private fun SettingsActivity.pageGlow(): PageGlow {
    // On a dark surface the accent is deepened into a coloured light: pale accents would only grey it.
    val halo =
        if (onColor(m3.surface) != android.graphics.Color.WHITE) blend(m3.surface, m3.primary, 0.35f)
        else {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(m3.primary, it) }
            hsv[1] = hsv[1].coerceAtLeast(if (hsv[1] < 0.05f) 0f else 0.45f)
            hsv[2] = 0.42f
            android.graphics.Color.HSVToColor(hsv)
        }
    return PageGlow(intArrayOf(halo, blend(halo, m3.surface, 0.55f), m3.surface), 460 * dp)
}

/** A radial halo centred near the top right corner, moved up by [shift] as the page scrolls. */
private class PageGlow(private val colors: IntArray, private val radius: Float) : Drawable(), Scrolling {
    override var shift = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }
    private val paint = android.graphics.Paint(android.graphics.Paint.DITHER_FLAG)
    private val move = android.graphics.Matrix()
    private var shader: android.graphics.RadialGradient? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        shader =
            android.graphics.RadialGradient(
                bounds.width() * 0.9f,
                bounds.height() * 0.08f,
                radius,
                colors,
                null,
                android.graphics.Shader.TileMode.CLAMP,
            )
        paint.shader = shader
    }

    override fun draw(canvas: android.graphics.Canvas) {
        move.setTranslate(0f, -shift)
        shader?.setLocalMatrix(move)
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: android.graphics.ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
}

/** The ink of a legend: the accent, lightened toward the text so it reads on every theme. */
internal fun SettingsActivity.legendInk() = blend(m3.primary, m3.onSurface, 0.3f)

/**
 * The top of settings: the name and version beside the launcher's icon, then a glass card summing up the screen being
 * edited, with a miniature of its grid and its pages.
 */
private fun SettingsActivity.hero(): View {
    val inner = store.screen == Screen.INNER
    val cols = (looks.str("cols").toIntOrNull() ?: 5).coerceIn(2, 12)
    val rows = (looks.str("rows").toIntOrNull() ?: 6).coerceIn(2, 12)
    val pages = home.pageLayout.pages
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding((24 * dp).toInt(), (8 * dp).toInt(), (24 * dp).toInt(), (4 * dp).toInt())
        clipChildren = false
        clipToPadding = false
        // The mark rises into the bar's free corner, which only a page running under the bar lets show.
        val lift = if (looks.on("barFade")) (37 * dp).toInt() else 0
        val mark = (76 * dp).toInt()
        addView(
            LinearLayout(context).apply {
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(text(getString(R.string.version, versionName), 12f, m3.onSurfaceVariant))
                        addView(
                            text(getString(R.string.app_name), 34f).apply {
                                typeface =
                                    android.graphics.Typeface.create(
                                        "sans-serif-light",
                                        android.graphics.Typeface.NORMAL,
                                    )
                                letterSpacing = -0.02f
                            },
                        )
                    },
                    LinearLayout.LayoutParams(0, -2, 1f).apply {
                        gravity = Gravity.BOTTOM
                        bottomMargin = (8 * dp).toInt()
                    },
                )
                // The mark sunk in its plate; three taps break it and start the secret.
                addView(
                    LogoView(context, markEmblem(framed = true), { soundVolume("markSound") }) { SecretMode.start(this@hero) }
                        .apply {
                            tag = "heroMark"
                            // Where and how big it was put, for this screen.
                            translationX = looks.int("markX") * dp
                            translationY = looks.int("markY") * dp
                            scaleX = looks.int("markSize") / 100f
                            scaleY = scaleX
                        },
                    // The picture holds the soft edge round the plate: it runs past the row, which keeps the plate's height.
                    LinearLayout.LayoutParams((84 * dp).toInt(), (84 * dp).toInt()).apply {
                        marginEnd = (35 * dp).toInt()
                        topMargin = (-4 * dp).toInt()
                    },
                )
            },
            LinearLayout.LayoutParams(-1, mark + lift).apply { topMargin = -lift },
        )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = pageCard(CARD_RADIUS * dp, m3.primary)
                setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
                val preview = HeroPreview(this@hero, cols, rows, pages)
                // Which screen is being set up, and the button that reduces the preview.
                addView(
                    LinearLayout(context).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(
                            text(
                                "●  " + getString(R.string.screen_editing, getString(if (inner) R.string.screen_inner else R.string.screen_cover)),
                                12f,
                                legendInk(),
                            ),
                            LinearLayout.LayoutParams(0, -2, 1f),
                        )
                        addView(
                            DropButton(context, m3.onSurface, preview.reduced) { preview.toggle() }.apply {
                                contentDescription = getString(R.string.preview_reduce)
                            },
                        )
                        clipChildren = false
                    },
                    LinearLayout.LayoutParams(-1, -2).apply {
                        topMargin = (-10 * dp).toInt()
                        marginEnd = (-10 * dp).toInt()
                        bottomMargin = (-10 * dp).toInt()
                    },
                )
                addView(
                    text(
                        getString(
                            R.string.hero_summary,
                            cols,
                            rows,
                            resources.getQuantityString(R.plurals.hero_pages, pages, pages),
                        ),
                        16f,
                    ).apply { setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt()) },
                )
                addView(preview, LinearLayout.LayoutParams(-1, -2))
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * dp).toInt() },
        )
    }
}

/** Android 17 ignores `icon_blacklist`'s `clock` token, so Hide the status bar clock is hidden on API 37+. */
private fun SettingsActivity.shows(c: Choice) = c.key != "hideClock" || android.os.Build.VERSION.SDK_INT < 37

internal fun SettingsActivity.settingsCategory(
    group: String,
    list: LinearLayout,
    only: Set<Int>? = null,
    keys: List<String>? = null,
) {
    val choices = LOOKS.filter { it.group == group && shows(it) }
    fun pickNamed(c: Choice) {
        val names = c.values.indices.map { choiceName(c, it) }
        val checked = c.values.indexOf(looks[c])
        val onPick =
            android.content.DialogInterface.OnClickListener { d, j ->
                d.dismiss()
                applyChoice(c, c.values[j])
                changed(c.reload)
            }
        sheet()
            .setTitle(c.title)
            .setSingleChoiceItems(names.toTypedArray(), checked, onPick)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
    fun pick(c: Choice) =
        when {
            // Any colour, in the same sheet as the other part colours (also listed on the Custom colours page).
            c.key == "bubbleColor" ->
                pickColor(c) {
                    applyChoice(c, it)
                    changed(c.reload)
                }
            else -> pickNamed(c)
        }
    fun row(c: Choice): View =
        when {
            c.values.toSet() == setOf("on", "off") -> {
                if (c.key in listOf("dockOverlay", "dockInfinite") && !looks.dockOn) {
                    sheetToggle(
                        getString(c.title),
                        getString(R.string.dock_off_unused),
                        checked = looks[c] == "on",
                        enabled = false,
                    ) {}
                } else if (c.key == "dockInfinite" && looks.dockPages < 2) {
                    sheetToggle(
                        getString(c.title),
                        getString(R.string.dock_infinite_single_page),
                        checked = looks[c] == "on",
                        enabled = false,
                    ) {}
                } else {
                    val toggle = Toggle(this, looks[c] == "on")
                    listItem(
                            null,
                            getString(c.title),
                            if (c.info != 0) getString(c.info) else null,
                            trailing = toggle,
                        ) {
                            toggle.checked = !toggle.checked
                            applyChoice(c, if (toggle.checked) "on" else "off")
                            if (c.key == "dock" || c.key == "webSearch") refresh()
                        }
                        .apply { readAsSwitch(toggle) }
                }
            }
            c.action -> gestureActionRow(c)
            inlineChoice(c) -> inlineMenuRow(c)
            else -> listItem(null, getString(c.title), valueName(c), trailing = swatch(c)) { pick(c) }
        }.apply { tag = c.key }
    val byKey = choices.associateBy { it.key }
    fun link(key: String): View? =
        when (key) {
            // One row for each panel (Panels.kt)
            "cols+rows+subgrid+pageMargin+iconSize+labels+labelSize+labelColor+labelFont+labelLines+labelShadow" ->
                panelRow(PANEL_ICONS)
            "searchBar+searchStyle+searchIcons+searchColor+searchBeam" ->
                panelRow(PANEL_SEARCH)
            "@pages+@defaultPage+indicator+indicatorColor+scrollEffect+wallpaperScroll+infiniteScroll" ->
                panelRow(PANEL_HOME_PAGES)
            "widgetRadius+widgetPadding+widgetOverlap+widgetPopular+glanceStyle" -> panelRow(PANEL_WIDGETS)
            "autoAdd+lockLayout+orientation" -> panelRow(PANEL_BEHAVIOR)
            // Consolidated Home screen rows (HomeSheets.kt)
            "@screen" -> homeScreenRow()
            "@pages" -> homePagesRow().apply { tag = "pages" }
            "@defaultPage" -> homeDefaultPageRow().apply { tag = "defaultPage" }
            "indicator+indicatorColor" -> homeIndicatorRow()
            "scrollEffect" -> homeTransitionRow()
            "wallpaperScroll" -> homeWallpaperScrollRow()
            "widgetRadius+widgetPadding+widgetOverlap" -> homeWidgetFrameRow()
            "statusBar+darkStatusIcons+hideClock" -> homeStatusBarRow()
            "orientation" -> homeOrientationRow()
            "@dock" ->
                listItem(
                    symbol("dock", m3.onPrimaryContainer),
                    getString(R.string.group_dock),
                    getString(R.string.cat_dock),
                    tonalIcon = true,
                ) {
                    showPage(DOCK_GROUP)
                }
            "dockAfterLaunch" -> dockAfterLaunchRow()
            // Consolidated App drawer rows (DrawerSheets.kt)
            "drawerSort" -> drawerSortRow()
            "frequent" -> drawerFrequentRow()
            "fastScroll" -> drawerFastScrollRow()
            // Rows of the windows that open a sheet (PopupSheets.kt, LookSheets.kt)
            "popupStyle" -> popupStyleRow()
            "popupItems" -> popupItemsRow()
            "wiggle" -> lookWiggleRow()
            // Consolidated Search & Gestures rows (SearchNowSheets.kt, GestureSheets.kt)
            "searchEngine" -> searchEngineRow()
            "homeFirst" -> homeFirstRow()
            "@hidden" ->
                listItem(
                    symbol("hide", m3.onPrimaryContainer),
                    getString(R.string.hidden_apps),
                    getString(R.string.hidden_apps_info),
                    tonalIcon = true,
                ) {
                    hideAppsMenu()
                }
            "@tabs" -> tabsLink()
            "@folders" -> foldersLink()
            "@colors" -> colorsLink()
            else -> byKey[key]?.let(::row)
        }?.apply {
            if (tag == null) tag = key
            wear(this, key.substringBefore('+').removePrefix("@"))
        }
    // A panel asks for single rows.
    if (keys != null) return keys.mapNotNull(::link).forEach(list::addView)
    val sections = SECTIONS[group] ?: return panel(list, null, choices.map(::row))
    // The home screen is one short list: each row is a window or a setting of its own.
    if (group == HOME) return panel(list, null, sections.single().second.mapNotNull(::link))
    for ((title, keys) in sections) if (only == null || title in only) keys
        .mapNotNull(::link)
        .takeIf { it.isNotEmpty() }
        ?.let { foldablePanel(list, group, title, it) }
}

/** Whether [c] is a short plain list of named choices, which unfolds in place (the rest keep their sheet). */
private fun inlineChoice(c: Choice) =
    c.values.size in 2..40 &&
        !c.action &&
        !c.isSchedule &&
        c.values.none { it.startsWith("#") } &&
        c.key !in listOf("bubbleColor", "shape")

/** Closing animations are picked one after the other and tried with the eye: their choices stay open. */
private val STAYS_OPEN = setOf("folderClose", "folderCloseSpeed", "folderCloseEnd")

/**
 * A choice that unfolds in place: the row, then its options sliding out under it (the rows below move down), the
 * chosen one marked. A pick saves and closes it again, but for [STAYS_OPEN]. Shown as cards (with live previews for the
 * folder closing animations), chips (a few short names) or a list.
 */
private fun SettingsActivity.inlineMenuRow(c: Choice): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val chevron = ImageView(this).apply { setImageDrawable(symbol("down", m3.onSurfaceVariant)) }
    val head = listItem(null, getString(c.title), valueName(c), trailing = chevron) {}
    val summary = ((head as LinearLayout).getChildAt(0) as LinearLayout).getChildAt(1) as TextView
    val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val wrap = FrameLayout(this).apply { addView(body) }
    wrap.layoutParams = LinearLayout.LayoutParams(-1, 0)
    wrap.visibility = View.GONE
    var open = false
    var anim: android.animation.ValueAnimator? = null
    var fill: () -> Unit = {}
    val previews = mutableListOf<android.animation.Animator>()
    fun run(to: Boolean, then: (() -> Unit)? = null) {
        open = to
        if (to) previews.forEach { if (!it.isStarted) it.start() } else previews.forEach { it.cancel() }
        anim?.cancel()
        val width = (box.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
        body.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val full = body.measuredHeight
        val from = wrap.layoutParams.height.let { if (it == -2) full else it.coerceAtLeast(0) }
        val target = if (to) full else 0
        if (to) wrap.visibility = View.VISIBLE
        fun set(h: Int) {
            wrap.layoutParams = wrap.layoutParams.apply { height = h }
            chevron.rotation = 180f * h / full.coerceAtLeast(1)
        }
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            set(target)
            if (!to) wrap.visibility = View.GONE
            then?.invoke()
            return
        }
        anim =
            android.animation.ValueAnimator.ofInt(from, target).apply {
                duration = 240
                interpolator = android.view.animation.PathInterpolator(0.3f, 0.9f, 0.3f, 1f)
                addUpdateListener { set(it.animatedValue as Int) }
                addListener(
                    object : android.animation.AnimatorListenerAdapter() {
                        private var cancelled = false
                        override fun onAnimationCancel(a: android.animation.Animator) {
                            cancelled = true
                        }
                        override fun onAnimationEnd(a: android.animation.Animator) {
                            if (cancelled) return
                            if (!to) wrap.visibility = View.GONE
                            then?.invoke()
                        }
                    },
                )
                start()
            }
    }
    fun stopPreviews() {
        previews.forEach { it.cancel() }
        previews.clear()
    }
    fun pickValue(v: String) {
        val stays = c.key in STAYS_OPEN
        if (v == looks[c]) {
            if (!stays) run(false)
            return
        }
        applyChoice(c, v)
        summary.text = valueName(c)
        fill()
        if (stays) changed(c.reload) else run(false) { changed(c.reload) }
    }
    fun check(tint: Int) = ImageView(this).apply { setImageDrawable(symbol("check", tint)) }
    fun fillList() {
        val now = looks[c]
        c.values.forEachIndexed { i, v ->
            val chosen = v == now
            val item =
                listItem(null, choiceName(c, i), null, trailing = if (chosen) check(VIOLET.accent) else null, dense = true) {
                    pickValue(v)
                }
            if (chosen) item.background = glidingCard(item, c.key, v, 12 * dp)
            body.addView(
                item,
                LinearLayout.LayoutParams(-1, -2).apply {
                    val m = (8 * dp).toInt()
                    setMargins(m, 0, m, if (i == c.values.lastIndex) m else 0)
                },
            )
        }
    }
    fun fillChips() {
        val now = looks[c]
        val rowView = LinearLayout(this).apply { setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), (12 * dp).toInt()) }
        c.values.forEachIndexed { i, v ->
            val chosen = v == now
            rowView.addView(
                text(choiceName(c, i), 14f, if (chosen) CHOSEN_INK else m3.onSurface).apply {
                    gravity = Gravity.CENTER
                    minHeight = (44 * dp).toInt()
                    background = if (chosen) chosenFace(14 * dp) else frost(14 * dp)
                    setOnClickListener { pickValue(v) }
                },
                LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = (8 * dp).toInt() },
            )
        }
        body.addView(rowView)
    }
    fun fillCards() {
        val now = looks[c]
        val cols = 3
        val pad = (12 * dp).toInt()
        c.values.chunked(cols).forEachIndexed { r, line ->
            val rowView = LinearLayout(this).apply { setPadding(pad, 0, pad, if (r == (c.values.size - 1) / cols) pad else (8 * dp).toInt()) }
            for (k in 0 until cols) {
                val v = line.getOrNull(k)
                val lp = LinearLayout.LayoutParams(0, -2, 1f).apply { if (k > 0) marginStart = (8 * dp).toInt() }
                if (v == null) {
                    rowView.addView(View(this), lp)
                    continue
                }
                val i = c.values.indexOf(v)
                val chosen = v == now
                val dot = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (chosen) VIOLET.shine else m3.onSurfaceVariant) } }
                val stage = FrameLayout(this).apply { addView(dot, FrameLayout.LayoutParams((20 * dp).toInt(), (20 * dp).toInt(), Gravity.CENTER)) }
                if (c.key == "folderClose" && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    val d = dp
                    val an =
                        when (v) {
                            "spring" -> android.animation.ObjectAnimator.ofPropertyValuesHolder(dot, android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.4f, 1f), android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.4f, 1f)).apply { interpolator = android.view.animation.OvershootInterpolator() }
                            "suck" -> android.animation.ObjectAnimator.ofPropertyValuesHolder(dot, android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 0.2f), android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 0.2f), android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.2f))
                            "drop" -> android.animation.ObjectAnimator.ofFloat(dot, View.TRANSLATION_Y, -14 * d, 0f).apply { interpolator = android.view.animation.BounceInterpolator() }
                            "magnet" -> android.animation.ObjectAnimator.ofFloat(dot, View.TRANSLATION_X, -14 * d, 14 * d).apply { interpolator = android.view.animation.AnticipateInterpolator() }
                            "ripple" -> android.animation.ObjectAnimator.ofPropertyValuesHolder(dot, android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 0.5f, 1.8f), android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.5f, 1.8f), android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f))
                            else -> android.animation.ObjectAnimator.ofFloat(dot, View.ROTATION, 0f, 180f)
                        }
                    an.duration = 900
                    (an as android.animation.ValueAnimator).repeatCount = android.animation.ValueAnimator.INFINITE
                    an.repeatMode = if (v == "ripple" || v == "drop") android.animation.ValueAnimator.RESTART else android.animation.ValueAnimator.REVERSE
                    previews += an
                }
                val card =
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(0, (8 * dp).toInt(), 0, (10 * dp).toInt())
                        background = if (chosen) glidingCard(this, c.key, v, 16 * dp) else frost(16 * dp)
                        addView(stage, LinearLayout.LayoutParams(-1, (40 * dp).toInt()))
                        addView(text(choiceName(c, i), 12.5f, m3.onSurface).apply { gravity = Gravity.CENTER; maxLines = 2 })
                        setOnClickListener { pickValue(v) }
                    }
                rowView.addView(card, lp)
            }
            body.addView(rowView)
        }
    }
    fun fill2() {
        stopPreviews()
        body.removeAllViews()
        when {
            c.key in listOf("folderClose", "bubbleStyle", "bubbleColors", "bubbleMosaic") -> fillCards()
            c.values.size <= 4 && c.values.indices.all { choiceName(c, it).length <= 12 } -> fillChips()
            else -> fillList()
        }
        if (open) previews.forEach { it.start() }
    }
    fill = ::fill2
    fill2()
    head.setOnClickListener {
        (((head as LinearLayout).getChildAt(0) as? ImageView)?.drawable as? LiveSign)?.play()
        run(!open)
        if (c.key in STAYS_OPEN) {
            if (open) openChoices += c.key else openChoices -= c.key
        }
    }
    // Left open when the page was built again: open at once, as it was.
    if (c.key in openChoices) {
        open = true
        wrap.layoutParams.height = -2
        wrap.visibility = View.VISIBLE
        chevron.rotation = 180f
        previews.forEach { it.start() }
    }
    head.contentDescription = getString(c.title) + ", " + valueName(c)
    box.addView(head)
    box.addView(wrap)
    return box
}

/**
 * A section's panel whose title folds it away or opens it again with a tap; what was folded is kept. Nothing is folded
 * to start with, and a section holding the setting a search opened on is always open.
 */
private fun SettingsActivity.foldablePanel(list: LinearLayout, group: String, titleRes: Int, rows: List<View>) {
    val title = getString(titleRes)
    val key = "fold/$group/$titleRes"
    val prefs = getSharedPreferences("settings_ui", android.content.Context.MODE_PRIVATE)
    val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    panel(holder, title, rows)
    val head = holder.getChildAt(0) as? TextView
    val card = holder.getChildAt(1)
    if (head == null || card == null) return list.addView(holder)
    if (rows.any { it.tag == focusing }) prefs.edit().putBoolean(key, false).apply()
    fun show() {
        val folded = prefs.getBoolean(key, false)
        card.visibility = if (folded) View.GONE else View.VISIBLE
        head.text = (if (folded) "▸  " else "▾  ") + title.uppercase(java.util.Locale.getDefault())
        head.contentDescription = title
        head.minimumHeight = (48 * dp).toInt()
        head.gravity = Gravity.CENTER_VERTICAL
    }
    show()
    head.setOnClickListener {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply()
        show()
    }
    list.addView(holder)
}

/** A colour setting's current colour as a small circle, or null for other settings. */
internal fun SettingsActivity.swatch(c: Choice): View? {
    if (!c.values.any { it.startsWith("#") }) return null
    return View(this).apply {
        background =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                // "system" on a housing-coloured part shows the housing it really draws in.
                setColor(
                    when (looks[c]) {
                        "system" ->
                            when {
                                !m3.housing -> m3.primary
                                c.key == "folderColor" -> m3.surfaceHigh
                                c.key in listOf("dockColor", "searchColor") -> m3.surface
                                else -> m3.primary
                            }
                        "appliance" -> m3.signal
                        "wallpaper" -> m3.primary
                        "amoled" -> 0xFF000000.toInt()
                        else -> looks.color(c.key)
                    },
                )
                // A visible ring: a housing-coloured swatch on a housing card was otherwise invisible. Not the outline:
                // it vanished on dark cards and matched the Dividers swatch.
                setStroke((1.5f * dp).toInt(), m3.onSurfaceVariant)
            }
        layoutParams = LinearLayout.LayoutParams((24 * dp).toInt(), (24 * dp).toInt())
    }
}

/** [c]'s value now: the page settings are home's layout's, the rest are in [Looks]. */
internal fun SettingsActivity.valueOf(c: Choice) =
    when (c) {
        PAGES_CHOICE -> home.pageLayout.pages.toString()
        DEFAULT_PAGE_CHOICE -> home.pageLayout.defaultPage.toString()
        else -> looks[c]
    }

internal fun SettingsActivity.valueName(c: Choice) =
    when {
        c.action -> actionName(looks[c], home.repo::appLabel)
        // Under the Appliance look, "system" on a housing-coloured part draws in the housing colour.
        m3.housing && looks[c] == "system" && c.key in listOf("dockColor", "searchColor", "folderColor") ->
            getString(R.string.housing_follows_theme)
        c.isSchedule -> scheduleName(valueOf(c)) ?: valueOf(c)
        else -> valueOf(c).let { v -> choiceValueName(c, v).ifEmpty { getString(R.string.none) } }
    }

/**
 * Saves a setting, asking for a permission it needs first; home is built again when it shows if [Choice.reload] needs
 * it.
 */
internal fun SettingsActivity.applyChoice(c: Choice, value: String) {
    val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
    if (h == null) {
        finish()
        return
    }
    if (value == valueOf(c)) return
    LiveSign.play(c.key)
    // Pages and the default page are part of home's layout, stored with it; home is built again when it shows.
    when (c) {
        PAGES_CHOICE -> h.editLayout(redraw = false) { it.withPages(value.toInt()) }
        DEFAULT_PAGE_CHOICE -> h.editLayout(redraw = false) { it.withDefault(value.toInt()) }
        else -> looks[c] = value
    }
    if (c.reload == Reload.REBUILD) h.stale = true
    applied(c)
    val perm =
        when {
            value == "on" && c.key in listOf("contactSearch", "nowContacts") ->
                android.Manifest.permission.READ_CONTACTS
            value == "on" && c.key in listOf("nowCalendar", "calendarSearch") ->
                android.Manifest.permission.READ_CALENDAR
            // The daily summary reads the calendar for its events line, whether or not the Calendar card is on.
            value == "on" && (c.key == "nowBriefEvents" || (c.key == "nowBrief" && looks.on("nowBriefEvents"))) ->
                android.Manifest.permission.READ_CALENDAR
            c.key == "nightMode" && value == "sun" -> android.Manifest.permission.ACCESS_COARSE_LOCATION
            else -> null
        }
    when {
        // The summary counts notifications through the same access as the badges: say so, and offer to grant it.
        value == "on" && c.key == "nowBriefNotifs" && !notificationAccessGranted() ->
            dialog()
                .setTitle(R.string.setup_needed)
                .setMessage(R.string.brief_notifs_need)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.perm_allow) { _, _ ->
                    runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                        .onFailure { toast(R.string.no_app_handles) }
                }
                .show()
        c.key == "hideClock" && value != "off" && !granted(android.Manifest.permission.WRITE_SECURE_SETTINGS) ->
            dialog()
                .setTitle(R.string.setup_needed)
                .setMessage(getString(R.string.hide_clock_help, packageName))
                .setPositiveButton(R.string.ok, null)
                .show()
        perm != null && !granted(perm) -> requestPermissionsSafely(arrayOf(perm), MainActivity.REQ_PERMISSION)
    }
}

// ---- Backup, permissions ----

/** How many of the restored apps aren't on this phone, said; null when all are. */
private fun KairoActivity.missingNote(): String? {
    val n = missingApps(store.load(looks.sub).items, home.repo::uninstalled)
    return if (n > 0) resources.getQuantityString(R.plurals.restore_missing, n, n) else null
}

/**
 * A backup opened from another app ([EntryActivity], [name] as that app gave it, stored in unique temp file
 * [fileName]): Kairo's own restores once confirmed, another launcher's goes to the import review, as when picked here.
 */
private fun SettingsActivity.openBackup(name: String, fileName: String) {
    val file = EntryActivity.opened(this, fileName) ?: return
    val app = applicationContext
    Thread {
        val exists = file.isFile
        val head =
            if (exists)
                runCatching { file.inputStream().use { ByteArray(64).let { b -> b.copyOf(maxOf(0, it.read(b))) } } }
                    .getOrNull()
            else null
        runOnUiThread {
            if (isFinishing || isDestroyed || !exists) {
                if (!isChangingConfigurations) EntryActivity.deleteAsync(app, fileName)
                return@runOnUiThread
            }
            val uri = android.net.Uri.fromFile(file)
            if (head?.let(::isJsonText) == true) {
                pendingBackup = name to fileName
                dialog()
                    .setTitle(R.string.restore_from_file)
                    .setMessage(name)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.restore) { _, _ ->
                        pendingBackup = null
                        restoreBackup(uri, ::finish)
                    }
                    .setOnDismissListener {
                        if (!isChangingConfigurations) {
                            pendingBackup = null
                            EntryActivity.deleteAsync(app, fileName)
                        }
                    }
                    .show()
            } else {
                home.readForReview(uri)?.let {
                    home.showImport(it)
                    finish()
                }
                EntryActivity.deleteAsync(app, fileName)
            }
        }
    }
        .start()
}

/** The name [uri]'s app shows for the file, or nothing when it doesn't say. */
private fun KairoActivity.fileName(uri: android.net.Uri): String =
    runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }
        .getOrNull()
        .orEmpty()

/** Restores a backup or applies an older style file; [restart] runs when its window is closed. */
fun KairoActivity.restoreBackup(
    uri: android.net.Uri,
    restart: () -> Unit,
    parts: com.n4ssd.kairolauncher.model.RestoreParts = com.n4ssd.kairolauncher.model.RestoreParts(),
) =
    restoreWindow(
        {
            val stream = contentResolver.openInputStream(uri) ?: throw java.io.IOException("Could not open file")
            stream.use { it.readAtMost(MAX_BACKUP_BYTES, getString(R.string.backup_too_large)) }.decodeToString()
        },
        parts,
        restart,
    )

/**
 * The restore's window: [read] gives the backup's text, kept for a retry (the file may be gone by then). [onRestored]
 * runs as soon as it's stored, [restart] when the window closes. Home, when it isn't this screen, starts again at once,
 * so what it still holds can't be written over what was restored.
 */
fun KairoActivity.restoreWindow(
    read: () -> String,
    parts: com.n4ssd.kairolauncher.model.RestoreParts,
    restart: () -> Unit,
    onRestored: () -> Unit = {},
) {
    var text: String? = null
    taskWindow(
        TaskWords(R.string.restore_running, R.string.restore_done, R.string.restore_failed_title),
        work = {
            val result = store.import(text ?: read().also { text = it }, home.repo::mainActivity, parts)
            onRestored()
            // Widget IDs belong to the install that made them; drop the ones this install doesn't own.
            if (result.replacedLayout) home.widgetFlow.dropForeignWidgets()
            // Android opens a shortcut only for the launcher that pinned it: after a fresh install, none are.
            home.repinShortcuts()
            val notes =
                listOfNotNull(
                    result.rejected
                        .takeIf { it.isNotEmpty() }
                        ?.let { getString(R.string.skipped_settings, it.joinToString()) },
                    if (result.replacedLayout) missingNote() else null,
                )
            if (home !== this) home.recreate()
            notes.joinToString("\n")
        },
        after = restart,
    )
}

/** One line of the review: a name and what it holds. [signal] marks the one that needs a step from the user later. */
class ReviewRow(val label: String, val value: String, val signal: Boolean = false)

/**
 * The review's text: an optional warning, what comes over, what stays behind (often nothing), and what Kairo keeps.
 */
class ImportNote(val warning: String?, val comes: List<ReviewRow>, val stays: List<ReviewRow>, val kept: String)

fun KairoActivity.importNote(backup: ImportedBackup): ImportNote {
    val layout = backup.layout
    val s = backup.settings
    val name = getString(backup.name)
    fun count(id: Int, n: Int, vararg args: Any) = resources.getQuantityString(id, n, *args)
    val (dock, home) = layout.items.filter { !it.isWidgetSlot }.partition { isDock(it.page) }
    val dockPages = dock.map { it.page }.distinct().size
    // A page holding only a widget is a page too.
    val pages = (layout.items.filter { !isDock(it.page) }.maxOfOrNull { it.page } ?: 0) + 1
    val held =
        listOfNotNull(
            home.count { !it.folder }.takeIf { it > 0 }?.let { count(R.plurals.review_apps, it, it) },
            home.count { it.folder }.takeIf { it > 0 }?.let { count(R.plurals.review_folders, it, it) },
            pages.takeIf { it > 1 && home.isNotEmpty() }?.let { count(R.plurals.review_pages, it, it) },
        )
    val cols = s["cols"]?.toIntOrNull()
    val rows = s["rows"]?.toIntOrNull()
    val drawer = backup.drawer
    val drawerParts =
        listOfNotNull(
            s["drawerCols"]?.toIntOrNull()?.let { n -> count(R.plurals.review_columns, n, n) },
            drawer.groups
                .count { it.type == GroupType.TAB }
                .takeIf { it > 0 }
                ?.let { n -> count(R.plurals.review_tabs, n, n) },
            drawer.groups
                .count { it.type == GroupType.FOLDER }
                .takeIf { it > 0 }
                ?.let { n -> count(R.plurals.review_folders, n, n) },
        )
    val gestures = s.keys.count { it in GESTURE_KEYS || it == "homeButton" }
    // The Settings sections whose values the import changes (T3-18); gestures have their own row.
    val changed =
        s.filter { (k, v) -> k !in PAGE_KEYS && k in LOOKS_BY_KEY && looks.str(k) != v }
            .keys
            .map { LOOKS_BY_KEY.getValue(it).group }
            .toSet()
    val changedSections = GROUP_TITLES.filterKeys { it in changed && it != GESTURES }.values.map(::getString).distinct()
    fun onOffName(v: String) = getString(if (v == "on") R.string.on else R.string.off)
    val dockOff = s["dock"] == "off"
    val comes =
        listOfNotNull(
            held
                .takeIf { it.isNotEmpty() }
                ?.let {
                    ReviewRow(
                        getString(R.string.review_row_home),
                        getString(R.string.review_where, it.joinToString(", ")) +
                            (s["defaultPage"]
                                ?.toIntOrNull()
                                ?.takeIf { it > 0 }
                                ?.let { getString(R.string.review_grid_start, it + 1) } ?: ""),
                    )
                },
            if (dockOff) ReviewRow(getString(R.string.review_row_dock), getString(R.string.off))
            else
                dock.size
                    .takeIf { it > 0 }
                    ?.let { n ->
                        ReviewRow(
                            getString(R.string.review_row_dock),
                            if (dockPages > 1) count(R.plurals.review_icons_pages, n, n, dockPages)
                            else count(R.plurals.review_icons, n, n),
                        )
                    },
            layout.widgets
                .takeIf { it > 0 }
                ?.let { n ->
                    ReviewRow(
                        getString(R.string.review_row_widgets),
                        getString(R.string.review_widgets_later, n),
                        signal = true,
                    )
                },
            if (cols == null || rows == null) null
            else
                ReviewRow(
                    getString(R.string.review_row_grid),
                    getString(R.string.review_grid, cols, rows) +
                        (if (layout.subgrid) getString(R.string.review_grid_half) else ""),
                ),
            drawerParts
                .takeIf { it.isNotEmpty() }
                ?.let { ReviewRow(getString(R.string.review_row_drawer), it.joinToString(", ")) },
            drawer.hidden.size
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(getString(R.string.hidden_apps), count(R.plurals.review_apps, n, n)) },
            drawer.labels.size
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(getString(R.string.review_row_renamed), count(R.plurals.review_apps, n, n)) },
            drawer.icons.size
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(getString(R.string.review_row_icons), count(R.plurals.review_apps, n, n)) },
            listOfNotNull(
                    s["labels"]?.let { getString(R.string.review_labels_home, onOffName(it)) },
                    s["dockLabels"]?.let {
                        getString(R.string.review_labels_dock, onOffName(if (it == "off") it else "on"))
                    },
                )
                .takeIf { it.isNotEmpty() }
                ?.let { ReviewRow(getString(R.string.set_labels), it.joinToString(", ")) },
            s["folderCols"]?.toIntOrNull()?.let { n ->
                ReviewRow(getString(R.string.group_folders), count(R.plurals.review_columns, n, n))
            },
            gestures
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(getString(R.string.sec_gestures), count(R.plurals.review_gestures, n, n)) },
            changedSections
                .takeIf { it.isNotEmpty() }
                ?.let { ReviewRow(getString(R.string.review_row_settings), it.joinToString(", ")) },
            s["iconPack"]?.let { pkg ->
                ReviewRow(
                    getString(R.string.set_iconPack),
                    iconPacks(this).firstOrNull { it.first == pkg }?.second ?: pkg,
                )
            },
            s["shape"]
                ?.let { v ->
                    SHAPES.indexOf(v).takeIf { it >= 0 }?.let { getString(SHAPE_NAMES[it]) }
                        ?: getString(R.string.shape_custom).takeIf { customCorners(v) != null }
                }
                ?.let { ReviewRow(getString(R.string.set_shape), it) },
            NIGHT_MODES.indexOf(s["nightMode"])
                .takeIf { it >= 0 }
                ?.let { ReviewRow(getString(R.string.set_nightMode), getString(NIGHT_MODE_NAMES[it])) },
        )
    val stays =
        listOfNotNull(
            layout.skipped
                .takeIf { it > 0 }
                ?.let { n ->
                    ReviewRow(count(R.plurals.review_items_count, n, n), getString(R.string.review_only_in, name))
                },
            layout.missing
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(count(R.plurals.review_apps, n, n), getString(R.string.review_not_installed)) },
            layout.missingWidgets
                .takeIf { it > 0 }
                ?.let { n ->
                    ReviewRow(count(R.plurals.review_widgets, n, n), getString(R.string.review_widget_unavailable))
                },
            layout.shortcuts
                .takeIf { it > 0 }
                ?.let { n ->
                    ReviewRow(count(R.plurals.review_shortcuts, n, n), getString(R.string.review_shortcut_kind))
                },
            backup.gesturesLeft
                .takeIf { it > 0 }
                ?.let { n ->
                    ReviewRow(count(R.plurals.review_gestures, n, n), getString(R.string.review_only_in, name))
                },
            layout.noRoom
                .takeIf { it > 0 }
                ?.let { n -> ReviewRow(count(R.plurals.review_items_count, n, n), getString(R.string.review_no_room)) },
            if (backup.wallpaper) ReviewRow(getString(R.string.wallpaper), getString(R.string.review_wallpaper))
            else null,
            if (backup.settingsLeft)
                ReviewRow(getString(R.string.review_row_settings_left), getString(R.string.review_only_in, name))
            else null,
        )
    return ImportNote(
        when {
            backup.damaged -> getString(R.string.review_damaged)
            backup.newer -> getString(R.string.review_newer, name)
            else -> null
        },
        comes,
        stays,
        getString(
            if (changed.isNotEmpty() || "iconPack" in s || "nightMode" in s) R.string.review_kept_rest
            else R.string.review_kept,
        ),
    )
}

/**
 * Stores an imported layout and its settings in place of the current ones, and adds its drawer to this one (tabs and
 * folders by name, hidden apps, app names); home is rebuilt after (restart).
 */
fun KairoActivity.applyImport(backup: ImportedBackup) {
    val (layout, settings) = backup.layout to backup.settings
    // The home this replaces stays restorable from Settings; like Store.import, nothing is replaced if that can't be
    // saved.
    store.rotateAutoBackup()
    home.items.flatMap { it.widgetIds }.forEach(home.host::deleteAppWidgetId)
    // The page count goes with the items, below.
    settings.forEach { (k, v) -> if (k !in PAGE_KEYS) looks[k] = v }
    looks["subgrid"] = if (layout.subgrid) "on" else "off"
    val drawer = backup.drawer
    // A Nova drawer-only custom icon writes into Kairo's app-wide `custom` map; pin imported home/dock items that had
    // no home custom icon to their app's own icon so they don't inherit the drawer icon.
    fun keepOwnIcon(item: Item): Item {
        val children = if (item.children.isNotEmpty()) item.children.map(::keepOwnIcon) else item.children
        val icon =
            if (item.isApp && item.icon.isEmpty() && item.appKey in drawer.icons) "app:${item.pkg}/${item.cls}"
            else item.icon
        return if (icon == item.icon && children === item.children) item
        else item.copy(icon = icon, children = children)
    }
    val importedItems = if (drawer.icons.isEmpty()) layout.items else layout.items.map(::keepOwnIcon)
    store.editLayout(if (layout.subgrid) 2 else 1) {
        importedLayout(
            importedItems,
            settings["pages"]?.toIntOrNull(),
            settings["defaultPage"]?.toIntOrNull() ?: it.defaultPage,
        )
    }
    store.data
        .edit()
        .apply {
            if (drawer.groups.isNotEmpty())
                putString(
                    "groups",
                    groupsToJson(mergedGroups(groupsFromJson(store.data.getString("groups", "[]")!!), drawer.groups)),
                )
            if (layout.widgets > 0) putBoolean(RESTORING_WIDGETS, true)
        }
        .commit()
    if (drawer.hidden.isNotEmpty()) store.putStrings("hidden", store.strings("hidden") + drawer.hidden)
    if (drawer.labels.isNotEmpty() || drawer.icons.isNotEmpty())
        store.putObj(
            "custom",
            store.obj("custom").apply {
                drawer.labels.forEach { (key, label) ->
                    put(key, (optJSONObject(key) ?: JSONObject().put("icon", "")).put("label", label))
                }
                drawer.icons.forEach { (key, icon) ->
                    put(key, (optJSONObject(key) ?: JSONObject().put("label", "")).put("icon", icon))
                }
            },
        )
    // The same pins as these, from what was just stored; it waits for onResume when Kairo isn't the default home app
    // yet.
    home.repinShortcuts()
}

/** What Kairo may reach outside itself, each with its state; a row opens the Android page that changes it. */
/** Whether Kairo has notification access (badges, the daily summary's notifications line). */
internal fun SettingsActivity.notificationAccessGranted(): Boolean {
    val badgeCn = ComponentName(this, BadgeService::class.java)
    return if (android.os.Build.VERSION.SDK_INT >= 27)
        runCatching {
                getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(badgeCn)
            }
            .getOrDefault(false)
    else {
        val listeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        badgeCn.flattenToString() in listeners || badgeCn.flattenToShortString() in listeners
    }
}

private fun SettingsActivity.permissionsPage(list: LinearLayout) {
    val badgeGranted = notificationAccessGranted()
    val isHome = runCatching { home.launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
    data class Perm(
        val icon: String,
        val title: Int,
        val info: Int,
        val on: Boolean,
        val action: String,
        val onText: Int = R.string.perm_allowed,
        val offText: Int = R.string.perm_allow,
        /** An Android runtime permission asked from here (contacts, calendar, location), else a settings screen. */
        val runtime: String? = null,
    )
    val perms =
        listOf(
            Perm(
                "notifications",
                R.string.perm_notifications,
                R.string.perm_notifications_info,
                badgeGranted,
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
            ),
            Perm(
                "lock",
                R.string.perm_accessibility,
                R.string.perm_accessibility_info,
                ActionService.instance != null,
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
            ),
            Perm(
                "home",
                R.string.perm_default,
                R.string.perm_default_info,
                isHome,
                Settings.ACTION_HOME_SETTINGS,
                R.string.perm_is_default,
                R.string.perm_set_default,
            ),
            Perm(
                "person",
                R.string.perm_contacts,
                R.string.perm_contacts_info,
                granted(android.Manifest.permission.READ_CONTACTS),
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                runtime = android.Manifest.permission.READ_CONTACTS,
            ),
            Perm(
                "clock",
                R.string.perm_calendar,
                R.string.perm_calendar_info,
                granted(android.Manifest.permission.READ_CALENDAR),
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                runtime = android.Manifest.permission.READ_CALENDAR,
            ),
            Perm(
                "pin",
                R.string.perm_location,
                R.string.perm_location_info,
                granted(android.Manifest.permission.ACCESS_COARSE_LOCATION),
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                runtime = android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    list.addView(
        text(getString(R.string.perm_intro), 14f, m3.onSurfaceVariant).apply {
            setPadding((32 * dp).toInt(), (8 * dp).toInt(), (32 * dp).toInt(), 0)
        },
    )
    panel(
        list,
        getString(R.string.perm_count, perms.count { it.on }, perms.size),
        perms.map { p ->
            val open: () -> Unit = {
                if (p.action == Settings.ACTION_ACCESSIBILITY_SETTINGS && !p.on) requestActionAccess()
                else if (p.runtime != null && !p.on) requestPermissionsSafely(arrayOf(p.runtime), MainActivity.REQ_PERMISSION)
                else {
                    val intent = Intent(p.action)
                    if (p.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        intent.data = android.net.Uri.fromParts("package", packageName, null)
                    runCatching { startActivity(intent) }.onFailure { toast(R.string.no_app_handles) }
                }
            }
            // Granted: a quiet check and a word. Not granted: the one button on the row.
            val state =
                if (p.on)
                    LinearLayout(this).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(
                            ImageView(context).apply { setImageDrawable(symbol("check", m3.onSurfaceVariant, 18f)) },
                        )
                        addView(
                            text(getString(p.onText), 14f, m3.onSurfaceVariant).apply {
                                setPaddingRelative((4 * dp).toInt(), 0, 0, 0)
                            },
                        )
                    }
                else tonalButton(getString(p.offText), onClick = open)
            listItem(
                symbol(p.icon, m3.onPrimaryContainer),
                getString(p.title),
                getString(p.info),
                trailing = state,
                tonalIcon = true,
            ) {
                open()
            }
        },
    )
}
