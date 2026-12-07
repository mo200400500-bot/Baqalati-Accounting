package com.baqalati.accounting

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AutomaticBackupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): androidx.work.ListenableWorker.Result {
        val prefs = applicationContext.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("automatic_backup_enabled", false)) return androidx.work.ListenableWorker.Result.success()
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val localDir = File(applicationContext.filesDir, "automatic-backups").apply { mkdirs() }
            val db = BaqalatiDatabase(applicationContext)
            try {
                BackupRestore.exportToFile(applicationContext, db, File(localDir, "Baqalati-$stamp.zip"))
                localDir.listFiles()?.filter { it.isFile && it.name.endsWith(".zip") }
                    ?.sortedByDescending { it.lastModified() }?.drop(30)?.forEach { it.delete() }
                val treeText = prefs.getString("automatic_backup_tree_uri", null)
                if (!treeText.isNullOrBlank()) {
                    val tree = Uri.parse(treeText)
                    val rootId = DocumentsContract.getTreeDocumentId(tree)
                    val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
                    val target = DocumentsContract.createDocument(applicationContext.contentResolver, root, "application/zip", "Baqalati-$stamp.zip")
                    check(target != null) { "تعذر إنشاء ملف النسخة في الوجهة المختارة" }
                    BackupRestore.export(applicationContext, db, target)
                }
            } finally { db.close() }
            if (prefs.getBoolean("automatic_backup_enabled", false)) {
                scheduleFollowing(applicationContext, prefs.getString("automatic_backup_time", "02:00") ?: "02:00")
            }
            NotificationsHelper.notifyOperation(applicationContext, "اكتمل النسخ الاحتياطي", "تم حفظ نسخة بقالتي محلياً${if (prefs.getString("automatic_backup_tree_uri", null).isNullOrBlank()) "" else " وفي المجلد الخارجي المختار"}.")
            androidx.work.ListenableWorker.Result.success()
        } catch (failure: Throwable) {
            NotificationsHelper.notifyOperation(applicationContext, "تعذر النسخ الاحتياطي", failure.message ?: "سيعيد النظام المحاولة تلقائياً.")
            androidx.work.ListenableWorker.Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "baqalati_daily_backup"
        fun scheduleNext(context: Context, time: String) {
            val parts = time.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 2
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            val delay = (next.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val request = OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
        }
        private fun scheduleFollowing(context: Context, time: String) {
            val parts = time.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 2
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            val delay = (next.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val request = OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun cancel(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME) }
    }
}
