package com.n4ssd.kairolauncher.home

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.importer.RESTORING_WIDGETS
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.editLayout
import com.n4ssd.kairolauncher.model.isDock
import com.n4ssd.kairolauncher.model.itemsFromJson
import com.n4ssd.kairolauncher.model.itemsToJson
import com.n4ssd.kairolauncher.model.labelOrder
import com.n4ssd.kairolauncher.model.matchScore
import com.n4ssd.kairolauncher.model.restoredWidgets
import com.n4ssd.kairolauncher.model.withWidgets
import com.n4ssd.kairolauncher.ui.legend
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.onHold
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.searchField
import com.n4ssd.kairolauncher.ui.seedWidgetColors
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import kotlin.math.ceil
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.ui.dressButton

/** Where a widget being added will land once Android's bind and setup screens return (#146, #185). */
enum class WidgetTarget(val key: String) {
    HOME("home"),
    NOW("now"),
    SEARCH_BAR("searchBar");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: HOME
    }
}

const val SEARCH_WIDGET_ID = "searchWidgetId"

/**
 * Home-screen widgets: their views and stacks, and the pick, bind, configure and place flow. Owns the state of a widget
 * mid-setup.
 */
class WidgetFlow(private val a: MainActivity) {
    /**
     * The widget being bound or configured. Saved, because the launcher can be killed while the other app's screen is
     * open.
     */
    var pendingWidget: Pair<Int, AppWidgetProviderInfo>? = null
        set(v) {
            field = v
            a.store.data
                .edit()
                .putString(
                    "pendingWidget",
                    v?.let {
                        "${it.first} ${it.second.provider.flattenToString()} ${a.um.getSerialNumberForUser(it.second.profile)}"
                    } ?: "",
                )
                .apply()
        }

    /** Kept across render(), so a widget isn't inflated again (and reset) whenever any item changes. */
    private val widgetFrames = HashMap<Int, WidgetFrame>()

    /** Widget IDs waiting on an active Undo snackbar, so startup sweep doesn't free them prematurely. */
    val undoWidgetIds = HashSet<Int>()

    /** Forgets the kept views of every widget not in [ids]. */
    fun keepViews(ids: Set<Int>) {
        widgetFrames.keys.retainAll(ids)
        tints.keys.retainAll(ids)
    }

    /** The colour each kept widget view was last recoloured from ("" the phone's), so it's redrawn only on a change. */
    private val tints = HashMap<Int, String>()

    fun widgetView(item: Item): View? {
        val info = a.awm.getAppWidgetInfo(item.widgetId) ?: return null
        // Android's own widget padding, scaled by the widget's own Padding or else Widget padding (0–200%, as
        // Lawnchair; #121).
        val pad = if (item.pad >= 0) item.pad else a.looks.int("widgetPadding")
        return hostFrame(item.widgetId, info, pad / 100f, item.tint)
    }

    /**
     * The frame holding widget [id]'s view, made once and reused; [pad] scales Android's own widget padding, and [tint]
     * ("" for the phone's) recolours it on Android 12+.
     */
    @Suppress("DEPRECATION")
    private fun hostFrame(id: Int, info: AppWidgetProviderInfo, pad: Float, tint: String = ""): WidgetFrame? {
        // A frame that was in a stack still sits in it, moved aside or hidden.
        widgetFrames[id]?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.translationX = 0f
            it.visibility = View.VISIBLE
            (it.getChildAt(0) as? AppWidgetHostView)?.let { hv -> style(id, hv, info, pad, tint) }
            return it
        }
        // A widget whose view can't be made leaves its cells empty this time; it must not take home down.
        val hv: AppWidgetHostView =
            runCatching { a.host.createView(a.applicationContext, id, info) }
                .onFailure {
                    android.util.Log.w("Kairo", "widget ${info.provider.flattenToShortString()}: no view", it)
                }
                .getOrNull() ?: return null
        val d = AppWidgetHostView.getDefaultPaddingForWidget(a, info.provider, null)
        tints.remove(id) // a new view has the phone's colours
        style(id, hv, info, pad, tint)
        hv.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                // On initial layout (0 -> size), AppWidgetHostView already inflated its cached RemoteViews for the
                // saved size; posting reportSize avoids a redundant ~5 ms RemoteViews#applyActions during frame 1.
                // The frame outlives a rebuild, so this is checked against the view and not home's lifetime.
                if (ol == 0 && or == 0 && ot == 0 && ob == 0)
                    hv.post { if (hv.isAttachedToWindow && !a.isDestroyed) reportSize(hv, d) }
                else reportSize(hv, d)
            }
        }
        roundCorners(hv, a.looks.int("widgetRadius") * a.dp)
        return WidgetFrame(a).apply { addView(hv) }.also { widgetFrames[id] = it }
    }

    /** Shows [item]'s widget with [pct] percent of Android's padding, before it is saved. */
    fun previewPadding(item: Item, pct: Int) {
        val hv = widgetFrames[item.widgetId]?.getChildAt(0) as? AppWidgetHostView ?: return
        val info = a.awm.getAppWidgetInfo(item.widgetId) ?: return
        style(item.widgetId, hv, info, pct / 100f, item.tint)
    }

    /** [hv]'s padding, [pad] times Android's own, and on Android 12+ its colours from [tint] when that changed. */
    @Suppress("DEPRECATION")
    private fun style(id: Int, hv: AppWidgetHostView, info: AppWidgetProviderInfo, pad: Float, tint: String) {
        val d = AppWidgetHostView.getDefaultPaddingForWidget(a, info.provider, null)
        val p = Rect((d.left * pad).toInt(), (d.top * pad).toInt(), (d.right * pad).toInt(), (d.bottom * pad).toInt())
        (hv as? WidgetHostView)?.pad = p
        if (p != Rect(hv.paddingLeft, hv.paddingTop, hv.paddingRight, hv.paddingBottom)) {
            hv.setPadding(p.left, p.top, p.right, p.bottom)
            reportSize(hv, d) // the room inside changed, and the layout listener only sees the frame's size
        }
        // Android 17 refuses a launcher's widget colours (see HomeMenus' Color).
        if (Build.VERSION.SDK_INT < 31 || Build.VERSION.SDK_INT > 36 || (tints[id] ?: "") == tint) return
        tints[id] = tint
        val seed = runCatching { Color.parseColor(tint) }.getOrNull()
        // Android writes the colours as a small overlay file, and only from the main thread.
        val policy = android.os.StrictMode.allowThreadDiskWrites()
        try {
            if (seed != null) hv.setColorResources(seedWidgetColors(seed)) else hv.resetColorResources()
        } finally {
            android.os.StrictMode.setThreadPolicy(policy)
        }
    }

    /** Tells the widget the room it has inside its padding, in dp. [d]: Android's own widget padding. */
    @Suppress("DEPRECATION")
    private fun reportSize(hv: AppWidgetHostView, d: Rect) {
        // updateAppWidgetSize takes Android's own padding off what it is given, so that goes back on first.
        val w = ((hv.width - hv.paddingLeft - hv.paddingRight + d.left + d.right) / a.dp).toInt()
        val h = ((hv.height - hv.paddingTop - hv.paddingBottom + d.top + d.bottom) / a.dp).toInt()
        if (w <= 0 || h <= 0) return
        // Android 12+: the size list, which widgets with a layout per size choose from (the old call sends none).
        if (android.os.Build.VERSION.SDK_INT >= 31)
            hv.updateAppWidgetSize(android.os.Bundle(), listOf(android.util.SizeF(w.toFloat(), h.toFloat())))
        else hv.updateAppWidgetSize(null, w, h, w, h)
    }

    /**
     * Rounds the card a widget draws, not its cell (#109): that card often sits inside the cell, so clipping the cell
     * missed its corners. As Launcher3's rounded-corner enforcement: the widget's own background view is rounded, and a
     * widget that already clips its background is left alone.
     */
    private fun roundCorners(hv: AppWidgetHostView, radius: Float) {
        if (radius <= 0) return
        val box = android.graphics.Rect()
        hv.outlineProvider =
            object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(box, radius)
            }
        // On each layout of the widget itself (its views come and go with its updates, and each change lays the host
        // out again), not of the whole window: that walked every widget's views on every layout pass.
        hv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val bg = widgetBackground(hv)
            if (bg == null || bg.id == android.R.id.background && bg.clipToOutline) {
                hv.clipToOutline = false
                return@addOnLayoutChangeListener
            }
            val was = android.graphics.Rect(box)
            box.set(0, 0, bg.width, bg.height)
            var v: View = bg
            while (v !== hv) {
                box.offset(v.left, v.top)
                v = v.parent as? View ?: return@addOnLayoutChangeListener
            }
            hv.clipToOutline = true
            if (box != was) hv.invalidateOutline()
        }
    }

    /**
     * The view that draws a widget's card: the one marked as its background, else the first view down with a
     * background. Only children that take up space count: Glance pads its views with hidden stubs and zero-width sizers
     * (#109).
     */
    private fun widgetBackground(hv: ViewGroup): View? {
        val marked = ArrayList<View>()
        fun walk(v: View) {
            if (v.id == android.R.id.background) marked += v
            (v as? ViewGroup)?.let { g -> repeat(g.childCount) { walk(g.getChildAt(it)) } }
        }
        walk(hv)
        if (marked.size == 1) return marked[0]
        var v = hv.getChildAt(0) ?: return null
        while (v.background == null && v is ViewGroup) {
            val g: ViewGroup = v
            v =
                (0 until g.childCount).map(g::getChildAt).singleOrNull {
                    it.visibility == View.VISIBLE && it.width > 0 && it.height > 0
                } ?: break
        }
        return v
    }

    /** Which widget of each stack shows, by the stack's first widget id; back to the first after a restart. */
    private val stackShown = HashMap<Int, Int>()

    /** The widget a stack shows now (a lone widget's own). */
    fun shownWidget(item: Item) = item.widgetIds.getOrElse(stackShown[item.widgetId] ?: 0) { item.widgetId }

    fun stackView(item: Item): View? {
        val shown =
            item.widgetIds.mapNotNull { id ->
                widgetView(Item(0, 0, 0, widgetId = id, pad = item.pad, tint = item.tint))?.let { id to it }
            }
        if (shown.size < 2) return shown.firstOrNull()?.second
        val start = shown.indexOfFirst { it.first == shownWidget(item) }.coerceAtLeast(0)
        return WidgetStack(a, shown.map { it.second }, start, a.looks.color("labelColor")) {
            stackShown[item.widgetId] = item.widgetIds.indexOf(shown[it].first)
        }
    }

    /** The widget a dragged widget is over, the size it would land at there: dropped there, they stack. */
    fun stackTarget(cell: CellLayout, px: Float, py: Float, payload: Any?): Item? {
        val moving = payload as? Item
        if (!a.drag.dragMoved || moving == null || !moving.isWidget) return null
        val (w, h) = dropSpan(moving, isDock(cell.page), a.sub, cell.cols, cell.rows)
        val (fx, fy) = cell.cellAt(px, py)
        return cell
            .viewAt(fx, fy)
            ?.let { a.viewItems[it] }
            ?.takeIf { it != moving && it.isWidget && it.w == w && it.h == h }
    }

    /** Takes the shown widget out of its stack to the first free spot (this page first), as a widget of its own. */
    fun unstack(item: Item) {
        val id = shownWidget(item)
        val cols = a.looks.cols * a.sub
        val rows = a.looks.rows * a.sub
        // A dock stack counts whole dock columns: on home it takes sub-cells.
        val (w, h) = dropSpan(item, toDock = false, a.sub, cols, rows)
        val spot = firstFreeSpot(a.items.filter { !isDock(it.page) }, a.pageLayout.pages, cols, rows, w, h, item.page)
        if (spot == null) {
            a.toast(R.string.no_room)
            return
        }
        val i = a.items.indexOf(item)
        if (i < 0) return // a second tap while the menu fades: the first already took it out
        stackShown.remove(item.widgetId)
        // Its look from before it was stacked; the front one (no entry of its own) keeps the stack's.
        val own = item.children.firstOrNull { it.widgetId == id } ?: item
        a.editItems {
            it[i] = item.withWidgets(item.widgetIds - id)!!
            it += Item(spot.page, spot.x, spot.y, w, h, widgetId = id, pad = own.pad, tint = own.tint)
        }
        a.workspace.snapTo(spot.page)
    }

    /** Widget ID currently replacing the built-in home search bar, or -1 when using Kairo's pill (#185). */
    val searchBarWidgetId: Int
        get() = a.store.data.getInt(SEARCH_WIDGET_ID, -1)

    /** Replaces the built-in home search bar with [id] (or restores Kairo's pill for <= 0) and rebuilds home. */
    fun setSearchBarWidget(id: Int) {
        val old = searchBarWidgetId
        if (old > 0 && old != id) {
            widgetFrames.remove(old)
            a.host.deleteAppWidgetId(old)
        }
        a.store.data.edit().apply { if (id > 0) putInt(SEARCH_WIDGET_ID, id) else remove(SEARCH_WIDGET_ID) }.apply()
        a.rebuild()
    }

    /**
     * Inflates or reuses the replacement search bar widget inside a zero-padding [WidgetFrame] so it sits flush in the
     * persistent search bar slot without wasted vertical grid margin (#185). Returns null if unset or uninstalled.
     */
    fun searchBarWidgetView(): View? {
        val id = searchBarWidgetId
        if (id <= 0) return null
        val info = a.awm.getAppWidgetInfo(id) ?: return null
        return hostFrame(id, info, 0f)?.apply {
            onHold { a.searchBarMenu() }
        }
    }

    /** Every widget ID referenced anywhere in Kairo, used by both view caching and orphan cleanup. */
    fun heldWidgetIds(): Set<Int> = buildSet {
        a.items.forEach { addAll(it.widgetIds) }
        a.store.load(a.sub).items.forEach { addAll(it.widgetIds) }
        // The other screen's widgets (cover or inner) are held too: they are bound, just not on this screen.
        a.store.otherItems(a.sub).forEach { addAll(it.widgetIds) }
        a.nowCards().forEach { addAll(it.widgetIds) }
        addAll(undoWidgetIds)
        pendingWidget?.first?.let(::add)
        searchBarWidgetId.takeIf { it > 0 }?.let(::add)
    }

    /** Where the widget being added will land, persisted across activity restarts during bind/configure. */
    private var widgetTarget: WidgetTarget
        get() {
            val saved = a.store.data.getString("widgetTarget", null)
            return if (saved != null) WidgetTarget.of(saved)
            else if (a.store.data.getBoolean("widgetToNow", false)) WidgetTarget.NOW else WidgetTarget.HOME
        }
        set(v) {
            a.store.data
                .edit()
                .putString("widgetTarget", v.key)
                .putBoolean("widgetToNow", v == WidgetTarget.NOW)
                .apply()
        }

    /**
     * Every profile's widget providers: installedProviders lists only this user's, which leaves work-profile widgets
     * out.
     */
    private fun providers(): List<AppWidgetProviderInfo> =
        a.launcherApps.profiles.flatMap { u ->
            runCatching { a.awm.getInstalledProvidersForProfile(u) }.getOrDefault(emptyList())
        }

    /** Apps that have widgets, as "package serial", for the app menu; listed again when the app list is reloaded. */
    private var withWidgets: Pair<Map<String, App>, Set<String>>? = null

    /** Whether [app] has widgets. Asking Android lists every provider on the device, too slow for each long-press. */
    fun hasWidgets(app: App): Boolean {
        val apps = a.repo.apps
        val known =
            withWidgets?.takeIf { it.first === apps }?.second
                ?: providers()
                    .map { "${it.provider.packageName} ${a.um.getSerialNumberForUser(it.profile)}" }
                    .toSet()
                    .also { withWidgets = apps to it }
        return "${app.pkg} ${app.serial}" in known
    }

    /** [pkg] and [user]: only that app's widgets. [target]: where the picked widget lands. */
    fun pickWidget(
        pkg: String? = null,
        toNow: Boolean = false,
        user: android.os.UserHandle? = null,
        target: WidgetTarget = if (toNow) WidgetTarget.NOW else WidgetTarget.HOME,
    ) {
        // Here, not in each menu: a gesture or an action shortcut can ask for it too. A Now card isn't the home layout.
        if (a.locked && target != WidgetTarget.NOW) {
            a.layoutLock.ask()
            return
        }
        widgetTarget = target
        pendingSlot = null // a spot whose setup never reported back must not catch this widget
        val order = labelOrder()
        val page = a.pages[a.workspace.current]
        fun ownerOf(key: Pair<String, android.os.UserHandle>) =
            a.repo.apps.values.firstOrNull { it.pkg == key.first && it.info.user == key.second }
        val me = android.os.Process.myUserHandle()
        // Apps' own "add a shortcut" screens (Contacts' Direct dial) sit with their widgets; home only, as a Now card
        // holds widgets. PackageManager sees the personal profile only.
        val legacy =
            if (target != WidgetTarget.HOME || user != null && user != me) emptyList()
            else
                a.packageManager.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0).map {
                    it.activityInfo
                }
        // One row per app and profile: a work app's widgets are a row of their own, with the work badge on its icon.
        // Each entry is a widget's AppWidgetProviderInfo or a shortcut screen's ActivityInfo, with its name.
        val groups =
            (providers().map { Triple(it.provider.packageName, it.profile, it as Any) } +
                    legacy.map { Triple(it.packageName, me, it as Any) })
                .filter { (p, u, _) -> (pkg == null || p == pkg) && (user == null || u == user) }
                .groupBy { (p, u, _) -> p to u }
                .map { (key, list) ->
                    val p = key.first
                    Triple(
                        key,
                        ownerOf(key)?.let(a.repo::label)
                            ?: runCatching {
                                    a.packageManager
                                        .getApplicationLabel(a.packageManager.getApplicationInfo(p, 0))
                                        .toString()
                                }
                                .getOrDefault(p),
                        list
                            .map { (_, _, e) ->
                                e to
                                    when (e) {
                                        is AppWidgetProviderInfo -> e.loadLabel(a.packageManager)
                                        else -> (e as ActivityInfo).loadLabel(a.packageManager).toString()
                                    }
                            }
                            .sortedWith(
                                compareBy<Pair<Any, String>> { it.first is ActivityInfo }.thenBy(order) { it.second },
                            ),
                    )
                }
                .sortedWith(compareBy(order) { it.second })
        fun counted(entries: List<Pair<Any, String>>): String {
            val w = entries.count { it.first is AppWidgetProviderInfo }
            val s = entries.size - w
            return listOfNotNull(
                    a.resources.getQuantityString(R.plurals.widget_count, w, w).takeIf { w > 0 },
                    a.resources.getQuantityString(R.plurals.shortcut_count, s, s).takeIf { s > 0 },
                )
                .joinToString(" · ")
        }
        val previewH = (120 * a.dp).toInt()
        lateinit var d: android.app.AlertDialog
        /**
         * What a widget looks like in the picker, as Launcher3 shows it: the preview the system or the widget's app
         * generates (Android 15), the widget's preview layout (Android 12), its preview image, or its app's icon. The
         * first two are the real widget, drawn at the size it takes on this grid and shrunk to fit [maxW] x [maxH].
         */
        // Widgets bound only to be looked at: freed when the window closes.
        val liveIds = ArrayList<Int>()
        fun realPreview(info: AppWidgetProviderInfo, maxW: Int, maxH: Int): View? {
            val (w, h) =
                widgetSpan(
                    info.targetCells(),
                    info.minWidth,
                    info.minHeight,
                    page.cellW.toFloat(),
                    page.cellH.toFloat(),
                    page.cols,
                    page.rows,
                    a.sub,
                )
            val pw = (w * page.cellW).coerceAtLeast(1)
            val ph = (h * page.cellH).coerceAtLeast(1)
            /** [content] drawn at the widget's size on this grid, shrunk to fit; only a look, never a target of taps. */
            fun framed(content: View): View {
                val k = minOf(maxW.toFloat() / pw, maxH.toFloat() / ph, 1f)
                val inner = android.widget.FrameLayout(a)
                inner.addView(content, android.widget.FrameLayout.LayoutParams(-1, -1))
                inner.pivotX = 0f
                inner.pivotY = 0f
                inner.scaleX = k
                inner.scaleY = k
                inner.isClickable = false
                inner.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                return android.widget.FrameLayout(a).apply {
                    addView(inner, android.widget.FrameLayout.LayoutParams(pw, ph))
                    layoutParams = LinearLayout.LayoutParams((pw * k).toInt(), (ph * k).toInt())
                }
            }
            // The preview the system or the widget's app generates (Android 15), then its preview layout (Android 12),
            // drawn through a widget host view as Launcher3 does: the app's own resources and the widget's padding.
            val remote =
                (if (Build.VERSION.SDK_INT >= 35)
                    runCatching {
                            a.awm.getWidgetPreview(
                                info.provider,
                                info.profile,
                                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                            )
                        }
                        .getOrNull()
                else null)
                    ?: (if (Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0)
                        android.widget.RemoteViews(info.provider.packageName, info.previewLayout)
                    else null)
            if (remote != null) {
                val hv =
                    runCatching {
                            AppWidgetHostView(a).apply {
                                setAppWidget(-1, info)
                                updateAppWidget(remote)
                            }
                        }
                        .getOrNull()
                if (hv != null) return framed(hv)
            }
            // Its preview image, when it has one.
            info.loadPreviewImage(a, 0)?.let { img ->
                return ImageView(a).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    maxHeight = maxH
                    setImageDrawable(img)
                }
            }
            // None of those (Samsung's own widgets): the widget itself, bound for the look of it where Android lets
            // Kairo bind without asking ("Always allow"), as Samsung's picker does.
            val live =
                runCatching {
                        val id = a.host.allocateAppWidgetId()
                        if (!a.awm.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
                            a.host.deleteAppWidgetId(id)
                            return@runCatching null
                        }
                        liveIds += id
                        a.host.createView(a.applicationContext, id, info)
                    }
                    .getOrNull()
            return live?.let(::framed)
        }
        /** [realPreview], or the widget's app icon when there is nothing of the widget to show. */
        fun previewOf(info: AppWidgetProviderInfo, maxW: Int, maxH: Int): View =
            realPreview(info, maxW, maxH)
                ?: ImageView(a).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    maxHeight = maxH
                    setImageDrawable(info.loadIcon(a, 0))
                }
        fun widgetRow(info: AppWidgetProviderInfo, label: String) =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                val pad = (16 * a.dp).toInt()
                setPadding(pad * 3 / 2, pad / 2, pad * 3 / 2, pad / 2)
                background = a.pressable(null)
                previewOf(info, (a.resources.displayMetrics.widthPixels * 0.7f).toInt(), previewH).let {
                    addView(it, it.layoutParams ?: LinearLayout.LayoutParams(-2, -2))
                }
                val (w, h) =
                    widgetSpan(
                        info.targetCells(),
                        info.minWidth,
                        info.minHeight,
                        page.cellW.toFloat(),
                        page.cellH.toFloat(),
                        page.cols,
                        page.rows,
                        a.sub,
                    )
                val size = "${cellCount(w, a.sub)}×${cellCount(h, a.sub)}"
                addView(
                    TextView(context).apply {
                        setTextColor(a.m3.onSurface)
                        textSize = 14f
                        setPadding(0, pad / 4, 0, 0)
                        text = "$label ($size)"
                    },
                )
                contentDescription = "$label ($size)"
                // Once: a second tap before the sheet closes would allocate a second widget and open a second bind
                // screen.
                setOnClickListener {
                    if (d.isShowing) {
                        d.dismiss()
                        addWidget(info)
                    }
                }
            }
        // A shortcut screen: its own icon and name; a tap runs it, and its result lands as an added widget would.
        fun row(entry: Pair<Any, String>): View =
            when (val e = entry.first) {
                is AppWidgetProviderInfo -> widgetRow(e, entry.second)
                else ->
                    a.listItem((e as ActivityInfo).loadIcon(a.packageManager), entry.second, appIcon = true) {
                        if (d.isShowing) {
                            d.dismiss()
                            createShortcut(e)
                        }
                    }
            }
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val scroll = android.widget.ScrollView(a).apply { addView(list) }
        val iconsByGroup = groups.associateWith { (key, _, _) ->
            ownerOf(key)?.let(a.repo::icon)
                ?: runCatching { a.packageManager.getApplicationIcon(key.first) }.getOrNull()
        }
        val sheetH = (a.resources.displayMetrics.heightPixels * 0.78f).toInt()
        // One window, two pages: the apps that have widgets, then one app's widgets to swipe through and add.
        val frame = android.widget.FrameLayout(a)
        fun sizeOf(info: AppWidgetProviderInfo): String {
            val (w, h) =
                widgetSpan(
                    info.targetCells(),
                    info.minWidth,
                    info.minHeight,
                    page.cellW.toFloat(),
                    page.cellH.toFloat(),
                    page.cols,
                    page.rows,
                    a.sub,
                )
            return "${cellCount(w, a.sub)}×${cellCount(h, a.sub)}"
        }
        fun add(e: Any) {
            if (!d.isShowing) return
            d.dismiss()
            if (e is AppWidgetProviderInfo) addWidget(e) else createShortcut(e as ActivityInfo)
        }
        lateinit var showList: () -> Unit
        /** One app's widgets as pages to swipe, with the name and size under each, and the Add button below. */
        fun showDetail(group: Triple<Pair<String, android.os.UserHandle>, String, List<Pair<Any, String>>>, back: Boolean) {
            val entries = group.third
            val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            val pad = (20 * a.dp).toInt()
            column.addView(
                LinearLayout(a).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(pad / 2, pad / 2, pad, pad / 2)
                    if (back)
                        addView(
                            ImageView(a).apply {
                                setImageDrawable(a.symbol("right"))
                                scaleX = -1f
                                contentDescription = a.getString(R.string.back)
                                setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
                                background = a.pressable(null, 24 * a.dp)
                                setOnClickListener { showList() }
                            },
                            LinearLayout.LayoutParams((48 * a.dp).toInt(), (48 * a.dp).toInt()),
                        )
                    else setPadding(pad, pad / 2, pad, pad / 2)
                    iconsByGroup[group]?.let {
                        addView(
                            ImageView(a).apply { setImageDrawable(it) },
                            LinearLayout.LayoutParams((40 * a.dp).toInt(), (40 * a.dp).toInt()).apply {
                                marginEnd = (12 * a.dp).toInt()
                            },
                        )
                    }
                    addView(
                        LinearLayout(a).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(a.text(group.second, 18f, a.m3.onSurface, medium = true))
                            addView(a.text(counted(entries), 13f, a.m3.onSurfaceVariant))
                        },
                    )
                },
            )
            val pager = android.widget.HorizontalScrollView(a).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val pages = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            pager.addView(pages)
            for ((e, label) in entries) {
                pages.addView(
                    LinearLayout(a).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(pad, 0, pad, 0)
                        if (e is AppWidgetProviderInfo)
                            previewOf(e, (a.resources.displayMetrics.widthPixels * 0.72f).toInt(), (sheetH * 0.4f).toInt()).let {
                                addView(it, it.layoutParams ?: LinearLayout.LayoutParams(-2, -2))
                            }
                        else
                            addView(
                                ImageView(a).apply {
                                    adjustViewBounds = true
                                    scaleType = ImageView.ScaleType.FIT_CENTER
                                    maxHeight = (72 * a.dp).toInt()
                                    setImageDrawable((e as ActivityInfo).loadIcon(a.packageManager))
                                },
                                LinearLayout.LayoutParams(-2, -2),
                            )
                        addView(
                            a.text(label, 17f, a.m3.onSurface, medium = true).apply {
                                gravity = Gravity.CENTER
                                setPadding(0, pad, 0, 0)
                            },
                        )
                        if (e is AppWidgetProviderInfo)
                            addView(
                                a.text(sizeOf(e), 14f, a.m3.onSurfaceVariant).apply {
                                    gravity = Gravity.CENTER
                                    setPadding(0, pad / 5, 0, 0)
                                    contentDescription = "$label (${sizeOf(e)})"
                                },
                            )
                    },
                    LinearLayout.LayoutParams(1, -1),
                )
            }
            column.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))
            // Dots under the pages, the current one long.
            val dots = LinearLayout(a).apply { gravity = Gravity.CENTER }
            var current = 0
            fun paintDots() {
                dots.removeAllViews()
                if (entries.size < 2) return
                entries.indices.forEach { i ->
                    dots.addView(
                        View(a).apply {
                            background =
                                a.rounded(if (i == current) a.m3.primary else a.m3.outlineVariant, 4 * a.dp)
                        },
                        LinearLayout.LayoutParams(((if (i == current) 20 else 8) * a.dp).toInt(), (8 * a.dp).toInt())
                            .apply { setMargins((3 * a.dp).toInt(), 0, (3 * a.dp).toInt(), 0) },
                    )
                }
            }
            paintDots()
            column.addView(dots, LinearLayout.LayoutParams(-1, -2).apply { topMargin = pad / 2 })
            // Pages as wide as the window, set once it is measured; a lift of the finger settles on the nearest.
            pager.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
                val w = r - l
                for (i in 0 until pages.childCount)
                    pages.getChildAt(i).layoutParams = (pages.getChildAt(i).layoutParams as LinearLayout.LayoutParams).apply { width = w }
            }
            fun settle() {
                val w = pager.width.coerceAtLeast(1)
                val i = ((pager.scrollX + w / 2) / w).coerceIn(0, entries.size - 1)
                pager.smoothScrollTo(i * w, 0)
            }
            pager.setOnTouchListener { _, ev ->
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL)
                    pager.postDelayed({ settle() }, 60)
                false
            }
            pager.setOnScrollChangeListener { _, x, _, _, _ ->
                val i = ((x + pager.width / 2) / pager.width.coerceAtLeast(1)).coerceIn(0, entries.size - 1)
                if (i != current) {
                    current = i
                    paintDots()
                }
            }
            column.addView(
                a.text(a.getString(R.string.menu_add), 16f, a.m3.onSurface, medium = true).apply {
                    gravity = Gravity.CENTER
                    minHeight = (52 * a.dp).toInt()
                    a.dressButton(this, VIOLET)
                    setOnClickListener { add(entries[current].first) }
                },
                LinearLayout.LayoutParams(-1, -2).apply { setMargins(pad, pad / 2, pad, pad / 2) },
            )
            frame.removeAllViews()
            frame.addView(column, android.widget.FrameLayout.LayoutParams(-1, -1))
        }
        // Design C: a row of popular widgets, then the apps in alphabetical order with their letters and an A-Z index.
        val popularH = (84 * a.dp).toInt()
        val indexBar =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
        fun letterOf(name: String): String {
            val c = java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar()
            return if (c != null && c in 'A'..'Z') c.toString() else "#"
        }
        fun popularRow(): View? {
            if (!a.looks.on("widgetPopular")) return null
            val counts = a.store.launches()
            val ranked =
                groups
                    .filter { g -> g.third.any { it.first is AppWidgetProviderInfo } }
                    .sortedByDescending { g -> counts.optInt(ownerOf(g.first)?.key ?: "") }
                    .take(6)
            val picks =
                ranked.mapNotNull { g ->
                    (g.third.firstOrNull { it.first is AppWidgetProviderInfo })?.let { Triple(g, it.first as AppWidgetProviderInfo, it.second) }
                }
            if (picks.isEmpty()) return null
            val row = LinearLayout(a).apply { setPadding((20 * a.dp).toInt(), 0, (12 * a.dp).toInt(), 0) }
            for ((g, info, name) in picks) {
                val tile =
                    LinearLayout(a).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        background = a.pressable(null)
                        setPadding((6 * a.dp).toInt(), (4 * a.dp).toInt(), (6 * a.dp).toInt(), (4 * a.dp).toInt())
                        setOnClickListener { showDetail(g, true) }
                    }
                val box =
                    android.widget.FrameLayout(a).apply {
                        background = a.rounded(a.m3.surfaceHigh, 14 * a.dp)
                        setPadding((6 * a.dp).toInt(), (6 * a.dp).toInt(), (6 * a.dp).toInt(), (6 * a.dp).toInt())
                    }
                val pv = previewOf(info, (132 * a.dp).toInt(), popularH - (12 * a.dp).toInt())
                box.addView(
                    pv,
                    android.widget.FrameLayout.LayoutParams(pv.layoutParams?.width ?: -2, pv.layoutParams?.height ?: -2, Gravity.CENTER),
                )
                tile.addView(box, LinearLayout.LayoutParams(-2, popularH))
                tile.addView(a.text(name, 12.5f, a.m3.onSurface, medium = true).apply {
                    maxLines = 1
                    maxWidth = (132 * a.dp).toInt()
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                tile.addView(a.text(sizeOf(info), 11.5f, a.m3.onSurfaceVariant))
                row.addView(tile)
            }
            return LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    a.text(a.getString(R.string.widgets_popular).uppercase(), 12f, a.m3.primary, medium = true).apply {
                        letterSpacing = 0.08f
                        setPadding((24 * a.dp).toInt(), (4 * a.dp).toInt(), 0, (8 * a.dp).toInt())
                    },
                )
                addView(android.widget.HorizontalScrollView(a).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(row)
                })
            }
        }
        fun fill(query: String) {
            list.removeAllViews()
            indexBar.removeAllViews()
            scroll.scrollTo(0, 0)
            val searching = query.isNotBlank()
            val matched = filterWidgets(groups, query, { it.second }, { it.third }, { it.second })
            if (matched.isEmpty()) {
                val pad = (24 * a.dp).toInt()
                list.addView(
                    a.text(a.getString(R.string.widgets_no_match), 14f, a.m3.onSurfaceVariant).apply {
                        gravity = Gravity.CENTER
                        setPadding(pad, pad, pad, pad)
                    },
                )
                return
            }
            if (!searching) popularRow()?.let { list.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * a.dp).toInt() }) }
            val headers = LinkedHashMap<String, View>()
            for ((group, widgets) in matched) {
                val (_, app, _) = group
                val icon = iconsByGroup[group]
                if (searching) {
                    // A search lists the matching widgets under their app, each added with a tap.
                    list.addView(a.listItem(icon, app, counted(widgets), appIcon = true, onClick = null))
                    widgets.forEach { list.addView(row(it)) }
                    continue
                }
                val letter = letterOf(app)
                if (letter !in headers) {
                    val h =
                        a.text(letter, 14f, a.m3.primary, medium = true).apply {
                            setPadding((24 * a.dp).toInt(), (12 * a.dp).toInt(), 0, (2 * a.dp).toInt())
                        }
                    headers[letter] = h
                    list.addView(h)
                }
                val chevron =
                    ImageView(a).apply {
                        setImageDrawable(a.symbol("right"))
                        if (layoutDirection == View.LAYOUT_DIRECTION_RTL) scaleX = -1f
                    }
                list.addView(a.listItem(icon, app, counted(widgets), chevron, appIcon = true) { showDetail(group, true) })
            }
            // The A-Z index on the right edge: a touch or a drag along it scrolls to that letter.
            if (headers.size > 3) {
                headers.keys.forEach { l ->
                    indexBar.addView(
                        a.text(l, 10.5f, a.m3.primary, medium = true).apply { gravity = Gravity.CENTER },
                        LinearLayout.LayoutParams((18 * a.dp).toInt(), 0, 1f),
                    )
                }
                indexBar.setOnTouchListener { v, e ->
                    val i = (e.y / v.height * headers.size).toInt().coerceIn(0, headers.size - 1)
                    headers.values.elementAt(i).let { scroll.scrollTo(0, it.top) }
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    true
                }
            }
        }
        showList = {
            fill("")
            val search =
                a.searchField(a.getString(R.string.search_widgets)).apply {
                    addTextChangedListener(
                        object : android.text.TextWatcher {
                            override fun afterTextChanged(e: android.text.Editable?) = fill(e.toString().trim())

                            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}

                            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                        },
                    )
                }
            frame.removeAllViews()
            frame.addView(
                LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        search,
                        LinearLayout.LayoutParams(-1, -2).apply {
                            setMargins((24 * a.dp).toInt(), (4 * a.dp).toInt(), (24 * a.dp).toInt(), (8 * a.dp).toInt())
                        },
                    )
                    addView(
                        android.widget.FrameLayout(a).apply {
                            addView(scroll, android.widget.FrameLayout.LayoutParams(-1, -1))
                            addView(
                                indexBar,
                                android.widget.FrameLayout.LayoutParams((22 * a.dp).toInt(), -1, Gravity.END).apply {
                                    topMargin = (8 * a.dp).toInt()
                                    bottomMargin = (8 * a.dp).toInt()
                                },
                            )
                        },
                        LinearLayout.LayoutParams(-1, 0, 1f),
                    )
                },
                android.widget.FrameLayout.LayoutParams(-1, -1),
            )
        }
        // One app (or none): straight to its widgets, no list to go through.
        if (groups.size == 1) showDetail(groups[0], false) else showList()
        frame.minimumHeight = sheetH
        d =
            a.sheet().setTitle(R.string.widgets).setView(frame).create().also {
                it.setOnDismissListener { liveIds.forEach(a.host::deleteAppWidgetId) }
                it.show()
            }
    }

    /** Runs an app's own "add a shortcut" screen; the pin request it answers with comes back as REQ_SHORTCUT. */
    fun createShortcut(info: ActivityInfo) {
        if (!a.launcherApps.hasShortcutHostPermission()) return a.toast(R.string.shortcut_requires_home)
        runCatching {
            a.startActivityForResult(
                Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(ComponentName(info.packageName, info.name)),
                MainActivity.REQ_SHORTCUT,
            )
        }
    }

    /** The provider an imported widget's spot asks for, if its app is installed. */
    fun slotProvider(slot: Item): AppWidgetProviderInfo? =
        ComponentName(slot.pkg, slot.cls).let { c ->
            runCatching { a.awm.getInstalledProvidersForProfile(a.repo.userOf(slot.user)) }
                .getOrNull()
                ?.firstOrNull { it.provider == c }
        }

    /** An imported widget's spot: dashed outline, the widget's app icon and name, and a tap to add it. */
    fun widgetSlotView(item: Item): View {
        val info = slotProvider(item)
        val name = info?.loadLabel(a.packageManager) ?: item.cls.substringAfterLast('.')
        val radius = maxOf(16f, a.looks.int("widgetRadius").toFloat()) * a.dp
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val p = (8 * a.dp).toInt()
            setPadding(p, p, p, p)
            background =
                a.pressable(
                    GradientDrawable().apply {
                        cornerRadius = radius
                        setColor(0x40000000)
                        setStroke((1.5f * a.dp).toInt(), 0x99FFFFFF.toInt(), 6 * a.dp, 4 * a.dp)
                    },
                    radius,
                    Color.WHITE,
                )
            info?.loadIcon(a, resources.displayMetrics.densityDpi)?.let { d ->
                addView(
                    ImageView(context).apply { setImageDrawable(d) },
                    LinearLayout.LayoutParams((36 * a.dp).toInt(), (36 * a.dp).toInt()),
                )
            }
            addView(
                a.text(name, 13f, Color.WHITE).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setShadowLayer(4 * a.dp, 0f, a.dp, 0x66000000)
                    setPadding(0, (6 * a.dp).toInt(), 0, 0)
                },
            )
            addView(
                a.legend(
                        a.getString(if (info == null) R.string.widget_slot_missing else R.string.widget_slot_add),
                        10f,
                        0xCCFFFFFF.toInt(),
                    )
                    .apply {
                        maxLines = 1
                        gravity = Gravity.CENTER
                        setShadowLayer(4 * a.dp, 0f, a.dp, 0x66000000)
                    },
            )
            contentDescription = a.getString(R.string.widget_slot_describe, name)
            setOnClickListener { restoreWidget(item) }
        }
    }

    /**
     * An imported widget's spot while its new widget goes through Android's bind and setup screens; kept across
     * restarts.
     */
    var pendingSlot: Item?
        get() =
            a.store.data
                .getString("pendingSlot", "")!!
                .takeIf { it.isNotEmpty() }
                ?.let { runCatching { itemsFromJson(it).firstOrNull() }.getOrNull() }
        set(v) {
            a.store.data.edit().putString("pendingSlot", v?.let { itemsToJson(listOf(it)) } ?: "").apply()
        }

    /** Puts a new widget from the same provider into an imported widget's spot. */
    private fun restoreWidget(slot: Item) {
        val info =
            slotProvider(slot)
                ?: run {
                    a.toast(R.string.widget_slot_missing_toast)
                    return
                }
        pendingSlot = slot
        widgetTarget = WidgetTarget.HOME // left set by a Now or search-bar picker that was backed out of
        addWidget(info)
    }

    /**
     * After an import: fills the widget spots one by one. Once the user allows Kairo to add widgets ("Always allow"),
     * each binds without asking; widgets with a setup screen show it. Stops at the first "no" or cancel.
     */
    fun restoreNextWidget() {
        if (!a.store.data.getBoolean(RESTORING_WIDGETS, false)) return
        val next = a.items.firstOrNull { it.isWidgetSlot && slotKey(it) !in skippedSlots && slotProvider(it) != null }
        if (next != null) {
            restoreWidget(next)
            return
        }
        skippedSlots.clear()
        a.store.data.edit().remove(RESTORING_WIDGETS).apply()
        a.refreshWelcome()
    }

    /**
     * Whether Android already lets Kairo add widgets without asking ("Always allow" was ticked once): tried on the
     * first of [slots] whose app is here, with an ID handed back at once. False when none is.
     */
    fun mayBindWidgets(slots: List<Item>): Boolean {
        val info = slots.firstNotNullOfOrNull { if (it.isWidgetSlot) slotProvider(it) else null } ?: return false
        val id = a.host.allocateAppWidgetId()
        return runCatching { a.awm.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }
            .getOrDefault(false)
            .also { a.host.deleteAppWidgetId(id) }
    }

    /**
     * Spots whose widget's own setup screen was backed out of during this restore: they stay "Tap to add", the rest go
     * on.
     */
    private val skippedSlots = HashSet<String>()

    private fun slotKey(slot: Item) = "${slot.page} ${slot.x} ${slot.y}"

    /** Backed out of a widget's setup screen: drop that widget, keep its spot, and go on to the next one. */
    fun skipWidget() {
        pendingWidget?.let { a.host.deleteAppWidgetId(it.first) }
        pendingWidget = null
        pendingSlot?.let { skippedSlots += slotKey(it) }
        pendingSlot = null
        restoreNextWidget()
    }

    private fun addWidget(info: AppWidgetProviderInfo) {
        val id = a.host.allocateAppWidgetId()
        pendingWidget = id to info
        if (a.awm.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) configureWidget()
        else
            runCatching {
                a.startActivityForResult(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
                    MainActivity.REQ_BIND,
                )
            }
                .onFailure { cancelWidget() }
    }

    fun configureWidget() {
        val (id, info) = pendingWidget ?: return
        // A setup screen that's missing or closed to us throws: the widget is then placed without it. As Launcher3, one
        // the
        // widget marks optional is skipped when it can be opened later (Settings in the widget's menu).
        val optional =
            android.os.Build.VERSION.SDK_INT >= 31 &&
                info.widgetFeatures.let { f ->
                    f and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0 &&
                        f and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
                }
        if (
            info.configure == null ||
                optional ||
                runCatching {
                    a.host.startAppWidgetConfigureActivityForResult(
                        a,
                        id,
                        0,
                        MainActivity.REQ_CONFIG,
                        balActivityOptions(),
                    )
                }
                    .isFailure
        )
            placeWidget()
    }

    fun placeWidget() {
        val (id, info) = pendingWidget ?: return
        val page = a.pages[a.workspace.current]
        // After a restart the result arrives before the first layout; with no cell size yet the widget would fill the
        // page.
        if (page.width == 0) {
            // On the window, not the page: a rebuild before the first layout replaces the page, and its listener with
            // it.
            val window = a.window.decorView
            window.viewTreeObserver.addOnGlobalLayoutListener(
                object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        window.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        // After this layout pass: views added during it (the widget, and render()'s dock) were never
                        // laid out.
                        window.post { if (!a.isDestroyed) placeWidget() }
                    }
                },
            )
            return
        }
        pendingWidget = null
        val target = widgetTarget
        widgetTarget = WidgetTarget.HOME
        when (target) {
            WidgetTarget.NOW -> {
                a.saveNowCards(a.nowCards() + Item(0, 0, 0, widgetId = id))
                if (a.overlay?.kind == OverlayKind.NOW) a.reopenNow()
                return
            }
            WidgetTarget.SEARCH_BAR -> {
                setSearchBarWidget(id)
                return
            }
            WidgetTarget.HOME -> {}
        }
        pendingSlot?.let { slot ->
            pendingSlot = null
            val i = a.items.indexOfFirst { it.isWidgetSlot && it.page == slot.page && it.x == slot.x && it.y == slot.y }
            if (i < 0) a.host.deleteAppWidgetId(id)
            else
                a.replace(
                    i,
                    Item(slot.page, slot.x, slot.y, slot.w, slot.h, widgetId = id, pad = slot.pad, tint = slot.tint),
                )
            restoreNextWidget()
            return
        }
        val (w, h) =
            widgetSpan(
                info.targetCells(),
                info.minWidth,
                info.minHeight,
                page.cellW.toFloat(),
                page.cellH.toFloat(),
                page.cols,
                page.rows,
                a.sub,
            )
        if (!a.addItem(Item(a.workspace.current, 0, 0, w, h, widgetId = id), quiet = true)) {
            a.host.deleteAppWidgetId(id)
            a.toast(R.string.no_room)
        }
    }

    fun cancelWidget() {
        pendingWidget?.let { a.host.deleteAppWidgetId(it.first) }
        pendingWidget = null
        pendingSlot = null
        a.store.data.edit().remove(RESTORING_WIDGETS).apply()
        a.refreshWelcome()
    }

    fun resizeWidget(item: Item) {
        val v = a.views[item] ?: return
        val cell = v.parent as? CellLayout ?: return
        // The clock and imported widget slots resize directly; a gone widget with no live sibling has nothing to
        // resize.
        if (!item.isClock && !item.isWidgetSlot && item.widgetIds.none { a.awm.getAppWidgetInfo(it) != null }) return
        // As Nova, every widget resizes both ways and down to a single cell, whatever its resizeMode and minResize
        // say (#74, #115): the grid's half cells are finer than a widget declares, and the user sees what still fits.
        val minW = if (item.isClock) minOf(2 * a.sub, item.w) else 1
        val minH = if (item.isClock) minOf(a.sub, item.h) else 1
        if (a.touchExploring) resizeByList(cell, item, v, minW, minH) else a.showResize(cell, item, v, minW, minH)
    }

    /** TalkBack can't drag the resize handles: the sizes that fit from the widget's top corner, as a list. */
    private fun resizeByList(
        cell: CellLayout,
        item: Item,
        v: View,
        minW: Int,
        minH: Int,
    ) {
        val unit = if (isDock(item.page)) 1 else a.sub
        val sizes =
            widgetSizes(item.x, item.y, minW, minH, cell.cols, cell.rows)
                .filter { (w, h) -> a.looks.on("widgetOverlap") || cell.isFree(item.x, item.y, w, h, ignore = v) }
                // Subgrid: whole-cell steps only, or the list runs to a hundred entries.
                .filter { (w, h) -> (w == item.w || w % unit == 0) && (h == item.h || h % unit == 0) }
        a.sheet()
            .setTitle(R.string.resize)
            .setItems(
                sizes
                    .map { (w, h) ->
                        "${cellCount(w, unit)} × ${cellCount(h, unit)}"
                            .let { if (w == item.w && h == item.h) a.getString(R.string.resize_current, it) else it }
                    }
                    .toTypedArray(),
            ) { _, i ->
                val (w, h) = sizes[i]
                val at = a.items.indexOf(item)
                if (at < 0) return@setItems // gone while the list was open
                a.replace(at, item.copy(w = w, h = h))
            }
            .show()
    }

    /**
     * After a restore: widget IDs belong to the install that made them. The ones this install doesn't own (another
     * phone's, or freed by an import or reset since) become spots that add the same widget again, when its app is
     * installed.
     */
    fun dropForeignWidgets() {
        val s = a.looks.sub // the restored setting; load converts the restored layout to it
        val providerOf: (Int) -> String? = {
            a.awm.getAppWidgetInfo(it)?.provider?.let { p -> "${p.packageName}/${p.className}" }
        }
        a.store.editLayout(s) { l ->
            l.copy(items = restoredWidgets(l.items, providerOf) { slotProvider(it) != null })
        }
        val homeWidgetIds = a.store.load(s).items.flatMap { it.widgetIds }.toSet()
        val cards = a.nowCards()
        val keptCards = cards.filter { c ->
            if (!c.isWidget) true
            else {
                val live = providerOf(c.widgetId)
                live != null &&
                    c.pkg.isNotEmpty() &&
                    c.cls.isNotEmpty() &&
                    live == "${c.pkg}/${c.cls}" &&
                    c.widgetId !in homeWidgetIds
            }
        }
        if (keptCards.size != cards.size) a.saveNowCards(keptCards)
        val searchId = searchBarWidgetId
        if (searchId > 0 && (providerOf(searchId) == null || searchId in homeWidgetIds)) {
            a.store.data.edit().remove(SEARCH_WIDGET_ID).apply()
        }
    }
}

/**
 * The sub-cells a new widget takes: its target cells if it gives them, else its minimum size over the cell size, within
 * the page. [cellW], [cellH], [cols] and [rows] are in sub-cells; the picker, placing and pinning all use this.
 */
fun widgetSpan(
    target: Pair<Int, Int>?,
    minW: Int,
    minH: Int,
    cellW: Float,
    cellH: Float,
    cols: Int,
    rows: Int,
    sub: Int,
): Pair<Int, Int> =
    (target?.first?.times(sub) ?: if (cellW > 0f) ceil(minW / cellW).toInt() else sub).coerceIn(1, cols) to
        (target?.second?.times(sub) ?: if (cellH > 0f) ceil(minH / cellH).toInt() else sub).coerceIn(1, rows)

/** [n] sub-cells as whole cells, with a fraction for a part cell: "2", "1½", "¾", "½". */
fun cellCount(n: Int, sub: Int): String {
    val part =
        when {
            n % sub == 0 -> ""
            sub == 4 && n % 4 == 1 -> "¼"
            sub == 4 && n % 4 == 3 -> "¾"
            else -> "½"
        }
    return if (part.isEmpty()) "${n / sub}" else "${(n / sub).takeIf { it > 0 }?.toString().orEmpty()}$part"
}

/**
 * Filters widget [groups] for search [query] (#184): an app whose name matches keeps all of its widgets; otherwise only
 * matching widgets stay, and groups with none are dropped. A blank query returns every group unchanged.
 */
fun <G, W> filterWidgets(
    groups: List<G>,
    query: String,
    appName: (G) -> String,
    widgetsOf: (G) -> List<W>,
    widgetLabel: (W) -> String,
): List<Pair<G, List<W>>> {
    val q = query.trim()
    if (q.isEmpty()) return groups.map { it to widgetsOf(it) }
    return groups.mapNotNull { g ->
        val all = widgetsOf(g)
        if (matchScore(appName(g), q) > 0) g to all
        else all.filter { matchScore(widgetLabel(it), q) > 0 }.takeIf { it.isNotEmpty() }?.let { g to it }
    }
}

/**
 * A widget's view that keeps the padding Kairo gave it. Android puts its own back whenever the widget's provider
 * changes (its app is updated), with no word to the launcher: the widget then sat in less room than the size its app
 * had been told, drawn too large and cut off, until Kairo restarted (#248).
 */
class WidgetHostView(context: Context) : AppWidgetHostView(context) {
    var pad: Rect? = null

    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(appWidgetId, info)
        pad?.let { setPadding(it.left, it.top, it.right, it.bottom) }
    }
}
