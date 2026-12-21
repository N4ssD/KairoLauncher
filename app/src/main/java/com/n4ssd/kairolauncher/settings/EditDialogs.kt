package com.n4ssd.kairolauncher.settings

import android.content.Intent
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.n4ssd.kairolauncher.IconGridActivity
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.home.BUBBLE_STYLES
import com.n4ssd.kairolauncher.home.APP_EFFECTS
import com.n4ssd.kairolauncher.home.bubbleSpec
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.icons.iconPacks
import com.n4ssd.kairolauncher.icons.imageIcon
import com.n4ssd.kairolauncher.icons.loadIconPack
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.NightMode
import com.n4ssd.kairolauncher.model.actionName
import com.n4ssd.kairolauncher.model.appKey
import com.n4ssd.kairolauncher.model.badgeMode
import com.n4ssd.kairolauncher.model.nightMode
import com.n4ssd.kairolauncher.ui.Toggle
import com.n4ssd.kairolauncher.ui.field
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.pickList
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.readAsSwitch
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.SHEET_STAGE
import com.n4ssd.kairolauncher.ui.attachStickyStage
import com.n4ssd.kairolauncher.ui.stagePinButton
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tonalButton
import org.json.JSONObject

// Editing one item or app: its label, icon, swipe actions, night icon and badge, and the icon pickers.

/** What the Edit sheet edits. A null field has no row there: the item doesn't take it. */
data class ItemEdit(
    val label: String,
    val icon: String,
    val swipe: String? = null,
    val swipeDown: String? = null,
    val nightIcon: String? = null,
    val badge: Boolean? = null,
    /** An app's own icon animation ("" follows the setting) and opening animation; null: no row, not an app. */
    val anim: String? = null,
    val openAnim: String? = null,
)

/**
 * Label, icon and whichever of [edit]'s other fields it has. Empty label or icon means "use the default", an empty
 * night icon the day one. [preview] draws an icon value ("" is the default icon). [pkg]: the app whose notification
 * settings the badge row links to.
 */
/** The pieces of an edit panel: [header] (icon and name), [rows] (the other settings), and how to read or reset it. */
class EditBody(
    val header: View,
    val rows: View,
    val hasRows: () -> Boolean,
    val collect: () -> ItemEdit,
    val reset: () -> Unit,
    val release: () -> Unit,
)

fun MainActivity.editDialog(
    title: String,
    edit: ItemEdit,
    defaultLabel: String,
    preview: (String) -> Drawable?,
    folder: Boolean = false,
    defaultIcon: String = "",
    pkg: String? = null,
    into: ((EditBody, () -> Unit) -> Unit)? = null,
    onSave: (ItemEdit) -> Unit,
) {
    val body = editBody(edit, defaultLabel, preview, folder, defaultIcon, pkg)
    // Inline (the long-press menu's editor): the caller puts the panel where it wants it, and saves with what it is given.
    if (into != null) {
        into(body) { onSave(body.collect()) }
        return
    }
    val pad = (24 * dp).toInt()
    val box =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (8 * dp).toInt(), pad, 0)
            addView(body.header)
            // The rows' own 16 dp inset lines their icons up with the dialog's 24 dp edge.
            addView(
                body.rows,
                LinearLayout.LayoutParams(-1, -2).apply { setMargins((-16 * dp).toInt(), (8 * dp).toInt(), -pad, 0) },
            )
        }
    sheet()
        .setTitle(title)
        .setView(ScrollView(this).apply { addView(box) })
        .setPositiveButton(R.string.save) { _, _ -> onSave(body.collect()) }
        .setNegativeButton(R.string.cancel, null)
        .setOnDismissListener { body.release() }
        .show()
}

/**
 * What an edit sheet and the menu's inline editor both show: the icon beside the name, then the rows an item takes (its
 * swipes, night icon, badge, animations). Read it with [EditBody.collect].
 */
fun MainActivity.editBody(
    edit: ItemEdit,
    defaultLabel: String,
    preview: (String) -> Drawable?,
    folder: Boolean = false,
    defaultIcon: String = "",
    pkg: String? = null,
): EditBody {
    var iconV = edit.icon
    var swipeV = edit.swipe ?: ""
    var swipeDownV = edit.swipeDown ?: ""
    var nightV = edit.nightIcon ?: ""
    var badgeV = edit.badge ?: true
    var animV = edit.anim ?: ""
    var openV = edit.openAnim ?: ""
    val head = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val name = field(edit.label, defaultLabel.ifEmpty { getString(R.string.label) })
    // As Nova: the icon sits beside the name; tap it to change it.
    val iconView =
        ImageView(this).apply {
            contentDescription = getString(R.string.icon)
            val p = (8 * dp).toInt()
            setPadding(p, p, p, p)
            background = pressable(rounded(m3.surfaceHighest, 16 * dp), 16 * dp)
        }
    fun show() {
        iconView.setImageDrawable(preview(iconV))
    }
    // A picked image takes the icon shape; this one can opt out, as Nova offers (#92, #132).
    val reshapeBox = android.widget.FrameLayout(this)
    fun reshapeRow() {
        reshapeBox.removeAllViews()
        val (uri, reshape) = imageIcon(iconV) ?: return
        reshapeBox.addView(
            checkRow(getString(R.string.reshape_icon), reshape) { on ->
                iconV = if (on) "uri:$uri" else "uriraw:$uri"
                show()
            },
        )
    }
    show()
    reshapeRow()
    val onIconPicked: (String) -> Unit = {
        iconV = it.ifEmpty { defaultIcon }
        show()
        reshapeRow()
    }
    iconView.setOnClickListener { pickIcon(folder, preview = preview, current = iconV, onPicked = onIconPicked) }
    head.addView(
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                iconView,
                LinearLayout.LayoutParams((56 * dp).toInt(), (56 * dp).toInt()).apply {
                    marginEnd = (16 * dp).toInt()
                },
            )
            addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        },
    )
    head.addView(reshapeBox)
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    lateinit var onNightPicked: (String) -> Unit
    fun effectNames() =
        listOf(getString(R.string.app_anim_follow), getString(R.string.app_anim_off)) +
            APP_EFFECTS.map { v -> choiceOf("iconAnim")!!.let { c -> getString(c.names[c.values.indexOf(v)]) } }
    fun fillRows() {
        rows.removeAllViews()
        if (edit.swipe != null) {
            // A folder keeps "none", so it can opt out of the global Swipe to open; "" follows that setting.
            val shown = swipeV.ifEmpty { if (folder && looks.on("folderSwipe")) "folder" else "none" }
            rows.addView(
                listItem(symbol("up"), getString(R.string.swipe_up_action), actionName(shown, repo::appLabel)) {
                    pickAction(getString(R.string.swipe_up_action), folder) {
                        swipeV = if (it == "none" && !folder) "" else it
                        fillRows()
                    }
                },
            )
        }
        if (edit.swipeDown != null)
            rows.addView(
                listItem(
                    symbol("down"),
                    getString(R.string.swipe_down_action),
                    actionName(swipeDownV.ifEmpty { "none" }, repo::appLabel),
                ) {
                    pickAction(getString(R.string.swipe_down_action), folder) {
                        swipeDownV = if (it == "none") "" else it
                        fillRows()
                    }
                },
            )
        // Only while night mode can come on; a night icon set before stays kept either way.
        if (edit.nightIcon != null && looks.nightMode() != NightMode.OFF)
            rows.addView(
                listItem(
                    symbol("moon"),
                    getString(R.string.night_icon),
                    if (nightV.isEmpty()) getString(R.string.night_icon_same) else iconSource(nightV),
                    trailing =
                        nightV
                            .takeIf { it.isNotEmpty() }
                            ?.let { v ->
                                ImageView(this).apply {
                                    setImageDrawable(preview(v))
                                    layoutParams = LinearLayout.LayoutParams((32 * dp).toInt(), (32 * dp).toInt())
                                }
                            },
                ) {
                    pickIcon(folder, getString(R.string.night_icon_same_option), preview, nightV, onNightPicked)
                },
            )
        // Only while badges are on, as there is nothing to hide otherwise.
        if (edit.badge != null && looks.badgeMode().shows) {
            val who = { name.text.toString().trim().ifEmpty { defaultLabel } }
            fun summary() = getString(if (badgeV) R.string.badge_shown_for else R.string.badge_hidden_for, who())
            val toggle = Toggle(this, badgeV)
            rows.addView(
                listItem(symbol("badge"), getString(R.string.notification_badge), summary(), trailing = toggle) { row ->
                        badgeV = !badgeV
                        toggle.checked = badgeV
                        (((row as LinearLayout).getChildAt(1) as LinearLayout).getChildAt(1) as TextView).text =
                            summary()
                    }
                    .apply { readAsSwitch(toggle) },
            )
            if (pkg != null)
                rows.addView(
                    listItem(symbol("notifications"), getString(R.string.app_notification_settings)) {
                        runCatching {
                            startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg),
                            )
                        }
                    },
                )
        }
        // An app's own effects: its icon's animation, and how it opens.
        if (edit.anim != null) {
            val values = listOf("", "off") + APP_EFFECTS
            val names = effectNames()
            rows.addView(
                listItem(symbol("sparkle"), getString(R.string.app_icon_anim), names[if (animV == "on") 0 else values.indexOf(animV).coerceAtLeast(0)]) {
                    sheet()
                        .setTitle(R.string.app_icon_anim)
                        .setSingleChoiceItems(names.toTypedArray(), if (animV == "on") 0 else values.indexOf(animV).coerceAtLeast(0)) { d, j ->
                            d.dismiss()
                            animV = values[j]
                            fillRows()
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                },
            )
        }
        if (edit.openAnim != null) {
            val c = choiceOf("launchAnim")!!
            val values = listOf("") + c.values
            val names = listOf(getString(R.string.app_anim_follow)) + c.values.indices.map { getString(c.names[it]) }
            rows.addView(
                listItem(symbol("play"), getString(R.string.app_open_anim), names[values.indexOf(openV).coerceAtLeast(0)]) {
                    sheet()
                        .setTitle(R.string.app_open_anim)
                        .setSingleChoiceItems(names.toTypedArray(), values.indexOf(openV).coerceAtLeast(0)) { d, j ->
                            d.dismiss()
                            openV = values[j]
                            fillRows()
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                },
            )
        }
    }
    onNightPicked = {
        nightV = it
        fillRows()
    }
    fillRows()
    return EditBody(
        header = head,
        rows = rows,
        hasRows = { rows.childCount > 0 },
        collect = {
            ItemEdit(
                name.text.toString().trim(),
                iconV,
                swipeV.takeIf { edit.swipe != null },
                swipeDownV.takeIf { edit.swipeDown != null },
                nightV.takeIf { edit.nightIcon != null },
                badgeV.takeIf { edit.badge != null },
                animV.takeIf { edit.anim != null },
                openV.takeIf { edit.openAnim != null },
            )
        },
        reset = {
            name.setText("")
            iconV = defaultIcon
            nightV = ""
            animV = if (edit.anim != null) "" else animV
            openV = if (edit.openAnim != null) "" else openV
            show()
            reshapeRow()
            fillRows()
        },
        release = {
            if (IconGridActivity.onPicked === onIconPicked || IconGridActivity.onPicked === onNightPicked)
                IconGridActivity.onPicked = null
        },
    )
}

/** Where an icon value comes from, for a row's summary. */
private fun MainActivity.iconSource(icon: String): String =
    when {
        icon.startsWith("pack:") ->
            icon.removePrefix("pack:").substringBefore(':').let { p ->
                getString(R.string.icon_from_pack, iconPacks(this).firstOrNull { it.first == p }?.second ?: p)
            }
        icon.startsWith("app:") -> getString(R.string.icon_from_app)
        icon == "first" -> getString(R.string.icon_first_app)
        else -> getString(R.string.icon_from_gallery)
    }

/** Whether [key]'s app shows its notification badge: on unless its Edit sheet turned it off. */
private fun MainActivity.badgeOn(key: String) =
    synchronized(repo.customs) { repo.customs.optJSONObject(key)?.optBoolean("badge", true) != false }

private fun MainActivity.appAnimValue(key: String): String =
    synchronized(repo.customs) { repo.customs.optJSONObject(key)?.optString("anim").orEmpty() }

private fun MainActivity.appOpenValue(key: String): String =
    synchronized(repo.customs) { repo.customs.optJSONObject(key)?.optString("open").orEmpty() }

/** Sets [key]'s own icon animation and opening animation (an empty value follows the settings; "on" is kept as is). */
private fun MainActivity.setAppEffects(key: String, pkg: String, anim: String?, open: String?) {
    if (anim == null && open == null) return
    synchronized(repo.customs) {
        val c = repo.customs.optJSONObject(key) ?: JSONObject().also { repo.customs.put(key, it) }
        fun put(name: String, v: String) = if (v.isEmpty()) c.remove(name) else c.put(name, v)
        // A chosen app ("on", from the list in Settings) that keeps following the setting stays chosen.
        if (anim != null) put("anim", if (anim.isEmpty() && c.optString("anim") == "on") "on" else anim)
        if (open != null) put("open", open)
        store.putObj("custom", repo.customs)
    }
    repo.loadApps(listOf(pkg))
    drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
}

/** Turns [key]'s badge on or off everywhere the app shows (home, dock, drawer, folder totals). */
private fun MainActivity.setBadge(key: String, pkg: String, on: Boolean) {
    if (on == badgeOn(key)) return
    synchronized(repo.customs) {
        val c = repo.customs.optJSONObject(key) ?: JSONObject().also { repo.customs.put(key, it) }
        if (on) c.remove("badge") else c.put("badge", false)
        store.putObj("custom", repo.customs)
    }
    repo.loadApps(listOf(pkg))
    badges.update()
    drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
}

/**
 * [replace] puts the edited item back: on the home screen by default, or into its folder. [swipes] false hides the
 * swipe actions, for an app in a folder, whose icons take no swipes; its own settings are kept.
 */
fun MainActivity.editItem(
    item: Item,
    swipes: Boolean = true,
    replace: (Item) -> Unit = { new ->
        items.indexOf(item).takeIf { it >= 0 }?.let { replace(it, new) }
    },
    into: ((EditBody, () -> Unit) -> Unit)? = null,
) {
    val default =
        when {
            item.folder -> getString(R.string.folder)
            item.isApp -> repo.appLabel(item.appKey) ?: ""
            else -> resolve(item.copy(label = ""))?.first?.toString() ?: ""
        }
    // An app's Default is its own icon: without it, Default here fell back to an icon set from the drawer's Edit, so
    // that one could never be undone from the home screen (#92). Saved as no override, the drawer's icon cleared.
    val own = if (item.isApp) "app:${item.pkg}/${item.cls}" else ""
    editDialog(
        getString(if (item.folder) R.string.edit_folder else R.string.edit),
        ItemEdit(
            item.label,
            item.icon,
            item.swipe.takeIf { swipes },
            item.swipeDown.takeIf { swipes },
            item.nightIcon,
            badgeOn(item.appKey).takeIf { item.isApp },
            appAnimValue(item.appKey).takeIf { item.isApp },
            appOpenValue(item.appKey).takeIf { item.isApp },
        ),
        default,
        // The day icon, even at night: the night one has its own row.
        { ic -> resolve(item.copy(icon = ic, nightIcon = ""))?.second },
        item.folder,
        own,
        item.pkg.takeIf { item.isApp },
        into,
    ) { e ->
        if (own.isNotEmpty() && e.icon == own)
            synchronized(repo.customs) {
                    repo.customs
                        .optJSONObject(item.appKey)
                        ?.takeIf { it.optString("icon").isNotEmpty() }
                        ?.also {
                            it.put("icon", "")
                            store.putObj("custom", repo.customs)
                        }
                }
                ?.let {
                    repo.loadApps(listOf(item.pkg))
                    drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
                }
        e.badge?.let { setBadge(item.appKey, item.pkg, it) }
        if (item.isApp) setAppEffects(item.appKey, item.pkg, e.anim, e.openAnim)
        replace(
            item.copy(
                label = e.label,
                icon = if (e.icon == own) "" else e.icon,
                swipe = e.swipe ?: item.swipe,
                swipeDown = e.swipeDown ?: item.swipeDown,
                nightIcon = e.nightIcon ?: item.nightIcon,
            ),
        )
    }
}

/** [app]'s icon for an icon value ("" is its default), for the live preview of the icon picker. */
fun MainActivity.appIconPreview(app: App): (String) -> Drawable? = { ic ->
    icons.get(app.pkg, app.cls, ic, older = { repo.older(app) }) { app.info.getBadgedIcon(0) }
}

/** The icon value set for [app] everywhere ("" when it keeps its own). */
fun MainActivity.appIconValue(app: App): String = repo.customs.optJSONObject(app.key)?.optString("icon") ?: ""

/** Drawer edits apply to the app everywhere it has no home-screen override. */
fun MainActivity.editApp(app: App, into: ((EditBody, () -> Unit) -> Unit)? = null) {
    val c = repo.customs.optJSONObject(app.key)
    editDialog(
        getString(R.string.edit_app),
        ItemEdit(
            c?.optString("label") ?: "",
            c?.optString("icon") ?: "",
            nightIcon = c?.optString("night") ?: "",
            badge = badgeOn(app.key),
            anim = appAnimValue(app.key),
            openAnim = appOpenValue(app.key),
        ),
        app.info.label.toString(),
        appIconPreview(app),
        pkg = app.pkg,
        into = into,
    ) { e ->
        setAppEffects(app.key, app.pkg, e.anim, e.openAnim)
        synchronized(repo.customs) {
            val entry = repo.customs.optJSONObject(app.key) ?: JSONObject().also { repo.customs.put(app.key, it) }
            entry.put("label", e.label).put("icon", e.icon)
            if (e.nightIcon.isNullOrEmpty()) entry.remove("night") else entry.put("night", e.nightIcon)
            if (e.badge == false) entry.put("badge", false) else entry.remove("badge")
            store.putObj("custom", repo.customs)
        }
        repo.loadApps(listOf(app.pkg))
        drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
        render()
    }
}

/**
 * Sets [app]'s own [label] and/or [icon] everywhere (the menu's inline editor); what is left null stays. An empty label
 * brings the app's own back.
 */
fun MainActivity.updateAppCustom(app: App, label: String? = null, icon: String? = null) {
    synchronized(repo.customs) {
        val entry = repo.customs.optJSONObject(app.key) ?: JSONObject().also { repo.customs.put(app.key, it) }
        if (label != null) entry.put("label", if (label == app.info.label.toString()) "" else label)
        if (icon != null) entry.put("icon", icon)
        store.putObj("custom", repo.customs)
    }
    repo.loadApps(listOf(app.pkg))
    drawerOrNull?.let { d -> if (d.visible) d.refresh() else d.invalidate() }
    render()
}

/**
 * The icon picker, one sheet: a live [preview] of what is picked up top (when the caller can draw one), tabs (the
 * bubble styles for a folder, the installed icon packs, your own images), the default icon, and Done. [current] is the
 * value now. [default] names the first choice, which picks "". A pack, an app or an image opens its own picker and
 * ends this sheet there.
 */
fun MainActivity.pickIcon(
    folder: Boolean = false,
    default: String = getString(R.string.icon_default_option),
    preview: ((String) -> Drawable?)? = null,
    current: String = "",
    onPicked: (String) -> Unit,
) {
    val packs = iconPacks(this)
    var pending = current
    val dialogRef = arrayOfNulls<android.app.Dialog>(1)
    val pad = (20 * dp).toInt()
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, (8 * dp).toInt(), pad, (8 * dp).toInt())
    }
    // Header: the live preview and the title.
    val big =
        ImageView(this).apply {
            val p = (10 * dp).toInt()
            setPadding(p, p, p, p)
            background = rounded(m3.surfaceHighest, 26 * dp)
        }
    fun showPreview() {
        preview?.let { big.setImageDrawable(it(pending)) }
    }
    showPreview()
    // The header (live preview and title) is this sheet's stage: pinned, it stays in view while the choices scroll.
    root.addView(
        android.widget.FrameLayout(this).apply {
            tag = SHEET_STAGE
            background = rounded(m3.surfaceHigh, 20 * dp)
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 0, (36 * dp).toInt(), 0)
                    if (preview != null)
                        addView(big, LinearLayout.LayoutParams((88 * dp).toInt(), (88 * dp).toInt()).apply { marginEnd = (16 * dp).toInt() })
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(text(getString(R.string.icon), 24f))
                            if (preview != null) addView(text(getString(R.string.icon_picker_hint), 14f, m3.onSurfaceVariant))
                        },
                    )
                },
                android.widget.FrameLayout.LayoutParams(-1, -2),
            )
            addView(
                stagePinButton(),
                android.widget.FrameLayout.LayoutParams((28 * dp).toInt(), (28 * dp).toInt(), Gravity.TOP or Gravity.END),
            )
        },
    )
    val body = android.widget.FrameLayout(this)
    val tabNames = (if (folder) listOf(getString(R.string.icon_tab_bubbles)) else emptyList()) + listOf(getString(R.string.icon_tab_packs), getString(R.string.icon_tab_mine))
    val tabRow = LinearLayout(this).apply {
        background = rounded(m3.well, 14 * dp)
        val q = (4 * dp).toInt()
        setPadding(q, q, q, q)
    }
    fun endAnd(then: () -> Unit) {
        dialogRef[0]?.dismiss()
        then()
    }
    fun tile(label: String, value: String?, drawable: Drawable?, selected: Boolean, click: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val q = (8 * dp).toInt()
            setPadding(q, q, q, q)
            background = pressable(rounded(if (selected) m3.primaryContainer else m3.surfaceHighest, 18 * dp), 18 * dp)
            addView(ImageView(context).apply { setImageDrawable(drawable) }, LinearLayout.LayoutParams((56 * dp).toInt(), (56 * dp).toInt()))
            addView(text(label, 11f, if (selected) m3.onPrimaryContainer else m3.onSurface).apply { gravity = Gravity.CENTER; maxLines = 2 })
            setOnClickListener { click() }
        }
    fun grid(tiles: List<View>): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tiles.chunked(4).forEach { line ->
                addView(
                    LinearLayout(context).apply {
                        line.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins((4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt()) }) }
                        repeat(4 - line.size) { addView(View(context), LinearLayout.LayoutParams(0, 0, 1f)) }
                    },
                )
            }
        }
    lateinit var showTab: (Int) -> Unit
    fun bubbles(): View {
        val styleNames =
            mapOf(
                "gradient" to R.string.bubble_gradient, "neon" to R.string.bubble_neon, "mosaic" to R.string.bubble_mosaic,
                "pile" to R.string.bubble_pile, "orbit" to R.string.bubble_orbit, "halo" to R.string.bubble_halo, "ring" to R.string.bubble_ring,
            )
        val entries =
            listOf("first" to getString(R.string.icon_first_app), "bubble:off" to getString(R.string.bubble_off)) +
                BUBBLE_STYLES.map { st -> "bubble:$st" to getString(styleNames.getValue(st)) }
        // The style now picked, and its option (a colour, or the mosaic's background).
        val (curStyle, curOpt) = if (pending.startsWith("bubble:")) bubbleSpec(pending.removePrefix("bubble:")) else ("" to "")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(
            grid(
                entries.map { (v, label) ->
                    tile(label, v, preview?.invoke(v), if (v.startsWith("bubble:")) curStyle == v.removePrefix("bubble:") else pending == v) {
                        pending = v
                        showPreview()
                        showTab(0)
                    }
                },
            ),
        )
        fun chips(options: List<Pair<String, String>>, chosen: String, make: (String) -> String): View =
            LinearLayout(this).apply {
                setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
                options.forEachIndexed { i, (value, label) ->
                    val on = value == chosen
                    addView(
                        text(label, 13f, if (on) m3.onPrimaryContainer else m3.onSurface).apply {
                            gravity = Gravity.CENTER
                            minimumHeight = (40 * dp).toInt()
                            background = rounded(if (on) m3.primaryContainer else m3.surfaceHighest, 12 * dp)
                            setOnClickListener {
                                pending = make(value)
                                showPreview()
                                showTab(0)
                            }
                        },
                        LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = (6 * dp).toInt() },
                    )
                }
            }
        if (curStyle == "mosaic") {
            box.addView(
                chips(
                    listOf("dark" to getString(R.string.mosaicBg_dark), "glass" to getString(R.string.mosaicBg_glass), "color" to getString(R.string.mosaicBg_color), "clear" to getString(R.string.mosaicBg_clear)),
                    curOpt.ifEmpty { "dark" },
                ) { v -> "bubble:mosaic" + if (v == "dark") "" else ":$v" },
            )
        } else if (curStyle in listOf("gradient", "neon", "orbit", "halo", "ring")) {
            val tints = listOf("#E8545F", "#F2B632", "#2FA36B", "#3BB3C4", "#1E88E5", "#9B6BFF", "#C2185B", "#FFFFFF")
            val rowView = LinearLayout(this).apply { setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt()); gravity = Gravity.CENTER_VERTICAL }
            rowView.addView(
                text(getString(R.string.bubble_tint_auto), 13f, if (curOpt.isEmpty()) m3.onPrimaryContainer else m3.onSurface).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = (40 * dp).toInt()
                    setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
                    background = rounded(if (curOpt.isEmpty()) m3.primaryContainer else m3.surfaceHighest, 12 * dp)
                    setOnClickListener { pending = "bubble:$curStyle"; showPreview(); showTab(0) }
                },
            )
            tints.forEach { hexColor ->
                rowView.addView(
                    View(this).apply {
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(android.graphics.Color.parseColor(hexColor))
                            setStroke(((if (curOpt.equals(hexColor, true)) 3 else 1) * dp).toInt(), if (curOpt.equals(hexColor, true)) m3.primary else m3.onSurfaceVariant)
                        }
                        setOnClickListener { pending = "bubble:$curStyle:$hexColor"; showPreview(); showTab(0) }
                    },
                    LinearLayout.LayoutParams((28 * dp).toInt(), (28 * dp).toInt()).apply { marginStart = (8 * dp).toInt() },
                )
            }
            box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(rowView) })
        }
        return box
    }
    fun packsView(): View =
        if (packs.isEmpty()) text(getString(R.string.icon_no_packs), 14f, m3.onSurfaceVariant).apply { setPadding(0, pad / 2, 0, pad / 2) }
        else
            grid(
                packs.map { (pkg, name) ->
                    tile(name, null, runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull(), false) {
                        endAnd { pickPackIcon(pkg, onPicked) }
                    }
                },
            )
    fun mine(): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(listItem(symbol("apps"), getString(R.string.icon_from_app), null) {
                endAnd { pickApp(getString(R.string.icon_from_app)) { onPicked("app:${it.pkg}/${it.cls}") } }
            })
            addView(listItem(symbol("image"), getString(R.string.icon_from_gallery), null) {
                endAnd { pickImage { onPicked("uri:$it") } }
            })
        }
    showTab = { i ->
        tabRow.removeAllViews()
        tabNames.forEachIndexed { k, label ->
            tabRow.addView(
                text(label, 14f, if (k == i) m3.onSurface else m3.onSurfaceVariant, medium = k == i).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = (44 * dp).toInt()
                    background = pressable(if (k == i) rounded(m3.raised, 11 * dp) else null, 11 * dp)
                    setOnClickListener { showTab(k) }
                },
                LinearLayout.LayoutParams(0, -2, 1f),
            )
        }
        body.removeAllViews()
        val which = if (folder) i else i + 1
        body.addView(
            when (which) {
                0 -> bubbles()
                1 -> packsView()
                else -> mine()
            },
        )
    }
    showTab(0)
    root.addView(tabRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (16 * dp).toInt(); bottomMargin = (8 * dp).toInt() })
    root.addView(body)
    root.addView(
        listItem(symbol("refresh"), default, null) {
            pending = ""
            showPreview()
            showTab(0)
        },
    )
    root.addView(
        LinearLayout(this).apply {
            gravity = Gravity.END
            addView(tonalButton(getString(R.string.done)) {
                endAnd { if (pending != current) onPicked(pending) }
            })
        },
    )
    val scroller = ScrollView(this).apply { addView(root) }
    attachStickyStage(scroller)
    dialogRef[0] = sheet().setView(scroller).show()
}

/** Opens [pkg]'s icon grid; [onPicked] gets the icon chosen there. */
private fun MainActivity.pickPackIcon(pkg: String, onPicked: (String) -> Unit) {
    if (loadIconPack(this, pkg) == null) {
        toast(getString(R.string.icon_pack_unreadable))
        return
    }
    IconGridActivity.onPicked = onPicked
    // Its own task, as settings: as a dialog in home's task, the Home gesture faded it out and back in together with
    // home before home was told to close it (#100).
    startActivity(
        Intent(this, IconGridActivity::class.java)
            .putExtra("pack", pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
}
