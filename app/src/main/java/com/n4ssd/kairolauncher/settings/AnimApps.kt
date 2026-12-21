package com.n4ssd.kairolauncher.settings

import android.view.View
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.symbol
import org.json.JSONObject

// The apps whose icons move on their own: "Animated icons" can be limited to these.

/** The apps that have an icon animation of their own (not "follow the setting", not "off"). */
private fun SettingsActivity.animatedApps(): List<String> =
    synchronized(home.repo.customs) {
        home.repo.customs.keys().asSequence().filter { k ->
            home.repo.customs.optJSONObject(k)?.optString("anim").orEmpty().let { it.isNotEmpty() && it != "off" }
        }.toList()
    }

/** The row under "Animated icons": which apps animate on their own, as a checklist of every app. */
fun SettingsActivity.animAppsRow(): View {
    val n = animatedApps().size
    return listItem(
        symbol("sparkle", m3.onPrimaryContainer),
        getString(R.string.anim_apps_title),
        if (n == 0) getString(R.string.anim_apps_summary_none) else getString(R.string.anim_apps_summary, n),
        tonalIcon = true,
    ) {
        appSwitches(getString(R.string.anim_apps_title), animatedApps()) { picked ->
            val keep = picked.toSet()
            synchronized(home.repo.customs) {
                for (key in animatedApps().filter { it !in keep }) {
                    home.repo.customs.optJSONObject(key)?.remove("anim")
                }
                for (key in keep) {
                    val c = home.repo.customs.optJSONObject(key) ?: JSONObject().also { home.repo.customs.put(key, it) }
                    if (c.optString("anim").isEmpty() || c.optString("anim") == "off") c.put("anim", "on")
                }
                store.putObj("custom", home.repo.customs)
            }
            changed()
        }
    }
}
