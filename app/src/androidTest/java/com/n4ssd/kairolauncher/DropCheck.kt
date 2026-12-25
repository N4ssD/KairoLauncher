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

/** The fold wave, the badge's drop and the search drop, on a small simulated foldable. */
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

    /** Every picture the screen shows for [ms] after [act]. */
    private fun burst(label: String, ms: Long, act: () -> Unit) {
        val t = SystemClock.uptimeMillis()
        act()
        val frames = ArrayList<Pair<Long, Bitmap>>()
        while (SystemClock.uptimeMillis() - t < ms && frames.size < 48) {
            val b = uiAutomation.takeScreenshot() ?: continue
            val s = 520f / maxOf(b.width, b.height)
            frames += (SystemClock.uptimeMillis() - t) to Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        }
        frames.forEachIndexed { i, (at, b) ->
            File(out, "b-%s-%02d-%05dms.jpg".format(label, i, at)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
    }

    private fun slow(x: Int) = sh("settings put global animator_duration_scale $x")

    private fun record(name: String, seconds: Int) {
        uiAutomation.executeShellCommand("screenrecord --time-limit $seconds --bit-rate 6000000 /sdcard/$name.mp4").close()
        sleep(900)
    }

    private fun recorded() {
        sh("pkill -INT screenrecord")
        sleep(1500)
    }

    private fun cover() { sh("wm size 720x1560"); sh("wm density 280") }
    private fun inner() { sh("wm size 1400x1560"); sh("wm density 320") }

    private fun home() = MainActivity.running?.get()
    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun alive() = made.filterIsInstance<SettingsActivity>().filter { !it.isDestroyed && !it.isFinishing }
    private fun settings() = alive().lastOrNull { it.hasWindowFocus() } ?: alive().lastOrNull()
    private fun all() = settings()?.let { views(it.window.decorView) }.orEmpty()

    private fun field(o: Any, name: String): Any? =
        generateSequence<Class<*>>(o.javaClass) { it.superclass }
            .firstNotNullOf { c -> c.declaredFields.firstOrNull { it.name == name } }
            .apply { isAccessible = true }
            .get(o)

    private fun at(v: View?): Pair<Int, Int>? = v?.let { val a = IntArray(2); it.getLocationOnScreen(a); (a[0] + it.width / 2) to (a[1] + it.height / 2) }

    private fun tap(p: Pair<Int, Int>?) {
        if (p == null) return note("nothing to tap", false)
        sh("input tap ${p.first} ${p.second}")
    }

    private fun described(d: String) = ui { at(all().lastOrNull { it.contentDescription == d && it.isShown }) }
    private val fabName get() = ui { settings()?.getString(R.string.settings_search) } ?: ""
    private val cancelName get() = ui { settings()?.getString(R.string.cancel) } ?: ""

    private fun search() = ui { all().filterIsInstance<EditText>().firstOrNull { it.tag == "settingsSearch" } }
    private fun badge() = ui { all().filterIsInstance<ViewGroup>().lastOrNull { it.tag == "screenBadge" && it.isShown }?.let { (it.getChildAt(1) as TextView).text.toString() } }

    private fun state(label: String, open: Boolean) {
        ui {
            val f = all().filterIsInstance<EditText>().firstOrNull { it.tag == "settingsSearch" }
            val fab = all().lastOrNull { it.contentDescription == fabName }
            val bar = f?.parent as? View
            val title = all().filterIsInstance<TextView>().firstOrNull { it.text.toString() == settings()?.getString(R.string.settings) && it.textSize > 30 }
            val desc = "field=${f?.visibility} bar=${bar?.visibility} barAlpha=${bar?.alpha} barBg=${bar?.background?.javaClass?.simpleName} fab=${fab?.visibility} title=${title?.alpha} flights=${all().count { it.javaClass.simpleName == "Flight" }} focus=${f?.hasFocus()}"
            val ok =
                if (open) f?.visibility == View.VISIBLE && bar?.alpha == 1f && bar.background != null && fab?.visibility == View.INVISIBLE && title?.alpha == 0f && all().none { it.javaClass.simpleName == "Flight" }
                else f?.visibility == View.GONE && bar?.visibility == View.INVISIBLE && fab?.visibility == View.VISIBLE && title?.alpha == 1f && all().none { it.javaClass.simpleName == "Flight" }
            note("$label: $desc", ok && settings() != null && settings()?.page == "")
        }
    }

    private fun toHome() {
        repeat(3) {
            ui { alive().forEach { it.finish() } }
            sleep(400)
        }
        sh("input keyevent KEYCODE_HOME")
        sleep(1500)
    }

    private fun openSettings(page: String = "") {
        ui { home()!!.showSettings(page) }
        sleep(2500)
    }

    override fun onStart() {
        Handler(Looper.getMainLooper()).post {
            while (true) {
                try {
                    Looper.loop()
                } catch (e: Throwable) {
                    note("CRASH $e\n${Log.getStackTraceString(e)}", false)
                }
            }
        }
        try {
            run()
        } catch (e: Throwable) {
            note("test stopped: $e\n${Log.getStackTraceString(e)}", false)
        }
        slow(1)
        cover()
        note("END")
        finish(Activity.RESULT_OK, Bundle())
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(2000)
        sh("input keyevent KEYCODE_HOME")
        sleep(8000)
        note("home shown: ${home()?.store?.screen}", home()?.store?.screen == Screen.COVER)

        // 1. Search, at normal speed, filmed.
        openSettings()
        shot("10-settings-cover")
        state("at rest", false)
        record("search", 40)
        tap(described(fabName)); sleep(1800)
        state("opened by tap", true)
        shot("11-search-open")
        tap(described(cancelName)); sleep(1800)
        state("closed by cross", false)
        tap(described(fabName)); sleep(1800)
        sh("input keyevent KEYCODE_BACK"); sleep(2000)
        state("closed by one Back, nothing typed", false)
        tap(described(fabName)); sleep(1800)
        sh("input text dock"); sleep(900)
        shot("12-search-typed")
        sh("input keyevent KEYCODE_BACK"); sleep(1500)
        state("first Back with words typed keeps them", true)
        sh("input keyevent KEYCODE_BACK"); sleep(2000)
        state("second Back closes", false)
        tap(described(fabName)); sleep(120)
        sh("input keyevent KEYCODE_BACK"); sleep(100); sh("input keyevent KEYCODE_BACK"); sleep(2500)
        if (settings() == null) openSettings()
        state("Back while opening", false)
        recorded()

        // Slowed down, to see every step.
        slow(6)
        burst("open", 4200) { tap(described(fabName)) }
        sleep(1500)
        state("opened, slowed", true)
        burst("close", 5200) { tap(described(cancelName)) }
        sleep(1500)
        state("closed, slowed", false)
        tap(described(fabName)); sleep(900)
        burst("midclose", 4000) { tap(described(cancelName)) }
        sleep(2500)
        state("cross while opening", false)
        slow(1)
        // Light look.
        ui { settings()!!.looks["nightMode"] = "day"; settings()!!.changed() }
        sleep(2000)
        shot("13-light-rest")
        tap(described(fabName)); sleep(1800)
        shot("14-light-open")
        state("light look, open", true)
        tap(described(cancelName)); sleep(1800)
        ui { settings()!!.looks["nightMode"] = "night"; settings()!!.changed() }
        sleep(2000)
        toHome()

        // 2. Folding with a settings page open.
        openSettings(HOME)
        record("fold", 30)
        inner(); sleep(4500)
        note("after unfold badge = ${badge()}, swapFrom=${ui { field(settings()!!, "swapFrom") }}", badge() == "Écran intérieur" && ui { field(settings()!!, "swapFrom") } == null)
        shot("20-page-inner")
        cover(); sleep(4500)
        note("after fold badge = ${badge()}", badge() == "Écran extérieur")
        shot("21-page-cover")
        recorded()
        slow(5)
        burst("unfold", 11000) { inner() }
        sleep(2500)
        burst("fold", 11000) { cover() }
        sleep(2500)
        slow(1)
        // Quick folds.
        for (gap in listOf(700L, 300L, 100L)) {
            repeat(4) { inner(); sleep(gap); cover(); sleep(gap) }
            inner(); sleep(5000)
            note("quick folds ${gap}ms: badge=${badge()} screen=${ui { settings()?.store?.screen }}", badge() == "Écran intérieur" && ui { settings()?.store?.screen } == Screen.INNER)
            cover(); sleep(5000)
        }
        // Locked while folding: plays once unlocked.
        sh("input keyevent KEYCODE_SLEEP"); sleep(1500)
        inner(); sleep(2500)
        sh("input keyevent KEYCODE_WAKEUP"); sleep(800); sh("wm dismiss-keyguard"); sleep(5000)
        shot("22-after-lock")
        note("after lock: badge=${badge()} swapFrom=${ui { field(settings()!!, "swapFrom") }} settings=${settings() != null}", badge() == "Écran intérieur")
        cover(); sleep(4000)
        toHome()

        // 3. Search open while folding.
        openSettings()
        tap(described(fabName)); sleep(1500)
        inner(); sleep(5000)
        shot("23-search-unfold")
        note("search then unfold: badge=${badge()}", badge() == "Écran intérieur")
        state("search closed by the unfold", false)
        tap(described(fabName)); sleep(1800)
        shot("24-search-inner")
        state("search on the inner screen", true)
        tap(described(cancelName)); sleep(1800)
        cover(); sleep(4000)
        toHome()

        // 4. A window.
        ui { home()!!.startActivity(Intent(home(), PanelActivity::class.java).putExtra("target", PANEL_DOCK)) }
        sleep(2500)
        shot("30-window-cover")
        slow(5)
        burst("window", 11000) { inner() }
        sleep(3000)
        slow(1)
        note("window badge = ${badge()}", badge() == "Écran intérieur")
        shot("31-window-inner")
        cover(); sleep(4000)
        note("window badge folded = ${badge()}", badge() == "Écran extérieur")
        toHome()

        // 5. Switched off.
        ui { home()!!.looks["screenWave"] = "off" }
        openSettings(HOME)
        inner(); sleep(3000)
        note("off: badge=${badge()} swapFrom=${ui { field(settings()!!, "swapFrom") }}", badge() == "Écran intérieur" && ui { field(settings()!!, "swapFrom") } == null)
        cover(); sleep(3000)
        toHome()
        ui { home()!!.looks["screenWave"] = "on" }

        // 6. The switch itself.
        ui { home()!!.startActivity(Intent(home(), PanelActivity::class.java).putExtra("target", PANEL_BAR).putExtra("focus", "screenWave")) }
        sleep(3000)
        shot("40-bar-window")
    }
}
