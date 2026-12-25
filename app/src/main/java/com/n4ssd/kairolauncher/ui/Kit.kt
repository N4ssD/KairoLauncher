@file:Suppress("DEPRECATION") // AccessibilityNodeInfo.isChecked, the only one before API 36

package com.n4ssd.kairolauncher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.KairoActivity
import com.n4ssd.kairolauncher.icons.Symbol
import com.n4ssd.kairolauncher.icons.LiveArt
import com.n4ssd.kairolauncher.icons.LiveSign
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.icons.settingSign

fun KairoActivity.rounded(color: Int, radius: Float, stroke: Int = 0, strokeWidth: Float = dp) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        if (stroke != 0) setStroke(strokeWidth.roundToInt(), stroke)
    }

/** M3 state layer: a ripple in the content colour, over [bg] and clipped to [radius]. */
fun KairoActivity.pressable(bg: Drawable?, radius: Float = 0f, content: Int = m3.onSurface) =
    RippleDrawable(ColorStateList.valueOf(content and 0xFFFFFF or 0x1F000000), bg, rounded(Color.WHITE, radius))

fun KairoActivity.text(s: CharSequence, sp: Float, color: Int = m3.onSurface, medium: Boolean = false) =
    TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(color)
        if (medium) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }

fun KairoActivity.symbol(name: String, color: Int = m3.onSurfaceVariant, size: Float = 24f) =
    Symbol(name, color, (size * dp).roundToInt())

/** 48 dp round icon button; [label] is what TalkBack says. */
fun KairoActivity.iconButton(name: String, label: String, color: Int = m3.onSurfaceVariant, onClick: (View) -> Unit) =
    ImageView(this).apply {
        setImageDrawable(symbol(name, color))
        contentDescription = label
        scaleType = ImageView.ScaleType.CENTER
        background = pressable(null, 24 * dp)
        layoutParams = LinearLayout.LayoutParams((48 * dp).toInt(), (48 * dp).toInt())
        setOnClickListener(onClick)
    }

/** A glass button that lights violet as it's pressed. */
fun KairoActivity.tonalButton(label: String, m3: Palette = this.m3, onClick: () -> Unit) =
    text(label, 14f, m3.onSurface, medium = true).apply {
        gravity = Gravity.CENTER
        minHeight = (44 * dp).toInt()
        setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
        dressButton(this, VIOLET, m3.onSurface)
        isClickable = true
        setOnClickListener { onClick() }
    }

/**
 * M3 list item: leading icon, headline, optional supporting text and trailing view. [dense] is the 48 dp menu item.
 * [tonalIcon] puts the icon in a primary-container circle, as on a settings home page.
 */
/** The tag of a row's column of title and summary, or of its title alone: [wear] puts the row's sign before it. */
const val TITLE_TAG = "titles"

/** Gives the setting's row [row] the sign of [key], unless it has an icon of its own. */
fun KairoActivity.wear(row: View, key: String) {
    val titles = row.findViewWithTag<View>(TITLE_TAG) ?: return
    val size = (24 * dp).toInt()
    val still = symbol(settingSign(key), m3.onSurface)
    val sign = if (LiveArt.has(still.name)) LiveSign(still.name, still.color, size, dp, themeSign(onPage = true), key = key) else still
    if (titles is TextView) {
        sign.setBounds(0, 0, size, size)
        titles.gravity = Gravity.CENTER_VERTICAL
        titles.compoundDrawablePadding = (12 * dp).toInt()
        titles.setCompoundDrawablesRelative(sign, null, null, null)
        return
    }
    val line = titles.parent as? LinearLayout ?: return
    if (line.indexOfChild(titles) != 0) return
    line.addView(
        ImageView(this).apply {
            setImageDrawable(sign)
            isDuplicateParentStateEnabled = line.isClickable
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        },
        0,
        LinearLayout.LayoutParams(size, size).apply { marginEnd = (14 * dp).toInt() },
    )
}

fun KairoActivity.listItem(
    icon: Drawable?,
    title: CharSequence,
    summary: CharSequence? = null,
    trailing: View? = null,
    dense: Boolean = false,
    tonalIcon: Boolean = false,
    tint: Int = m3.primary,
    appIcon: Boolean = false,
    summaryLines: Int = 10,
    /** The icon tile's own colour, in place of a wash of [tint]. */
    tile: Int? = null,
    onClick: ((View) -> Unit)?,
) =
    LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ((if (dense) 48 else if (summary == null) 56 else 72) * dp).toInt()
        val h = ((if (dense) 12 else 16) * dp).toInt()
        setPaddingRelative(h, (8 * dp).toInt(), if (dense) h else (24 * dp).toInt(), (8 * dp).toInt())
        if (onClick != null) {
            // The touched row shows a bar of the accent colour at its left and lights up (MarkerDrawable).
            foreground = MarkerDrawable(m3.primary, dp)
            isClickable = true
            setOnClickListener { v ->
                val sign = (getChildAt(0) as? ImageView)?.drawable as? LiveSign
                if (sign == null) onClick(v) else afterSign(sign, v, atOnce = trailing is Toggle, onClick)
            }
        }
        // A row's sign comes alive, but for menu items (their menu has its own movement) and app icons.
        val alive = (icon as? Symbol)?.takeIf { !dense && !appIcon && LiveArt.has(it.name) }
        // A lit bubble's glow spreads past it.
        if (alive != null && tonalIcon) {
            clipChildren = false
            clipToPadding = false
        }
        if (icon != null)
            addView(
                ImageView(context).apply {
                    setImageDrawable(icon)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    if (alive != null) {
                        setImageDrawable(liveSign(alive, tonalIcon, tint, tile, title.toString()))
                        scaleType = ImageView.ScaleType.CENTER
                        isDuplicateParentStateEnabled = onClick != null
                    } else if (tonalIcon) {
                        scaleType = ImageView.ScaleType.CENTER
                        background =
                            GradientDrawable().apply {
                                cornerRadius = 12 * dp
                                setColor(tile ?: ((tint and 0xFFFFFF) or 0x40000000))
                            }
                    }
                },
                LinearLayout.LayoutParams(
                        ((if (tonalIcon || appIcon) 40 else 24) * dp).toInt(),
                        ((if (tonalIcon || appIcon) 40 else 24) * dp).toInt(),
                    )
                    .apply {
                        marginEnd = ((if (dense) 12 else 16) * dp).toInt()
                    },
            )
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = TITLE_TAG
                // Short titles, explanations go in the summary; two lines so longer ones (and translations) aren't cut.
                addView(
                    text(title, if (dense) 14f else 16f).apply {
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    },
                )
                if (!summary.isNullOrEmpty())
                    addView(
                        text(summary, 14f, m3.onSurfaceVariant).apply {
                            maxLines = summaryLines
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        },
                    )
            },
            LinearLayout.LayoutParams(0, -2, 1f),
        )
        trailing?.let {
            addView(
                it,
                ((it.layoutParams as? LinearLayout.LayoutParams) ?: LinearLayout.LayoutParams(-2, -2)).apply {
                    marginStart = (16 * dp).toInt()
                },
            )
        }
    }

/** The theme's colour for a sign alight; [onPage], without a bubble, night needs the lighter tone to show. */
private fun KairoActivity.themeSign(onPage: Boolean) = m3.ov["accent"] ?: m3.ramps[0](if (onPage && m3.dark) 80 else 40)

/** A sign alight takes [full]: its section's colour, red to delete, else the theme's own (never the legends' black). */
private fun KairoActivity.liveSign(sign: Symbol, bubble: Boolean, tint: Int, tile: Int?, key: String): LiveSign {
    val neutral = tint == m3.primary || tint == m3.onSurfaceVariant
    val full =
        when {
            sign.name == "delete" -> 0xFF962830.toInt()
            neutral -> themeSign(onPage = false)
            else -> tint
        }
    val look = if (bubble) LiveSign.Tile(tile ?: ((tint and 0xFFFFFF) or 0x40000000), full, sign.intrinsicWidth) else null
    val bare = if (neutral && sign.name != "delete") themeSign(onPage = true) else full
    return LiveSign(sign.name, sign.color, ((if (bubble) 40 else 24) * dp).toInt(), dp, bare, look, key)
}

/** How long a row lets its sign be seen before it acts. */
private const val SIGN_SEEN = 300L

private val main = Handler(Looper.getMainLooper())
private var waiting: Runnable? = null

/**
 * Plays [sign] and then does what the row [v] does, one row at a time; [atOnce] when nothing will cover it. A row gone,
 * hidden or covered meanwhile does nothing.
 */
private fun afterSign(sign: LiveSign, v: View, atOnce: Boolean, act: (View) -> Unit) {
    sign.play()
    if (atOnce || !ValueAnimator.areAnimatorsEnabled()) return act(v)
    waiting?.let(main::removeCallbacks)
    waiting =
        Runnable {
                waiting = null
                if (v.isAttachedToWindow && v.isShown && v.hasWindowFocus()) act(v)
            }
            .also { main.postDelayed(it, SIGN_SEEN) }
}

/** A search field: a 56 dp pill of frosted glass with a leading search glyph. */
fun KairoActivity.searchField(hintText: String) =
    android.widget.EditText(this).apply {
        hint = hintText
        setSingleLine()
        textSize = 16f
        setTextColor(m3.onSurface)
        setHintTextColor(m3.onSurfaceVariant)
        minHeight = (56 * dp).toInt()
        setPaddingRelative((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        compoundDrawablePadding = (12 * dp).toInt()
        setCompoundDrawablesRelative(
            symbol("search", m3.onSurfaceVariant).apply { setBounds(0, 0, intrinsicWidth, intrinsicHeight) },
            null,
            null,
            null,
        )
        background = frost(28 * dp)
    }

/** A text field: 56 dp of frosted glass, its rim turning violet while it is typed in. */
fun KairoActivity.field(value: String, hintText: String) =
    android.widget.EditText(this).apply {
        setText(value)
        hint = hintText
        setSingleLine()
        // Names and labels, so the keyboard starts capitalised; callers that want another kind (a URL) set their own
        // after.
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        textSize = 16f
        setTextColor(m3.onSurface)
        setHintTextColor(m3.onSurfaceVariant)
        minHeight = (56 * dp).toInt()
        setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        fun outline(f: Boolean) {
            background = frost(18 * dp).apply { if (f) setStroke((1.5f * dp).toInt(), VIOLET.shine) }
        }
        outline(false)
        setOnFocusChangeListener { _, f -> outline(f) }
    }

/**
 * An M3 dialog list: a row per entry with its leading icon ([appIcon]: 40 dp app icons) and optional supporting text
 * ([summaries]). Picking one closes it. [search] adds a field under the title that narrows the rows by title or summary
 * (or hidden [keys], e.g. full class names), ignoring case; [onPick] still gets the index into [rows].
 */
fun KairoActivity.pickList(
    title: CharSequence,
    rows: List<Pair<Drawable?, CharSequence>>,
    appIcon: Boolean = false,
    summaries: List<CharSequence>? = null,
    search: Boolean = false,
    keys: List<String>? = null,
    headerIcon: Drawable? = null,
    count: ((shown: Int) -> String)? = null,
    onPick: (Int) -> Unit,
) {
    var shown = rows.indices.toList()
    val adapter =
        object : android.widget.BaseAdapter() {
            override fun getCount() = shown.size

            override fun getItem(p: Int) = rows[shown[p]]

            override fun getItemId(p: Int) = shown[p].toLong()

            override fun getView(p: Int, convert: View?, parent: android.view.ViewGroup) =
                shown[p].let { i ->
                    listItem(
                            rows[i].first,
                            rows[i].second,
                            summaries?.get(i),
                            appIcon = appIcon,
                            dense = !appIcon,
                            onClick = null,
                        )
                        .apply { setPadding((24 * dp).toInt(), paddingTop, (24 * dp).toInt(), paddingBottom) }
                }
        }
    val b = sheet().setAdapter(adapter) { _, p -> onPick(shown[p]) }.setNegativeButton(R.string.cancel, null)
    if (!search) {
        b.setTitle(title).show()
        return
    }
    val header =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * dp).toInt(), (24 * dp).toInt(), (24 * dp).toInt(), (8 * dp).toInt())
            val counter = count?.let { text(it(rows.size), 14f, m3.onSurfaceVariant) }
            // The title, with what it's a list of (an app's icon) leading and how many rows (and matches) under it.
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    headerIcon?.let {
                        addView(
                            ImageView(context).apply { setImageDrawable(it) },
                            LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply {
                                marginEnd = (16 * dp).toInt()
                            },
                        )
                    }
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(text(title, 24f))
                            counter?.let { addView(it) }
                        },
                    )
                },
            )
            // As the drawer's: an M3 search bar, a pill with the search glyph leading.
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = frost(28 * dp)
                    setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
                    addView(
                        ImageView(context).apply { setImageDrawable(symbol("search")) },
                        LinearLayout.LayoutParams((24 * dp).toInt(), (24 * dp).toInt()),
                    )
                    addView(
                        android.widget.EditText(context).apply {
                            hint = getString(R.string.search_list)
                            setSingleLine()
                            textSize = 16f
                            setTextColor(m3.onSurface)
                            setHintTextColor(m3.onSurfaceVariant)
                            background = null
                            setPaddingRelative((12 * dp).toInt(), 0, 0, 0)
                            addTextChangedListener(
                                object : android.text.TextWatcher {
                                    override fun afterTextChanged(s: android.text.Editable?) {
                                        val q = s.toString().trim()
                                        shown =
                                            rows.indices.filter {
                                                rows[it].second.contains(q, true) ||
                                                    summaries?.get(it)?.contains(q, true) == true ||
                                                    keys?.get(it)?.contains(q, true) == true
                                            }
                                        adapter.notifyDataSetChanged()
                                        counter?.text = count?.invoke(shown.size)
                                    }

                                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

                                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                                },
                            )
                        },
                        LinearLayout.LayoutParams(0, -1, 1f),
                    )
                },
                LinearLayout.LayoutParams(-1, (56 * dp).toInt()).apply { topMargin = (16 * dp).toInt() },
            )
        }
    // A list dialog blocks the keyboard (it has no custom view that takes text); the field in the title needs it.
    b.setCustomTitle(header)
        .show()
        .window
        ?.clearFlags(
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
        )
}

fun KairoActivity.divider(color: Int = m3.outlineVariant) =
    View(this).apply {
        setBackgroundColor(color)
        layoutParams =
            LinearLayout.LayoutParams(-1, maxOf(1, dp.toInt())).apply {
                setMargins(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            }
    }

/** A printed legend, Appliance style: small tracked capitals in the secondary ink. */
fun KairoActivity.legend(s: String, sp: Float = 11f, color: Int = m3.onSurfaceVariant) =
    text(s.uppercase(java.util.Locale.getDefault()), sp, color, medium = true).apply {
        letterSpacing = 0.1f
    }

/**
 * A machined housing face in [color]: a 1 dp rim that catches light along the top and falls into shade along the
 * bottom, the way a moulded edge does.
 */
fun KairoActivity.housingFace(color: Int, radius: Float, dark: Boolean = m3.dark): Drawable =
    android.graphics.drawable
        .LayerDrawable(
            arrayOf(
                GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            blend(color, Color.WHITE, if (dark) 0.14f else 0.6f),
                            color,
                            blend(color, Color.BLACK, if (dark) 0.35f else 0.12f),
                        ),
                    )
                    .apply { cornerRadius = radius },
                rounded(color, maxOf(0f, radius - dp)),
            ),
        )
        .apply {
            val i = dp.roundToInt()
            setLayerInset(1, i, i, i, i)
        }

/** Raised housing (dock, menus, folder windows): a machined face and a soft shadow under it. */
fun KairoActivity.housing(v: View, radius: Float, color: Int = m3.raised) {
    v.background = housingFace(color, radius)
    v.elevation = 8 * dp
    v.outlineProvider =
        object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, o: android.graphics.Outline) =
                o.setRoundRect(0, 0, view.width, view.height, minOf(radius, view.height / 2f))
        }
}

/**
 * A recessed well: darker than the housing, in shade under its top edge and catching light on its lower lip, as if
 * pressed into the face around it.
 */
fun KairoActivity.well(radius: Float, color: Int = m3.well, dark: Boolean = m3.dark): Drawable =
    android.graphics.drawable
        .LayerDrawable(
            arrayOf(
                GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            blend(color, Color.BLACK, if (dark) 0.45f else 0.18f),
                            color,
                            blend(color, Color.WHITE, if (dark) 0.08f else 0.5f),
                        ),
                    )
                    .apply { cornerRadius = radius },
                rounded(color, maxOf(0f, radius - dp)),
                GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(if (dark) 0x59000000 else 0x24000000, 0, 0),
                    )
                    .apply { cornerRadius = radius },
            ),
        )
        .apply {
            val i = dp.roundToInt()
            setLayerInset(1, i, i, i, i)
            setLayerInset(2, i, i, i, i)
        }

/**
 * Gestures & inputs › Haptic feedback, read as it's used: off quiets Kairo's ticks and its holds' buzz. Android's
 * Touch feedback setting still wins. A view's own switch is skipped: [onHold] turns it off to buzz on its own terms.
 */
private fun View.buzz(constant: Int) =
    context.getSharedPreferences("looks", android.content.Context.MODE_PRIVATE).getString("haptics", null) != "off" &&
        performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)

/** A light haptic tick (page settled, drawer committed, item dropped). */
fun View.tick() = buzz(HapticFeedbackConstants.CLOCK_TICK)

/** A firmer confirmation (folder made, drop accepted). */
fun View.confirm() =
    buzz(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)

/** A long press's buzz, for a hold that Android doesn't buzz for itself. */
fun View.holdBuzz() = buzz(HapticFeedbackConstants.LONG_PRESS)

/** Runs [l] on a long press, with a buzz that follows Haptic feedback (Android's own ignores it). */
fun View.onHold(l: (View) -> Unit) {
    isHapticFeedbackEnabled = false
    setOnLongClickListener { v ->
        v.holdBuzz()
        l(v)
        true
    }
}

/**
 * Has TalkBack read this row, the tap target around [toggle], as a switch that is on or off (the Toggle is only drawn).
 */
fun View.readAsSwitch(toggle: Toggle) {
    accessibilityDelegate =
        object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: android.view.accessibility.AccessibilityNodeInfo,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = toggle.checked
            }

            // The click event carries the new state, so TalkBack says "on" or "off" after a tap.
            override fun onInitializeAccessibilityEvent(
                host: View,
                event: android.view.accessibility.AccessibilityEvent,
            ) {
                super.onInitializeAccessibilityEvent(host, event)
                event.className = android.widget.Switch::class.java.name
                event.isChecked = toggle.checked
            }
        }
}

/**
 * Kairo's switch: a 52×28 dp green or grey track and a round thumb. The row around it handles taps. The thumb moves as
 * "Controls motion" says (see [ControlMotion]).
 */
@SuppressLint("ViewConstructor")
class Toggle(private val a: KairoActivity, on: Boolean) : View(a) {
    private var pos = if (on) 1f else 0f
    private var from = pos
    private var to = pos
    private var t = 1f
    private var mode = ControlMotion.OFF
    private var anim: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val thumb = RectF()
    var checked = on
        set(v) {
            field = v
            anim?.cancel()
            from = pos
            to = if (v) 1f else 0f
            mode = ControlMotion.mode(a.looks)
            anim =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = ControlMotion.millis(mode)
                    addUpdateListener {
                        t = it.animatedValue as Float
                        pos = from + (to - from) * ControlMotion.progress(mode, t)
                        invalidate()
                    }
                    start()
                }
        }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((52 * a.dp).toInt(), (32 * a.dp).toInt())

    override fun onDraw(canvas: Canvas) {
        val d = a.dp
        val track = track.apply { set(0f, (height - 28 * d) / 2, width.toFloat(), (height + 28 * d) / 2) }
        paint.style = Paint.Style.FILL
        val f = pos.coerceIn(0f, 1f)
        paint.color = blend(SWITCH_OFF, SWITCH_ON, f)
        canvas.drawRoundRect(track, track.height() / 2, track.height() / 2, paint)
        paint.color = blend(SWITCH_OFF_THUMB, SWITCH_ON_THUMB, f)
        val radius = 11.5f * d
        // The thumb's two ends, as how far along the track their centres are (0 off, 1 on).
        val (low, high) =
            if (t < 1f) ControlMotion.ends(mode, t, to > from).let { (l, h) -> (from + (to - from) * l) to (from + (to - from) * h) }
            else pos to pos
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        fun x(f: Float) = if (rtl) width - (14 * d + 24 * d * f) else 14 * d + 24 * d * f
        thumb.set(
            minOf(x(low), x(high)) - radius,
            height / 2f - radius,
            maxOf(x(low), x(high)) + radius,
            height / 2f + radius,
        )
        canvas.drawRoundRect(thumb, radius, radius, paint)
    }
}

/** A bar of frosted glass with Undo, just above the navigation bar, for [millis]; [onTimeout] runs if it wasn't undone. */
@SuppressLint("SetTextI18n")
fun KairoActivity.snackbar(message: String, millis: Long = 2500, onTimeout: () -> Unit = {}, onUndo: () -> Unit) {
    val bar =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * dp).toInt()
            val p = (16 * dp).toInt()
            setPadding(p, 0, p / 2, 0)
            background = windowFace(FloatArray(8) { 20 * dp })
            frostFace(this, 20 * dp)
            elevation = 6 * dp
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            addView(text(message, 14f), LinearLayout.LayoutParams(0, -2, 1f))
            addView(
                text(getString(R.string.undo), 14f, medium = true).apply {
                    gravity = Gravity.CENTER
                    setPadding(p * 3 / 4, 0, p * 3 / 4, 0)
                    dressButton(this, RED)
                },
                LinearLayout.LayoutParams(-2, (40 * dp).toInt()),
            )
        }
    bar.getChildAt(1).setOnClickListener {
        root.removeView(bar)
        onUndo()
    }
    val w =
        if (root.width <= 0) FrameLayout.LayoutParams.MATCH_PARENT
        else maxOf((120 * dp).toInt(), minOf(root.width - (32 * dp).toInt(), (560 * dp).toInt()))
    root.addView(
        bar,
        FrameLayout.LayoutParams(w, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            // Settings doesn't keep [insets]; the window's own say where the navigation bar is.
            @Suppress("DEPRECATION") val nav = maxOf(insets.bottom, root.rootWindowInsets?.systemWindowInsetBottom ?: 0)
            bottomMargin = nav + (16 * dp).toInt()
        },
    )
    bar.translationY = 24 * dp
    bar.alpha = 0f
    bar.animate().translationY(0f).alpha(1f).setDuration(200).start()
    val timeout =
        if (Build.VERSION.SDK_INT >= 29)
            getSystemService(android.view.accessibility.AccessibilityManager::class.java)
                .getRecommendedTimeoutMillis(
                    millis.toInt(),
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or
                        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS,
                )
                .toLong()
        else millis
    bar.postDelayed(
        {
            if (bar.parent != null) {
                root.removeView(bar)
                onTimeout()
            }
        },
        timeout,
    )
}

/** One sp in pixels at the phone's font size: what `scaledDensity` gave, without the deprecated field. */
val android.content.res.Resources.spPx: Float
    get() = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 1f, displayMetrics)
