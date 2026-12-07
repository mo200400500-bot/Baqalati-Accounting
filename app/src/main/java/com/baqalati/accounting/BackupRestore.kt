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
        database.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { }
        database.close()
        File(liveDb.absolutePath + "-wal").delete()
        File(liveDb.absolutePath + "-shm").delete()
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
                }
            }
        } finally { database.writableDatabase }
    }

    fun restore(context: Context, database: BaqalatiDatabase, uri: Uri) {
        val tempDb = File(context.cacheDir, "baqalati-restore.db")
        val tempSettings = File(context.cacheDir, "baqalati-restore-settings.json")
        val tempLogo = File(context.cacheDir, "baqalati-restore-logo.png")
        tempDb.delete()
        tempSettings.delete()
        tempLogo.delete()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when (entry.name) {
                        "baqalati.db" -> FileOutputStream(tempDb).use { zip.copyTo(it) }
                        "settings.json" -> FileOutputStream(tempSettings).use { zip.copyTo(it) }
                        "custom_store_logo.png" -> FileOutputStream(tempLogo).use { zip.copyTo(it) }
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
            val version = checkDb.version
            check(version in 1..8) { "إصدار قاعدة البيانات غير متوافق: $version" }
            val requiredTables = listOf("products", "parties", "invoices", "invoice_items", "cash_entries")
            val tableCount = checkDb.rawQuery(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN (${requiredTables.joinToString(",") { "'${it}'" }})", null
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            check(tableCount == requiredTables.size) { "قاعدة البيانات لا تخص تطبيق بقالتي أو ينقصها بعض الجداول" }
        } finally {
            checkDb.close()
        }

        val restoredSettings = if (tempSettings.exists()) JSONObject(tempSettings.readText(Charsets.UTF_8)) else JSONObject()
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val previousSettings = JSONObject()
        prefs.all.forEach { (key, value) ->
            when (value) {
                is Set<*> -> previousSettings.put(key, JSONArray(value.toList()))
                is String, is Boolean, is Int, is Long, is Float -> previousSettings.put(key, value)
            }
        }
        val logoFile = File(context.filesDir, "custom_store_logo.png")
        val previousLogo = File(context.cacheDir, "baqalati-previous-logo.png")
        val liveDb = context.getDatabasePath("baqalati.db")
        liveDb.parentFile?.mkdirs()
        val stagedDb = File(liveDb.parentFile, "baqalati.db.restore")
        val previousDb = File(liveDb.parentFile, "baqalati.db.previous")
        check(!previousDb.exists()) { "يوجد ملف استعادة سابق محفوظ؛ لن أحذفه حتى لا أفقد بياناتك" }
        check(!previousLogo.exists()) { "يوجد ملف شعار احتياطي سابق؛ لن أستبدله تلقائياً" }
        stagedDb.delete()
        tempDb.copyTo(stagedDb, overwrite = true)
        if (logoFile.exists()) logoFile.copyTo(previousLogo, overwrite = true)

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
            val keys = restoredSettings.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                when (val value = restoredSettings.get(key)) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Double -> editor.putFloat(key, value.toFloat())
                    is String -> editor.putString(key, value)
                    is JSONArray -> {
                        val restoredSet = mutableSetOf<String>()
                        for (i in 0 until value.length()) restoredSet.add(value.getString(i))
                        editor.putStringSet(key, restoredSet)
                    }
                }
            }
            check(editor.commit()) { "تعذر استبدال إعدادات التطبيق" }

            if (tempLogo.exists()) {
                tempLogo.copyTo(logoFile, overwrite = true)
            } else {
                logoFile.delete()
            }
            previousDb.delete()
            previousLogo.delete()
        } catch (failure: Throwable) {
            runCatching { database.close() }
            if (installedNewDb) liveDb.delete()
            if (movedPreviousDb && previousDb.exists()) previousDb.renameTo(liveDb)
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            runCatching { database.writableDatabase }
            val restoreEditor = prefs.edit().clear()
            val oldKeys = previousSettings.keys()
            while (oldKeys.hasNext()) {
                val key = oldKeys.next()
                when (val value = previousSettings.get(key)) {
                    is Boolean -> restoreEditor.putBoolean(key, value)
                    is Int -> restoreEditor.putInt(key, value)
                    is Long -> restoreEditor.putLong(key, value)
                    is Double -> restoreEditor.putFloat(key, value.toFloat())
                    is String -> restoreEditor.putString(key, value)
                    is JSONArray -> {
                        val restoredSet = mutableSetOf<String>()
                        for (i in 0 until value.length()) restoredSet.add(value.getString(i))
                        restoreEditor.putStringSet(key, restoredSet)
                    }
                }
            }
            restoreEditor.commit()
            if (previousLogo.exists()) previousLogo.copyTo(logoFile, overwrite = true) else logoFile.delete()
            previousLogo.delete()
            throw failure
        } finally {
            stagedDb.delete()
            tempDb.delete()
            tempSettings.delete()
            tempLogo.delete()
        }
    }
}
