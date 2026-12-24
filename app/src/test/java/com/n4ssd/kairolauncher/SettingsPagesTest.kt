package com.n4ssd.kairolauncher

import com.n4ssd.kairolauncher.model.BADGES
import com.n4ssd.kairolauncher.model.DRAWER_FOLDERS
import com.n4ssd.kairolauncher.model.LOOKS
import com.n4ssd.kairolauncher.model.NOW
import com.n4ssd.kairolauncher.model.SECTIONS
import com.n4ssd.kairolauncher.model.TABS_GROUP
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Most settings pages are built from SECTIONS, which SchemaTest keeps complete. A few pages are built by hand (Radar,
 * Badges, the drawer's Tabs and Folders): they could leave a setting out and every other test would still pass, as the
 * Radar page once left out its Look and Daily summary sections. A setting counts as shown when the page's source names it,
 * or names the title of the section that lists it (the page then lays that section out with the standard rows).
 */
class SettingsPagesTest {
    private val pages =
        mapOf(
            NOW to listOf("settings/SearchNowSheets.kt", "settings/Panels.kt", "settings/Windows.kt"),
            BADGES to listOf("settings/BadgeSheets.kt"),
            TABS_GROUP to listOf("settings/GroupEditor.kt"),
            DRAWER_FOLDERS to listOf("settings/GroupEditor.kt"),
        )

    private fun stringName(id: Int) = R.string::class.java.fields.first { it.getInt(null) == id }.name

    @Test
    fun handBuiltPagesShowEverySettingOfTheirGroup() {
        val missing = mutableListOf<String>()
        for ((group, files) in pages) {
            val text = files.joinToString("\n") { java.io.File("src/main/java/com/n4ssd/kairolauncher/$it").readText() }
            val sectionOf = SECTIONS[group].orEmpty().flatMap { (title, keys) -> keys.flatMap { k -> k.split('+').map { it to title } } }.toMap()
            for (c in LOOKS.filter { it.group == group }) {
                val named = "\"${c.key}\"" in text
                val section = sectionOf[c.key]?.let { "R.string.${stringName(it)}" in text } == true
                if (!named && !section) missing += "$group: ${c.key}"
            }
        }
        assertEquals(emptyList<String>(), missing)
    }

    /** A window's row in the settings needs its title and sign: without them the page crashes as it opens. */
    @Test
    fun everyWindowRowInTheSettingsHasItsTitleAndSign() {
        fun source(name: String) = java.io.File("src/main/java/com/n4ssd/kairolauncher/$name").readText()
        val ui = source("SettingsUi.kt")
        val rows =
            Regex("(?:panelRow|window)\\((PANEL_\\w+)").findAll(ui).map { it.groupValues[1] }.toSet() +
                Regex("PANEL_\\w+").findAll(ui.substringAfter("val style = listOf(").substringBefore(")")).map { it.value }
        val entries = source("settings/Panels.kt").substringAfter("private val ENTRIES =").substringBefore("\n    )")
        assertEquals(emptyList<String>(), rows.filterNot { "$it to (" in entries })
    }
}
