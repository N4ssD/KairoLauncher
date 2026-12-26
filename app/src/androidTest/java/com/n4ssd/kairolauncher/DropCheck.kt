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

/** The status bar row and window, and the backup page, in the new style. */
class DropCheck : Instrumentation() {
    private val log = ArrayList<String>()
    private var failed = 0
    private val out by lazy { File(targetContext.filesDir, "shots").apply { mkdirs() } }
    private val made = java.util.concurrent.CopyOnWriteArrayList<Activity>()

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        Log.i("FOLD", "ok   test created")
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

    private fun backHome() { sh("input keyevent KEYCODE_HOME"); sleep(6000) }
    private fun page() = made.filterIsInstance<SettingsActivity>().lastOrNull { it !is PanelActivity && !it.isDestroyed && !it.isFinishing }
    private fun pageViews() = page()?.let { views(it.window.decorView) }.orEmpty()
    private fun signs(vs: List<View>) = vs.filterIsInstance<android.widget.ImageView>().filter { it.drawable is com.n4ssd.kairolauncher.icons.LiveSign && it.isShown }
    private fun rowTitled(vs: List<View>, title: String): View? =
        vs.filterIsInstance<TextView>().firstOrNull { it.isShown && it.text.toString() == title }?.let { t ->
            generateSequence(t as View) { it.parent as? View }.firstOrNull { it.hasOnClickListeners() }
        }
    private fun top() = sh("dumpsys activity activities").lineSequence().firstOrNull { "ResumedActivity" in it }?.trim().orEmpty()
    private fun pinState() = (targetContext.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).lockTaskModeState
    private fun alive() = made.count { !it.isDestroyed }

    private fun clickNode(words: List<String>): Boolean {
        val roots = uiAutomation.windows.mapNotNull { it.root } + listOfNotNull(uiAutomation.rootInActiveWindow)
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo): Boolean {
            val t = n.text?.toString().orEmpty()
            if (n.isClickable && words.any { it.equals(t, true) }) return n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            return (0 until n.childCount).any { i -> n.getChild(i)?.let(::walk) == true }
        }
        return roots.any(::walk)
    }

    private fun press(v: View?, what: String) = tap(ui { at(v) }, what)

    override fun onStart() {
        note("test thread started")
        try { run() } catch (e: Throwable) { note("test stopped: $e\n${Log.getStackTraceString(e)}", false) }
        cover(); sh("wm size reset"); sh("wm density reset")
        note("END")
        finish(Activity.RESULT_OK, Bundle())
    }

    private fun openPage(name: String) {
        val h = home()!!
        runOnMainSync { h.startActivity(Intent(h, SettingsActivity::class.java).putExtra("page", name)) }
        sleep(10000)
    }

    private fun set(key: String) = ui { home()!!.looks.str(key) }
    private fun eyes() = ui { all().count { it.isShown && it.contentDescription == panel()!!.getString(R.string.panel_see) } } ?: -1
    private fun picture() = ui { all().firstOrNull { it.javaClass.simpleName == "PanelPreview" && it.isShown } }

    private fun statusWindow(tag: String, filmed: Boolean) {
        openPage(HOME)
        shot("$tag-a-home-page")
        val title = ui { page()!!.getString(R.string.sec_status) }!!
        val row = ui { rowTitled(pageViews(), title) }
        note("$tag: status row found", row != null)
        note("$tag: status row wears a living bubble", ui { row != null && signs(views(row)).isNotEmpty() } == true)
        if (filmed) film("$tag-b-open", 7) { press(row, "status row") } else press(row, "status row")
        sleep(5000); shot("$tag-b-window")
        note("$tag: window open", panel() != null)
        if (panel() == null) return
        note("$tag: no eye on this window: ${eyes()}", eyes() == 0)
        val before = listOf(set("statusBar"), set("darkStatusIcons"))
        val bar = ui { panel()!!.getString(R.string.status_bar_wall_dark); choiceOf("statusBar")!! }!!
        val icons = ui { choiceOf("darkStatusIcons")!! }!!
        val barNames = ui { bar.values.indices.map { panel()!!.choiceName(bar, it) } }!!
        val inkNames = ui { icons.values.indices.map { panel()!!.choiceName(icons, it) } }!!
        note("$tag: choices $barNames $inkNames")
        fun choose(word: String, what: String) { tap(labelled2(word), what); sleep(2200) }
        val places = java.util.TreeSet<Int>()
        fun place() { labelled2(inkNames[0])?.let { places += it.second } }
        place()
        val picks = {
            for (i in listOf(1, 2, 0)) { choose(barNames[i], "bar ${barNames[i]}"); place(); shot("$tag-c-bar-${bar.values[i]}"); note("$tag: bar is ${set("statusBar")}", set("statusBar") == bar.values[i]) }
            for (i in listOf(2, 1, 0)) { choose(inkNames[i], "ink ${inkNames[i]}"); place(); shot("$tag-d-ink-${icons.values[i]}"); note("$tag: ink is ${set("darkStatusIcons")}", set("darkStatusIcons") == icons.values[i]) }
        }
        if (filmed) film("$tag-c-choices", 24) { picks() } else picks()
        // Soon after leaving "solid", no trace of the painted bar is left.
        choose(barNames[2], "solid"); choose(barNames[0], "show"); sleep(1500); shot("$tag-d-clean")
        // A tap on the picture tries the other wallpaper, and must not drag the window.
        val pic = ui { picture() }
        note("$tag: picture found", pic != null)
        if (filmed) film("$tag-e-tap", 7) { press(pic, "picture"); sleep(1800); press(pic, "picture again") } else press(pic, "picture")
        sleep(1500); shot("$tag-e-tapped")
        note("$tag: still open after taps on the picture", panel() != null)
        choose(barNames[3], "hide"); place(); shot("$tag-f-hidden")
        note("$tag: nothing moves in the window from one choice to another: $places", places.size == 1)
        note("$tag: bar hidden", set("statusBar") == "hide")
        choose(inkNames[1], "ink while hidden")
        note("$tag: icons choice is off while hidden", set("darkStatusIcons") == before[1])
        // Back undoes, as everywhere.
        sh("input keyevent KEYCODE_BACK"); sleep(8000); shot("$tag-g-back")
        note("$tag: back restores $before", listOf(set("statusBar"), set("darkStatusIcons")) == before)
        // And the tick keeps.
        press(ui { rowTitled(pageViews(), title) }, "status row again"); sleep(6000)
        choose(barNames[1], "shadow")
        press(ui { all().lastOrNull { it.isShown && it.contentDescription == panel()!!.getString(R.string.ok) } }, "tick")
        sleep(8000); shot("$tag-h-kept")
        note("$tag: tick keeps shadow: ${set("statusBar")}", set("statusBar") == "shadow")
        note("$tag: row sums up the window", ui { rowTitled(pageViews(), title) != null } == true)
        sh("input keyevent KEYCODE_BACK"); sleep(6000)
        backHome()
    }

    private fun labelled2(word: String) = ui { at(all().lastOrNull { it is TextView && it.isShown && it.text.toString() == word }) }

    private fun backupScreen(tag: String, filmed: Boolean) {
        openPage(BACKUP)
        shot("$tag-i-backup")
        val rows = ui { signs(pageViews()).size } ?: 0
        note("$tag: living bubbles on the backup page: $rows", rows >= 5)
        val scroll = ui { field(page()!!, "scroll") as android.widget.ScrollView }!!
        ui { scroll.scrollTo(0, 5000) }; sleep(2500); shot("$tag-i-backup-bottom")
        ui { scroll.scrollTo(0, 0) }; sleep(2000)
        for ((n, title) in listOf(R.string.backup_daily_title, R.string.backup_folder_title, R.string.backup_to_file, R.string.reset_defaults).withIndex()) {
            val name = ui { page()!!.getString(title) }!!
            ui { rowTitled(pageViews(), name)?.let { it.requestRectangleOnScreen(android.graphics.Rect(0, 0, it.width, it.height), true) } }
            sleep(1500)
            val row = ui { rowTitled(pageViews(), name) }
            if (filmed && n == 2) film("$tag-j-save", 7) { press(row, name) } else press(row, name)
            sleep(3500); shot("$tag-j-$n")
            sh("input keyevent KEYCODE_BACK"); sleep(4000)
        }
        shot("$tag-k-after")
        note("$tag: still on the backup page", ui { field(page()!!, "page") } == BACKUP)
        backHome()
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)
        inner(); sleep(9000); backHome(); cover(); sleep(9000); backHome()
        statusWindow("cover", true)
        backupScreen("cover", true)
        inner(); sleep(9000)
        statusWindow("inner", false)
        backupScreen("inner", false)
    }
}
