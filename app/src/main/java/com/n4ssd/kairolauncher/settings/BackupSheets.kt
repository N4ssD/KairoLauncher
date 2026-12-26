package com.n4ssd.kairolauncher.settings

import android.app.AlertDialog
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.n4ssd.kairolauncher.BackupProvider
import com.n4ssd.kairolauncher.EntryActivity
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.nowCards
import com.n4ssd.kairolauncher.home.showQuickStart
import com.n4ssd.kairolauncher.importer.MAX_BACKUP_BYTES
import com.n4ssd.kairolauncher.importer.importLaunchers
import com.n4ssd.kairolauncher.importer.readAtMost
import com.n4ssd.kairolauncher.model.INNER_LAYOUT
import com.n4ssd.kairolauncher.model.Looks
import com.n4ssd.kairolauncher.model.RestoreParts
import com.n4ssd.kairolauncher.model.Screen
import com.n4ssd.kairolauncher.model.Store
import com.n4ssd.kairolauncher.model.decodeBackup
import com.n4ssd.kairolauncher.panel
import com.n4ssd.kairolauncher.restoreBackup
import com.n4ssd.kairolauncher.restoreWindow
import com.n4ssd.kairolauncher.ui.GlassDock
import com.n4ssd.kairolauncher.ui.HUGS_CONTENT
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.JADE
import com.n4ssd.kairolauncher.ui.SearchBeam
import com.n4ssd.kairolauncher.ui.TaskWords
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.taskWindow
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.withAlpha
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The backup and restore page, and the bottom sheets its rows open: daily backups, the backup folder, saving a backup,
 * restoring one, importing another launcher's, the quick start and the reset to defaults.
 */
private enum class FolderState {
    OFF,
    PENDING,
    SYNCED,
    ERROR,
}

private fun SettingsActivity.folderState(): Triple<FolderState, String?, Long> {
    val name = store.backupFolder?.let { store.backupFolderName ?: "" }
    val saved = store.backupFolderSaved
    val state =
        when {
            name == null -> FolderState.OFF
            saved < 0 -> FolderState.ERROR
            saved == 0L -> FolderState.PENDING
            else -> FolderState.SYNCED
        }
    return Triple(state, name, saved)
}

private fun formatBackupDate(ms: Long): String = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))

private fun formatShortDay(ms: Long): String = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))

private fun formatShortTime(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

@Suppress("DEPRECATION")
private fun SettingsActivity.pickFile(req: Int) = runCatching {
    startActivityForResult(
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
        req,
    )
}
    .onFailure { toast(R.string.no_app_handles) }

@Suppress("DEPRECATION")
private fun SettingsActivity.pickFolder() = runCatching {
    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), MainActivity.REQ_BACKUP_FOLDER)
}
    .onFailure { toast(R.string.no_app_handles) }

@Suppress("DEPRECATION")
private fun SettingsActivity.createBackupFile() = runCatching {
    startActivityForResult(
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(
                Intent.EXTRA_TITLE,
                "kairo-backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.json",
            ),
        MainActivity.REQ_BACKUP,
    )
}
    .onFailure { toast(R.string.no_app_handles) }

/** The backup "Send to an app" writes, handed to another app through Android's share sheet (BackupProvider). */
internal fun SettingsActivity.sendBackup() {
    val name = "kairo-backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.json"
    runCatching { BackupProvider.save(this, name, store.export(home.repo.apps.values.toList()).toByteArray()) }
        .onSuccess { uri ->
            val send =
                Intent(Intent.ACTION_SEND)
                    .setType("application/json")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .apply { clipData = ClipData.newUri(contentResolver, name, uri) }
            // Not Kairo's own "Restore in Kairo": it refuses Kairo's providers, this one included.
            val chooser =
                Intent.createChooser(send, getString(R.string.backup_send))
                    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(this, EntryActivity::class.java)))
            runCatching { startActivity(chooser) }.onFailure { toast(R.string.no_app_handles) }
        }
        .onFailure { e ->
            taskWindow(
                TaskWords(R.string.backup_running, R.string.backup_saved, R.string.backup_failed_title),
                work = { throw e },
                again = ::sendBackup,
            )
        }
}

/** Asks before replacing the current setup with a backup file chosen from Android's picker. */
internal fun SettingsActivity.confirmRestoreFile(uri: Uri) {
    val name = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }
        .getOrNull()
    // A backup that holds the inner screen's layout too lets the user choose what comes back.
    val hasInner =
        runCatching {
            val text =
                contentResolver
                    .openInputStream(uri)
                    ?.use { it.readAtMost(MAX_BACKUP_BYTES, getString(R.string.backup_too_large)) }
                    ?.decodeToString()
            text != null && INNER_LAYOUT in (decodeBackup(text).value?.first ?: emptyMap())
        }
            .getOrDefault(false)
    if (hasInner) {
        val labels =
            arrayOf(
                getString(R.string.restore_part_cover),
                getString(R.string.restore_part_inner),
                getString(R.string.restore_part_settings),
            )
        val checked = booleanArrayOf(true, true, true)
        dialog()
                .setTitle(R.string.restore_parts_title)
                .setMultiChoiceItems(labels, checked) { _, i, on -> checked[i] = on }
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.restore) { _, _ ->
                    if (checked.any { it }) restoreBackup(uri, ::finish, RestoreParts(checked[0], checked[1], checked[2]))
                }
                .show()
        return
    }
    val msg =
        if (name != null) getString(R.string.restore_file_confirm_named, name)
        else getString(R.string.restore_file_confirm)
    dialog()
        .setTitle(R.string.restore_from_file)
        .setMessage(msg)
        .setNegativeButton(R.string.cancel, null)
        .setPositiveButton(R.string.restore) { _, _ -> restoreBackup(uri, ::finish) }
        .show()
}

// ---- Parent page: 4 panels · 7 rows ----

internal fun SettingsActivity.backupPage(list: LinearLayout) {
    val autos = store.autoBackups.filter { it.exists() }
    val (fState, fName, fSaved) = folderState()

    // What a backup holds, and when to take one.
    list.addView(
        text(getString(R.string.backup_holds_both), 13f, m3.onSurfaceVariant).apply {
            setPaddingRelative((16 * dp).roundToInt(), (4 * dp).roundToInt(), (16 * dp).roundToInt(), (12 * dp).roundToInt())
        },
    )

    val dailySummary =
        if (autos.isEmpty()) getString(R.string.backup_daily_none_summary)
        else
            resources.getQuantityString(
                R.plurals.backup_daily_summary,
                autos.size,
                autos.size,
                formatBackupDate(autos[0].lastModified()),
            )
    val folderSummary =
        when (fState) {
            FolderState.OFF -> getString(R.string.backup_folder_off_summary)
            FolderState.PENDING -> fName.orEmpty()
            FolderState.SYNCED -> getString(R.string.backup_folder_on_summary, fName, formatBackupDate(fSaved))
            FolderState.ERROR -> getString(R.string.backup_folder_err_summary, fName)
        }
    /** A row of this page, with the same living bubble as every other settings row. */
    fun row(sign: String, title: Int, summary: String, open: () -> Unit) =
        listItem(symbol(sign, m3.onPrimaryContainer), getString(title), summary, tonalIcon = true) { open() }

    val folderRow =
        row("folder", R.string.backup_folder_title, folderSummary) { showBackupFolderSheet() }
            .apply { if (fState == FolderState.ERROR) tintRowSummary(m3.error) }

    panel(
        list,
        getString(R.string.backup_panel_auto),
        listOf(
            row("clock", R.string.backup_daily_title, dailySummary) { showDailyBackupsSheet() },
            folderRow,
        ),
    )

    panel(
        list,
        getString(R.string.backup_panel_manual),
        listOf(
            row("floppy", R.string.backup_to_file, getString(R.string.backup_save_summary)) { showSaveBackupSheet() },
            row("refresh", R.string.restore_from_file, getString(R.string.backup_restore_file_summary)) {
                pickFile(MainActivity.REQ_RESTORE)
            },
        ),
    )

    panel(
        list,
        getString(R.string.backup_panel_style_migration),
        listOf(
            row("layers", R.string.import_launcher_backup, importLaunchers()) { pickFile(MainActivity.REQ_DOC) },
        ),
    )

    panel(
        list,
        getString(R.string.backup_panel_reset),
        listOf(
            row("sparkle", R.string.quick_start, getString(R.string.backup_quick_start_summary)) {
                home.showQuickStart()
                finish()
            },
            row("delete", R.string.reset_defaults, getString(R.string.backup_reset_summary)) { confirmReset() },
        ),
    )
}

private fun View.tintRowSummary(color: Int) {
    val textCol = (this as? ViewGroup)?.getChildAt(1) as? ViewGroup ?: return
    (textCol.getChildAt(1) as? TextView)?.setTextColor(color)
}

private fun SettingsActivity.confirmReset() {
    dialog()
        .setTitle(R.string.reset_defaults)
        .setMessage(R.string.reset_confirm)
        .setPositiveButton(R.string.reset) { _, _ ->
            val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
            if (h == null) {
                finish()
                return@setPositiveButton
            }
            val nowWidgetIds = h.nowCards().flatMap { it.widgetIds }
            store.reset() // first: its automatic backup notes each widget's provider, which goes with the ID
            (h.items.flatMap { it.widgetIds } + nowWidgetIds).forEach(h.host::deleteAppWidgetId)
            restartHome()
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

// ---- Sheet 1: Daily backups ----

private fun SettingsActivity.showDailyBackupsSheet() {
    val autos = store.autoBackups.filter { it.exists() }
    val (fState, fName, _) = folderState()
    var window: AlertDialog? = null

    val slotsRow =
        LinearLayout(this).apply {
            isBaselineAligned = false
            val gap = (6 * dp).roundToInt()
            for (i in 0 until 3) {
                val file = autos.getOrNull(i)
                val latest = i == 0 && file != null
                val cardBg =
                    when {
                        latest -> litNode(11 * dp)
                        file != null -> darkNode(11 * dp)
                        else -> dashedCardDrawable(11 * dp, STAGE_SOFT)
                    }
                val slotLabel =
                    when {
                        latest -> getString(R.string.backup_slot_latest)
                        else -> getString(R.string.backup_slot_num, i + 1)
                    }
                val card =
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        background = cardBg
                        val p = (8 * dp).roundToInt()
                        setPadding(p, (7 * dp).roundToInt(), p, (7 * dp).roundToInt())
                        addView(
                            LinearLayout(context).apply {
                                gravity = Gravity.CENTER_VERTICAL
                                addView(
                                    text(slotLabel.uppercase(Locale.getDefault()), 9.5f, STAGE_SOFT, true),
                                    LinearLayout.LayoutParams(0, -2, 1f),
                                )
                                if (latest) {
                                    addView(
                                        View(context).apply {
                                            background =
                                                GradientDrawable().apply {
                                                    shape = GradientDrawable.OVAL
                                                    setColor(m3.on)
                                                }
                                        },
                                        LinearLayout.LayoutParams((6 * dp).roundToInt(), (6 * dp).roundToInt()),
                                    )
                                }
                            },
                        )
                        addView(
                            text(
                                    if (file != null) formatShortDay(file.lastModified())
                                    else if (i == 0) getString(R.string.backup_slot_waiting) else "—",
                                    12f,
                                    if (file != null) STAGE_INK else STAGE_SOFT,
                                    medium = file != null,
                                )
                                .apply { setPadding(0, (3 * dp).roundToInt(), 0, 0) },
                        )
                        addView(
                            text(
                                if (file != null) formatShortTime(file.lastModified())
                                else getString(R.string.backup_slot_empty),
                                10.5f,
                                STAGE_SOFT,
                            ),
                        )
                    }
                addView(
                    card,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (i > 0) marginStart = gap
                    },
                )
            }
        }

    val folderNote =
        when (fState) {
            FolderState.SYNCED,
            FolderState.PENDING -> getString(R.string.backup_daily_mirrored, fName)
            FolderState.ERROR -> getString(R.string.backup_daily_folder_err)
            FolderState.OFF -> getString(R.string.backup_daily_phone_only)
        }
    val stageContent =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(slotsRow)
            addView(
                LinearLayout(context).apply {
                    setPadding(0, (8 * dp).roundToInt(), 0, 0)
                    addView(
                        text(getString(R.string.backup_daily_stage_policy), 11f, STAGE_SOFT),
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                    addView(
                        text(folderNote, 11f, if (fState == FolderState.ERROR) STAGE_ERROR else STAGE_SOFT)
                            .apply {
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                            },
                        LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * dp).roundToInt() },
                    )
                },
            )
        }

    val listRows: List<View> =
        if (autos.isEmpty()) {
            listOf(
                windowRow("clock", getString(R.string.restore_auto_none), getString(R.string.restore_auto_none_info), open = null),
            )
        } else {
            autos.mapIndexed { idx, file ->
                val saved = formatBackupDate(file.lastModified())
                val sub =
                    when (idx) {
                        0 -> getString(R.string.backup_copy_latest)
                        1 -> getString(R.string.backup_copy_previous)
                        else -> getString(R.string.backup_copy_oldest)
                    }
                windowRow("clock", saved, sub, pill = getString(R.string.restore), accent = idx == 0) {
                    confirmRestoreAuto(file, saved) { window?.dismiss() }
                }
            }
        }

    window = backupWindow(R.string.backup_daily_title, stageContent, listRows)
}

private fun SettingsActivity.confirmRestoreAuto(file: File, saved: String, onRestored: () -> Unit) {
    dialog()
        .setTitle(R.string.backup_daily_restore_title)
        .setMessage(getString(R.string.restore_auto_confirm, saved))
        .setPositiveButton(R.string.restore) { _, _ ->
            val h = MainActivity.running?.get()?.takeUnless { it.isDestroyed }
            if (h == null) {
                finish()
                return@setPositiveButton
            }
            restoreWindow({ file.readText() }, RestoreParts(), ::finish, onRestored)
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}

// ---- Sheet 2: Backup folder ----

private fun SettingsActivity.showBackupFolderSheet() {
    val autos = store.autoBackups.filter { it.exists() }
    val (fState, fName, fSaved) = folderState()
    var window: AlertDialog? = null

    val phoneNode =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = darkNode(12 * dp)
            val p = (10 * dp).roundToInt()
            setPadding(p, (8 * dp).roundToInt(), p, (8 * dp).roundToInt())
            addView(text(getString(R.string.backup_folder_node_phone), 12.5f, STAGE_INK, medium = true))
            addView(
                text(
                    resources.getQuantityString(R.plurals.backup_folder_node_copies, autos.size, autos.size),
                    11f,
                    STAGE_SOFT,
                ),
            )
        }

    val arrowColor =
        when (fState) {
            FolderState.SYNCED -> m3.on
            FolderState.ERROR -> STAGE_ERROR
            else -> STAGE_SOFT
        }
    val arrow =
        text(if (fState == FolderState.ERROR) "✕" else "→", 16f, arrowColor, medium = true).apply {
            gravity = Gravity.CENTER
            setPadding((8 * dp).roundToInt(), 0, (8 * dp).roundToInt(), 0)
        }

    val folderNodeBg =
        when (fState) {
            FolderState.SYNCED -> litNode(12 * dp)
            FolderState.ERROR -> darkNode(12 * dp).apply { setStroke((1.5f * dp).roundToInt(), RED.accent) }
            FolderState.PENDING -> darkNode(12 * dp)
            FolderState.OFF -> dashedCardDrawable(12 * dp, STAGE_SOFT)
        }
    val folderMeta =
        when (fState) {
            FolderState.SYNCED -> getString(R.string.restore_auto_info, formatBackupDate(fSaved))
            FolderState.ERROR -> getString(R.string.backup_folder_stage_err)
            FolderState.PENDING -> getString(R.string.backup_folder_stage_pending)
            FolderState.OFF -> getString(R.string.backup_status_off)
        }
    val folderNode =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = folderNodeBg
            val p = (10 * dp).roundToInt()
            setPadding(p, (8 * dp).roundToInt(), p, (8 * dp).roundToInt())
            addView(
                text(
                        if (fState == FolderState.OFF) getString(R.string.backup_folder_none) else fName.orEmpty(),
                        12.5f,
                        if (fState == FolderState.OFF) STAGE_SOFT else STAGE_INK,
                        medium = true,
                    )
                    .apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
            )
            addView(
                text(folderMeta, 11f, if (fState == FolderState.ERROR) STAGE_ERROR else STAGE_SOFT).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                },
            )
        }

    val stageContent =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    isBaselineAligned = false
                    addView(phoneNode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                    addView(arrow, LinearLayout.LayoutParams(-2, LinearLayout.LayoutParams.MATCH_PARENT))
                    addView(folderNode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                },
            )
            addView(
                text(getString(R.string.backup_folder_stage_note), 11f, STAGE_SOFT).apply {
                    setPadding(0, (8 * dp).roundToInt(), 0, 0)
                },
            )
        }

    val rows =
        if (fState == FolderState.OFF) {
            listOf(
                windowRow(
                    "folder",
                    getString(R.string.backup_folder_choose),
                    getString(R.string.backup_folder_choose_info),
                ) {
                    window?.dismiss()
                    pickFolder()
                },
            )
        } else {
            listOf(
                windowRow(
                    "folder",
                    getString(
                        if (fState == FolderState.ERROR) R.string.backup_folder_reconnect
                        else R.string.backup_folder_change_title,
                    ),
                    getString(R.string.backup_folder_change_info),
                ) {
                    window?.dismiss()
                    pickFolder()
                },
                windowRow(
                    "pause",
                    getString(R.string.backup_folder_stop_title),
                    getString(R.string.backup_folder_stop_info, fName),
                ) {
                    store.setBackupFolder(null)
                    window?.dismiss()
                    refresh()
                },
            )
        }

    window = backupWindow(R.string.backup_folder_title, stageContent, rows)
}

// ---- Sheet 3: Save a backup ----

private fun SettingsActivity.showSaveBackupSheet() {
    var window: AlertDialog? = null

    // What goes in the file: the home screens of each screen the phone has been on.
    val screens =
        if (store.screen == Screen.INNER || getSharedPreferences(INNER_LAYOUT, Context.MODE_PRIVATE).all.isNotEmpty())
            listOf(Screen.COVER, Screen.INNER)
        else listOf(Screen.COVER)
    val stageContent =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(getString(R.string.backup_save_stage_title), 14f, STAGE_INK, medium = true))
            for (screen in screens) {
                val layout = (if (screen == store.screen) store else Store(context, screen)).load(Looks(context, screen).sub)
                val line =
                    getString(
                        R.string.backup_save_screen,
                        getString(if (screen == Screen.INNER) R.string.screen_inner else R.string.screen_cover)
                            .replaceFirstChar { it.uppercase() },
                        resources.getQuantityString(R.plurals.backup_chip_pages, layout.pages, layout.pages),
                        resources.getQuantityString(R.plurals.backup_chip_items, layout.items.size, layout.items.size),
                    )
                addView(text(line, 12f, STAGE_SOFT).apply { setPadding(0, (5 * dp).roundToInt(), 0, 0) })
            }
        }

    val rows =
        listOf(
            windowRow("floppy", getString(R.string.backup_save_file_card), getString(R.string.backup_save_file_card_info)) {
                window?.dismiss()
                createBackupFile()
            },
            windowRow("up", getString(R.string.backup_send_card), getString(R.string.backup_send_card_info)) {
                window?.dismiss()
                sendBackup()
            },
        )
    window = backupWindow(R.string.backup_to_file, stageContent, rows)
}

// ---- What the windows of this page share ----

private const val STAGE_INK = 0xFFF4F6F9.toInt()
private const val STAGE_SOFT = 0xFFB9C0CC.toInt()
private const val STAGE_ERROR = 0xFFFF8A80.toInt()

/** A place in the dark picture: one in use, and the one that matters. */
private fun SettingsActivity.darkNode(radius: Float) = rounded(withAlpha(Color.WHITE, 0x1C), radius)

private fun SettingsActivity.litNode(radius: Float) =
    rounded(withAlpha(0xFF8F7BFF.toInt(), 0x55), radius).apply { setStroke(dp.roundToInt(), 0xFF9D8CFF.toInt()) }

/**
 * A window of this page, made as the other settings windows are: the light going round its edge, a dark picture, rows
 * with their living bubbles, and the glass tick that closes it.
 */
private fun SettingsActivity.backupWindow(title: Int, picture: View, rows: List<View>): AlertDialog {
    fun px(v: Int) = (v * dp).roundToInt()
    val stage =
        FrameLayout(this).apply {
            background =
                GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(0xFF33404E.toInt(), 0xFF242E38.toInt(), 0xFF1E232B.toInt()),
                    )
                    .apply { cornerRadius = 18 * dp }
            setPadding(px(12), px(12), px(12), px(12))
            addView(picture, FrameLayout.LayoutParams(-1, -2))
        }
    val content =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(stage)
            addView(sheetPanel(rows), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        }
    val scroller =
        ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            tag = HUGS_CONTENT
            // The last row scrolls up above the tick.
            setPadding(0, px(4), 0, px(60))
            addView(content, FrameLayout.LayoutParams(-1, -2))
        }
    var window: AlertDialog? = null
    val dock = GlassDock(this, m3.surfaceContainer, m3.surfaceHighest, m3.onSurface)
    dock.under(scroller)
    // Room under the tick for its shade: flush with the bottom, it was cut in a straight line.
    dock.lift = px(6)
    scroller.setOnScrollChangeListener { _, _, _, _, _ -> dock.invalidate() }
    dock.key(symbol("check", m3.onSurface), JADE.accent, getString(R.string.ok), true) {
        dock.tick()
        window?.dismiss()
    }
    val framed =
        FrameLayout(this).apply {
            setPadding(px(14), 0, px(14), 0)
            clipChildren = false
            clipToPadding = false
            addView(dock, FrameLayout.LayoutParams(-1, -2))
        }
    val head = text(getString(title), 19f, m3.onSurface, medium = true).apply { setPadding(px(18), px(12), px(18), px(6)) }
    return sheet().setCustomTitle(head).setView(framed).show().also { d ->
        window = d
        d.window?.decorView?.let { it.foreground = SearchBeam(it, 28 * dp, 2 * dp) }
    }
}

/** A row of one of these windows: the living bubble of its [sign], and what it can do said in a [pill]. */
private fun SettingsActivity.windowRow(
    sign: String,
    title: CharSequence,
    summary: CharSequence,
    pill: CharSequence? = null,
    accent: Boolean = false,
    open: (() -> Unit)?,
): View =
    listItem(
        symbol(sign, m3.onPrimaryContainer),
        title,
        summary,
        trailing = pill?.let { statusPill(it, if (accent) m3.on else null) },
        tonalIcon = true,
        onClick = open?.let { act -> { _: View -> act() } },
    )

private fun SettingsActivity.statusPill(label: CharSequence, accent: Int?): TextView =
    text(label, 11f, accent ?: m3.onSurface, medium = true).apply {
        background = if (accent != null) rounded(withAlpha(accent, 0x24), 99 * dp) else frost(99 * dp)
        setPaddingRelative((9 * dp).roundToInt(), (4 * dp).roundToInt(), (9 * dp).roundToInt(), (4 * dp).roundToInt())
    }

private fun SettingsActivity.dashedCardDrawable(radiusPx: Float, strokeColor: Int): GradientDrawable =
    GradientDrawable().apply {
        cornerRadius = radiusPx
        setColor(Color.TRANSPARENT)
        setStroke((1.3f * dp).roundToInt().coerceAtLeast(1), strokeColor, 4f * dp, 3f * dp)
    }
