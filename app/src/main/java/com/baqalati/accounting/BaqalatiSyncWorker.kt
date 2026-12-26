package com.baqalati.accounting

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.baqalati.sync.EmployeeWritePolicy
import com.baqalati.sync.SyncEntityPolicy
import com.baqalati.sync.SyncEventFacts
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Durable transport stage. Remote events are journaled locally; FK-dependent application is deliberately gated. */
class BaqalatiSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = synchronized(SYNC_LOCK) {
        runSync()
    }

    private fun runSync(): Result {
        val db = BaqalatiDatabase(applicationContext)
        return try {
            val session = BaqalatiCloud.activeSession(applicationContext) ?: return Result.success()
            val org = db.organizationUuid()
            val device = db.deviceUuid()
            if (org.isBlank() || device.isBlank() || !db.isCloudLinked()) return Result.success()
            val membership = BaqalatiCloud.findMembership(session)
            if (membership == null || !SyncEntityPolicy.isSameOrganization(org, membership.organizationId)) {
                val reason = if (membership == null) "ACTIVE_MEMBERSHIP_REQUIRED" else "LOCAL_CLOUD_ORGANIZATION_MISMATCH"
                db.writableDatabase.execSQL("UPDATE sync_runtime SET last_error=? WHERE id=1", arrayOf(reason))
                return Result.success()
            }
            val role = membership.role
            val overrides = mutableMapOf<String, Boolean>()
            val permissionKeys = membership.permissions.keys()
            while (permissionKeys.hasNext()) {
                val entity = permissionKeys.next()
                val write = membership.permissions.optJSONObject(entity)?.opt("write")
                if (write is Boolean) overrides[entity] = write
            }
            val managementRole = role in setOf("OWNER", "MANAGER")
            val sql = db.readableDatabase
            val selected = mutableListOf<Pending>()
            sql.rawQuery("""SELECT o.id,o.event_uuid,o.entity_table,o.entity_uuid,o.operation,o.payload,
                COALESCE(v.version,0) base_version,o.device_uuid
                FROM sync_outbox o LEFT JOIN sync_entity_versions v
                ON v.entity_table=o.entity_table AND v.entity_uuid=o.entity_uuid
                WHERE o.status IN ('PENDING','FAILED') AND o.organization_uuid=?
                AND NOT EXISTS (SELECT 1 FROM sync_conflicts c WHERE c.entity_table=o.entity_table AND c.entity_uuid=o.entity_uuid AND c.resolution='OPEN')
                AND (? = 1 OR o.entity_table <> 'cash_accounts')
                AND o.id=(SELECT MIN(x.id) FROM sync_outbox x
                    WHERE x.entity_table=o.entity_table AND x.entity_uuid=o.entity_uuid
                      AND x.organization_uuid=o.organization_uuid AND x.status IN ('PENDING','FAILED'))
                ORDER BY o.id LIMIT 50""", arrayOf(org, if (managementRole) "1" else "0")).use { c ->
                while (c.moveToNext()) {
                    val p = Pending(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getLong(6),c.getString(7) ?: "")
                    selected += p
                }
            }
            // Respect parent/child ordering explicitly; SQL row order alone is not enough
            // because grouping a mixed outbox can otherwise upload a child before its parent.
            val orderedBatches = selected.groupBy { it.table to it.operation }.values.sortedBy { batch ->
                batch.minOf { SyncEntityPolicy.eventPriority(it.operation, it.table) }
            }
            // A rejected/conflicted parent must block dependent events in this run.
            // This also prevents replacement inserts from proceeding when an employee's
            // old derived-row delete was denied by the server.
            val blockedEntities = mutableSetOf<Pair<String, String>>()
            fun references(pending: Pending): List<Pair<String, String>> {
                val payload = JSONObject(pending.payload)
                val refs = payload.optJSONObject("_sync_refs") ?: return emptyList()
                val source = payload.optString("source", "")
                val result = mutableListOf<Pair<String, String>>()
                SyncEntityPolicy.relationships[pending.table].orEmpty().forEach { (column, parentTable) ->
                    refs.stringOrNull(column)?.let { result += parentTable to it }
                }
                SyncEntityPolicy.sourceParent(pending.table, source)?.let { parentTable ->
                    refs.stringOrNull("source_id")?.let { result += parentTable to it }
                }
                return result
            }
            for (batch in orderedBatches) {
                val dependencyBlocked = batch.filter { pending ->
                    SyncEntityPolicy.isDependencyBlocked(
                        pending.table to pending.uuid,
                        references(pending),
                        blockedEntities
                    )
                }
                if (dependencyBlocked.isNotEmpty()) {
                    val writable = db.writableDatabase
                    writable.beginTransaction()
                    try {
                        dependencyBlocked.forEach { pending ->
                            blockedEntities += pending.table to pending.uuid
                            writable.execSQL("UPDATE sync_outbox SET last_error='DEPENDENCY_NOT_ACKNOWLEDGED' WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(pending.id, org))
                        }
                        writable.setTransactionSuccessful()
                    } finally { writable.endTransaction() }
                }
                val eligibleBatch = batch - dependencyBlocked.toSet()
                val permitted = eligibleBatch.filter { pending ->
                    val payload = JSONObject(pending.payload)
                    val refs = payload.optJSONObject("_sync_refs")
                    val facts = SyncEventFacts(
                        type = payload.stringOrNull("type"),
                        source = payload.stringOrNull("source"),
                        direction = payload.stringOrNull("type"),
                        partyType = payload.stringOrNull("party_type"),
                        partyLinked = payload.stringOrNull("party_id") != null,
                        partyRef = refs?.stringOrNull("party_id"),
                        invoiceRef = refs?.stringOrNull("invoice_id"),
                        sourceRef = refs?.stringOrNull("source_id"),
                        currencyCode = payload.stringOrNull("currency_code"),
                        amount = payload.numberOrNull("amount"),
                        exchangeRate = payload.numberOrNull("exchange_rate")
                    )
                    EmployeeWritePolicy.canWriteEvent(
                        role = role,
                        entity = pending.table,
                        operation = pending.operation,
                        facts = facts,
                        overrides = overrides
                    ) && (pending.table != "cash_entries" || managementRole ||
                        EmployeeWritePolicy.hasValidCashEntryMoney(facts))
                }
                val denied = eligibleBatch - permitted.toSet()
                if (denied.isNotEmpty()) {
                    denied.forEach { pending ->
                        blockedEntities += pending.table to pending.uuid

                    }
                    val writable = db.writableDatabase
                    writable.beginTransaction()
                    try {
                        denied.forEach { pending ->
                            writable.execSQL(
                                "UPDATE sync_outbox SET status='FAILED',attempts=attempts+1,last_error='ENTITY_PERMISSION_DENIED' WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')",
                                arrayOf(pending.id, org)
                            )
                        }
                        writable.setTransactionSuccessful()
                    } finally { writable.endTransaction() }
                }
                if (permitted.isEmpty()) continue
                val events = JSONArray()
                permitted.forEach { p ->
                    events.put(JSONObject().put("event_uuid",p.event).put("entity_table",p.table).put("entity_uuid",p.uuid)
                        .put("operation",p.operation).put("payload",JSONObject(p.payload)).put("base_version",p.baseVersion).put("device_uuid",p.deviceUuid.ifBlank { device }))
                }
                val result = try {
                    BaqalatiCloud.pushSyncEvents(session, events)
                } catch (e: Exception) {
                    val message = e.message.orEmpty()
                    val rejection = listOf("ENTITY_PERMISSION_DENIED", "CASH_ENTRY_REFERENCE_INVALID")
                        .firstOrNull { message.contains(it) } ?: throw e
                    val writable = db.writableDatabase
                    writable.beginTransaction()
                    try {
                        permitted.forEach { p ->
                            writable.execSQL("UPDATE sync_outbox SET status='FAILED',attempts=attempts+1,last_error=? WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(rejection,p.id,org))
                        }
                        writable.setTransactionSuccessful()
                    } finally { writable.endTransaction() }
                    permitted.forEach { pending ->
                        blockedEntities += pending.table to pending.uuid

                    }
                    continue
                }
                val accepted = result.optJSONArray("accepted") ?: JSONArray()
                val acceptedVersions = result.optJSONObject("accepted_versions")
                val conflicts = result.optJSONArray("conflicts") ?: JSONArray()
                val rejected = result.optJSONArray("rejected") ?: JSONArray()
                val writable = db.writableDatabase
                writable.beginTransaction()
                try {
                    for (p in permitted) {
                        val ok = (0 until accepted.length()).any { accepted.optString(it) == p.event }
                        val ackVersion = acceptedVersions?.optLong(p.event, -1L) ?: -1L
                        val conflict = (0 until conflicts.length()).map { conflicts.optJSONObject(it) }.firstOrNull { it?.optString("event_uuid") == p.event }
                        val rejection = (0 until rejected.length()).map { rejected.optJSONObject(it) }.firstOrNull { it?.optString("event_uuid") == p.event }
                        when {
                            rejection != null -> {
                                blockedEntities += p.table to p.uuid

                                writable.execSQL("UPDATE sync_outbox SET status='FAILED',attempts=attempts+1,last_error=? WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(rejection.optString("error", "SERVER_REJECTED_EVENT"),p.id,org))
                            }
                            ok && ackVersion > 0L -> {
                                writable.execSQL("UPDATE sync_outbox SET status='SENT',attempts=attempts+1,last_error='' WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(p.id,org))
                                writable.execSQL("INSERT INTO sync_entity_versions(entity_table,entity_uuid,version) VALUES(?,?,?) ON CONFLICT(entity_table,entity_uuid) DO UPDATE SET version=MAX(sync_entity_versions.version,excluded.version)", arrayOf(p.table,p.uuid,ackVersion))
                            }
                            ok -> {
                                blockedEntities += p.table to p.uuid

                                writable.execSQL("UPDATE sync_outbox SET last_error='SERVER_ACK_VERSION_MISSING' WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(p.id,org))
                            }
                            conflict != null -> {
                                blockedEntities += p.table to p.uuid

                                writable.execSQL("UPDATE sync_outbox SET status='FAILED',attempts=attempts+1,last_error=? WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf("CONFLICT_REMOTE_VERSION_${conflict.optLong("expected_version")}",p.id,org))
                                writable.execSQL("""INSERT INTO sync_conflicts(entity_table,entity_uuid,local_payload,remote_payload,detected_at,resolution)
                                    SELECT ?,?,?,?,datetime('now'),'OPEN'
                                    WHERE NOT EXISTS(SELECT 1 FROM sync_conflicts WHERE entity_table=? AND entity_uuid=? AND resolution='OPEN')""",
                                    arrayOf(p.table,p.uuid,p.payload,conflict.toString(),p.table,p.uuid))
                            }
                            else -> {
                                blockedEntities += p.table to p.uuid

                                writable.execSQL("UPDATE sync_outbox SET last_error='SERVER_DID_NOT_ACKNOWLEDGE_EVENT' WHERE id=? AND organization_uuid=? AND status IN ('PENDING','FAILED')", arrayOf(p.id,org))
                            }
                        }
                    }
                    writable.setTransactionSuccessful()
                } finally { writable.endTransaction() }
            }
            val runtime = db.readableDatabase.rawQuery("SELECT pull_cursor FROM sync_runtime WHERE id=1", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
            val pulled = BaqalatiCloud.pullSyncEvents(session, runtime, 200)
            val incoming = pulled.optJSONArray("events") ?: JSONArray()
            val next = pulled.optLong("next_cursor", runtime)
            val writable = db.writableDatabase
            writable.beginTransaction()
            try {
                for (i in 0 until incoming.length()) {
                    val event = incoming.getJSONObject(i)
                    writable.execSQL("INSERT OR IGNORE INTO sync_inbox(remote_id,event_uuid,payload,received_at,applied) VALUES(?,?,?,datetime('now'),0)",
                        arrayOf(event.optLong("id"),event.getString("event_uuid"),event.toString()))
                }
                writable.execSQL("UPDATE sync_runtime SET pull_cursor=?,last_sync_at=datetime('now'),last_error='' WHERE id=1", arrayOf(next))
                writable.setTransactionSuccessful()
            } finally { writable.endTransaction() }
            SyncInboxApplier.applyPending(writable)
            Result.success()
        } catch (e: Exception) {
            runCatching { db.writableDatabase.execSQL("UPDATE sync_runtime SET last_error=? WHERE id=1", arrayOf(e.message ?: "SYNC_ERROR")) }
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }
    private fun JSONObject.stringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.numberOrNull(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key).takeIf { it.isFinite() }

    private data class Pending(val id:Long,val event:String,val table:String,val uuid:String,val operation:String,val payload:String,val baseVersion:Long,val deviceUuid:String)

    companion object {
        private const val UNIQUE = "baqalati-cloud-sync"
        private const val IMMEDIATE_UNIQUE = "baqalati-cloud-sync-immediate"
        private val SYNC_LOCK = Any()
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BaqalatiSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        fun runNow(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<BaqalatiSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE_UNIQUE, ExistingWorkPolicy.KEEP, request)
        }
    }
}
