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

    private fun search() = ui { all().filterIsInstance<EditText>().firstOrNull { it.tag == "settingsSearch" } }
    private fun badge2() = all().filterIsInstance<ViewGroup>().filter { it.tag == "screenBadge" }.map { (it.getChildAt(1) as TextView).text.toString() + if (it.isShown) "" else "(hidden)" }
    private fun badge() = ui { all().filterIsInstance<ViewGroup>().lastOrNull { it.tag == "screenBadge" && it.isShown }?.let { (it.getChildAt(1) as TextView).text.toString() } }

    private fun state(label: String, open: Boolean) {
        val loupe = fabName
        ui {
            val f = all().filterIsInstance<EditText>().firstOrNull { it.tag == "settingsSearch" }
            val fab = all().lastOrNull { it.contentDescription == loupe }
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

        openSettings(HOME)
        fun why() = ui {
            val a = settings()!!
            "badge=${badge2()} screen=${a.store.screen} swapFrom=${field(a, "swapFrom")} waiting=${field(a, "waiting")} focus=${a.hasWindowFocus()} " +
                "bar=${field(a, "edge")?.let { field(it, "time") }} alive=${alive().map { System.identityHashCode(it) % 1000 to it.hasWindowFocus() }}"
        }
        for (round in 1..3) for (gap in listOf(700L, 300L, 100L)) {
            repeat(4) { inner(); sleep(gap); cover(); sleep(gap) }
            inner()
            for (t in 1..8) {
                sleep(if (t == 1) 3000L else 1500L)
                note("r$round gap $gap t${3000 + (t - 1) * 1500}: ${why()}")
                if (badge() == "Écran intérieur") break
            }
            note("r$round gap $gap ends right: ${badge()}", badge() == "Écran intérieur")
            cover(); sleep(6000)
        }
    }
}
