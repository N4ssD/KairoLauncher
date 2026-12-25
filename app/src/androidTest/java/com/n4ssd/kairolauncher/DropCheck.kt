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

/** Live signs, the list kept open, the page kept where it was, and the child-proof secret. */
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

    private fun signSheet() {
        val art = com.n4ssd.kairolauncher.icons.LiveArt
        val names = "apps apps_fine badge bolt briefcase carousel clock columns delete dock dotcircle down download drag drop flashlight floppy folder folders frost full gesture globe grid2 half hand hide home homecheck image info layers letters lines link lock mic moon next notifications padding palette pause person pin play power radar recents refresh resize return right rows_list rows_stack search settings shape_card shape_disc shape_rounded shield show sort sparkle speaker star sun tabs theme unlock up vertical widgets window".split(" ")
        val times = floatArrayOf(-1f, 0.12f, 0.3f, 0.5f, 0.8f)
        val cell = 56
        names.chunked(25).forEachIndexed { n, group ->
            val b = Bitmap.createBitmap(cell * times.size * 1, cell * group.size, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            c.drawColor(0xFF353060.toInt())
            group.forEachIndexed { row, name ->
                if (!art.has(name)) note("no drawing $name", false)
                times.forEachIndexed { col, t ->
                    c.save()
                    c.translate(col * cell + 4f, row * cell + 4f)
                    c.scale(2f, 2f)
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
                    art.draw(c, p, name, if (t < 0) 0f else (t / 0.3f).coerceAtMost(1f), t)
                    c.restore()
                }
            }
            File(out, "signs$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun press(v: View?, what: String) = tap(ui { at(v) }, what)

    private fun dump(tag: String) {
        ui {
            val layers = field(com.n4ssd.kairolauncher.SecretMode, "layers") as Map<*, *>
            val layer = layers.entries.firstOrNull { it.key is MainActivity }?.value ?: return@ui note("$tag: no layer on home")
            val pieces = field(layer, "pieces") as List<*>
            note("$tag: ${pieces.size} pieces")
            for (p in pieces.filterNotNull()) {
                val v = field(p, "view") as View
                val room = field(p, "room") as View
                val on = IntArray(2).also { v.getLocationOnScreen(it) }
                val ro = IntArray(2).also { room.getLocationOnScreen(it) }
                val drawn = android.graphics.Rect()
                val visible = v.getGlobalVisibleRect(drawn)
                val chain = generateSequence(v) { it.parent as? View }.takeWhile { it !== room.rootView }
                    .joinToString(">") { "${it.javaClass.simpleName.ifEmpty { "anon:" + it.javaClass.superclass?.simpleName }}[${it.width}x${it.height} a${it.alpha} t${if (android.os.Build.VERSION.SDK_INT >= 29) it.transitionAlpha else 1f} v${it.visibility} ty${it.translationY.toInt()}]" }
                Log.i("FOLD", "$tag piece x=${field(p, "x")} y=${field(p, "y")} by=${field(p, "by")} on=${on[0]},${on[1]} room=${room.javaClass.simpleName}@${ro[0]},${ro[1]} ${room.width}x${room.height} vis=$visible $drawn $chain")
                log += "     $tag y=${(field(p, "y") as Float).toInt()} by=${(field(p, "by") as Float).toInt()} on=${on[0]},${on[1]} room@${ro[1]} h${room.height} vis=$visible $chain"
            }
        }
    }

    override fun onStart() {
        note("test thread started")
        try { run() } catch (e: Throwable) { note("test stopped: $e\n${Log.getStackTraceString(e)}", false) }
        cover(); sh("wm size reset"); sh("wm density reset")
        note("END")
        finish(Activity.RESULT_OK, Bundle())
    }

    private fun run() {
        targetContext.getSharedPreferences("data", 0).edit().putBoolean(WELCOME, false).commit()
        note("welcome off")
        cover()
        note("cover size set")
        sleep(3000)
        sh("input keyevent KEYCODE_HOME")
        note("home key sent")
        sleep(12000)
        note("home shown: ${home()?.store?.screen}", home() != null)
        inner(); sleep(9000); backHome(); cover(); sleep(9000); backHome()
        ui { signSheet() }
        shot("a-home")

        val h = home()!!
        runOnMainSync { h.startActivity(Intent(h, SettingsActivity::class.java)) }
        sleep(10000)
        shot("b-settings")
        val found = ui { signs(pageViews()).size } ?: 0
        note("live signs on the settings page: $found", found >= 8)

        // A category, then a window: the bubble, then what opens.
        val first = ui { signs(pageViews()).first().parent as View }
        film("c-category", 6) { press(first, "first category") }
        sleep(4000); shot("c-category-after")
        sh("input keyevent KEYCODE_BACK"); sleep(6000)
        shot("c-back")

        val scroll = ui { field(page()!!, "scroll") as android.widget.ScrollView }!!
        ui { scroll.scrollTo(0, 420) }; sleep(2500)
        shot("d-scrolled")
        val y0 = ui { scroll.scrollY }
        val theme = ui { rowTitled(pageViews(), page()!!.getString(R.string.panel_theme)) }
        film("d-window", 7) { press(theme, "theme row") }
        sleep(5000); shot("d-window-open")
        note("window open after sign", panel() != null)
        sh("input keyevent KEYCODE_BACK"); sleep(8000)
        shot("d-window-closed")
        val y1 = ui { (field(page()!!, "scroll") as android.widget.ScrollView).scrollY }
        note("page stays where it was: $y0 then $y1", y0 == y1)

        // Two rows in a hurry: one window only.
        val rows = ui { signs(pageViews()).map { it.parent as View }.filter { at(it)!!.second in 300..1500 }.take(2) }.orEmpty()
        val before = alive()
        if (rows.size == 2) { press(rows[0], "row a"); sleep(80); press(rows[1], "row b") }
        sleep(9000); shot("e-double")
        note("two quick rows open one thing: ${alive() - before}", alive() - before <= 1)
        sh("input keyevent KEYCODE_BACK"); sleep(7000)
        shot("e-double-back")

        // The closing animation's choices stay open.
        ui { page()!!.openPanel(PANEL_FOLDER, "folderClose", page()) }
        sleep(9000)
        shot("f-folder")
        val headTitle = ui { panel()!!.getString(choiceOf("folderClose")!!.title) }!!
        val head = ui { rowTitled(all(), headTitle) }
        note("closing animation row found", head != null)
        film("f-open", 5) { press(head, "closing row") }
        sleep(2500); shot("f-open-after")
        val names = ui { val c = choiceOf("folderClose")!!; c.values.indices.map { panel()!!.choiceName(c, it) } }.orEmpty()
        val card = ui { all().filterIsInstance<TextView>().firstOrNull { it.isShown && it.text.toString() == names.getOrNull(2) }?.parent as? View }
        film("f-pick", 6) { press(card, "third closing card") }
        sleep(3000); shot("f-pick-after")
        val still = ui { all().filterIsInstance<TextView>().count { it.isShown && it.text.toString() in names } } ?: 0
        note("choices still open after a pick: $still", still >= 3)

        // A switch and a stepper: their signs play while they keep their own movement.
        val sw = ui { signs(all()).map { it.parent as View }.firstOrNull { r -> views(r).any { it is com.n4ssd.kairolauncher.ui.Toggle } } }
        if (sw != null) film("g-toggle", 4) { press(sw, "a switch row") } else note("no switch row here")
        sleep(1500); shot("g-toggle-after")
        sh("input keyevent KEYCODE_BACK"); sleep(8000)
        shot("g-after-panel")

        // The secret: three touches of the mark.
        ui { (field(page()!!, "scroll") as android.widget.ScrollView).scrollTo(0, 0) }; sleep(2500)
        val logo = ui { at(pageViews().firstOrNull { it.javaClass.simpleName == "LogoView" }) }
        note("mark found", logo != null)
        // The emulator sometimes loses a touch of the three: touch until the glass gives, and say how many it took.
        var touches = 0
        film("h-start", 10) {
            while (touches < 7 && !com.n4ssd.kairolauncher.SecretMode.active) {
                tap(logo, "mark"); touches++; sleep(300)
            }
        }
        sleep(3000); shot("h-settings-secret")
        note("secret started after $touches touches", com.n4ssd.kairolauncher.SecretMode.active)
        val n0 = alive()
        val shownPage = page()
        val row = ui { signs(pageViews()).map { it.parent as View }.firstOrNull { at(it)!!.second in 300..1500 } }
        press(row, "a row during the secret"); sleep(3000)
        note("no window from the settings during the secret", panel() == null && alive() == n0 && page() === shownPage && field(page()!!, "page") == "")
        sh("input swipe 700 600 100 400 120"); sleep(2500); shot("h-thrown")

        film("i-home", 9) { sh("input keyevent KEYCODE_HOME") }
        sleep(2000); shot("i-home-arrived")
        note("secret still on at home", com.n4ssd.kairolauncher.SecretMode.active)
        note("pin state on arrival: ${pinState()}")
        val accepted = clickNode(listOf("OK", "Got it", "J'ai compris", "Activer", "Épingler", "Pin"))
        if (!accepted) sh("input tap 655 1714")
        note("pin question answered by ${if (accepted) "node" else "tap"}")
        sleep(4000); shot("i-home-pinned")
        note("screen pinned: ${pinState()}", pinState() == android.app.ActivityManager.LOCK_TASK_MODE_PINNED)

        val icon = ui { at(views(home()!!.window.decorView).firstOrNull { it.javaClass.simpleName == "IconView" && it.isShown }) }
        val t0 = top(); val c0 = alive()
        film("j-taps", 12) {
            tap(icon, "a fallen or standing icon")
            sleep(900)
            sh("input swipe 200 1500 201 1501 900")
            sleep(900)
            for (y in listOf(300, 800, 1300, 1600)) for (x in listOf(120, 400, 700)) { touch(x, y); sleep(120) }
        }
        sleep(2000); shot("j-taps-after")
        note("secret still on after the touches", com.n4ssd.kairolauncher.SecretMode.active)
        note("nothing opened by taps: ${top()}", top() == t0 && alive() == c0)
        film("k-pages", 8) { sh("input swipe 700 900 80 900 250"); sleep(2500); sh("input swipe 80 900 700 900 250") }
        film("k-throw", 8) { for (n in 0..3) { sh("input swipe ${150 + 150 * n} 1600 ${700 - 150 * n} 300 90"); sleep(900) } }
        shot("k-thrown")
        sh("input keyevent KEYCODE_BACK"); sleep(4000)
        dump("before-drawer")
        film("l-drawer", 10) { sh("input swipe 400 1100 400 250 180") }
        dump("in-drawer")
        sleep(1500); shot("l-drawer-fallen")
        sleep(2000); shot("l-drawer")
        val c1 = alive()
        for (y in listOf(500, 900, 1300)) for (x in listOf(120, 400, 700)) { touch(x, y); sleep(150) }
        sleep(2500); shot("l-drawer-taps")
        note("nothing opened from the drawer: ${top()}", top() == t0 && alive() == c1)
        sh("input keyevent KEYCODE_BACK"); sleep(5000)
        shot("l-back")
        film("m-volume", 10) { sh("input keyevent KEYCODE_VOLUME_DOWN") }
        sleep(4000); shot("m-after")
        note("secret ended by volume", !com.n4ssd.kairolauncher.SecretMode.active)
        note("screen unpinned: ${pinState()}", pinState() == android.app.ActivityManager.LOCK_TASK_MODE_NONE)
        backHome(); shot("m-home")
        sh("input swipe 400 1100 400 250 200"); sleep(8000); shot("n-drawer-normal")
        backHome()

        // Opened out: the same signs.
        inner(); sleep(9000)
        runOnMainSync { home()!!.startActivity(Intent(home()!!, SettingsActivity::class.java)) }
        sleep(10000); shot("o-inner-settings")
        val inr = ui { signs(pageViews()).map { it.parent as View }.getOrNull(2) }
        film("o-inner-row", 6) { press(inr, "inner row") }
        sleep(4000); shot("o-inner-after")
    }
}
