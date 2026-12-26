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

    /** A blocked entity must not be resent in the same sync pass, even when it has no parent refs. */
    fun isDependencyBlocked(
        entity: Pair<String, String>,
        references: Iterable<Pair<String, String>>,
        blockedEntities: Set<Pair<String, String>>
    ): Boolean = entity in blockedEntities || references.any { it in blockedEntities }

    fun versionDecision(current: Long, incoming: Long): VersionDecision = when {
        incoming <= current -> VersionDecision.IGNORE_STALE
        incoming == current + 1 -> VersionDecision.APPLY
        else -> VersionDecision.WAIT_FOR_GAP
    }

    fun eventPriority(operation: String, table: String): Int {
        val rank = insertOrder.indexOf(table).let { if (it < 0) Int.MAX_VALUE / 4 else it }
        return when (operation.uppercase()) {
            // Remove old dependent rows before creating replacement rows. Keep INSERT
            // ordering strictly parent-first; only UPDATE snapshots receive extra deferral.
            "DELETE" -> insertOrder.lastIndex - rank
            "INSERT" -> insertOrder.size + rank
            "UPDATE" -> insertOrder.size + rank +
                (if (table == "parties") insertOrder.size * 2 else 0) +
                (if (table == "products") insertOrder.size * 3 else 0)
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
