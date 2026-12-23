package com.baqalati.accounting

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncOpeningBalanceApplierTest {
    private lateinit var helper: BaqalatiDatabase
    private lateinit var db: SQLiteDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        helper = BaqalatiDatabase(context)
        db = helper.writableDatabase
        db.insertOrThrow("products", null, ContentValues().apply {
            put("sync_uuid", productUuid); put("name", "صنف"); put("sku", "OB-P1")
            put("category", "عام"); put("unit", "حبة"); put("cost", 2); put("price", 3)
            put("qty", 4); put("min_qty", 0); put("active", 1)
        })
        db.insertOrThrow("parties", null, ContentValues().apply {
            put("sync_uuid", partyUuid); put("name", "طرف"); put("phone", ""); put("type", "CUSTOMER"); put("balance", 0)
        })
        db.delete("sync_outbox", null, null)
    }

    @After fun tearDown() { helper.close() }

    @Test fun cashHasNoParentAndInventoryAndPartyTypesResolveTheirOwnUuidTables() {
        enqueue(1, openingUuid(1), "CASH", null, null, "YER")
        enqueue(2, openingUuid(2), "INVENTORY", 900L, productUuid, "YER")
        enqueue(3, openingUuid(3), "RECEIVABLE", 901L, partyUuid, "YER")
        enqueue(4, openingUuid(4), "PAYABLE", 902L, partyUuid, "YER")

        val applied = SyncInboxApplier.applyPending(db)
        val errors = db.rawQuery("SELECT remote_id || ':' || apply_error FROM sync_inbox WHERE applied=0", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }.joinToString(" | ")
        }
        assertEquals("applied=$applied; errors=$errors", 4, applied)
        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertEquals(4, scalar("SELECT COUNT(*) FROM annual_opening_balances"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM stock_movements"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM cash_entries"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM journal_entries"))
        assertEquals(1, scalar("SELECT COUNT(*) FROM annual_opening_balances WHERE account_type='CASH' AND account_id IS NULL"))
        val localProduct = scalar("SELECT id FROM products WHERE sync_uuid=?", productUuid)
        val localParty = scalar("SELECT id FROM parties WHERE sync_uuid=?", partyUuid)
        assertEquals(localProduct, scalar("SELECT account_id FROM annual_opening_balances WHERE account_type='INVENTORY'"))
        assertEquals(2, scalar("SELECT COUNT(*) FROM annual_opening_balances WHERE account_type IN ('RECEIVABLE','PAYABLE') AND account_id=?", localParty.toString()))
        assertFalse(localProduct == 900L)
        assertFalse(localParty == 901L)
    }

    @Test fun duplicateEventsStayIdempotentAndUnknownAccountTypesRemainPending() {
        val eventId = eventUuid(10)
        val event = eventJson(openingUuid(10), "INVENTORY", 900L, productUuid, "YER", eventId)
        insertInbox(10, eventId, event)
        insertInbox(11, eventId, event)
        enqueue(12, openingUuid(12), "ACCOUNT", 999L, null, "YER")

        assertEquals(1, SyncInboxApplier.applyPending(db))
        assertEquals(1, scalar("SELECT COUNT(*) FROM annual_opening_balances"))
        assertEquals(1, scalar("SELECT COUNT(*) FROM sync_inbox WHERE applied=0"))
        assertTrue(text("SELECT apply_error FROM sync_inbox WHERE remote_id=12").startsWith("UNSUPPORTED_OPENING_ACCOUNT_TYPE"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
    }

    @Test fun inventoryReferenceCannotResolveThroughPartyUuidAndNaturalKeyCollisionIsBlocked() {
        enqueue(20, openingUuid(20), "INVENTORY", 999L, partyUuid, "YER")
        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertTrue(text("SELECT apply_error FROM sync_inbox WHERE remote_id=20").startsWith("WAITING_FOR_OPENING_ACCOUNT:products"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM annual_opening_balances"))

        enqueue(21, openingUuid(21), "INVENTORY", 900L, productUuid, "YER")
        assertEquals(1, SyncInboxApplier.applyPending(db))
        enqueue(22, openingUuid(22), "INVENTORY", 900L, productUuid, "YER")
        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertEquals(1, scalar("SELECT COUNT(*) FROM annual_opening_balances"))
        assertTrue(text("SELECT apply_error FROM sync_inbox WHERE remote_id=22").startsWith("NATURAL_KEY_CONFLICT"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
    }

    private fun enqueue(id: Long, uuid: String, accountType: String, accountId: Long?, accountRef: String?, currency: String) {
        val eventId = eventUuid(id)
        insertInbox(id, eventId, eventJson(uuid, accountType, accountId, accountRef, currency, eventId))
    }

    private fun eventJson(uuid: String, accountType: String, accountId: Long?, accountRef: String?, currency: String, eventId: String): JSONObject {
        val payload = JSONObject().put("fiscal_year", 2027).put("account_type", accountType)
            .put("currency_code", currency).put("quantity", 2).put("amount", 10).put("base_amount", 10)
            .put("created_at", "2026-12-15 12:00:00")
        if (accountId == null) payload.put("account_id", JSONObject.NULL) else payload.put("account_id", accountId)
        val refs = JSONObject().put("account_id", accountRef ?: JSONObject.NULL)
        payload.put("_sync_refs", refs)
        return JSONObject().put("event_uuid", eventId).put("entity_uuid", uuid).put("entity_table", "annual_opening_balances")
            .put("operation", "INSERT").put("entity_version", 1).put("payload", payload)
    }

    private fun insertInbox(id: Long, eventId: String, event: JSONObject) {
        db.execSQL("INSERT OR IGNORE INTO sync_inbox(remote_id,event_uuid,payload,received_at,applied) VALUES(?,?,?,datetime('now'),0)", arrayOf(id, eventId, event.toString()))
    }

    private fun scalar(sql: String, vararg args: String): Long = db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getLong(0) else -1L }
    private fun text(sql: String, vararg args: String): String = db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getString(0) ?: "" else "" }
    private fun openingUuid(id: Long) = "00000000-0000-4000-8000-${id.toString().padStart(12, '0')}"
    private fun eventUuid(id: Long) = "10000000-0000-4000-8000-${id.toString().padStart(12, '0')}"

    companion object {
        private const val productUuid = "20000000-0000-4000-8000-000000000001"
        private const val partyUuid = "30000000-0000-4000-8000-000000000001"
    }
}
