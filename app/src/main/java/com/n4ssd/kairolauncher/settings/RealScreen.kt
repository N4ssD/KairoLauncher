package com.n4ssd.kairolauncher.settings

import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.home.NowPanel
import com.n4ssd.kairolauncher.home.closeOverlay
import com.n4ssd.kairolauncher.home.openFolder
import com.n4ssd.kairolauncher.home.showNow

/**
 * The screen as it really is, under a settings window that goes out of the way. Home is right there, the window being
 * see-through; it opens its drawer, a folder or Radar when the window sets that one, and puts it away afterwards.
 */
internal class RealScreen(private val home: MainActivity, private val target: String) {
    private var close: (() -> Unit)? = null

    /** Has home open what the window sets, before it comes into sight. */
    fun show() {
        if (close != null || home.isDestroyed) return
        // What was just chosen, without waiting for home to get round to it.
        if (home.stale) {
            home.stale = false
            home.rebuild()
        }
        close = {}
        when (target) {
            PANEL_DRAWER ->
                if (home.drawerOrNull?.visible != true) {
                    home.drawer.openNow()
                    close = { home.drawerOrNull?.hide(animate = false) }
                }
            PANEL_FOLDER -> {
                val folders = home.items.filter { it.folder }
                (folders.firstOrNull { it.page == home.workspace.current } ?: folders.firstOrNull())?.let {
                    home.openFolder(it)
                    close = { home.closeOverlay(animate = false) }
                }
            }
            PANEL_NOW ->
                if (home.looks.on("nowPage")) {
                    home.showNow(slide = false)
                    (home.overlay?.view as? NowPanel)?.progress = 1f
                    close = { home.closeOverlay(animate = false) }
                }
        }
    }

    /** Home puts away what it opened: the window is back over it. */
    fun rest() {
        close?.invoke()
        close = null
    }
}
