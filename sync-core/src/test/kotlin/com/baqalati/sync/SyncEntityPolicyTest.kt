package com.baqalati.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncEntityPolicyTest {
    @Test fun organizationIdentityMustMatchBeforeSync() {
        val id = "abcdef12-3456-4000-8000-000000000001"
        assertTrue(SyncEntityPolicy.isSameOrganization(id, id.uppercase()))
        assertFalse(SyncEntityPolicy.isSameOrganization(id, "00000000-0000-4000-8000-000000000002"))
        assertFalse(SyncEntityPolicy.isSameOrganization(id, null))
        assertFalse(SyncEntityPolicy.isSameOrganization("", id))
    }

    @Test fun invoiceAndLinesResolveParentsByUuidRelationship() {
        assertEquals(mapOf("party_id" to "parties", "product_id" to "products"), SyncEntityPolicy.relationships["invoices"])
        assertEquals(mapOf("invoice_id" to "invoices", "product_id" to "products"), SyncEntityPolicy.relationships["invoice_items"])
        assertTrue(SyncEntityPolicy.insertOrder.indexOf("products") < SyncEntityPolicy.insertOrder.indexOf("invoices"))
        assertTrue(SyncEntityPolicy.insertOrder.indexOf("invoices") < SyncEntityPolicy.insertOrder.indexOf("invoice_items"))
    }

    @Test fun inventoryCashAndPartyBalancesHaveUuidParents() {
        assertEquals("products", SyncEntityPolicy.relationships.getValue("stock_movements")["product_id"])
        assertEquals("parties", SyncEntityPolicy.relationships.getValue("cash_entries")["party_id"])
        assertEquals("parties", SyncEntityPolicy.relationships.getValue("party_balances")["party_id"])
        assertEquals("invoices", SyncEntityPolicy.sourceParent("stock_movements", "SALE"))
        assertEquals("products", SyncEntityPolicy.sourceParent("stock_movements", "OPENING"))
        assertEquals("products", SyncEntityPolicy.sourceParent("stock_movements", "ADJUSTMENT"))
        assertEquals("invoices", SyncEntityPolicy.sourceParent("cash_entries", "PURCHASE"))
        assertEquals("parties", SyncEntityPolicy.sourceParent("cash_entries", "SETTLEMENT"))
        assertEquals("expenses", SyncEntityPolicy.sourceParent("cash_entries", "EXPENSE"))
        assertEquals("cash_entries", SyncEntityPolicy.sourceParent("journal_entries", "CASH_MANUAL"))
        assertEquals("journal_vouchers", SyncEntityPolicy.sourceParent("journal_entries", "MANUAL_VOUCHER"))
        assertEquals("products", SyncEntityPolicy.sourceParent("journal_entries", "OPENING_STOCK"))
        assertEquals("products", SyncEntityPolicy.sourceParent("journal_entries", "PRODUCT_ADJUSTMENT"))
        assertEquals(null, SyncEntityPolicy.sourceParent("cash_entries", "UNKNOWN"))
    }

    @Test fun deletesReverseTheInsertionDependencyOrder() {
        assertEquals(SyncEntityPolicy.insertOrder.reversed(), SyncEntityPolicy.deleteOrder)
        assertTrue(SyncEntityPolicy.deleteOrder.indexOf("invoice_items") < SyncEntityPolicy.deleteOrder.indexOf("invoices"))
    }

    @Test fun eventPriorityAppliesParentsFirstAndDeletesChildrenFirst() {
        assertTrue(SyncEntityPolicy.eventPriority("INSERT", "products") < SyncEntityPolicy.eventPriority("INSERT", "invoices"))
        assertTrue(SyncEntityPolicy.eventPriority("INSERT", "invoices") < SyncEntityPolicy.eventPriority("INSERT", "invoice_items"))
        assertTrue(SyncEntityPolicy.eventPriority("DELETE", "invoice_items") < SyncEntityPolicy.eventPriority("DELETE", "invoices"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "invoices") < SyncEntityPolicy.eventPriority("INSERT", "invoice_items"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "invoices") < SyncEntityPolicy.eventPriority("UPDATE", "parties"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "cash_entries") < SyncEntityPolicy.eventPriority("UPDATE", "parties"))
        assertTrue(SyncEntityPolicy.eventPriority("DELETE", "invoice_items") < SyncEntityPolicy.eventPriority("INSERT", "invoice_items"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "parties") > SyncEntityPolicy.eventPriority("DELETE", "parties"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "stock_movements") < SyncEntityPolicy.eventPriority("UPDATE", "products"))
        assertTrue(SyncEntityPolicy.eventPriority("UPDATE", "products") > SyncEntityPolicy.eventPriority("DELETE", "invoice_items"))
    }

    @Test fun blockedEntityAndBlockedParentBothDeferDependentEvents() {
        val invoice = "invoices" to "invoice-1"
        val line = "invoice_items" to "line-1"
        val blocked = setOf(invoice, line)

        assertTrue(SyncEntityPolicy.isDependencyBlocked(line, emptyList(), blocked))
        assertTrue(SyncEntityPolicy.isDependencyBlocked("stock_movements" to "move-1", listOf(invoice), blocked))
        assertFalse(SyncEntityPolicy.isDependencyBlocked("invoice_items" to "line-2", emptyList(), blocked))
        assertFalse(SyncEntityPolicy.isDependencyBlocked("invoice_items" to "line-2", listOf("invoices" to "invoice-2"), blocked))
    }

    @Test fun dependencyBlockingCascadesFromParentToGrandchild() {
        val blocked = mutableSetOf("parties" to "party-1")
        val invoice = "invoices" to "invoice-1"
        val line = "invoice_items" to "line-1"

        assertTrue(
            SyncEntityPolicy.isDependencyBlocked(
                invoice, listOf("parties" to "party-1"), blocked
            )
        )

        blocked += invoice

        assertTrue(
            SyncEntityPolicy.isDependencyBlocked(
                line, listOf(invoice), blocked
            )
        )

        blocked += line

        assertTrue(
            SyncEntityPolicy.isDependencyBlocked(
                "stock_movements" to "move-1", listOf(line), blocked
            )
        )

        assertFalse(
            SyncEntityPolicy.isDependencyBlocked(
                "invoices" to "invoice-2",
                listOf("parties" to "party-2"), blocked
            )
        )
    }

    @Test fun repeatedAndOutOfOrderVersionsCannotOverwriteNewerState() {
        assertEquals(SyncEntityPolicy.VersionDecision.APPLY, SyncEntityPolicy.versionDecision(3, 4))
        assertEquals(SyncEntityPolicy.VersionDecision.IGNORE_STALE, SyncEntityPolicy.versionDecision(4, 4))
        assertEquals(SyncEntityPolicy.VersionDecision.IGNORE_STALE, SyncEntityPolicy.versionDecision(4, 3))
        assertEquals(SyncEntityPolicy.VersionDecision.WAIT_FOR_GAP, SyncEntityPolicy.versionDecision(2, 4))
    }
}
