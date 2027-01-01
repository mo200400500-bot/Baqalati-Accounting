package com.baqalati.accounting

import com.baqalati.sync.EmployeeWritePolicy

/** Local write boundary for cloud-linked installs; the server remains authoritative. */
internal object EmployeeLocalWriteGate {
    @Volatile private var cloudLinked = false
    @Volatile private var role: String? = null
    @Volatile private var overrides: Map<String, Boolean> = emptyMap()
    @Volatile private var verified = false

    fun configure(
        linked: Boolean,
        activeRole: String?,
        entityOverrides: Map<String, Boolean>,
        membershipVerified: Boolean
    ) {
        cloudLinked = linked
        role = activeRole?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        overrides = entityOverrides.toMap()
        verified = !linked || membershipVerified
    }

    fun requireWrite(entity: String, operation: String = "INSERT") {
        if (!cloudLinked) return
        val activeRole = role
        check(verified && activeRole != null) {
            "تعذر التحقق من صلاحيات الموظف؛ أعد الاتصال بالحساب السحابي قبل إجراء التغييرات"
        }
        check(EmployeeWritePolicy.canWrite(activeRole, entity, operation, overrides)) {
            "ليس لديك صلاحية $operation على $entity"
        }
    }

    fun requirePartyWrite(type: String) {
        requireWrite("parties", "INSERT")
        if (cloudLinked && role == "CASHIER") {
            check(type == "CUSTOMER") { "الكاشير مخوّل بإضافة العملاء فقط" }
        }
    }

    fun requireInvoiceWrite(type: String, operation: String) {
        requireWrite("invoices", operation)
        if (cloudLinked && role == "CASHIER") {
            check(type == "SALE") { "الكاشير مخوّل بفواتير البيع فقط" }
        }
    }

    fun requireCashEntryWrite(source: String, direction: String, partyType: String?) {
        requireWrite("cash_entries", "INSERT")
        if (!cloudLinked) return
        check(EmployeeWritePolicy.isCashEntrySourceAllowed(role, source)) {
            "نوع السند غير مسموح لهذا الدور"
        }
        if (role == "CASHIER") {
            check(source == "SETTLEMENT" && direction == "IN" && partyType == "CUSTOMER") {
                "الكاشير مخوّل بقبض تسويات العملاء فقط"
            }
        }
    }
}
