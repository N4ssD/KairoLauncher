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

/** The secret behind the logo: confetti, falling drops, empty places that open nothing, and the way back. */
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

    private val d get() = targetContext.resources.displayMetrics.density

    private fun layer(a: Activity?): Any? = ui { a?.let { (field(SecretMode, "layers") as Map<*, *>)[it] } }

    private fun pieces(l: Any?) = (l?.let { field(it, "pieces") as List<*> }).orEmpty().filterNotNull()

    private fun screen(v: View): IntArray = IntArray(2).also { v.getLocationOnScreen(it) }

    private fun centre(p: Any): Pair<Int, Int> {
        val room = field(p, "room") as View
        val at = screen(room)
        val k = room.resources.displayMetrics.density
        return (at[0] + (field(p, "x") as Float) * k).toInt() to (at[1] + (field(p, "y") as Float) * k).toInt()
    }

    private fun top() = sh("dumpsys activity activities").lines().firstOrNull { "topResumedActivity" in it }?.trim()?.substringAfter("u0 ")?.substringBefore(" ") ?: "?"

    private fun state(root: View) =
        views(root).associateWith { v ->
            "vis=${v.visibility} bg=${v.background != null} at=${v.translationX.toInt()},${v.translationY.toInt()} rot=${v.rotation.toInt()} " +
                "scale=${v.scaleX}/${v.scaleY} alpha=${v.alpha} pad=${v.paddingLeft},${v.paddingTop}" +
                if (v is ViewGroup) " clip=${v.clipChildren}/${v.clipToPadding} kids=" else ""
        }

    private fun same(label: String, before: Map<View, String>?, a: Activity?) {
        ui {
            val root = a!!.window.decorView
            val now = state(root)
            val diff =
                before!!.entries.filter { (v, s) -> now[v] != null && now[v] != s }
                    .map { (v, s) -> "${v.javaClass.simpleName} $s -> ${now[v]}" }
            val extra = now.keys.count { it.javaClass.simpleName == "SecretSparks" }
            note("$label: ${diff.size} views differ, ${diff.take(6)}; overlay left=$extra", diff.isEmpty() && extra == 0)
        }
    }

    /** What still shows that isn't an icon. */
    private fun words(a: Activity?): List<String> =
        ui {
            views(a!!.window.decorView).filterIsInstance<TextView>()
                .filter { it.isShown && it.text.isNotEmpty() && it.alpha > 0.05f && it.getGlobalVisibleRect(android.graphics.Rect()) }
                .map { it.text.toString() }
        }.orEmpty()

    /** A point on an empty place, away from every icon. */
    private fun ghostPoint(l: Any?): Pair<Int, Int>? =
        ui {
            val cells = (field(l!!, "cells") as Map<*, *>).keys.map { it as View }.filter { it.isShown }
            val icons = pieces(l).map { centre(it) }
            cells.asSequence()
                .map { c -> val at = screen(c); (at[0] + c.width / 2) to (at[1] + c.height / 2) }
                .filter { (x, y) -> x > 0 && y > 0 && x < c720() && icons.none { kotlin.math.hypot((it.first - x).toDouble(), (it.second - y).toDouble()) < 60 * d } }
                .firstOrNull()
        }

    private fun c720() = 100000

    private fun settled(label: String, a: Activity?) {
        val l = layer(a)
        // The virtual phone draws few frames: the fall runs in slow motion there.
        val from = SystemClock.uptimeMillis()
        repeat(60) {
            val busy = ui { pieces(layer(a)).any { field(it, "wait") as Float > 0 || kotlin.math.abs(field(it, "vy") as Float) > 40 } } == true
            if (busy) sleep(1500)
        }
        note("$label: at rest after ${(SystemClock.uptimeMillis() - from) / 1000}s more")
        ui {
            val list = pieces(l)
            val w = a!!.window.decorView.width
            val h = a.window.decorView.height
            val out = list.count { p -> val (x, y) = centre(p); (field(p, "view") as View).isShown && (field(p, "room") as View).getGlobalVisibleRect(android.graphics.Rect()) && (y > h || y < 0) }
            val moving = list.count { kotlin.math.abs(field(it, "vy") as Float) > 40 }
            note("$label: ${list.size} icons, $out off the screen, $moving still moving", list.isNotEmpty() && out == 0)
        }
    }

    /** A touch injected as a finger's: the shell's own taps are too slow on this phone to come three in a row. */
    private fun touch(x: Int, y: Int) {
        val down = SystemClock.uptimeMillis()
        for ((action, at) in listOf(android.view.MotionEvent.ACTION_DOWN to down, android.view.MotionEvent.ACTION_UP to down + 40)) {
            val e = android.view.MotionEvent.obtain(down, at, action, x.toFloat(), y.toFloat(), 0)
            e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            uiAutomation.injectInputEvent(e, true)
            e.recycle()
        }
    }

    private fun hold(p: Pair<Int, Int>) = sh("input swipe ${p.first} ${p.second} ${p.first} ${p.second} 900")

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        cover()
        sleep(2000)
        sh("input keyevent KEYCODE_HOME")
        sleep(8000)
        val h = home()!!
        note("home shown: ${h.store.screen}")

        // Settings: three real taps on the logo.
        openSettings()
        val st = settings()
        val before = ui { state(st!!.window.decorView) }
        shot("30-settings")
        val logo = ui { at(all().firstOrNull { it.tag == "heroMark" && it.isShown }) }!!
        // Up to three tries: the taps must be under 1.4 s apart, and each one's time and count are noted.
        for (attempt in 1..3) {
            if (SecretMode.active) break
            val mark = ui { all().firstOrNull { it.tag == "heroMark" && it.isShown } }!!
            var seen = ""
            repeat(3) {
                val t = SystemClock.uptimeMillis()
                touch(logo.first, logo.second)
                seen += " [${SystemClock.uptimeMillis() - t}ms blows=${ui { field(mark, "blows") }} broken=${ui { field(mark, "broken") }}]"
                sleep(150)
            }
            note("try $attempt:$seen", true)
            if (attempt == 1) burst("settings", 4000) {}
            sleep(6000)
        }
        sleep(7000)
        note("secret on: ${SecretMode.active}", SecretMode.active)
        settled("settings fallen", st)
        val left = words(st)
        note("settings words left: $left", left.isEmpty())
        shot("31-settings-fallen")
        val l = layer(st)
        val g = ghostPoint(l)
        note("empty place found: $g", g != null)
        val count = ui { alive().size }
        tap(g); sleep(2000)
        note("tap on the empty place: screens=${ui { alive().size }} top=${top()}", ui { alive().size } == count)
        hold(g!!); sleep(2000)
        note("hold on the empty place: screens=${ui { alive().size }}", ui { alive().size } == count)
        // A tap next to icons pushes them.
        val one = ui { centre(pieces(l).maxByOrNull { field(it, "y") as Float }!!) }!!
        tap(one.first to (one.second - (48 * d).toInt()))
        sleep(120)
        val pushed = ui { pieces(layer(st)).maxOfOrNull { kotlin.math.abs(field(it, "vx") as Float) + kotlin.math.abs(field(it, "vy") as Float) } } ?: 0f
        note("wave: fastest icon after the tap=$pushed", pushed > 40f || ui { alive().size } != count)
        sleep(3000)
        // Tilted: the sensor is taken off and the reading leans.
        ui {
            (field(SecretMode, "sensors") as android.hardware.SensorManager).unregisterListener(SecretMode)
            SecretMode.javaClass.getDeclaredField("ax").apply { isAccessible = true }.setFloat(SecretMode, 5f)
        }
        val x0 = ui { pieces(layer(settings())).map { field(it, "x") as Float }.average() }!!
        sleep(2500)
        val x1 = ui { pieces(layer(settings())).map { field(it, "x") as Float }.average() }!!
        val turned = ui { pieces(layer(settings())).count { kotlin.math.abs(field(it, "rot") as Float) > 20 } }!!
        note("tilted: mean x $x0 -> $x1, $turned icons rolled", x1 < x0 - 10 && turned > 0)
        shot("32-tilted")
        ui { SecretMode.javaClass.getDeclaredField("ax").apply { isAccessible = true }.setFloat(SecretMode, 0f) }
        sleep(1500)
        val s2 = settings()
        burst("back", 7000) { sh("input keyevent KEYCODE_VOLUME_DOWN") }
        sleep(4000)
        note("secret off: ${!SecretMode.active}", !SecretMode.active)
        if (s2 === st) same("settings restored", before, st)
        shot("33-settings-back")
        note("settings words back: ${words(settings()).size}", words(settings()).size > 3)
        toHome()

        // Home: the secret started in settings carries over.
        val homeBefore = ui { state(h.window.decorView) }
        shot("40-home")
        openSettings()
        ui { SecretMode.start(settings()!!) }
        sleep(1500)
        burst("home", 6000) { sh("input keyevent KEYCODE_HOME") }
        ui { alive().forEach { it.finish() } }
        sleep(8000)
        settled("home fallen", h)
        val hw = words(h)
        note("home words left: $hw", hw.isEmpty())
        shot("41-home-fallen")
        val hl = layer(h)
        val hg = ghostPoint(hl)
        note("home empty place: $hg", hg != null)
        val was = top()
        tap(hg); sleep(2500)
        note("tap on the empty place at home: top=${top()} (was $was)", top() == was)
        hold(hg!!); sleep(2500)
        note("hold on the empty place at home: top=${top()} menu=${ui { h.overlays.menu != null }}", top() == was)
        shot("42-home-after-taps")
        // A fallen icon opens its app.
        // An app's icon, not the search bar's round button.
        val icon =
            ui {
                pieces(layer(h))
                    .filter { val v = field(it, "view") as View; v.javaClass.simpleName == "IconImage" && (v.parent as View).contentDescription in setOf<CharSequence>("Chrome", "Gmail", "Maps", "Messages", "Phone", "Photos") }
                    .map { centre(it) }.maxByOrNull { it.second }
            }
        note("fallen app icon: $icon", icon != null)
        tap(icon); sleep(5000)
        val opened = top()
        note("tap on a fallen icon at home: top=$opened", opened != was)
        sh("input keyevent KEYCODE_HOME"); sleep(7000)
        note("back home, secret still on=${SecretMode.active}", SecretMode.active)
        settled("home fallen again", h)
        // The drawer, under the secret.
        sh("input swipe 360 800 360 300 250"); sleep(7000)
        shot("43-drawer")
        val dl = layer(h)
        val dg = ghostPoint(dl)
        note("drawer: open=${ui { h.drawerOrNull?.touchState }}, ${pieces(dl).size} icons, empty place=$dg")
        if (dg != null) {
            tap(dg); sleep(2500)
            note("tap on an empty place in the drawer: top=${top()}", top() == was)
        }
        val di =
            ui {
                pieces(layer(h))
                    .filter { val v = field(it, "view") as View; generateSequence(v.parent) { p -> p.parent }.any { p -> p is android.widget.AdapterView<*> } }
                    .map { centre(it) }.maxByOrNull { it.second }
            }
        if (di != null) {
            tap(di); sleep(5000)
            note("tap on a fallen icon in the drawer: top=${top()}", top() != was)
            sh("input keyevent KEYCODE_HOME"); sleep(6000)
        } else note("no icon from a drawer grid to tap")
        sh("input keyevent KEYCODE_BACK"); sleep(3000)
        // Unfolded while it lasts.
        inner(); sleep(12000)
        note("unfolded with the secret on: active=${SecretMode.active}", SecretMode.active)
        shot("44-inner-fallen")
        cover(); sleep(12000)
        sh("input keyevent KEYCODE_HOME"); sleep(5000)
        val h2 = home()!!
        burst("homeback", 7000) { sh("input keyevent KEYCODE_VOLUME_UP") }
        sleep(4000)
        note("secret off: ${!SecretMode.active}", !SecretMode.active)
        if (h2 === h) same("home restored", homeBefore, h)
        else note("home was made again")
        shot("45-home-back")
        // Twice more, ended halfway through the fall.
        openSettings()
        repeat(2) {
            val s3 = settings()
            val b3 = ui { state(s3!!.window.decorView) }
            ui { SecretMode.start(s3!!) }
            sleep(500)
            sh("input keyevent KEYCODE_VOLUME_DOWN")
            sleep(5000)
            same("ended early ${it + 1}", b3, s3)
        }
        shot("46-early")
        toHome()
    }
}
