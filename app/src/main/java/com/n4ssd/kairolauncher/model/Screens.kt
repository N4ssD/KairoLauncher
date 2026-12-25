package com.n4ssd.kairolauncher.model

import android.content.Context

// Which screen home is drawn on. A foldable has two: the small cover screen (a phone's size) and the big inner one.
// Each keeps its own home layout and grid, so folding or unfolding never squeezes one layout onto the other screen.

/** Smallest width, in dp, from which a screen counts as the big inner one (Android's "medium" window size class). */
const val INNER_MIN_DP = 600

enum class Screen {
    /** A phone, or the cover screen of a foldable. Keeps the original `layout` and `looks` preferences. */
    COVER,
    /** The inner screen of a foldable (or a tablet). Keeps its own preferences, [INNER_LAYOUT] and [INNER_LOOKS]. */
    INNER,
}

/** Preference files of the inner screen: its home layout, and the grid settings it doesn't share with the cover. */
const val INNER_LAYOUT = "layout_inner"
const val INNER_LOOKS = "looks_inner"

/**
 * The screen for a smallest width of [smallestWidthDp]. The smallest side, not the current width: it stays the same when
 * the phone is rotated, and tells the two screens of a foldable apart (about 370 dp against 700 dp on a Galaxy Z Fold).
 * An unknown width (0) is the cover screen.
 */
fun screenFor(smallestWidthDp: Int) = if (smallestWidthDp >= INNER_MIN_DP) Screen.INNER else Screen.COVER

/** The screen this context is on; an activity's context follows the window it is shown in. */
fun Context.homeScreen() = screenFor(resources.configuration.smallestScreenWidthDp)

/**
 * The search bars, home's and the drawer's: each screen has its own, so one can show a bar the other doesn't. Unlike the
 * rest of [SCREEN_KEYS], a change on the cover never moves the inner screen's (see Looks.keepInner).
 */
val SEARCH_KEYS =
    setOf("searchBar", "searchStyle", "searchIcons", "searchBeam", "searchColor", "drawerSearch", "drawerBarStyle")

/**
 * The settings each screen has its own value of: the grid, the icons, the dock and the search bars. Everything else
 * (colours, gestures, the rest of the drawer and of search) is shared, so setting those up once is enough.
 */
val SCREEN_KEYS =
    SEARCH_KEYS + setOf(
        "cols",
        "dockPos",
        "rows",
        "subgrid",
        "iconSize",
        "pageMargin",
        "labelSize",
        "dockCols",
        "dockPages",
        "dockIconSize",
        // The mark sits where each screen has room for it.
        "markX",
        "markY",
        "markSize",
        // The look too, so the cover can stay plain and the inner screen lively: each starts from the cover's value.
        "shape",
        "iconShadow",
        "labelShadow",
        "folderBg",
        "bubbleStyle",
        "bubbleColors",
        "bubbleColor",
        "bubbleGlow",
        "bubbleMosaic",
        "bubbleMosaicBg",
        "iconAnim",
        "iconAnimTarget",
        "iconAnimPower",
        "touchAnim",
    )

/**
 * What the inner screen starts with where the user hasn't set a value: a bigger grid than the cover's, since the screen
 * is about twice as wide. Without these it would copy the cover's few, large cells.
 */
val INNER_DEFAULTS = mapOf("cols" to "8", "rows" to "7", "dockCols" to "7")
