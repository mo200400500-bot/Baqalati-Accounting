package com.baqalati.sync

/**
 * Client-side mirror of the server write boundary. Supabase remains authoritative.
 * Overrides are owner-managed per-entity INSERT/UPDATE switches; DELETE and cash_accounts
 * remain management-only regardless of an override.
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
            "parties", "invoices", "invoice_items", "stock_movements",
            "cash_entries", "party_balances"
        ),
        "INVENTORY" to setOf("products", "product_units", "stock_movements"),
        "VIEWER" to emptySet()
    )

    /** Compatibility query: a Boolean override can restrict, but cannot expand, a role ceiling. */
    fun canWrite(role: String, entity: String, writeOverride: Boolean? = null): Boolean {
        val normalizedRole = role.trim().uppercase()
        val normalizedEntity = entity.trim().lowercase()
        if (normalizedEntity !in entities) return false
        if (normalizedRole == "OWNER") return true
        if (normalizedRole == "MANAGER") return writeOverride != false
        if (normalizedEntity !in roleWrites[normalizedRole].orEmpty()) return false
        return writeOverride != false
    }

    /** Operation-aware policy used by the sync worker; per-entity overrides may only restrict role ceilings. */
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
        if (normalizedRole == "OWNER") return true
        if (normalizedRole == "MANAGER") {
            return normalizedOperation == "DELETE" ||
                normalizedEntity == "cash_accounts" ||
                overrides[normalizedEntity] != false
        }
        if (normalizedRole !in roleWrites) return false
        if (normalizedOperation == "DELETE" || normalizedEntity == "cash_accounts") return false
        // The role ceiling is authoritative: an owner-managed permission toggle may
        // disable an allowed entity, but must never grant an entity outside the role.
        if (normalizedEntity !in roleWrites.getValue(normalizedRole)) return false
        return overrides[normalizedEntity] != false
    }

    /** Local navigation boundary. Server authorization remains authoritative. */
    fun canAccessScreen(
        role: String?,
        screen: String,
        overrides: Map<String, Boolean> = emptyMap()
    ): Boolean {
        val normalizedRole = role?.trim()?.uppercase().orEmpty()
        val normalizedScreen = screen.trim().lowercase()
        if (normalizedScreen == "cloud") {
            return normalizedRole in setOf("OWNER", "MANAGER", "ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")
        }
        if (normalizedRole in setOf("OWNER", "MANAGER")) return true

        val screenEntity = when (normalizedScreen) {
            "products" -> "products"
            "parties", "statement" -> "parties"
            "sale", "purchase" -> "invoices"
            "cash" -> "cash_entries"
            "expenses" -> "expenses"
            "annual" -> "annual_closings"
            else -> null
        }
        val roleScreens = when (normalizedRole) {
            "ACCOUNTANT" -> setOf("home", "parties", "statement", "sale", "purchase", "cash",
                "expenses", "ledger", "reports", "annual")
            "CASHIER" -> setOf("home", "parties", "statement", "sale", "cash")
            "INVENTORY" -> setOf("home", "products", "ledger")
            "VIEWER" -> setOf("home", "statement", "ledger", "reports")
            else -> emptySet()
        }
        if (normalizedScreen !in roleScreens) return false
        // A read-only override currently hides the affected operational screen rather
        // than exposing write controls. This is deliberately fail-closed until each
        // screen supports a fully read-only presentation mode.
        return screenEntity == null || canWrite(normalizedRole, screenEntity, "INSERT", overrides)
    }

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

    fun hasValidCashEntryMoney(facts: SyncEventFacts): Boolean =
        facts.currencyCode?.isNotBlank() == true &&
            facts.amount?.let { it.isFinite() && it > 0.0 } == true &&
            facts.exchangeRate?.let { it.isFinite() && it > 0.0 } == true

    fun canWriteEvent(
        role: String?,
        entity: String,
        operation: String,
        facts: SyncEventFacts,
        overrides: Map<String, Boolean> = emptyMap()
    ): Boolean {
        val normalizedRole = role?.trim()?.uppercase().orEmpty()
        val normalizedEntity = entity.trim().lowercase()
        val normalizedOperation = operation.trim().uppercase()
        if (!canWrite(normalizedRole, normalizedEntity, normalizedOperation, overrides)) return false

        if (normalizedEntity == "cash_entries") {
            if (normalizedRole == "OWNER" || normalizedRole == "MANAGER") return true
            return when (normalizedRole) {
                "CASHIER" -> when (facts.source?.uppercase()) {
                    "SALE" -> facts.direction?.uppercase() == "IN" &&
                        !facts.sourceRef.isNullOrBlank() && hasExpectedPartyLink(facts, "CUSTOMER")
                    "SETTLEMENT" -> facts.direction?.uppercase() == "IN" &&
                        facts.partyType?.uppercase() == "CUSTOMER" &&
                        !facts.partyRef.isNullOrBlank() && facts.sourceRef == facts.partyRef
                    else -> false
                }
                "ACCOUNTANT" -> when (facts.source?.uppercase()) {
                    "SALE" -> facts.direction?.uppercase() == "IN" &&
                        !facts.sourceRef.isNullOrBlank() && hasExpectedPartyLink(facts, "CUSTOMER")
                    "PURCHASE" -> facts.direction?.uppercase() == "OUT" &&
                        !facts.sourceRef.isNullOrBlank() && hasExpectedPartyLink(facts, "SUPPLIER")
                    "EXPENSE" -> facts.direction?.uppercase() == "OUT" && !facts.sourceRef.isNullOrBlank()
                    "SETTLEMENT" -> facts.partyType?.uppercase() in setOf("CUSTOMER", "SUPPLIER") &&
                        facts.sourceRef == facts.partyRef && !facts.partyRef.isNullOrBlank() &&
                        facts.direction?.uppercase() == if (facts.partyType?.uppercase() == "CUSTOMER") "IN" else "OUT"
                    "MANUAL" -> facts.partyType == null && !facts.partyLinked &&
                        facts.sourceRef == null && facts.direction?.uppercase() in setOf("IN", "OUT")
                    else -> false
                }
                "OWNER", "MANAGER" -> true
                else -> false
            }
        }

        if (normalizedRole != "CASHIER") return true
        return when (normalizedEntity) {
            "parties" -> facts.type?.uppercase() == "CUSTOMER"
            "invoices" -> facts.type?.uppercase() == "SALE" &&
                (!facts.partyLinked || !facts.partyRef.isNullOrBlank())
            "invoice_items" -> !facts.invoiceRef.isNullOrBlank()
            "stock_movements" -> facts.source?.uppercase() == "SALE" && !facts.sourceRef.isNullOrBlank()
            "party_balances" -> !facts.partyRef.isNullOrBlank()
            else -> false
        }
    }

    private fun hasExpectedPartyLink(facts: SyncEventFacts, expectedType: String): Boolean =
        if (facts.partyLinked) {
            facts.partyType?.uppercase() == expectedType && !facts.partyRef.isNullOrBlank()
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
