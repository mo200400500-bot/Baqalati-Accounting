package com.baqalati.accounting

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupRestore {
    fun export(context: Context, database: BaqalatiDatabase, uri: Uri) {
        val output = context.contentResolver.openOutputStream(uri) ?: error("تعذر إنشاء ملف النسخة الاحتياطية")
        exportToStream(context, database, output)
    }

    fun exportToFile(context: Context, database: BaqalatiDatabase, file: File) {
        file.parentFile?.mkdirs()
        exportToStream(context, database, FileOutputStream(file))
    }

    private fun exportToStream(context: Context, database: BaqalatiDatabase, output: java.io.OutputStream) {
        val liveDb = context.getDatabasePath("baqalati.db")
        check(liveDb.exists()) { "قاعدة البيانات غير موجودة" }
        val settings = JSONObject()
        context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE).all.forEach { (key, value) ->
            when (value) {
                is Set<*> -> settings.put(key, JSONArray(value.toList()))
                is String, is Boolean, is Int, is Long, is Float -> settings.put(key, value)
                else -> Unit
            }
        }
        context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE).all.forEach { (key, value) ->
            when (value) {
                is String, is Boolean, is Int, is Long, is Float -> settings.put("store_branding:$key", value)
                else -> Unit
            }
        }
        database.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
            check(cursor.moveToFirst() && cursor.columnCount >= 3) {
                "تعذر التحقق من حفظ معاملات قاعدة البيانات"
            }
            val busy = cursor.getInt(0)
            val logFrames = cursor.getInt(1)
            val checkpointedFrames = cursor.getInt(2)
            check(busy == 0 && (logFrames < 0 || checkpointedFrames >= logFrames)) {
                "تعذر إكمال حفظ معاملات قاعدة البيانات؛ أُلغيت عملية النسخ لحماية البيانات"
            }
        }
        database.close()
        try {
            output.use { stream ->
                ZipOutputStream(stream).use { zip ->
                    zip.putNextEntry(ZipEntry("baqalati.db"))
                    FileInputStream(liveDb).use { it.copyTo(zip) }
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("settings.json"))
                    zip.write(settings.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    val logo = File(context.filesDir, "custom_store_logo.png")
                    if (logo.exists() && logo.length() > 0) {
                        zip.putNextEntry(ZipEntry("custom_store_logo.png"))
                        FileInputStream(logo).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    val background = File(context.filesDir, "custom_store_background.png")
                    if (background.exists() && background.length() > 0) {
                        zip.putNextEntry(ZipEntry("custom_store_background.png"))
                        FileInputStream(background).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        } finally { database.writableDatabase }
    }

    fun restore(context: Context, database: BaqalatiDatabase, uri: Uri) {
        val tempDb = File(context.cacheDir, "baqalati-restore.db")
        val tempSettings = File(context.cacheDir, "baqalati-restore-settings.json")
        val tempLogo = File(context.cacheDir, "baqalati-restore-logo.png")
        val tempBackground = File(context.cacheDir, "baqalati-restore-background.png")
        tempDb.delete()
        tempSettings.delete()
        tempLogo.delete()
        tempBackground.delete()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when (entry.name) {
                        "baqalati.db" -> FileOutputStream(tempDb).use { zip.copyTo(it) }
                        "settings.json" -> FileOutputStream(tempSettings).use { zip.copyTo(it) }
                        "custom_store_logo.png" -> FileOutputStream(tempLogo).use { zip.copyTo(it) }
                        "custom_store_background.png" -> FileOutputStream(tempBackground).use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("تعذر قراءة ملف النسخة الاحتياطية")

        check(tempDb.exists() && tempDb.length() > 0) { "الملف لا يحتوي قاعدة بيانات بقالتي" }
        val checkDb = SQLiteDatabase.openDatabase(tempDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val integrity = checkDb.rawQuery("PRAGMA integrity_check", null).use {
                if (it.moveToFirst()) it.getString(0) else "failed"
            }
            check(integrity == "ok") { "النسخة الاحتياطية تالفة: $integrity" }

            val foreignKeyErrors = checkDb.rawQuery("PRAGMA foreign_key_check", null).use {
                it.count
            }
            check(foreignKeyErrors == 0) {
                "النسخة الاحتياطية تحتوي على علاقات سجلات غير سليمة: $foreignKeyErrors"
            }

            val version = checkDb.version
            check(version == 9) {
                "إصدار قاعدة البيانات غير متوافق مع النسخة الحالية: $version"
            }
            val requiredTables = listOf(
                "products", "product_units", "parties", "invoices",
                "invoice_items", "stock_movements", "cash_entries",
                "journal_entries", "journal_vouchers", "expenses",
                "currencies", "cash_accounts", "party_balances",
                "annual_closings", "annual_opening_balances"
            )
            val tableCount = checkDb.rawQuery(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN (${requiredTables.joinToString(",") { "'${it}'" }})", null
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            check(tableCount == requiredTables.size) { "قاعدة البيانات لا تخص تطبيق بقالتي أو ينقصها بعض الجداول" }
        } finally {
            checkDb.close()
        }

        val restoredSettings = if (tempSettings.exists()) JSONObject(tempSettings.readText(Charsets.UTF_8)) else JSONObject()
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val storePrefs = context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE)
        val previousSettings = JSONObject()
        fun savePrefsSnapshot(source: android.content.SharedPreferences, prefix: String = "") {
            source.all.forEach { (key, value) ->
                when (value) {
                    is Set<*> -> previousSettings.put(prefix + key, JSONArray(value.toList()))
                    is String, is Boolean, is Int, is Long, is Float -> previousSettings.put(prefix + key, value)
                }
            }
        }
        savePrefsSnapshot(prefs)
        savePrefsSnapshot(storePrefs, "store_branding:")
        val logoFile = File(context.filesDir, "custom_store_logo.png")
        val previousLogo = File(context.cacheDir, "baqalati-previous-logo.png")
        val backgroundFile = File(context.filesDir, "custom_store_background.png")
        val previousBackground = File(context.cacheDir, "baqalati-previous-background.png")
        val liveDb = context.getDatabasePath("baqalati.db")
        liveDb.parentFile?.mkdirs()
        val stagedDb = File(liveDb.parentFile, "baqalati.db.restore")
        val previousDb = File(liveDb.parentFile, "baqalati.db.previous")
        check(!previousDb.exists()) { "يوجد ملف استعادة سابق محفوظ؛ لن أحذفه حتى لا أفقد بياناتك" }
        check(!previousLogo.exists()) { "يوجد ملف شعار احتياطي سابق؛ لن أستبدله تلقائياً" }
        check(!previousBackground.exists()) { "يوجد ملف خلفية احتياطي سابق؛ لن أستبدله تلقائياً" }
        stagedDb.delete()
        tempDb.copyTo(stagedDb, overwrite = true)
        if (logoFile.exists()) logoFile.copyTo(previousLogo, overwrite = true)
        if (backgroundFile.exists()) backgroundFile.copyTo(previousBackground, overwrite = true)

        database.close()
        File(liveDb.absolutePath + "-wal").delete()
        File(liveDb.absolutePath + "-shm").delete()
        var movedPreviousDb = false
        var installedNewDb = false
        try {
            if (liveDb.exists()) {
                check(liveDb.renameTo(previousDb)) { "تعذر حفظ قاعدة البيانات الحالية قبل الاستعادة" }
                movedPreviousDb = true
            }
            check(stagedDb.renameTo(liveDb)) { "تعذر تثبيت النسخة المستعادة" }
            installedNewDb = true
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            database.writableDatabase

            val editor = prefs.edit().clear()
            val storeEditor = storePrefs.edit().clear()
            val keys = restoredSettings.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val isStoreKey = key.startsWith("store_branding:")
                val targetKey = if (isStoreKey) key.removePrefix("store_branding:") else key
                val target = if (isStoreKey) storeEditor else editor
                when (val value = restoredSettings.get(key)) {
                    is Boolean -> target.putBoolean(targetKey, value)
                    is Int -> target.putInt(targetKey, value)
                    is Long -> target.putLong(targetKey, value)
                    is Double -> target.putFloat(targetKey, value.toFloat())
                    is String -> target.putString(targetKey, value)
                    is JSONArray -> {
                        val restoredSet = mutableSetOf<String>()
                        for (i in 0 until value.length()) restoredSet.add(value.getString(i))
                        target.putStringSet(targetKey, restoredSet)
                    }
                }
            }
            check(editor.commit() && storeEditor.commit()) { "تعذر استبدال إعدادات التطبيق" }

            // لا تستبدل الصور الحالية إذا لم تتضمن النسخة الاحتياطية صوراً.
            if (tempLogo.exists()) {
                tempLogo.copyTo(logoFile, overwrite = true)
            }
            if (tempBackground.exists()) {
                tempBackground.copyTo(backgroundFile, overwrite = true)
            }
            previousDb.delete()
            previousLogo.delete()
            previousBackground.delete()
        } catch (failure: Throwable) {
            runCatching { database.close() }
            if (installedNewDb) liveDb.delete()
            if (movedPreviousDb && previousDb.exists()) previousDb.renameTo(liveDb)
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            runCatching { database.writableDatabase }
            val restoreEditor = prefs.edit().clear()
            val restoreStoreEditor = storePrefs.edit().clear()
            val oldKeys = previousSettings.keys()
            while (oldKeys.hasNext()) {
                val key = oldKeys.next()
                val isStoreKey = key.startsWith("store_branding:")
                val targetKey = if (isStoreKey) key.removePrefix("store_branding:") else key
                val target = if (isStoreKey) restoreStoreEditor else restoreEditor
                when (val value = previousSettings.get(key)) {
                    is Boolean -> target.putBoolean(targetKey, value)
                    is Int -> target.putInt(targetKey, value)
                    is Long -> target.putLong(targetKey, value)
                    is Double -> target.putFloat(targetKey, value.toFloat())
                    is String -> target.putString(targetKey, value)
                    is JSONArray -> {
                        val restoredSet = mutableSetOf<String>()
                        for (i in 0 until value.length()) restoredSet.add(value.getString(i))
                        target.putStringSet(targetKey, restoredSet)
                    }
                }
            }
            restoreEditor.commit()
            restoreStoreEditor.commit()
            if (previousLogo.exists()) previousLogo.copyTo(logoFile, overwrite = true) else logoFile.delete()
            if (previousBackground.exists()) previousBackground.copyTo(backgroundFile, overwrite = true) else backgroundFile.delete()
            // الاحتفاظ بملفات التراجع بعد الفشل لحماية بيانات المتجر.
            throw failure
        } finally {
            stagedDb.delete()
            tempDb.delete()
            tempSettings.delete()
            tempLogo.delete()
            tempBackground.delete()
        }
    }
}
