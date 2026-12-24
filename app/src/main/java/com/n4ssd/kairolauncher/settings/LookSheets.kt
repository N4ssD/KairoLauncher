package com.n4ssd.kairolauncher.settings

import android.app.AlertDialog
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.applyChoice
import com.n4ssd.kairolauncher.icons.CORNER_STYLES
import com.n4ssd.kairolauncher.icons.IconPack
import com.n4ssd.kairolauncher.icons.SHAPES
import com.n4ssd.kairolauncher.icons.customCorners
import com.n4ssd.kairolauncher.icons.customShape
import com.n4ssd.kairolauncher.icons.iconPacks
import com.n4ssd.kairolauncher.icons.loadIconPack
import com.n4ssd.kairolauncher.icons.shapePath
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Choice
import com.n4ssd.kairolauncher.model.LOOK
import com.n4ssd.kairolauncher.model.NIGHT_MODES
import com.n4ssd.kairolauncher.model.choiceName
import com.n4ssd.kairolauncher.model.choiceOf
import com.n4ssd.kairolauncher.model.isSchedule
import com.n4ssd.kairolauncher.model.nightMode
import com.n4ssd.kairolauncher.model.scheduleMinutes
import com.n4ssd.kairolauncher.model.scheduleName
import com.n4ssd.kairolauncher.model.scheduleTime
import com.n4ssd.kairolauncher.model.withoutCustomIcons
import com.n4ssd.kairolauncher.panel
import com.n4ssd.kairolauncher.showPage
import com.n4ssd.kairolauncher.ui.legend
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.onColor
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.chosenCard
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.chosenFace
import com.n4ssd.kairolauncher.ui.CHOSEN_INK

/**
 * The pickers of the Icons and Theme windows (docs/SETTINGS-PATTERNS.md): [iconPackPage] lists the system icons, the
 * themed ones and every installed pack as cards with a preview; [iconShapeRows] the shapes and the older-icon options;
 * [lookWiggleRow] how icons move while dragged.
 */


private val PACK_LOADER =
    java.util.concurrent
        .ThreadPoolExecutor(
            1,
            1,
            10L,
            java.util.concurrent.TimeUnit.SECONDS,
            java.util.concurrent.LinkedBlockingQueue(),
        ) { r ->
            Thread(r, "kairo-pack-preview").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }
        .apply { allowCoreThreadTimeOut(true) }
private val MAIN_HANDLER = Handler(Looper.getMainLooper())

private fun SettingsActivity.lookChoiceLabel(c: Choice, value: String): String {
    if (customCorners(value) != null) return getString(R.string.shape_custom)
    if (c.isSchedule)
        scheduleName(value)?.let {
            return it
        }
    val i = c.values.indexOf(value).coerceAtLeast(0)
    return choiceName(c, i)
}

private fun SettingsActivity.systemThemePair(): Pair<Int, Int> {
    if (Build.VERSION.SDK_INT >= 33) {
        val night =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (night) {
            getColor(android.R.color.system_neutral1_800) to getColor(android.R.color.system_accent1_100)
        } else {
            getColor(android.R.color.system_accent1_100) to getColor(android.R.color.system_neutral2_700)
        }
    }
    return 0xFFD2E3EC.toInt() to 0xFF223642.toInt()
}

private fun SettingsActivity.iconPackSettingChoice(packs: List<Pair<String, String>>): Choice =
    Choice(
        LOOK,
        "iconPack",
        R.string.set_iconPack,
        "",
        listOf("") + packs.map { it.first },
        shown = listOf(getString(R.string.iconPack_system)) + packs.map { it.second },
    )

// ---- 1. Icon pack (iconPack + themedIcons + autogen) ----

private data class SampleApp(val app: App, val label: String, val raw: Drawable, val hasMonochrome: Boolean)

private fun SettingsActivity.collectSampleApps(limit: Int = 5): List<SampleApp> {
    val candidates =
        home.repo.apps.values
            .filter { !home.repo.spaces.isWork(it) }
            .sortedBy { home.repo.label(it).lowercase() }
            .take(40)
    val pm = packageManager
    val loaded = candidates.mapNotNull { app ->
        val raw =
            runCatching { pm.getActivityIcon(ComponentName(app.pkg, app.cls)) }.getOrNull() ?: return@mapNotNull null
        val hasMono = Build.VERSION.SDK_INT >= 33 && (raw as? AdaptiveIconDrawable)?.monochrome != null
        SampleApp(app, home.repo.label(app), raw, hasMono)
    }
    val ordered = loaded.sortedByDescending { it.hasMonochrome }
    return ordered.take(limit)
}

private fun SettingsActivity.clippedDrawableView(
    drawable: Drawable?,
    shape: String,
    sizeDp: Float,
    fallbackColor: Int = 0xFF3E4E5E.toInt(),
): ImageView =
    ImageView(this).apply {
        val px = (sizeDp * dp).roundToInt()
        val copy = drawable?.constantState?.newDrawable(resources)?.mutate() ?: drawable
        setImageDrawable(
            canvasDrawable(sizeDp, sizeDp) { canvas, w, h ->
                val rect = Rect(0, 0, w.roundToInt(), h.roundToInt())
                val path = shapePath(shape, rect)
                canvas.save()
                canvas.clipPath(path)
                if (copy != null) {
                    copy.setBounds(0, 0, w.roundToInt(), h.roundToInt())
                    copy.draw(canvas)
                } else {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fallbackColor }
                    canvas.drawRect(0f, 0f, w, h, p)
                }
                canvas.restore()
                val ring =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 0.7f * dp
                        color = withAlpha(Color.WHITE, 0x2A)
                    }
                canvas.drawPath(path, ring)
            },
        )
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(px, px)
    }

private fun SettingsActivity.themedVariant(raw: Drawable): Drawable {
    if (Build.VERSION.SDK_INT >= 33 && raw is AdaptiveIconDrawable) {
        val mono = raw.monochrome
        if (mono != null) {
            val (bg, fg) = systemThemePair()
            val copy = mono.constantState?.newDrawable(resources)?.mutate() ?: mono.mutate()
            copy.setTint(fg)
            return AdaptiveIconDrawable(ColorDrawable(bg), copy)
        }
    }
    return raw
}

private fun SettingsActivity.autogenPreview(pack: IconPack, raw: Drawable, pkg: String, sizePx: Int): Drawable {
    if (pack.back.isEmpty()) return raw
    val back = pack.drawable(pack.back[abs(pkg.hashCode() % pack.back.size)]) ?: return raw
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    back.setBounds(0, 0, sizePx, sizePx)
    back.draw(c)
    val inner = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val ic = Canvas(inner)
    val pad = ((1f - pack.scale) * sizePx / 2f).toInt().coerceIn(0, sizePx / 3)
    val copy = raw.constantState?.newDrawable(resources)?.mutate() ?: raw
    copy.setBounds(pad, pad, sizePx - pad, sizePx - pad)
    copy.draw(ic)
    pack.mask
        ?.let { pack.drawable(it) }
        ?.let { mask ->
            val maskBmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            mask.setBounds(0, 0, sizePx, sizePx)
            mask.draw(Canvas(maskBmp))
            ic.drawBitmap(maskBmp, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            maskBmp.recycle()
        }
    c.drawBitmap(inner, 0f, 0f, null)
    inner.recycle()
    pack.upon
        ?.let { pack.drawable(it) }
        ?.let { upon ->
            upon.setBounds(0, 0, sizePx, sizePx)
            upon.draw(c)
        }
    return android.graphics.drawable.BitmapDrawable(resources, bmp)
}

/** The icon packs as cards with a preview, in the Icons window. */
fun SettingsActivity.iconPackPage(list: LinearLayout) {
    val installedPacks = iconPacks(this)
    val packChoice = iconPackSettingChoice(installedPacks)
    val themedChoice = choiceOf("themedIcons")!!
    val autogenChoice = choiceOf("autogen")!!
    val shape = looks.str("shape")
    val iconPx = (44 * dp).roundToInt()

    var samples: List<SampleApp> = emptyList()
    var selectedPkg = looks.iconPack
    var themedOn = looks.on("themedIcons") && Build.VERSION.SDK_INT >= 33
    var autogenOn = looks.on("autogen")

    val loadedPacks = LinkedHashMap<String, IconPack?>()
    val previewCache = LinkedHashMap<String, List<Pair<Drawable?, String>>>()
    val host = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    list.addView(host, LinearLayout.LayoutParams(-1, -2))

    val hMargin = 0
    val cardGap = (10 * dp).roundToInt()
    val builtinHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val packHolders = LinkedHashMap<String, FrameLayout>()
    val optionsHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun radioIndicator(selected: Boolean): View =
        View(this).apply {
            background =
                canvasDrawable(20f, 20f) { c, w, h ->
                    val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    val r = minOf(w, h) / 2f - 1.5f * dp
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 2f * dp
                    p.color = if (selected) m3.on else m3.outline
                    c.drawCircle(w / 2f, h / 2f, r, p)
                    if (selected) {
                        p.style = Paint.Style.FILL
                        p.color = m3.on
                        c.drawCircle(w / 2f, h / 2f, r * 0.52f, p)
                    }
                }
            layoutParams =
                LinearLayout.LayoutParams((20 * dp).roundToInt(), (20 * dp).roundToInt()).apply {
                    marginEnd = (12 * dp).roundToInt()
                }
        }

    fun packCard(
        title: String,
        subtitle: String,
        tagText: String,
        active: Boolean,
        icons: List<Pair<Drawable?, String>>,
        highlightLastAsUncovered: Boolean,
        onTap: () -> Unit,
    ): View {
        val bg =
            if (active) chosenCard(18 * dp) else frost(18 * dp)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (12 * dp).roundToInt()
            setPadding(pad, pad, pad, pad)
            background = pressable(bg, 18 * dp)
            radioAccessibility(active)
            contentDescription = "$title, $subtitle"
            setOnClickListener {
                tick()
                onTap()
            }

            // Header row: radio + title/sub + pill tag
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(radioIndicator(active))
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(
                                text(title, 15.5f, m3.onSurface, medium = active).apply {
                                    maxLines = 1
                                    ellipsize = TextUtils.TruncateAt.END
                                },
                            )
                            addView(
                                text(subtitle, 12.5f, m3.onSurfaceVariant).apply {
                                    maxLines = 2
                                    ellipsize = TextUtils.TruncateAt.END
                                },
                            )
                        },
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                    addView(
                        text(
                                if (active) getString(R.string.iconPack_active_tag) else tagText,
                                11f,
                                if (active) CHOSEN_INK else m3.onSurfaceVariant,
                                medium = true,
                            )
                            .apply {
                                background = if (active) chosenFace(99 * dp) else frost(99 * dp)
                                setPadding(
                                    (9 * dp).roundToInt(),
                                    (3 * dp).roundToInt(),
                                    (9 * dp).roundToInt(),
                                    (3 * dp).roundToInt(),
                                )
                            },
                        LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * dp).roundToInt() },
                    )
                },
            )

            // 5-icon spacious wallpaper preview strip
            val wall =
                LinearLayout(context).apply {
                    background =
                        GradientDrawable(
                                GradientDrawable.Orientation.TL_BR,
                                intArrayOf(0xFF33404E.toInt(), 0xFF242E38.toInt(), 0xFF1E232B.toInt()),
                            )
                            .apply { cornerRadius = 14 * dp }
                    setPadding(
                        (8 * dp).roundToInt(),
                        (10 * dp).roundToInt(),
                        (8 * dp).roundToInt(),
                        (8 * dp).roundToInt(),
                    )
                    isBaselineAligned = false
                    icons.take(5).forEachIndexed { idx, (drawable, label) ->
                        val isUnc = highlightLastAsUncovered && idx == icons.lastIndex
                        addView(
                            LinearLayout(context).apply {
                                orientation = LinearLayout.VERTICAL
                                gravity = Gravity.CENTER_HORIZONTAL
                                addView(clippedDrawableView(drawable, shape, 40f))
                                addView(
                                    text(
                                            label,
                                            10.5f,
                                            if (isUnc) 0xFFF7B27B.toInt() else withAlpha(Color.WHITE, 0xD8),
                                            medium = isUnc,
                                        )
                                        .apply {
                                            gravity = Gravity.CENTER
                                            maxLines = 1
                                            ellipsize = TextUtils.TruncateAt.END
                                            setPadding(0, (5 * dp).roundToInt(), 0, 0)
                                        },
                                )
                            },
                            LinearLayout.LayoutParams(0, -2, 1f),
                        )
                    }
                }
            addView(wall, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).roundToInt() })
        }
    }

    fun sectionLabel(titleRes: Int, first: Boolean = false): View =
        legend(getString(titleRes), 12f).apply {
            val h = (4 * dp).roundToInt()
            setPaddingRelative(h, ((if (first) 6 else 16) * dp).roundToInt(), h, (8 * dp).roundToInt())
        }

    fun placeholderIcons(withUncovered: Boolean): List<Pair<Drawable?, String>> =
        if (withUncovered) {
            List(4) { null to "" } + listOf(null to getString(R.string.iconPack_uncovered_short))
        } else {
            List(5) { null to "" }
        }

    fun buildPackPreviewIcons(
        loaded: IconPack?,
        curSamples: List<SampleApp>,
        useAutogen: Boolean,
        useThemed: Boolean,
    ): List<Pair<Drawable?, String>> {
        if (loaded == null) {
            return if (curSamples.isEmpty()) placeholderIcons(true)
            else
                curSamples.take(4).map { null to it.label } +
                    listOf(null to getString(R.string.iconPack_uncovered_short))
        }
        val matched = ArrayList<Pair<Drawable?, String>>(4)
        var uncoveredSample: SampleApp? = null
        for (s in curSamples) {
            val resName = loaded.map["${s.app.pkg}/${s.app.cls}"]
            val dr = resName?.let { loaded.drawable(it) }
            if (dr != null && matched.size < 4) {
                matched += dr to s.label
            } else if (dr == null && uncoveredSample == null) {
                uncoveredSample = s
            }
        }
        if (matched.size < 4) {
            for (name in loaded.map.values) {
                if (matched.size >= 4) break
                val dr = loaded.drawable(name) ?: continue
                matched += dr to ""
            }
        }
        while (matched.size < 4) {
            val s = curSamples.getOrNull(matched.size)
            matched += (s?.raw) to (s?.label ?: "")
        }
        val uncApp = uncoveredSample ?: curSamples.lastOrNull()
        val uncDrawable =
            if (uncApp != null) {
                val base = if (useThemed) themedVariant(uncApp.raw) else uncApp.raw
                if (useAutogen && loaded.back.isNotEmpty()) {
                    autogenPreview(loaded, base, uncApp.app.pkg, iconPx)
                } else base
            } else null
        return matched + listOf(uncDrawable to getString(R.string.iconPack_uncovered_short))
    }

    lateinit var refreshBuiltins: () -> Unit
    lateinit var refreshPackCard: (String, String) -> Unit
    lateinit var refreshOptions: () -> Unit

    fun selectBuiltin(themed: Boolean) {
        val prevPkg = selectedPkg
        selectedPkg = ""
        themedOn = themed
        applyChoice(packChoice, "")
        if (Build.VERSION.SDK_INT >= 33) applyChoice(themedChoice, if (themed) "on" else "off")
        refreshBuiltins()
        if (prevPkg.isNotEmpty()) {
            installedPacks.firstOrNull { it.first == prevPkg }?.let { refreshPackCard(it.first, it.second) }
        }
        refreshOptions()
    }

    fun selectInstalledPack(pkg: String) {
        val prevPkg = selectedPkg
        selectedPkg = pkg
        applyChoice(packChoice, pkg)
        refreshBuiltins()
        if (prevPkg.isNotEmpty() && prevPkg != pkg) {
            installedPacks.firstOrNull { it.first == prevPkg }?.let { refreshPackCard(it.first, it.second) }
        }
        installedPacks.firstOrNull { it.first == pkg }?.let { refreshPackCard(it.first, it.second) }
        refreshOptions()
    }

    refreshBuiltins = {
        builtinHolder.removeAllViews()
        val sysIcons =
            if (samples.isEmpty()) placeholderIcons(false) else samples.map { it.raw as Drawable? to it.label }
        builtinHolder.addView(
            packCard(
                getString(R.string.iconPack_system),
                getString(R.string.iconPack_system_info),
                getString(R.string.iconPack_builtin_tag),
                active = selectedPkg.isEmpty() && !themedOn,
                icons = sysIcons,
                highlightLastAsUncovered = false,
            ) {
                selectBuiltin(false)
            },
            LinearLayout.LayoutParams(-1, -2).apply { setMargins(hMargin, 0, hMargin, 0) },
        )
        if (Build.VERSION.SDK_INT >= 33) {
            val themedIcons =
                if (samples.isEmpty()) placeholderIcons(false)
                else samples.map { themedVariant(it.raw) as Drawable? to it.label }
            builtinHolder.addView(
                packCard(
                    getString(R.string.iconPack_themed),
                    getString(R.string.iconPack_themed_info),
                    getString(R.string.iconPack_builtin_tag),
                    active = selectedPkg.isEmpty() && themedOn,
                    icons = themedIcons,
                    highlightLastAsUncovered = false,
                ) {
                    selectBuiltin(true)
                },
                LinearLayout.LayoutParams(-1, -2).apply { setMargins(hMargin, cardGap, hMargin, 0) },
            )
        }
    }

    refreshPackCard = { pkg, label ->
        val slot = packHolders[pkg]
        if (slot != null) {
            slot.removeAllViews()
            val icons = previewCache[pkg] ?: placeholderIcons(true)
            slot.addView(
                packCard(
                    label,
                    pkg,
                    getString(R.string.iconPack_installed_tag),
                    active = selectedPkg == pkg,
                    icons = icons,
                    highlightLastAsUncovered = true,
                ) {
                    selectInstalledPack(pkg)
                },
                FrameLayout.LayoutParams(-1, -2),
            )
        }
    }

    fun recomputePackPreviewsAsync() {
        val actRef = WeakReference(this)
        val curSamples = samples
        val curAutogen = autogenOn
        val curThemed = themedOn
        val snapshot = loadedPacks.entries.map { it.key to it.value }
        PACK_LOADER.execute {
            for ((pkg, loaded) in snapshot) {
                val act = actRef.get() ?: return@execute
                if (act.isDestroyed || !host.isAttachedToWindow) return@execute
                val icons = act.run { buildPackPreviewIcons(loaded, curSamples, curAutogen, curThemed) }
                val label = installedPacks.firstOrNull { it.first == pkg }?.second ?: pkg
                MAIN_HANDLER.post {
                    val ui = actRef.get() ?: return@post
                    if (!ui.isDestroyed && host.isAttachedToWindow) {
                        previewCache[pkg] = icons
                        refreshPackCard(pkg, label)
                    }
                }
            }
        }
    }

    refreshOptions = {
        optionsHolder.removeAllViews()
        if (installedPacks.isNotEmpty()) {
            val isCustom = selectedPkg.isNotEmpty()
            val rows = mutableListOf<View>()
            rows +=
                sheetToggle(
                    getString(R.string.iconPack_autogen_title),
                    getString(if (isCustom) R.string.iconPack_autogen_info else R.string.iconPack_autogen_unused),
                    checked = autogenOn,
                    enabled = isCustom,
                ) { checked ->
                    autogenOn = checked
                    applyChoice(autogenChoice, if (checked) "on" else "off")
                    recomputePackPreviewsAsync()
                }
            if (Build.VERSION.SDK_INT >= 33) {
                rows +=
                    sheetToggle(
                        getString(R.string.set_themedIcons),
                        getString(if (isCustom) R.string.iconPack_themed_info else R.string.iconPack_autogen_unused),
                        checked = themedOn,
                        enabled = isCustom,
                    ) { checked ->
                        themedOn = checked
                        applyChoice(themedChoice, if (checked) "on" else "off")
                        recomputePackPreviewsAsync()
                    }
            }
            optionsHolder.addView(sectionLabel(R.string.sec_icon_pack_options))
            optionsHolder.addView(cards(rows))
        }
    }

    host.addView(sectionLabel(R.string.sec_icon_pack_builtin, first = true))
    host.addView(builtinHolder, LinearLayout.LayoutParams(-1, -2))
    host.addView(sectionLabel(R.string.sec_icon_pack_installed))
    if (installedPacks.isEmpty()) {
        host.addView(
            text(getString(R.string.iconPack_none_installed), 13.5f, m3.onSurfaceVariant).apply {
                background = frost(16 * dp)
                val p = (14 * dp).roundToInt()
                setPadding(p, p, p, p)
            },
            LinearLayout.LayoutParams(-1, -2).apply { setMargins(hMargin, 0, hMargin, 0) },
        )
    } else {
        installedPacks.forEachIndexed { idx, (pkg, label) ->
            val slot = FrameLayout(this)
            packHolders[pkg] = slot
            host.addView(
                slot,
                LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(hMargin, if (idx == 0) 0 else cardGap, hMargin, 0)
                },
            )
            refreshPackCard(pkg, label)
        }
        host.addView(optionsHolder, LinearLayout.LayoutParams(-1, -2))
    }

    refreshBuiltins()
    refreshOptions()

    // Load sample icons and installed icon packs off the UI thread so the page opens with zero main-thread disk I/O.
    val actRef = WeakReference(this)
    PACK_LOADER.execute {
        val act = actRef.get() ?: return@execute
        if (act.isDestroyed) return@execute
        val loadedSamples = act.collectSampleApps(5)
        MAIN_HANDLER.post {
            val ui = actRef.get() ?: return@post
            if (!ui.isDestroyed && host.isAttachedToWindow) {
                samples = loadedSamples
                refreshBuiltins()
            }
        }
        for ((pkg, label) in installedPacks) {
            val a = actRef.get() ?: return@execute
            if (a.isDestroyed) return@execute
            val activePack = runCatching { a.home.repo.activeIconPack }.getOrNull()
            val pack = if (activePack?.pkg == pkg) activePack else loadIconPack(a, pkg)
            val icons = buildPackPreviewIcons(pack, loadedSamples, autogenOn, themedOn)
            MAIN_HANDLER.post {
                val ui = actRef.get() ?: return@post
                if (!ui.isDestroyed && host.isAttachedToWindow) {
                    loadedPacks[pkg] = pack
                    previewCache[pkg] = icons
                    refreshPackCard(pkg, label)
                }
            }
        }
    }
}

// ---- 2. Icon shape & style (shape + reshape + normalize + iconShadow) ----

internal fun SettingsActivity.shapePreviewIcon(
    kind: Int, // 0 = adaptive, 1 = unthemed legacy, 2 = pack-styled
    shape: String,
    reshape: String,
    normalize: Boolean,
    shadow: Boolean,
    legacy: Boolean, // Android 7.1 icons: the legacy sample is an app's older square icon
): Drawable =
    canvasDrawable(44f, 44f) { canvas, w, h ->
        val pad = (3 * dp).roundToInt()
        val rect = Rect(pad, pad, w.roundToInt() - pad, h.roundToInt() - pad)
        val path = shapePath(shape, rect)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun drawShadowIfOn(customPath: Path = path) {
            if (!shadow) return
            p.style = Paint.Style.FILL
            p.color = withAlpha(Color.BLACK, 0x55)
            canvas.save()
            canvas.translate(0f, 2.2f * dp)
            canvas.drawPath(customPath, p)
            canvas.restore()
        }

        val scale = if (normalize) 1f else 0.86f
        val cx = w / 2f
        val cy = h / 2f

        when (kind) {
            0 -> {
                // Adaptive mail app — always clipped to chosen shape
                drawShadowIfOn()
                canvas.save()
                canvas.clipPath(path)
                p.style = Paint.Style.FILL
                p.color = 0xFF2F6CE5.toInt()
                canvas.drawRect(0f, 0f, w, h, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.9f * dp
                p.strokeCap = Paint.Cap.ROUND
                p.strokeJoin = Paint.Join.ROUND
                p.color = Color.WHITE
                val mw = w * 0.44f
                val mh = h * 0.32f
                val mr = RectF(cx - mw / 2f, cy - mh / 2f, cx + mw / 2f, cy + mh / 2f)
                canvas.drawRoundRect(mr, 2.5f * dp, 2.5f * dp, p)
                val flap =
                    Path().apply {
                        moveTo(mr.left + 1.5f * dp, mr.top + 1.5f * dp)
                        lineTo(cx, cy + 1f * dp)
                        lineTo(mr.right - 1.5f * dp, mr.top + 1.5f * dp)
                    }
                canvas.drawPath(flap, p)
                canvas.restore()
            }
            1 -> {
                // Unthemed legacy triangle icon — reshaped on "unthemed" or "always"; a 7.1 icon only on "always"
                val reshaped = reshape == "always" || (!legacy && reshape == "unthemed")
                val tri =
                    Path().apply {
                        val r = (w * (if (reshaped) 0.25f else 0.36f * scale))
                        moveTo(cx, cy - r)
                        lineTo(cx + r * 0.96f, cy + r * 0.85f)
                        lineTo(cx - r * 0.96f, cy + r * 0.85f)
                        close()
                    }
                if (reshaped) {
                    drawShadowIfOn()
                    canvas.save()
                    canvas.clipPath(path)
                    p.style = Paint.Style.FILL
                    p.color = 0xFF33322E.toInt()
                    canvas.drawRect(0f, 0f, w, h, p)
                    p.color = 0xFFF08230.toInt()
                    canvas.drawPath(tri, p)
                    p.color = Color.WHITE
                    canvas.drawCircle(cx, cy + 2.5f * dp, 2.5f * dp, p)
                    canvas.restore()
                } else if (legacy) {
                    val r = w * 0.36f * scale
                    val square =
                        Path().apply { addRoundRect(cx - r, cy - r, cx + r, cy + r, r / 4, r / 4, Path.Direction.CW) }
                    drawShadowIfOn(square)
                    p.style = Paint.Style.FILL
                    p.color = 0xFFF08230.toInt()
                    canvas.drawPath(square, p)
                    p.color = Color.WHITE
                    canvas.drawCircle(cx, cy, 3f * dp, p)
                } else {
                    drawShadowIfOn(tri)
                    p.style = Paint.Style.FILL
                    p.color = 0xFFF08230.toInt()
                    canvas.drawPath(tri, p)
                    p.color = Color.WHITE
                    canvas.drawCircle(cx, cy + 3.2f * dp, 3f * dp, p)
                }
            }
            else -> {
                // Pack-styled freeform leaf icon — keeps pack shape on "off"/"unthemed", framed only on "always"
                val forcedPlate = reshape == "always"
                val leaf =
                    Path().apply {
                        val r = w * (if (forcedPlate) 0.27f else 0.39f * scale)
                        moveTo(cx, cy - r)
                        cubicTo(cx + r * 0.85f, cy - r * 0.4f, cx + r * 0.95f, cy + r * 0.65f, cx, cy + r)
                        cubicTo(cx - r * 0.95f, cy + r * 0.65f, cx - r * 0.85f, cy - r * 0.4f, cx, cy - r)
                        close()
                    }
                if (forcedPlate) {
                    drawShadowIfOn()
                    canvas.save()
                    canvas.clipPath(path)
                    p.style = Paint.Style.FILL
                    p.color = 0xFF28403A.toInt()
                    canvas.drawRect(0f, 0f, w, h, p)
                    p.color = 0xFF63B398.toInt()
                    canvas.drawPath(leaf, p)
                    canvas.restore()
                } else {
                    drawShadowIfOn(leaf)
                    p.style = Paint.Style.FILL
                    p.color = 0xFF63B398.toInt()
                    canvas.drawPath(leaf, p)
                }
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.6f * dp
                p.strokeCap = Paint.Cap.ROUND
                p.color = Color.WHITE
                val stem = w * (if (forcedPlate) 0.14f else 0.21f * scale)
                canvas.drawLine(cx, cy - stem * 0.5f, cx, cy + stem, p)
                canvas.drawLine(cx, cy + stem * 0.1f, cx + stem * 0.55f, cy - stem * 0.35f, p)
            }
        }
    }

/** The icons' shape, in the Icons window: the shapes, then how older icons are treated. */
internal fun SettingsActivity.iconShapeRows(list: LinearLayout, picture: () -> Unit) {
    val shapeChoice = choiceOf("shape")!!
    val reshapeChoice = choiceOf("reshape")!!
    val normalizeChoice = choiceOf("normalize")!!
    val shadowChoice = choiceOf("iconShadow")!!
    val legacyChoice = choiceOf("legacyIcons")!!

    var shape = looks.str("shape")
    var reshape = looks.str("reshape")
    var normalize = looks.on("normalize")
    var shadow = looks.on("iconShadow")
    var legacy = looks.on("legacyIcons")

    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    list.addView(root)

    fun compactShapeGrid(onPick: (String) -> Unit): View {
        val gap = (5 * dp).roundToInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            (SHAPES + CUSTOM_TILE).chunked(4).forEachIndexed { rowIdx, rowShapes ->
                val row =
                    LinearLayout(context).apply {
                        isBaselineAligned = false
                        rowShapes.forEachIndexed { colIdx, shapeKey ->
                            val custom = shapeKey == CUSTOM_TILE
                            val selected = if (custom) customCorners(shape) != null else shapeKey == shape
                            val label = lookChoiceLabel(shapeChoice, shapeKey)
                            val drawn = if (custom && !selected) CUSTOM_TILE else if (custom) shape else shapeKey
                            val bg =
                                if (selected) chosenCard(12 * dp) else frost(12 * dp)
                            val card =
                                LinearLayout(context).apply {
                                    orientation = LinearLayout.VERTICAL
                                    gravity = Gravity.CENTER_HORIZONTAL
                                    minimumHeight = (54 * dp).roundToInt()
                                    setPadding(
                                        (3 * dp).roundToInt(),
                                        (7 * dp).roundToInt(),
                                        (3 * dp).roundToInt(),
                                        (6 * dp).roundToInt(),
                                    )
                                    background = pressable(bg, 12 * dp)
                                    radioAccessibility(selected)
                                    contentDescription = label
                                    addView(
                                        ImageView(context).apply {
                                            setImageDrawable(
                                                canvasDrawable(22f, 22f) { c, w, h ->
                                                    val inset = (1.5f * dp).roundToInt()
                                                    val path =
                                                        shapePath(
                                                            drawn,
                                                            Rect(
                                                                inset,
                                                                inset,
                                                                w.roundToInt() - inset,
                                                                h.roundToInt() - inset,
                                                            ),
                                                        )
                                                    val paint =
                                                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                                            color = if (selected) m3.signal else m3.onSurfaceVariant
                                                        }
                                                    c.drawPath(path, paint)
                                                },
                                            )
                                            scaleType = ImageView.ScaleType.FIT_CENTER
                                        },
                                        LinearLayout.LayoutParams((22 * dp).roundToInt(), (22 * dp).roundToInt()),
                                    )
                                    addView(
                                        text(
                                                label,
                                                10f,
                                                if (selected) m3.onSurface else m3.onSurfaceVariant,
                                                medium = selected,
                                            )
                                            .apply {
                                                gravity = Gravity.CENTER
                                                maxLines = 2
                                                ellipsize = TextUtils.TruncateAt.END
                                                setPadding(0, (4 * dp).roundToInt(), 0, 0)
                                            },
                                    )
                                    setOnClickListener {
                                        tick()
                                        onPick(shapeKey)
                                    }
                                }
                            addView(
                                card,
                                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                                    if (colIdx > 0) marginStart = gap
                                },
                            )
                        }
                    }
                addView(row, LinearLayout.LayoutParams(-1, -2).apply { if (rowIdx > 0) topMargin = gap })
            }
        }
    }

    fun rebuild() {
        root.removeAllViews()

        // The 15 shapes and Custom in a 4x4 grid; Custom opens the corner editor over the window.
        fun pick(picked: String) {
            shape = picked
            applyChoice(shapeChoice, picked)
            picture()
            rebuild()
        }
        val grid =
            compactShapeGrid { picked ->
                if (picked == CUSTOM_TILE) showCustomShapeSheet(shape, ::pick) else pick(picked)
            }
        val inside = (8 * dp).roundToInt()
        grid.setPadding(inside, inside, inside, inside)
        root.addView(card(grid), cardParams())

        // How older icons are drawn: reshaped, evened out, shadowed, or as before Android 8.
        val reshapeLabels =
            listOf(
                getString(R.string.reshape_off),
                getString(R.string.reshape_unthemed_short),
                getString(R.string.reshape_always),
            )
        val reshapeIdx = reshapeChoice.values.indexOf(reshape).coerceAtLeast(0)
        fun switch(c: Choice, on: Boolean) {
            applyChoice(c, if (on) "on" else "off")
            picture()
        }
        root.addView(
            sheetPanel(
                listOf(
                    segmentedRow(getString(R.string.set_reshape), reshapeLabels, reshapeIdx) { idx ->
                        reshape = reshapeChoice.values[idx]
                        applyChoice(reshapeChoice, reshape)
                        picture()
                        rebuild()
                    },
                    sheetToggle(getString(R.string.set_normalize), checked = normalize) { on ->
                        normalize = on
                        switch(normalizeChoice, on)
                    },
                    sheetToggle(getString(R.string.set_iconShadow), checked = shadow) { on ->
                        shadow = on
                        switch(shadowChoice, on)
                    },
                    sheetToggle(getString(R.string.set_legacyIcons), getString(R.string.set_legacyIcons_info), checked = legacy) { on ->
                        legacy = on
                        switch(legacyChoice, on)
                    },
                ),
            ),
        )

        // After an icon pack change, every icon picked by hand at once.
        val custom = customIconCount()
        if (custom > 0)
            root.addView(
                sheetPanel(
                    listOf(
                        listItem(
                            null,
                            getString(R.string.reset_icons),
                            resources.getQuantityString(R.plurals.reset_icons_info, custom, custom),
                        ) {
                            dialog()
                                .setTitle(resources.getQuantityString(R.plurals.reset_icons_title, custom, custom))
                                .setMessage(R.string.reset_icons_body)
                                .setNegativeButton(R.string.cancel, null)
                                .setPositiveButton(R.string.reset_icons_ok) { _, _ ->
                                    resetCustomIcons()
                                    rebuild()
                                }
                                .show()
                        },
                    ),
                ),
            )
    }

    rebuild()
}

/** Icons picked in Edit: on home, in the dock and folders ([withoutCustomIcons]) and in the drawer (repo.customs). */
private fun SettingsActivity.customIconCount(): Int =
    withoutCustomIcons(home.items).second +
        synchronized(home.repo.customs) {
            home.repo.customs.keys().asSequence().count {
                home.repo.customs.optJSONObject(it)?.optString("icon").orEmpty().isNotEmpty()
            }
        }

/** Puts every icon picked in Edit back to the default, in one layout edit; names and other edits stay. */
private fun SettingsActivity.resetCustomIcons() {
    val h = home
    h.editLayout(redraw = false) { it.copy(items = withoutCustomIcons(it.items).first) }
    val pkgs =
        synchronized(h.repo.customs) {
            val keys =
                h.repo.customs.keys().asSequence().toList().filter {
                    h.repo.customs.optJSONObject(it)?.optString("icon").orEmpty().isNotEmpty()
                }
            keys.forEach { k ->
                val c = h.repo.customs.getJSONObject(k)
                c.remove("icon")
                if (c.optString("label").isEmpty()) h.repo.customs.remove(k)
            }
            store.putObj("custom", h.repo.customs)
            keys.map { it.substringBefore('/') }.distinct()
        }
    if (pkgs.isNotEmpty()) h.repo.loadApps(pkgs)
    h.drawerOrNull?.invalidate()
    h.stale = true
}

/** The Custom tile of the shape grid, drawn as this shape until a custom shape is chosen. */
private const val CUSTOM_TILE = "custom:r50,c20,r50,c20"

/** The corner editor the Custom tile opens: a size and style per corner, the four linked until one is picked. */
private fun SettingsActivity.showCustomShapeSheet(current: String, onDone: (String) -> Unit) {
    val corners = (customCorners(current) ?: List(4) { 'r' to 20 }).toMutableList()
    var corner = if (corners.distinct().size == 1) -1 else 0 // -1: all four
    val cornerNames =
        listOf(
                R.string.corner_top_left,
                R.string.corner_top_right,
                R.string.corner_bottom_right,
                R.string.corner_bottom_left,
            )
            .map(::getString)
    val styleNames = listOf(R.string.corner_round, R.string.corner_squircle, R.string.corner_cut).map(::getString)
    val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    var tapX = 0f
    var tapY = 0f
    val preview =
        object : View(this) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            override fun onDraw(canvas: Canvas) {
                val side = 120 * dp
                val l = (width - side) / 2
                val t = (height - side) / 2
                val box = Rect(l.roundToInt(), t.roundToInt(), (l + side).roundToInt(), (t + side).roundToInt())
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                canvas.drawPath(shapePath(customShape(corners), box), paint)
                paint.color = 0xFF3D7BE0.toInt()
                canvas.drawCircle(width / 2f, height / 2f, side * 0.2f, paint)
                // A handle just outside each corner; the one being edited is ringed and carries the signal dot.
                val out = 6 * dp
                listOf(
                        l - out to t - out,
                        l + side + out to t - out,
                        l + side + out to t + side + out,
                        l - out to t + side + out,
                    )
                    .forEachIndexed { i, (x, y) ->
                        val on = i == corner
                        paint.style = Paint.Style.FILL
                        paint.color = m3.raised
                        canvas.drawCircle(x, y, 11 * dp, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = if (on) 2 * dp else dp
                        paint.color = if (on) m3.on else m3.outlineVariant
                        canvas.drawCircle(x, y, 11 * dp, paint)
                        paint.style = Paint.Style.FILL
                        paint.color = if (on) m3.signal else m3.outline
                        canvas.drawCircle(x, y, 3.5f * dp, paint)
                    }
            }

            override fun onTouchEvent(e: MotionEvent): Boolean {
                tapX = e.x
                tapY = e.y
                return super.onTouchEvent(e)
            }
        }
    fun rebuild() {
        preview.invalidate()
        controls.removeAllViews()
        val shown = corners[corner.coerceAtLeast(0)]
        fun set(change: (Pair<Char, Int>) -> Pair<Char, Int>) {
            for (i in if (corner < 0) 0..3 else corner..corner) corners[i] = change(corners[i])
            preview.invalidate()
        }
        controls.addView(
            wrappingChipsRow(
                getString(R.string.corners),
                listOf(getString(R.string.corner_all)) + cornerNames,
                corner + 1,
            ) {
                corner = it - 1
                rebuild()
            },
        )
        controls.addView(
            sheetToggle(getString(R.string.corner_rounded), checked = shown.second > 0) { on ->
                set { (style, n) -> style to if (on) (if (n > 0) n else 25) else 0 }
                rebuild()
            },
        )
        controls.addView(
            sheetSlider(
                getString(R.string.corner_size),
                getString(R.string.percent, shown.second),
                10,
                shown.second / 5,
            ) { i, value ->
                set { (style, _) -> style to i * 5 }
                value.text = getString(R.string.percent, i * 5)
            },
        )
        controls.addView(
            segmentedRow(getString(R.string.corner_style), styleNames, CORNER_STYLES.indexOf(shown.first)) { i ->
                set { (_, n) -> CORNER_STYLES[i] to n }
                rebuild()
            },
        )
    }
    preview.contentDescription = getString(R.string.sheet_custom_shape)
    preview.setOnClickListener {
        corner =
            if (tapY < preview.height / 2) (if (tapX < preview.width / 2) 0 else 1)
            else if (tapX < preview.width / 2) 3 else 2
        rebuild()
    }
    rebuild()
    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                sheetPreviewStage(
                    FrameLayout(context).apply {
                        addView(preview, FrameLayout.LayoutParams(-1, (166 * dp).roundToInt()))
                    },
                ),
            )
            addView(controls)
        }
    compositeSheet(R.string.sheet_custom_shape, root) { onDone(customShape(corners)) }
}

// ---- 3. Night mode (nightMode + nightStart + nightEnd) ----

internal fun SettingsActivity.nightModeGlyph(mode: String, tint: Int): Drawable =
    canvasDrawable(20f, 20f) { canvas, w, h ->
        val p =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tint
                style = Paint.Style.STROKE
                strokeWidth = 1.7f * dp
                strokeCap = Paint.Cap.ROUND
            }
        val cx = w / 2f
        val cy = h / 2f
        when (mode) {
            "off" -> {
                canvas.drawCircle(cx, cy, 3.5f * dp, p)
                for (a in 0 until 8) {
                    val rad = a * Math.PI / 4.0
                    val x1 = cx + (5.8f * dp * kotlin.math.cos(rad)).toFloat()
                    val y1 = cy + (5.8f * dp * kotlin.math.sin(rad)).toFloat()
                    val x2 = cx + (7.6f * dp * kotlin.math.cos(rad)).toFloat()
                    val y2 = cy + (7.6f * dp * kotlin.math.sin(rad)).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, p)
                }
            }
            "on" -> {
                p.style = Paint.Style.FILL
                val moon =
                    Path().apply {
                        addCircle(cx, cy, 6.2f * dp, Path.Direction.CW)
                    }
                val cut =
                    Path().apply {
                        addCircle(cx + 3.2f * dp, cy - 2f * dp, 5.2f * dp, Path.Direction.CW)
                    }
                moon.op(cut, Path.Op.DIFFERENCE)
                canvas.drawPath(moon, p)
            }
            "system" -> {
                canvas.drawCircle(cx, cy, 6.5f * dp, p)
                p.style = Paint.Style.FILL
                canvas.drawArc(
                    RectF(cx - 6.5f * dp, cy - 6.5f * dp, cx + 6.5f * dp, cy + 6.5f * dp),
                    -90f,
                    180f,
                    true,
                    p,
                )
            }
            "schedule" -> {
                canvas.drawCircle(cx, cy, 6.5f * dp, p)
                canvas.drawLine(cx, cy - 3.8f * dp, cx, cy, p)
                canvas.drawLine(cx, cy, cx + 3f * dp, cy + 1.8f * dp, p)
            }
            else -> {
                // Sun (horizon + rising/setting half sun)
                val hy = cy + 3.2f * dp
                canvas.drawLine(cx - 7.2f * dp, hy, cx + 7.2f * dp, hy, p)
                canvas.drawArc(
                    RectF(cx - 4.6f * dp, hy - 4.6f * dp, cx + 4.6f * dp, hy + 4.6f * dp),
                    180f,
                    180f,
                    false,
                    p,
                )
                canvas.drawLine(cx, hy - 7.8f * dp, cx, hy - 6f * dp, p)
            }
        }
    }

// ---- Motion: Wiggle (Off / Held icon / All icons) ----

private val WIGGLE_INFO =
    mapOf("off" to R.string.wiggle_off_info, "held" to R.string.wiggle_held_info, "on" to R.string.wiggle_all_info)

private fun SettingsActivity.wiggleGlyph(value: String, tint: Int): Drawable =
    canvasDrawable(42f, 26f) { canvas, w, h ->
        val p =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tint
                style = Paint.Style.STROKE
                strokeWidth = 1.5f * dp
            }
        val r = 3f * dp
        when (value) {
            "held" -> { // the picture off-centre, clipped by its disc
                val cx = w / 2f
                val cy = h / 2f
                val rad = h * 0.38f
                canvas.save()
                canvas.clipPath(Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) })
                p.style = Paint.Style.FILL
                p.alpha = 0x80
                canvas.drawRoundRect(cx - rad * 0.2f, cy - rad * 0.35f, cx + rad * 0.9f, cy + rad * 0.75f, r, r, p)
                canvas.restore()
                p.style = Paint.Style.STROKE
                p.alpha = 0xFF
                canvas.drawCircle(cx, cy, rad, p)
            }
            "on" -> // three icons, rocking
            for (i in 0..2) {
                    val cx = w * (0.2f + 0.3f * i)
                    val s = h * 0.2f
                    canvas.save()
                    canvas.rotate(if (i % 2 == 0) -14f else 14f, cx, h / 2f)
                    canvas.drawRoundRect(cx - s, h / 2f - s, cx + s, h / 2f + s, r, r, p)
                    canvas.restore()
                }
            else -> canvas.drawRoundRect(w / 2f - h * 0.32f, h * 0.18f, w / 2f + h * 0.32f, h * 0.82f, r, r, p)
        }
    }

internal fun SettingsActivity.lookWiggleRow(): View {
    val c = choiceOf("wiggle")!!
    val cur = looks.str("wiggle")
    return thumbRow(getString(c.title), lookChoiceLabel(c, cur), wiggleGlyph(cur, m3.onSurface)) {
        var dlg: AlertDialog? = null
        val chosen = c.values.indexOf(cur).coerceAtLeast(0)
        val items =
            c.values.mapIndexed { i, v ->
                VisualRadioItem(
                    title = choiceName(c, i),
                    summary = WIGGLE_INFO[v]?.let(::getString),
                    drawable = wiggleGlyph(v, if (i == chosen) m3.signal else m3.onSurface),
                )
            }
        val list =
            visualRadioList(items, chosen) { i ->
                applyChoice(c, c.values[i])
                dlg?.dismiss()
                changed(c.reload)
            }
        dlg = compositeSheet(c.title, list, staged = false)
    }
}
