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

/** The bar's place kept, the screens independent, and a window that stays in place across folds. */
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

    private fun cover() { sh("wm density 320"); sh("wm size 824x1784") }
    private fun inner() { sh("wm size 1400x1560") }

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

    private fun cv(k: String) = value(Screen.COVER, k)
    private fun iv(k: String) = value(Screen.INNER, k)
    private fun was(screen: Screen) = Looks(targetContext, screen).raw("searchBarWas")

    private fun page() = made.filterIsInstance<SettingsActivity>().lastOrNull { it !is PanelActivity && !it.isDestroyed && !it.isFinishing }

    private fun folds(name: String) {
        film("$name-unfold", 9) { inner() }
        sleep(8000)
        shot("$name-inner")
        film("$name-fold", 9) { cover() }
        sleep(8000)
        shot("$name-outer")
    }

    private fun sizes(): String = ui {
        val p = panel() ?: return@ui "no window"
        val s = field(p, "sheet") as View
        "height=${s.height} min=${s.minimumHeight} ty=${s.translationY} alpha=${(s as ViewGroup).getChildAt(1).alpha}"
    } ?: "?"

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)

        // 2. The bar comes back where it was, after the window was closed.
        for (place in listOf("dockBelow", "top")) {
            val name = if (place == "top") R.string.searchBar_top else R.string.searchBar_dockbelow
            open(PANEL_SEARCH)
            tap(labelled(name), place); sleep(3000)
            tap(labelled(R.string.panel_show_bar), "off"); sleep(3000)
            close(R.string.ok); backHome()
            note("off from $place: bar=${cv("searchBar")} was=${was(Screen.COVER)}", cv("searchBar") == "off" && was(Screen.COVER) == place)
            open(PANEL_SEARCH)
            tap(labelled(R.string.panel_show_bar), "on"); sleep(3000)
            close(R.string.ok); backHome()
            note("on again: ${cv("searchBar")} (expected $place)", cv("searchBar") == place)
        }
        // ✕ puts back the place noted before the window too.
        open(PANEL_SEARCH)
        tap(labelled(R.string.panel_show_bar), "off"); sleep(3000)
        close(R.string.ok); backHome()
        open(PANEL_SEARCH)
        tap(labelled(R.string.panel_show_bar), "on"); sleep(3000)
        tap(labelled(R.string.searchBar_bottom), "bottom"); sleep(3000)
        tap(labelled(R.string.panel_show_bar), "off"); sleep(3000)
        close(R.string.cancel); backHome()
        note("✕: bar=${cv("searchBar")} was=${was(Screen.COVER)}", cv("searchBar") == "off" && was(Screen.COVER) == "top")
        open(PANEL_SEARCH)
        tap(labelled(R.string.panel_show_bar), "on"); sleep(3000)
        close(R.string.ok); backHome()
        note("after ✕, on again: ${cv("searchBar")}", cv("searchBar") == "top")

        // 3. A change on one screen never moves the other's.
        val keys = listOf("shape", "iconSize", "labelSize", "dockPos", "bubbleStyle", "iconAnim", "cols", "rows", "dockCols", "pageMargin")
        val innerWas = keys.associateWith { iv(it) }
        for (k in keys) {
            val c = LOOKS_BY_KEY.getValue(k)
            Looks(targetContext, Screen.COVER)[k] = c.values.first { it != cv(k) && it != innerWas[k] }
        }
        val moved = keys.filter { iv(it) != innerWas[it] }
        note("outer changed ${keys.size} settings, inner moved: $moved", moved.isEmpty())
        val outerWas = keys.associateWith { cv(it) }
        for (k in keys) {
            val c = LOOKS_BY_KEY.getValue(k)
            Looks(targetContext, Screen.INNER)[k] = c.values.last { it != iv(k) && it != outerWas[k] }
        }
        val back = keys.filter { cv(it) != outerWas[it] }
        note("inner changed them, outer moved: $back", back.isEmpty())
        // Back to the defaults for the films.
        for (k in keys) {
            Looks(targetContext, Screen.COVER)[k] = LOOKS_BY_KEY.getValue(k).default
            Looks(targetContext, Screen.INNER)[k] = INNER_DEFAULTS[k] ?: LOOKS_BY_KEY.getValue(k).default
        }
        // The inner bar's own memory.
        Looks(targetContext, Screen.INNER)["searchBar"] = "off"
        note("inner off: was=${was(Screen.INNER)} outer=${cv("searchBar")}", cv("searchBar") == "top" && was(Screen.INNER) != null)
        Looks(targetContext, Screen.INNER)["searchBar"] = was(Screen.INNER)!!

        // The inner screen has its own home once it has been shown, as on the phone.
        inner(); sleep(9000); backHome(); cover(); sleep(9000); backHome()
        // A backup holds both, with the places noted.
        val saved = ui { home()!!.store.export() }!!
        val json = org.json.JSONObject(saved)
        val own = json.optJSONObject("innerScreen")?.optJSONObject("settings")
        note("backup: outer was=${json.getJSONObject("settings").optString("searchBarWas")} inner was=${own?.optString("searchBarWas")}",
            json.getJSONObject("settings").optString("searchBarWas") == was(Screen.COVER) && (own == null || own.optString("searchBarWas") == was(Screen.INNER)))
        val both = listOf(cv("searchBar"), was(Screen.COVER), iv("searchBar"), was(Screen.INNER), cv("shape"), iv("shape"))
        ui { home()!!.store.import(saved) }
        sleep(2000)
        val again = listOf(cv("searchBar"), was(Screen.COVER), iv("searchBar"), was(Screen.INNER), cv("shape"), iv("shape"))
        note("after restore: $again (was $both)", again == both)
        ui { home()!!.recreate() }
        sleep(8000); backHome()

        // 1. A window over home across folds.
        open(PANEL_SEARCH)
        note("window: ${sizes()}")
        val first = panel()
        folds("a-home")
        note("after folds: ${sizes()}", panel() != null)
        note("the same window all along, never made again", panel() === first)
        // It still answers after the folds, and ✕ still knows what was there.
        tap(labelled(R.string.panel_show_bar), "off"); sleep(3000)
        note("switch answers after folds: ${cv("searchBar")}", cv("searchBar") == "off")
        tap(labelled(R.string.panel_show_bar), "on"); sleep(3000)
        note("and back: ${cv("searchBar")}", cv("searchBar") == "top")
        // Changed on the inner screen, then folded: each screen keeps its own.
        inner(); sleep(12000)
        shot("a2-inner")
        tap(labelled(R.string.panel_show_bar), "off inner"); sleep(3000)
        note("inner off: ${iv("searchBar")}, outer ${cv("searchBar")}", iv("searchBar") == "off" && cv("searchBar") == "top")
        tap(labelled(R.string.panel_show_bar), "on inner"); sleep(3000)
        cover(); sleep(12000)
        shot("a2-outer")
        note("outer after all that: ${sizes()}", panel() === first && cv("searchBar") == "top")
        // Folded twice in a hurry.
        inner(); sleep(400); cover(); sleep(400); inner(); sleep(15000)
        shot("a3-hurry")
        note("after a hurried fold: ${sizes()}", panel() === first)
        cover(); sleep(12000)
        tap(described(R.string.ok), "ok"); sleep(7000)
        note("✓ after folds closes it", panel() == null)
        backHome()

        // A short window.
        open(PANEL_SOUND)
        note("short window: ${sizes()}")
        folds("b-short")
        note("short after folds: ${sizes()}", panel() != null)
        close(R.string.cancel); backHome()

        // A window over a settings page.
        val h = home()!!
        runOnMainSync { h.startActivity(Intent(h, SettingsActivity::class.java)) }
        sleep(10000)
        note("settings open", page() != null)
        folds("c-page")
        ui { page()!!.openPanel(PANEL_DOCK, null, page()) }
        sleep(9000)
        note("window over settings", panel() != null)
        folds("d-over")
        note("over settings after folds: ${sizes()}", panel() != null)
        close(R.string.cancel)
        shot("d-closed")
        note("settings page still there", page() != null)
        backHome()

        // Stepped aside for the real screen: it comes back rising.
        open(PANEL_SEARCH)
        ui { (field(panel()!!, "eye") as View).performClick() }
        sleep(5000)
        folds("e-eye")
        note("after folds with the eye: ${sizes()}", panel() != null)
        close(R.string.cancel); backHome()

        // Edit mode across folds.
        ui { home()!!.homeMenus.homeOverview() }
        sleep(8000)
        folds("f-edit")
        note("still editing: ${ui { home()!!.drag.homeState }}", ui { home()!!.drag.homeState.name } == "OVERVIEW")
    }
}
