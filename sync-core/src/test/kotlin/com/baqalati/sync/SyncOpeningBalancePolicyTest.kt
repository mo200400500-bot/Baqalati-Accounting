package com.baqalati.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncOpeningBalancePolicyTest {
    @Test fun openingBalanceAccountTypesResolveOnlyToTheirOwnEntityTable() {
        assertEquals(null, SyncEntityPolicy.openingBalanceAccountParent("CASH"))
        assertEquals("products", SyncEntityPolicy.openingBalanceAccountParent("INVENTORY"))
        assertEquals("parties", SyncEntityPolicy.openingBalanceAccountParent("RECEIVABLE"))
        assertEquals("parties", SyncEntityPolicy.openingBalanceAccountParent("PAYABLE"))
        assertEquals("parties", SyncEntityPolicy.openingBalanceAccountParent("CUSTOMER"))
        assertEquals("parties", SyncEntityPolicy.openingBalanceAccountParent("SUPPLIER"))
        assertEquals("products", SyncEntityPolicy.openingBalanceAccountParent("inventory"))
    }

    @Test fun unsupportedOpeningAccountTypesRemainBlocked() {
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("CASH"))
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("INVENTORY"))
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("RECEIVABLE"))
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("PAYABLE"))
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("CUSTOMER"))
        assertTrue(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("SUPPLIER"))
        assertFalse(SyncEntityPolicy.isSupportedOpeningBalanceAccountType("ACCOUNT"))
    }
}
