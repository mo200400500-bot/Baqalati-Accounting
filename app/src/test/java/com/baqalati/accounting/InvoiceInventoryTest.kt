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
}
