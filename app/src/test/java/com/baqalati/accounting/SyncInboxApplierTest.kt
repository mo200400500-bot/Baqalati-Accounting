package com.baqalati.accounting

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import android.content.Context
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
class SyncInboxApplierTest {
    private lateinit var dbHelper: BaqalatiDatabase
    private lateinit var db: SQLiteDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        dbHelper = BaqalatiDatabase(context)
        db = dbHelper.writableDatabase
    }

    @After fun tearDown() { dbHelper.close() }

    @Test fun invoiceLinesStockAndBalancesResolveUuidParentsAndDoNotEchoOutbox() {
        enqueue(10, balanceUuid, "party_balances", "INSERT", 1, payload("party_id" to 812, "currency_code" to "YER", "balance" to 42.5), refs("party_id" to partyUuid))
        enqueue(9, movementUuid, "stock_movements", "INSERT", 1, payload("id" to 404, "product_id" to 811, "qty_change" to -2, "unit_cost" to 3, "source" to "SALE", "source_id" to 900, "created_at" to stamp), refs("product_id" to productUuid, "source_id" to invoiceUuid))
        enqueue(8, lineUuid, "invoice_items", "INSERT", 1, payload("id" to 403, "invoice_id" to 900, "product_id" to 811, "unit_name" to "حبة", "qty" to 2, "unit_price" to 5, "total" to 10, "cost_total" to 6), refs("invoice_id" to invoiceUuid, "product_id" to productUuid))
        enqueue(7, invoiceUuid, "invoices", "INSERT", 1, invoicePayload(), refs("party_id" to partyUuid, "product_id" to productUuid))
        enqueue(6, partyUuid, "parties", "INSERT", 1, payload("id" to 812, "name" to "عميل", "phone" to "", "type" to "CUSTOMER", "balance" to 42.5), refs())
        enqueue(5, productUuid, "products", "INSERT", 1, payload("id" to 811, "name" to "صنف", "sku" to "SYNC-1", "category" to "عام", "unit" to "حبة", "cost" to 3, "price" to 5, "qty" to 8, "min_qty" to 0, "active" to 1), refs())

        val appliedCount = SyncInboxApplier.applyPending(db)
        assertEquals("Inbox errors: ${pendingErrors()}", 6, appliedCount)
        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
        val localProductId = scalar("SELECT id FROM products WHERE sync_uuid=?", productUuid)
        val localPartyId = scalar("SELECT id FROM parties WHERE sync_uuid=?", partyUuid)
        val localInvoiceId = scalar("SELECT id FROM invoices WHERE sync_uuid=?", invoiceUuid)
        assertTrue(localProductId != 811L)
        assertEquals(localProductId, scalar("SELECT product_id FROM invoices WHERE sync_uuid=?", invoiceUuid))
        assertEquals(localPartyId, scalar("SELECT party_id FROM invoices WHERE sync_uuid=?", invoiceUuid))
        assertEquals(localInvoiceId, scalar("SELECT invoice_id FROM invoice_items WHERE sync_uuid=?", lineUuid))
        assertEquals(localProductId, scalar("SELECT product_id FROM stock_movements WHERE sync_uuid=?", movementUuid))
        assertEquals(localInvoiceId, scalar("SELECT source_id FROM stock_movements WHERE sync_uuid=?", movementUuid))
        assertEquals(42.5, decimal("SELECT balance FROM party_balances WHERE sync_uuid=?", balanceUuid), 0.0001)
        assertEquals(6, scalar("SELECT COUNT(*) FROM sync_inbox WHERE applied=1"))
    }

    @Test fun duplicateUuidAndVersionConflictNeverDuplicateOrOverwrite() {
        enqueue(1, productUuid, "products", "INSERT", 1, productPayload("Stable", 8.0), refs())
        assertEquals(1, SyncInboxApplier.applyPending(db))
        db.execSQL("INSERT OR IGNORE INTO sync_inbox(remote_id,event_uuid,payload,received_at,applied) VALUES(2,?,?,datetime('now'),0)", arrayOf(eventUuid(1), eventJson(productUuid, "products", "INSERT", 1, productPayload("Stable", 8.0), refs()).put("event_uuid", eventUuid(1)).toString()))
        enqueue(3, productUuid, "products", "UPDATE", 3, productPayload("Newer", 5.0), refs())
        enqueue(4, productUuid, "products", "UPDATE", 2, productPayload("Middle", 7.0), refs())
        assertEquals(1, SyncInboxApplier.applyPending(db))
        assertEquals("Middle", text("SELECT name FROM products WHERE sync_uuid=?", productUuid))
        assertEquals(1, scalar("SELECT COUNT(*) FROM sync_inbox WHERE remote_id=3 AND applied=0"))
        assertTrue(text("SELECT apply_error FROM sync_inbox WHERE remote_id=3").startsWith("VERSION_GAP"))
        assertEquals(1, SyncInboxApplier.applyPending(db))
        assertEquals("Newer", text("SELECT name FROM products WHERE sync_uuid=?", productUuid))
        assertEquals(1, scalar("SELECT COUNT(*) FROM products WHERE sync_uuid=?", productUuid))
    }

    @Test fun parentDeleteWaitsUntilForeignKeyChildrenAreDeleted() {
        enqueue(1, productUuid, "products", "INSERT", 1, productPayload("P", 3.0), refs())
        enqueue(2, partyUuid, "parties", "INSERT", 1, payload("name" to "C", "phone" to "", "type" to "CUSTOMER", "balance" to 0), refs())
        enqueue(3, invoiceUuid, "invoices", "INSERT", 1, invoicePayload(), refs("party_id" to partyUuid, "product_id" to productUuid))
        enqueue(4, lineUuid, "invoice_items", "INSERT", 1, payload("invoice_id" to 900, "product_id" to 811, "unit_name" to "", "qty" to 1, "unit_price" to 5, "total" to 5, "cost_total" to 3), refs("invoice_id" to invoiceUuid, "product_id" to productUuid))
        enqueue(5, movementUuid, "stock_movements", "INSERT", 1, payload("product_id" to 811, "qty_change" to -1, "unit_cost" to 3, "source" to "SALE", "source_id" to 900, "created_at" to stamp), refs("product_id" to productUuid, "source_id" to invoiceUuid))
        SyncInboxApplier.applyPending(db)
        enqueue(6, invoiceUuid, "invoices", "DELETE", 2, payload(), refs())
        enqueue(7, lineUuid, "invoice_items", "DELETE", 2, payload(), refs())
        enqueue(8, movementUuid, "stock_movements", "DELETE", 2, payload(), refs())
        enqueue(9, productUuid, "products", "DELETE", 2, payload(), refs())
        enqueue(10, partyUuid, "parties", "DELETE", 2, payload(), refs())

        val deletedCount = SyncInboxApplier.applyPending(db)
        assertEquals("Inbox errors: ${pendingErrors()}", 5, deletedCount)
        assertEquals(0, scalar("SELECT COUNT(*) FROM products"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM parties"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM invoices"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM invoice_items"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM stock_movements"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
    }

    @Test fun unknownRelationAndLocalUnsyncedConflictStayInInbox() {
        enqueue(1, invoiceUuid, "invoices", "INSERT", 1, invoicePayload(), refs("party_id" to "missing-party", "product_id" to "missing-product"))
        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertFalse(text("SELECT apply_error FROM sync_inbox WHERE remote_id=1").isBlank())
        assertEquals(0, scalar("SELECT COUNT(*) FROM invoices"))
        assertEquals(0, scalar("SELECT applied FROM sync_inbox WHERE remote_id=1"))
    }

    @Test fun remoteUpdateCannotReplaceLocalUnsentSnapshot() {
        db.insertOrThrow("products", null, ContentValues().apply {
            put("sync_uuid", productUuid)
            put("name", "Local")
            put("sku", "LOCAL")
            put("category", "عام")
            put("unit", "حبة")
            put("cost", 1)
            put("price", 2)
            put("qty", 3)
            put("min_qty", 0)
            put("active", 1)
        })
        enqueue(1, productUuid, "products", "UPDATE", 1, productPayload("Remote", 99.0), refs())

        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertEquals("Local", text("SELECT name FROM products WHERE sync_uuid=?", productUuid))
        assertEquals(0, scalar("SELECT applied FROM sync_inbox WHERE remote_id=1"))
        assertEquals("LOCAL_UNSYNCED_CHANGE", text("SELECT apply_error FROM sync_inbox WHERE remote_id=1"))
    }

    @Test fun freshDeviceAdoptsCanonicalCurrencyAndZeroCashRowsFromCloud() {
        val remoteYerUuid = "00000000-0000-4000-8000-000000000021"
        val remoteCashUuid = "00000000-0000-4000-8000-000000000022"
        val localYerUuid = text("SELECT sync_uuid FROM currencies WHERE code='YER'")
        val localCashUuid = text("SELECT sync_uuid FROM cash_accounts WHERE currency_code='YER'")
        assertTrue(localYerUuid.isNotBlank())
        assertTrue(localCashUuid.isNotBlank())

        enqueue(1, remoteYerUuid, "currencies", "INSERT", 1,
            payload("code" to "YER", "name" to "ريال يمني", "rate_to_yer" to 1.0, "active" to 1), refs())
        enqueue(2, remoteCashUuid, "cash_accounts", "INSERT", 1,
            payload("currency_code" to "YER", "balance" to 1250.0), refs())

        assertEquals("Inbox errors: ${pendingErrors()}", 2, SyncInboxApplier.applyPending(db))
        assertEquals(1, scalar("SELECT COUNT(*) FROM currencies WHERE code='YER'"))
        assertEquals(remoteYerUuid, text("SELECT sync_uuid FROM currencies WHERE code='YER'"))
        assertEquals(1, scalar("SELECT COUNT(*) FROM cash_accounts WHERE currency_code='YER'"))
        assertEquals(remoteCashUuid, text("SELECT sync_uuid FROM cash_accounts WHERE currency_code='YER'"))
        assertEquals(1250.0, decimal("SELECT balance FROM cash_accounts WHERE currency_code='YER'"), 0.0001)
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
    }

    @Test fun receivedCashEntriesRebuildDerivedCashAccountsWithoutOutboxEcho() {
        enqueue(1, "00000000-0000-4000-8000-000000000031", "cash_entries", "INSERT", 1,
            payload("type" to "IN", "amount" to 75.0, "note" to "قبض", "source" to "MANUAL", "source_id" to 0,
                "created_at" to stamp, "party_id" to JSONObject.NULL, "party_type" to JSONObject.NULL,
                "currency_code" to "YER", "exchange_rate" to 1.0), refs())
        enqueue(2, "00000000-0000-4000-8000-000000000032", "cash_entries", "INSERT", 1,
            payload("type" to "OUT", "amount" to 20.0, "note" to "صرف", "source" to "MANUAL", "source_id" to 0,
                "created_at" to stamp, "party_id" to JSONObject.NULL, "party_type" to JSONObject.NULL,
                "currency_code" to "YER", "exchange_rate" to 1.0), refs())

        assertEquals("Inbox errors: ${pendingErrors()}", 2, SyncInboxApplier.applyPending(db))
        assertEquals(55.0, decimal("SELECT balance FROM cash_accounts WHERE currency_code='YER'"), 0.0001)
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_outbox"))
    }

    @Test fun joiningExistingOrganizationRequiresEmptyLocalLedgerButAllowsFreshDefaults() {
        assertFalse(dbHelper.hasLocalBusinessData())
        db.insertOrThrow("products", null, ContentValues().apply {
            put("name", "محلي")
            put("sku", "LOCAL")
            put("category", "عام")
            put("unit", "حبة")
            put("cost", 1)
            put("price", 2)
            put("qty", 3)
            put("min_qty", 0)
            put("active", 1)
        })
        assertTrue(dbHelper.hasLocalBusinessData())
    }

    @Test fun zeroBalanceCashAccountWithBalancedHistoryIsNotAdopted() {
        val remoteCashUuid = "00000000-0000-4000-8000-000000000023"
        val localCashUuid = text("SELECT sync_uuid FROM cash_accounts WHERE currency_code='YER'")

        db.insertOrThrow("cash_entries", null, ContentValues().apply {
            put("type", "IN")
            put("amount", 10.0)
            put("note", "اختبار")
            put("source", "MANUAL")
            put("source_id", 0)
            put("created_at", "2026-12-18")
            put("currency_code", "YER")
            put("exchange_rate", 1.0)
        })
        db.insertOrThrow("cash_entries", null, ContentValues().apply {
            put("type", "OUT")
            put("amount", 10.0)
            put("note", "اختبار")
            put("source", "MANUAL")
            put("source_id", 0)
            put("created_at", "2026-12-18")
            put("currency_code", "YER")
            put("exchange_rate", 1.0)
        })

        enqueue(1, remoteCashUuid, "cash_accounts", "INSERT", 1,
            payload("currency_code" to "YER", "balance" to 500.0), refs())

        assertEquals(0, SyncInboxApplier.applyPending(db))
        assertEquals(localCashUuid, text("SELECT sync_uuid FROM cash_accounts WHERE currency_code='YER'"))
        assertEquals(0, scalar("SELECT COUNT(*) FROM sync_entity_versions WHERE entity_table='cash_accounts' AND entity_uuid='$remoteCashUuid'"))
        assertEquals("NATURAL_KEY_CONFLICT:cash_accounts.currency_code",
            text("SELECT apply_error FROM sync_inbox WHERE remote_id=1"))
    }

    @Test fun naturalPrimaryKeysArePreservedAndUnsupportedOpeningBalanceTypesAreDeferred() {
        enqueue(1, "00000000-0000-4000-8000-000000000011", "currencies", "INSERT", 1,
            payload("code" to "TST", "name" to "Test", "rate_to_yer" to 12.0, "active" to 1), refs())
        enqueue(2, "00000000-0000-4000-8000-000000000012", "cash_accounts", "INSERT", 1,
            payload("currency_code" to "TST", "balance" to 77.0), refs())
        enqueue(3, "00000000-0000-4000-8000-000000000013", "annual_opening_balances", "INSERT", 1,
            payload("fiscal_year" to 2026, "account_type" to "PRODUCT", "account_id" to 811, "currency_code" to "TST", "quantity" to 2, "amount" to 12, "base_amount" to 144, "created_at" to stamp), refs())

        assertEquals(2, SyncInboxApplier.applyPending(db))
        assertEquals(1, scalar("SELECT COUNT(*) FROM currencies WHERE code='TST' AND sync_uuid='00000000-0000-4000-8000-000000000011'"))
        assertEquals(77.0, decimal("SELECT balance FROM cash_accounts WHERE currency_code='TST'"), 0.0001)
        assertTrue(text("SELECT apply_error FROM sync_inbox WHERE remote_id=3").startsWith("UNSUPPORTED_OPENING_ACCOUNT_TYPE:PRODUCT"))
        assertEquals(0, scalar("SELECT applied FROM sync_inbox WHERE remote_id=3"))
    }

    private fun enqueue(id: Long, entityUuid: String, table: String, op: String, version: Long, data: JSONObject, relationRefs: JSONObject) {
        val eventUuid = eventUuid(id)
        val event = eventJson(entityUuid, table, op, version, data, relationRefs).put("event_uuid", eventUuid).put("id", id)
        db.execSQL("INSERT OR IGNORE INTO sync_inbox(remote_id,event_uuid,payload,received_at,applied) VALUES(?,?,?,datetime('now'),0)", arrayOf(id, eventUuid, event.toString()))
    }

    private fun eventJson(uuid: String, table: String, op: String, version: Long, data: JSONObject, relationRefs: JSONObject) =
        JSONObject().put("entity_uuid", uuid).put("entity_table", table).put("operation", op).put("entity_version", version)
            .put("payload", data.put("_sync_refs", relationRefs))

    private fun payload(vararg pairs: Pair<String, Any>): JSONObject = JSONObject().apply { pairs.forEach { put(it.first, it.second) } }
    private fun refs(vararg pairs: Pair<String, String>): JSONObject = JSONObject().apply { pairs.forEach { put(it.first, it.second) } }
    private fun productPayload(name: String, qty: Double) = payload("name" to name, "sku" to "SKU", "category" to "عام", "unit" to "حبة", "cost" to 3, "price" to 5, "qty" to qty, "min_qty" to 0, "active" to 1)
    private fun invoicePayload() = payload("id" to 900, "number" to "S-SYNC-900", "type" to "SALE", "party_id" to 812, "product_id" to 811, "qty" to 2, "unit_price" to 5, "total" to 10, "paid" to 0, "cost_total" to 6, "created_at" to stamp)
    private fun scalar(sql: String, vararg args: String): Long = db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getLong(0) else -1L }
    private fun decimal(sql: String, vararg args: String): Double = db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getDouble(0) else Double.NaN }
    private fun text(sql: String, vararg args: String): String = db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getString(0) ?: "" else "" }
    private fun pendingErrors(): String = db.rawQuery("SELECT remote_id || ':' || apply_error FROM sync_inbox WHERE applied=0 ORDER BY remote_id", null).use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }.joinToString(", ")
    }
    private fun eventUuid(id: Long) = "10000000-0000-4000-8000-${id.toString().padStart(12, '0')}"

    companion object {
        private const val productUuid = "00000000-0000-4000-8000-000000000001"
        private const val partyUuid = "00000000-0000-4000-8000-000000000002"
        private const val invoiceUuid = "00000000-0000-4000-8000-000000000003"
        private const val lineUuid = "00000000-0000-4000-8000-000000000004"
        private const val movementUuid = "00000000-0000-4000-8000-000000000005"
        private const val balanceUuid = "00000000-0000-4000-8000-000000000006"
        private const val stamp = "2026-12-15 12:00:00"
    }
}
