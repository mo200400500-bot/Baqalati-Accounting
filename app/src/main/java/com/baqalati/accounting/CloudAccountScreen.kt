package com.baqalati.accounting

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.baqalati.sync.EmployeeWritePolicy
import com.baqalati.sync.SyncEntityPolicy
import java.util.concurrent.Executors

@Composable
internal fun CloudAccountScreen(db: BaqalatiDatabase, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var organizationName by remember { mutableStateOf("") }
    var session by remember { mutableStateOf(BaqalatiCloud.session(context)) }
    var orgUuid by remember { mutableStateOf(db.organizationUuid()) }
    var cloudLinked by remember { mutableStateOf(db.isCloudLinked()) }
    var role by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var membershipLookupKey by remember { mutableStateOf("") }
    var employees by remember { mutableStateOf(emptyList<BaqalatiCloud.CloudEmployee>()) }
    var employeeUsername by remember { mutableStateOf("") }
    var employeeName by remember { mutableStateOf("") }
    var employeePassword by remember { mutableStateOf("") }
    var newEmployeeRole by remember { mutableStateOf("ACCOUNTANT") }
    var roleTarget by remember { mutableStateOf<BaqalatiCloud.CloudEmployee?>(null) }
    var permissionTarget by remember { mutableStateOf<BaqalatiCloud.CloudEmployee?>(null) }
    var permissionDraft by remember { mutableStateOf<Map<String, Boolean?>>(emptyMap()) }
    val permissionEntities = listOf(
        "products" to "المنتجات", "product_units" to "وحدات المنتجات", "parties" to "العملاء والموردون",
        "invoices" to "الفواتير", "invoice_items" to "تفاصيل الفواتير", "stock_movements" to "حركة المخزون",
        "cash_entries" to "الحركات النقدية", "journal_entries" to "القيود المحاسبية",
        "journal_vouchers" to "السندات اليدوية", "expenses" to "المصروفات", "currencies" to "العملات",
        "cash_accounts" to "أرصدة النقد", "party_balances" to "أرصدة الأطراف",
        "annual_closings" to "الإقفالات السنوية", "annual_opening_balances" to "الأرصدة الافتتاحية"
    )

    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    fun runCloud(block: () -> String) {
        if (busy) return
        busy = true
        message = "جارٍ الاتصال بالخادم..."
        executor.execute {
            val result = runCatching(block)
            val finalMessage = result.getOrElse { "تعذر إكمال العملية: ${it.message ?: "خطأ اتصال"}" }
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                busy = false
                message = finalMessage
                if (finalMessage.startsWith("تم ")) onMessage(finalMessage)
            }
        }
    }

    LaunchedEffect(session?.userId, orgUuid, cloudLinked, busy) {
        val current = session
        if (current == null) {
            role = ""
            employees = emptyList()
            membershipLookupKey = ""
            return@LaunchedEffect
        }
        val lookupKey = "${current.userId}|$orgUuid|$cloudLinked"
        if (busy || membershipLookupKey == lookupKey) return@LaunchedEffect
        role = ""
        employees = emptyList()
        membershipLookupKey = lookupKey
        runCloud {
            val active = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
            val membership = BaqalatiCloud.findMembership(active)
            if (membership != null) BaqalatiCloud.cacheMembership(context, active, membership)
            if (!cloudLinked) {
                // Older installations predate the explicit flag. Confirm linkage only
                // when the authenticated membership matches the exact stored org UUID.
                if (membership != null && db.confirmExistingCloudLink(membership.organizationId)) {
                    cloudLinked = true
                    role = membership.role
                    employees = if (role in setOf("OWNER", "MANAGER")) BaqalatiCloud.employees(active) else emptyList()
                    "تم التحقق من ارتباط هذه القاعدة بالمنشأة السحابية"
                } else {
                    "الحساب مسجل. أكمل ربط هذه القاعدة أو إنشاء منشأة جديدة."
                }
            } else {
                val activeMembership = membership ?: error("الحساب غير مرتبط بمنشأة نشطة")
                require(SyncEntityPolicy.isSameOrganization(orgUuid, activeMembership.organizationId)) {
                    "الحساب الحالي لا يطابق المنشأة المرتبطة بهذه القاعدة المحلية"
                }
                role = activeMembership.role
                employees = if (role in setOf("OWNER", "MANAGER")) BaqalatiCloud.employees(active) else emptyList()
                "تم تحديث بيانات المنشأة والموظفين"
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("الحساب السحابي والمنشأة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("تسجيل الدخول وربط هذا الهاتف بمنشأة واحدة. تبقى بيانات المحاسبة المحلية كما هي.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (session == null) {
                    OutlinedTextField(username, { username = it }, label = { Text("اسم المستخدم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (username.isBlank() || password.isBlank()) { message = "أدخل اسم المستخدم وكلمة المرور"; return@Button }
                            runCloud {
                                val signed = BaqalatiCloud.signIn(context, username, password)
                                session = signed
                                "تم تسجيل الدخول بنجاح. اربط المنشأة الآن."
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Icon(Icons.Default.Cloud, null); Spacer(Modifier.width(8.dp)); Text("تسجيل الدخول") }
                } else {
                    Text("الحساب: ${session!!.username}", fontWeight = FontWeight.SemiBold)
                    Text(if (!cloudLinked) "هذه القاعدة المحلية غير مرتبطة سحابياً بعد. المعرّف المحلي المؤقت لا يعني أنها مرتبطة بمنشأة." else "معرّف المنشأة: $orgUuid")
                    if (!cloudLinked) {
                        OutlinedTextField(organizationName, { organizationName = it }, label = { Text("اسم المنشأة (للمالك الجديد)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Button(onClick = {
                            runCloud {
                                val current = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
                                val membership = BaqalatiCloud.findMembership(current)
                                val alreadySameOrg = membership != null && SyncEntityPolicy.isSameOrganization(orgUuid, membership.organizationId)
                                val isNewOrganization = membership == null
                                val organization = if (!isNewOrganization) membership!!.organizationId else {
                                    require(organizationName.isNotBlank()) { "أدخل اسم المنشأة لإنشائها بحساب المالك" }
                                    BaqalatiCloud.createOrganization(current, organizationName)
                                }
                                // A different existing org may only be joined from a clean ledger.
                                // The exact same org is a legacy-link recovery, not a new join.
                                if (!isNewOrganization && !alreadySameOrg) {
                                    require(!db.hasLocalBusinessData()) {
                                        "هذه القاعدة تحتوي بيانات محاسبية محلية. لحماية الأرصدة ومنع دمج سجلات مكررة، اربط المنشأة من هاتف بقاعدة فارغة أو اطلب آلية ترحيل قبل المتابعة."
                                    }
                                }
                                BaqalatiCloud.registerDevice(current, db.deviceUuid(), "${Build.MANUFACTURER} ${Build.MODEL}")
                                if (alreadySameOrg) {
                                    require(db.confirmExistingCloudLink(organization)) { "تعذر تأكيد ارتباط المنشأة المحلية" }
                                } else {
                                    db.setOrganizationProfile(organization, organizationName)
                                }
                                // Only the device that creates the cloud organization seeds its local ledger.
                                // Existing members must pull the organization's data before creating local snapshots.
                                if (isNewOrganization) db.seedInitialSyncOutbox()
                                BaqalatiCloud.cacheMembership(
                                    context, current,
                                    BaqalatiCloud.Membership(
                                        organizationId = organization,
                                        role = membership?.role ?: "OWNER",
                                        permissions = membership?.permissions ?: org.json.JSONObject()
                                    )
                                )
                                BaqalatiSyncWorker.schedule(context)
                                BaqalatiSyncWorker.runNow(context)
                                orgUuid = organization
                                cloudLinked = true
                                role = membership?.role ?: "OWNER"
                                employees = if (role in setOf("OWNER", "MANAGER")) BaqalatiCloud.employees(current) else emptyList()
                                "تم ربط الهاتف بالمنشأة بنجاح. الدور: ${role.ifBlank { "عضو" }}"
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.CloudDone, null); Spacer(Modifier.width(8.dp)); Text("ربط / إنشاء المنشأة وتسجيل الجهاز")
                        }
                    } else {
                        Text("تعمل المزامنة تلقائياً عند توفر الإنترنت، وتبقى التغييرات محفوظة محلياً عند انقطاعه. تُحفظ الأحداث التي تتعارض مع تعديل محلي أو علاقة مفقودة للمراجعة دون استبدال بياناتك.")
                        Text(db.syncRuntimeSummary(), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            BaqalatiSyncWorker.schedule(context)
                            BaqalatiSyncWorker.runNow(context)
                            message = "تم وضع المزامنة في قائمة التنفيذ؛ ستعمل عند توفر الإنترنت."
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.CloudDone, null); Spacer(Modifier.width(8.dp)); Text("مزامنة الآن")
                        }
                    }
                    if (cloudLinked && role in setOf("OWNER", "MANAGER")) {
                        HorizontalDivider()
                        Text("الموظفون والصلاحيات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("تُطبّق الأدوار على الخادم؛ المدير لا يستطيع إدارة مالك المنشأة أو مدير آخر.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(employeeUsername, { employeeUsername = it }, label = { Text("اسم المستخدم الجديد") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(employeeName, { employeeName = it }, label = { Text("اسم الموظف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(employeePassword, { employeePassword = it }, label = { Text("كلمة مرور مؤقتة (10 أحرف على الأقل)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("الدور: $newEmployeeRole")
                            TextButton(onClick = {
                                val roles = listOf("ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")
                                newEmployeeRole = roles[(roles.indexOf(newEmployeeRole) + 1).mod(roles.size)]
                            }) { Text("تغيير الدور") }
                        }
                        Button(onClick = {
                            if (employeeUsername.isBlank() || employeePassword.length < 10) {
                                message = "أدخل اسم مستخدم وكلمة مرور من 10 أحرف على الأقل"
                                return@Button
                            }
                            runCloud {
                                val active = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
                                BaqalatiCloud.createEmployee(active, employeeUsername, employeeName, employeePassword, newEmployeeRole)
                                employees = BaqalatiCloud.employees(active)
                                employeeUsername = ""
                                employeeName = ""
                                employeePassword = ""
                                "تم إنشاء حساب الموظف بالدور $newEmployeeRole"
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("إنشاء حساب الموظف") }

                        employees.forEach { employee ->
                            val canManageEmployee = employee.userId != session?.userId &&
                                employee.role != "OWNER" &&
                                (role == "OWNER" || employee.role != "MANAGER")
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(employee.displayName.ifBlank { employee.username }, fontWeight = FontWeight.SemiBold)
                                    Text("@${employee.username} • ${employee.role} • ${if (employee.active) "نشط" else "موقوف"}", style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { roleTarget = employee }, enabled = !busy && canManageEmployee) { Text("تغيير الدور") }
                                        if (role == "OWNER" && canManageEmployee) {
                                            TextButton(onClick = {
                                                permissionTarget = employee
                                                permissionDraft = permissionEntities.associate { (table, _) ->
                                                    val configured = employee.permissions.optJSONObject(table)?.let { it.optBoolean("write") }
                                                    table to if (configured == true && !EmployeeWritePolicy.canWrite(employee.role, table)) null else configured
                                                }
                                            }, enabled = !busy) { Text("الصلاحيات") }
                                        }
                                        TextButton(onClick = {
                                            runCloud {
                                                val active = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
                                                BaqalatiCloud.manageEmployee(active, employee.userId, if (employee.active) "SUSPEND" else "REACTIVATE")
                                                employees = BaqalatiCloud.employees(active)
                                                if (employee.active) "تم إيقاف حساب ${employee.username}" else "تمت إعادة تفعيل حساب ${employee.username}"
                                            }
                                        }, enabled = !busy && canManageEmployee) { Text(if (employee.active) "إيقاف" else "إعادة تفعيل") }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(onClick = {
                        BaqalatiCloud.clearSession(context)
                        session = null
                        role = ""
                        employees = emptyList()
                        message = "تم تسجيل الخروج من الحساب السحابي"
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text("تسجيل الخروج")
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
        Text("مهم: لا تنشئ منشأة ثانية إذا كان الحساب عضواً في منشأة موجودة. يجب استخدام حساب المالك لإنشاء المنشأة لأول مرة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    roleTarget?.let { employee ->
        val canAssignManager = role == "OWNER"
        val availableRoles = if (role == "OWNER") listOf("MANAGER", "ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER") else listOf("ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")
        AlertDialog(
            onDismissRequest = { roleTarget = null },
            title = { Text("تغيير دور ${employee.username}") },
            text = {
                Column {
                    availableRoles.forEach { newRole ->
                        TextButton(onClick = {
                            roleTarget = null
                            runCloud {
                                val active = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
                                BaqalatiCloud.manageEmployee(active, employee.userId, "CHANGE_ROLE", newRole)
                                employees = BaqalatiCloud.employees(active)
                                "تم تغيير دور ${employee.username} إلى $newRole"
                            }
                        }, enabled = !busy && (canAssignManager || newRole != "MANAGER")) { Text(newRole) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { roleTarget = null }) { Text("إغلاق") } }
        )
    }

    permissionTarget?.let { employee ->
        AlertDialog(
            onDismissRequest = { permissionTarget = null },
            title = { Text("صلاحيات ${employee.username}") },
            text = {
                Column(
                    Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                        Text("يمكن تخصيص صلاحيات الدور المسموح بها فقط؛ لا تستطيع الإعدادات منح صلاحيات خارج حدود الدور.", style = MaterialTheme.typography.bodySmall)
                        permissionEntities.forEach { (table, label) ->
                            val roleAllowsWrite = EmployeeWritePolicy.canWrite(employee.role, table)
                            Text(label, fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                listOf("حسب الدور" to null, "قراءة فقط" to false, "كتابة" to true).forEach { (choice, allowed) ->
                                    Row(
                                        Modifier.weight(1f),
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = permissionDraft[table] == allowed,
                                            onClick = { permissionDraft = permissionDraft.toMutableMap().apply { put(table, allowed) } },
                                            enabled = !busy && (allowed != true || roleAllowsWrite)
                                        )
                                        Text(choice, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                }
            },
confirmButton = {
                TextButton(onClick = {
                    val updated = org.json.JSONObject().apply {
                        permissionDraft.forEach { (table, canWrite) ->
                            if (canWrite != null) put(table, org.json.JSONObject().put("write", canWrite))
                        }
                    }
                    runCloud {
                        val active = BaqalatiCloud.activeSession(context) ?: error("سجّل الدخول مجدداً")
                        BaqalatiCloud.updateEmployeePermissions(active, employee.userId, updated)
                        employees = BaqalatiCloud.employees(active)
                        permissionTarget = null
                        "تم تحديث صلاحيات ${employee.username}"
                    }
                }, enabled = !busy) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { permissionTarget = null }, enabled = !busy) { Text("إلغاء") } }
        )
    }
}
