@file:Suppress("DEPRECATION") // MODE_BACKGROUND_ACTIVITY_START_ALLOWED is the value Android 14 to 15 read

package com.n4ssd.kairolauncher.home

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.icons.IconImage
import com.n4ssd.kairolauncher.icons.IconView
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.folderSwipeOpens
import com.n4ssd.kairolauncher.model.shortcutCode
import kotlin.math.hypot

// Starting what a home or drawer icon stands for: an app, a shortcut, an activity, an action or a folder.

fun MainActivity.open(item: Item, v: View?) {
    when {
        item.folder ->
            if (folderSwipeOpens(item.swipe, looks.on("folderSwipe"))) item.children.firstOrNull()?.let { open(it, v) }
            else openFolder(item)
        item.isAction -> homeMenus.perform(item.action)
        item.isShortcut -> startShortcut(item.pkg, item.shortcutId, repo.userOf(item.user), v)
        item.action == "activity" ->
            try {
                startActivity(
                    Intent().setComponent(ComponentName(item.pkg, item.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    launchOptions(v),
                )
                leftForApp()
            } catch (e: Exception) {
                unavailableToast(item) ?: toast(R.string.cant_open_activity)
            }
        else -> repo.app(item)?.let { launch(it, v) } ?: unavailableToast(item) ?: toast(R.string.app_not_installed)
    }
}

/** For a greyed item (#173): Android still has its app, it just can't open now. Null when it doesn't. */
private fun MainActivity.unavailableToast(item: Item) =
    repo.appInfo(item)?.let { toast(R.string.app_unavailable, it.loadLabel(packageManager)) }

fun MainActivity.launch(a: App, v: View?) {
    var target = a
    val opts = launchOptions(v)
    val rect = bounds(v)
    var err: Throwable? = null
    var ok = runCatching {
        launcherApps.startMainActivity(target.info.componentName, target.info.user, rect, opts)
    }
        .onFailure { err = it }
        .isSuccess
    // If an app switched its dynamic <activity-alias> before onPackageChanged arrived (#200), resolve live and retry.
    if (!ok) {
        val fresh = runCatching {
            repo.activities(a.pkg, a.info.user)
        }
            .getOrNull()
            ?.singleOrNull()
            ?.takeIf { it.cls != a.cls }
        if (fresh != null) {
            ok =
                runCatching { launcherApps.startMainActivity(fresh.info.componentName, fresh.info.user, rect, opts) }
                    .onFailure { err = it }
                    .isSuccess
            if (ok) {
                target = fresh
                refreshSwappedPackage(a.pkg)
            }
        }
    }
    if (!ok) {
        android.util.Log.w("Kairo", "can't launch ${a.key}", err)
        toast(R.string.cant_open, repo.label(a))
        return
    }
    store.countLaunch(target.key)
    if (drawerOrNull?.visible == true && looks.on("closeAfterLaunch")) drawerOrNull?.hide()
    leftForApp()
}

/**
 * An app or shortcut opened from home or the drawer: the dock follows dockAfterLaunch once home is gone (HomeChrome).
 */
private fun MainActivity.leftForApp() {
    chrome.launched()
    homeMotion.opening()
}

/**
 * ActivityOptions opting in to launching an activity from a PendingIntent / IntentSender while Kairo is in the
 * foreground (required on Android 14–16 when targeting SDK 34+).
 */
fun balActivityOptions(): Bundle? =
    if (Build.VERSION.SDK_INT >= 34) {
        val mode =
            if (Build.VERSION.SDK_INT >= 36) ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
            else ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
    } else null

/** Sends this [PendingIntent] with foreground BAL opt-in on Android 14+. */
fun PendingIntent.sendAllowed() {
    val opts = balActivityOptions()
    if (opts != null && Build.VERSION.SDK_INT >= 34) send(opts) else send()
}

fun MainActivity.startShortcut(pkg: String, id: String, user: UserHandle, v: View?) {
    runCatching { launcherApps.startShortcut(pkg, id, bounds(v), launchOptions(v), user) }
        .onSuccess {
            // Counted as apps are, for the drawer's suggested shortcuts.
            store.countLaunch(shortcutCode(pkg, id, repo.serial(user)))
            leftForApp()
        }
        .onFailure {
            android.util.Log.w("Kairo", "can't start shortcut $pkg/$id", it)
            toast(R.string.shortcut_unavailable)
        }
}

/** The new opening animations, by name: [fast, normal, slow] enter resources; the home window stays or steps back. */
private val OPEN_IN =
    mapOf(
        "spring" to intArrayOf(R.anim.launch_spring_fast_in, R.anim.launch_spring_normal_in, R.anim.launch_spring_slow_in),
        "door" to intArrayOf(R.anim.launch_door_fast_in, R.anim.launch_door_normal_in, R.anim.launch_door_slow_in),
        "book" to intArrayOf(R.anim.launch_book_fast_in, R.anim.launch_book_normal_in, R.anim.launch_book_slow_in),
        "depth" to intArrayOf(R.anim.launch_depth_fast_in, R.anim.launch_depth_normal_in, R.anim.launch_depth_slow_in),
        "glow" to intArrayOf(R.anim.launch_glow_fast_in, R.anim.launch_glow_normal_in, R.anim.launch_glow_slow_in),
        "lift" to intArrayOf(R.anim.launch_lift_fast_in, R.anim.launch_lift_normal_in, R.anim.launch_lift_slow_in),
    )
/** How long the window's entry lasts, for the speed: home's depth runs as long, so the two peak together. */
fun MainActivity.openMs(): Long =
    if (looks.str("launchAnim") != "depth") 450L else when (looks.str("launchSpeed")) { "fast" -> 200L; "slow" -> 480L; else -> 320L }

private val OPEN_STAY = intArrayOf(R.anim.launch_stay_fast, R.anim.launch_stay_normal, R.anim.launch_stay_slow)
private val OPEN_BACK = intArrayOf(R.anim.launch_back_fast, R.anim.launch_back_normal, R.anim.launch_back_slow)

fun MainActivity.launchOptions(v: View?): Bundle? {
    val anim = looks.str("launchAnim")
    return OPEN_IN[anim]?.let { ins ->
        val speed = when (looks.str("launchSpeed")) { "fast" -> 0; "slow" -> 2; else -> 1 }
        // Depth steps home back, unless "Depth when apps open" does it on Kairo's side; the others leave it where it is.
        val back = anim == "depth" && !looks.on("appZoom")
        ActivityOptions.makeCustomAnimation(this, ins[speed], (if (back) OPEN_BACK else OPEN_STAY)[speed]).toBundle()
    } ?: oldLaunchOptions(v, anim)
}

private fun MainActivity.oldLaunchOptions(v: View?, anim: String): Bundle? {
    // Home sinks into depth under the app, so it has to stay where it is: the windows' own exits (Slide left sent it
    // off to the right, Fade faded it out) would take it away before the depth could be seen.
    val homeExit = if (looks.on("appZoom")) R.anim.launch_stay_normal else null
    return when (anim) {
        "zoom" -> v?.let { ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }
        "reveal" -> v?.let { ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle() }
        "circle" -> {
            v?.let(::circleFrom)
            ActivityOptions.makeCustomAnimation(this, R.anim.circle_in, R.anim.stay).toBundle()
        }
        "fade" -> ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, homeExit ?: android.R.anim.fade_out).toBundle()
        "slideUp" -> ActivityOptions.makeCustomAnimation(this, R.anim.slide_up_in, R.anim.stay).toBundle()
        "slideLeft" ->
            ActivityOptions.makeCustomAnimation(this, android.R.anim.slide_in_left, homeExit ?: android.R.anim.slide_out_right)
                .toBundle()
        "none" -> ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        else -> null
    }
}

/** The Circle disc's animator while the disc is over home. */
private var circle: ValueAnimator? = null

/** Home is covered (stopped) or back (resumed): the Circle disc comes off. */
fun endCircle() = circle?.end()

/**
 * Circle (Nova's CIRCLE): a disc in the colour of [v]'s icon grows from it over home while the app fades in on top
 * ([R.anim.circle_in]). On the window's overlay, which outlives a rebuild, so the animator's end takes it off: at
 * [endCircle], or after [CIRCLE_HOLD_MS] if home is never covered.
 */
private fun MainActivity.circleFrom(v: View) {
    endCircle()
    val icon = (v as? IconView)?.image ?: v
    val root = window.decorView as ViewGroup
    val at = IntArray(2).also(icon::getLocationInWindow)
    val cx = at[0] + icon.width / 2
    val cy = at[1] + icon.height / 2
    val from = minOf(icon.width, icon.height) / 2f
    val to = hypot(maxOf(cx, root.width - cx).toFloat(), maxOf(cy, root.height - cy).toFloat())
    val disc = ShapeDrawable(OvalShape()).apply { paint.color = (icon as? IconImage)?.iconColor() ?: m3.signal }
    root.overlay.add(disc)
    // Grows for 250 ms, then holds under the app until it covers home: a cold app can take seconds.
    val grow = DecelerateInterpolator()
    circle =
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = CIRCLE_HOLD_MS
            addUpdateListener {
                val r = (from + (to - from) * grow.getInterpolation(minOf(1f, it.currentPlayTime / 250f))).toInt()
                disc.setBounds(cx - r, cy - r, cx + r, cy + r)
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        root.overlay.remove(disc)
                        if (circle === animation) circle = null
                    }
                },
            )
            start()
        }
}

private const val CIRCLE_HOLD_MS = 4000L

private fun bounds(v: View?): Rect? = v?.let {
    val loc = IntArray(2).also { l -> it.getLocationOnScreen(l) }
    Rect(loc[0], loc[1], loc[0] + it.width, loc[1] + it.height)
}
