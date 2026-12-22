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
