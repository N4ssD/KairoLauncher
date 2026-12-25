@file:Suppress("DEPRECATION") // MODE_BACKGROUND_ACTIVITY_START_ALLOWED is the value Android 14 to 15 read

package com.n4ssd.kairolauncher.home

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.view.View
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SecretMode
import com.n4ssd.kairolauncher.model.App
import com.n4ssd.kairolauncher.model.Item
import com.n4ssd.kairolauncher.model.folderSwipeOpens
import com.n4ssd.kairolauncher.model.shortcutCode

// Starting what a home or drawer icon stands for: an app, a shortcut, an activity, an action or a folder.

fun MainActivity.open(item: Item, v: View?) {
    if (SecretMode.active) return
    when {
        item.folder ->
            if (folderSwipeOpens(item.swipe, looks.on("folderSwipe"))) item.children.firstOrNull()?.let { open(it, v) }
            else openFolder(item)
        item.isAction -> homeMenus.perform(item.action)
        item.isShortcut -> startShortcut(item.pkg, item.shortcutId, repo.userOf(item.user), v)
        item.action == "activity" ->
            try {
                startActivity(
                    Intent().setComponent(ComponentName(item.pkg, item.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
    if (SecretMode.active) return
    var target = a
    val rect = bounds(v)
    var err: Throwable? = null
    var ok = runCatching {
        launcherApps.startMainActivity(target.info.componentName, target.info.user, rect, null)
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
                runCatching { launcherApps.startMainActivity(fresh.info.componentName, fresh.info.user, rect, null) }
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
    if (SecretMode.active) return
    runCatching { launcherApps.startShortcut(pkg, id, bounds(v), null, user) }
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

private fun bounds(v: View?): Rect? = v?.let {
    val loc = IntArray(2).also { l -> it.getLocationOnScreen(l) }
    Rect(loc[0], loc[1], loc[0] + it.width, loc[1] + it.height)
}
