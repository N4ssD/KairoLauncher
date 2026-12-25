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

/** The second drop, from the badge to the search button. */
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

    private fun described(d: String): Pair<Int, Int>? = ui { at(all().lastOrNull { it.contentDescription == d && it.isShown }) }
    private val fabName get() = ui { settings()?.getString(R.string.settings_search) } ?: ""
    private val cancelName get() = ui { settings()?.getString(R.string.cancel) } ?: ""

    private fun badge() = ui { all().filterIsInstance<ViewGroup>().lastOrNull { it.tag == "screenBadge" && it.isShown }?.let { (it.getChildAt(1) as TextView).text.toString() } }

    private val fabName get() = ui { settings()?.getString(R.string.settings_search) } ?: ""
    private val cancelName get() = ui { settings()?.getString(R.string.cancel) } ?: ""

    private fun fab() = all().lastOrNull { it.contentDescription == settings()?.getString(R.string.settings_search) }

    private fun glassOf(v: View?): Any? =
        ((v?.background as? android.graphics.drawable.RippleDrawable)?.getDrawable(0) as? android.graphics.drawable.InsetDrawable)?.drawable

    /** The button wears [screen]'s colour, nothing is left moving. */
    private fun colours(label: String, screen: Screen) {
        ui {
            val f = fab()
            val g = glassOf(f)
            val colour = g?.let { field(it, "color") as Int }
            val spread = g?.let { field(it, "spread") as Float }
            val desc = "button=${colour?.let(Integer::toHexString)} wanted=${Integer.toHexString(screenColor(screen))} spread=$spread scale=${f?.scaleX}/${f?.scaleY} shown=${f?.isShown}"
            note("$label: $desc", colour == screenColor(screen) && spread == 0f && f?.scaleX == 1f && f.scaleY == 1f)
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

        openSettings()
        colours("cover at rest", Screen.COVER)
        shot("10-cover")
        inner(); sleep(9000)
        colours("unfolded", Screen.INNER)
        shot("11-inner")
        cover(); sleep(7000)
        colours("folded", Screen.COVER)
        slow(5)
        burst("unfold", 18000) { inner() }
        sleep(4000)
        colours("unfolded, slowed", Screen.INNER)
        burst("fold", 18000) { cover() }
        sleep(4000)
        colours("folded, slowed", Screen.COVER)
        slow(1)
        for (gap in listOf(1200L, 700L, 300L, 100L)) {
            repeat(3) { inner(); sleep(gap); cover(); sleep(gap) }
            inner(); sleep(7000)
            colours("quick folds ${gap}ms, inner", Screen.INNER)
            cover(); sleep(7000)
            colours("quick folds ${gap}ms, cover", Screen.COVER)
        }
        // The search opened while the drops are on their way.
        slow(5)
        inner(); sleep(6000)
        burst("search", 9000) { tap(described(fabName)) }
        slow(1); sleep(4000)
        shot("12-search-midway")
        ui {
            val bar = (all().filterIsInstance<EditText>().firstOrNull { it.tag == "settingsSearch" }?.parent as? View)?.background
            note("bar opened mid-way: ${bar?.let { Integer.toHexString(field(it, "color") as Int) }}", bar != null && field(bar, "color") == screenColor(Screen.INNER))
        }
        tap(described(cancelName)); sleep(2500)
        colours("after closing that search", Screen.INNER)
        shot("13-after-search")
        cover(); sleep(7000)
        colours("folded after search", Screen.COVER)
        // Locked while folding.
        sh("input keyevent KEYCODE_SLEEP"); sleep(1500)
        inner(); sleep(2500)
        sh("input keyevent KEYCODE_WAKEUP"); sleep(800); sh("wm dismiss-keyguard"); sleep(7000)
        colours("after lock", Screen.INNER)
        cover(); sleep(7000)
        // A sub-page has no search button.
        ui { settings()!!.showPage(HOME, 0) }
        sleep(2000)
        inner(); sleep(7000)
        note("sub-page unfolded: searchDrop=${ui { field(settings()!!, "searchDrop") }}", settings() != null && ui { field(settings()!!, "searchDrop") } == null)
        cover(); sleep(5000)
        toHome()
        // Switched off: the new colour at once, no drop.
        ui { home()!!.looks["screenWave"] = "off" }
        openSettings()
        inner(); sleep(3500)
        colours("wave off, unfolded", Screen.INNER)
        cover(); sleep(3500)
        colours("wave off, folded", Screen.COVER)
        toHome()
        ui { home()!!.looks["screenWave"] = "on" }
        openSettings()
        ui { settings()!!.looks["nightMode"] = "night"; settings()!!.changed() }
        sleep(2500)
        slow(5)
        burst("dark", 18000) { inner() }
        sleep(4000)
        slow(1)
        colours("dark, unfolded", Screen.INNER)
        shot("14-dark")
    }
}
