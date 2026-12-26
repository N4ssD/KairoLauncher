@file:Suppress("DEPRECATION") // setDecorFitsSystemWindows and navigationBarColor, as before API 35

package com.n4ssd.kairolauncher.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.KairoActivity

/**
 * Dialogs: the surface with 28 dp corners and glass buttons (see [glassButton]). The scrim is the activity's (see
 * KairoActivity.dialog). A [sheet] (pickers, forms) slides up from the bottom edge, in thumb reach; confirmations and
 * warnings stay centred (#46).
 */
/** The tag of a sheet's list that keeps the sheet only as high as it needs: see [growIntoBand]. */
const val HUGS_CONTENT = "hugsContent"

fun KairoActivity.styleDialog(d: AlertDialog, sheet: Boolean = false) {
    pressDialog(d)
    d.window?.apply {
        if (sheet) {
            // As Launcher3's sheets: 28 dp top corners, a 32×4 dp handle, the surface running on under the navigation
            // bar.
            val r = 28 * dp
            val handle =
                GradientDrawable().apply {
                    setColor(m3.onSurface and 0x00FFFFFF or 0x66000000)
                    cornerRadius = 2 * dp
                }
            setBackgroundDrawable(
                android.graphics.drawable
                    .LayerDrawable(
                        arrayOf(
                            windowFace(floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)),
                            handle,
                        ),
                    )
                    .apply {
                        setLayerGravity(1, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                        setLayerSize(1, (32 * dp).toInt(), (4 * dp).toInt())
                        setLayerInsetTop(1, (16 * dp).toInt())
                    },
            )
            setGravity(Gravity.BOTTOM)
            frostFace(decorView, r)
            // M3's 640 dp cap: a tablet's sheet doesn't stretch edge to edge.
            setLayout(
                minOf(resources.displayMetrics.widthPixels, (640 * dp).toInt()),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT,
            )
            setWindowAnimations(android.R.style.Animation_InputMethod)
            val pad = (8 * dp).toInt()
            decorView.setPadding(0, (20 * dp).toInt(), 0, pad)
            // ponytail: before Android 11 the sheet stops above the navigation bar; setFitInsetsTypes needs API 30.
            if (Build.VERSION.SDK_INT >= 30) {
                attributes = attributes.apply { fitInsetsTypes = 0 }
                setDecorFitsSystemWindows(false)
                // Without this flag the system paints its own opaque black bar over the sheet's bottom, cutting off
                // its buttons (Android 17, #148); with it the bar stays transparent over the sheet.
                addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                navigationBarColor = Color.TRANSPARENT
                isNavigationBarContrastEnforced = false
                if (onColor(m3.surfaceHigh) != Color.WHITE)
                    insetsController?.setSystemBarsAppearance(
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                    )
                // The keyboard still lifts the sheet: it's padded by whichever is taller, the navigation bar or the
                // keyboard.
                // The keyboard's pad lays the sheet out once more in its old, shorter frame before the window grows. A
                // short
                // sheet's content is squeezed to 0 there, which drops its focus (View.sizeChange): the field being
                // typed in
                // lost it, and Backspace with it (an app's Edit in a folder). It gets it back once it has a size again.
                var refocus: View? = null
                var statusTop = 0
                decorView.viewTreeObserver.addOnGlobalLayoutListener {
                    refocus
                        ?.takeIf { it.height > 0 }
                        ?.let { f ->
                            refocus = null
                            if (f.isAttachedToWindow && !f.isFocused) f.requestFocus()
                        }
                }
                decorView.setOnApplyWindowInsetsListener { v, insets ->
                    refocus = v.findFocus() ?: refocus
                    val side =
                        insets.getInsets(
                            android.view.WindowInsets.Type.systemBars() or
                                android.view.WindowInsets.Type.displayCutout(),
                        )
                    val bottom =
                        insets
                            .getInsets(
                                android.view.WindowInsets.Type.navigationBars() or
                                    android.view.WindowInsets.Type.displayCutout() or
                                    android.view.WindowInsets.Type.ime(),
                            )
                            .bottom
                    statusTop = side.top
                    // The navigation bar is already room below the buttons: the extra margin only added to it.
                    v.setPadding(side.left, v.paddingTop, side.right, if (bottom > 0) bottom else pad)
                    insets
                }
                // The platform can leave a band above a tall sheet (its own limit on a window's height), with the
                // sheet's scrolling part cramped below it. Once laid out, a sheet that cannot show all of its content
                // and sits lower than it must takes the band: its window is let out of that limit, and grown by it.
                decorView.addOnLayoutChangeListener(
                    object : View.OnLayoutChangeListener {
                        override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, orr: Int, ob: Int) {
                            if (b - t <= 0) return
                            v.removeOnLayoutChangeListener(this)
                            v.post { growIntoBand(this@apply, v, statusTop) }
                        }
                    },
                )
            }
            // Drag the sheet down by its top (handle, title) to close it, as Launcher3's; lists and fields keep their
            // touches. Taps outside the sheet fall through so Dialog.onTouchEvent cancels it.
            var y0 = 0f
            var dragging = false
            var velocity: android.view.VelocityTracker? = null
            decorView.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (e.x < 0 || e.x > v.width || e.y < 0 || e.y > v.height) return@setOnTouchListener false
                        v.animate().cancel()
                        dragging = true
                        y0 = e.rawY - v.translationY
                        velocity?.recycle()
                        velocity =
                            android.view.VelocityTracker.obtain().also { vt ->
                                val raw = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
                                vt.addMovement(raw)
                                raw.recycle()
                            }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragging) return@setOnTouchListener false
                        val raw = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
                        velocity?.addMovement(raw)
                        raw.recycle()
                        v.translationY = (e.rawY - y0).coerceAtLeast(0f)
                        true
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        if (!dragging) return@setOnTouchListener false
                        dragging = false
                        val vy =
                            velocity?.run {
                                computeCurrentVelocity(1000)
                                yVelocity.also {
                                    recycle()
                                    velocity = null
                                }
                            } ?: 0f
                        val dismiss =
                            e.actionMasked == MotionEvent.ACTION_UP &&
                                (v.translationY > v.height / 4f || (v.translationY > 16 * dp && vy > 800 * dp))
                        if (dismiss)
                            v.animate()
                                .translationY(v.height.toFloat())
                                .setDuration(150)
                                .withEndAction { d.cancel() }
                                .start()
                        else v.animate().translationY(0f).setDuration(200).start()
                        true
                    }
                    else -> dragging
                }
            }
        } else {
            val r = 28 * dp
            val inset = (24 * dp).toInt()
            setBackgroundDrawable(InsetDrawable(windowFace(FloatArray(8) { r }), inset, inset, inset, inset))
            // The blur covers a view's whole bounds: asked of the panel inside the inset, not of the window.
            (decorView as? android.view.ViewGroup)?.getChildAt(0)?.let { frostFace(it, r) }
        }
    }
    if (sheet) tightenButtonBar(d)
    // A sheet's list settles at its edges as the settings pages do.
    if (sheet && looks.on("barFade"))
        d.window?.decorView?.let { decor ->
            val strength = looks.int("barFadeAlpha") / 100f
            val settle = { (d.listView ?: tallestScroll(decor))?.let { riseRows(it, strength) } ?: Unit }
            decor.viewTreeObserver.addOnScrollChangedListener(settle)
            decor.viewTreeObserver.addOnGlobalLayoutListener(settle)
        }
    // Glass buttons: neutral until pressed, then green to confirm, red to give up, violet for the rest.
    for ((which, hue) in
        listOf(AlertDialog.BUTTON_POSITIVE to JADE, AlertDialog.BUTTON_NEGATIVE to RED, AlertDialog.BUTTON_NEUTRAL to VIOLET))
        d.getButton(which)?.apply {
            dressButton(this, hue)
            isAllCaps = false
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            minWidth = (88 * dp).toInt()
            minimumWidth = (88 * dp).toInt()
            setPadding((20 * dp).toInt(), 0, (20 * dp).toInt(), 0)
            (layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
                it.marginStart = (8 * dp).toInt()
                layoutParams = it
            }
        }
    // A list's checked radio or box in the switch-on colour: the dialog theme's colorAccent is fixed (themes.xml), so
    // a custom accent or "Your colour" didn't reach it. Unreadable on this surface, it falls back to ink, as the
    // buttons.
    val checked = if (contrast(VIOLET.shine, m3.surfaceHigh) >= 3) VIOLET.shine else VIOLET.accent
    val tint =
        android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(checked, m3.onSurfaceVariant),
        )
    d.listView?.setOnHierarchyChangeListener(
        object : android.view.ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) {
                (child as? android.widget.CheckedTextView)?.checkMarkTintList = tint
            }

            override fun onChildViewRemoved(parent: View, child: View) {}
        },
    )
}


/** The sheet's Cancel/OK row: the platform's 52 dp bar with 48 dp buttons is more than a sheet that scrolls can spare. */
private fun KairoActivity.tightenButtonBar(d: AlertDialog) {
    val buttons = listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL).mapNotNull(d::getButton)
    for (b in buttons) {
        b.minHeight = (40 * dp).toInt()
        b.minimumHeight = (40 * dp).toInt()
    }
    var p = buttons.firstOrNull()?.parent
    repeat(2) {
        val pv = p as? View ?: return
        if (pv === d.window?.decorView) return
        pv.minimumHeight = 0
        p = pv.parent
    }
}

/** The tallest scrolling part showing in [v]: a sheet's choices, not the dialog's empty message area. */
private fun tallestScroll(v: View): android.widget.ScrollView? {
    var best: android.widget.ScrollView? = null
    fun walk(x: View) {
        if (x.visibility != View.VISIBLE) return
        if (x is android.widget.ScrollView && x.height > (best?.height ?: 0)) best = x
        if (x is android.view.ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
    }
    walk(v)
    return best
}

/** See the layout listener in [styleDialog]: a tall sheet grows by the band above it. */
private fun KairoActivity.growIntoBand(window: android.view.Window, decor: View, statusTop: Int) {
    val scroll = tallestScroll(decor) ?: return
    val content = scroll.getChildAt(0) ?: return
    // A tall sheet (its content fills most of the window) takes the band above it even when nothing is cut off: the
    // gap above it is room its choices would scroll in. A short sheet stays as high as its content.
    val need = decor.height - scroll.height + content.height + scroll.paddingTop + scroll.paddingBottom
    val at = IntArray(2)
    decor.getLocationOnScreen(at)
    val band = at[1] - statusTop - (8 * dp).toInt()
    if (band < 24 * dp) return
    if (need < (decor.height + band / 2) * 0.7f) return
    // A sheet that stands as high as its content has no use for more room: grown, it kept an empty strip at its foot.
    if (scroll.tag == HUGS_CONTENT && need <= decor.height) return
    window.addFlags(
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
    )
    // Only half of it: a sheet that reached right up under the status bar looked too tall.
    window.setLayout(window.attributes.width, decor.height + band / 2)
}
