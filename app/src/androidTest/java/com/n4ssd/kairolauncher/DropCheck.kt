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

    private fun window() = ui { page()?.dialogs?.lastOrNull { it.isShowing } }
    private fun inWindow() = window()?.let { d -> ui { views(d.window!!.decorView) } }.orEmpty()
    private fun word(s: Int) = ui { page()!!.getString(s) }!!
    private fun inWin(f: (View) -> Boolean) = ui { at(inWindow().lastOrNull { it.isShown && f(it) }) }
    private fun tick() = inWin { it.contentDescription == word(R.string.ok) }
    private fun sheetsUp() = ui { page()!!.dialogs.count { it.isShowing } } ?: -1

    /** Nothing written in the window is cut: every word has its full height inside each box that holds it. */
    private fun uncut(tag: String) {
        val bad = ui {
            val root = window()?.window?.decorView ?: return@ui listOf("no window")
            views(root).filterIsInstance<TextView>().filter { it.isShown && it.text.isNotEmpty() }.mapNotNull { t ->
                val need = (t.layout?.height ?: 0) + t.paddingTop + t.paddingBottom
                var short = t.height < need
                var v: View = t
                var y = 0
                while (v !== root) {
                    val p = v.parent as? View ?: break
                    y += v.top
                    if (p is android.widget.ScrollView) break
                    if (y + t.height > p.height) short = true
                    v = p
                }
                if (short) "${t.text}" else null
            }
        }.orEmpty()
        note("$tag: nothing cut: $bad", bad.isEmpty())
    }

    private fun words() = ui { inWindow().filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() }.filter { it.isNotEmpty() } }.orEmpty()

    private fun openWindow(title: Int, tag: String) {
        val name = word(title)
        ui { rowTitled(pageViews(), name)?.let { it.requestRectangleOnScreen(android.graphics.Rect(0, 0, it.width, it.height), true) } }
        sleep(1500)
        press(ui { rowTitled(pageViews(), name) }, "$tag row $name")
        sleep(3500)
    }

    private fun look(tag: String, title: Int, filmed: Boolean) {
        openPage(BACKUP)
        val name = word(title)
        ui { rowTitled(pageViews(), name)?.let { it.requestRectangleOnScreen(android.graphics.Rect(0, 0, it.width, it.height), true) } }
        sleep(1500)
        val open = { press(ui { rowTitled(pageViews(), name) }, "$tag row") }
        if (filmed) film("$tag-open", 6) { open() } else open()
        sleep(3500); shot("$tag")
        note("$tag: window open", window() != null)
        if (window() == null) return backHome()
        note("$tag: words ${words()}")
        uncut(tag)
        val v = inWindow()
        note("$tag: no pin, no Done button", ui { v.none { it is android.widget.Button && it.isShown && it.text.isNotEmpty() } } == true)
        val bubbles = ui { signs(v).size } ?: 0
        note("$tag: living bubbles: $bubbles", bubbles >= 1)
        note("$tag: one tick", tick() != null)
        if (filmed) film("$tag-tick", 6) { tap(tick(), "tick") } else tap(tick(), "tick")
        sleep(2500)
        note("$tag: tick closes: ${sheetsUp()}", sheetsUp() == 0)
        shot("$tag-closed")
        openWindow(title, tag)
        sh("input keyevent KEYCODE_BACK"); sleep(3000)
        note("$tag: back closes: ${sheetsUp()}", sheetsUp() == 0)
        // Pulled down by its title, as the other sheets.
        openWindow(title, tag)
        val head = inWin { it is TextView && it.text.toString() == name }
        if (head != null) sh("input swipe ${head.first} ${head.second} ${head.first} ${head.second + 900} 250")
        sleep(3000)
        note("$tag: a pull down closes: ${sheetsUp()}", sheetsUp() == 0)
        backHome()
    }

    /** What each row of a window leads to. */
    private fun rowsLead(tag: String, title: Int, row: Int, what: String) {
        openPage(BACKUP); openWindow(title, tag)
        val label = word(row)
        tap(inWin { it is TextView && it.text.toString() == label }, label)
        sleep(6000); shot("$tag-$what")
        note("$tag: $label leads on: ${top().substringAfterLast(' ').take(90)} windows ${sheetsUp()}", "SettingsActivity" !in top())
        sh("input keyevent KEYCODE_BACK"); sleep(5000)
        if ("SettingsActivity" !in top()) { sh("input keyevent KEYCODE_BACK"); sleep(5000) }
        note("$tag: comes back to the page with no window left: ${sheetsUp()}", sheetsUp() == 0)
        backHome()
    }

    private fun copies() {
        val layout = File(targetContext.filesDir, "seed.json")
        for ((i, n) in listOf("auto-backup.json", "auto-backup-2.json", "auto-backup-3.json").withIndex()) {
            val f = File(targetContext.filesDir, n)
            if (!f.exists()) f.writeText("{}")
            f.setLastModified(System.currentTimeMillis() - i * 86_400_000L)
        }
        layout.delete()
    }

    private fun folder(name: String?, saved: Long) {
        val e = targetContext.getSharedPreferences("data", 0).edit()
        if (name == null) e.remove(BACKUP_FOLDER).remove(BACKUP_FOLDER_NAME).remove(BACKUP_FOLDER_SAVED)
        else e.putString(BACKUP_FOLDER, "content://com.example/tree/x").putString(BACKUP_FOLDER_NAME, name).putString(BACKUP_FOLDER_SAVED, saved.toString())
        e.commit()
    }

    private fun states(tag: String) {
        copies()
        look("$tag-daily-full", R.string.backup_daily_title, false)
        // The green pill of a copy asks before anything.
        openPage(BACKUP); openWindow(R.string.backup_daily_title, tag)
        val restore = word(R.string.restore)
        tap(ui { at(inWindow().firstOrNull { it is TextView && it.isShown && it.text.toString() == restore }) }, restore)
        sleep(3000); shot("$tag-daily-confirm")
        note("$tag: restoring asks first: ${sheetsUp()}", sheetsUp() == 2)
        sh("input keyevent KEYCODE_BACK"); sleep(3000)
        note("$tag: refused, the window stays: ${sheetsUp()}", sheetsUp() == 1)
        backHome()
        for ((n, pair) in listOf("Sauvegardes Kairo du telephone" to System.currentTimeMillis(), "Sauvegardes" to -1L, "Sauvegardes" to 0L).withIndex()) {
            folder(pair.first, pair.second)
            openPage(BACKUP); openWindow(R.string.backup_folder_title, tag); shot("$tag-folder-state$n")
            note("$tag: folder state $n words ${words()}")
            uncut("$tag folder state $n")
            sh("input keyevent KEYCODE_BACK"); sleep(3000); backHome()
        }
        // Stopping the copy, then the window starts again from "none".
        openPage(BACKUP); openWindow(R.string.backup_folder_title, tag)
        val stop = word(R.string.backup_folder_stop_title)
        tap(inWin { it is TextView && it.text.toString() == stop }, stop)
        sleep(4000); shot("$tag-folder-stopped")
        note("$tag: stop closes and forgets the folder: ${sheetsUp()}", sheetsUp() == 0 && targetContext.getSharedPreferences("data", 0).getString(BACKUP_FOLDER, null) == null)
        backHome()
        folder(null, 0)
    }

    private fun drag(x: Int, y0: Int, y1: Int, what: String) {
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, y: Int) {
            val e = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            val ok = uiAutomation.injectInputEvent(e, true)
            if (!ok) note("$what: event $action at $y refused")
            e.recycle()
        }
        send(android.view.MotionEvent.ACTION_DOWN, y0)
        val seen = ArrayList<Int>()
        for (i in 1..12) {
            sleep(16)
            send(android.view.MotionEvent.ACTION_MOVE, y0 + (y1 - y0) * i / 12)
            seen += ui { window()?.window?.decorView?.translationY?.toInt() ?: -1 } ?: -2
        }
        send(android.view.MotionEvent.ACTION_UP, y1)
        note("$what: from $y0 to $y1, window followed $seen")
    }

    private fun tour(tag: String, filmed: Boolean) {
        for ((n, t) in listOf(R.string.backup_daily_title, R.string.backup_folder_title, R.string.backup_to_file).withIndex()) {
            openPage(BACKUP)
            if (filmed && n == 0) film("$tag-open", 6) { openWindow(t, tag) } else openWindow(t, tag)
            shot("$tag-$n"); uncut("$tag $n")
            val name = word(t)
            val head = inWin { it is TextView && it.text.toString() == name }!!
            val screenH = ui { page()!!.window.decorView.height }!!
            drag(head.first, head.second, minOf(screenH - 60, head.second + 500), "$tag $name pulled")
            sleep(2500)
            note("$tag $name: a pull down closes: ${sheetsUp()}", sheetsUp() == 0)
            openWindow(t, tag)
            if (filmed && n == 0) film("$tag-tick", 6) { tap(tick(), "tick") } else tap(tick(), "tick")
            sleep(2500)
            note("$tag $name: tick closes: ${sheetsUp()}", sheetsUp() == 0)
            backHome()
        }
    }

    /** Nothing but the usual margin under the tick: no empty strip at the foot of the window. */
    private fun foot(tag: String) {
        val gap = ui {
            val d = window()!!.window!!.decorView
            val t = views(d).last { it.isShown && it.contentDescription == word(R.string.ok) }
            val a = IntArray(2); t.getLocationOnScreen(a)
            val b = IntArray(2); d.getLocationOnScreen(b)
            (b[1] + d.height - d.paddingBottom) - (a[1] + t.height)
        }!!
        note("$tag: under the tick $gap px", gap in 0..40)
    }

    private fun each(tag: String, filmed: Boolean) {
        for ((n, t) in listOf(R.string.backup_daily_title, R.string.backup_folder_title, R.string.backup_to_file).withIndex()) {
            openPage(BACKUP)
            if (filmed && n != 2) film("$tag-open-$n", 6) { openWindow(t, tag) } else openWindow(t, tag)
            sleep(1500); shot("$tag-$n"); uncut("$tag $n"); foot("$tag $n")
            if (filmed && n == 0) film("$tag-tick", 6) { tap(tick(), "tick") } else tap(tick(), "tick")
            sleep(2500)
            note("$tag $n: tick closes: ${sheetsUp()}", sheetsUp() == 0)
            backHome()
        }
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)
        inner(); sleep(9000); backHome(); cover(); sleep(9000); backHome()
        copies()
        ui { home()!!.looks["drawerTheme"] = "dark" }; sleep(3000)
        each("cover", true)
        folder("Sauvegardes", System.currentTimeMillis())
        openPage(BACKUP); openWindow(R.string.backup_folder_title, "on"); sleep(1500); shot("cover-folder-on"); uncut("folder on"); foot("folder on"); sh("input keyevent KEYCODE_BACK"); sleep(3000); backHome()
        folder(null, 0)
        inner(); sleep(9000); backHome()
        each("inner", true)
        ui { home()!!.looks["drawerTheme"] = "light" }; sleep(3000)
        cover(); sleep(9000); backHome()
        each("light", false)
    }
}
