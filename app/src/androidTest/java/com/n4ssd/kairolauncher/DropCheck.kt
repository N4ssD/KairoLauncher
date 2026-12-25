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

    private fun rowsNow(): String = ui {
        val p = panel() ?: return@ui "no window"
        val c = field(p, "controls") as? android.widget.ScrollView ?: return@ui "no controls"
        val rows = c.getChildAt(0) as ViewGroup
        val s = field(p, "sheet") as ViewGroup
        fun d(v: View) = "[top=${v.top} h=${v.height} ty=${v.translationY} a=${v.alpha} ta=${if (android.os.Build.VERSION.SDK_INT >= 29) v.transitionAlpha else 1f} vis=${v.visibility} laid=${v.isLaidOut}]"
        "sheet=${d(s)} footer=${d(s.getChildAt(1))} scroll=${d(c)} y=${c.scrollY} id=${System.identityHashCode(c)} rows=${d(rows)} pad=${rows.paddingTop} first=${(0 until minOf(3, rows.childCount)).joinToString { d(rows.getChildAt(it)) }}"
    } ?: "?"

    private fun watch(name: String, act: () -> Unit) {
        film("$name", 14) {
            act()
            for (i in 1..10) { sleep(900); note("$name $i: ${rowsNow()}") }
        }
        shot("$name-after")
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)
        inner(); sleep(9000); backHome(); cover(); sleep(9000); backHome()

        open(PANEL_DOCK)
        watch("dock-home-unfold") { inner() }
        watch("dock-home-fold") { cover() }
        close(R.string.cancel); backHome()

        val h = home()!!
        runOnMainSync { h.startActivity(Intent(h, SettingsActivity::class.java)) }
        sleep(10000)
        ui { page()!!.openPanel(PANEL_DOCK, null, page()) }
        sleep(9000)
        watch("dock-page-unfold") { inner() }
        watch("dock-page-fold") { cover() }
        close(R.string.cancel)
    }
}
