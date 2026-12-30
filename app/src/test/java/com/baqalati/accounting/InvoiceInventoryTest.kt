package com.baqalati.accounting

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InvoiceInventoryTest {
    private lateinit var helper: BaqalatiDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        helper = BaqalatiDatabase(context)
        helper.writableDatabase
    }

    @After fun tearDown() { helper.close() }

    @Test fun purchaseEditCannotSilentlyRestoreQuantityAlreadySold() {
        helper.addProduct("صنف", "PURCHASE-EDIT", "حبة", 10.0, 15.0, 0.0, 0.0)
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='PURCHASE-EDIT'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }
        val purchaseLines = listOf(InvoiceDraftLine(productId, "صنف", "حبة", 5.0, 10.0, 1.0))
        helper.createMultiItemInvoice("PURCHASE", null, purchaseLines, paid = 50.0)
        val purchaseId = helper.readableDatabase.rawQuery(
            "SELECT id FROM invoices WHERE type='PURCHASE'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        helper.createMultiItemInvoice(
            "SALE",
            null,
            listOf(InvoiceDraftLine(productId, "صنف", "حبة", 4.0, 15.0, 1.0)),
            paid = 60.0
        )
        val outboxBefore = helper.pendingSyncCount()

        assertThrows(IllegalArgumentException::class.java) {
            helper.updateMultiItemInvoice(purchaseId, null, purchaseLines, paid = 50.0)
        }

        assertEquals(1.0, helper.products().single().qty, 0.0001)
        assertEquals(outboxBefore, helper.pendingSyncCount())
        assertEquals(
            50.0,
            helper.readableDatabase.rawQuery(
                "SELECT total FROM invoices WHERE id=?", arrayOf(purchaseId.toString())
            ).use { cursor -> cursor.moveToFirst(); cursor.getDouble(0) },
            0.0001
        )
    }

    @Test fun saleEditRebuildsStockCashPartyBalancesAndLedgerAsOneTransaction() {
        helper.addProduct("صنف دورة فاتورة", "SALE-EDIT-CYCLE", "حبة", 2.0, 5.0, 10.0, 0.0)
        helper.addParty("عميل دورة فاتورة", "", "CUSTOMER")
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='SALE-EDIT-CYCLE'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }
        val partyId = helper.readableDatabase.rawQuery(
            "SELECT id FROM parties WHERE name='عميل دورة فاتورة'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        helper.createMultiItemInvoice(
            "SALE", partyId,
            listOf(InvoiceDraftLine(productId, "صنف دورة فاتورة", "حبة", 2.0, 5.0, 1.0)),
            paid = 3.0
        )
        val invoiceId = helper.readableDatabase.rawQuery(
            "SELECT id FROM invoices WHERE type='SALE' AND party_id=?", arrayOf(partyId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        helper.updateMultiItemInvoice(
            invoiceId, partyId,
            listOf(InvoiceDraftLine(productId, "صنف دورة فاتورة", "حبة", 3.0, 6.0, 1.0)),
            paid = 4.0
        )

        assertEquals(7.0, helper.products().single().qty, 0.0001)
        assertEquals(14.0, helper.parties("CUSTOMER").single().balance, 0.0001)
        assertEquals(14.0, helper.partyCurrencyBalances(partyId)["YER"] ?: 0.0, 0.0001)
        assertEquals(4.0, helper.cashBalancesByCurrency()["YER"] ?: 0.0, 0.0001)
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM invoice_items WHERE invoice_id=?", arrayOf(invoiceId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM stock_movements WHERE source='SALE' AND source_id=?", arrayOf(invoiceId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM cash_entries WHERE source='SALE' AND source_id=? AND amount=4", arrayOf(invoiceId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) })
        val journal = helper.readableDatabase.rawQuery(
            "SELECT SUM(debit),SUM(credit) FROM journal_entries WHERE source='INVOICE_SALE' AND source_id=?",
            arrayOf(invoiceId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getDouble(0) to cursor.getDouble(1) }
        assertEquals(journal.first, journal.second, 0.0001)
        assertEquals(6.0, helper.readableDatabase.rawQuery(
            "SELECT debit FROM journal_entries WHERE source='INVOICE_SALE' AND source_id=? AND account='COST_OF_GOODS_SOLD'",
            arrayOf(invoiceId.toString())
        ).use { cursor -> cursor.moveToFirst(); cursor.getDouble(0) }, 0.0001)
    }

    @Test fun closedFiscalPeriodInvoiceCannotBeEdited() {
        helper.addProduct("صنف", "CLOSED-PERIOD", "حبة", 5.0, 10.0, 0.0, 0.0)

        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='CLOSED-PERIOD'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }

        val lines = listOf(
            InvoiceDraftLine(productId, "صنف", "حبة", 2.0, 10.0, 1.0)
        )
        helper.createMultiItemInvoice("SALE", null, lines, paid = 20.0)

        val invoiceId = helper.readableDatabase.rawQuery(
            "SELECT id FROM invoices WHERE type='SALE'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }

        helper.writableDatabase.execSQL(
            "UPDATE invoices SET created_at='2020-06-15 10:00:00' WHERE id=?",
            arrayOf(invoiceId)
        )

        helper.closeFiscalYear(2020, "2020-01-01", "2020-12-31")

        val quantityBefore = helper.products().single().qty
        val outboxBefore = helper.pendingSyncCount()

        assertThrows(IllegalStateException::class.java) {
            helper.updateMultiItemInvoice(invoiceId, null, lines, paid = 20.0)
        }

        assertEquals(quantityBefore, helper.products().single().qty, 0.0001)
        assertEquals(outboxBefore, helper.pendingSyncCount())
    }

    @Test fun invoiceReversalUsesTheUnitFactorSavedAtTheTimeOfSale() {
        helper.addProduct(
            "صنف وحدة تاريخية", "HIST-UNIT", "حبة", 2.0, 5.0, 30.0, 0.0,
            extraUnits = listOf(ProductUnitDraft("كرتون", 12.0, 60.0))
        )
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='HIST-UNIT'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }
        helper.createMultiItemInvoice(
            "SALE", null,
            listOf(InvoiceDraftLine(productId, "صنف وحدة تاريخية", "كرتون", 1.0, 60.0, 12.0)),
            paid = 60.0
        )
        val invoiceId = helper.readableDatabase.rawQuery(
            "SELECT id FROM invoices WHERE type='SALE'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }
        assertEquals(12.0, helper.readableDatabase.rawQuery(
            "SELECT base_qty FROM invoice_items WHERE invoice_id=?", arrayOf(invoiceId.toString())
        ).use { c -> c.moveToFirst(); c.getDouble(0) }, 0.0001)

        helper.updateProduct(
            productId, "صنف وحدة تاريخية", "HIST-UNIT", "حبة", 2.0, 5.0, 18.0, 0.0,
            extraUnits = listOf(ProductUnitDraft("كرتون", 24.0, 120.0))
        )
        helper.updateMultiItemInvoice(
            invoiceId, null,
            listOf(InvoiceDraftLine(productId, "صنف وحدة تاريخية", "كرتون", 1.0, 120.0, 24.0)),
            paid = 120.0
        )
        assertEquals(6.0, helper.products().single().qty, 0.0001)
        assertEquals(24.0, helper.readableDatabase.rawQuery(
            "SELECT base_qty FROM invoice_items WHERE invoice_id=?", arrayOf(invoiceId.toString())
        ).use { c -> c.moveToFirst(); c.getDouble(0) }, 0.0001)
    }

    @Test fun duplicateAdditionalUnitsAreRejectedWithoutDeletingExistingUnits() {
        helper.addProduct(
            "صنف وحدات مكررة", "DUP-UNIT", "حبة", 1.0, 2.0, 5.0, 0.0,
            extraUnits = listOf(ProductUnitDraft("كرتون", 12.0, 24.0))
        )
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='DUP-UNIT'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }
        assertThrows(IllegalArgumentException::class.java) {
            helper.updateProduct(
                productId, "صنف وحدات مكررة", "DUP-UNIT", "حبة", 1.0, 2.0, 5.0, 0.0,
                extraUnits = listOf(
                    ProductUnitDraft("كرتون", 12.0, 24.0),
                    ProductUnitDraft("كرتون", 24.0, 48.0)
                )
            )
        }
        assertEquals(1, helper.productUnits(productId).size)
        assertEquals(12.0, helper.productUnits(productId).single().factor, 0.0001)
    }

    @Test fun changingCostWithoutChangingQuantityCreatesASeparateRevaluationMovement() {
        helper.addProduct("صنف إعادة تقييم", "REVALUE", "حبة", 5.0, 10.0, 10.0, 0.0)
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='REVALUE'", null
        ).use { c -> c.moveToFirst(); c.getLong(0) }
        helper.updateProduct(productId, "صنف إعادة تقييم", "REVALUE", "حبة", 6.0, 10.0, 10.0, 0.0)
        val movement = helper.readableDatabase.rawQuery(
            "SELECT qty_change,value_delta,source FROM stock_movements WHERE source='REVALUATION' AND source_id=?",
            arrayOf(productId.toString())
        ).use { c -> c.moveToFirst(); Triple(c.getDouble(0), c.getDouble(1), c.getString(2)) }
        assertEquals(0.0, movement.first, 0.0001)
        assertEquals(10.0, movement.second, 0.0001)
        assertEquals("REVALUATION", movement.third)
    }

}
