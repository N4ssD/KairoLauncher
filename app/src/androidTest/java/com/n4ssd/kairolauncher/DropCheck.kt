package com.n4ssd.kairolauncher

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import com.n4ssd.kairolauncher.home.WELCOME
import com.n4ssd.kairolauncher.model.*
import com.n4ssd.kairolauncher.settings.*
import java.io.File

/** The search bars, screen by screen: changing one screen's leaves the other's alone. */
class DropCheck : Instrumentation() {
    private val log = ArrayList<String>()
    private var failed = 0
    private val out by lazy { File(targetContext.filesDir, "shots").apply { mkdirs() } }
    private val made = java.util.concurrent.CopyOnWriteArrayList<Activity>()

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun callActivityOnCreate(activity: Activity, icicle: Bundle?) {
        made += activity
        super.callActivityOnCreate(activity, icicle)
    }

    override fun onException(obj: Any?, e: Throwable): Boolean {
        note("CRASH $e\n${Log.getStackTraceString(e)}", false)
        return true
    }

    private fun note(s: String, ok: Boolean = true) {
        if (!ok) failed++
        val line = (if (ok) "ok   " else "FAIL ") + s
        log += line
        Log.i("FOLD", line)
        File(out, "report.txt").writeText("failed=$failed\n" + log.joinToString("\n"))
    }

    private fun sleep(ms: Long) = SystemClock.sleep(ms)

    private fun sh(c: String) =
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(c)).use { String(it.readBytes()) }

    private fun <T> ui(f: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return f()
        var r: T? = null
        runOnMainSync {
            try {
                r = f()
            } catch (e: Throwable) {
                note("threw $e\n${Log.getStackTraceString(e)}", false)
            }
        }
        return r
    }

    private fun shot(name: String) {
        val b = uiAutomation.takeScreenshot() ?: return
        val s = 780f / maxOf(b.width, b.height)
        val small = Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        File(out, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private fun bytes(c: String) = ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(c)).use { it.readBytes() }

    /** A film of what [act] shows, [seconds] long, to be looked at picture by picture. */
    private fun film(name: String, seconds: Int, act: () -> Unit) {
        val rec = uiAutomation.executeShellCommand("screenrecord --time-limit $seconds --bit-rate 6000000 /sdcard/$name.mp4")
        sleep(1200)
        act()
        ParcelFileDescriptor.AutoCloseInputStream(rec).use { it.readBytes() }
        sleep(500)
        File(out, "$name.mp4").writeBytes(bytes("cat /sdcard/$name.mp4"))
    }

    private fun cover() { sh("wm size 720x1560"); sh("wm density 280") }
    private fun inner() { sh("wm size 1400x1560"); sh("wm density 320") }

    private fun home() = MainActivity.running?.get()
    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun panel() = made.filterIsInstance<PanelActivity>().lastOrNull { !it.isDestroyed && !it.isFinishing }
    private fun all() = panel()?.let { views(it.window.decorView) }.orEmpty()

    private fun field(o: Any, name: String): Any? =
        generateSequence<Class<*>>(o.javaClass) { it.superclass }
            .firstNotNullOf { c -> c.declaredFields.firstOrNull { it.name == name } }
            .apply { isAccessible = true }
            .get(o)

    private fun at(v: View?): Pair<Int, Int>? = v?.let { val a = IntArray(2); it.getLocationOnScreen(a); (a[0] + it.width / 2) to (a[1] + it.height / 2) }

    /** A touch injected as a finger's. */
    private fun touch(x: Int, y: Int) {
        val down = SystemClock.uptimeMillis()
        for ((action, at) in listOf(android.view.MotionEvent.ACTION_DOWN to down, android.view.MotionEvent.ACTION_UP to down + 40)) {
            val e = android.view.MotionEvent.obtain(down, at, action, x.toFloat(), y.toFloat(), 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            uiAutomation.injectInputEvent(e, true)
            e.recycle()
        }
    }

    private fun tap(p: Pair<Int, Int>?, what: String) {
        if (p == null) return note("nothing to tap: $what", false)
        touch(p.first, p.second)
    }

    // The app speaks its own language: its windows' words, not the test's.
    private fun text(s: Int) = (panel() ?: home())!!.getString(s)
    private fun labelled(s: Int) = ui { at(all().lastOrNull { it is TextView && it.isShown && it.text.toString() == text(s) }) }
    private fun described(s: Int) = ui { at(all().lastOrNull { it.isShown && it.contentDescription == text(s) }) }

    private fun open(target: String) {
        val h = home()!!
        runOnMainSync { h.startActivity(Intent(h, PanelActivity::class.java).putExtra("target", target)) }
        sleep(9000)
        note("window $target open", panel() != null)
    }

    private fun close(how: Int) {
        tap(described(how), "close")
        sleep(7000)
        note("window closed", panel() == null)
    }

    /** The home search bar's top on screen, or null when home shows none. */
    private fun homeBar(): Int? = ui {
        val h = home() ?: return@ui null
        val word = views(h.window.decorView).firstOrNull { it is TextView && it.isShown && it.text.toString() == barWord }
        word?.let { at(it)!!.second }
    }

    private val barWord by lazy { text(R.string.search) }

    private fun value(screen: Screen, key: String) = Looks(targetContext, screen).str(key)

    private fun backHome() { sh("input keyevent KEYCODE_HOME"); sleep(6000) }

    private fun drawerBarShown(): Boolean? = ui {
        val d = home()?.drawerOrNull ?: return@ui null
        val bar = field(d, "searchBar") as View
        bar.isShown && bar.alpha > 0.5f
    }

    private fun openDrawer() {
        val y = if (home()!!.store.screen == Screen.INNER) 900 else 900
        sh("input swipe 360 $y 360 250 200"); sleep(9000)
    }

    override fun onStart() {
        try { run() } catch (e: Throwable) { note("test stopped: $e\n${Log.getStackTraceString(e)}", false) }
        cover(); sh("wm size reset"); sh("wm density reset")
        note("END")
        finish(Activity.RESULT_OK, Bundle())
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)
        note("words of the bar: '$barWord'")
        note("start, outer: bar at ${homeBar()}, inner holds nothing of its own: ${!targetContext.getSharedPreferences(INNER_LOOKS, 0).contains("searchBar")}", homeBar() != null)
        shot("01-outer-start")

        // Outer: the bar switched off in its window, and kept.
        open(PANEL_SEARCH)
        shot("02-outer-window")
        tap(labelled(R.string.panel_show_bar), "show bar"); sleep(3000)
        film("outer-off-ok", 9) { tap(described(R.string.ok), "ok") }
        sleep(5000); backHome()
        note("outer switched off: outer=${value(Screen.COVER, "searchBar")} inner=${value(Screen.INNER, "searchBar")}", value(Screen.COVER, "searchBar") == "off" && value(Screen.INNER, "searchBar") == "dockBelow")
        note("outer home has no bar: ${homeBar()}", homeBar() == null)
        shot("03-outer-off")

        // Unfolded: the inner screen still has its bar, and changes it alone.
        film("unfold", 9) { inner() }
        sleep(8000); backHome()
        note("inner home: ${home()?.store?.screen}, bar at ${homeBar()}", home()?.store?.screen == Screen.INNER && homeBar() != null)
        shot("04-inner-start")
        val low = homeBar() ?: 0
        open(PANEL_SEARCH)
        tap(labelled(R.string.searchBar_top), "top"); sleep(3000)
        shot("05-inner-window")
        close(R.string.ok); backHome()
        note("inner moved to top: inner=${value(Screen.INNER, "searchBar")} outer=${value(Screen.COVER, "searchBar")}", value(Screen.INNER, "searchBar") == "top" && value(Screen.COVER, "searchBar") == "off")
        note("inner bar now higher: ${homeBar()} (was $low)", (homeBar() ?: 9999) < low)
        shot("06-inner-top")

        // Shape tried on the inner screen, then ✕: back on the inner one, the outer never touched.
        open(PANEL_SEARCH)
        tap(described(R.string.panel_shape) ?: labelled(R.string.panel_shape), "shape tab"); sleep(3000)
        tap(labelled(R.string.searchStyle_rect), "rect"); sleep(3000)
        note("inner shape tried: inner=${value(Screen.INNER, "searchStyle")} outer=${value(Screen.COVER, "searchStyle")}", value(Screen.INNER, "searchStyle") == "rect" && value(Screen.COVER, "searchStyle") == "pill")
        close(R.string.cancel); backHome()
        note("✕ on inner: inner=${value(Screen.INNER, "searchStyle")} outer=${value(Screen.COVER, "searchStyle")}", value(Screen.INNER, "searchStyle") == "pill" && value(Screen.COVER, "searchStyle") == "pill")

        // Folded again: still no bar; put back on, the inner one stays at the top.
        film("fold", 9) { cover() }
        sleep(8000); backHome()
        note("outer home still has no bar: ${homeBar()}", homeBar() == null)
        open(PANEL_SEARCH)
        tap(labelled(R.string.panel_show_bar), "show bar"); sleep(3000)
        close(R.string.ok); backHome()
        note("outer back on: outer=${value(Screen.COVER, "searchBar")} inner=${value(Screen.INNER, "searchBar")}", value(Screen.COVER, "searchBar") != "off" && value(Screen.INNER, "searchBar") == "top")
        note("outer bar shown: ${homeBar()}", homeBar() != null)

        // The window left open while unfolding and folding: it shows each screen's own bar, changing nothing.
        open(PANEL_SEARCH)
        val before = listOf(value(Screen.COVER, "searchBar"), value(Screen.INNER, "searchBar"))
        film("window-unfold", 9) { inner() }
        sleep(8000)
        shot("07-window-inner")
        film("window-fold", 9) { cover() }
        sleep(8000)
        shot("08-window-outer")
        note("window kept through both: ${panel() != null}", panel() != null)
        close(R.string.cancel); backHome()
        val after = listOf(value(Screen.COVER, "searchBar"), value(Screen.INNER, "searchBar"))
        note("folding changed nothing: $before -> $after", before == after)

        // The drawer's bar: off on the outer screen only.
        open(PANEL_DRAWER)
        tap(described(R.string.panel_find) ?: labelled(R.string.panel_find), "search tab"); sleep(3000)
        tap(labelled(R.string.searchBar_off), "drawer bar off"); sleep(3000)
        shot("09-drawer-window")
        close(R.string.ok); backHome()
        note("drawer bar off outside: outer=${value(Screen.COVER, "drawerSearch")} inner=${value(Screen.INNER, "drawerSearch")}", value(Screen.COVER, "drawerSearch") == "off" && value(Screen.INNER, "drawerSearch") == "style")
        film("outer-drawer", 9) { sh("input swipe 360 900 360 250 200") }
        sleep(6000)
        note("outer drawer bar shown: ${drawerBarShown()}", drawerBarShown() == false)
        shot("10-outer-drawer")
        backHome()
        inner(); sleep(8000); backHome()
        film("inner-drawer", 9) { sh("input swipe 700 1100 700 300 200") }
        sleep(6000)
        note("inner drawer bar shown: ${drawerBarShown()}", drawerBarShown() == true)
        shot("11-inner-drawer")
        backHome()

        // A backup taken now holds both.
        val saved = ui { home()!!.store.export() }!!
        val json = org.json.JSONObject(saved)
        val own = json.optJSONObject("innerScreen")?.optJSONObject("settings")
        note("backup: outer=${json.getJSONObject("settings").optString("searchBar")} inner=${own?.optString("searchBar")}", own?.optString("searchBar") == "top")
        ui { home()!!.store.import(saved) }
        sleep(2000)
        note("after restore: outer=${value(Screen.COVER, "searchBar")}/${value(Screen.COVER, "drawerSearch")} inner=${value(Screen.INNER, "searchBar")}/${value(Screen.INNER, "drawerSearch")}",
            value(Screen.COVER, "searchBar") != "off" && value(Screen.COVER, "drawerSearch") == "off" && value(Screen.INNER, "searchBar") == "top" && value(Screen.INNER, "drawerSearch") == "style")
    }
}
