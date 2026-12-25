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
import android.widget.TextView
import com.n4ssd.kairolauncher.home.WELCOME
import com.n4ssd.kairolauncher.model.*
import com.n4ssd.kairolauncher.settings.*
import java.io.File

/** Folds and unfolds (by changing the display's size) with settings, a window or edit mode open. */
class FoldCheck : Instrumentation() {
    private val log = ArrayList<String>()
    private var failed = 0
    @Volatile private var front: Activity? = null
    private val out by lazy { File(targetContext.filesDir, "shots").apply { mkdirs() } }

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun callActivityOnResume(activity: Activity) {
        super.callActivityOnResume(activity)
        front = activity
    }

    private val made = java.util.concurrent.CopyOnWriteArrayList<Activity>()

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
        Log.i("FOLD", "shot $name")
        val b = uiAutomation.takeScreenshot() ?: return
        val s = 500f / maxOf(b.width, b.height)
        val small = Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        File(out, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    }

    private fun cover() { sh("wm size 720x1560"); sh("wm density 280") }
    private fun inner() { sh("wm size 1400x1560"); sh("wm density 320") }
    private fun fold(open: Boolean, wait: Long = 4000) {
        Log.i("FOLD", "fold open=$open wait=$wait")
        if (open) inner() else cover()
        sleep(wait)
    }

    private fun home() = MainActivity.running?.get()
    private fun views(v: View): List<View> =
        listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    private fun texts(): List<String> =
        ui { (settings() ?: front)?.let { a -> views(a.window.decorView).filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() } } } ?: emptyList()

    private fun field(o: Any, name: String): Any? =
        generateSequence<Class<*>>(o.javaClass) { it.superclass }
            .firstNotNullOf { c -> c.declaredFields.firstOrNull { it.name == name } }
            .apply { isAccessible = true }
            .get(o)

    private fun alive() = made.filterIsInstance<SettingsActivity>().filter { !it.isDestroyed && !it.isFinishing }
    private fun settings() = alive().lastOrNull { it.hasWindowFocus() } ?: alive().lastOrNull()

    private fun checkSettings(label: String, screen: Screen, page: String? = null) {
        ui {
            val s = settings()
            when {
                s == null -> note("$label: settings gone, front=${front?.javaClass?.simpleName}", false)
                s.isDestroyed || s.isFinishing -> note("$label: settings closing", false)
                s.waiting -> note("$label: still waiting", false)
                else -> {
                    val got = s.store.screen
                    val homeGot = home()?.store?.screen
                    note("$label: screen=$got home=$homeGot page=${s.page} focus=${s.hasWindowFocus()} open=${alive().size}", got == screen && homeGot == screen && s.hasWindowFocus() && (page == null || s.page == page))
                }
            }
        }
    }

    /** Unfolds (or folds) and says how long the settings took to be there for the other screen. */
    private fun timed(label: String, open: Boolean) {
        val screen = if (open) Screen.INNER else Screen.COVER
        val t = SystemClock.uptimeMillis()
        if (open) inner() else cover()
        val sent = SystemClock.uptimeMillis() - t
        var took = -1L
        while (SystemClock.uptimeMillis() - t < 8000) {
            val ok = ui { settings()?.let { !it.waiting && it.store.screen == screen && it.hasRoot && it.root.isLaidOut } } == true
            if (ok) { took = SystemClock.uptimeMillis() - t; break }
            sleep(20)
        }
        note("$label: ready after ${took}ms (size commands ${sent}ms)", took >= 0)
        sleep(2500)
    }

    /** Every picture the screen shows in the three seconds after folding or unfolding. */
    private fun burst(label: String, open: Boolean) {
        val t = SystemClock.uptimeMillis()
        if (open) inner() else cover()
        val frames = ArrayList<Pair<Long, Bitmap>>()
        while (SystemClock.uptimeMillis() - t < 3200 && frames.size < 40) {
            val b = uiAutomation.takeScreenshot() ?: continue
            val s = 220f / maxOf(b.width, b.height)
            frames += (SystemClock.uptimeMillis() - t) to Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        }
        frames.forEachIndexed { i, (at, b) ->
            File(out, "b-%s-%02d-%dms.jpg".format(label, i, at)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
        sleep(2000)
    }

    private fun toHome() {
        repeat(3) {
            ui { alive().forEach { it.finish() } }
            sleep(500)
        }
        sh("input keyevent KEYCODE_HOME")
        sleep(1500)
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
        shot("00-home-cover")

        // 1. A settings page.
        ui { home()!!.showSettings(HOME) }
        sleep(2000)
        checkSettings("page before", Screen.COVER, HOME)
        shot("10-page-cover")
        inner(); sleep(350); shot("11-page-unfold-350ms"); sleep(700); shot("12-page-unfold-1s"); sleep(3500)
        checkSettings("page unfolded", Screen.INNER, HOME)
        note("page unfolded badge", texts().any { it.equals("écran intérieur", true) })
        shot("13-page-inner")
        fold(false)
        checkSettings("page folded", Screen.COVER, HOME)
        shot("14-page-cover-again")
        note("home hidden again under the page", home()?.resumed == false)
        timed("page unfold", true)
        shot("15-page-timed-inner")
        timed("page fold", false)
        burst("page", true)
        checkSettings("page after burst", Screen.INNER, HOME)
        burst("pageback", false)
        checkSettings("page after burst back", Screen.COVER, HOME)
        toHome()
        // One change only (density), as a real fold is.
        ui { home()!!.showSettings(HOME) }
        sleep(2000)
        sh("wm density 160"); sleep(5000)
        checkSettings("page, single change to inner", Screen.INNER, HOME)
        note("home hidden again under the page", home()?.resumed == false)
        shot("16-single-inner")
        sh("wm density 280"); sleep(5000)
        checkSettings("page, single change back", Screen.COVER, HOME)
        toHome()
        ui { home()!!.homeMenus.homeOverview() }
        sleep(1500)
        sh("wm density 160"); sleep(5000)
        note("edit mode, single change: ${home()?.drag?.homeState} ${home()?.store?.screen}", home()?.drag?.homeState == HomeState.OVERVIEW && home()?.store?.screen == Screen.INNER)
        shot("17-single-edit-inner")
        sh("wm density 280"); sleep(5000)
        note("edit mode, single change back: ${home()?.drag?.homeState}", home()?.drag?.homeState == HomeState.OVERVIEW)
        sh("input keyevent KEYCODE_BACK")
        sleep(1200)
        toHome()

        // 2. A window over home, on its second tab, then ✕ after unfolding.
        val key = "iconSize"
        ui { home()!!.startActivity(Intent(home(), PanelActivity::class.java).putExtra("target", PANEL_DOCK).putExtra("focus", "dockCols")) }
        sleep(2500)
        checkSettings("window before", Screen.COVER)
        note("window tab before = ${settings()?.let { field(it, "tab") }}", settings()?.let { field(it, "tab") } == 1)
        ui { settings()!!.looks[key] = "52" }
        shot("20-window-cover")
        inner(); sleep(350); shot("21-window-unfold-350ms"); sleep(700); shot("22-window-unfold-1s"); sleep(3500)
        checkSettings("window unfolded", Screen.INNER)
        note("window tab after = ${settings()?.let { field(it, "tab") }}", settings()?.let { field(it, "tab") } == 1)
        note("window badge", texts().any { it.equals("écran intérieur", true) })
        shot("23-window-inner")
        val innerBefore = ui { settings()!!.looks.str(key) }
        ui { settings()!!.looks[key] = "48" }
        sh("input keyevent KEYCODE_BACK")
        sleep(2000)
        note("✕ puts the inner screen back to $innerBefore: ${home()?.looks?.str(key)}", home()?.looks?.str(key) == innerBefore)
        fold(false)
        note("✕ leaves the cover's change: ${home()?.looks?.str(key)}", home()?.looks?.str(key) == "52")
        toHome()

        // 3. A window over a settings page.
        ui { home()!!.showSettings(HOME) }
        sleep(2000)
        ui { settings()!!.openPanel(PANEL_ICONS, null, settings()) }
        sleep(2500)
        checkSettings("window over page before", Screen.COVER)
        inner(); sleep(350); shot("30-over-350ms"); sleep(4500)
        checkSettings("window over page unfolded", Screen.INNER)
        shot("31-over-inner")
        sh("input keyevent KEYCODE_BACK")
        sleep(2500)
        checkSettings("page under it", Screen.INNER, HOME)
        shot("32-page-under")
        fold(false)
        checkSettings("page folded after", Screen.COVER, HOME)
        toHome()

        // 4. Edit mode on home.
        ui { home()!!.homeMenus.homeOverview() }
        sleep(1500)
        note("edit mode before: ${home()?.drag?.homeState}", home()?.drag?.homeState == HomeState.OVERVIEW)
        shot("40-edit-cover")
        inner(); sleep(350); shot("41-edit-unfold-350ms"); sleep(700); shot("42-edit-unfold-1s"); sleep(3000)
        note("edit mode unfolded: ${home()?.drag?.homeState} ${home()?.store?.screen}", home()?.drag?.homeState == HomeState.OVERVIEW && home()?.store?.screen == Screen.INNER)
        shot("43-edit-inner")
        fold(false)
        note("edit mode folded: ${home()?.drag?.homeState} ${home()?.store?.screen}", home()?.drag?.homeState == HomeState.OVERVIEW && home()?.store?.screen == Screen.COVER)
        shot("44-edit-cover-again")
        sh("input keyevent KEYCODE_BACK")
        sleep(1200)
        note("back leaves edit mode: ${home()?.drag?.homeState}", home()?.drag?.homeState == HomeState.NORMAL)
        fold(true)
        note("home stays normal after unfold: ${home()?.drag?.homeState}", home()?.drag?.homeState == HomeState.NORMAL)
        fold(false)

        // 5. Fold and unfold quickly, several times.
        ui { home()!!.showSettings(HOME) }
        sleep(2000)
        for (gap in listOf(900L, 400L, 150L, 60L)) {
            repeat(5) { fold(true, gap); fold(false, gap) }
            fold(true, 5000)
            checkSettings("page after quick folds every ${gap}ms", Screen.INNER, HOME)
            fold(false, 5000)
            checkSettings("page folded after ${gap}ms", Screen.COVER, HOME)
        }
        toHome()
        ui { home()!!.startActivity(Intent(home(), PanelActivity::class.java).putExtra("target", PANEL_DOCK)) }
        sleep(2500)
        for (gap in listOf(500L, 120L)) {
            repeat(5) { fold(true, gap); fold(false, gap) }
            fold(true, 5000)
            checkSettings("window after quick folds every ${gap}ms", Screen.INNER)
            fold(false, 5000)
            checkSettings("window folded after ${gap}ms", Screen.COVER)
        }
        shot("50-window-after")
        toHome()
        ui { home()!!.homeMenus.homeOverview() }
        sleep(1500)
        repeat(6) { fold(true, 150); fold(false, 150) }
        fold(true, 5000)
        note("edit mode after quick folds: ${home()?.drag?.homeState}", home()?.drag?.homeState == HomeState.OVERVIEW)
        shot("51-edit-after")
    }
}
