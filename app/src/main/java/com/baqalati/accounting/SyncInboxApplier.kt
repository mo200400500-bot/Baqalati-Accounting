package com.baqalati.accounting

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import com.baqalati.sync.SyncEntityPolicy

/** Applies one remote event atomically. Unknown schemas/relations stay durable in the inbox. */
internal object SyncInboxApplier {
    private val primaryKeys = mapOf(
        "products" to "id", "product_units" to "id", "parties" to "id", "invoices" to "id",
        "invoice_items" to "id", "stock_movements" to "id", "cash_entries" to "id",
        "journal_entries" to "id", "journal_vouchers" to "id", "expenses" to "id",
        "currencies" to "code", "cash_accounts" to "currency_code", "party_balances" to "__composite__",
        "annual_closings" to "fiscal_year", "annual_opening_balances" to "id"
    )

    // The payload must carry UUID references; a source device's integer IDs are never portable.
    fun applyPending(db: SQLiteDatabase, limit: Int = 200): Int {
        var applied = 0
        val pending = mutableListOf<InboxEvent>()
        db.rawQuery("SELECT remote_id,event_uuid,payload FROM sync_inbox WHERE applied=0 ORDER BY remote_id LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) pending += InboxEvent(c.getLong(0), c.getString(1), c.getString(2))
        }
        pending.sortWith(compareBy<InboxEvent> {
            runCatching {
                val event = JSONObject(it.payload)
                SyncEntityPolicy.eventPriority(event.optString("operation"), event.optString("entity_table"))
            }.getOrDefault(Int.MAX_VALUE)
        }.thenBy { it.remoteId })
        for (inboxEvent in pending) {
            val remoteId = inboxEvent.remoteId
            var failedReason: String? = null
            db.beginTransaction()
            try {
                val event = JSONObject(inboxEvent.payload)
                val uuid = event.optString("entity_uuid")
                val table = event.optString("entity_table")
                val operation = event.optString("operation").uppercase()
                val version = event.optLong("entity_version", -1)
                require(event.optString("event_uuid") == inboxEvent.eventUuid) { "EVENT_UUID_MISMATCH" }
                require(uuid.isNotBlank() && version > 0) { "INVALID_EVENT_ENVELOPE" }
                require(table in primaryKeys) { "UNSUPPORTED_ENTITY:$table" }
                require(operation in setOf("INSERT", "UPDATE", "DELETE")) { "UNSUPPORTED_OPERATION:$operation" }

                val currentVersion = db.rawQuery("SELECT version FROM sync_entity_versions WHERE entity_table=? AND entity_uuid=?", arrayOf(table, uuid)).use {
                    if (it.moveToFirst()) it.getLong(0) else 0L
                }
                val versionDecision = SyncEntityPolicy.versionDecision(currentVersion, version)
                val hasLocalPendingWrite = db.rawQuery("SELECT 1 FROM sync_outbox WHERE entity_table=? AND entity_uuid=? AND status IN ('PENDING','FAILED') LIMIT 1", arrayOf(table, uuid)).use { it.moveToFirst() }
                when {
                    versionDecision == SyncEntityPolicy.VersionDecision.IGNORE_STALE -> {
                        markApplied(db, remoteId, "") // duplicate or stale event; never overwrite newer local state
                    }
                    hasLocalPendingWrite -> throw IllegalStateException("LOCAL_UNSYNCED_CHANGE")
                    operation == "DELETE" -> {
                        require(versionDecision == SyncEntityPolicy.VersionDecision.APPLY) { "VERSION_GAP:expected=${currentVersion + 1}:received=$version" }
                        db.execSQL("UPDATE sync_apply_state SET applying=1 WHERE id=1")
                        db.delete(table, "sync_uuid=?", arrayOf(uuid)) // FK failures keep event pending
                        saveVersion(db, table, uuid, version)
                        markApplied(db, remoteId, "")
                    }
                    else -> {
                        require(versionDecision == SyncEntityPolicy.VersionDecision.APPLY) { "VERSION_GAP:expected=${currentVersion + 1}:received=$version" }
                        val payload = event.optJSONObject("payload") ?: throw IllegalArgumentException("MISSING_PAYLOAD")
                        val row = ContentValues()
                        val cols = tableColumns(db, table)
                        val key = primaryKeys.getValue(table)
                        for (column in cols) {
                            if ((column == key && key == "id") || column == "sync_uuid") continue
                            if (column == "id" && key != "id") continue
                            if (payload.has(column) && !payload.isNull(column)) putJsonValue(row, column, payload.get(column))
                        }
                        row.put("sync_uuid", uuid)

                        val requiredRefs = SyncEntityPolicy.relationships[table].orEmpty().filterKeys { it != "source_id" }
                        val refs = payload.optJSONObject("_sync_refs") ?: JSONObject()
                        val hasSourceLink = table in setOf("stock_movements", "cash_entries", "journal_entries") && payload.optLong("source_id", 0) != 0L
                        require((requiredRefs.isEmpty() && !hasSourceLink) || payload.has("_sync_refs")) { "MISSING_RELATION_MAP:$table" }
                        for ((column, parentTable) in requiredRefs) {
                            val remoteParent = if (refs.has(column) && !refs.isNull(column)) refs.optString(column) else null
                            val sourceHasRef = payload.has(column) && !payload.isNull(column)
                            if (!sourceHasRef) {
                                row.putNull(column)
                                continue
                            }
                            require(!remoteParent.isNullOrBlank()) { "MISSING_RELATION_UUID:$table.$column" }
                            val localId = db.rawQuery("SELECT id FROM `$parentTable` WHERE sync_uuid=?", arrayOf(remoteParent)).use {
                                if (it.moveToFirst()) it.getLong(0) else null
                            }
                            require(localId != null) { "WAITING_FOR_PARENT:$parentTable:$remoteParent" }
                            row.put(column, localId)
                        }

                        if (table in setOf("stock_movements", "cash_entries", "journal_entries") && payload.optLong("source_id", 0) != 0L) {
                            require(payload.has("_sync_refs") && refs.has("source_id") && !refs.isNull("source_id")) { "MISSING_SOURCE_UUID:$table" }
                            val parentTable = SyncEntityPolicy.sourceParent(table, payload.optString("source"))
                                ?: throw IllegalArgumentException("UNSUPPORTED_SOURCE_LINK:${payload.optString("source")}")
                            val sourceUuid = refs.optString("source_id")
                            val localId = db.rawQuery("SELECT id FROM `$parentTable` WHERE sync_uuid=?", arrayOf(sourceUuid)).use {
                                if (it.moveToFirst()) it.getLong(0) else null
                            }
                            require(localId != null) { "WAITING_FOR_SOURCE:$parentTable:$sourceUuid" }
                            row.put("source_id", localId)
                        }

                        if (table == "annual_opening_balances") {
                            val accountType = payload.optString("account_type").uppercase()
                            require(SyncEntityPolicy.isSupportedOpeningBalanceAccountType(accountType)) {
                                "UNSUPPORTED_OPENING_ACCOUNT_TYPE:$accountType"
                            }
                            val hasAccountId = payload.has("account_id") && !payload.isNull("account_id")
                            val parentTable = SyncEntityPolicy.openingBalanceAccountParent(accountType)
                            if (parentTable == null) {
                                require(!hasAccountId) { "CASH_OPENING_ACCOUNT_MUST_BE_NULL" }
                                require(!refs.has("account_id") || refs.isNull("account_id")) { "CASH_OPENING_ACCOUNT_REF_MUST_BE_NULL" }
                                row.putNull("account_id")
                            } else {
                                require(hasAccountId) { "MISSING_OPENING_ACCOUNT_ID:$accountType" }
                                require(payload.has("_sync_refs") && refs.has("account_id") && !refs.isNull("account_id")) {
                                    "MISSING_OPENING_ACCOUNT_UUID:$accountType"
                                }
                                val accountUuid = refs.optString("account_id")
                                val localAccountId = db.rawQuery(
                                    "SELECT id FROM `$parentTable` WHERE sync_uuid=?", arrayOf(accountUuid)
                                ).use { if (it.moveToFirst()) it.getLong(0) else null }
                                require(localAccountId != null) { "WAITING_FOR_OPENING_ACCOUNT:$parentTable:$accountUuid" }
                                row.put("account_id", localAccountId)
                            }
                        }

                        for ((column, _) in requiredRefs) {
                            if (payload.has(column) && !payload.isNull(column)) {
                                require(refs.has(column) && !refs.isNull(column)) { "MISSING_RELATION_UUID:$table.$column" }
                            }
                        }
                        db.execSQL("UPDATE sync_apply_state SET applying=1 WHERE id=1")
                        val existing = db.rawQuery("SELECT 1 FROM `$table` WHERE sync_uuid=?", arrayOf(uuid)).use { it.moveToFirst() }
                        if (existing) {
                            val count = db.update(table, row, "sync_uuid=?", arrayOf(uuid))
                            check(count == 1) { "ENTITY_UPDATE_MISSED:$table:$uuid" }
                        } else {
                            // Reject collision on a natural key; do not merge unrelated local rows.
                            if (table == "annual_opening_balances") {
                                val accountId = if (row.containsKey("account_id")) row.getAsLong("account_id") else null
                                val collision = if (accountId == null) {
                                    db.rawQuery(
                                        "SELECT 1 FROM annual_opening_balances WHERE fiscal_year=? AND account_type=? AND account_id IS NULL AND currency_code=? AND sync_uuid<>? LIMIT 1",
                                        arrayOf(payload.optString("fiscal_year"), payload.optString("account_type"), payload.optString("currency_code"), uuid)
                                    ).use { it.moveToFirst() }
                                } else {
                                    db.rawQuery(
                                        "SELECT 1 FROM annual_opening_balances WHERE fiscal_year=? AND account_type=? AND account_id=? AND currency_code=? AND sync_uuid<>? LIMIT 1",
                                        arrayOf(payload.optString("fiscal_year"), payload.optString("account_type"), accountId.toString(), payload.optString("currency_code"), uuid)
                                    ).use { it.moveToFirst() }
                                }
                                require(!collision) { "NATURAL_KEY_CONFLICT:annual_opening_balances" }
                            }
                            val naturalCollision = payload.optString(key).takeIf { it.isNotBlank() }
                            var adoptedExistingRow = false
                            if (naturalCollision != null && key != "id") {
                                val existingNaturalUuid = db.rawQuery(
                                    "SELECT sync_uuid FROM `$table` WHERE `$key`=? AND sync_uuid<>? LIMIT 1",
                                    arrayOf(naturalCollision, uuid)
                                ).use { if (it.moveToFirst()) it.getString(0) else null }
                                if (existingNaturalUuid != null) {
                                    val hasPendingLocalWrite = db.rawQuery(
                                        "SELECT 1 FROM sync_outbox WHERE entity_table=? AND entity_uuid=? AND status IN ('PENDING','FAILED') LIMIT 1",
                                        arrayOf(table, existingNaturalUuid)
                                    ).use { it.moveToFirst() }
                                    require(!hasPendingLocalWrite && canAdoptDefaultNaturalRow(db, table, naturalCollision)) {
                                        "NATURAL_KEY_CONFLICT:$table.$key"
                                    }
                                    // A fresh install already contains built-in currency and empty cash rows.
                                    // Adopt their remote UUID instead of duplicating or rejecting the canonical row.
                                    check(db.update(table, row, "`$key`=?", arrayOf(naturalCollision)) == 1) {
                                        "NATURAL_KEY_ADOPTION_FAILED:$table.$key"
                                    }
                                    adoptedExistingRow = true
                                }
                            }
                            if (!adoptedExistingRow) {
                                check(db.insertOrThrow(table, null, row) != -1L) { "ENTITY_INSERT_FAILED:$table" }
                            }
                        }
                        saveVersion(db, table, uuid, version)
                        markApplied(db, remoteId, "")
                    }
                }
                if (table == "cash_entries") {
                    // cash_accounts is a materialized balance derived exclusively from the
                    // cash ledger. Rebuild it after INSERT/UPDATE/DELETE without echoing sync.
                    db.execSQL("UPDATE sync_apply_state SET applying=1 WHERE id=1")
                    db.execSQL("INSERT OR IGNORE INTO cash_accounts(currency_code,balance) SELECT DISTINCT currency_code,0 FROM cash_entries")
                    db.execSQL("UPDATE cash_accounts SET balance=COALESCE((SELECT SUM(CASE WHEN ce.type='IN' THEN ce.amount ELSE -ce.amount END) FROM cash_entries ce WHERE ce.currency_code=cash_accounts.currency_code),0)")
                }
                db.execSQL("UPDATE sync_apply_state SET applying=0 WHERE id=1")
                db.setTransactionSuccessful()
                applied++
            } catch (e: Exception) {
                // Persist a human-readable reason separately; the failed event itself is untouched.
                failedReason = (e.message ?: e.javaClass.simpleName).take(500)
            } finally {
                db.endTransaction()
            }
            if (failedReason != null) runCatching {
                db.execSQL("UPDATE sync_inbox SET apply_error=? WHERE remote_id=? AND applied=0", arrayOf(failedReason, remoteId))
            }
        }
        return applied
    }

    private fun canAdoptDefaultNaturalRow(db: SQLiteDatabase, table: String, naturalKey: String): Boolean {
        return when (table) {
            "currencies" -> {
                val defaults = mapOf(
                    "YER" to ("ريال يمني" to 1.0),
                    "SAR" to ("ريال سعودي" to 140.0),
                    "USD" to ("دولار أمريكي" to 530.0)
                )
                val expected = defaults[naturalKey]
                expected != null && db.rawQuery(
                    "SELECT name,rate_to_yer,active FROM currencies WHERE code=?", arrayOf(naturalKey)
                ).use { c ->
                    c.moveToFirst() && c.getString(0) == expected.first &&
                        kotlin.math.abs(c.getDouble(1) - expected.second) < 0.000001 && c.getInt(2) == 1
                }
            }
            "cash_accounts" -> db.rawQuery(
                """SELECT ca.balance FROM cash_accounts ca
                   WHERE ca.currency_code=?
                   AND ABS(ca.balance)<0.000001
                   AND NOT EXISTS (
                       SELECT 1 FROM cash_entries ce
                       WHERE ce.currency_code=ca.currency_code
                   )""",
                arrayOf(naturalKey)
            ).use { c -> c.moveToFirst() }
            else -> false
        }
    }

    private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> = buildSet {
        db.rawQuery("PRAGMA table_info(`$table`)", null).use { c -> while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
    }

    private fun putJsonValue(values: ContentValues, key: String, value: Any) {
        when (value) {
            is String -> values.put(key, value)
            is Int -> values.put(key, value)
            is Long -> values.put(key, value)
            is Double -> values.put(key, value)
            is Boolean -> values.put(key, if (value) 1 else 0)
            else -> values.put(key, value.toString())
        }
    }

    private fun saveVersion(db: SQLiteDatabase, table: String, uuid: String, version: Long) {
        db.execSQL("INSERT INTO sync_entity_versions(entity_table,entity_uuid,version) VALUES(?,?,?) ON CONFLICT(entity_table,entity_uuid) DO UPDATE SET version=excluded.version", arrayOf(table, uuid, version))
    }

    private fun markApplied(db: SQLiteDatabase, remoteId: Long, error: String) {
        db.execSQL("UPDATE sync_inbox SET applied=1,apply_error=? WHERE remote_id=?", arrayOf(error, remoteId))
    }

    private data class InboxEvent(val remoteId: Long, val eventUuid: String, val payload: String)
}
