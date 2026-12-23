package com.baqalati.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmployeeWritePolicyTest {
    @Test fun allSixRolesHaveLeastPrivilegeEntityBounds() {
        assertTrue(EmployeeWritePolicy.canWrite("OWNER", "currencies"))
        assertTrue(EmployeeWritePolicy.canWrite("MANAGER", "cash_accounts"))

        assertTrue(EmployeeWritePolicy.canWrite("ACCOUNTANT", "journal_entries"))
        assertFalse(EmployeeWritePolicy.canWrite("ACCOUNTANT", "products"))
        assertFalse(EmployeeWritePolicy.canWrite("ACCOUNTANT", "currencies"))

        assertTrue(EmployeeWritePolicy.canWrite("CASHIER", "invoices"))
        assertTrue(EmployeeWritePolicy.canWrite("CASHIER", "cash_entries"))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "cash_accounts"))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "currencies"))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "journal_entries"))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "expenses"))

        assertTrue(EmployeeWritePolicy.canWrite("INVENTORY", "products"))
        assertTrue(EmployeeWritePolicy.canWrite("INVENTORY", "stock_movements"))
        assertFalse(EmployeeWritePolicy.canWrite("INVENTORY", "invoices"))
        assertFalse(EmployeeWritePolicy.canWrite("VIEWER", "products"))
        assertFalse(EmployeeWritePolicy.canWrite("VIEWER", "cash_entries"))
    }

    @Test fun employeeOverridesMayRestrictButCannotExpandRoleBounds() {
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "currencies", writeOverride = true))
        assertFalse(EmployeeWritePolicy.canWrite("ACCOUNTANT", "cash_accounts", writeOverride = true))
        assertFalse(EmployeeWritePolicy.canWrite("VIEWER", "products", writeOverride = true))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "invoices", writeOverride = false))
        assertTrue(EmployeeWritePolicy.canWrite("INVENTORY", "products", writeOverride = true))
    }

    @Test fun cashierEventsAreLimitedToSalesAndCustomerReceipts() {
        assertTrue(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "invoices", "INSERT", SyncEventFacts(type = "SALE")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "invoices", "INSERT", SyncEventFacts(type = "PURCHASE")
        ))
        assertTrue(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "INSERT",
            SyncEventFacts(source = "SALE", direction = "IN", sourceRef = "invoice-uuid")
        ))
        assertTrue(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "INSERT",
            SyncEventFacts(
                source = "SETTLEMENT", direction = "IN", partyType = "CUSTOMER",
                partyRef = "customer-uuid", sourceRef = "customer-uuid"
            )
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "INSERT",
            SyncEventFacts(source = "MANUAL", direction = "IN")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "INSERT",
            SyncEventFacts(source = "SALE", direction = "OUT", sourceRef = "invoice-uuid")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "stock_movements", "INSERT",
            SyncEventFacts(source = "PURCHASE", sourceRef = "invoice-uuid")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "currencies", "UPDATE", SyncEventFacts()
        ))
    }

    @Test fun cashAccountsOperationsRemainManagementOnlyForEveryRole() {
        for (operation in listOf("INSERT", "UPDATE", "DELETE")) {
            assertTrue(EmployeeWritePolicy.canWriteEvent("OWNER", "cash_accounts", operation, SyncEventFacts()))
            assertTrue(EmployeeWritePolicy.canWriteEvent("MANAGER", "cash_accounts", operation, SyncEventFacts()))
            for (role in listOf("ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")) {
                assertFalse(
                    EmployeeWritePolicy.canWriteEvent(role, "cash_accounts", operation, SyncEventFacts()),
                    "$role must not $operation cash_accounts"
                )
            }
        }
    }

    @Test fun cashierCashEntryOperationsRequireAValidSalesReceipt() {
        val saleReceipt = SyncEventFacts(
            source = "SALE",
            direction = "IN",
            partyType = "CUSTOMER",
            partyLinked = true,
            partyRef = "customer-uuid",
            sourceRef = "invoice-uuid"
        )
        assertTrue(EmployeeWritePolicy.canWriteEvent("CASHIER", "cash_entries", "INSERT", saleReceipt))
        assertTrue(EmployeeWritePolicy.canWriteEvent("CASHIER", "cash_entries", "UPDATE", saleReceipt))
        assertFalse(EmployeeWritePolicy.canWriteEvent("CASHIER", "cash_entries", "DELETE", saleReceipt))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "UPDATE", saleReceipt.copy(direction = "OUT")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "CASHIER", "cash_entries", "UPDATE", saleReceipt.copy(source = "MANUAL")
        ))
    }

    @Test fun allRolesHaveOperationSpecificWriteBounds() {
        for (operation in listOf("INSERT", "UPDATE", "DELETE")) {
            assertTrue(EmployeeWritePolicy.canWriteEvent("OWNER", "products", operation, SyncEventFacts()))
            assertTrue(EmployeeWritePolicy.canWriteEvent("MANAGER", "products", operation, SyncEventFacts()))
            assertEqualsDecision("ACCOUNTANT", "journal_entries", operation, operation != "DELETE")
            assertEqualsDecision(
                "CASHIER", "invoices", operation, operation != "DELETE",
                SyncEventFacts(type = "SALE")
            )
            assertEqualsDecision("INVENTORY", "products", operation, operation != "DELETE")
            assertEqualsDecision("VIEWER", "products", operation, false)
        }
    }

    @Test fun accountantPurchaseCashEntriesRequirePurchaseSourceAndOutflow() {
        val purchasePayment = SyncEventFacts(
            source = "PURCHASE",
            direction = "OUT",
            partyType = "SUPPLIER",
            partyLinked = true,
            partyRef = "supplier-uuid",
            sourceRef = "purchase-invoice-uuid",
            currencyCode = "SAR",
            amount = 12.5,
            exchangeRate = 140.0
        )
        assertTrue(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT", purchasePayment
        ))
        assertTrue(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "UPDATE", purchasePayment
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "DELETE", purchasePayment
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(source = "SALE")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(direction = "IN")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(sourceRef = null)
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(partyType = "CUSTOMER")
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(partyRef = null)
        ))
        assertFalse(EmployeeWritePolicy.canWriteEvent(
            "ACCOUNTANT", "cash_entries", "INSERT",
            purchasePayment.copy(partyLinked = false)
        ))
        assertTrue(EmployeeWritePolicy.hasValidCashEntryMoney(purchasePayment))
        assertFalse(EmployeeWritePolicy.hasValidCashEntryMoney(
            purchasePayment.copy(amount = Double.NaN)
        ))
        assertFalse(EmployeeWritePolicy.hasValidCashEntryMoney(
            purchasePayment.copy(exchangeRate = 0.0)
        ))
    }

    private fun assertEqualsDecision(
        role: String,
        entity: String,
        operation: String,
        expected: Boolean,
        facts: SyncEventFacts = SyncEventFacts()
    ) {
        assertTrue(
            EmployeeWritePolicy.canWriteEvent(role, entity, operation, facts) == expected,
            "$role $operation on $entity should be $expected"
        )
    }
}
