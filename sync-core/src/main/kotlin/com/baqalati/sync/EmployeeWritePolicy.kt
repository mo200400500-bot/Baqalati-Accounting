package com.baqalati.sync

/**
 * Client-side mirror of the server write boundary. The server remains authoritative;
 * this policy is intentionally deterministic so screens, local workflows and tests
 * can share the same role ceiling without depending on Android or Supabase classes.
 */
object EmployeeWritePolicy {
    val entities: Set<String> = setOf(
        "products", "product_units", "parties", "invoices", "invoice_items",
        "stock_movements", "cash_entries", "journal_entries", "journal_vouchers",
        "expenses", "currencies", "cash_accounts", "party_balances",
        "annual_closings", "annual_opening_balances"
    )

    private val roleWrites: Map<String, Set<String>> = mapOf(
        "ACCOUNTANT" to setOf(
            "parties", "invoices", "invoice_items", "stock_movements", "cash_entries",
            "journal_entries", "journal_vouchers", "expenses", "party_balances",
            "annual_closings", "annual_opening_balances"
        ),
        "CASHIER" to setOf(
            "parties", "invoices", "invoice_items", "stock_movements", "cash_entries",
            "party_balances"
        ),
        "INVENTORY" to setOf("products", "product_units", "stock_movements"),
        "VIEWER" to emptySet()
    )

    /**
     * Overrides are owner-managed per-entity write switches. They can grant or revoke
     * INSERT/UPDATE for an entity, but can never grant DELETE or cash-account access
     * to a non-management role.
     */
    fun canWrite(
        role: String?,
        entity: String,
        operation: String,
        overrides: Map<String, Boolean> = emptyMap()
    ): Boolean {
        val normalizedRole = role?.trim()?.uppercase().orEmpty()
        val normalizedEntity = entity.trim().lowercase()
        val normalizedOperation = operation.trim().uppercase()
        if (normalizedEntity !in entities) return false
        if (normalizedOperation !in setOf("INSERT", "UPDATE", "DELETE")) return false
        if (normalizedRole == "OWNER" || normalizedRole == "MANAGER") return true
        if (normalizedRole !in roleWrites) return false
        if (normalizedOperation == "DELETE") return false
        if (normalizedEntity == "cash_accounts") return false
        return overrides[normalizedEntity] ?: (normalizedEntity in roleWrites.getValue(normalizedRole))
    }

    /** Cashiers may post sales receipts and customer settlements; purchase/expense/manual cash is restricted. */
    fun isCashEntrySourceAllowed(role: String?, source: String?): Boolean {
        val normalizedRole = role?.trim()?.uppercase().orEmpty()
        val normalizedSource = source?.trim()?.uppercase().orEmpty()
        return when (normalizedRole) {
            "OWNER", "MANAGER" -> true
            "ACCOUNTANT" -> normalizedSource in setOf("SALE", "PURCHASE", "SETTLEMENT", "EXPENSE", "MANUAL")
            "CASHIER" -> normalizedSource in setOf("SALE", "SETTLEMENT")
            else -> false
        }
    }
}
