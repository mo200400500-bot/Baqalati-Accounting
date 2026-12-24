package com.baqalati.sync

/** Portable identity and relationship rules shared by JVM tests and Android inbox application. */
object SyncEntityPolicy {
    fun isSameOrganization(localOrganization: String?, accountOrganization: String?): Boolean =
        !localOrganization.isNullOrBlank() &&
            !accountOrganization.isNullOrBlank() &&
            localOrganization.equals(accountOrganization, ignoreCase = true)

    val relationships: Map<String, Map<String, String>> = mapOf(
        "product_units" to mapOf("product_id" to "products"),
        "invoices" to mapOf("party_id" to "parties", "product_id" to "products"),
        "invoice_items" to mapOf("invoice_id" to "invoices", "product_id" to "products"),
        "stock_movements" to mapOf("product_id" to "products"),
        "cash_entries" to mapOf("party_id" to "parties"),
        "party_balances" to mapOf("party_id" to "parties")
    )

    /** CASH has no polymorphic account id; inventory and party balances use distinct tables. */
    fun openingBalanceAccountParent(accountType: String): String? = when (accountType.uppercase()) {
        "INVENTORY" -> "products"
        "RECEIVABLE", "PAYABLE", "CUSTOMER", "SUPPLIER" -> "parties"
        "CASH" -> null
        else -> null
    }

    fun isSupportedOpeningBalanceAccountType(accountType: String): Boolean =
        accountType.uppercase() in setOf("CASH", "INVENTORY", "RECEIVABLE", "PAYABLE", "CUSTOMER", "SUPPLIER")

    val insertOrder = listOf(
        "currencies", "products", "parties", "journal_vouchers", "expenses", "invoices",
        "product_units", "invoice_items", "stock_movements", "cash_entries", "journal_entries",
        "cash_accounts", "party_balances", "annual_closings", "annual_opening_balances"
    )
    val deleteOrder: List<String> = insertOrder.asReversed()

    fun versionDecision(current: Long, incoming: Long): VersionDecision = when {
        incoming <= current -> VersionDecision.IGNORE_STALE
        incoming == current + 1 -> VersionDecision.APPLY
        else -> VersionDecision.WAIT_FOR_GAP
    }

    fun eventPriority(operation: String, table: String): Int {
        val rank = insertOrder.indexOf(table).let { if (it < 0) Int.MAX_VALUE / 4 else it }
        return when (operation.uppercase()) {
            "INSERT" -> rank
            // Product snapshots produced by invoices are derived from their stock movements.
            // Push ordinary updates first and product updates last so the server can validate
            // the quantity/cost delta against the already accepted movement events.
            "UPDATE" -> insertOrder.size + rank + if (table == "products") insertOrder.size else 0
            "DELETE" -> insertOrder.size * 3 + (insertOrder.lastIndex - rank)
            else -> Int.MAX_VALUE
        }
    }

    fun sourceParent(table: String, source: String): String? = when (table) {
        "stock_movements" -> when (source) {
            "SALE", "PURCHASE" -> "invoices"
            "OPENING", "ADJUSTMENT" -> "products"
            else -> null
        }
        "cash_entries" -> when (source) {
            "SALE", "PURCHASE" -> "invoices"
            "SETTLEMENT" -> "parties"
            "EXPENSE" -> "expenses"
            else -> null
        }
        "journal_entries" -> when (source) {
            "INVOICE_SALE", "INVOICE_PURCHASE" -> "invoices"
            "EXPENSE" -> "expenses"
            "CASH_MANUAL" -> "cash_entries"
            "MANUAL_VOUCHER" -> "journal_vouchers"
            "OPENING_STOCK", "PRODUCT_ADJUSTMENT" -> "products"
            else -> null
        }
        else -> null
    }

    enum class VersionDecision { APPLY, IGNORE_STALE, WAIT_FOR_GAP }
}
