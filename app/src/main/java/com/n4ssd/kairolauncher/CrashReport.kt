package com.n4ssd.kairolauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import java.io.File

/**
 * Keeps the last crash so it can be read: the trace is written when the app dies, and shown once the next time an
 * activity comes up, with a button that copies it. Without it a crash leaves nothing to fix it from.
 */
object CrashReport {
    private const val FILE = "last_crash.txt"
    private var installed = false

    /** Writes any uncaught exception to a file (then lets the system handle it as usual). Safe to call again. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val file = File(app.filesDir, FILE)
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.writeText(
                    "Kairo $version\n" +
                        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.SDK_INT}\n" +
                        "thread ${thread.name}\n\n" + android.util.Log.getStackTraceString(error),
                )
            }
            next?.uncaughtException(thread, error)
        }
    }

    /** Shows the report of the last crash, once, and forgets it. */
    fun show(a: Activity) {
        val file = File(a.applicationContext.filesDir, FILE)
        if (!file.exists() || a.isFinishing || a.isDestroyed) return
        val text = runCatching { file.readText() }.getOrNull()
        file.delete()
        if (text.isNullOrBlank()) return
        ((a as? KairoActivity)?.dialog() ?: AlertDialog.Builder(a))
            .setTitle(R.string.crash_title)
            .setMessage(text.take(3000))
            .setPositiveButton(R.string.crash_copy) { _, _ ->
                a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Kairo", text))
            }
            .setNegativeButton(R.string.crash_close, null)
            .show()
    }
}
