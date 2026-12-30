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
    private const val MAX_DATABASE_BYTES = 512L * 1024L * 1024L
    private const val MAX_SETTINGS_BYTES = 4L * 1024L * 1024L
    private const val MAX_IMAGE_BYTES = 20L * 1024L * 1024L
    private const val VALIDATION_DATABASE_NAME = "baqalati-restore-validation.db"

    // Keep the original core-table gate; version-specific tables (notably invoice_items from v3) are added below.
    private val requiredTables = setOf("products", "parties", "invoices", "stock_movements", "cash_entries", "journal_entries")

    private val schemaByVersion = mapOf(
        1 to mapOf(
            "products" to setOf("id", "name", "sku", "unit", "cost", "price", "qty", "min_qty", "active"),
            "parties" to setOf("id", "name", "phone", "type", "balance"),
            "invoices" to setOf("id", "number", "type", "party_id", "product_id", "qty", "unit_price", "total", "paid", "cost_total", "created_at"),
            "stock_movements" to setOf("id", "product_id", "qty_change", "unit_cost", "source", "source_id", "created_at"),
            "cash_entries" to setOf("id", "type", "amount", "note", "source", "source_id", "created_at"),
            "journal_entries" to setOf("id", "source", "source_id", "account", "debit", "credit", "created_at")
        ),
        2 to mapOf("cash_entries" to setOf("party_id", "party_type")),
        3 to mapOf("invoice_items" to setOf("id", "invoice_id", "product_id", "qty", "unit_price", "total", "cost_total")),
        4 to mapOf("expenses" to setOf("id", "title", "category", "amount", "party_name", "from_cash", "note", "created_at")),
        5 to mapOf(
            "products" to setOf("category"),
            "invoice_items" to setOf("unit_name"),
            "product_units" to setOf("id", "product_id", "unit_name", "factor", "price", "barcode")
        ),
        6 to mapOf(
            "currencies" to setOf("code", "name", "rate_to_yer", "active"),
            "cash_accounts" to setOf("currency_code", "balance"),
            "party_balances" to setOf("party_id", "currency_code", "balance"),
            "invoices" to setOf("currency_code", "exchange_rate"),
            "cash_entries" to setOf("currency_code", "exchange_rate"),
            "journal_entries" to setOf("currency_code", "exchange_rate"),
            "expenses" to setOf("currency_code", "exchange_rate")
        ),
        7 to mapOf("annual_closings" to setOf("fiscal_year", "period_start", "period_end", "closed_at", "sales", "purchases", "cost_of_sales", "expenses", "net_profit", "cash_balance", "stock_value", "customer_debt", "supplier_debt")),
        8 to mapOf("annual_opening_balances" to setOf("id", "fiscal_year", "account_type", "account_id", "currency_code", "quantity", "amount", "base_amount", "created_at")),
        9 to mapOf("journal_vouchers" to setOf("id", "number", "description", "reference", "created_at")),
        10 to mapOf(
            "organization_profile" to setOf("id", "organization_uuid", "name", "created_at"),
            "sync_installation" to setOf("id", "device_uuid", "created_at"),
            "sync_outbox" to setOf("id", "event_uuid", "entity_table", "entity_uuid", "operation", "created_at", "status", "attempts", "last_error"),
            "sync_conflicts" to setOf("id", "entity_table", "entity_uuid", "local_payload", "remote_payload", "detected_at", "resolution")
        ),
        11 to mapOf("sync_outbox" to setOf("payload", "organization_uuid", "device_uuid", "actor_user_id")),
        12 to mapOf(
            "sync_outbox" to setOf("base_version"),
            "sync_entity_versions" to setOf("entity_table", "entity_uuid", "version"),
            "sync_apply_state" to setOf("id", "applying"),
            "sync_inbox" to setOf("remote_id", "event_uuid", "payload", "received_at", "applied", "apply_error"),
            "sync_runtime" to setOf("id", "pull_cursor", "last_sync_at", "last_error")
        ),
        15 to mapOf("organization_profile" to setOf("cloud_linked")),
        16 to mapOf(
            "invoice_items" to setOf("unit_factor", "base_qty"),
            "stock_movements" to setOf("value_delta")
        )
    )

    private val currentSchema = mapOf(
        "products" to setOf("id", "name", "sku", "category", "unit", "cost", "price", "qty", "min_qty", "active", "sync_uuid"),
        "product_units" to setOf("id", "product_id", "unit_name", "factor", "price", "barcode", "sync_uuid"),
        "parties" to setOf("id", "name", "phone", "type", "balance", "sync_uuid"),
        "invoices" to setOf("id", "number", "type", "party_id", "product_id", "qty", "unit_price", "total", "paid", "cost_total", "created_at", "currency_code", "exchange_rate", "sync_uuid"),
        "invoice_items" to setOf("id", "invoice_id", "product_id", "unit_name", "qty", "unit_price", "total", "cost_total", "unit_factor", "base_qty", "sync_uuid"),
        "stock_movements" to setOf("id", "product_id", "qty_change", "unit_cost", "source", "source_id", "created_at", "value_delta", "sync_uuid"),
        "cash_entries" to setOf("id", "type", "amount", "note", "source", "source_id", "created_at", "party_id", "party_type", "currency_code", "exchange_rate", "sync_uuid"),
        "journal_entries" to setOf("id", "source", "source_id", "account", "debit", "credit", "created_at", "currency_code", "exchange_rate", "sync_uuid"),
        "journal_vouchers" to setOf("id", "number", "description", "reference", "created_at", "sync_uuid"),
        "expenses" to setOf("id", "title", "category", "amount", "party_name", "from_cash", "note", "created_at", "currency_code", "exchange_rate", "sync_uuid"),
        "currencies" to setOf("code", "name", "rate_to_yer", "active", "sync_uuid"),
        "cash_accounts" to setOf("currency_code", "balance", "sync_uuid"),
        "party_balances" to setOf("party_id", "currency_code", "balance", "sync_uuid"),
        "annual_closings" to setOf("fiscal_year", "period_start", "period_end", "closed_at", "sales", "purchases", "cost_of_sales", "expenses", "net_profit", "cash_balance", "stock_value", "customer_debt", "supplier_debt", "sync_uuid"),
        "annual_opening_balances" to setOf("id", "fiscal_year", "account_type", "account_id", "currency_code", "quantity", "amount", "base_amount", "created_at", "sync_uuid"),
        "organization_profile" to setOf("id", "organization_uuid", "name", "created_at", "cloud_linked"),
        "sync_installation" to setOf("id", "device_uuid", "created_at"),
        "sync_outbox" to setOf("id", "event_uuid", "entity_table", "entity_uuid", "operation", "created_at", "status", "attempts", "last_error", "payload", "organization_uuid", "device_uuid", "actor_user_id", "base_version"),
        "sync_conflicts" to setOf("id", "entity_table", "entity_uuid", "local_payload", "remote_payload", "detected_at", "resolution"),
        "sync_entity_versions" to setOf("entity_table", "entity_uuid", "version"),
        "sync_apply_state" to setOf("id", "applying"),
        "sync_inbox" to setOf("remote_id", "event_uuid", "payload", "received_at", "applied", "apply_error"),
        "sync_runtime" to setOf("id", "pull_cursor", "last_sync_at", "last_error")
    )

    private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> =
        db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            buildSet {
                val index = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) add(cursor.getString(index))
            }
        }

    private fun validateSchema(db: SQLiteDatabase, expected: Map<String, Set<String>>, stage: String) {
        expected.forEach { (table, requiredColumns) ->
            val actual = tableColumns(db, table)
            check(actual.isNotEmpty()) { "$stage: الجدول المطلوب مفقود: $table" }
            val missing = requiredColumns - actual
            check(missing.isEmpty()) { "$stage: أعمدة مفقودة في $table: ${missing.sorted().joinToString()}" }
        }
    }

    private val syncEntities = listOf(
        "products", "product_units", "parties", "invoices", "invoice_items", "stock_movements",
        "cash_entries", "journal_entries", "journal_vouchers", "expenses", "currencies",
        "cash_accounts", "party_balances", "annual_closings", "annual_opening_balances"
    )

    private fun validateCurrentConstraints(db: SQLiteDatabase) {
        val requiredForeignKeys = mapOf(
            "product_units" to setOf("product_id" to "products"),
            "invoices" to setOf("party_id" to "parties", "product_id" to "products"),
            "invoice_items" to setOf("invoice_id" to "invoices", "product_id" to "products"),
            "party_balances" to setOf("party_id" to "parties")
        )
        requiredForeignKeys.forEach { (table, required) ->
            val actual = db.rawQuery("PRAGMA foreign_key_list(`$table`)", null).use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("from")) to cursor.getString(cursor.getColumnIndexOrThrow("table")))
                }
            }
            check(actual.containsAll(required)) { "المخطط النهائي: قيود العلاقات الخارجية ناقصة في $table" }
        }

        val requiredIndexes = setOf(
            "idx_annual_opening_year", "idx_invoice_date", "idx_invoice_items_invoice", "idx_stock_product",
            "idx_journal_source", "idx_cash_party_date", "idx_expenses_date", "idx_product_units_pid",
            "idx_sync_outbox_pending", "idx_sync_outbox_org_device", "idx_sync_inbox_pending"
        ) + syncEntities.map { "idx_${it}_sync_uuid" }
        val actualIndexes = db.rawQuery("SELECT name FROM sqlite_master WHERE type='index'", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        val missingIndexes = requiredIndexes - actualIndexes
        check(missingIndexes.isEmpty()) { "المخطط النهائي: فهارس مطلوبة مفقودة: ${missingIndexes.sorted().joinToString()}" }

        val requiredTriggers = syncEntities.flatMap { table ->
            listOf("insert", "update", "delete").map { operation -> "trg_sync_${table}_$operation" }
        }.toSet()
        val actualTriggers = db.rawQuery("SELECT name FROM sqlite_master WHERE type='trigger'", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        val missingTriggers = requiredTriggers - actualTriggers
        check(missingTriggers.isEmpty()) { "المخطط النهائي: مشغلات المزامنة مطلوبة لكنها مفقودة: ${missingTriggers.sorted().joinToString()}" }
    }

    private fun validateIntegrity(db: SQLiteDatabase, stage: String) {
        val integrity = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        check(integrity.size == 1 && integrity.single() == "ok") {
            "$stage: فشل فحص سلامة SQLite: ${integrity.joinToString().take(500)}"
        }
        val foreignKeyError = db.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
            if (cursor.moveToFirst()) "${cursor.getString(0)} rowid=${if (cursor.isNull(1)) "NULL" else cursor.getString(1)} parent=${cursor.getString(2)} fk=${cursor.getString(3)}" else null
        }
        check(foreignKeyError == null) { "$stage: علاقة مفتاح خارجي غير سليمة: $foreignKeyError" }
    }

    /** Validates the archive's original schema, migrates a disposable copy, then validates the current schema. */
    internal fun validateAndMigrateDatabaseCopy(context: Context, sourceDb: File): File {
        check(sourceDb.exists() && sourceDb.length() in 1L..MAX_DATABASE_BYTES) { "حجم قاعدة البيانات الاحتياطية غير صالح" }
        val source = SQLiteDatabase.openDatabase(sourceDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        val sourceVersion: Int
        try {
            sourceVersion = source.version
            check(sourceVersion in 1..BAQALATI_DATABASE_VERSION) {
                "إصدار قاعدة البيانات غير مدعوم: $sourceVersion (المدعوم 1–$BAQALATI_DATABASE_VERSION)"
            }
            validateIntegrity(source, "النسخة الأصلية")
            val versionStages = schemaByVersion.filterKeys { it <= sourceVersion }.values
            val expectedTables = requiredTables + versionStages.flatMap { it.keys }
            val actualTables = source.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            val missingTables = expectedTables - actualTables
            check(missingTables.isEmpty()) { "مخطط الإصدار $sourceVersion: جداول مطلوبة مفقودة: ${missingTables.sorted().joinToString()}" }
            val expected = linkedMapOf<String, Set<String>>()
            versionStages.forEach { stage ->
                stage.forEach { (table, columns) -> expected[table] = expected[table].orEmpty() + columns }
            }
            validateSchema(source, expected, "مخطط الإصدار $sourceVersion")
            if (sourceVersion >= 10) {
                validateSchema(source, syncEntities.associateWith { setOf("sync_uuid") }, "مخطط المزامنة للإصدار $sourceVersion")
            }
            if (sourceVersion >= 14) {
                val requiredTriggers = syncEntities.flatMap { table ->
                    listOf("insert", "update", "delete").map { operation -> "trg_sync_${table}_$operation" }
                }.toSet()
                val actualTriggers = source.rawQuery("SELECT name FROM sqlite_master WHERE type='trigger'", null).use { cursor ->
                    buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
                }
                val missingTriggers = requiredTriggers - actualTriggers
                check(missingTriggers.isEmpty()) { "مخطط الإصدار $sourceVersion: مشغلات المزامنة مفقودة: ${missingTriggers.sorted().joinToString()}" }
            }
        } finally {
            source.close()
        }

        val validationFile = context.getDatabasePath(VALIDATION_DATABASE_NAME)
        validationFile.parentFile?.mkdirs()
        context.deleteDatabase(VALIDATION_DATABASE_NAME)
        try {
            sourceDb.copyTo(validationFile, overwrite = true)
        } catch (failure: Throwable) {
            context.deleteDatabase(VALIDATION_DATABASE_NAME)
            throw IllegalArgumentException("تعذر تجهيز نسخة مؤقتة للتحقق من قاعدة البيانات", failure)
        }
        val migrationHelper = BaqalatiDatabase(context, VALIDATION_DATABASE_NAME)
        try {
            val migrated = migrationHelper.writableDatabase
            check(migrated.version == BAQALATI_DATABASE_VERSION) { "لم تكتمل ترقية قاعدة البيانات إلى الإصدار $BAQALATI_DATABASE_VERSION" }
            validateIntegrity(migrated, "بعد الترحيل")
            validateSchema(migrated, currentSchema, "المخطط النهائي")
            validateCurrentConstraints(migrated)
            checkpointWal(migrated, "للنسخة المؤقتة")
        } catch (failure: Throwable) {
            migrationHelper.close()
            context.deleteDatabase(VALIDATION_DATABASE_NAME)
            throw IllegalArgumentException("تعذر ترحيل النسخة الاحتياطية بأمان: ${failure.message ?: "خطأ غير معروف"}", failure)
        }
        migrationHelper.close()
        File(validationFile.absolutePath + "-wal").delete()
        File(validationFile.absolutePath + "-shm").delete()
        return validationFile
    }

    private fun checkpointWal(db: SQLiteDatabase, stage: String) {
        db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
            check(cursor.moveToFirst()) { "تعذر التحقق من WAL $stage" }
            val busy = cursor.getInt(0)
            val logFrames = cursor.getInt(1)
            val checkpointedFrames = cursor.getInt(2)
            check(busy == 0 && (logFrames < 0 || checkpointedFrames >= logFrames)) {
                "تعذر إكمال ترحيل سجل WAL $stage؛ أعد المحاولة بعد إغلاق العمليات الأخرى"
            }
        }
    }

    private fun copyZipEntryBounded(zip: ZipInputStream, target: File, maxBytes: Long) {
        var copied = 0L
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = zip.read(buffer)
                if (read < 0) break
                copied += read
                check(copied <= maxBytes) { "ملف النسخة الاحتياطية أكبر من الحد المسموح" }
                output.write(buffer, 0, read)
            }
        }
    }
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
        check(liveDb.length() in 1L..MAX_DATABASE_BYTES) { "حجم قاعدة البيانات يتجاوز الحد المدعوم للنسخ الاحتياطي" }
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
        checkpointWal(database.writableDatabase, "قبل التصدير")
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
        val recognizedEntries = mutableSetOf<String>()
        var skippedExpandedBytes = 0L
        var validatedDb: File? = null
        val logoFile = File(context.filesDir, "custom_store_logo.png")
        val previousLogo = File(context.cacheDir, "baqalati-previous-logo.png")
        val backgroundFile = File(context.filesDir, "custom_store_background.png")
        val previousBackground = File(context.cacheDir, "baqalati-previous-background.png")
        val liveDb = context.getDatabasePath("baqalati.db")
        val stagedDb = File(liveDb.parentFile, "baqalati.db.restore")
        val previousDb = File(liveDb.parentFile, "baqalati.db.previous")

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val targetAndLimit: Pair<File, Long>? = when (entry.name) {
                            "baqalati.db" -> tempDb to MAX_DATABASE_BYTES
                            "settings.json" -> tempSettings to MAX_SETTINGS_BYTES
                            "custom_store_logo.png" -> tempLogo to MAX_IMAGE_BYTES
                            "custom_store_background.png" -> tempBackground to MAX_IMAGE_BYTES
                            else -> null
                        }
                        if (targetAndLimit != null) {
                            check(recognizedEntries.add(entry.name)) { "النسخة الاحتياطية تحتوي مدخلاً مكرراً: ${entry.name}" }
                            copyZipEntryBounded(zip, targetAndLimit.first, targetAndLimit.second)
                        } else if (!entry.isDirectory) {
                            val discard = ByteArray(8 * 1024)
                            var skipped = 0L
                            while (true) {
                                val read = zip.read(discard)
                                if (read < 0) break
                                skipped += read
                                skippedExpandedBytes += read
                                check(skipped <= MAX_SETTINGS_BYTES && skippedExpandedBytes <= 8L * 1024L * 1024L) {
                                    "النسخة الاحتياطية تحتوي بيانات إضافية بحجم غير مسموح"
                                }
                            }
                        }
                        zip.closeEntry()
                    }
                }
            } ?: error("تعذر قراءة ملف النسخة الاحتياطية")

            check(tempDb.exists() && tempDb.length() > 0) { "الملف لا يحتوي قاعدة بيانات بقالتي" }
            validatedDb = validateAndMigrateDatabaseCopy(context, tempDb)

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
        liveDb.parentFile?.mkdirs()
        check(!previousDb.exists()) { "يوجد ملف استعادة سابق محفوظ؛ لن أحذفه حتى لا أفقد بياناتك" }
        check(!previousLogo.exists()) { "يوجد ملف شعار احتياطي سابق؛ لن أستبدله تلقائياً" }
        check(!previousBackground.exists()) { "يوجد ملف خلفية احتياطي سابق؛ لن أستبدله تلقائياً" }
        stagedDb.delete()
        (validatedDb ?: error("لم يتم التحقق من قاعدة البيانات المستعادة")).copyTo(stagedDb, overwrite = true)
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

            // Older archives may not contain settings.json. In that case, preserve the
            // current device settings instead of clearing them during database restore.
            if (tempSettings.exists()) {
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
            }

            if (tempLogo.exists()) {
                tempLogo.copyTo(logoFile, overwrite = true)
            } else {
                logoFile.delete()
            }
            if (tempBackground.exists()) tempBackground.copyTo(backgroundFile, overwrite = true) else backgroundFile.delete()
            previousDb.delete()
            previousLogo.delete()
            previousBackground.delete()
        } catch (failure: Throwable) {
            runCatching { database.close() }
            val databaseRollbackFailure = runCatching {
                if (installedNewDb) {
                    check(!liveDb.exists() || liveDb.delete()) {
                        "تعذر إزالة قاعدة البيانات الجديدة أثناء التراجع؛ الملف الأصلي محفوظ في ${previousDb.absolutePath}"
                    }
                }
                if (movedPreviousDb) {
                    check(previousDb.exists()) { "ملف قاعدة البيانات الأصلية غير موجود: ${previousDb.absolutePath}" }
                    check(!liveDb.exists()) { "مسار قاعدة البيانات مشغول؛ الملف الأصلي محفوظ في ${previousDb.absolutePath}" }
                    check(previousDb.renameTo(liveDb)) {
                        "تعذر إعادة قاعدة البيانات الأصلية؛ بقيت محفوظة في ${previousDb.absolutePath}"
                    }
                }
                File(liveDb.absolutePath + "-wal").delete()
                File(liveDb.absolutePath + "-shm").delete()
                database.writableDatabase
            }.exceptionOrNull()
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
            previousLogo.delete()
            previousBackground.delete()
            if (databaseRollbackFailure != null) {
                failure.addSuppressed(databaseRollbackFailure)
                throw IllegalStateException(
                    "فشل التراجع الكامل عن الاستعادة. لا تحذف ملف قاعدة البيانات الأصلية المحفوظ: ${previousDb.absolutePath}",
                    failure
                )
            }
            throw failure
        } finally {
            stagedDb.delete()
            tempDb.delete()
            tempSettings.delete()
            tempLogo.delete()
            tempBackground.delete()
            validatedDb?.let { file ->
                file.delete()
                File(file.absolutePath + "-wal").delete()
                File(file.absolutePath + "-shm").delete()
                context.deleteDatabase(VALIDATION_DATABASE_NAME)
            }
        }
        } catch (failure: Throwable) {
            validatedDb?.let { file ->
                file.delete()
                File(file.absolutePath + "-wal").delete()
                File(file.absolutePath + "-shm").delete()
                context.deleteDatabase(VALIDATION_DATABASE_NAME)
            }
            tempDb.delete()
            tempSettings.delete()
            tempLogo.delete()
            tempBackground.delete()
            stagedDb.delete()
            throw failure
        }
    }
}
