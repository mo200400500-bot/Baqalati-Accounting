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
class OpeningBalanceVoucherTest {
    private lateinit var helper: BaqalatiDatabase

    @Before fun setUp() {
        EmployeeLocalWriteGate.configure(false, null, emptyMap(), true)
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("baqalati.db")
        helper = BaqalatiDatabase(context)
        helper.writableDatabase
    }

    @After fun tearDown() {
        helper.close()
        EmployeeLocalWriteGate.configure(false, null, emptyMap(), true)
    }

    @Test fun openingJournalVoucherIsBalancedAndUniquePerFiscalYear() {
        val number = helper.createOpeningJournalVoucher(
            fiscalYear = 2027,
            effectiveDate = "2027-01-01",
            description = "الأرصدة الافتتاحية",
            lines = listOf(
                OpeningJournalLine("BANK", 1500.0, 0.0),
                OpeningJournalLine("INVENTORY", 500.0, 0.0),
                OpeningJournalLine("OPENING_EQUITY", 0.0, 2000.0)
            )
        )

        assertEquals(1, helper.journalVouchers().size)
        assertEquals(number, helper.journalVouchers().single().number)
        assertEquals(2000.0, helper.journalVouchers().single().amount, 0.0001)
        assertEquals(2000.0, helper.report("2027-01-01", "2027-12-31").journalDebits, 0.0001)
        assertEquals(2000.0, helper.report("2027-01-01", "2027-12-31").journalCredits, 0.0001)

        assertThrows(IllegalArgumentException::class.java) {
            helper.createOpeningJournalVoucher(
                2027, "2027-01-01", "قيد مكرر",
                listOf(OpeningJournalLine("CASH", 1.0, 0.0), OpeningJournalLine("CAPITAL", 0.0, 1.0))
            )
        }
        assertEquals(1, helper.journalVouchers().size)
    }

    @Test fun unbalancedOpeningVoucherDoesNotWriteAnyRows() {
        assertThrows(IllegalArgumentException::class.java) {
            helper.createOpeningJournalVoucher(
                2027, "2027-01-01", "قيد غير متوازن",
                listOf(OpeningJournalLine("CASH", 100.0, 0.0), OpeningJournalLine("CAPITAL", 0.0, 90.0))
            )
        }
        assertEquals(0, helper.journalVouchers().size)
        assertEquals(0, helper.journalEntries().size)
    }

    @Test fun openingCashBalanceUpdatesCurrencyAndCreatesBalancedVoucherOnce() {
        val number = helper.createOpeningCashBalance(10.0, "SAR", 140.0)

        assertEquals(10.0, helper.cashBalancesByCurrency()["SAR"] ?: 0.0, 0.0001)
        assertEquals(setOf("SAR"), helper.openingCashCurrencies())
        assertEquals(number, helper.journalVouchers().single().number)
        assertEquals(1400.0, helper.journalVouchers().single().amount, 0.0001)
        val report = helper.report("0001-01-01", "9999-12-31")
        assertEquals(1400.0, report.journalDebits, 0.0001)
        assertEquals(1400.0, report.journalCredits, 0.0001)
        assertEquals(0.0, report.otherIncome, 0.0001)
        assertEquals(0.0, report.netProfit, 0.0001)
        assertEquals(1400.0, report.cashBalance, 0.0001)
        assertEquals(1, helper.cashEntries().size)
        assertEquals("رصيد افتتاحي للصندوق", helper.cashEntries().single().note)

        assertThrows(IllegalArgumentException::class.java) {
            helper.createOpeningCashBalance(5.0, "SAR", 140.0)
        }
        assertEquals(10.0, helper.cashBalancesByCurrency()["SAR"] ?: 0.0, 0.0001)
        assertEquals(1, helper.cashEntries().size)
    }

    @Test fun accountantCannotInitializeManagementOnlyCashAccount() {
        EmployeeLocalWriteGate.configure(true, "ACCOUNTANT", emptyMap(), true)
        assertThrows(IllegalStateException::class.java) {
            helper.createOpeningCashBalance(100.0, "YER", 1.0)
        }
        assertEquals(0.0, helper.cashBalancesByCurrency()["YER"] ?: 0.0, 0.0001)
        assertEquals(0, helper.cashEntries().size)
    }
    @Test fun cashOpeningCannotBeDuplicatedInGeneralOpeningVoucher() {
        helper.createOpeningCashBalance(100.0, "YER", 1.0)
        assertThrows(IllegalArgumentException::class.java) {
            helper.createOpeningJournalVoucher(
                2027, "2027-01-01", "افتتاح عام يتضمن النقدية",
                listOf(OpeningJournalLine("CASH", 100.0, 0.0), OpeningJournalLine("OPENING_EQUITY", 0.0, 100.0))
            )
        }
        assertEquals(1, helper.journalVouchers().size)
    }

    @Test fun generalOpeningVoucherCannotSetCashOutsideTheCurrencyCashFlow() {
        assertThrows(IllegalArgumentException::class.java) {
            helper.createOpeningJournalVoucher(
                2027, "2027-01-01", "افتتاح عام",
                listOf(OpeningJournalLine("CASH", 100.0, 0.0), OpeningJournalLine("OPENING_EQUITY", 0.0, 100.0))
            )
        }
        assertEquals(0, helper.journalVouchers().size)
        helper.createOpeningCashBalance(100.0, "YER", 1.0)
        assertEquals(100.0, helper.cashBalancesByCurrency()["YER"] ?: 0.0, 0.0001)
    }

}
