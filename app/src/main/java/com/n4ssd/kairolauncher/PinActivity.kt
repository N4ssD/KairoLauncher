package com.n4ssd.kairolauncher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.UserManager
import android.widget.Toast
import com.n4ssd.kairolauncher.home.targetCells
import com.n4ssd.kairolauncher.home.widgetSpan
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.Looks
import com.n4ssd.kairolauncher.model.Store
import com.n4ssd.kairolauncher.model.editLayout
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.RED

/**
 * Accepts "add to home screen" requests from other apps (pinned shortcuts and widgets) and places them on the first
 * free spot.
 */
class PinActivity : Activity() {
    private val l10n = L10n.Holder()
    private var localeOverride: String? = null

    // As KairoActivity: Android 12 and older keep the app language in Kairo's own data.
    override fun attachBaseContext(newBase: android.content.Context) {
        localeOverride = L10n.legacyOverride(newBase)
        super.attachBaseContext(L10n.applyLocaleContext(newBase))
    }

    override fun getResources(): android.content.res.Resources = l10n.get(super.getResources(), localeOverride)

    /** The widget request and the ID reserved for it, while Android asks whether Kairo may add widgets. */
    private var binding: Pair<LauncherApps.PinItemRequest, Int>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val req = applicationContext.getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (req == null || !req.isValid) {
            finish()
            return
        }
        val looks = Looks(this)
        if (looks.on("lockLayout")) {
            Toast.makeText(this, R.string.layout_locked, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val label =
            when (req.requestType) {
                LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> req.shortcutInfo?.shortLabel?.toString()
                LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET ->
                    req.getAppWidgetProviderInfo(this)?.loadLabel(packageManager)
                else -> null
            }.orEmpty()
        // Kairo's dialog style: this activity's translucent theme would otherwise give the pre-Material one.
        val night =
            resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        android.app.AlertDialog.Builder(this, if (night) R.style.KairoDialogDark else R.style.KairoDialog)
            .setTitle(R.string.menu_add)
            .setMessage(label.ifEmpty { getString(R.string.app_name) })
            .setPositiveButton(R.string.menu_add) { _, _ ->
                if (req.isValid) add(req) else finish()
            }
            .setNegativeButton(R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
            .also { dress(it, night) }
    }

    /**
     * The window and its buttons as Kairo's others (styleDialog), which this activity can't use: it has no looks of its
     * own to draw from.
     */
    private fun dress(d: android.app.AlertDialog, night: Boolean) {
        val dp = resources.displayMetrics.density
        val ink = if (night) 0xFFF1F0F4.toInt() else 0xFF1B1B1F.toInt()
        fun face(fill: Int, rim: Int, radius: Float) =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(fill)
                cornerRadius = radius
                setStroke(maxOf(1, dp.toInt()), rim)
            }
        val inset = (24 * dp).toInt()
        val back = if (night) 0xF61E1E24.toInt() else 0xF6F4F3F8.toInt()
        d.window?.setBackgroundDrawable(
            android.graphics.drawable.InsetDrawable(
                face(back, ink and 0xFFFFFF or (0x26 shl 24), 28 * dp), inset, inset, inset, inset,
            ),
        )
        for ((which, hue) in listOf(android.app.AlertDialog.BUTTON_POSITIVE to JADE, android.app.AlertDialog.BUTTON_NEGATIVE to RED))
            d.getButton(which)?.apply {
                background =
                    android.graphics.drawable.StateListDrawable().apply {
                        addState(intArrayOf(android.R.attr.state_pressed), face(hue.accent, hue.shine, 20 * dp))
                        addState(intArrayOf(), face(ink and 0xFFFFFF or (0x14 shl 24), ink and 0xFFFFFF or (0x1F shl 24), 20 * dp))
                        setExitFadeDuration(320)
                    }
                stateListAnimator = null
                isAllCaps = false
                setTextColor(
                    android.content.res.ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                        intArrayOf(android.graphics.Color.WHITE, ink),
                    ),
                )
                setPadding((20 * dp).toInt(), 0, (20 * dp).toInt(), 0)
                (layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.marginStart = (8 * dp).toInt()
            }
    }

    /**
     * Accepting a widget request doesn't attach the widget: the launcher binds the ID first, as for one from its own
     * list, and Android asks the user when Kairo isn't allowed to yet.
     */
    private fun add(req: LauncherApps.PinItemRequest) {
        val info =
            if (req.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET)
                req.getAppWidgetProviderInfo(this)
            else null
        if (info == null) {
            addPinned(this, req)
            finish()
            return
        }
        val host = AppWidgetHost(this, MainActivity.HOST_ID)
        val id = host.allocateAppWidgetId()
        if (AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            addPinned(this, req, id)
            finish()
            return
        }
        // ponytail: not kept across a restart of this activity under Android's question; the Add dialog then shows
        // again and home's sweep frees the ID.
        binding = req to id
        runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
                MainActivity.REQ_BIND,
            )
        }
            .onFailure {
                host.deleteAppWidgetId(id)
                finish()
            }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val (req, id) = binding ?: return
        binding = null
        if (resultCode == RESULT_OK && req.isValid) addPinned(this, req, id)
        else AppWidgetHost(this, MainActivity.HOST_ID).deleteAppWidgetId(id)
        finish()
    }
}

/**
 * Shared with the "Add shortcut" flow in MainActivity. Returns true when something was added. A widget request comes
 * with [widgetId], already bound to its widget; it is freed here when the widget isn't added.
 */
fun addPinned(activity: Activity, req: LauncherApps.PinItemRequest, widgetId: Int = 0): Boolean {
    var added = false
    try {
        added = pin(activity, req, widgetId)
    } finally {
        if (!added && widgetId != 0) AppWidgetHost(activity, MainActivity.HOST_ID).deleteAppWidgetId(widgetId)
    }
    return added
}

private fun pin(activity: Activity, req: LauncherApps.PinItemRequest, widgetId: Int): Boolean {
    val store = Store(activity)
    val looks = Looks(activity)
    val sub = looks.sub
    val layout = store.load(sub)
    val serial = { h: android.os.UserHandle ->
        activity.getSystemService(UserManager::class.java).getSerialNumberForUser(h)
    }
    val (w, h) =
        when (req.requestType) {
            LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> sub to sub
            LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                val info = req.getAppWidgetProviderInfo(activity) ?: return false
                // ponytail: square sub-cells estimated from the screen width (no page margins), exact once the widget
                // is resized
                val cell = activity.resources.displayMetrics.widthPixels / (looks.cols * sub).toFloat()
                widgetSpan(
                    info.targetCells(),
                    info.minWidth,
                    info.minHeight,
                    cell,
                    cell,
                    looks.cols * sub,
                    looks.rows * sub,
                    sub,
                )
            }
            else -> return false
        }
    // Room first: accepting tells the other app it was added, and Android pins it, whether or not it then fits.
    val room = layout.roomFor(w, h, looks.cols * sub, looks.rows * sub)
    if (room == null) {
        Toast.makeText(activity, R.string.no_room, Toast.LENGTH_SHORT).show()
        return false
    }
    val (roomy, spot) = room
    val added =
        if (req.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            val s = req.shortcutInfo ?: return false
            if (!req.accept()) return false
            Item(
                spot.page,
                spot.x,
                spot.y,
                w,
                h,
                pkg = s.`package`,
                shortcutId = s.id,
                user = serial(s.userHandle),
                label = s.shortLabel?.toString() ?: "",
            )
        } else {
            if (widgetId == 0) return false
            if (!req.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId) })) return false
            Item(spot.page, spot.x, spot.y, w, h, widgetId = widgetId)
        }
    store.editLayout(sub) { it.copy(items = it.items + added, pages = maxOf(it.pages, roomy.pages)) }
    Toast.makeText(activity, R.string.added_to_home, Toast.LENGTH_SHORT).show()
    return true
}
