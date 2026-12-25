package com.n4ssd.kairolauncher.home

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RotateDrawable
import android.os.Bundle
import android.os.Process
import android.speech.RecognizerIntent
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.ActionService
import com.n4ssd.kairolauncher.BadgeService
import com.n4ssd.kairolauncher.FolderChild
import com.n4ssd.kairolauncher.GroupChild
import com.n4ssd.kairolauncher.HomeState
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SecretMode
import com.n4ssd.kairolauncher.activityName
import com.n4ssd.kairolauncher.drawer.EASE
import com.n4ssd.kairolauncher.icons.IconView
import com.n4ssd.kairolauncher.menuX
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Group
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.Outcome
import com.n4ssd.kairolauncher.model.labelOrder
import com.n4ssd.kairolauncher.model.name
import com.n4ssd.kairolauncher.model.popupItemsOf
import com.n4ssd.kairolauncher.model.shortcutAction
import com.n4ssd.kairolauncher.model.urlAction
import com.n4ssd.kairolauncher.settings.addToGroup
import com.n4ssd.kairolauncher.settings.appSwitches
import com.n4ssd.kairolauncher.settings.EditBody
import com.n4ssd.kairolauncher.settings.editApp
import com.n4ssd.kairolauncher.settings.editGroup
import com.n4ssd.kairolauncher.settings.editItem
import com.n4ssd.kairolauncher.showSettings
import com.n4ssd.kairolauncher.ui.tonalButton
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.onHold
import com.n4ssd.kairolauncher.ui.pickList
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.snackbar
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.viewBlur
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.VIOLET
import com.n4ssd.kairolauncher.ui.blend
import com.n4ssd.kairolauncher.ui.TAUPE
import com.n4ssd.kairolauncher.ui.STEEL
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.Hue
import com.n4ssd.kairolauncher.ui.CORAL
import com.n4ssd.kairolauncher.ui.TITLE_TAG
import com.n4ssd.kairolauncher.ui.windowFace
import com.n4ssd.kairolauncher.ui.glassButton
import com.n4ssd.kairolauncher.ui.PressDrop

/** The gestures' actions that only move about Kairo. */
private val SECRET_ACTIONS = setOf("drawer", "search", "now", "defaultpage")

/** The long-press menu, the home overview and menu, and the actions a gesture or a menu row can run. */
class HomeMenus(private val a: MainActivity) {
    // ---- Long-press menu ----

    fun showPopup(anchor: View, payload: Any?) {
        val rows = ArrayList<View>()
        val tiles = ArrayList<Triple<String, String, () -> Unit>>()
        fun row(
            icon: Drawable,
            text: String,
            summary: String? = null,
            long: ((View) -> Unit)? = null,
            click: () -> Unit,
        ) {
            // As Nova: a draggable row (a shortcut) shows a grip at its end.
            val grip =
                if (long != null && summary == null)
                    ImageView(a).apply { setImageDrawable(a.symbol("drag", a.m3.onSurfaceVariant, 20f)) }
                else null
            rows +=
                a.listItem(icon, text, summary, trailing = grip, dense = true, summaryLines = 2) {
                        closeMenu()
                        click()
                    }
                    .apply {
                        compact(this)
                        // A drag that starts here closes the menu once it moves (see trackDrag).
                        if (long != null)
                            onHold { v ->
                                long(v)
                                if (a.drag.dragSource !== v) closeMenu()
                            }
                    }
        }
        fun tile(sym: String, title: String, click: () -> Unit) {
            tiles += Triple(sym, title, click)
        }
        val item = payload as? Item
        val app = a.drag.appOf(payload)
        // Popup actions (popupItems): the optional tiles each show on home, in the drawer, or both.
        val place = if (payload is App || payload is GroupChild) "drawer" else "home"
        val chosen = popupItemsOf(a.looks.str("popupItems"))
        fun shown(action: String) = "$action.$place" in chosen
        // A pinned shortcut has no app item of its own: the app owning its package gives it the info tile and
        // notification
        // row (not that app's shortcuts or widgets). A shortcut inside a folder is the folder's child at its
        // index.
        val shortcut = item?.takeIf { it.isShortcut } ?: (payload as? FolderChild)?.child?.takeIf { it.isShortcut }
        val owner =
            app ?: shortcut?.let { s -> a.repo.apps.values.firstOrNull { it.pkg == s.pkg && it.serial == s.user } }
        if (app != null && a.looks.on("popupShortcuts"))
            a.repo.shortcutsFor(app).take(3).forEach { s ->
                row(
                    a.repo.shortcutIcon(s),
                    s.shortLabel?.toString() ?: "",
                    long = if (a.locked) null else { v -> a.drag.startDrag(v, s) },
                ) {
                    a.startShortcut(s.`package`, s.id, s.userHandle, anchor)
                }
            }
        if (owner != null && a.looks.on("popupNotifications")) {
            // The newest ones, as many as popupNotifMax says (Launcher3 shows one).
            BadgeService.byPackage[a.repo.badgeKey(owner.pkg, owner.serial)].orEmpty()
                .sortedByDescending { it.postTime }
                .take(a.looks.int("popupNotifMax").coerceIn(1, 3))
                .forEach { n ->
                    val extras = n.notification.extras
                    val title = runCatching { extras?.getCharSequence("android.title") }.getOrNull() ?: ""
                    val body = runCatching { extras?.getCharSequence("android.text") }.getOrNull() ?: ""
                    row(
                        a.symbol("notifications"),
                        title.toString(),
                        body.toString(),
                        long = { BadgeService.instance?.cancelNotification(n.key) },
                    ) {
                        runCatching { n.notification.contentIntent?.sendAllowed() }
                    }
                }
        }
        // One menu for every app, wherever it is (home, dock, drawer, a folder): see [appMenu].
        if (app != null) return appMenu(anchor, payload, app, rows, place, ::shown)
        // A home folder: the same shape, its own actions under "More".
        if (item != null && item.folder && !a.locked) return folderMenu(anchor, item, rows)
        when {
            item != null -> {
                val locked = a.locked
                if (!locked && !item.isBlock) tile("edit", a.getString(R.string.edit)) { a.editItem(item) }
                if (!locked && item.isBlock)
                    tile("resize", a.getString(R.string.resize)) { a.widgetFlow.resizeWidget(item) }
                // A widget's own settings change what it shows, not where it is, so a locked layout keeps them.
                val widget = if (item.isWidget) a.awm.getAppWidgetInfo(a.widgetFlow.shownWidget(item)) else null
                val reconfigurable =
                    widget?.configure != null &&
                        (android.os.Build.VERSION.SDK_INT < 28 ||
                            widget.widgetFeatures and
                                android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0)
                if (reconfigurable)
                    tile("settings", a.getString(R.string.settings)) {
                        runCatching {
                            a.host.startAppWidgetConfigureActivityForResult(
                                a,
                                a.widgetFlow.shownWidget(item),
                                0,
                                MainActivity.REQ_RECONFIG,
                                balActivityOptions(),
                            )
                        }
                            .onFailure { a.toast(R.string.cant_open, widget!!.loadLabel(a.packageManager)) }
                    }
                if (!locked && item.isWidget && item.children.isNotEmpty())
                    tile("widgets", a.getString(R.string.unstack)) { a.widgetFlow.unstack(item) }
                if (!locked && item.isWidget) {
                    tile("padding", a.getString(R.string.widget_padding)) { a.padWidget(item) }
                    // Below Android 12 there's no way to recolour another app's widget.
                    // shortcut: Android 17 refuses a launcher's widget colours ("no resources were overlaid"), so
                    // Color is left off there; open it to 37 once a recoloured widget changes on it.
                    if (android.os.Build.VERSION.SDK_INT in 31..36)
                        tile("palette", a.getString(R.string.menu_color)) { a.tintWidget(item) }
                }
                // Only where it shows: overlap on, and another item sharing its cells.
                if (!locked && item.isWidget && a.looks.on("widgetOverlap"))
                    drawnUnder(a.items, item)?.let { under ->
                        tile("layers", a.getString(if (under) R.string.bring_to_front else R.string.send_to_back)) {
                            a.restack(item, front = under)
                        }
                    }
                if (!locked && item.isClock) {
                    val big = a.views[item]?.tag == true
                    tile("clock", a.getString(if (big) R.string.glanceStyle_date else R.string.glanceStyle_clock)) {
                        a.looks["glanceStyle"] = if (big) "date" else "clock"
                        a.rebuild()
                    }
                }
                if (locked) tile("unlock", a.getString(R.string.unlock)) { a.layoutLock.ask() }
                else
                    tile("close", a.getString(R.string.remove)) {
                        a.removeItem(item)
                        a.render()
                    }
            }
            payload is Group -> {
                if (!a.locked)
                    tile("add", a.getString(R.string.menu_add)) { a.drag.groupItem(payload)?.let(a::addItem) }
                tile("edit", a.getString(R.string.edit)) { a.editGroup(payload) }
            }
            payload is FolderChild && !a.locked -> {
                val child = payload.child
                if (!child.isBlock)
                    tile("edit", a.getString(R.string.edit)) {
                        a.editItem(child, swipes = false, replace = { new ->
                            // Into the folder as it is now, at the place the child holds now.
                            a.folderOf(payload)?.let { f ->
                                f.children
                                    .indexOf(child)
                                    .takeIf { it >= 0 }
                                    ?.let { j ->
                                        a.setFolderChildren(f, f.children.toMutableList().apply { set(j, new) })
                                    }
                            }
                        })
                    }
                tile("close", a.getString(R.string.remove)) { a.removeFromFolder(payload) }
            }
            payload is FolderChild -> tile("unlock", a.getString(R.string.unlock)) { a.layoutLock.ask() }
        }
        if (owner != null) {
            // A pinned shortcut: its app's info page.
            tile("info", a.getString(R.string.app_info)) {
                runCatching {
                    a.launcherApps.startAppDetailsActivity(owner.info.componentName, owner.info.user, null, null)
                }
            }
        } else {
            // A greyed app (#173): its info page is where it is turned back on.
            (item ?: (payload as? FolderChild)?.child)
                ?.takeIf { !it.folder && !it.isBlock && it.pkg.isNotEmpty() }
                ?.let { i -> a.repo.appInfo(i)?.let { i to it } }
                ?.let { (i, info) ->
                    tile("info", a.getString(R.string.app_info)) {
                        runCatching {
                            a.launcherApps.startAppDetailsActivity(
                                ComponentName(info.packageName, i.cls.ifEmpty { info.packageName }),
                                android.os.UserHandle.getUserHandleForUid(info.uid),
                                null,
                                null,
                            )
                        }
                    }
                }
        }
        if (rows.isEmpty() && tiles.isEmpty()) return
        // Lined up with the icon itself, not its cell; clear of its label.
        val at =
            screenRect(anchor).apply {
                screenRect((anchor as? IconView)?.image ?: anchor).let {
                    left = it.left
                    right = it.right
                }
            }
        // An app's menu is always tiles, so it has the same shape for every app and the hand learns where each one is.
        // Others (folders, widgets) are rarer and vary: four or fewer read as rows (addActions).
        val head = menuHead(payload, owner)
        val grow = showMenu(at, narrow = rows.isEmpty(), anchorView = (anchor as? IconView)?.image ?: anchor) {
            rows.forEachIndexed { i, r ->
                // Separate (popupStyle): each shortcut and the notification are panels of their own.
                if (i > 0 && a.looks.str("popupStyle") == "separate") addView(hairline())
                addView(r)
            }
            if (rows.isNotEmpty() && tiles.isNotEmpty()) addView(hairline())
            // What it is on top, then round buttons.
            if (head != null) {
                addView(head, 0)
                addView(hairline(), 1)
            }
            addTiles(tiles, 4)
        }
        growMenu = grow
    }

    /**
     * The one long-press menu of an app, on home, in the dock, in the drawer or in a folder: its shortcuts ([rows]),
     * then round buttons in one row: Edit, Remove (Add, in the drawer), Info, Uninstall and More. Edit unfolds the editor in
     * place, More unfolds the rest. What doesn't apply where the app is simply isn't there.
     */
    private fun appMenu(
        anchor: View,
        payload: Any?,
        app: App,
        rows: List<View>,
        place: String,
        shown: (String) -> Boolean,
    ) {
        val locked = a.locked
        val homeBound = payload is Item || payload is FolderChild
        val buttons = ArrayList<Triple<String, String, () -> Unit>>()
        val toggleEdit: () -> Unit = { toggleEditor() }
        val toggleMore: () -> Unit = { toggleMore() }
        stayOpen += toggleEdit
        stayOpen += toggleMore
        if (!(locked && homeBound)) buttons += Triple("edit", a.getString(R.string.edit), toggleEdit)
        when {
            payload is Item && !locked -> buttons += Triple("close", a.getString(R.string.remove)) { a.removeItem(payload); a.render() }
            payload is FolderChild && !locked -> buttons += Triple("close", a.getString(R.string.remove)) { a.removeFromFolder(payload) }
            payload is GroupChild -> buttons += Triple("close", a.getString(R.string.remove)) { a.removeFromGroup(payload) }
            payload is App && !locked -> buttons += Triple("add", a.getString(R.string.menu_add)) { a.addToHome(app) }
            locked && homeBound -> buttons += Triple("unlock", a.getString(R.string.unlock)) { a.layoutLock.ask() }
        }
        buttons += Triple("info", a.getString(R.string.tile_info)) {
            runCatching { a.launcherApps.startAppDetailsActivity(app.info.componentName, app.info.user, null, null) }
        }
        // More: what is left, as rows; the store at the bottom.
        val more = ArrayList<Triple<String, String, () -> Unit>>()
        val favourites = a.store.strings("favourites")
        if (payload is App || payload is GroupChild)
            more += Triple("pin", a.getString(if (app.key in favourites) R.string.menu_unpin_favourite else R.string.menu_pin_favourite)) {
                val now = a.store.strings("favourites").toMutableList()
                if (app.key in now) now -= app.key else now += app.key
                a.store.putStrings("favourites", now)
                a.drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
            }
        if (payload is GroupChild && !locked) more += Triple("add", a.getString(R.string.menu_add)) { a.addToHome(app) }
        if (!locked && shown("widgets") && a.widgetFlow.hasWidgets(app))
            more += Triple("widgets", a.getString(R.string.widgets)) { a.widgetFlow.pickWidget(app.pkg, user = app.info.user) }
        if (shown("saveApk")) more += Triple("archive", a.getString(R.string.save_apk)) { saveApk(app) }
        val hidden = app.key in a.repo.spaces.hidden
        if (hidden || shown("hide"))
            more += Triple(if (hidden) "show" else "hide", a.getString(if (hidden) R.string.unhide else R.string.hide)) {
                toggleHidden(app.key)
            }
        if (payload is App || payload is GroupChild) more += Triple("tabs", a.getString(R.string.menu_group)) { a.addToGroup(app.key) }
        // From the frequent row: keep it out of it. Anywhere else, while it's kept out: the way back.
        val kept = app.key in a.store.unsuggested()
        if (kept || a.drawerOrNull?.suggests(app.key) == true)
            more += Triple(if (kept) "star" else "close", a.getString(if (kept) R.string.suggest_again else R.string.dont_suggest)) {
                suggest(app, kept)
            }
        val store = if (shown("store")) storePage(app) else null
        // Always in the row, never behind More or a setting: what the menu holds that matters most when it's missing.
        buttons += Triple("delete", a.getString(if (a.removable(app)) R.string.tile_uninstall else R.string.tile_disable)) {
            a.uninstall(app)
        }
        if (more.isNotEmpty() || store != null) buttons += Triple("more", a.getString(R.string.menu_more), toggleMore)
        val at =
            screenRect(anchor).apply {
                screenRect((anchor as? IconView)?.image ?: anchor).let {
                    left = it.left
                    right = it.right
                }
            }
        val grow = showMenu(at, narrow = rows.isEmpty(), anchorView = (anchor as? IconView)?.image ?: anchor) {
            rows.forEachIndexed { i, r ->
                if (i > 0 && a.looks.str("popupStyle") == "separate") addView(hairline())
                addView(r)
            }
            if (rows.isNotEmpty()) addView(hairline())
            addTiles(buttons, 5)
            editorBox = inlineEditor(payload, app).also { addView(it) }
            moreBox =
                LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    visibility = View.GONE
                    addView(hairline())
                    more.forEach { (sym, title, click) ->
                        addView(a.listItem(a.symbol(sym, a.m3.onSurfaceVariant), title, dense = true) {
                            closeMenu()
                            click()
                        }.also(::compact))
                    }
                    if (store != null) {
                        val pair =
                            LinearLayout(a).apply {
                                val p = (10 * a.dp).toInt()
                                setPadding(p, (4 * a.dp).toInt(), p, (4 * a.dp).toInt())
                            }
                        fun half(sym: String, title: String, click: () -> Unit) =
                            pill(sym, title, click).also { pair.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
                        half("download", a.getString(R.string.tile_store)) { startAny(store) }
                        addView(pair)
                    }
                }
                .also { addView(it) }
        }
        growMenu = grow
    }

    /** A home folder's menu: Edit, Remove and More (its own actions) as round buttons, as an app's. */
    private fun folderMenu(anchor: View, item: Item, rows: List<View>) {
        val buttons = ArrayList<Triple<String, String, () -> Unit>>()
        val toggleEdit: () -> Unit = { toggleEditor() }
        val toggleMore: () -> Unit = { toggleMore() }
        stayOpen += toggleEdit
        stayOpen += toggleMore
        buttons += Triple("edit", a.getString(R.string.edit), toggleEdit)
        buttons += Triple("close", a.getString(R.string.remove)) { a.removeItem(item); a.render() }
        val more = a.folderActions(item)
        if (more.isNotEmpty()) buttons += Triple("more", a.getString(R.string.menu_more), toggleMore)
        val at =
            screenRect(anchor).apply {
                screenRect((anchor as? IconView)?.image ?: anchor).let {
                    left = it.left
                    right = it.right
                }
            }
        growMenu =
            showMenu(at, narrow = true, anchorView = (anchor as? IconView)?.image ?: anchor) {
                addTiles(buttons, 5)
                editorBox = inlineEditor(item, null).also { addView(it) }
                moreBox =
                    LinearLayout(a).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = View.GONE
                        addView(hairline())
                        more.forEach { (sym, title, click) ->
                            addView(a.listItem(a.symbol(sym, a.m3.onSurfaceVariant), title, dense = true) {
                                closeMenu()
                                click()
                            }.also(::compact))
                        }
                    }
                        .also { addView(it) }
            }
    }

    /** Tiles that keep the menu open when tapped (Edit and More unfold inside it). */
    private val stayOpen = HashSet<() -> Unit>()

    /** What unfolds inside the open menu: the editor and the "More" rows, and the way to make the menu fit them. */
    private var editorBox: View? = null
    private var moreBox: View? = null
    private var growMenu: () -> Unit = {}

    private fun toggleEditor() {
        val box = editorBox ?: return
        moreBox?.visibility = View.GONE
        box.visibility = if (box.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        unfolded = box.visibility == View.VISIBLE
        growMenu()
    }

    private fun toggleMore() {
        val box = moreBox ?: return
        editorBox?.visibility = View.GONE
        box.visibility = if (box.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        unfolded = box.visibility == View.VISIBLE
        growMenu()
    }

    /**
     * The editor of an app or a folder, hidden until Edit is tapped: its icon and name, "More options" for the rest
     * (swipes, night icon, badge, animations), Reset and Save. The same panel as the Edit sheet, in the menu.
     */
    private fun inlineEditor(payload: Any?, app: App?): View =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val pad = (16 * a.dp).toInt()
            setPadding(pad, 0, pad, (10 * a.dp).toInt())
            val into: (EditBody, () -> Unit) -> Unit = { body, save ->
                addView(hairline().apply { (layoutParams as LinearLayout.LayoutParams).setMargins(-pad, (6 * a.dp).toInt(), -pad, (10 * a.dp).toInt()) })
                addView(body.header)
                if (body.hasRows()) {
                    val rows = body.rows
                    rows.visibility = View.GONE
                    val toggle =
                        a.text(a.getString(R.string.more_options), 14f, a.m3.primary, medium = true).apply {
                            setPadding(0, (12 * a.dp).toInt(), 0, (8 * a.dp).toInt())
                            setOnClickListener {
                                val open = rows.visibility != View.VISIBLE
                                rows.visibility = if (open) View.VISIBLE else View.GONE
                                text = a.getString(if (open) R.string.menu_less_options else R.string.more_options)
                                growMenu()
                            }
                        }
                    addView(toggle)
                    // The rows carry their own 16 dp inset: pulled out to the menu's edges.
                    addView(rows, LinearLayout.LayoutParams(-1, -2).apply { setMargins(-pad, 0, -pad, 0) })
                }
                addView(
                    LinearLayout(a).apply {
                        setPadding(0, (10 * a.dp).toInt(), 0, 0)
                        // Same height, one line each, so the two buttons line up whatever the font size.
                        fun button(label: String, click: () -> Unit) =
                            a.tonalButton(label, onClick = click).apply {
                                maxLines = 1
                                ellipsize = android.text.TextUtils.TruncateAt.END
                                setPadding((8 * a.dp).toInt(), 0, (8 * a.dp).toInt(), 0)
                            }
                        addView(
                            button(a.getString(R.string.reset)) { body.reset() },
                            LinearLayout.LayoutParams(0, (44 * a.dp).toInt(), 1f).apply { marginEnd = (8 * a.dp).toInt() },
                        )
                        addView(
                            button(a.getString(R.string.save)) {
                                closeMenu()
                                save()
                            },
                            LinearLayout.LayoutParams(0, (44 * a.dp).toInt(), 1f),
                        )
                    },
                )
            }
            when {
                payload is Item -> a.editItem(payload, into = into)
                payload is FolderChild ->
                    a.editItem(
                        payload.child,
                        swipes = false,
                        replace = { new ->
                            // Into the folder as it is now, at the place the child holds now.
                            a.folderOf(payload)?.let { f ->
                                f.children.indexOf(payload.child).takeIf { it >= 0 }?.let { j ->
                                    a.setFolderChildren(f, f.children.toMutableList().apply { set(j, new) })
                                }
                            }
                        },
                        into = into,
                    )
                app != null -> a.editApp(app, into = into)
            }
        }

    /** The open long-press or home menu, an overlay inside this window. */
    val menu
        get() = a.overlays.menu

    /** Touches go through at once; it only fades out. */
    fun closeMenu() = a.overlays.close(menu)

    /** [v]'s bounds in this window. */
    fun screenRect(v: View): Rect {
        val a = IntArray(2).also { v.getLocationInWindow(it) }
        val r = IntArray(2).also { this@HomeMenus.a.root.getLocationInWindow(it) }
        return Rect(a[0] - r[0], a[1] - r[1], a[0] - r[0] + v.width, a[1] - r[1] + v.height)
    }

    /**
     * A glass popover menu next to [anchor] (window coordinates): above it if there's room, else below. It reveals out
     * of the anchor. Drawn inside this window rather than as a PopupWindow: a drag started from another window never
     * delivers its end event here. A [narrow] menu (rows only) is Launcher3's 216dp; tiles need 264dp for their
     * legends. As Nova's: it lines up with the anchor's left edge (its right edge when that doesn't fit), and an arrow
     * points at it.
     */
    fun showMenu(anchor: Rect, narrow: Boolean = false, anchorView: View? = null, build: LinearLayout.() -> Unit): () -> Unit {
        // Wider with a larger system font size, so the tracked tile legends don't clip.
        val margin = (8 * a.dp).toInt()
        val w =
            minOf(
                ((if (narrow) NARROW else BROAD) * a.dp * maxOf(1f, a.resources.configuration.fontScale)).toInt(),
                a.root.width - 2 * margin,
            )
        menuWidth = w
        unfolded = false
        // popupStyle: one panel with round (Nova's off: 24 dp) or square (8 dp) corners, or each section its own panel.
        val look = a.looks.str("popupStyle")
        val separate = look == "separate"
        val box =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                val p = (6 * a.dp).toInt()
                setPadding(0, p, 0, p)
                build()
            }
        val content = if (separate) panels(box) else box
        val card =
            android.widget.ScrollView(a).apply {
                isVerticalScrollBarEnabled = false
                if (!separate) {
                    glass(this, (if (look == "square") 8 else 20) * a.dp)
                    clipToOutline = true
                }
                addView(content)
            }
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val maxH = maxOf((120 * a.dp).toInt(), a.root.height - a.insets.top - a.insets.bottom - 2 * margin)
        val full = minOf(content.measuredHeight, maxH)
        val x = menuX(anchor.left, anchor.right, w, a.root.width, margin)
        // Never over its icon: above it when the menu fits there (as Launcher3), else below, else on the side with more
        // room, shortened so it scrolls. [up]: the menu is below, its arrow pointing up.
        val roomAbove = anchor.top - margin - a.insets.top
        val roomBelow = a.root.height - a.insets.bottom - margin - (anchor.bottom + margin)
        var up = full > roomAbove && roomBelow > roomAbove
        val h = minOf(full, maxOf(if (up) roomBelow else roomAbove, (96 * a.dp).toInt()))
        var y = if (up) anchor.bottom + margin else anchor.top - margin - h
        // As Nova: an arrow joins the menu to its anchor, in the menu's own glass (or housing) with its hairline edge.
        // Its base overlaps the panel by the edge's width, covering the edge there so the two read as one shape.
        // ponytail: on Samsung's blur the arrow is the glass tint without the blur behind it; close, not identical.
        val glass = a.viewBlur
        val fill = if (glass) a.frostTint() else a.m3.surfaceHigh
        // The seam covers the glass's hairline, or the housing's 1 dp rim (housingFace).
        val aw = (20 * a.dp).toInt()
        val ah = (10 * a.dp).toInt()
        val seam = if (glass) maxOf(1, (a.dp / 2).roundToInt()) else a.dp.roundToInt() + 1
        val inset = (24 * a.dp).toInt() // clear of the panel's rounded corners
        val ax = (anchor.centerX() - aw / 2).coerceIn(x + inset, maxOf(x + inset, x + w - aw - inset))
        val arrow =
            object : View(a) {
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill }
                    val edge =
                        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = a.frostEdge()
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = a.dp / 2
                        }

                    override fun onDraw(c: android.graphics.Canvas) {
                        val wd = width.toFloat()
                        val tip = if (up) 0f else height.toFloat()
                        val base = if (up) ah.toFloat() else seam.toFloat()
                        c.drawPath(
                            android.graphics.Path().apply {
                                moveTo(0f, base)
                                lineTo(wd / 2, tip)
                                lineTo(wd, base)
                                close()
                            },
                            paint,
                        )
                        if (up) c.drawRect(0f, base, wd, height.toFloat(), paint)
                        else c.drawRect(0f, 0f, wd, base, paint)
                        if (glass) {
                            c.drawLine(0f, base, wd / 2, tip, edge)
                            c.drawLine(wd / 2, tip, wd, base, edge)
                        }
                    }
                }
                .apply {
                    elevation = card.elevation
                    outlineProvider = null
                }
        val shade =
            FrameLayout(a).apply {
                // Separate panels cast their shadows past the card's edges; a menu that scrolls keeps its clip.
                if (separate && content.measuredHeight <= maxH) {
                    clipChildren = false
                    card.clipChildren = false
                }
                setOnClickListener { closeMenu() }
                // No drag listener: a drag goes to the view under the finger, so a folder window reordering its icons
                // keeps
                // itself open (trackDrag's keepOverlay) instead of this full-screen shade closing it on the first move
                // (#1).
                // LEFT, not the default START: x is measured from the left edge in right-to-left languages too.
                addView(
                    card,
                    FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.LEFT).apply {
                        leftMargin = x
                        topMargin = y
                    },
                )
                addView(
                    arrow,
                    FrameLayout.LayoutParams(aw, ah + seam, Gravity.TOP or Gravity.LEFT).apply {
                        leftMargin = ax
                        topMargin = if (up) y - ah else y + h - seam
                    },
                )
            }
        // The icon lifts with a spring and the menu comes out of it; nothing else on screen moves (nothing moves with animations off).
        val lift = android.animation.ValueAnimator.areAnimatorsEnabled()
        val spring = android.view.animation.OvershootInterpolator(1.4f)
        // "Fluid press": the icon rises, casts its weight and floats a little while held; only the icon moves.
        val float = lift && a.looks.on("pressFloat")
        val rise = -6 * a.dp
        var floating: android.animation.ValueAnimator? = null
        val held = anchorView?.parent as? IconView
        if (float) {
            held?.held = true
            (anchorView as? com.n4ssd.kairolauncher.icons.IconImage)?.let { img ->
                android.animation.ValueAnimator.ofFloat(img.lift, 1f).apply {
                    duration = 260
                    addUpdateListener { img.lift = it.animatedValue as Float }
                    start()
                }
            }
        }
        if (float && anchorView != null)
            floating =
                android.animation.ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
                    duration = 1250
                    startDelay = 300
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    interpolator = android.view.animation.LinearInterpolator()
                    addUpdateListener { anchorView.translationY = rise + kotlin.math.sin(it.animatedValue as Float) * 1.5f * a.dp }
                    start()
                }
        if (lift) {
            val big = if (float) 1.2f else 1.12f
            anchorView?.animate()?.scaleX(big)?.scaleY(big)?.translationY(if (float) rise else 0f)?.setDuration(260)
                ?.setInterpolator(spring)?.start()
        }
        a.showOverlay(
            Overlay(
                OverlayKind.MENU,
                shade,
                exit = { done ->
                    floating?.cancel()
                    (anchorView as? com.n4ssd.kairolauncher.icons.IconImage)?.let { img ->
                        android.animation.ValueAnimator.ofFloat(img.lift, 0f).apply {
                            duration = 220
                            addUpdateListener { img.lift = it.animatedValue as Float }
                            start()
                        }
                    }
                    if (lift) anchorView?.animate()?.scaleX(1f)?.scaleY(1f)?.translationY(0f)?.setDuration(220)
                        ?.setInterpolator(android.view.animation.OvershootInterpolator(1.8f))?.start()
                    shade.animate().alpha(0f).setDuration(120).withEndAction(done).start()
                },
                // Closes where it is: Samsung's blur can't follow the card into the root's overlay layer.
                exitInRoot = true,
                previewView = card,
            ) {
                floating?.cancel()
                held?.held = false
                (anchorView as? com.n4ssd.kairolauncher.icons.IconImage)?.lift = 0f
                if (lift) anchorView?.apply { scaleX = 1f; scaleY = 1f; translationY = 0f }
                if (a.drag.homeState == HomeState.OVERVIEW) a.drag.setHomeState(HomeState.NORMAL)
            },
        )
        // As Nova: the panel reveals out of the anchor, then its contents fade in.
        // ponytail: a circular reveal; Launcher3 reveals a growing rounded rectangle.
        card.visibility = View.INVISIBLE
        arrow.alpha = 0f
        arrow.animate().alpha(1f).setDuration(100).start()
        for (i in 0 until content.childCount) content.getChildAt(i).apply {
            alpha = 0f
            animate().alpha(1f).setStartDelay(90).setDuration(150).start()
        }
        a.afterLayout(card) {
            if (!card.isAttachedToWindow) return@afterLayout
            card.visibility = View.VISIBLE
            if (lift) {
                val tint = if (a.viewBlur) a.frostTint() else a.m3.surfaceHigh
                val to = RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat())
                val radius = (if (look == "square") 8 else 20) * a.dp
                MENU_REVEALS.getValue(a.looks.str("menuReveal"))
                    .play(RevealSpot(a, anchor, to, card, content, shade, up, tint, radius, (ax - x + aw / 2).toFloat()))
            }
        }
        // Makes the card fit its content again (Edit or More unfolding): it grows towards the free side. Once laid out,
        // the real height is checked again, so a font size that wraps a label never leaves the bottom cut off.
        var fit: (Boolean) -> Unit = {}
        fit = { settle ->
            val lp = card.layoutParams as FrameLayout.LayoutParams
            // The editor and More's rows need more room than the little bubble has.
            val broad =
                if (unfolded) minOf((UNFOLDED * a.dp * maxOf(1f, a.resources.configuration.fontScale)).toInt(), a.root.width - 2 * margin)
                else w
            if (lp.width != broad) {
                lp.width = broad
                lp.leftMargin = menuX(anchor.left, anchor.right, broad, a.root.width, margin)
                card.layoutParams = lp
            }
            // Settling reads the content as laid out for real, whatever the first measure guessed.
            if (!settle)
                content.measure(View.MeasureSpec.makeMeasureSpec(broad, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            val wanted = if (settle) content.height else content.measuredHeight
            val from = lp.height
            val topLimit = a.insets.top
            val bottomLimit = a.root.height - a.insets.bottom - margin
            // Anchored to the icon and never growing over it. Unfolded past the room on its side, it moves to the other
            // side of the icon when that has more; past that, it scrolls.
            val here = if (up) bottomLimit - y else y + h - topLimit
            val there = if (up) anchor.top - margin - topLimit else bottomLimit - (anchor.bottom + margin)
            if (wanted > here && there > here) {
                y = if (up) anchor.top - margin - h else anchor.bottom + margin
                up = !up
                arrow.layoutParams = (arrow.layoutParams as FrameLayout.LayoutParams).apply {
                    topMargin = if (up) y - ah else y + h - seam
                }
                arrow.invalidate()
                // The same height on the new side still has to move there.
                card.layoutParams = lp.apply { topMargin = if (up) y else y + h - from }
            }
            val room = if (up) bottomLimit - y else y + h - topLimit
            val to = minOf(wanted, maxOf(room, (96 * a.dp).toInt()))
            fun placed(v: Int): Int {
                val wantedTop = if (up) y else y + h - v
                return wantedTop.coerceIn(topLimit, maxOf(topLimit, bottomLimit - v))
            }
            if (to != from) {
                android.animation.ValueAnimator.ofInt(from, to).apply {
                    duration = if (!settle && android.animation.ValueAnimator.areAnimatorsEnabled()) 220 else 0
                    interpolator = EASE
                    addUpdateListener {
                        val v = it.animatedValue as Int
                        val tm = placed(v)
                        card.layoutParams = (card.layoutParams as FrameLayout.LayoutParams).apply {
                            height = v
                            topMargin = tm
                        }
                        arrow.visibility = if (tm == (if (up) y else y + h - v)) View.VISIBLE else View.INVISIBLE
                    }
                    if (!settle)
                        addListener(
                            object : android.animation.AnimatorListenerAdapter() {
                                override fun onAnimationEnd(animation: android.animation.Animator) {
                                    card.post { fit(true) }
                                }
                            }
                        )
                    start()
                }
            } else if (!settle) card.post { fit(true) }
            card.scrollTo(0, 0)
        }
        return { fit(false) }
    }

    /** Width of the menu being built by [showMenu]. */
    private var menuWidth = 0

    /** Whether the editor or "More" is open inside the menu. */
    private var unfolded = false

    /** A menu's glass: blurred where the phone can, else the window face all but opaque. */
    private fun glass(v: View, radius: Float) {
        if (a.viewBlur) a.frost(v, radius) else v.background = a.windowFace(FloatArray(8) { radius })
    }

    /** A menu's row, smaller than a list's. */
    private fun compact(row: View) {
        val line = row as? LinearLayout ?: return
        line.minimumHeight = (38 * a.dp).toInt()
        line.setPaddingRelative((10 * a.dp).toInt(), (3 * a.dp).toInt(), (10 * a.dp).toInt(), (3 * a.dp).toInt())
        (line.getChildAt(0) as? ImageView)?.layoutParams =
            LinearLayout.LayoutParams((20 * a.dp).toInt(), (20 * a.dp).toInt()).apply { marginEnd = (10 * a.dp).toInt() }
        val titles = line.findViewWithTag<LinearLayout>(TITLE_TAG) ?: return
        for (i in 0 until titles.childCount) (titles.getChildAt(i) as? TextView)?.textSize = if (i == 0) 12.5f else 11f
    }

    /** Separate (popupStyle): [box]'s sections, split at its hairlines, as panels of their own 6 dp apart. */
    private fun panels(box: LinearLayout): LinearLayout {
        val kids = (0 until box.childCount).map(box::getChildAt)
        box.removeAllViews()
        val sections =
            kids.fold(mutableListOf(mutableListOf<View>())) { acc, v ->
                if (v.tag === HAIRLINE) acc += mutableListOf<View>() else acc.last() += v
                acc
            }
        val gap = (6 * a.dp).toInt()
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            sections
                .filter { it.isNotEmpty() }
                .forEachIndexed { i, views ->
                    addView(
                        LinearLayout(a).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(0, gap, 0, gap)
                            glass(this, 20 * a.dp)
                            views.forEach { addView(it) }
                        },
                        LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = gap },
                    )
                }
        }
    }

    /**
     * A menu's actions, combining Launcher3 and Nova: the [lead] ones (by symbol, Launcher3's own picks) as labelled
     * rows, the power extras as icon tiles under them. Four or fewer are all rows: a few tiles in a wide panel looked
     * unfinished.
     */
    fun LinearLayout.addActions(actions: List<Triple<String, String, () -> Unit>>, maxCols: Int, lead: Set<String>) {
        val (rows, tiles) = if (actions.size <= 4) actions to emptyList() else actions.partition { it.first in lead }
        rows.forEach { (sym, title, click) ->
            addView(
                a.listItem(a.symbol(sym, a.m3.onSurfaceVariant), title, dense = true) {
                        closeMenu()
                        click()
                    }
                    .also(::compact),
            )
        }
        if (rows.isNotEmpty() && tiles.isNotEmpty()) addView(hairline())
        addTiles(tiles, maxCols)
    }

    /**
     * Icon-over-label action tiles for a menu: up to [maxCols] to a row, fewer when a large font makes the legends
     * wide.
     */
    private fun LinearLayout.addTiles(tiles: List<Triple<String, String, () -> Unit>>, maxCols: Int) {
        if (tiles.isEmpty()) return
        val pad = (6 * a.dp).toInt()
        val views = tiles.map { (sym, title, click) -> pill(sym, title, click) }
        val widest =
            views.maxOfOrNull {
                it.measure(0, 0)
                it.measuredWidth
            } ?: 1
        // Balanced lines (5 tiles as 3 + 2, not 4 + 1), so no tile sits alone under a full row.
        val fit = ((menuWidth - 2 * pad) / maxOf(1, widest)).coerceIn(1, maxCols)
        val lines = (tiles.size + fit - 1) / fit
        val cols = (tiles.size + lines - 1) / lines
        views.chunked(cols).forEach { chunk ->
            addView(
                LinearLayout(context).apply {
                    setPadding(pad, 0, pad, 0)
                    chunk.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
                    // Keep tiles the same width in a short last row.
                    repeat(cols - chunk.size) { addView(View(context), LinearLayout.LayoutParams(0, 0, 1f)) }
                },
            )
        }
    }

    /**
     * An action as a small round glass button with its name under it: neutral at rest; touched, it squashes like a drop
     * and lights violet, or red for what takes away.
     */
    private fun pill(sym: String, title: String, click: () -> Unit): View {
        val hue = if (sym == "close" || sym == "delete") RED else VIOLET
        fun disc(fill: Int, rim: Int) =
            android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(fill)
                setStroke(maxOf(1, a.dp.roundToInt()), rim)
            }
        val ink = a.m3.onSurface and 0xFFFFFF
        val icon = ImageView(a).apply {
            setImageDrawable(a.symbol(sym, a.m3.onSurface, 17f))
            scaleType = ImageView.ScaleType.CENTER
            isDuplicateParentStateEnabled = true
            background =
                android.graphics.drawable.StateListDrawable().apply {
                    val lit = disc(hue.accent, hue.shine)
                    addState(intArrayOf(android.R.attr.state_pressed), lit)
                    addState(intArrayOf(android.R.attr.state_selected), lit)
                    addState(intArrayOf(), disc(ink or (0x17 shl 24), ink or (0x24 shl 24)))
                    setExitFadeDuration(280)
                }
        }
        var going = false
        return object : LinearLayout(a) {
                override fun setPressed(pressed: Boolean) {
                    val was = isPressed
                    super.setPressed(pressed)
                    if (was == pressed || !android.animation.ValueAnimator.areAnimatorsEnabled()) return
                    icon.animate().scaleX(if (pressed) 1.18f else 1f).scaleY(if (pressed) 0.84f else 1f)
                        .setDuration(if (pressed) 90 else 260)
                        .setInterpolator(android.view.animation.OvershootInterpolator(if (pressed) 1f else 3f)).start()
                }
            }
            .apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, (5 * a.dp).toInt(), 0, (4 * a.dp).toInt())
                addView(icon, LinearLayout.LayoutParams((30 * a.dp).toInt(), (30 * a.dp).toInt()))
                addView(
                    a.text(title, 9.5f, a.m3.onSurfaceVariant).apply {
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setPadding(0, (3 * a.dp).toInt(), 0, 0)
                    },
                )
                contentDescription = title
                // It has its own press motion.
                PressDrop.skip(this)
                setOnClickListener {
                    if (click in stayOpen) return@setOnClickListener click()
                    if (going) return@setOnClickListener
                    going = true
                    // Lit long enough to be seen before the menu goes.
                    icon.isDuplicateParentStateEnabled = false
                    icon.isSelected = true
                    postDelayed(
                        {
                            closeMenu()
                            click()
                        },
                        if (android.animation.ValueAnimator.areAnimatorsEnabled()) 180 else 0,
                    )
                }
            }
    }

    /** What a widget, the clock, a pinned shortcut or a drawer group is, on top of its menu; null when it has no name. */
    private fun menuHead(payload: Any?, owner: App?): View? {
        val item = (payload as? Item) ?: (payload as? FolderChild)?.child
        return when {
            item != null && item.isWidget -> {
                val label = a.awm.getAppWidgetInfo(a.widgetFlow.shownWidget(item))?.loadLabel(a.packageManager)?.toString()
                headRow(a.symbol("widgets", a.m3.onSurface, 24f), label ?: a.getString(R.string.widgets))
            }
            item != null && item.isClock -> headRow(a.symbol("clock", a.m3.onSurface, 24f), a.getString(R.string.clock))
            item != null && item.isShortcut ->
                headRow(owner?.let { a.repo.icon(it) } ?: a.symbol("star", a.m3.onSurface, 24f), item.label)
            payload is Group -> headRow(a.symbol("tabs", a.m3.onSurface, 24f), payload.name)
            else -> null
        }
    }

    private fun headRow(icon: Drawable, title: String): View =
        LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            val h = (16 * a.dp).toInt()
            setPadding(h, (6 * a.dp).toInt(), h, (6 * a.dp).toInt())
            addView(
                ImageView(a).apply { setImageDrawable(icon); scaleType = ImageView.ScaleType.CENTER_INSIDE },
                LinearLayout.LayoutParams((28 * a.dp).toInt(), (28 * a.dp).toInt()).apply { marginEnd = (8 * a.dp).toInt() },
            )
            addView(
                a.text(title, 13.5f, a.m3.onSurface, medium = true).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                },
                LinearLayout.LayoutParams(0, -2, 1f),
            )
        }
    /** A hairline between menu sections. */
    private fun hairline() =
        View(a).apply {
            tag = HAIRLINE
            setBackgroundColor(a.m3.onSurface and 0xFFFFFF or 0x1F000000)
            layoutParams =
                LinearLayout.LayoutParams(-1, maxOf(1, (a.dp / 2).toInt())).apply {
                    setMargins(0, (6 * a.dp).toInt(), 0, (6 * a.dp).toInt())
                }
        }

    /**
     * [app]'s listing in the store that installed it, for the popup's Store tile. Null when no store did (sideloaded,
     * preinstalled, another profile's) or that store can't open market: links.
     */
    // ponytail: a store without market: links (Galaxy Store) gets no tile; fall back to the default store if asked.
    private fun storePage(app: App): Intent? {
        val pm = a.packageManager
        val installer =
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(app.pkg).installingPackageName
                else @Suppress("DEPRECATION") pm.getInstallerPackageName(app.pkg)
            }
                .getOrNull() ?: return null
        val page =
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=${app.pkg}")).setPackage(installer)
        return page.takeIf { pm.resolveActivity(it, 0) != null }
    }

    /** The app Save APK's picker is open for (pkg, user, name): kept across a restart, as home's saved state. */
    private var savingApk: Bundle? = null

    fun save(out: Bundle) = out.putBundle("savingApk", savingApk)

    fun restore(state: Bundle?) {
        savingApk = state?.getBundle("savingApk")
    }

    /**
     * Save APK: Android's own "Save to" picker with the name filled in, so no storage permission; [apkPicked] writes.
     */
    @Suppress("DEPRECATION")
    private fun saveApk(app: App) {
        val split = !app.info.applicationInfo.splitSourceDirs.isNullOrEmpty()
        val version = runCatching { a.packageManager.getPackageInfo(app.pkg, 0).versionName }.getOrNull()
        val name = apkFileName(a.repo.label(app), version, split)
        savingApk =
            Bundle().apply {
                putString("pkg", app.pkg)
                putParcelable("user", app.info.user)
                putString("name", name)
            }
        // An .apks under the APK type would get ".apk" added by the picker; a plain binary keeps its name.
        val type = if (split) "application/octet-stream" else "application/vnd.android.package-archive"
        runCatching {
            a.startActivityForResult(
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type)
                    .putExtra(Intent.EXTRA_TITLE, name),
                MainActivity.REQ_SAVE_APK,
            )
        }
            .onFailure {
                savingApk = null
                a.toast(R.string.apk_not_saved, name)
            }
    }

    /**
     * The picker's answer: copies the app's installed files to [uri] off the main thread. The app is looked up again
     * (it may have gone, or home restarted before its apps loaded); any failure removes the empty file and says so.
     */
    @Suppress("DEPRECATION")
    fun apkPicked(uri: android.net.Uri?) {
        val saving = savingApk.also { savingApk = null }
        if (uri == null) return
        val name = saving?.getString("name").orEmpty()
        val resolver = a.contentResolver
        Thread {
            val ok = runCatching {
                val info =
                    a.launcherApps.getApplicationInfo(
                        saving!!.getString("pkg")!!,
                        0,
                        saving.getParcelable<android.os.UserHandle>("user")!!,
                    )
                val base = info.sourceDir ?: info.publicSourceDir ?: error("missing sourceDir")
                resolver.openOutputStream(uri, "wt")!!.use {
                    writeApk(it, File(base), info.splitSourceDirs.orEmpty().filterNotNull().map(::File))
                }
            }
                .isSuccess
            if (!ok) runCatching { android.provider.DocumentsContract.deleteDocument(resolver, uri) }
            a.runOnUiThread { a.toast(if (ok) R.string.apk_saved else R.string.apk_not_saved, name) }
        }
            .start()
    }

    private fun suggest(app: App, on: Boolean) {
        a.store.suggest(app.key, on)
        a.drawerOrNull?.refresh()
        if (!on) a.snackbar(a.getString(R.string.not_suggested, a.repo.label(app))) { suggest(app, true) }
    }

    private fun toggleHidden(key: String) {
        val hidden = a.repo.spaces.hidden
        if (!hidden.remove(key)) hidden += key
        a.repo.spaces.setHidden(hidden)
        a.drawerOrNull?.refresh()
    }

    // ---- Home menu, widgets and shortcuts ----

    /**
     * The hold on empty space, home's edit mode: the pages shrink into panes of glass over the blurred wallpaper
     * ([GlassStage]), the dock steps aside, and the home actions sit in a floating bar under the page dots; More has the
     * rest ([homeMore]). Tap anywhere or Back to leave.
     */
    fun homeOverview(animate: Boolean = true) {
        closeMenu()
        val side = (10 * a.dp).toInt()
        val row =
            LinearLayout(a).apply {
                val p = (6 * a.dp).toInt()
                setPadding(p, p, p, p)
                clipToPadding = false
                clipChildren = false
            }
        val dots = Indicator(a, 0, "dots", 0xFFFFFFFF.toInt(), shadow = false, collapseWhenSingle = false)
        val column =
            LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                clipChildren = false
                addView(
                    dots,
                    LinearLayout.LayoutParams((48 * a.dp).toInt(), (20 * a.dp).toInt()).apply {
                        bottomMargin = (12 * a.dp).toInt()
                    },
                )
                addView(row, LinearLayout.LayoutParams(minOf(a.root.width - 2 * side, (480 * a.dp).toInt()), -2))
            }
        homeButtons(row)
        val shade =
            FrameLayout(a).apply {
                clipChildren = false
                // Off the buttons, touches go to the shrunk pages: swipe between them, tap one to open it, hold one to
                // move it.
                @SuppressLint("ClickableViewAccessibility")
                setOnTouchListener { _, ev ->
                    a.drag.toWorkspace(ev)
                    true
                }
                addView(
                    column,
                    FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
                        setMargins(side, 0, side, a.insets.bottom + side)
                    },
                )
            }
        // The capsule keeps up with the pages: their number (the "+" one counts) and the one in front.
        val follow =
            ViewTreeObserver.OnPreDrawListener {
                val n = a.workspace.childCount
                if (dots.count != n) {
                    dots.count = n
                    dots.layoutParams = dots.layoutParams.apply { width = ((36 + 12 * n) * a.dp).toInt() }
                }
                val at = a.workspace.scrollX / maxOf(1f, a.workspace.width.toFloat())
                if (dots.position != at) dots.position = at.coerceIn(0f, maxOf(0f, n - 1f))
                true
            }
        shade.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(follow)

                override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(follow)
            },
        )
        a.showOverlay(
            Overlay(
                OverlayKind.MENU,
                shade,
                exit = { done ->
                    column.animate().translationY(48 * a.dp).setDuration(180).setInterpolator(EASE).start()
                    shade.animate().alpha(0f).setDuration(160).withEndAction(done).start()
                },
                exitInRoot = true,
            ) {
                if (a.drag.homeState == HomeState.OVERVIEW) a.drag.setHomeState(HomeState.NORMAL)
            },
        )
        column.measure(
            View.MeasureSpec.makeMeasureSpec(a.root.width - 2 * side, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.UNSPECIFIED,
        )
        a.drag.springBottom = column.measuredHeight + a.insets.bottom + side
        a.root.tick()
        a.drag.setHomeState(HomeState.OVERVIEW, animate)
        a.drag.springBottom = 0
        a.drag.stage?.let {
            it.capsule = dots
            it.bar = row
            it.veil = shade
        }
        if (animate) {
            // The bar rises with a small rebound, its buttons just after it, from the middle out.
            column.translationY = 72 * a.dp
            column.animate().translationY(0f).setDuration(440).setInterpolator(OvershootInterpolator(1.1f)).start()
            shade.alpha = 0f
            shade.animate().alpha(1f).setDuration(200).start()
        }
    }

    /** One button of the edit mode's bar. */
    private class HomeKey(val sign: String, val title: String, val hue: Hue, val click: () -> Unit)

    /** [homeOverview]'s main buttons, into [row]. */
    private fun homeButtons(row: LinearLayout): Unit =
        fillHomeRow(
            row,
            buildList {
                add(
                    HomeKey("image", a.getString(R.string.wallpaper), CORAL) {
                        closeMenu()
                        perform("wallpaper")
                    },
                )
                if (!a.locked)
                    add(
                        HomeKey("widgets", a.getString(R.string.widgets), VIOLET) {
                            closeMenu()
                            a.widgetFlow.pickWidget()
                        },
                    )
                add(
                    HomeKey("carousel", a.getString(R.string.pages), JADE) {
                        closeMenu()
                        a.showOverview()
                    },
                )
                add(
                    HomeKey("settings", a.getString(R.string.settings), STEEL) {
                        closeMenu()
                        a.showSettings()
                    },
                )
                add(HomeKey("more", a.getString(R.string.home_more), TAUPE) { homeMore(row) })
            },
        )

    /**
     * More: the same bar turns into Back, Shortcuts, Clock, Lock and Android's settings, in the same style and place, so
     * nothing new lands on the page. Back turns it into the main buttons again; an action, a tap outside or the Back key
     * closes it all.
     */
    private fun homeMore(row: LinearLayout): Unit =
        fillHomeRow(
            row,
            buildList {
                add(HomeKey("back", a.getString(R.string.back), TAUPE) { homeButtons(row) })
                if (!a.locked) {
                    add(
                        HomeKey("add", a.getString(R.string.menu_add), VIOLET) {
                            closeMenu()
                            addShortcutMenu()
                        },
                    )
                    add(
                        HomeKey("clock", a.getString(R.string.clock), JADE) {
                            closeMenu()
                            addClock()
                        },
                    )
                }
                add(
                    HomeKey(
                        if (a.locked) "unlock" else "lock",
                        a.getString(if (a.locked) R.string.unlock else R.string.lock),
                        CORAL,
                    ) {
                        closeMenu()
                        perform("locklayout")
                    },
                )
                // Android's own Settings: it changes nothing on home, so a locked layout shows it too.
                add(
                    HomeKey("settings", a.getString(R.string.system_settings), STEEL) {
                        closeMenu()
                        startAny(Intent(android.provider.Settings.ACTION_SETTINGS))
                    },
                )
            },
        )

    /** Fills [row] with [keys]: rising one after the other when it's new, cross-fading when it had some. */
    private fun fillHomeRow(row: LinearLayout, keys: List<HomeKey>) {
        val first = row.childCount == 0
        val fill = {
            row.removeAllViews()
            keys.forEachIndexed { i, key ->
                val b = homeButton(key)
                row.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
                if (first) {
                    b.translationY = 28 * a.dp
                    b.animate()
                        .translationY(0f)
                        .setStartDelay((60 + 36 * abs(i - keys.size / 2)).toLong())
                        .setDuration(380)
                        .setInterpolator(OvershootInterpolator(1.4f))
                        .start()
                }
            }
            // One size for every label, small enough for the longest (German cut "Einstellungen", L4-07); sizing each
            // button on its own mixed sizes across the row (d0dd2fc).
            a.afterLayout(row) {
                val labels =
                    (0 until row.childCount).mapNotNull {
                        row.getChildAt(it).findViewWithTag<TextView>(HOME_LABEL)
                    }
                if (labels.isEmpty()) return@afterLayout
                val sp =
                    sharedLabelSp(
                        labels.map { it.paint.measureText(it.text.toString()) },
                        labels.minOf { it.width }.toFloat(),
                        HOME_BUTTON_SP,
                    )
                if (sp < HOME_BUTTON_SP) labels.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) }
            }
            row.animate().alpha(1f).setDuration(150).start()
        }
        if (first) fill() else row.animate().alpha(0f).setDuration(100).withEndAction(fill).start()
    }

    /** A button of the bar: its sign on a tile of its colour, which lights up under the finger, over its title. */
    private fun homeButton(key: HomeKey): View {
        val corner = 13 * a.dp
        val rest =
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(blend(key.hue.back, key.hue.accent, 0.3f), key.hue.back),
            )
                .apply {
                    cornerRadius = corner
                    setStroke(maxOf(1, a.dp.roundToInt()), key.hue.shine and 0xFFFFFF or (0x99 shl 24).toInt())
                }
        val tile =
            ImageView(a).apply {
                val sign = a.symbol(key.sign, blend(key.hue.shine, 0xFFFFFFFF.toInt(), 0.25f), 24f)
                // The bar's three dots lie down.
                setImageDrawable(
                    if (key.sign != "more") sign
                    else
                        RotateDrawable().apply {
                            drawable = sign
                            fromDegrees = 90f
                            toDegrees = 90f
                            level = 1 // it only turns once its level has changed
                        },
                )
                scaleType = ImageView.ScaleType.CENTER
                background = a.glassButton(key.hue, corner, rest = rest)
                isDuplicateParentStateEnabled = true
            }
        val label =
            a.text(key.title, HOME_BUTTON_SP, 0xFFFFFFFF.toInt()).apply {
                tag = HOME_LABEL
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            contentDescription = key.title
            // The ripple marks it as a button for the press spring too.
            background = a.pressable(null, 18 * a.dp, 0xFFFFFFFF.toInt())
            val p = (6 * a.dp).toInt()
            setPadding(p / 3, p, p / 3, p)
            addView(tile, LinearLayout.LayoutParams((44 * a.dp).toInt(), (44 * a.dp).toInt()))
            addView(label, LinearLayout.LayoutParams(-1, -2).apply { topMargin = p })
            setOnClickListener {
                tick()
                key.click()
            }
        }
    }

    /** As a clock widget: one row across the page, sized and moved like one. */
    private fun addClock() {
        a.addItem(Item(0, 0, 0, a.looks.cols * a.sub, a.sub, action = "clock"))
    }

    /** Home's own menu at [at]: the finger, or the middle of the screen for the Menu key, which has no place. */
    fun homeMenu(
        at: Rect = Rect(a.lastDown.x.toInt(), a.lastDown.y.toInt(), a.lastDown.x.toInt(), a.lastDown.y.toInt()),
    ) {
        val entries =
            listOf(
                    Triple("image", a.getString(R.string.wallpaper)) { perform("wallpaper") },
                    Triple("widgets", a.getString(R.string.widgets)) { a.widgetFlow.pickWidget() },
                    Triple("add", a.getString(R.string.menu_add)) { addShortcutMenu() },
                    Triple("carousel", a.getString(R.string.pages)) { a.showOverview() },
                    Triple("clock", a.getString(R.string.clock)) { addClock() },
                    Triple(
                        if (a.locked) "unlock" else "lock",
                        a.getString(if (a.locked) R.string.unlock else R.string.lock),
                    ) {
                        perform("locklayout")
                    },
                    Triple("settings", a.getString(R.string.settings)) { a.showSettings() },
                )
                .filter { !a.locked || it.first !in listOf("widgets", "add", "clock") }
        showMenu(at, narrow = entries.size <= 4) {
            addActions(entries, 4, lead = setOf("image", "widgets", "settings"))
        }
    }

    /**
     * The widget picker, as Launcher3's: a row per app (icon, name, how many widgets), A to Z; tapping one opens its
     * widgets under it, A to Z, and closes the last one opened (#18). For one app ([pkg], or only one has widgets), its
     * widgets alone.
     */
    private fun addShortcutMenu() {
        val options =
            listOf(R.string.add_apps, R.string.launcher_action, R.string.app_shortcut, R.string.activity)
                .map(a::getString)
                .toTypedArray()
        a.sheet()
            .setTitle(R.string.add_to_home)
            .setItems(options) { _, which ->
                when (which) {
                    // Several apps at once, ticked in the list a folder's Select apps uses.
                    0 -> a.appSwitches(a.getString(R.string.add_to_home), emptyList()) { a.addApps(it) }
                    1 ->
                        a.pickAction(a.getString(R.string.launcher_action), shortcut = false) {
                            a.addItem(Item(0, 0, 0, a.sub, a.sub, action = it))
                        }
                    2 -> {
                        if (!a.launcherApps.hasShortcutHostPermission()) {
                            a.toast(R.string.shortcut_requires_home)
                            return@setItems
                        }
                        val list =
                            a.packageManager
                                .queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
                                .sortedWith(compareBy(labelOrder()) { it.loadLabel(a.packageManager).toString() })
                        // Each with its app's icon and name: shortcut names alone ("Contact", "Direct dial") don't say
                        // whose they are.
                        a.pickList(
                            a.getString(R.string.app_shortcut),
                            list.map { it.loadIcon(a.packageManager) to it.loadLabel(a.packageManager) },
                            appIcon = true,
                            summaries = list.map { it.activityInfo.applicationInfo.loadLabel(a.packageManager) },
                        ) { i ->
                            a.widgetFlow.createShortcut(list[i].activityInfo)
                        }
                    }
                    // PackageManager sees the personal profile only: a work app would offer no activities (#103).
                    else ->
                        a.pickApp(a.getString(R.string.activity), { it.info.user == Process.myUserHandle() }) { app ->
                            val acts = runCatching {
                                a.packageManager.getPackageInfo(app.pkg, PackageManager.GET_ACTIVITIES).activities
                            }
                                .getOrNull()
                                .orEmpty()
                                .filter { it.exported }
                            // An activity without a label of its own shows the app's ("Settings" a hundred times): name
                            // it from its class.
                            val appLabel = acts.firstOrNull()?.applicationInfo?.loadLabel(a.packageManager)?.toString()
                            val named =
                                acts
                                    .map { a ->
                                        a to
                                            a.loadLabel(this@HomeMenus.a.packageManager).toString().trim().let {
                                                if (it.isEmpty() || it == appLabel) activityName(a.name) else it
                                            }
                                    }
                                    .sortedWith(compareBy(labelOrder()) { it.second })
                            // Only an activity's own icon: without one (or naming the app's again) the header's app
                            // icon says it.
                            // Loaded directly, in the activity's theme, so one that fails comes back null: loadIcon
                            // would quietly
                            // give the app's icon instead. ponytail: icons built from the app's own drawable classes
                            // (Settings'
                            // homepage ones) can't inflate without loading its code into ours, which we won't; they get
                            // a blank slot.
                            val res = runCatching { a.packageManager.getResourcesForApplication(app.pkg) }.getOrNull()
                            val icons = named.map { (a, _) ->
                                if (a.icon == 0 || a.icon == a.applicationInfo.icon || res == null) null
                                else
                                    runCatching {
                                        res.getDrawable(
                                            a.icon,
                                            res.newTheme().apply {
                                                applyStyle(a.applicationInfo.theme, true)
                                                applyStyle(a.themeResource, true)
                                            },
                                        )
                                    }
                                        .getOrNull()
                            }
                            // An empty slot keeps the names lined up; no slot at all when no row has an icon.
                            val anyIcon = icons.any { it != null }
                            val rows = named.mapIndexed { i, (_, name) ->
                                (icons[i] ?: if (anyIcon) android.graphics.drawable.ColorDrawable(0) else null) to name
                            }
                            a.pickList(
                                a.repo.label(app),
                                rows,
                                appIcon = anyIcon,
                                summaries = named.map { it.first.name.substringAfterLast('.').substringAfterLast('$') },
                                search = true,
                                keys = named.map { it.first.name },
                                headerIcon = a.repo.icon(app),
                                count = { n ->
                                    if (n == rows.size) a.resources.getQuantityString(R.plurals.screens, n, n)
                                    else
                                        a.resources.getQuantityString(
                                            R.plurals.screens_matching,
                                            rows.size,
                                            n,
                                            rows.size,
                                        )
                                },
                            ) { i ->
                                a.addItem(
                                    Item(
                                        0,
                                        0,
                                        0,
                                        a.sub,
                                        a.sub,
                                        pkg = app.pkg,
                                        cls = named[i].first.name,
                                        action = "activity",
                                    ),
                                )
                            }
                        }
                }
            }
            .show()
    }

    // ---- Actions ----

    fun perform(action: String) {
        // With the secret on, a gesture only moves about Kairo: see SecretMode.
        if (SecretMode.active && !(action in SECRET_ACTIONS || action.startsWith("page:"))) return
        when {
            action.startsWith("page:") -> a.workspace.snapTo(action.removePrefix("page:").toIntOrNull() ?: 0)
            action.startsWith("app:") ->
                a.repo.app(action.removePrefix("app:"))?.let { a.launch(it, null) }
                    ?: a.toast(R.string.app_not_installed)
            action.startsWith("shortcut:") ->
                shortcutAction(action)?.let { (p, id, u) -> a.startShortcut(p, id, a.repo.userOf(u), null) }
            action.startsWith("url:") ->
                urlAction(action)?.let { url ->
                    runCatching {
                        a.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                        .onFailure { a.toast(R.string.no_app_handles) }
                }
            else ->
                when (action) {
                    "drawer" -> a.drawer.show(false)
                    "private" ->
                        if (a.repo.spaces.privateUser == null) a.toast(R.string.private_not_set_up)
                        else a.drawer.showTab("private")
                    "now" -> if (a.looks.on("nowPage")) a.showNow()
                    "search" -> a.drawer.show(true)
                    "notifications" ->
                        statusBar("expandNotificationsPanel", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                    "quicksettings" ->
                        statusBar("expandSettingsPanel", AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
                    "togglebar" -> a.toggleBar()
                    "recents" -> global(AccessibilityService.GLOBAL_ACTION_RECENTS)
                    "lock" ->
                        if (android.os.Build.VERSION.SDK_INT >= 28)
                            global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                        else a.toast(R.string.lock_needs_9)
                    "power" -> global(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
                    "defaultpage" -> a.goDefaultPages()
                    "previews" -> a.showOverview()
                    // Keep an enabled dock's space when the gesture hides it so the home grid doesn't move (#84).
                    "toggledock" -> a.chrome.toggleDock()
                    "voice" -> voice()
                    "assistant" -> startAny(Intent(Intent.ACTION_ASSIST), Intent(Intent.ACTION_VOICE_COMMAND))
                    "settings" -> a.showSettings()
                    "widgets" -> a.widgetFlow.pickWidget()
                    "wallpaper" -> wallpaperChoice()
                    "torch" -> toggleTorch()
                    // Locking is one tap; unlocking asks, as Nova's lock sheet, with the choice to lock again.
                    "locklayout" ->
                        if (a.locked) a.layoutLock.ask()
                        else {
                            a.layoutLock.lock()
                            a.toast(R.string.layout_locked)
                        }
                    "work" -> toggleWork()
                    "homesettings" -> startAny(*homeSettingsIntents())
                }
        }
    }

    /** As Nova: pick a picture, then move and zoom it under the screen's frame before setting it. */
    private fun wallpaperChoice() = a.pickImage(a::editWallpaper)

    /**
     * The phone's own wallpaper picker (Samsung's "Fond d'écran et style", Pixel's, AOSP's), straight to its images,
     * rather than Android's app chooser, which lists live-wallpaper apps first. Without one of them, the chooser.
     */
    fun openWallpaperPicker() {
        val own =
            WALLPAPER_PICKERS.firstNotNullOfOrNull { pkg ->
                runCatching {
                        a.startActivity(
                            Intent(Intent.ACTION_SET_WALLPAPER).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    .isSuccess
                    .takeIf { it }
            }
        if (own == null)
            runCatching {
                    a.startActivity(
                        Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), a.getString(R.string.wallpaper))
                    )
                }
                .onFailure { a.toast(R.string.no_app_handles) }
    }

    /**
     * Pauses or resumes every work profile, with a word on what happened: the switch has no other sign until an app is
     * opened (#73).
     */
    private fun toggleWork() {
        val (pause, outcome) = a.repo.spaces.toggleWork() ?: return a.toast(R.string.no_work_profile)
        when (outcome) {
            Outcome.DONE -> a.toast(if (pause) R.string.work_paused else R.string.work_resumed)
            Outcome.NOT_HOME -> a.toast(R.string.work_needs_home)
            Outcome.FAILED -> a.toast(R.string.work_refused)
            Outcome.ASKED -> {} // Android's own unlock prompt is on screen
        }
    }

    private var torchOn = false
    private var torchReady = false
    private var torchPending = 0
    /** Keeps [torchOn] current, also when the torch is switched elsewhere (quick settings). Registered on first use. */
    var torchWatch: android.hardware.camera2.CameraManager.TorchCallback? = null

    /** Needs no permission: setTorchMode doesn't open the camera. */
    private fun toggleTorch() {
        val cm = a.getSystemService(android.hardware.camera2.CameraManager::class.java)
        val id =
            runCatching {
                cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }
                .getOrNull() ?: return a.toast(R.string.no_flashlight)
        // A camera app holding the camera makes this fail.
        fun switch() {
            runCatching { cm.setTorchMode(id, !torchOn) }
                .onSuccess { torchOn = !torchOn }
                .onFailure { a.toast(R.string.no_flashlight) }
        }
        if (torchWatch != null) {
            if (torchReady) switch() else torchPending++
            return
        }
        // The first report after registering is the torch as it is now, perhaps already on (quick settings): the first
        // switch waits for it.
        torchReady = false
        torchPending = 1
        torchWatch =
            object : android.hardware.camera2.CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId != id) return
                        torchOn = enabled
                        if (!torchReady) {
                            torchReady = true
                            val pending = torchPending
                            torchPending = 0
                            if (pending % 2 == 1) switch()
                        }
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        if (cameraId == id && !torchReady) {
                            torchReady = true
                            torchPending = 0
                            a.toast(R.string.no_flashlight)
                        }
                    }
                }
                .also { cm.registerTorchCallback(it, null) }
    }

    private fun startAny(vararg intents: Intent) {
        if (!started(*intents)) a.toast(R.string.no_app_handles)
    }

    private fun started(vararg intents: Intent) = a.startFirst(*intents)

    /**
     * Voice search, else a speech-to-text app (FUTO Voice Input, Whisper+ on a phone without Google) whose words are
     * searched here, else the assistant, as Nova tries them (#128).
     */
    private fun voice() {
        if (started(Intent(RecognizerIntent.ACTION_WEB_SEARCH), Intent(Intent.ACTION_VOICE_COMMAND))) return
        try {
            a.startActivityForResult(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
                MainActivity.REQ_VOICE,
            )
            return
        } catch (_: ActivityNotFoundException) {}
        if (!started(Intent("android.intent.action.VOICE_ASSIST"), Intent(Intent.ACTION_ASSIST)))
            a.toast(R.string.no_voice_app)
    }

    /** Hidden StatusBarManager API (needs EXPAND_STATUS_BAR); falls back to the accessibility service. */
    @SuppressLint("WrongConstant")
    private fun statusBar(method: String, fallback: Int) {
        val ok = runCatching {
            val sbm = a.getSystemService("statusbar")
            sbm.javaClass.getMethod(method).invoke(sbm)
        }
            .onFailure {
                android.util.Log.w("Kairo", "StatusBarManager.$method blocked, using the accessibility service", it)
            }
            .isSuccess
        if (!ok) global(fallback)
    }

    private fun global(action: Int) {
        val svc = ActionService.instance
        if (svc != null) {
            svc.performGlobalAction(action)
            return
        }
        a.requestActionAccess()
    }
}

private const val HOME_BUTTON_SP = 12f
private const val HOME_LABEL = "home label"

/**
 * One text size for a row of labels: [sp], or less until the widest of [widths] (measured at [sp]) fits [avail], in
 * half steps and no smaller than [minSp] (below it, the label ellipsizes).
 */
fun sharedLabelSp(widths: List<Float>, avail: Float, sp: Float, minSp: Float = 9f): Float {
    val widest = widths.maxOrNull() ?: return sp
    if (widest <= avail || avail <= 0f) return sp
    return (kotlin.math.floor(sp * avail / widest * 2) / 2).coerceIn(minSp, sp)
}

/** Android's default home app picker, or the nearest page a phone has: the action and Kairo's icon shortcut. */
fun homeSettingsIntents() =
    arrayOf(
        Intent(android.provider.Settings.ACTION_HOME_SETTINGS),
        Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Intent(android.provider.Settings.ACTION_SETTINGS),
    )

/** Starts the first of [intents] some app handles, in a task of its own; false when none is. */
fun android.content.Context.startFirst(vararg intents: Intent): Boolean {
    for (i in intents) try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    } catch (_: ActivityNotFoundException) {}
    return false
}

/** Tags [HomeMenus.hairline]'s section breaks, where a Separate menu splits into panels. */
private val HAIRLINE = Any()

/** The system wallpaper pickers, tried in this order: Samsung, Pixel, AOSP and its variants. */
private val WALLPAPER_PICKERS =
    listOf(
        "com.samsung.android.app.dressroom",
        "com.google.android.apps.wallpaper",
        "com.android.wallpaper",
        "com.android.wallpaper.picker",
        "com.android.wallpaperpicker",
    )

/** The long-press menu's widths, in dp: tiles alone, with rows, and with the editor or More open. */
private const val NARROW = 176
private const val BROAD = 216
private const val UNFOLDED = 264
