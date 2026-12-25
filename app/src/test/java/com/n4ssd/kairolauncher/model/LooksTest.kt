package com.n4ssd.kairolauncher.model

import com.n4ssd.kairolauncher.home.fitItems
import com.n4ssd.kairolauncher.icons.SHAPES
import com.n4ssd.kairolauncher.icons.SHAPE_NAMES
import com.n4ssd.kairolauncher.icons.badgeOutline
import com.n4ssd.kairolauncher.icons.customCorners
import com.n4ssd.kairolauncher.icons.customShape
import com.n4ssd.kairolauncher.icons.parseComponent
import com.n4ssd.kairolauncher.icons.shapeOutline
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksTest {
    @Test
    fun fitItemsMovesWhatNoLongerFits() {
        val keep = Item(0, 0, 0, pkg = "a")
        val offGrid = Item(0, 4, 4, pkg = "b") // 5x5 → 4x4
        val lostPage = Item(2, 0, 0, pkg = "c") // 3 pages → 2
        val dock = Item(DOCK, 4, 0, pkg = "d") // 5 dock slots → 4
        val wide = Item(1, 0, 0, w = 5, h = 2, widgetId = 7)
        val out = fitItems(listOf(keep, offGrid, lostPage, dock, wide), pages = 2, cols = 4, rows = 4, dockCols = 4)
        assertEquals(5, out.size)
        assertTrue(keep in out)
        assertEquals(Item(0, 1, 0, pkg = "b"), out.first { it.pkg == "b" })
        assertEquals(Item(0, 2, 0, pkg = "c"), out.first { it.pkg == "c" })
        assertEquals(Item(DOCK, 0, 0, pkg = "d"), out.first { it.pkg == "d" })
        assertEquals(Item(1, 0, 0, w = 4, h = 2, widgetId = 7), out.first { it.isWidget })
    }

    @Test
    fun fitItemsMovesNegativeCellsAndEmptySizes() {
        val keep = Item(0, 0, 0, pkg = "a")
        // As read from outside: wellFormed puts a bad cell off the grid, and fitItems moves it.
        val out =
            fitItems(
                listOf(keep, Item(0, -1, 0, pkg = "b"), Item(0, 2, 2, w = 0, h = -3, pkg = "c"))
                    .mapNotNull(::wellFormed),
                pages = 1,
                cols = 4,
                rows = 4,
                dockCols = 4,
            )
        assertEquals(listOf(keep, Item(0, 1, 0, pkg = "b"), Item(0, 2, 0, pkg = "c")), out)
    }

    @Test
    fun fitItemsKeepsItemWhenNoRoom() {
        val a = Item(0, 0, 0, pkg = "a")
        val b = Item(1, 0, 0, pkg = "b")
        assertEquals(listOf(a, b), fitItems(listOf(a, b), pages = 1, cols = 1, rows = 1, dockCols = 1))
    }

    @Test
    fun shapes() {
        assertNull(shapeOutline("system"))
        for (s in SHAPES.drop(1)) shapeOutline(s)!!.forEach { (x, y) ->
            assertTrue(s, x in -1e-4f..1.0001f && y in -1e-4f..1.0001f)
        }
        shapeOutline("circle")!!.forEach { (x, y) -> assertEquals(0.5, hypot(x - 0.5, y - 0.5), 1e-4) }
        assertEquals(listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f), shapeOutline("square"))
        assertEquals(6, shapeOutline("hexagon")!!.size)
        // A teardrop badge's sharp corner points at the icon's centre, wherever the badge sits.
        for ((pos, point) in
            mapOf(
                "topRight" to (0f to 1f),
                "topLeft" to (1f to 1f),
                "bottomRight" to (0f to 0f),
                "bottomLeft" to (1f to 0f),
            )) assertTrue(pos, point in badgeOutline("teardrop", pos))
        assertEquals(shapeOutline("circle"), badgeOutline("circle", "bottomLeft"))
        assertEquals(SHAPES.size, SHAPE_NAMES.size)
    }

    @Test
    fun customShapes() {
        val v = "custom:c30,r20,s0,s30"
        assertEquals(listOf('c' to 30, 'r' to 20, 's' to 0, 's' to 30), customCorners(v))
        assertEquals(v, customShape(customCorners(v)!!))
        // Four round corners of 50 % make the circle; four of 0 % the square, whatever their style.
        shapeOutline("custom:r50,r50,r50,r50")!!.forEach { (x, y) -> assertEquals(0.5, hypot(x - 0.5, y - 0.5), 1e-4) }
        assertEquals(shapeOutline("square"), shapeOutline("custom:c0,s0,r0,c0"))
        // A cut corner is one straight edge between its two ends.
        assertEquals(
            listOf(0f to 0.3f, 0.3f to 0f),
            shapeOutline("custom:c30,r0,r0,r0")!!.take(2).map { (x, y) ->
                Math.round(x * 1000) / 1000f to Math.round(y * 1000) / 1000f
            },
        )
        // A squircle corner bulges past a round one of the same size, toward the corner.
        val round = shapeOutline("custom:r40,r0,r0,r0")!![8]
        val squircle = shapeOutline("custom:s40,r0,r0,r0")!![8]
        assertTrue(squircle.first < round.first && squircle.second < round.second)
        for (bad in
            listOf(
                "custom:r20,r20,r20",
                "custom:r60,r0,r0,r0",
                "custom:x10,r0,r0,r0",
                "custom:r+5,r0,r0,r0",
                "r20",
            )) assertNull(bad, customCorners(bad))
        val shape = LOOKS.first { it.key == "shape" }
        assertTrue(shape.accepts(v))
        assertTrue(!shape.accepts("custom:r60,r0,r0,r0"))
        assertTrue(!LOOKS.first { it.key == "folderBg" }.accepts(v))
    }

    @Test
    fun parseComponent() {
        assertEquals("com.a/com.a.Main", parseComponent("ComponentInfo{com.a/com.a.Main}"))
        assertEquals("com.a/com.a.Main", parseComponent("ComponentInfo{com.a/.Main}"))
        assertNull(parseComponent("ComponentInfo{com.a}"))
        assertNull(parseComponent(":LAUNCHER_ACTION_APP_DRAWER"))
    }

    @Test
    fun choicesHaveTheirDefault() {
        for (c in LOOKS) {
            assertTrue(c.key, c.default in c.values)
            // Every value has a name: a string resource, or untranslated text (numbers, sizes).
            assertEquals(c.key, c.values.size, maxOf(c.names.size, c.shown.size))
            c.values.indices.forEach { i -> assertTrue("${c.key} $i", i < c.names.size || c.shown[i].isNotEmpty()) }
        }
    }

    @Test
    fun preNovaDefaultsAreChangedValidChoices() {
        // "glance" is no longer a setting: it turns into a clock item.
        for ((k, v) in PRE_NOVA_DEFAULTS - "glance") {
            val c = choiceOf(k)!!
            assertTrue(k, v in c.values && v != c.default)
        }
    }

    /**
     * Every setting of a sectioned page shows in exactly one of its sections, and every section key is a real setting.
     */
    @Test
    fun sectionsCoverEverySetting() {
        for ((group, sections) in SECTIONS) {
            val listed = sections.flatMap { it.second }.flatMap { it.split('+') }.filterNot { it.startsWith("@") }
            assertEquals(group, listed.size, listed.toSet().size)
            val keys =
                LOOKS.filter { it.group == group }.map { it.key } +
                    if (group == LOOK) listOf("iconPack") else emptyList()
            assertEquals(group, keys.toSet(), listed.toSet())
        }
    }

    /** Looks and the badges have no list page: each of their settings must be in one of the windows. */
    @Test
    fun everyLookAndBadgeSettingIsInAWindow() {
        val keys = LOOKS.filter { it.group == LOOK || it.group == BADGES }.map { it.key } + "iconPack"
        assertEquals(emptyList<String>(), keys.filter { com.n4ssd.kairolauncher.settings.windowOf(it) == null })
    }

    /** A long-press menu style with no value in its setting (or the other way round) would never be reachable. */
    @Test
    fun everyMenuRevealStyleHasItsValueAndEveryValueItsStyle() {
        assertEquals(LOOKS_BY_KEY.getValue("menuReveal").values.toSet(), com.n4ssd.kairolauncher.home.MENU_REVEALS.keys)
    }

    /**
     * Settings must not grow without end (CLAUDE.md). A new setting replaces or merges an old one; raising
     * [SETTINGS_BUDGET] needs the owner's yes, said in the commit message. Gestures are one row per input, so exempt.
     */
    @Test
    fun settingsStayWithinBudget() {
        assertTrue("${LOOKS.size} settings, budget $SETTINGS_BUDGET", LOOKS.size <= SETTINGS_BUDGET)
        for ((group, sections) in SECTIONS) for ((title, keys) in sections) if (keys !== GESTURE_KEYS)
            assertTrue("$group section $title has ${keys.size} rows", keys.size <= MAX_SECTION_ROWS)
    }

    @Test
    fun pagePaddingReadsSidesTopAndBottom() {
        assertEquals(Triple(16, 8, 24), paddingOf("16x8x24"))
        // Two numbers, from before top and bottom were split (#96): the second is both.
        assertEquals(Triple(16, 8, 8), paddingOf("16x8"))
        assertEquals(Triple(0, 0, 0), paddingOf("0x0"))
        // Out of range is held to the last step; anything else, such as the old one-number value, is none.
        assertEquals(Triple(48, 0, 0), paddingOf("99x0"))
        assertEquals(Triple(0, 0, 0), paddingOf("32"))
        assertEquals(Triple(0, 0, 0), paddingOf("16xax8"))
        assertEquals(Triple(0, 0, 0), paddingOf(""))
    }

    @Test
    fun dockPaddingReadsSidesAndVertical() {
        assertEquals(16 to 8, dockPaddingOf("16x8"))
        assertEquals(0 to 0, dockPaddingOf("0x0"))
        assertEquals(32 to 16, dockPaddingOf("99x99"))
        assertEquals(0 to 0, dockPaddingOf("16"))
        assertEquals(0 to 0, dockPaddingOf("16x8x4"))
        assertEquals(0 to 0, dockPaddingOf(""))
        assertTrue(choiceOf("folderIconColor")!!.takesAlpha)
        assertTrue(choiceOf("searchColor")!!.takesAlpha)
        assertTrue(!choiceOf("folderColor")!!.takesAlpha)
    }

    @Test
    fun gridNumbersStayWithinTheirSetting() {
        fun c(key: String) = choiceOf(key)!!
        assertEquals(9, c("pages").intOf("100000"))
        assertEquals(2, c("cols").intOf("-4"))
        assertEquals(5, c("dockCols").intOf("five"))
        assertEquals(6, c("rows").intOf(null))
        assertEquals(7, c("rows").intOf("7"))
    }

    @Test
    fun aHugeSizeDoesNotOverflowIntoAFit() {
        val huge = Item(0, 1, 0, w = Int.MAX_VALUE, h = 1, pkg = "a")
        val moved = fitItems(listOfNotNull(wellFormed(huge)), 1, 5, 5, 5).single()
        assertEquals(5, moved.w)
        assertEquals(
            Item(0, MAX_CELL, MAX_CELL, w = MAX_CELL, h = 1),
            itemsFromJson(itemsToJson(listOf(Item(0, 1, 2, w = Int.MAX_VALUE, h = Int.MIN_VALUE)))).single(),
        )
    }

    /** Only settings home reads when used skip the rebuild; a new one is rebuilt for until it's proven otherwise. */
    @Test
    fun onlyUseTimeSettingsSkipTheRebuild() {
        val live = LOOKS.filter { it.reload == Reload.LIVE }.map { it.key }.toSet()
        assertEquals(
            GESTURE_KEYS.toSet() - setOf("g_swipeUp", "g_swipeRight") +
                setOf("homeButton", "homeFirst", "longMenu", "haptics", "resumeSettings", "screenWave", "dropBuzz", "soundVolume", "markSound", "dropSound"),
            live,
        )
    }

    @Test
    fun popupActionsAreTokensPerPlace() {
        val default = popupItemsOf(POPUP_ITEMS_DEFAULT)
        assertTrue("hide.drawer" in default && "hide.home" !in default && "saveApk.home" !in default)
        // Stored in one fixed order, whatever order they were ticked in; unknown tokens are dropped.
        assertEquals("store.drawer,saveApk.home", popupItemsValue(setOf("saveApk.home", "store.drawer")))
        assertEquals(setOf("store.home"), popupItemsOf("store.home,bogus,close.drawer"))
        assertEquals(POPUP_ITEMS_DEFAULT, popupItemsValue(default))
        val c = choiceOf("popupItems")!!
        assertTrue(c.accepts("") && c.accepts("saveApk.drawer") && c.accepts(POPUP_ITEMS_DEFAULT))
        // Uninstall's old tokens still import: they are accepted, and no longer shown.
        assertTrue(c.accepts("uninstall.home,store.drawer") && popupItemsOf("uninstall.home,store.drawer") == setOf("store.drawer"))
        assertTrue(!c.accepts("relaunch.home") && !c.accepts("store") && !c.accepts("store.home,"))
    }

    @Test
    fun closingTheDockNeedsAWayToShowItAgain() {
        assertTrue(!togglesDock { "none" })
        assertTrue(togglesDock { if (it == "homeButton") "toggledock" else "none" })
        assertTrue(togglesDock { if (it == "g_swipeDown") "toggledock" else "none" })
    }

    private companion object {
        // 144 for Dock position (the owner's yes 2026-12-21); 143 for all Nova parity S3/S5/S6/S7/S8 settings on top of 131 for v0.36.2;
        // 125 for folderLabelFont & folderLabelColor, the owner's yes
        // 2026-12-07; 123 for the search result switches (#135), the owner's yes 2026-11-27; 120 for Widget padding
        // (#121), the owner's yes 2026-11-24; 118 since Pages and Default page are the layout's (2026-11-27)
        // 154 for generated bubbles, icon animations, the Now page's time of day and popular widgets: the owner's
        // "Rajoute tout", 2026-12-21.
        // 162 for the Now page's day summary (one switch per line) and the settings bar's fade: the owner's "Integre
        // Now brief" and "Le fondu", 2026-12-21.
        // 165 for the search preview (best result, filters, recent searches): the owner's "J'aime, fais la maj",
        // 2026-12-21.
        // 166 for the search opening animation, which the owner chose ("Pour animation choisi glissement"),
        // 2026-12-21.
        // 168 for how a folder closes (Spring, Pull in, Morph) and keeping its icon in view: the owner's "Jaime bien le
        // 1 et 2, rajoute une option pour choisir", 2026-12-21.
        // 169 for the settings home grouped by theme (Home, Style, Behavior), switchable: the owner's "Ok teste la B",
        // 2026-12-21.
        // 173 for the neon colour and glow, the mosaic grid and the closing speed: the owner's "3 4 5 et met a jour
        // lapplication", 2026-12-21.
        // 175 for the opening speed and "Home steps back" of the new opening animations: the owner's "pour les animation
        // oui jaime sauf la 5 ... rend possible de desactiver", 2026-12-21.
        // 177 for the unfoldable settings title and its speed: the owner's "le A", 2026-12-21.
        // 178 for the app long-press menu's notification count: the owner's "ok vasy" to A + B + D, 2026-12-21.
        // 179 for the mosaic bubble's background (glass merged into it): the owner's "Ok vasy et rajoute les autre effet", 2026-12-21.
        // 180 for the open folder's glass (light or frosted): the owner's "le A et B , rajoute dans les parametre le choix",
        // 2026-12-21.
        // 181 for the drawer's frosted effect: the owner's "Rajoute une option dans ce menu effet depolie en plus que la
        // transparense", 2026-12-21.
        // 183 for the icons' settle bounce and the maximum refresh rate: the owner's "le 1 le 2 , 4 , 5 , 6 , 7"
        // (smoothness ideas), 2026-12-22.
        // 184 for the liquid effect: the owner's "le A tres bien" (liquid finger effect), 2026-12-22.
        // 185 for the end of a folder closing, push or membrane: the owner's "go" on that choice, 2026-12-22.
        // 187 for the fluid long press and the app zoom: the owner's "oui parfait , fait toute les modification", 2026-12-22.
        // 188 for the search bar widening to write in: the owner's "A", 2026-12-22.
        // Back to 187 when the opening speed went with the opening styles it timed: the owner's "retire le bout de code", 2026-12-22.
        // 184 when the owner took the search bar's animation and the app opening effects out: "retire tout ce que ta fait de
        // la barre recherche [...] retire aussi les effet ouverture d'application", 2026-12-22.
        // 187 for the glass badges, the liquid switches and selectors and the drop menu: the owner's "Oui jadore" on their
        // preview, 2026-12-22.
        // 188 for the badge number's roll, apart from the glass: the owner's "donne la possibilité [...] de mettre l'effet
        // ou non", 2026-12-22.
        // 202 for the mark's place (two), size and colour: the owner's "La position, la taille et la couleur du logo doivent
        // être personnalisables", 2026-12-24.
        // 204 for the mark's style and the OLED's breathing: the owner's "Style — Mat, Glass ou OLED [...] Animation
        // désactivable", 2026-12-24, then "oui parfait go".
        // 205 for the edit mode's reflections following the phone: the owner's "oui go" on its preview, 2026-12-24.
        // 206 for the volume of Kairo's sounds: the owner's "Parfait go" on the preview of the sounds window, 2026-12-24.
        const val SETTINGS_BUDGET = 208
        // 9 rows for "Effets visuels", which now holds the icon animations too: the owner's "on part sur le A", 2026-12-21.
        // 11 for the two new effects rows, same message.
        // 12 for the liquid effect row, same message.
        // 13 for the app zoom row, same message.
        const val MAX_SECTION_ROWS = 13
    }

    /**
     * `looks.str("dokBg")` compiles, and throws when it runs. Every key the sources read by name must be a setting.
     * Keys built at run time ("g_$gesture", "c_$role") aren't covered.
     */
    @Test
    fun everyKeyReadExists() {
        val read = Regex("""(?:\blooks\.(?:str|int|on|color)|\bthemed)\(\s*"(\w+)"""")
        val inLooks = Regex("""\b(?:str|int|on)\(\s*"(\w+)"""")
        val known = LOOKS.map { it.key }.toSet()
        val unknown =
            java.io
                .File("src/main/java")
                .walk()
                .filter { it.extension == "kt" }
                .flatMap { f ->
                    val text = f.readText()
                    val keys = read.findAll(text) + if (f.name == "Looks.kt") inLooks.findAll(text) else emptySequence()
                    keys.map { it.groupValues[1] }.filter { it !in known }.map { "${f.name}: $it" }
                }
        assertEquals(emptyList<String>(), unknown.toList())
    }

    /** Kotlin sources under src/main, by file name. */
    private fun sources() = java.io.File("src/main/java").walk().filter { it.extension == "kt" }

    /**
     * Every value code compares a setting to (`str("k") == "v"`, `in listOf(…)`, a `when` branch) is one the setting
     * has, so renaming or dropping a value fails here instead of leaving a branch that can never run.
     */
    @Test
    fun everyComparedValueExists() {
        val values = LOOKS.associate { it.key to it.values.toSet() }
        val quoted = Regex(""""([^"]*)"""")
        val compare = Regex("""\bstr\(\s*"(\w+)"\s*\)\s*(?:==|!=)\s*"([^"]*)"""")
        val among = Regex("""\bstr\(\s*"(\w+)"\s*\)\s*!?in\s*(?:listOf|setOf)\(([^)]*)\)""")
        val whenOn = Regex("""\bwhen\s*\(\s*(?:\w+\.)*str\(\s*"(\w+)"\s*\)\s*\)\s*\{""")
        val branch = Regex("""^\s*((?:"[^"]*"\s*,\s*)*"[^"]*")\s*->""", RegexOption.MULTILINE)
        val bad =
            sources()
                .flatMap { f ->
                    val text = f.readText()
                    val uses =
                        compare.findAll(text).map { it.groupValues[1] to listOf(it.groupValues[2]) } +
                            among.findAll(text).map { m ->
                                m.groupValues[1] to quoted.findAll(m.groupValues[2]).map { it.groupValues[1] }.toList()
                            } +
                            whenOn.findAll(text).map { m ->
                                // The when's own block, brace-matched; its branches' literal values.
                                var depth = 1
                                var i = m.range.last + 1
                                while (i < text.length && depth > 0) {
                                    if (text[i] == '{') depth++ else if (text[i] == '}') depth--
                                    i++
                                }
                                val block = text.substring(m.range.last + 1, i)
                                m.groupValues[1] to
                                    branch
                                        .findAll(block)
                                        .flatMap { b -> quoted.findAll(b.groupValues[1]).map { it.groupValues[1] } }
                                        .toList()
                            }
                    uses.flatMap { (k, vs) ->
                        val known = values[k] ?: return@flatMap emptyList()
                        vs.filter { it !in known }.map { "${f.name}: $k == \"$it\"" }
                    }
                }
                .toList()
        assertEquals(emptyList<String>(), bad)
    }

    /** The typed settings list exactly their setting's values, in order, and fall back to its default. */
    @Test
    fun typedChoicesMatchTheirSettings() {
        fun values(k: String) = LOOKS.first { it.key == k }.values
        fun default(k: String) = LOOKS.first { it.key == k }.default
        assertEquals(values("dockBg"), DockBg.entries.map { it.key })
        assertEquals(values("drawerStyle"), DrawerStyle.entries.map { it.key })
        assertEquals(values("badges"), BadgeMode.entries.map { it.key })
        assertEquals(values("nightMode"), NightMode.entries.map { it.key })
        assertEquals(values("drawerSort"), DrawerSort.entries.map { it.key })
        assertEquals(default("dockBg"), DockBg.of("?").key)
        assertEquals(default("drawerStyle"), DrawerStyle.of("?").key)
        assertEquals(default("badges"), BadgeMode.of("?").key)
        assertEquals(default("nightMode"), NightMode.of("?").key)
        assertEquals(default("drawerSort"), DrawerSort.of("?").key)
    }

    /** The typed settings are read only through their owner (Choices.kt), never by key, so no reader keeps a copy. */
    @Test
    fun typedChoicesHaveOneReader() {
        val read = Regex("""\b(?:str|raw)\(\s*"(?:dockBg|drawerStyle|badges|nightMode)"\s*\)""")
        val found =
            sources()
                .filter { it.name != "Choices.kt" }
                .flatMap { f -> read.findAll(f.readText()).map { "${f.name}: ${it.value}" } }
                .toList()
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun gestureActionPickerCoversEveryAction() {
        val listed =
            com.n4ssd.kairolauncher.settings.GESTURE_LAUNCHER_ACTIONS +
                com.n4ssd.kairolauncher.settings.GESTURE_SYSTEM_ACTIONS +
                listOf("none")
        assertEquals(ACTIONS.size, listed.size)
        assertEquals(ACTIONS.toSet(), listed.toSet())
    }
}
