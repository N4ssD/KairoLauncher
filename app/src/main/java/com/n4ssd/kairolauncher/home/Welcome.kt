@file:Suppress("DEPRECATION") // systemWindowInset*: getInsets needs API 30, the app starts at 26

package com.n4ssd.kairolauncher.home

import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.ReviewRow
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.applyImport
import com.n4ssd.kairolauncher.icons.Symbol
import com.n4ssd.kairolauncher.icons.iconPacks
import com.n4ssd.kairolauncher.importNote
import com.n4ssd.kairolauncher.importer.ImportedBackup
import com.n4ssd.kairolauncher.importer.ImportedLayout
import com.n4ssd.kairolauncher.importer.RESTORING_WIDGETS
import com.n4ssd.kairolauncher.importer.installedOnly
import com.n4ssd.kairolauncher.importer.readLauncherBackup
import com.n4ssd.kairolauncher.importer.withLaunchers
import com.n4ssd.kairolauncher.importer.withoutMissingApps
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Group
import com.n4ssd.kairolauncher.model.GroupType
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.SortKey
import com.n4ssd.kairolauncher.model.drawerList
import com.n4ssd.kairolauncher.model.drawerOrdering
import com.n4ssd.kairolauncher.model.drawerRanks
import com.n4ssd.kairolauncher.model.folderOrderKey
import com.n4ssd.kairolauncher.model.folderSortKey
import com.n4ssd.kairolauncher.model.groupsFromJson
import com.n4ssd.kairolauncher.model.isDock
import com.n4ssd.kairolauncher.model.mergedGroups
import com.n4ssd.kairolauncher.model.name
import com.n4ssd.kairolauncher.restoreBackup
import com.n4ssd.kairolauncher.settings.groupIcon
import com.n4ssd.kairolauncher.settings.radioAccessibility
import com.n4ssd.kairolauncher.ui.SIGNAL
import com.n4ssd.kairolauncher.ui.confirm
import com.n4ssd.kairolauncher.ui.tick
import kotlin.math.pow
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.markEmblem
import com.n4ssd.kairolauncher.ui.markDay
import com.n4ssd.kairolauncher.ui.markGround
import com.n4ssd.kairolauncher.ui.dayGlass
import com.n4ssd.kairolauncher.ui.Breath
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.ui.glassButton
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.glidingCard
import android.graphics.drawable.Drawable
import android.graphics.drawable.ColorDrawable
import kotlin.math.exp
import kotlin.math.cos
import com.n4ssd.kairolauncher.ui.TaskWords
import com.n4ssd.kairolauncher.ui.taskWindow

// First run: a short guided flow on the ground of the mark. The mark arrives, then one idea per step: hello, make Kairo
// the home app (only when it isn't), and bring a layout over or start fresh. Shown once, on a fresh install.

/** In Store.data: true from a fresh install until the user picks how to begin. */
const val WELCOME = "welcome"
/** In Store.data: the step on screen, so a restart (becoming the home app relaunches Kairo) resumes there. */
private const val WELCOME_STEP = "welcomeStep"

/** What is written and drawn on the welcome's ground, light by [day] or dark. */
private class Inks(private val day: Boolean) {
    val text = if (day) 0xFF14161D.toInt() else 0xFFEDEFF6.toInt()
    val quiet = if (day) 0xFF555A6E.toInt() else 0xFFA3A8BC.toInt()
    val edge = if (day) 0xFFC0C4D4.toInt() else 0xFF3C4050.toInt()
    val hair = if (day) 0xFFD3D6E2.toInt() else 0xFF45443F.toInt()
    val note = if (day) 0xFFDDE0EC.toInt() else 0xFF3A3936.toInt()

    /** A see-through layer over the ground, [alpha] of 255. */
    fun veil(alpha: Int) = (if (day) 0x14161D else 0xFFFFFF) or (alpha shl 24)
}

/** The height of Make it yours' head, the mark beside its title, in dp. */
private const val HEAD = 56f
/** Material's emphasized decelerate: things arrive fast and settle slowly. */
private val ARRIVE = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

/** Before the first build: a fresh install gets the welcome. Installs from before it existed never do. */
fun MainActivity.markWelcome() {
    if (store.isNew && !store.data.contains(WELCOME)) store.data.edit().putBoolean(WELCOME, true).apply()
}

val MainActivity.welcome
    get() = root.findViewWithTag<WelcomeView>(WELCOME)
val MainActivity.welcoming
    get() = welcome != null

fun MainActivity.isDefaultHome() =
    packageManager
        .resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        ?.activityInfo
        ?.packageName == packageName

/** In Store.data: the welcome is only the import's review and widget steps (an import started from Settings). */
const val WELCOME_IMPORT = "welcomeImport"

/** Over home, at the end of build(): home is already laid out under it, so finishing just lifts this away. */
fun MainActivity.showWelcome() {
    if (!store.data.getBoolean(WELCOME, false)) return
    addWelcome(WelcomeView(this))
}

/** [WELCOME_STEP] of Quick start: stored as the first run's step is, so a recreate (rotation, dark mode) keeps it. */
private const val QUICK_START = "quickStart"
/** In Store.data: Make it yours' picks not applied yet, as JSON, kept across a recreate. */
private const val WELCOME_PICKS = "welcomePicks"

/** Quick start from Settings › Backup & restore: the first run's Make it yours step, over home. */
fun MainActivity.showQuickStart() {
    root.findViewWithTag<View>(WELCOME)?.let(root::removeView)
    if (drawerOrNull?.visible == true) drawerOrNull?.hide(animate = false)
    store.data.edit().putBoolean(WELCOME, true).putString(WELCOME_STEP, QUICK_START).remove(WELCOME_PICKS).commit()
    addWelcome(WelcomeView(this))
}

/**
 * Make it yours: a setting, its legend, and the values offered with their names. The three that change the whole look
 * at once, as Nova's quick start; each starts on the current value, so Continue alone changes nothing.
 */
private class QuickPick(val key: String, val legend: Int, val values: List<String>, val names: List<Int>)

// Android 12+ separates "System colors" ("system") from "Wallpaper" ("wallpaper"); below 12, "system" is wallpaper.
private val WALLPAPER_ACCENT = if (android.os.Build.VERSION.SDK_INT >= 31) "wallpaper" else "system"

private val QUICK_PICKS =
    listOf(
        QuickPick(
            "accent",
            R.string.quick_colors,
            listOf("appliance", WALLPAPER_ACCENT, "amoled"),
            listOf(R.string.quick_kairo, R.string.quick_wallpaper, R.string.quick_black),
        ),
        QuickPick(
            "nightMode",
            R.string.quick_mode,
            listOf("off", "on", "system"),
            listOf(R.string.quick_light, R.string.quick_dark, R.string.quick_system),
        ),
        QuickPick(
            "drawerStyle",
            R.string.group_drawer,
            listOf("grid", "list", "pages"),
            listOf(R.string.quick_grid, R.string.drawerStyle_list, R.string.quick_pages),
        ),
    )

/** An import from Settings: the same review and widget steps as the first run, over home. */
fun MainActivity.showImport(picked: ImportedBackup) {
    root.findViewWithTag<View>(WELCOME)?.let(root::removeView)
    // An open drawer under the review would take its search's keyboard back over it.
    if (drawerOrNull?.visible == true) drawerOrNull?.hide(animate = false)
    addWelcome(WelcomeView(this, picked))
}

private fun MainActivity.addWelcome(v: WelcomeView) {
    root.addView(v, FrameLayout.LayoutParams(-1, -1))
    v.requestApplyInsets() // added over a home already on screen (an import from Settings): insets aren't sent again
    // on their own
    depth.applySystemBarAppearance(force = true, welcoming = true)
}

/**
 * Another launcher's backup, ready for the review: what this phone can't open (an app or a widget's app not installed
 * here) would vanish from home anyway, so it's left out of the preview and the counts and said not to come over. Null
 * (and said) when the file isn't one, or nothing in it can come over.
 */
fun MainActivity.readForReview(uri: android.net.Uri, again: () -> Unit = {}): ImportedBackup? {
    val b =
        runCatching { readLauncherBackup(this, uri) }
            .onFailure { importFailed(it.message.orEmpty(), again) }
            .getOrNull() ?: return null
    val layout = b.layout
    val (withPack, gone) = withoutMissingApps(b.settings, repo.apps.keys)
    // Another launcher's icon pack (and its icons) comes over only when it's installed here.
    val packs = iconPacks(this).map { it.first }
    val settings = withPack["iconPack"]?.let { if (it in packs) withPack else withPack - "iconPack" } ?: withPack
    var missing = 0
    var missingWidgets = 0
    val kept =
        layout.items.mapNotNull {
            when {
                it.isWidgetSlot ->
                    it.takeIf { widgetFlow.slotProvider(it) != null }.also { k -> if (k == null) missingWidgets++ }
                it.folder -> {
                    val rest = it.children.filter { c -> resolve(c, orUnavailable = false) != null }
                    missing += it.children.size - rest.size
                    when {
                        rest.isEmpty() -> null
                        rest.size == 1 -> rest[0].copy(page = it.page, x = it.x, y = it.y, w = it.w, h = it.h)
                        else -> it.copy(children = rest)
                    }
                }
                else -> it.takeIf { resolve(it, orUnavailable = false) != null }.also { k -> if (k == null) missing++ }
            }
        }
    val problem =
        when {
            layout.items.isEmpty() && layout.skipped == 0 -> getString(R.string.import_no_layout, getString(b.name))
            kept.isEmpty() -> getString(R.string.import_nothing)
            else ->
                return ImportedBackup(
                    ImportedLayout(
                        kept,
                        layout.subgrid,
                        layout.skipped,
                        missing,
                        layout.shortcuts,
                        layout.noRoom,
                        missingWidgets,
                    ),
                    settings,
                    b.name,
                    b.newer,
                    b.drawer.installedOnly(repo.apps.keys, customised("label"), customised("icon"), packs),
                    b.gesturesLeft + gone,
                    b.wallpaper,
                    b.damaged,
                    b.settingsLeft,
                )
        }
    importFailed(problem, again)
    return null
}

/** The failure window for a file that can't be imported; trying again calls [again]. */
private fun MainActivity.importFailed(reason: String, again: () -> Unit) {
    taskWindow(
        TaskWords(R.string.import_running, R.string.import_done, R.string.import_failed_title),
        work = { throw java.io.IOException(reason) },
        again = again,
    )
}

/** The apps the user has given their own name ([field] "label") or icon ("icon") in Kairo. */
private fun MainActivity.customised(field: String) =
    store.obj("custom").let { c ->
        c.keys().asSequence().filter { c.optJSONObject(it)?.optString(field).orEmpty().isNotEmpty() }.toSet()
    }

/** Back from Android's home prompt: move on once Kairo is the home app. */
fun MainActivity.refreshWelcome() = welcome?.resumed()

fun MainActivity.welcomeBack() = welcome?.back()

/**
 * [import]: a Nova backup picked in Settings; the welcome is then just its review (and widget) steps. Quick start
 * ([showQuickStart]): just Make it yours.
 */
class WelcomeView(private val a: MainActivity, import: ImportedBackup? = null) : FrameLayout(a) {
    private val dp = a.dp

    private fun px(v: Float) = (v * dp).roundToInt()

    private val quickStart = import == null && a.store.data.getString(WELCOME_STEP, null) == QUICK_START

    /** Only the import's steps, without hello and setup: started from Settings, or its rebuild for the widget step. */
    private val importOnly = import != null || a.store.data.getBoolean(WELCOME_IMPORT, false)
    private val steps =
        (if (quickStart) mutableListOf("style")
            else if (importOnly) mutableListOf()
            else
                mutableListOf("hello").apply {
                    if (!a.isDefaultHome()) add("home")
                    add("setup")
                    add("style")
                })
            .apply {
                if (import != null) add("review")
                // Just imported, with widgets to bring back: Android's permission prompt comes from this step, not over
                // home.
                if (
                    import == null &&
                        a.store.data.getBoolean(RESTORING_WIDGETS, false) &&
                        a.items.any { it.isWidgetSlot }
                )
                    add("widgets")
                if (isEmpty())
                    add(
                        "widgets",
                    ) // ponytail: an import-only welcome whose widgets went meanwhile; its Continue just finishes
            }
    /** The launcher backup picked on "setup", shown on "review" before it replaces anything. */
    private var picked: ImportedBackup? = import
    // Becoming the home app relaunches Kairo, and that step is gone from the list then; a review lost its file. Both
    // carry on from "setup".
    private var at =
        if (importOnly || quickStart) 0
        else
            a.store.data.getString(WELCOME_STEP, "")!!.let { saved ->
                steps.indexOf(saved).takeIf { it >= 0 } ?: if (saved.isEmpty()) 0 else steps.indexOf("setup")
            }
    private val markSize = px(300f)
    /** The ground the mark arrives in; its light comes up with the mark. */
    private val ground = a.markGround().apply { light = 0f }
    private val inks = Inks(a.markDay)
    private val mark = EmblemView(a, risen = steps[at] != "hello") { ground.light = it }
    private val markArea = View(a)
    private val stage = FrameLayout(a)
    /** A key's or a tile's glass at rest. */
    private fun glass(radius: Float) = if (a.markDay) a.dayGlass(radius) else a.frost(radius, inks.text)

    // Already known when added over a home on screen: the first frame stands where it stays.
    private var topInset = a.window.decorView.rootWindowInsets?.systemWindowInsetTop ?: 0
    private var areaAnim: ValueAnimator? = null

    /**
     * Make it yours: each pick's value, kept across Back and on again, and a recreate. Above init, whose build() reads
     * it.
     */
    private val picks =
        HashMap<String, String>().apply {
            val saved = runCatching { org.json.JSONObject(a.store.data.getString(WELCOME_PICKS, "{}")!!) }.getOrNull()
            for (q in QUICK_PICKS) saved?.optString(q.key)?.takeIf { it in q.values }?.let { put(q.key, it) }
        }

    private fun savePicks() =
        a.store.data.edit().putString(WELCOME_PICKS, org.json.JSONObject(picks as Map<*, *>).toString()).apply()

    init {
        tag = WELCOME
        background = ground
        isClickable = true // nothing reaches home under it
        addView(mark, LayoutParams(markSize, markSize, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                addView(markArea, LinearLayout.LayoutParams(-1, 0))
                addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
            },
            LayoutParams(minOf(resources.displayMetrics.widthPixels, px(460f)), -1, Gravity.CENTER_HORIZONTAL),
        )
        setOnApplyWindowInsetsListener { _, ins ->
            topInset = ins.systemWindowInsetTop
            stage.setPadding(px(28f), 0, px(28f), ins.systemWindowInsetBottom + px(20f))
            place(animate = false)
            ins
        }
        val first = build(steps[at])
        stage.addView(first)
        // The hello waits for the mark; a later step (a restart midway, the import's rebuild) eases in.
        if (ValueAnimator.areAnimatorsEnabled()) {
            hide(first)
            // The name, the line under it and the button come once the mark is in place.
            if (steps[at] == "hello") mark.onRise = { reveal(first, 0, longArrayOf(2450, 2650, 2650, 2900)) }
            else post { reveal(first, 60) }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        place(animate = false) // the mark's place, before its first frame
    }

    /** The room at the top is settled here, in time for the pass: asked for during the layout, it could be dropped. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val room = room(MeasureSpec.getSize(heightSpec))
        if (areaAnim?.isRunning != true && markArea.layoutParams.height != room) {
            markArea.layoutParams.height = room
            markArea.forceLayout()
            (markArea.parent as View).forceLayout()
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    /** The mark's room at the top of a view [h] high, for the current step. */
    private fun room(h: Int) =
        topInset +
            when (steps[at]) {
                "style" -> px(16f)
                "hello" -> (h * 0.47f).roundToInt()
                "review", "widgets" -> (h * 0.1f).roundToInt()
                else -> (h * 0.25f).roundToInt()
            }

    /**
     * The mark's room at the top: large for the hello, then small above each step's title; Make it yours needs the room
     * for its preview, so the mark stands beside its title there.
     */
    private fun place(animate: Boolean) {
        if (height == 0) return
        val step = steps[at]
        val beside = step == "style"
        val room = room(height)
        val scale =
            when (step) {
                "hello" -> 1f
                "review", "widgets" -> 0.26f
                "style" -> 0.32f
                else -> 0.4f
            }
        val column = minOf(width, px(460f))
        val x = if (beside) (width - column) / 2f + stage.paddingLeft + px(HEAD / 2) - width / 2f else 0f
        val y =
            when {
                beside -> room + HEAD / 2 * dp
                step == "hello" -> room * 0.6f
                else -> room * 0.62f + 8 * dp
            }
        areaAnim?.cancel()
        val lp = markArea.layoutParams
        val from = floatArrayOf(lp.height.toFloat(), mark.scaleX, mark.translationX, mark.translationY)
        fun set(f: Float) {
            fun at(i: Int, to: Float) = from[i] + (to - from[i]) * f
            val area = at(0, room.toFloat()).roundToInt()
            if (lp.height != area) markArea.layoutParams = lp.apply { height = area }
            mark.scaleX = at(1, scale)
            mark.scaleY = mark.scaleX
            mark.translationX = at(2, x)
            mark.translationY = at(3, y - markSize / 2f)
        }
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) return set(1f)
        areaAnim =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 640
                interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
                addUpdateListener { set(it.animatedValue as Float) }
                start()
            }
    }

    private fun build(step: String): LinearLayout =
        when (step) {
            "review" -> buildReview()
            "widgets" -> buildWidgets()
            "style" -> buildStyle()
            else -> buildStep(step)
        }

    /**
     * Before Android's own widget prompt (which no app can restyle): the new home in miniature with its widget spots,
     * what Android will ask, and the one box worth ticking so it asks once.
     */
    private fun buildWidgets() =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val slots = a.items.count { it.isWidgetSlot }
            addView(title(a.resources.getQuantityString(R.plurals.widgets_title, slots, slots), 30f))
            addView(
                LayoutPreview(
                    a,
                    ImportedLayout(a.items.filter { it.page == 0 || it.page == -1 }, a.sub > 1, 0),
                    a.looks.int("cols"),
                    a.looks.int("rows"),
                    a.looks.int("dockCols"),
                    subFactor = a.sub,
                ),
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(20f) },
            )
            addView(
                body(a.getString(R.string.widgets_body)).apply { textSize = 15f },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(18f) },
            )
            addView(alwaysAllow(), LinearLayout.LayoutParams(-2, px(40f)).apply { topMargin = px(14f) })
            addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
            addView(
                primary(R.string.widgets_continue) {
                    if (!a.store.data.getBoolean(RESTORING_WIDGETS, false)) finish()
                    else a.widgetFlow.restoreNextWidget()
                },
                keyParams(),
            )
            addView(quiet(R.string.widgets_skip) { skipWidgets() }, keyParams(gap = 8f, h = 48f))
        }

    /** A picture of the box to tick in Android's prompt: a checked square and its words, in a quiet outlined pill. */
    private fun alwaysAllow() =
        LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14f), 0, px(18f), 0)
            background = glass(20 * dp)
            addView(
                android.widget.ImageView(a).apply {
                    setImageDrawable(Symbol("check", android.graphics.Color.WHITE, px(16f)))
                    scaleType = android.widget.ImageView.ScaleType.CENTER
                    background =
                        GradientDrawable().apply {
                            cornerRadius = 4 * dp
                            setColor(VIOLET.accent)
                        }
                },
                LinearLayout.LayoutParams(px(20f), px(20f)).apply { marginEnd = px(10f) },
            )
            addView(
                TextView(a).apply {
                    text = a.getString(R.string.widgets_always)
                    textSize = 14f
                    setTextColor(inks.text)
                },
            )
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }

    private fun buildStep(step: String) =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val hello = step == "hello"
            addView(
                title(
                    if (hello) a.getString(R.string.app_name)
                    else
                        a.getString(
                            if (step == "home") R.string.welcome_home_title else R.string.welcome_setup_title,
                        ),
                    if (hello) 56f else 32f,
                ),
            )
            addView(
                body(
                    when (step) {
                        "hello" -> a.getString(R.string.welcome_tagline)
                        "home" -> a.getString(R.string.welcome_home_body)
                        else -> a.withLaunchers(R.string.welcome_setup_body)
                    },
                ),
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(if (hello) 12f else 16f) },
            )
            addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
            when (step) {
                "hello" -> addView(primary(R.string.welcome_begin) { go(at + 1) }, keyParams())
                "home" -> {
                    addView(primary(R.string.welcome_home_set) { askHomeRole() }, keyParams())
                    addView(quiet(R.string.welcome_not_now) { go(at + 1) }, keyParams(gap = 8f, h = 48f))
                }
                else -> {
                    addView(primary(R.string.welcome_import) { pickBackup() }, keyParams())
                    addView(secondary(R.string.welcome_restore) { pick("restore") }, keyParams(gap = 12f))
                    addView(quiet(R.string.welcome_fresh) { go(steps.indexOf("style")) }, keyParams(gap = 8f, h = 48f))
                }
            }
        }

    /** Make it yours: the title beside the mark, a live preview of the picks, and the picks themselves. */
    private fun buildStyle() =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val preview = QuickPreview(a)
            val rows = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            /** The rows' tiles in the picks' colours, and what they give. */
            fun refresh() {
                QUICK_PICKS.forEachIndexed { i, q -> markRow(rows.getChildAt(i) as LinearLayout, q) }
                preview.show(picks.getValue("accent"), picks.getValue("nightMode"), picks.getValue("drawerStyle"))
            }
            for (q in QUICK_PICKS) {
                picks.getOrPut(q.key) { a.looks.str(q.key) }
                rows.addView(
                    pickRow(q) { refresh() },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14f) },
                )
            }
            refresh()
            addView(
                LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = px(HEAD)
                    setPaddingRelative(px(HEAD + 12f), 0, 0, 0)
                    addView(title(a.getString(R.string.quick_start_title), 24f).apply { gravity = Gravity.START })
                    addView(
                        body(a.getString(R.string.quick_start_body)).apply {
                            textSize = 13f
                            gravity = Gravity.START
                        },
                    )
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(12f) },
            )
            // The preview and the picks scroll on a short screen (landscape, Large display size); Continue stays put.
            addView(
                ScrollView(a).apply {
                    isFillViewport = true
                    isVerticalScrollBarEnabled = false
                    isVerticalFadingEdgeEnabled = true // picks cut short fade out, so they read as more below
                    setFadingEdgeLength(px(28f))
                    addView(
                        LinearLayout(a).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(preview, LinearLayout.LayoutParams(-1, px(150f)))
                            addView(rows)
                            addView(View(a), LinearLayout.LayoutParams(1, px(12f), 1f))
                        },
                        FrameLayout.LayoutParams(-1, -2),
                    )
                },
                LinearLayout.LayoutParams(-1, 0, 1f),
            )
            addView(primary(R.string.widgets_continue) { applyPicks() }, keyParams())
        }

    /** A pick's legend in small tracked capitals, room for a note beside it, then a tile per value. */
    private fun pickRow(q: QuickPick, onPick: () -> Unit) =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            fun small(s: String) =
                TextView(a).apply {
                    text = s
                    textSize = 11f
                    setTextColor(inks.quiet)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
            addView(
                LinearLayout(a).apply {
                    addView(
                        small(a.getString(q.legend).uppercase()).apply { letterSpacing = 0.12f },
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                    addView(small(""))
                },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(6f) },
            )
            val row = LinearLayout(a)
            q.values.forEachIndexed { i, value ->
                row.addView(
                    TextView(a).apply {
                        text = a.getString(q.names[i])
                        textSize = 13f
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(inks.text)
                        minimumHeight = px(48f)
                        setPadding(px(4f), px(6f), px(4f), px(6f))
                        setOnClickListener {
                            it.tick()
                            picks[q.key] = value
                            savePicks()
                            onPick()
                        }
                    },
                    // Match the row's height: a tile whose name wraps makes all three as tall.
                    LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = px(8f) },
                )
            }
            addView(row, LinearLayout.LayoutParams(-1, -2))
        }

    /** Marks the chosen tile of [q]'s row. Light or dark rests while Black is chosen, which is always dark. */
    private fun markRow(box: LinearLayout, q: QuickPick) {
        val rests = q.key == "nightMode" && picks["accent"] == "amoled"
        val note = (box.getChildAt(0) as LinearLayout).getChildAt(1) as TextView
        note.text = if (rests) a.getString(R.string.quick_always_dark) else ""
        val row = box.getChildAt(1) as LinearLayout
        row.animate().alpha(if (rests) 0.35f else 1f).setDuration(200).start()
        q.values.forEachIndexed { i, value ->
            val on = picks[q.key] == value && !rests
            row.getChildAt(i).apply {
                isEnabled = !rests
                radioAccessibility(on)
                background = if (on) a.glidingCard(this, q.key, value, 14 * dp) else glass(14 * dp)
            }
        }
    }

    /** Continue: what changed is set and home starts again in it; with nothing changed, home is already right. */
    private fun applyPicks() {
        val changed = picks.filter { (k, v) -> a.looks.str(k) != v }
        changed.forEach { (k, v) -> a.looks[k] = v }
        if (changed.isEmpty()) finish() else begin()
    }

    /** The picked layout in miniature, what it holds, and what comes back differently: then Import, or another file. */
    private fun buildReview() =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val backup = picked ?: return@apply
            val (layout, settings) = backup.layout to backup.settings
            addView(title(a.getString(R.string.review_title, a.getString(backup.name)), 30f))
            val home =
                LayoutPreview(
                    a,
                    layout,
                    settings["cols"]?.toIntOrNull() ?: a.looks.int("cols"),
                    settings["rows"]?.toIntOrNull() ?: a.looks.int("rows"),
                    settings["dockCols"]?.toIntOrNull() ?: a.looks.int("dockCols"),
                    widthDp = 128f,
                    showDock = settings["dock"] != "off",
                )
            val d = backup.drawer
            if ("drawerCols" !in settings && d.groups.isEmpty() && d.hidden.isEmpty() && d.labels.isEmpty())
                addView(home, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(14f) })
            else
                addView(
                    LinearLayout(a).apply { // the drawer beside home, as tall as it
                        fun captioned(v: View, label: Int) =
                            LinearLayout(a).apply {
                                orientation = LinearLayout.VERTICAL
                                gravity = Gravity.CENTER_HORIZONTAL
                                addView(v, LinearLayout.LayoutParams(-2, 0, 1f))
                                addView(
                                    TextView(a).apply {
                                        text = a.getString(label)
                                        textSize = 11f
                                        setTextColor(inks.quiet)
                                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                                    },
                                    LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(4f) },
                                )
                            }
                        addView(captioned(home, R.string.review_row_home), LinearLayout.LayoutParams(-2, -2))
                        addView(
                            captioned(DrawerPreview(a, backup, 128f), R.string.review_row_drawer),
                            LinearLayout.LayoutParams(-2, -1).apply { marginStart = px(12f) },
                        )
                    },
                    LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(14f) },
                )
            val note = a.importNote(backup)
            // The lists scroll on a short screen; the preview and the keys stay put.
            addView(
                ScrollView(a).apply {
                    isVerticalScrollBarEnabled = false
                    isVerticalFadingEdgeEnabled = true // a list cut short fades out, so it reads as more below
                    setFadingEdgeLength(px(28f))
                    addView(
                        LinearLayout(a).apply {
                            orientation = LinearLayout.VERTICAL
                            note.warning?.let { w ->
                                addView(
                                    LinearLayout(a).apply {
                                        background =
                                            GradientDrawable().apply {
                                                cornerRadius = 6 * dp
                                                setColor(inks.note)
                                            }
                                        setPadding(px(12f), px(10f), px(12f), px(10f))
                                        addView(
                                            dot(SIGNAL, filled = true),
                                            LinearLayout.LayoutParams(px(6f), px(6f)).apply {
                                                topMargin = px(7f)
                                                marginEnd = px(10f)
                                            },
                                        )
                                        addView(
                                            TextView(a).apply {
                                                text = w
                                                textSize = 13f
                                                setTextColor(inks.text)
                                                setLineSpacing(0f, 1.15f)
                                            },
                                        )
                                    },
                                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(14f) },
                                )
                            }
                            rows(R.string.review_comes_over, note.comes, filled = true)
                            rows(R.string.review_stays_behind, note.stays, filled = false)
                            addView(
                                TextView(a).apply {
                                    text = note.kept
                                    textSize = 13f
                                    setTextColor(inks.quiet)
                                    setLineSpacing(0f, 1.15f)
                                },
                            )
                        },
                        FrameLayout.LayoutParams(-1, -2),
                    )
                },
                LinearLayout.LayoutParams(-1, 0, 1f).apply {
                    topMargin = px(16f)
                    bottomMargin = px(12f)
                },
            )
            addView(
                primary(R.string.import_) {
                    // Allowed already: home puts the widgets back on its own (onResume), with nothing to explain.
                    val bindable = layout.widgets > 0 && a.widgetFlow.mayBindWidgets(layout.items)
                    a.taskWindow(
                        TaskWords(R.string.import_running, R.string.import_done, R.string.import_failed_title),
                        work = {
                            a.applyImport(backup)
                            ""
                        },
                        after = {
                            if (layout.widgets == 0 || bindable) begin()
                            else { // home rebuilt, then the widgets step
                                a.store.data
                                    .edit()
                                    .putBoolean(WELCOME, true)
                                    .putString(WELCOME_STEP, "widgets")
                                    .putBoolean(WELCOME_IMPORT, importOnly)
                                    .commit()
                                a.recreate()
                            }
                        },
                    )
                },
                keyParams(),
            )
            addView(quiet(R.string.review_another) { pickBackup() }, keyParams(gap = 8f, h = 48f))
        }

    /** A launcher backup from the file picker: read now, so a file that isn't one is said at once, then the review. */
    private fun pickBackup() = pick("nova") // the key stays "nova": a picker answer can come back to an older key

    /**
     * The document picker's answer for [key] (see [pick]). By key, not a callback: a launcher restarted while the
     * picker was open (rotation, the system reclaiming it) builds the welcome again, and the answer still lands.
     */
    fun picked(key: String, uri: android.net.Uri): Boolean {
        when (key) {
            "restore" -> a.restoreBackup(uri, ::begin)
            // A launcher backup: read now, so a file that isn't one is said at once, then the review.
            "nova" ->
                a.readForReview(uri, ::pickBackup)?.let {
                    picked = it
                    // Right after setup, so Back from the review goes to it (not to Make it yours, set after it).
                    if ("review" !in steps) steps.add(steps.indexOf("setup") + 1, "review")
                    go(steps.indexOf("review"), again = true)
                }
            else -> return false
        }
        return true
    }

    /**
     * A legend in small tracked capitals, then one line per row with a hairline under each. Nothing to list, nothing
     * shown.
     */
    private fun LinearLayout.rows(legend: Int, rows: List<ReviewRow>, filled: Boolean) {
        if (rows.isEmpty()) return
        addView(
            TextView(a).apply {
                text = a.getString(legend).uppercase()
                textSize = 11f
                letterSpacing = 0.12f
                setTextColor(inks.quiet)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                isFocusable = true
            },
            LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = px(6f) },
        )
        addView(View(a).apply { setBackgroundColor(inks.hair) }, LinearLayout.LayoutParams(-1, px(1f)))
        for (r in rows) {
            addView(
                LinearLayout(a).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, px(6f), 0, px(6f))
                    isFocusable = true // TalkBack reads the name and what it holds together
                    addView(
                        dot(if (r.signal) SIGNAL else inks.text, filled),
                        LinearLayout.LayoutParams(px(6f), px(6f)).apply { marginEnd = px(12f) },
                    )
                    addView(
                        TextView(a).apply {
                            text = r.label
                            textSize = 14f
                            setTextColor(inks.text)
                        },
                        LinearLayout.LayoutParams(px(96f), -2).apply { marginEnd = px(8f) },
                    )
                    addView(
                        TextView(a).apply {
                            text = r.value
                            textSize = 14f
                            setTextColor(inks.quiet)
                        },
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                },
                LinearLayout.LayoutParams(-1, -2),
            )
            addView(View(a).apply { setBackgroundColor(inks.hair) }, LinearLayout.LayoutParams(-1, px(1f)))
        }
        addView(View(a), LinearLayout.LayoutParams(1, px(14f)))
    }

    /** Filled: comes over. A ring: stays behind. */
    private fun dot(color: Int, filled: Boolean) =
        View(a).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (filled) setColor(color) else setStroke(px(1f), inks.quiet)
                }
        }

    private fun keyParams(gap: Float = 0f, h: Float = 56f) =
        LinearLayout.LayoutParams(-1, px(h)).apply { topMargin = px(gap) }

    private fun title(s: String, sp: Float) =
        TextView(a).apply {
            text = s
            textSize = sp
            setTextColor(inks.text)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.02f
            gravity = Gravity.CENTER
            isFocusable = true
        }

    private fun body(s: String) =
        TextView(a).apply {
            text = s
            textSize = 16f
            setTextColor(inks.quiet)
            gravity = Gravity.CENTER
            maxWidth = px(320f)
            setLineSpacing(0f, 1.2f)
        }

    /** A key: neutral on the ground, violet under the finger. [rest] is what it shows until then. */
    private fun key(label: Int, ink: Int, rest: Drawable, onClick: () -> Unit) =
        TextView(a).apply {
            text = a.getString(label)
            textSize = 16f
            setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                    intArrayOf(android.graphics.Color.WHITE, ink),
                ),
            )
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            background = a.glassButton(VIOLET, 28 * dp, rest = rest)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                it.confirm()
                onClick()
            }
        }

    private fun primary(label: Int, onClick: () -> Unit) = key(label, inks.text, glass(28 * dp), onClick)

    private fun secondary(label: Int, onClick: () -> Unit) =
        key(
            label,
            inks.text,
            GradientDrawable().apply {
                cornerRadius = 28 * dp
                setStroke(dp.roundToInt(), inks.edge)
            },
            onClick,
        )

    private fun quiet(label: Int, onClick: () -> Unit) =
        key(label, inks.quiet, ColorDrawable(0), onClick).apply { textSize = 15f }

    private fun hide(v: ViewGroup) =
        (0 until v.childCount).forEach {
            v.getChildAt(it).apply {
                alpha = 0f
                translationY = 28 * dp
            }
        }

    /** Each line arrives in turn: title, words, then the keys. */
    private fun reveal(v: ViewGroup, delay: Long, delays: LongArray? = null) {
        hide(v)
        (0 until v.childCount).forEach { i ->
            v.getChildAt(i)
                .animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delays?.getOrNull(i) ?: (delay + i * 70L))
                .setDuration(620)
                .setInterpolator(ARRIVE)
                .start()
        }
    }

    /** [again]: rebuild even when [to] is the step on screen (another file picked on the review). */
    private fun go(to: Int, again: Boolean = false) {
        if (to !in steps.indices || to == at && !again) return
        val forward = to > at
        at = to
        a.store.data.edit().putString(WELCOME_STEP, steps[at]).apply()
        if (steps[at] != "review") {
            steps.remove("review")
            picked = null
        }
        stage.getChildAt(stage.childCount - 1)?.let { old ->
            old.animate()
                .alpha(0f)
                .translationY((if (forward) -20 else 20) * dp)
                .setStartDelay(0)
                .setDuration(200)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { stage.removeView(old) }
                .start()
        }
        val next = build(steps[at])
        stage.addView(next)
        if (ValueAnimator.areAnimatorsEnabled()) reveal(next, 160)
        place(animate = true)
    }

    // The import has happened by the widgets step: Back there is Skip, never back to choosing a file.
    fun back() = if (steps[at] == "widgets") skipWidgets() else if (at > 0) go(at - 1) else finish()

    /** The widgets stay "Tap to add" spots, and nothing asks for them later on its own. */
    private fun skipWidgets() {
        a.store.data.edit().remove(RESTORING_WIDGETS).apply()
        finish()
    }

    fun resumed() {
        if (steps[at] == "home" && a.isDefaultHome()) postDelayed({ go(at + 1) }, 250)
        // Every widget is back (or the user stopped): lift away onto the finished home.
        // The stored flag, not memory: Android may have restarted Kairo while a widget's setup screen was open.
        if (steps[at] == "widgets" && !a.store.data.getBoolean(RESTORING_WIDGETS, false) && tag != null)
            postDelayed({ finish() }, 300)
    }

    /** Android's own "use as home app" prompt (10+), or its default-apps page. */
    private fun askHomeRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = a.getSystemService(android.app.role.RoleManager::class.java)
            if (
                roles != null &&
                    roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
                    runCatching {
                        a.startActivityForResult(
                            roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME),
                            MainActivity.REQ_HOME,
                        )
                    }
                        .isSuccess
            )
                return
        }
        runCatching { a.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun pick(key: String) = a.pickDocument(key)

    private fun done() =
        a.store.data
            .edit()
            .putBoolean(WELCOME, false)
            .remove(WELCOME_STEP)
            .remove(WELCOME_IMPORT)
            .remove(WELCOME_PICKS)
            .commit()

    /** An import or restore went through: home starts again from what was stored, without the welcome. */
    private fun begin() {
        done()
        a.recreate()
    }

    /** Start fresh: the words go, then the whole room opens onto the home already laid out under it. */
    fun finish() {
        done()
        tag = null
        isClickable = false
        stage.animate().alpha(0f).setDuration(180).start()
        mark.animate().alpha(0f).scaleX(mark.scaleX * 0.8f).scaleY(mark.scaleY * 0.8f).setDuration(260).start()
        animate()
            .alpha(0f)
            .scaleX(1.08f)
            .scaleY(1.08f)
            .setStartDelay(140)
            .setDuration(460)
            .setInterpolator(ARRIVE)
            .withEndAction { (parent as? ViewGroup)?.removeView(this) }
            .start()
        a.depth.applySystemBarAppearance(force = true, welcoming = false)
        a.chrome.reconcile()
    }
}

/**
 * Kairo's mark arriving on its ground, with the light it gives off ([onLight], 0 to 1): the plate's rings sink one after
 * the other, the glass falls into them and bounces, the K draws itself on it and a light crosses.
 */
class EmblemView(a: KairoActivity, risen: Boolean, private val onLight: (Float) -> Unit) : View(a) {
    /** Seconds into the arrival. */
    private var t = if (risen || !ValueAnimator.areAnimatorsEnabled()) LAST else 0f
    private var played = t == LAST
    /** Runs as the arrival starts (the words follow it). */
    var onRise: (() -> Unit)? = null
    private val emblem = a.markEmblem(framed = true)
    private val breath = Breath()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    // Once the window is in front: on a cold start Android's opening transition would otherwise hide the arrival.
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (hasWindowFocus()) play()
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) play()
    }

    private fun play() {
        if (played) return
        played = true
        onRise?.invoke()
        ValueAnimator.ofFloat(0f, LAST)
            .apply {
                duration = (LAST * 1000).toLong()
                startDelay = 150
                interpolator = null // linear: each part eases itself below
                addUpdateListener {
                    t = it.animatedValue as Float
                    invalidate()
                }
            }
            .start()
    }

    private fun part(from: Float, lasting: Float) = ((t - from) / lasting).coerceIn(0f, 1f)

    private fun settle(x: Float) = 1 - (1 - x).pow(3)

    /** Falls and bounces to rest. */
    private fun bounce(x: Float) = if (x >= 1f) 1f else 1f - exp(-6f * x) * cos(8.5f * x)

    override fun onDraw(c: Canvas) {
        onLight(settle(part(0.4f, 1.4f)))
        for (i in 0..1) emblem.sunk[i] = settle(part(0.15f + i * 0.2f, 0.6f))
        val fall = part(0.75f, 0.8f)
        emblem.glass = minOf(1f, fall * 3)
        emblem.zoom = 1.45f - 0.45f * bounce(fall)
        val drawn = part(1.25f, 1.4f)
        emblem.bar = settle((drawn / 0.45f).coerceIn(0f, 1f))
        emblem.chevron = settle(((drawn - 0.35f) / 0.5f).coerceIn(0f, 1f))
        emblem.sweep = part(2.45f, 0.9f)
        // The light comes round as the mark arrives and rests where the still mark has it.
        emblem.turn = (0.62f + (t - LAST) / 3f + 2f) % 1f
        // Once arrived, the OLED breathes.
        if (t >= LAST) breath.drive(this, emblem)
        val side = (width * 0.76f).roundToInt()
        val left = (width - side) / 2
        val top = (height - side) / 2
        emblem.setBounds(left, top, left + side, top + side)
        emblem.draw(c)
    }

    private companion object {
        const val LAST = 3.4f
    }
}

/**
 * An imported layout in miniature: its first page and dock in their cells, with the apps' own icons, folder previews
 * and widget spots drawn dashed. The icons land one after another when it first shows.
 */
class LayoutPreview(
    private val a: MainActivity,
    layout: ImportedLayout,
    private val cols: Int,
    private val rows: Int,
    private val dockCols: Int,
    private val widthDp: Float = 196f,
    private val showDock: Boolean = true,
    /** The subgrid factor the items are in, when it isn't the imported layout's own on/off (home's own: 1, 2 or 4). */
    subFactor: Int = 0,
) : View(a) {
    private val dp = a.dp
    private val inks = Inks(a.markDay)
    private val f = if (subFactor > 0) subFactor else if (layout.subgrid) 2 else 1

    private class Tile(val item: Item, val icon: android.graphics.drawable.Drawable?)

    private val tiles =
        layout.items
            .filter { it.page == 0 || (showDock && it.page == -1) }
            .sortedWith(compareBy({ if (isDock(it.page)) 1 else 0 }, { it.y }, { it.x }))
            .map { Tile(it, iconOf(it)?.let { d -> d.constantState?.newDrawable(resources)?.mutate() ?: d }) }
    private var p = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f
    private val frame =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = inks.edge
            strokeWidth = dp
        }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inks.veil(0x0F) }
    private val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inks.veil(0x1F)
            strokeWidth = dp
        }
    private val dash =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = inks.veil(0x8C)
            strokeWidth = dp
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(4 * dp, 3 * dp), 0f)
        }
    private val pad = 12 * dp
    private val gap = 14 * dp

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun iconOf(item: Item) =
        if (item.isWidgetSlot) a.repo.apps.values.firstOrNull { it.pkg == item.pkg }?.let(a.repo::icon)
        else a.resolve(item)?.second

    private val cellW
        get() = (width - 2 * pad) / cols

    private val cellH
        get() = cellW * 1.22f

    override fun onMeasure(w: Int, h: Int) {
        val width = (widthDp * dp).toInt()
        val cw = (width - 2 * pad) / cols
        val extra = if (showDock) cw * 1.22f + gap else 0f
        setMeasuredDimension(width, (2 * pad + cw * 1.22f * rows + extra).toInt())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (p == 1f) return
        ValueAnimator.ofFloat(0f, 1f)
            .apply {
                duration = 500L + tiles.size * 70L
                startDelay = 380
                interpolator = null
                addUpdateListener {
                    p = it.animatedValue as Float
                    invalidate()
                }
            }
            .start()
    }

    override fun onDraw(c: Canvas) {
        val r = 24 * dp
        c.drawRoundRect(dp / 2, dp / 2, width - dp / 2, height - dp / 2, r, r, glass)
        c.drawRoundRect(dp / 2, dp / 2, width - dp / 2, height - dp / 2, r, r, frame)
        val dockTop = pad + cellH * rows + gap
        if (showDock) c.drawLine(pad + cellW, dockTop - gap / 2, width - pad - cellW, dockTop - gap / 2, line)
        val n = tiles.size.coerceAtLeast(1)
        tiles.forEachIndexed { i, t ->
            // Each lands in turn, slightly overshooting its size as it settles.
            val start = i / n.toFloat() * 0.6f
            val k = ((p - start) / 0.4f).coerceIn(0f, 1f)
            if (k <= 0f) return@forEachIndexed
            val q = k - 1
            val grow = 1 + 2.2f * q * q * q + 1.2f * q * q
            val it = t.item
            val left: Float
            val top: Float
            val w: Float
            val h: Float
            if (isDock(it.page)) {
                w = (width - 2 * pad) / dockCols
                h = cellH
                left = pad + it.x * w
                top = dockTop
            } else {
                left = pad + it.x * cellW / f
                top = pad + it.y * cellH / f
                w = it.w * cellW / f
                h = it.h * cellH / f
            }
            val cx = left + w / 2
            val cy = top + h / 2
            c.save()
            c.scale(grow, grow, cx, cy)
            val alpha = (255 * k).toInt()
            if (it.isWidgetSlot) {
                dash.alpha = (140 * k).toInt()
                c.drawRoundRect(left + 2 * dp, top + 2 * dp, left + w - 2 * dp, top + h - 2 * dp, 8 * dp, 8 * dp, dash)
            }
            t.icon?.let { d ->
                val s = minOf(w, h) * if (it.isWidgetSlot) 0.34f else 0.66f
                d.setBounds((cx - s / 2).toInt(), (cy - s / 2).toInt(), (cx + s / 2).toInt(), (cy + s / 2).toInt())
                d.alpha = alpha
                d.draw(c)
            }
            c.restore()
        }
    }
}

/**
 * The drawer an import leaves, in miniature beside [LayoutPreview]: the search bar, the tabs (in their colours), then
 * the folders and the apps that will show, in the imported columns, over a background as see-through as the import
 * sets. ponytail: icons keep the current shape and have no labels; the review's rows say the rest.
 */
class DrawerPreview(private val a: MainActivity, backup: ImportedBackup, private val widthDp: Float) : View(a) {
    private val dp = a.dp
    private val inks = Inks(a.markDay)
    private val settings = backup.settings
    private val cols = settings["drawerCols"]?.toIntOrNull() ?: a.looks.int("drawerCols")
    private val groups = mergedGroups(groupsFromJson(a.store.data.getString("groups", "[]")!!), backup.drawer.groups)
    private val tabColors =
        listOf<Int?>(null) +
            groups
                .filter { it.type == GroupType.TAB }
                .map { g -> g.color?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() } }
    private val icons: List<android.graphics.drawable.Drawable> = run {
        val hidden = a.store.strings("hidden") + backup.drawer.hidden
        // In the drawer's own order (drawerList), with the imported names: never a second copy of the rule.
        val launches = a.launches()
        val ranks = drawerRanks(groups, "", a.store.strings("drawerOrder").toList())
        val facts =
            a.repo.apps.values.associate {
                it.key to
                    SortKey(
                        backup.drawer.labels[it.key] ?: a.repo.label(it),
                        it.info.firstInstallTime,
                        launches.optInt(it.key),
                        ranks[it.key] ?: Int.MAX_VALUE,
                    )
            }
        val apps = a.repo.apps.values.filter { it.key !in hidden }.map { it to facts.getValue(it.key) }
        val folders =
            groups
                .filter { it.type == GroupType.FOLDER }
                .map { g ->
                    g to
                        folderSortKey(
                            g.name,
                            g.apps.filter { it !in hidden }.mapNotNull { facts[it] },
                            ranks[folderOrderKey(g.name)] ?: Int.MAX_VALUE,
                        )
                }
        drawerList<Any>(apps, folders, a.looks.drawerOrdering()).take(cols * 12).map {
            when (it) {
                is Group -> a.groupIcon(it.apps)
                else -> a.repo.icon(it as App).let { d -> d.constantState?.newDrawable(resources)?.mutate() ?: d }
            }
        }
    }
    private val opacity = (settings["drawerAlpha"] ?: a.looks.str("drawerAlpha")).toIntOrNull() ?: 100
    private var p = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f
    private val frame =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = inks.edge
            strokeWidth = dp
        }
    private val glass =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inks.veil(10 + 40 * opacity / 100)
        }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pad = 10 * dp

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension((widthDp * dp).toInt(), getDefaultSize(suggestedMinimumHeight, h))

    private var anim: ValueAnimator? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (p == 1f || anim?.isRunning == true) return
        anim =
            ValueAnimator.ofFloat(0f, 1f)
                .apply {
                    duration = 600
                    startDelay = 380
                    addUpdateListener {
                        p = it.animatedValue as Float
                        invalidate()
                    }
                }
                .also { it.start() }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val r = 24 * dp
        c.drawRoundRect(dp / 2, dp / 2, width - dp / 2, height - dp / 2, r, r, glass)
        c.drawRoundRect(dp / 2, dp / 2, width - dp / 2, height - dp / 2, r, r, frame)
        val k = (255 * p).toInt()
        fill.color = inks.text
        fill.alpha = k
        c.drawRoundRect(
            pad + 4 * dp,
            pad + 8 * dp,
            width - pad - 4 * dp,
            pad + 18 * dp,
            5 * dp,
            5 * dp,
            fill,
        ) // search bar
        val chipW = (width - 2 * pad - 8 * dp - 2 * 4 * dp) / 3
        tabColors.take(3).forEachIndexed { i, color -> // All apps, then the first tabs
            fill.color = color ?: if (i == 0) inks.text else inks.edge
            fill.alpha = k
            val left = pad + 4 * dp + i * (chipW + 4 * dp)
            c.drawRoundRect(left, pad + 23 * dp, left + chipW, pad + 30 * dp, 4 * dp, 4 * dp, fill)
        }
        val safeCols = cols.coerceAtLeast(1)
        val cell = (width - 2 * pad) / safeCols
        if (cell <= 0f) return
        val top = pad + 36 * dp
        val rows = maxOf(0, ((height - top - pad) / cell).toInt())
        icons.take(rows * safeCols).forEachIndexed { i, d ->
            val s = cell * 0.7f
            val cx = pad + (i % safeCols + 0.5f) * cell
            val cy = top + (i / safeCols + 0.5f) * cell
            // Drawn at its own size and scaled: a folder tile's layers have fixed sizes and wouldn't shrink with its
            // bounds.
            val n = (d.intrinsicWidth.takeIf { it > 0 } ?: s.toInt()).coerceAtLeast(1)
            c.save()
            c.translate(cx - s / 2, cy - s / 2)
            c.scale(s / n, s / n)
            d.setBounds(0, 0, n, n)
            d.alpha = k
            d.draw(c)
            c.restore()
        }
    }
}
