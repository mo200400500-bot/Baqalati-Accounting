package com.baqalati.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmployeeWritePolicyTest {
    @Test fun managementRolesHaveFullEntityAccess() {
        for (role in listOf("OWNER", "MANAGER")) {
            assertTrue(EmployeeWritePolicy.canWrite(role, "cash_accounts", "DELETE"))
            assertTrue(EmployeeWritePolicy.canWrite(role, "products", "UPDATE"))
        }
    }

    @Test fun roleCeilingsMatchTheCloudPolicy() {
        assertTrue(EmployeeWritePolicy.canWrite("ACCOUNTANT", "expenses", "INSERT"))
        assertFalse(EmployeeWritePolicy.canWrite("ACCOUNTANT", "products", "UPDATE"))
        assertTrue(EmployeeWritePolicy.canWrite("CASHIER", "invoices", "INSERT"))
        assertFalse(EmployeeWritePolicy.canWrite("CASHIER", "expenses", "INSERT"))
        assertTrue(EmployeeWritePolicy.canWrite("INVENTORY", "products", "UPDATE"))
        assertFalse(EmployeeWritePolicy.canWrite("INVENTORY", "cash_entries", "INSERT"))
        assertFalse(EmployeeWritePolicy.canWrite("VIEWER", "products", "INSERT"))
    }

    @Test fun nonManagementCannotDeleteOrWriteCashAccountsEvenWithOverrides() {
        for (role in listOf("ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")) {
            assertFalse(EmployeeWritePolicy.canWrite(role, "products", "DELETE", mapOf("products" to true)))
            assertFalse(EmployeeWritePolicy.canWrite(role, "cash_accounts", "INSERT", mapOf("cash_accounts" to true)))
        }
    }

    @Test fun ownerOverridesCanGrantOrRevokeNonDeleteWrites() {
        assertTrue(EmployeeWritePolicy.canWrite("VIEWER", "products", "INSERT", mapOf("products" to true)))
        assertFalse(EmployeeWritePolicy.canWrite("ACCOUNTANT", "expenses", "UPDATE", mapOf("expenses" to false)))
        assertFalse(EmployeeWritePolicy.canWrite("VIEWER", "unknown_table", "INSERT", mapOf("unknown_table" to true)))
    }

    @Test fun cashEntrySourcesAreConstrainedByRole() {
        assertTrue(EmployeeWritePolicy.isCashEntrySourceAllowed("CASHIER", "SALE"))
        assertTrue(EmployeeWritePolicy.isCashEntrySourceAllowed("CASHIER", "SETTLEMENT"))
        assertFalse(EmployeeWritePolicy.isCashEntrySourceAllowed("CASHIER", "PURCHASE"))
        assertFalse(EmployeeWritePolicy.isCashEntrySourceAllowed("CASHIER", "EXPENSE"))
        assertFalse(EmployeeWritePolicy.isCashEntrySourceAllowed("CASHIER", "MANUAL"))
        assertTrue(EmployeeWritePolicy.isCashEntrySourceAllowed("ACCOUNTANT", "EXPENSE"))
        assertTrue(EmployeeWritePolicy.isCashEntrySourceAllowed("OWNER", "MANUAL"))
    }
}
