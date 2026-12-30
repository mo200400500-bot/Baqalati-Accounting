package com.baqalati.accounting

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CurrencyManagementTest {
    private lateinit var helper: BaqalatiDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        helper = BaqalatiDatabase(context)
        helper.writableDatabase
    }

    @After fun tearDown() { helper.close() }

    @Test fun customCurrencyCanBeCreatedRatedAndUsedAcrossSalesAndExpenses() {
        helper.addCurrency("EUR", "يورو", 600.0)
        helper.updateCurrencyRate("EUR", 610.0)
        assertEquals(610.0, helper.currencyRate("EUR"), 0.0001)
        assertTrue(helper.currencies().any { it.code == "EUR" && it.active })

        helper.addProduct("منتج تجريبي", "EUR-ITEM", "حبة", 100.0, 150.0, 5.0, 0.0)
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='EUR-ITEM'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }
        helper.createMultiItemInvoice(
            type = "SALE",
            partyId = null,
            lines = listOf(InvoiceDraftLine(productId, "منتج تجريبي", "حبة", 1.0, 1.0, 1.0)),
            paid = 1.0,
            currencyCode = "EUR",
            exchangeRate = 610.0
        )
        helper.addExpense("مصروف يورو", "مصروفات عامة", 0.25, currencyCode = "EUR", exchangeRate = 610.0)

        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM invoices WHERE currency_code='EUR'", null
        ).use { it.moveToFirst(); it.getInt(0) })
        assertEquals(1, helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM expenses WHERE currency_code='EUR'", null
        ).use { it.moveToFirst(); it.getInt(0) })
        assertEquals(0.75, helper.cashBalancesByCurrency()["EUR"] ?: 0.0, 0.0001)
    }

    @Test fun foreignCurrencyCogsRemainInBaseCurrencyAndExpensesAreCountedOnce() {
        helper.addCurrency("EUR", "يورو", 600.0)
        helper.addProduct("صنف محاسبي", "EUR-ACCOUNTING", "حبة", 100.0, 150.0, 5.0, 0.0)
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='EUR-ACCOUNTING'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        helper.createMultiItemInvoice(
            type = "SALE",
            partyId = null,
            lines = listOf(InvoiceDraftLine(productId, "صنف محاسبي", "حبة", 1.0, 1.0, 1.0)),
            paid = 1.0,
            currencyCode = "EUR",
            exchangeRate = 600.0
        )
        helper.addExpense("مصروف يورو", "مصروفات عامة", 0.5, currencyCode = "EUR", exchangeRate = 600.0)

        val cogsDebit = helper.readableDatabase.rawQuery(
            "SELECT debit FROM journal_entries WHERE account='COST_OF_GOODS_SOLD'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getDouble(0) }
        val report = helper.report("0001-01-01", "9999-12-31")
        assertEquals(100.0, cogsDebit, 0.0001)
        assertEquals(100.0, report.costOfSales, 0.0001)
        assertEquals(300.0, report.expenses, 0.0001)
        assertEquals(200.0, report.netProfit, 0.0001)
        assertEquals(report.journalDebits, report.journalCredits, 0.0001)
    }

    @Test fun foreignCurrencyPurchaseUpdatesWeightedCostAndLaterSaleUsesThatBaseCost() {
        helper.addCurrency("EUR", "يورو", 600.0)
        helper.addProduct("صنف تكلفة موزونة", "EUR-WEIGHTED", "حبة", 100.0, 250.0, 4.0, 0.0)
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='EUR-WEIGHTED'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        helper.createMultiItemInvoice(
            type = "PURCHASE", partyId = null,
            lines = listOf(InvoiceDraftLine(productId, "صنف تكلفة موزونة", "حبة", 2.0, 0.5, 1.0)),
            paid = 1.0, currencyCode = "EUR", exchangeRate = 600.0
        )
        assertEquals(6.0, helper.products().single().qty, 0.0001)
        assertEquals(1000.0 / 6.0, helper.products().single().cost, 0.0001)

        helper.createMultiItemInvoice(
            type = "SALE", partyId = null,
            lines = listOf(InvoiceDraftLine(productId, "صنف تكلفة موزونة", "حبة", 1.0, 0.3, 1.0)),
            paid = 0.3, currencyCode = "EUR", exchangeRate = 600.0
        )

        val cogs = helper.readableDatabase.rawQuery(
            "SELECT debit FROM journal_entries WHERE account='COST_OF_GOODS_SOLD'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getDouble(0) }
        val report = helper.report("0001-01-01", "9999-12-31")
        assertEquals(1000.0 / 6.0, cogs, 0.0001)
        assertEquals(1000.0 / 6.0, report.costOfSales, 0.0001)
        assertEquals(report.journalDebits, report.journalCredits, 0.0001)
        assertEquals(5.0, helper.products().single().qty, 0.0001)
    }

    @Test fun invoiceUnitFactorMustMatchTheProductUnitCatalog() {
        helper.addProduct(
            "صنف بوحدات", "UNIT-FACTOR", "حبة", 10.0, 20.0, 24.0, 0.0,
            extraUnits = listOf(ProductUnitDraft("كرتون", 12.0, 240.0))
        )
        val productId = helper.readableDatabase.rawQuery(
            "SELECT id FROM products WHERE sku='UNIT-FACTOR'", null
        ).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

        assertThrows(IllegalArgumentException::class.java) {
            helper.createMultiItemInvoice(
                type = "SALE",
                partyId = null,
                lines = listOf(InvoiceDraftLine(productId, "صنف بوحدات", "كرتون", 1.0, 240.0, 1.0)),
                paid = 240.0
            )
        }
        assertEquals(0, helper.invoices().size)
        assertEquals(24.0, helper.products().single().qty, 0.0001)
    }

    @Test fun inactiveCurrencyCannotBeUsedForNewTransactions() {
        helper.addCurrency("KWD", "دينار كويتي", 1700.0)
        helper.setCurrencyActive("KWD", false)
        assertFalse(helper.currencies().any { it.code == "KWD" })
        assertTrue(helper.currencies(includeInactive = true).any { it.code == "KWD" && !it.active })
        assertThrows(IllegalArgumentException::class.java) {
            helper.addCash("IN", 1.0, "اختبار عملة موقوفة", currencyCode = "KWD", exchangeRate = 1700.0)
        }
    }

    @Test fun currencyWithHistoricalCashActivityCannotBeDeactivated() {
        helper.addCurrency("BHD", "دينار بحريني", 990.0)
        helper.addCash("IN", 2.0, "رصيد تجريبي", currencyCode = "BHD", exchangeRate = 990.0)
        assertThrows(IllegalArgumentException::class.java) { helper.setCurrencyActive("BHD", false) }
        assertTrue(helper.currencies().any { it.code == "BHD" && it.active })
    }

    @Test fun nonFiniteAmountsAndQuantitiesAreRejectedBeforePosting() {
        assertThrows(IllegalArgumentException::class.java) {
            helper.addCash("IN", Double.POSITIVE_INFINITY, "مبلغ غير صالح")
        }
        assertThrows(IllegalArgumentException::class.java) {
            helper.addExpense("مصروف غير صالح", "مصروفات عامة", Double.NaN)
        }
        assertThrows(IllegalArgumentException::class.java) {
            helper.addProduct("صنف غير صالح", "INF-ITEM", "حبة", Double.POSITIVE_INFINITY, 10.0, 1.0, 0.0)
        }
    }

    @Test fun baseCurrencyCannotBeDeactivatedAndInvalidRatesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { helper.setCurrencyActive("YER", false) }
        assertThrows(IllegalArgumentException::class.java) { helper.addCurrency("BAD", "عملة غير صحيحة", Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { helper.addCurrency("BAD", "عملة غير صحيحة", Double.POSITIVE_INFINITY) }
    }
}
