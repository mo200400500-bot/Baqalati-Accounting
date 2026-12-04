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
        val liveDb = context.getDatabasePath("baqalati.db")
        check(liveDb.exists()) { "قاعدة البيانات غير موجودة" }
        database.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { }
        val settings = JSONObject()
        context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE).all.forEach { (key, value) ->
            when (value) {
                is Set<*> -> settings.put(key, JSONArray(value.toList()))
                is String, is Boolean, is Int, is Long, is Float -> settings.put(key, value)
                else -> Unit
            }
        }
        context.contentResolver.openOutputStream(uri)?.use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("baqalati.db"))
                FileInputStream(liveDb).use { it.copyTo(zip) }
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("settings.json"))
                zip.write(settings.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } ?: error("تعذر إنشاء ملف النسخة الاحتياطية")
    }

    fun restore(context: Context, database: BaqalatiDatabase, uri: Uri) {
        val tempDb = File(context.cacheDir, "baqalati-restore.db")
        val tempSettings = File(context.cacheDir, "baqalati-restore-settings.json")
        tempDb.delete()
        tempSettings.delete()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when (entry.name) {
                        "baqalati.db" -> FileOutputStream(tempDb).use { zip.copyTo(it) }
                        "settings.json" -> FileOutputStream(tempSettings).use { zip.copyTo(it) }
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
            check(version in 1..3) { "إصدار قاعدة البيانات غير متوافق: $version" }
            val hasProducts = checkDb.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='products'", null
            ).use { it.moveToFirst() }
            check(hasProducts) { "قاعدة البيانات لا تخص تطبيق بقالتي" }
        } finally {
            checkDb.close()
        }

        val restoredSettings = if (tempSettings.exists()) JSONObject(tempSettings.readText(Charsets.UTF_8)) else null

        database.close()
        val liveDb = context.getDatabasePath("baqalati.db")
        liveDb.parentFile?.mkdirs()
        val stagedDb = File(liveDb.parentFile, "baqalati.db.restore")
        val previousDb = File(liveDb.parentFile, "baqalati.db.previous")
        stagedDb.delete()
        previousDb.delete()
        tempDb.copyTo(stagedDb, overwrite = true)
        if (liveDb.exists()) check(liveDb.renameTo(previousDb)) { "تعذر حفظ قاعدة البيانات الحالية قبل الاستعادة" }
        if (!stagedDb.renameTo(liveDb)) {
            previousDb.renameTo(liveDb)
            error("تعذر تثبيت النسخة المستعادة")
        }
        File(liveDb.absolutePath + "-wal").delete()
        File(liveDb.absolutePath + "-shm").delete()
        try {
            database.writableDatabase
            previousDb.delete()
        } catch (failure: Throwable) {
            liveDb.delete()
            previousDb.renameTo(liveDb)
            database.writableDatabase
            throw failure
        }

        if (restoredSettings != null) {
            val editor = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE).edit().clear()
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
            check(editor.commit()) { "تمت استعادة البيانات لكن تعذر حفظ الإعدادات" }
        }
        tempDb.delete()
        tempSettings.delete()
    }
}
