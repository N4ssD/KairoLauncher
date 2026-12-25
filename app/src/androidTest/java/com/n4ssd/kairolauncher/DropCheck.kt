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

/** The preview at the top of the settings: reduced by default. */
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

    private val arrowName get() = ui { settings()?.getString(R.string.preview_reduce) } ?: ""

    private fun state(label: String, reduced: Boolean) {
        ui {
            val s = settings()
            val p = all().lastOrNull { it.javaClass.simpleName == "HeroPreview" } as ViewGroup?
            val open = p?.getChildAt(0)
            val small = p?.getChildAt(1)
            val glide = p?.getChildAt(2)
            val desc = "kept=${s?.let { field(it, "heroReduced") }} height=${p?.height} open=${open?.visibility}/${open?.height} small=${small?.visibility}/${small?.height} glide=${glide?.visibility}"
            val shown = if (reduced) small else open
            val hidden = if (reduced) open else small
            val ok = s != null && s.page == "" && field(s, "heroReduced") == reduced && shown?.visibility == View.VISIBLE &&
                hidden?.visibility == View.INVISIBLE && glide?.visibility == View.INVISIBLE && p?.height == shown.height
            note("$label: $desc", ok)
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
        shot("10-first-open")
        state("first opening", true)
        slow(5)
        burst("grow", 6000) { tap(described(arrowName)) }
        sleep(1500)
        slow(1)
        state("after the arrow", false)
        shot("11-grown")
        inner(); sleep(8000)
        state("unfolded, kept open", false)
        shot("12-inner")
        cover(); sleep(5000)
        state("folded, kept open", false)
        tap(described(arrowName)); sleep(1800)
        state("arrow again", true)
        inner(); sleep(6000)
        state("unfolded, kept reduced", true)
        shot("13-inner-reduced")
        tap(described(arrowName)); sleep(1800)
        state("opened on the inner screen", false)
        cover(); sleep(5000)
        toHome()
        openSettings()
        state("opened again after leaving", true)
        shot("14-again")
        inner(); sleep(6000)
        toHome()
        openSettings()
        state("first opening on the inner screen", true)
        shot("15-inner-first")
        tap(described(arrowName)); sleep(1800)
        ui { settings()!!.showPage(HOME, 0) }
        sleep(2000)
        sh("input keyevent KEYCODE_BACK"); sleep(2500)
        state("back from a sub-page, same visit", false)
        shot("16-back")
        sh("input keyevent KEYCODE_HOME"); sleep(2500)
        openSettings()
        state("left by the Home button, opened again", true)
    }
}
