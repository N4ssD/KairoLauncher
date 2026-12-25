package com.n4ssd.kairolauncher.icons

/** The sign each setting wears on its card: the sign, then the settings' keys that wear it. */
private val WORN =
    mapOf(
        "apps" to
            "iconAnimTarget nowApps",
        "apps_fine" to
            "drawerGridLand subgrid",
        "badge" to
            "badgePos badgeRoll",
        "bolt" to
            "chargeWave folderCloseSpeed iconAnimPower smoothHz titleExpandSpeed",
        "briefcase" to
            "nowPage",
        "carousel" to
            "dockPages folderScroll indicator pages scrollEffect swipeIndicator",
        "clock" to
            "hideClock nowBriefAlarm nowClock nowTime",
        "columns" to
            "cols dockCols drawerCols folderCols",
        "delete" to
            "removeDust",
        "dock" to
            "dock dockBehindNav dockPos",
        "dotcircle" to
            "bubbleGlow bubbleMosaic bubbleMosaicBg bubbleStyle tapWave",
        "download" to
            "autoAdd",
        "drop" to
            "dockAlpha drawerAlpha folderAlpha glassBadge nowAlpha toastGlass",
        "folder" to
            "folderWindow keepInAll",
        "folders" to
            "folders foldersFirst homeGroups",
        "frost" to
            "blur drawerFrost folderGlass",
        "full" to
            "folderFirstBig orientation screen",
        "gesture" to
            "folderSwipe g_swipeDown g_swipeUp homeButton longMenu",
        "half" to
            "barFade barFadeAlpha",
        "hand" to
            "dragZoom dropBuzz dropSettle glassTilt haptics pressFloat",
        "hide" to
            "hidden hiddenSearch",
        "homecheck" to
            "defaultPage folderKeepIcon homeFirst",
        "image" to
            "iconPack legacyIcons themedIcons wallpaperScroll",
        "info" to
            "titleExpand",
        "layers" to
            "markStyle dockOverlay folderPreview popupStyle",
        "letters" to
            "dockLabels drawerLabelSize drawerLabels folderLabelFont folderLabelSize folderNames " +
            "labelFont labelSize labels",
        "lines" to
            "labelLines",
        "link" to
            "popupShortcuts searchShortcuts",
        "lock" to
            "lockLayout",
        "moon" to
            "dockShadow drawerTheme iconShadow labelShadow nightMode nightStart",
        "next" to
            "nowMedia",
        "notifications" to
            "badges calendarSearch nowBriefNotifs popupNotifMax popupNotifications",
        "padding" to
            "markX dockPadding pageMargin widgetPadding",
        "palette" to
            "markColor accent badgeColor colors bubbleColor bubbleColors dockColor drawerStyle folderColor " +
            "folderIconColor folderLabelColor indicatorColor labelColor searchColor",
        "pause" to
            "folderCloseEnd",
        "person" to
            "contactSearch nowContacts",
        "pin" to
            "nowBriefEvents nowCalendar",
        "play" to
            "controlMotion drawerAnim folderClose iconAnim menuReveal screenWave touchAnim wiggle",
        "power" to
            "nowBriefBattery",
        "radar" to
            "spotlight",
        "recents" to
            "rememberPosition searchRecents",
        "refresh" to
            "dockInfinite drawerInfinite infiniteScroll resumeSettings",
        "resize" to
            "markSize badgeSize dockIconSize drawerIconSize folderIconSize iconSize",
        "return" to
            "closeAfterLaunch dockAfterLaunch undoBar",
        "rows_list" to
            "fastScroll nowBrief popupItems tabBar",
        "rows_stack" to
            "drawerRows folderRows rows",
        "search" to
            "drawerBarStyle drawerSearch searchBar searchBest searchEngine searchFilters searchIcons " +
            "searchStyle webSearch",
        "settings" to
            "searchSettings",
        "shape_card" to
            "dockBg nowStyle",
        "shape_disc" to
            "badgeShape folderBg folderRadius",
        "shape_rounded" to
            "autogen normalize reshape shape",
        "shield" to
            "darkStatusIcons",
        "sort" to
            "drawerSort frequent",
        "sparkle" to
            "markPulse liquid quickAnswers searchAnim searchBeam",
        "speaker" to
            "dropSound markSound soundVolume",
        "star" to
            "glanceStyle nowBriefSentence",
        "sun" to
            "nightEnd",
        "tabs" to
            "isolateTabs tabs",
        "vertical" to
            "markY fillFromBottom pullToSearch showKeyboard",
        "widgets" to
            "widgetOverlap widgetPopular widgetRadius",
        "window" to
            "dialogMorph folderClip statusBar",
    )

private val SIGN_OF = WORN.flatMap { (sign, keys) -> keys.split(' ').map { it to sign } }.toMap()

/** The sign for the setting [key]. */
fun settingSign(key: String): String = SIGN_OF[key] ?: "settings"
