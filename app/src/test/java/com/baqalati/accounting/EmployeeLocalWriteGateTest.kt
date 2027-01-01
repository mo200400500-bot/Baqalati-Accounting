package com.baqalati.accounting

import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test

class EmployeeLocalWriteGateTest {
    @After fun resetGate() {
        EmployeeLocalWriteGate.configure(false, null, emptyMap(), true)
    }

    @Test fun linkedInstallationsFailClosedUntilMembershipIsVerified() {
        EmployeeLocalWriteGate.configure(true, null, emptyMap(), false)
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("invoices", "INSERT")
        }
    }

    @Test fun cashierCannotPurchaseDeleteProductsOrUseManualCash() {
        EmployeeLocalWriteGate.configure(true, "CASHIER", emptyMap(), true)
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireInvoiceWrite("PURCHASE", "INSERT")
        }
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("products", "DELETE")
        }
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireCashEntryWrite("MANUAL", "OUT", null)
        }
        EmployeeLocalWriteGate.requireInvoiceWrite("SALE", "INSERT")
        EmployeeLocalWriteGate.requireCashEntryWrite("SETTLEMENT", "IN", "CUSTOMER")
    }

    @Test fun accountantCanWriteAccountingEntitiesButCannotDelete() {
        EmployeeLocalWriteGate.configure(true, "ACCOUNTANT", emptyMap(), true)
        EmployeeLocalWriteGate.requireWrite("expenses", "INSERT")
        EmployeeLocalWriteGate.requireInvoiceWrite("PURCHASE", "INSERT")
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("cash_entries", "DELETE")
        }
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("products", "INSERT")
        }
    }
    @Test fun inventoryMayMaintainUnitsButCannotDeleteThem() {
        EmployeeLocalWriteGate.configure(true, "INVENTORY", emptyMap(), true)
        EmployeeLocalWriteGate.requireWrite("products", "UPDATE")
        EmployeeLocalWriteGate.requireWrite("product_units", "UPDATE")
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("product_units", "DELETE")
        }
        EmployeeLocalWriteGate.configure(true, "INVENTORY", mapOf("products" to false), true)
        assertThrows(IllegalStateException::class.java) {
            EmployeeLocalWriteGate.requireWrite("products", "UPDATE")
        }
    }

}
