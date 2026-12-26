package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.R

// The settings windows, their tabs and what each tab holds (Panels.kt draws them). Kept apart from anything of
// Android's, so tests can read it.

/** The Radar cards' switches, drawn together as one tab's row. */
internal val NOW_CARD_KEYS = listOf("nowClock", "nowMedia", "nowCalendar", "nowContacts", "nowApps")

const val PANEL_SEARCH = "search"
const val PANEL_DOCK = "dock"
const val PANEL_ICONS = "icons"
const val PANEL_DRAWER = "drawer"
const val PANEL_FOLDER = "folder"
const val PANEL_NOW = "now"
const val PANEL_THEME = "theme"
const val PANEL_APPICONS = "appIcons"
const val PANEL_ANIM = "anim"
const val PANEL_MENU = "menu"
const val PANEL_HOME_PAGES = "homePages"
const val PANEL_WIDGETS = "widgets"
const val PANEL_BEHAVIOR = "behavior"
const val PANEL_FIND = "find"
const val PANEL_BADGES = "badgeStyle"
const val PANEL_BAR = "settingsBar"
const val PANEL_SOUND = "sounds"
const val PANEL_STATUS = "statusBar"

/** Every sound Kairo makes, by its switch: a new one gets its row in the sounds window from here. */
internal val SOUND_KEYS = listOf("markSound", "dropSound")

/** A tab: its name, its sign, and what it holds: settings' keys and the panel's own "@" rows. */
internal class Tab(val name: Int, val sign: String, vararg val keys: String)

internal val TABS =
    mapOf(
        PANEL_SEARCH to
            listOf(
                Tab(R.string.panel_place, "screen_bottom", "@place", "searchBeam"),
                Tab(R.string.panel_shape, "shape_pill", "searchStyle"),
                Tab(R.string.panel_logo, "search", "@searchIcons"),
                Tab(R.string.panel_color, "palette", "searchColor"),
            ),
        PANEL_THEME to
            listOf(
                Tab(R.string.tab_light_dark, "sun", "@mode", "@panelsTheme"),
                Tab(R.string.tab_interface, "palette", "@accent", "@colors", "blur"),
                Tab(R.string.panel_logo, "layers", "@markStyle", "@markColor", "@markPlace"),
            ),
        PANEL_APPICONS to
            listOf(
                Tab(R.string.tab_pack, "apps", "@pack"),
                Tab(R.string.panel_shape, "shape_rounded", "@shape"),
            ),
        PANEL_ANIM to
            listOf(
                Tab(
                    R.string.panel_icons,
                    "apps",
                    "smoothHz",
                    "iconAnim",
                    "iconAnimTarget",
                    "iconAnimPower",
                    "touchAnim",
                    "liquid",
                    "pressFloat",
                    "dropSettle",
                    "wiggle",
                    "removeDust",
                ),
                Tab(R.string.tab_on_home, "homecheck", "tapWave", "chargeWave", "glassTilt"),
                Tab(R.string.tab_windows, "window", "controlMotion", "toastGlass", "dialogMorph"),
            ),
        PANEL_MENU to
            listOf(
                Tab(
                    R.string.panel_long_menu,
                    "rows_list",
                    "popupShortcuts",
                    "popupNotifications",
                    "popupNotifMax",
                    "popupItems",
                    "popupStyle",
                    "menuReveal",
                ),
            ),
        PANEL_HOME_PAGES to
            listOf(
                Tab(
                    R.string.panel_home_pages,
                    "carousel",
                    "@pages",
                    "@defaultPage",
                    "indicator+indicatorColor",
                    "scrollEffect",
                    "wallpaperScroll",
                    "infiniteScroll",
                ),
            ),
        PANEL_WIDGETS to
            listOf(
                Tab(R.string.panel_widgets, "widgets", "widgetRadius+widgetPadding+widgetOverlap", "widgetPopular", "glanceStyle"),
            ),
        PANEL_BEHAVIOR to
            listOf(
                Tab(R.string.panel_behavior, "gesture", "autoAdd", "lockLayout", "orientation", "dragZoom", "undoBar"),
            ),
        PANEL_FIND to
            listOf(
                Tab(
                    R.string.tab_sources,
                    "apps",
                    "searchShortcuts",
                    "searchSettings",
                    "quickAnswers",
                    "contactSearch",
                    "calendarSearch",
                    "hiddenSearch",
                ),
                Tab(R.string.tab_results, "rows_list", "searchBest", "searchFilters", "searchRecents", "searchAnim"),
                Tab(R.string.tab_web, "globe", "webSearch", "searchEngine"),
            ),
        PANEL_STATUS to listOf(Tab(R.string.sec_status, "window", "@statusBar")),
        PANEL_BADGES to listOf(Tab(R.string.group_badges, "badge", "@badges")),
        PANEL_SOUND to listOf(Tab(R.string.panel_sounds, "speaker", "@sounds")),
        PANEL_BAR to
            listOf(
                Tab(
                    R.string.panel_settings_bar,
                    "settings",
                    "barFade",
                    "barFadeAlpha",
                    "homeGroups",
                    "titleExpand",
                    "titleExpandSpeed",
                    "resumeSettings",
                    "screenWave",
                    "dropBuzz",
                ),
            ),
        PANEL_DOCK to
            listOf(
                Tab(R.string.panel_back, "shape_card", "dockBg", "dockColor", "dockAlpha", "dockShadow"),
                Tab(R.string.panel_icons, "apps", "dockCols", "dockIconSize", "dockLabels", "@dockPadding"),
                Tab(R.string.panel_pages, "carousel", "dockPages", "@dockPage", "dockPos", "dockBehindNav"),
                Tab(R.string.panel_gestures, "gesture", "swipeIndicator", "dockOverlay", "dockInfinite", "dockAfterLaunch"),
            ),
        PANEL_ICONS to
            listOf(
                Tab(R.string.panel_grid, "apps", "cols", "rows", "subgrid", "@pageMargin"),
                Tab(R.string.panel_size, "resize", "iconSize"),
                Tab(R.string.panel_names, "letters", "labels", "labelSize", "labelColor", "labelFont", "labelLines", "labelShadow"),
            ),
        PANEL_DRAWER to
            listOf(
                Tab(R.string.panel_style, "palette", "drawerStyle", "drawerAlpha", "drawerFrost"),
                Tab(R.string.panel_grid, "apps", "drawerCols", "drawerRows", "drawerGridLand", "drawerIconSize"),
                Tab(R.string.panel_names, "letters", "drawerLabels", "drawerLabelSize"),
                Tab(R.string.panel_find, "search", "drawerSearch", "pullToSearch", "showKeyboard", "drawerBarStyle"),
                Tab(R.string.panel_opening, "play", "drawerAnim"),
                Tab(
                    R.string.panel_sort,
                    "sort",
                    "drawerSort",
                    "frequent",
                    "fillFromBottom",
                    "fastScroll",
                    "drawerInfinite",
                    "closeAfterLaunch",
                    "rememberPosition",
                ),
                Tab(R.string.panel_groups, "folders", "@tabs", "@folders", "@hidden"),
            ),
        PANEL_NOW to
            listOf(
                Tab(R.string.panel_style, "palette", "nowStyle", "nowAlpha", "@colors"),
                Tab(R.string.panel_title, "letters", "nowTime", "@nowTitle"),
                Tab(
                    R.string.panel_summary,
                    "rows_list",
                    "nowBrief",
                    "nowBriefSentence",
                    "nowBriefEvents",
                    "nowBriefAlarm",
                    "nowBriefNotifs",
                    "nowBriefBattery",
                ),
                Tab(R.string.panel_cards, "shape_card", "@nowCards"),
            ),
        PANEL_FOLDER to
            listOf(
                Tab(R.string.panel_preview, "show", "folderPreview", "folderClip", "folderFirstBig", "folderIconColor"),
                Tab(R.string.panel_back, "shape_disc", "folderBg"),
                Tab(R.string.panel_window, "window", "folderWindow", "folderGlass", "folderScroll", "folderColor", "folderAlpha", "folderRadius"),
                Tab(R.string.panel_grid, "apps", "folderCols", "folderRows"),
                Tab(
                    R.string.panel_names,
                    "letters",
                    "folderIconSize",
                    "folderNames",
                    "folderLabelSize",
                    "folderLabelFont",
                    "folderLabelColor",
                ),
                Tab(
                    R.string.panel_gestures,
                    "gesture",
                    "folderSwipe",
                    "folderClose",
                    "folderCloseSpeed",
                    "folderCloseEnd",
                    "folderKeepIcon",
                    "spotlight",
                ),
                Tab(
                    R.string.panel_bubbles,
                    "dotcircle",
                    "bubbleStyle",
                    "bubbleColors",
                    "bubbleColor",
                    "bubbleGlow",
                    "bubbleMosaic",
                    "bubbleMosaicBg",
                ),
            ),
    )

/** The settings a tab's row [key] sets. */
internal fun covers(key: String): List<String> =
    when (key) {
        "@place" -> listOf("searchBar")
        "@mode" -> listOf("nightMode", "nightStart", "nightEnd")
        "@panelsTheme" -> listOf("drawerTheme")
        "@accent" -> listOf("accent")
        "@markStyle" -> listOf("markStyle", "markPulse")
        "@markColor" -> listOf("markColor")
        "@markPlace" -> listOf("markX", "markY", "markSize")
        "@pack" -> listOf("iconPack", "themedIcons", "autogen")
        "@shape" -> listOf("shape", "reshape", "normalize", "iconShadow", "legacyIcons")
        "@badges" -> listOf("badges", "badgePos", "badgeShape", "badgeSize", "badgeColor", "glassBadge", "badgeRoll")
        "@nowCards" -> NOW_CARD_KEYS
        "@statusBar" -> listOf("statusBar", "darkStatusIcons", "hideClock")
        "@sounds" -> listOf("soundVolume") + SOUND_KEYS
        "@tabs", "@folders", "@hidden", "@colors" -> emptyList()
        else -> key.removePrefix("@").split('+')
    }

/** The window that sets [key], if one does. */
internal fun windowOf(key: String): String? =
    TABS.entries.firstOrNull { (_, tabs) -> tabs.any { t -> t.keys.any { key in covers(it) } } }?.key
