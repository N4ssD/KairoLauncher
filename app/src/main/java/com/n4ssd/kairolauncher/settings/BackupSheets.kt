package com.n4ssd.kairolauncher.settings

import android.app.AlertDialog
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.n4ssd.kairolauncher.BackupProvider
import com.n4ssd.kairolauncher.EntryActivity
import com.n4ssd.kairolauncher.MainActivity
import com.n4ssd.kairolauncher.R
import com.n4ssd.kairolauncher.SettingsActivity
import com.n4ssd.kairolauncher.home.nowCards
import com.n4ssd.kairolauncher.home.showQuickStart
import com.n4ssd.kairolauncher.importer.importLaunchers
import com.n4ssd.kairolauncher.panel
import com.n4ssd.kairolauncher.importer.readAtMost
import com.n4ssd.kairolauncher.model.INNER_LAYOUT
import com.n4ssd.kairolauncher.importer.MAX_BACKUP_BYTES
import com.n4ssd.kairolauncher.model.RestoreParts
import com.n4ssd.kairolauncher.model.decodeBackup
import com.n4ssd.kairolauncher.restoreBackup
import com.n4ssd.kairolauncher.ui.pressable
import com.n4ssd.kairolauncher.ui.rounded
import com.n4ssd.kairolauncher.ui.text
import com.n4ssd.kairolauncher.ui.tick
import com.n4ssd.kairolauncher.ui.well
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.n4ssd.kairolauncher.ui.chosenCard
import com.n4ssd.kairolauncher.ui.frost
import com.n4ssd.kairolauncher.ui.listItem
import com.n4ssd.kairolauncher.ui.symbol
import com.n4ssd.kairolauncher.ui.RED
import com.n4ssd.kairolauncher.ui.TaskWords
import com.n4ssd.kairolauncher.ui.taskWindow
import com.n4ssd.kairolauncher.restoreWindow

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
            row("download", R.string.import_launcher_backup, importLaunchers()) { pickFile(MainActivity.REQ_DOC) },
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
    var sheetDlg: AlertDialog? = null

    val slotsRow =
        LinearLayout(this).apply {
            isBaselineAligned = false
            val gap = (6 * dp).roundToInt()
            for (i in 0 until 3) {
                val file = autos.getOrNull(i)
                val latest = i == 0 && file != null
                val cardBg =
                    when {
                        latest -> chosenCard(11 * dp)
                        file != null -> frost(11 * dp)
                        else -> dashedCardDrawable(11 * dp, m3.outline)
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
                                    text(slotLabel.uppercase(Locale.getDefault()), 9.5f, m3.onSurfaceVariant, true),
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
                                    if (file != null) m3.onSurface else m3.onSurfaceVariant,
                                    medium = file != null,
                                )
                                .apply { setPadding(0, (3 * dp).roundToInt(), 0, 0) },
                        )
                        addView(
                            text(
                                if (file != null) formatShortTime(file.lastModified())
                                else getString(R.string.backup_slot_empty),
                                10.5f,
                                m3.onSurfaceVariant,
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
                        text(getString(R.string.backup_daily_stage_policy), 11f, m3.onSurfaceVariant),
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                    addView(
                        text(folderNote, 11f, if (fState == FolderState.ERROR) m3.error else m3.onSurfaceVariant)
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
                actionPillRow(
                    title = getString(R.string.restore_auto_none),
                    summary = getString(R.string.restore_auto_none_info),
                    pill = null,
                    onClick = null,
                ),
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
                actionPillRow(
                    title = saved,
                    summary = sub,
                    pill = getString(R.string.restore),
                    accentPill = idx == 0,
                ) {
                    confirmRestoreAuto(file, saved) { sheetDlg?.dismiss() }
                }
            }
        }

    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sheetPreviewStage(stageContent, wallpaper = false))
            addView(
                sheetPanel(listRows),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).roundToInt() },
            )
        }
    sheetDlg = compositeSheet(R.string.backup_daily_title, root, staged = false)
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
    var sheetDlg: AlertDialog? = null

    val phoneNode =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = frost(12 * dp)
            val p = (10 * dp).roundToInt()
            setPadding(p, (8 * dp).roundToInt(), p, (8 * dp).roundToInt())
            addView(text(getString(R.string.backup_folder_node_phone), 12.5f, m3.onSurface, medium = true))
            addView(
                text(
                    resources.getQuantityString(R.plurals.backup_folder_node_copies, autos.size, autos.size),
                    11f,
                    m3.onSurfaceVariant,
                ),
            )
        }

    val arrowColor =
        when (fState) {
            FolderState.SYNCED -> m3.on
            FolderState.ERROR -> m3.error
            else -> m3.onSurfaceVariant
        }
    val arrow =
        text(if (fState == FolderState.ERROR) "✕" else "→", 16f, arrowColor, medium = true).apply {
            gravity = Gravity.CENTER
            setPadding((8 * dp).roundToInt(), 0, (8 * dp).roundToInt(), 0)
        }

    val folderNodeBg =
        when (fState) {
            FolderState.SYNCED -> chosenCard(12 * dp)
            FolderState.ERROR -> frost(12 * dp).apply { setStroke((1.5f * dp).roundToInt(), RED.accent) }
            FolderState.PENDING -> frost(12 * dp)
            FolderState.OFF -> dashedCardDrawable(12 * dp, m3.outline)
        }
    val folderMeta =
        when (fState) {
            FolderState.SYNCED -> getString(R.string.restore_auto_info, formatBackupDate(fSaved))
            FolderState.ERROR -> getString(R.string.backup_folder_stage_err)
            FolderState.PENDING -> getString(R.string.backup_folder_stage_pending)
            FolderState.OFF -> getString(R.string.backup_folder_stage_tap)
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
                        if (fState == FolderState.OFF) m3.onSurfaceVariant else m3.onSurface,
                        medium = true,
                    )
                    .apply {
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    },
            )
            addView(
                text(folderMeta, 11f, if (fState == FolderState.ERROR) m3.error else m3.onSurfaceVariant).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                },
            )
        }

    val statusBadge =
        when (fState) {
            FolderState.SYNCED -> statusPill(getString(R.string.backup_status_synced), m3.on)
            FolderState.ERROR -> statusPill(getString(R.string.backup_status_reconnect), m3.error)
            FolderState.PENDING -> statusPill(getString(R.string.backup_status_ready), null)
            FolderState.OFF -> statusPill(getString(R.string.backup_status_off), null)
        }

    val stageContent =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    isBaselineAligned = false
                    addView(phoneNode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                    addView(arrow)
                    addView(folderNode, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                },
            )
            addView(
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (8 * dp).roundToInt(), 0, 0)
                    addView(
                        text(getString(R.string.backup_folder_stage_note), 11f, m3.onSurfaceVariant),
                        LinearLayout.LayoutParams(0, -2, 1f),
                    )
                    addView(
                        statusBadge,
                        LinearLayout.LayoutParams(-2, -2).apply { marginStart = (8 * dp).roundToInt() },
                    )
                },
            )
        }

    val rows =
        if (fState == FolderState.OFF) {
            listOf(
                actionPillRow(
                    title = getString(R.string.backup_folder_choose),
                    summary = getString(R.string.backup_folder_choose_info),
                    pill = getString(R.string.backup_action_choose),
                ) {
                    sheetDlg?.dismiss()
                    pickFolder()
                },
            )
        } else {
            listOf(
                actionPillRow(
                    title =
                        getString(
                            if (fState == FolderState.ERROR) R.string.backup_folder_reconnect
                            else R.string.backup_folder_change_title,
                        ),
                    summary = getString(R.string.backup_folder_change_info),
                    pill = getString(R.string.backup_action_change),
                ) {
                    sheetDlg?.dismiss()
                    pickFolder()
                },
                actionPillRow(
                    title = getString(R.string.backup_folder_stop_title),
                    summary = getString(R.string.backup_folder_stop_info, fName),
                    pill = getString(R.string.backup_folder_stop),
                ) {
                    store.setBackupFolder(null)
                    sheetDlg?.dismiss()
                    refresh()
                },
            )
        }

    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sheetPreviewStage(stageContent, wallpaper = false))
            addView(
                sheetPanel(rows),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).roundToInt() },
            )
        }
    sheetDlg = compositeSheet(R.string.backup_folder_title, root, staged = false)
}

// ---- Sheet 3: Save a backup ----

private fun SettingsActivity.showSaveBackupSheet() {
    val layout = store.load(looks.sub)
    val changedCount = shareableStyleCount { looks[it] }
    var sheetDlg: AlertDialog? = null

    val stageContent =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(getString(R.string.backup_save_stage_title), 14f, 0xFFFAF9F5.toInt(), medium = true))
            addView(
                text(getString(R.string.backup_save_stage_sub), 12f, withAlpha(0xFFF6F7FB.toInt(), 0xBF)).apply {
                    setPadding(0, (2 * dp).roundToInt(), 0, 0)
                },
            )
            addView(
                HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(
                        LinearLayout(context).apply {
                            setPadding(0, (8 * dp).roundToInt(), 0, 0)
                            val chips =
                                listOf(
                                    resources.getQuantityString(
                                        R.plurals.backup_chip_pages,
                                        layout.pages,
                                        layout.pages,
                                    ),
                                    resources.getQuantityString(
                                        R.plurals.backup_chip_items,
                                        layout.items.size,
                                        layout.items.size,
                                    ),
                                    resources.getQuantityString(
                                        R.plurals.backup_chip_settings,
                                        changedCount,
                                        changedCount,
                                    ),
                                )
                            chips.forEachIndexed { idx, label ->
                                addView(
                                    text(label, 11f, 0xFFF6F7FB.toInt(), medium = true).apply {
                                        background = rounded(withAlpha(Color.WHITE, 0x24), 99 * dp)
                                        setPaddingRelative(
                                            (8 * dp).roundToInt(),
                                            (3 * dp).roundToInt(),
                                            (8 * dp).roundToInt(),
                                            (3 * dp).roundToInt(),
                                        )
                                    },
                                    LinearLayout.LayoutParams(-2, -2).apply {
                                        if (idx > 0) marginStart = (6 * dp).roundToInt()
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }

    val cards =
        twoUpActionCards(
            left =
                ActionCardSpec(
                    title = getString(R.string.backup_save_file_card),
                    summary = getString(R.string.backup_save_file_card_info),
                    graphic = saveCardGraphic(send = false),
                ) {
                    sheetDlg?.dismiss()
                    createBackupFile()
                },
            right =
                ActionCardSpec(
                    title = getString(R.string.backup_send_card),
                    summary = getString(R.string.backup_send_card_info),
                    graphic = saveCardGraphic(send = true),
                ) {
                    sheetDlg?.dismiss()
                    sendBackup()
                },
        )

    val root =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sheetPreviewStage(stageContent, wallpaper = true))
            addView(cards, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).roundToInt() })
        }
    sheetDlg = compositeSheet(R.string.backup_to_file, root, staged = false)
}

// ---- Reusable sheet row & card builders ----

private data class ActionCardSpec(
    val title: String,
    val summary: String,
    val graphic: Drawable? = null,
    val accentBorder: Boolean = false,
    val onClick: () -> Unit,
)

private fun SettingsActivity.twoUpActionCards(left: ActionCardSpec, right: ActionCardSpec): View {
    val gap = (8 * dp).roundToInt()
    return LinearLayout(this).apply {
        isBaselineAligned = false
        listOf(left, right).forEachIndexed { idx, spec ->
            val bg =
                if (spec.accentBorder) chosenCard(14 * dp)
                else frost(14 * dp)
            val card =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    minimumHeight = (56 * dp).roundToInt()
                    val h = (10 * dp).roundToInt()
                    val v = (11 * dp).roundToInt()
                    setPadding(h, v, h, v)
                    background = pressable(bg, 14 * dp)
                    spec.graphic?.let { g ->
                        addView(
                            ImageView(context).apply {
                                setImageDrawable(g)
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            },
                            LinearLayout.LayoutParams(g.intrinsicWidth, g.intrinsicHeight).apply {
                                bottomMargin = (6 * dp).roundToInt()
                            },
                        )
                    }
                    addView(
                        text(spec.title, 13.5f, m3.onSurface, medium = true).apply {
                            gravity = Gravity.CENTER
                        },
                    )
                    addView(
                        text(spec.summary, 11.5f, m3.onSurfaceVariant).apply {
                            gravity = Gravity.CENTER
                            setPadding(0, (2 * dp).roundToInt(), 0, 0)
                        },
                    )
                    setOnClickListener {
                        tick()
                        spec.onClick()
                    }
                }
            addView(
                card,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx > 0) marginStart = gap
                },
            )
        }
    }
}

private fun SettingsActivity.actionPillRow(
    title: CharSequence,
    summary: CharSequence?,
    pill: CharSequence?,
    accentPill: Boolean = false,
    onClick: (() -> Unit)?,
): View =
    LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (54 * dp).roundToInt()
        setPaddingRelative((14 * dp).roundToInt(), (9 * dp).roundToInt(), (14 * dp).roundToInt(), (9 * dp).roundToInt())
        if (onClick != null) {
            background = pressable(null, 12 * dp)
            setOnClickListener {
                tick()
                onClick()
            }
        }
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 14.5f, m3.onSurface, medium = true))
                if (!summary.isNullOrEmpty()) addView(text(summary, 12.5f, m3.onSurfaceVariant))
            },
            LinearLayout.LayoutParams(0, -2, 1f),
        )
        if (!pill.isNullOrEmpty()) {
            addView(
                statusPill(pill, if (accentPill) m3.on else null),
                LinearLayout.LayoutParams(-2, -2).apply { marginStart = (10 * dp).roundToInt() },
            )
        }
    }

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

private fun SettingsActivity.saveCardGraphic(send: Boolean): Drawable =
    canvasDrawable(36f, 28f) { c, w, h ->
        val p =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        val l = 6f * dp
        val t = 3f * dp
        val r = w - 6f * dp
        val b = h - 3f * dp
        p.style = Paint.Style.FILL
        p.color = m3.well
        c.drawRoundRect(l, t, r, b, 3.2f * dp, 3.2f * dp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.35f * dp
        p.color = m3.onSurface
        c.drawRoundRect(l, t, r, b, 3.2f * dp, 3.2f * dp, p)

        val cx = w / 2f
        p.strokeWidth = 1.5f * dp
        if (!send) {
            p.color = m3.signalInk
            c.drawLine(cx, 8.5f * dp, cx, 16.5f * dp, p)
            c.drawLine(cx - 3.4f * dp, 13.5f * dp, cx, 16.8f * dp, p)
            c.drawLine(cx + 3.4f * dp, 13.5f * dp, cx, 16.8f * dp, p)
            p.color = m3.onSurfaceVariant
            c.drawLine(cx - 5f * dp, 20f * dp, cx + 5f * dp, 20f * dp, p)
        } else {
            p.color = m3.onSurface
            c.drawLine(cx, 17.5f * dp, cx, 9.2f * dp, p)
            c.drawLine(cx - 3.4f * dp, 12.4f * dp, cx, 9f * dp, p)
            c.drawLine(cx + 3.4f * dp, 12.4f * dp, cx, 9f * dp, p)
            p.style = Paint.Style.FILL
            p.color = m3.on
            c.drawCircle(r - 4.5f * dp, b - 5f * dp, 2.3f * dp, p)
        }
    }
