package com.n4ssd.kairolauncher.model

import java.util.Locale

/** The drawer's sort order as the tests read it: [sort], ties falling to the label in [locale]'s order. */
fun drawerComparator(sort: DrawerSort, locale: Locale = Locale.getDefault()): Comparator<SortKey> =
    sortComparator(sort, { it }, compareBy(labelOrder(locale)) { k: SortKey -> k.label })

/** [key] if still active, else the sole active key for the same package and profile; null when none or several. */
fun resolveAppKey(key: String, activeKeys: Set<String>): String? {
    if (key in activeKeys) return key
    val (pkg, _, serial) = parseAppKey(key) ?: return null
    return soleByPkgUser(activeKeys) { it }[pkg to serial]
}
