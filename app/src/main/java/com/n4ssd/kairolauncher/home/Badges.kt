package com.n4ssd.kairolauncher.home

import android.graphics.drawable.Drawable
import com.n4ssd.kairolauncher.BadgeService
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.badgeCount
import com.n4ssd.kairolauncher.icons.IconImage
import com.n4ssd.kairolauncher.model.BadgeMode
import com.n4ssd.kairolauncher.model.badgeMode

/** Notification badges on home's and the drawer's icons. Home keeps one, as `badges`. */
class Badges(private val a: MainActivity) {
    /** [pkgs]: redraw only icons badged by these packages; null redraws all. */
    fun update(pkgs: Set<String>? = null) {
        val on = a.looks.badgeMode().shows
        pkgs?.let { icons.keys.removeAll(it) }
        for (v in a.iconViews) if (pkgs == null || v.badgeKey.split("|").any { it in pkgs })
            show(v.image, if (on) v.badgeKey else "")
    }

    /** Each package's dynamic badge icon, loaded once per change rather than on every bind. */
    private val icons = HashMap<String, Drawable?>()

    fun show(image: IconImage, keys: String) {
        if (keys.isEmpty()) {
            image.badgeCount = 0
            image.badgeIcon = null
            return
        }
        val mode = a.looks.badgeMode()
        val hidden = a.repo.hiddenBadges
        if ('|' !in keys) {
            val list = if (keys in hidden) null else BadgeService.byPackage[keys]
            image.badgeCount = list?.sumOf { it.badgeCount() } ?: 0
            image.badgeIcon =
                if (mode == BadgeMode.DYNAMIC)
                    list?.firstOrNull()?.let { n ->
                        icons.getOrPut(keys) {
                            runCatching { n.notification?.getLargeIcon()?.loadDrawable(a) }.getOrNull()
                        }
                    }
                else null
            return
        }
        val parts = keys.split("|")
        var count = 0
        var firstKey: String? = null
        var firstNotif: android.service.notification.StatusBarNotification? = null
        for (k in parts) {
            if (k in hidden) continue
            val list = BadgeService.byPackage[k] ?: continue
            count += list.sumOf { it.badgeCount() }
            if (firstNotif == null && list.isNotEmpty()) {
                firstKey = k
                firstNotif = list[0]
            }
        }
        image.badgeCount = count
        image.badgeIcon =
            if (mode == BadgeMode.DYNAMIC && firstKey != null && firstNotif != null)
                icons.getOrPut(firstKey) {
                    runCatching { firstNotif.notification?.getLargeIcon()?.loadDrawable(a) }.getOrNull()
                }
            else null
    }

    /** Forgets the loaded badge icons, for a rebuild. */
    fun clear() = icons.clear()
}
