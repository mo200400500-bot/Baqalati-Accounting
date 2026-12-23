package com.baqalati.sync

/** Client-side write bounds that mirror the authoritative Supabase sync policy. */
object EmployeeWritePolicy {
    val entities = setOf(
        "products", "product_units", "parties", "invoices", "invoice_items",
        "stock_movements", "cash_entries", "journal_entries", "journal_vouchers",
        "expenses", "currencies", "cash_accounts", "party_balances",
        "annual_closings", "annual_opening_balances"
    )

    private val writableByRole = mapOf(
        "ACCOUNTANT" to setOf(
            "parties", "invoices", "invoice_items", "stock_movements",
            "cash_entries", "journal_entries", "journal_vouchers", "expenses",
            "party_balances", "annual_closings", "annual_opening_balances"
        ),
        "CASHIER" to setOf(
            "parties", "invoices", "invoice_items", "stock_movements",
            "cash_entries", "party_balances"
        ),
        "INVENTORY" to setOf("products", "product_units", "stock_movements"),
        "VIEWER" to emptySet()
    )

    fun canWrite(role: String, entity: String, writeOverride: Boolean? = null): Boolean {
        val normalizedRole = role.uppercase()
        if (entity !in entities) return false
        if (normalizedRole == "OWNER" || normalizedRole == "MANAGER") return true
        if (entity !in writableByRole[normalizedRole].orEmpty()) return false
        return writeOverride != false
    }

    fun hasValidCashEntryMoney(facts: SyncEventFacts): Boolean =
        facts.currencyCode?.isNotBlank() == true &&
            facts.amount?.let { it.isFinite() && it > 0.0 } == true &&
            facts.exchangeRate?.let { it.isFinite() && it > 0.0 } == true

    fun canWriteEvent(
        role: String,
        entity: String,
        operation: String,
        facts: SyncEventFacts
    ): Boolean {
        val normalizedRole = role.uppercase()
        if (operation.uppercase() !in setOf("INSERT", "UPDATE", "DELETE")) return false
        if (normalizedRole == "OWNER" || normalizedRole == "MANAGER") {
            return entity in entities
        }
        if (operation.uppercase() == "DELETE") return false
        if (!canWrite(normalizedRole, entity)) return false
        if (entity == "cash_entries") return when (normalizedRole) {
            "CASHIER" -> when (facts.source) {
                "SALE" -> facts.direction == "IN" && !facts.sourceRef.isNullOrBlank() &&
                    hasExpectedPartyLink(facts, "CUSTOMER")
                "SETTLEMENT" -> facts.direction == "IN" && facts.partyType == "CUSTOMER" &&
                    !facts.partyRef.isNullOrBlank() && facts.sourceRef == facts.partyRef
                else -> false
            }
            "ACCOUNTANT" -> when (facts.source) {
                "SALE" -> facts.direction == "IN" && !facts.sourceRef.isNullOrBlank() &&
                    hasExpectedPartyLink(facts, "CUSTOMER")
                "PURCHASE" -> facts.direction == "OUT" && !facts.sourceRef.isNullOrBlank() &&
                    hasExpectedPartyLink(facts, "SUPPLIER")
                "EXPENSE" -> facts.direction == "OUT" && !facts.sourceRef.isNullOrBlank()
                "SETTLEMENT" -> facts.partyType in setOf("CUSTOMER", "SUPPLIER") &&
                    facts.sourceRef == facts.partyRef && !facts.partyRef.isNullOrBlank() &&
                    facts.direction == if (facts.partyType == "CUSTOMER") "IN" else "OUT"
                "MANUAL" -> facts.partyType == null && !facts.partyLinked &&
                    facts.sourceRef == null && facts.direction in setOf("IN", "OUT")
                else -> false
            }
            else -> false
        }
        if (normalizedRole != "CASHIER") return true

        return when (entity) {
            "parties" -> facts.type == "CUSTOMER"
            "invoices" -> facts.type == "SALE" &&
                (!facts.partyLinked || !facts.partyRef.isNullOrBlank())
            "invoice_items" -> !facts.invoiceRef.isNullOrBlank()
            "stock_movements" -> facts.source == "SALE" && !facts.sourceRef.isNullOrBlank()
            "party_balances" -> !facts.partyRef.isNullOrBlank()
            else -> false
        }
    }

    private fun hasExpectedPartyLink(facts: SyncEventFacts, expectedType: String): Boolean =
        if (facts.partyLinked) {
            facts.partyType == expectedType && !facts.partyRef.isNullOrBlank()
        } else {
            facts.partyType == null && facts.partyRef == null
        }
}

data class SyncEventFacts(
    val type: String? = null,
    val source: String? = null,
    val direction: String? = null,
    val partyType: String? = null,
    val partyLinked: Boolean = false,
    val partyRef: String? = null,
    val invoiceRef: String? = null,
    val sourceRef: String? = null,
    val currencyCode: String? = null,
    val amount: Double? = null,
    val exchangeRate: Double? = null
)
