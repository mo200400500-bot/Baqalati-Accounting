package com.baqalati.accounting

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(
    db: BaqalatiDatabase,
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val settings = remember { context.getSharedPreferences("baqalati_settings", android.content.Context.MODE_PRIVATE) }
    var autoBackup by remember { mutableStateOf(settings.getBoolean("automatic_backup_enabled", false)) }
    var backupTime by remember { mutableStateOf(settings.getString("automatic_backup_time", "02:00") ?: "02:00") }
    var backupFolder by remember { mutableStateOf(settings.getString("automatic_backup_tree_uri", null).orEmpty()) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }.onSuccess {
                backupFolder = uri.toString()
                settings.edit().putString("automatic_backup_tree_uri", backupFolder).apply()
                error = ""
            }.onFailure {
                error = "تعذر حفظ إذن الوصول إلى المجلد المختار: ${it.message ?: "تحقق من صلاحيات مزود الملفات"}"
            }
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) runCatching {
            BackupRestore.export(context, db, uri)
        }.onSuccess {
            error = ""
            onSaved("تم إنشاء النسخة الاحتياطية بنجاح")
        }.onFailure {
            error = it.message ?: "تعذر إنشاء النسخة الاحتياطية"
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> restoreUri = uri }

    LaunchedEffect(autoBackup, backupTime) {
        if (autoBackup && backupTime.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))) {
            AutomaticBackupWorker.scheduleNext(context, backupTime)
        }
    }

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("يحتوي الملف على قاعدة البيانات وجميع الحركات والأرصدة والإعدادات وشعار المحل. الاستعادة تستبدل بيانات التطبيق الحالية بالكامل بمحتويات النسخة.")
        Button(
            onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                backupLauncher.launch("Baqalati-Backup-$stamp.zip")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("إنشاء نسخة احتياطية") }
        Button(
            onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("استعادة نسخة احتياطية") }
        HorizontalDivider()
        Text("النسخ الاحتياطي التلقائي اليومي", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("تفعيل النسخ اليومي")
            Switch(checked = autoBackup, onCheckedChange = { enabled ->
                autoBackup = enabled
                settings.edit().putBoolean("automatic_backup_enabled", enabled).apply()
                if (enabled) AutomaticBackupWorker.scheduleNext(context, backupTime) else AutomaticBackupWorker.cancel(context)
            })
        }
        OutlinedTextField(value = backupTime, onValueChange = { value ->
            if (value.length <= 5 && value.matches(Regex("[0-9:]*"))) backupTime = value
        }, label = { Text("وقت النسخ اليومي (HH:mm)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedButton(onClick = {
            if (backupTime.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))) {
                settings.edit().putString("automatic_backup_time", backupTime).apply()
                if (autoBackup) AutomaticBackupWorker.scheduleNext(context, backupTime)
                error = ""
            } else error = "أدخل الوقت بصيغة 24 ساعة مثل 02:30"
        }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وقت النسخ") }
        OutlinedButton(onClick = { folderLauncher.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text("اختيار مجلد خارجي أو Google Drive") }
        Text(if (backupFolder.isBlank()) "لم يتم اختيار مجلد خارجي؛ سيُحفظ النسخ تلقائياً داخل مساحة التطبيق." else "تم اختيار وجهة خارجية/سحابية للنسخ التلقائي.", style = MaterialTheme.typography.bodySmall)
        Text("النسخ المحلي اليومي محفوظ داخل مساحة التطبيق الخاصة. اختيار مجلد من مزود الملفات يسمح باستخدام ذاكرة خارجية أو Google Drive إذا كان ظاهراً ضمن مزودي الملفات على الهاتف.", style = MaterialTheme.typography.bodySmall)
        Text("تنبيه: الاستعادة تستبدل بيانات التطبيق الحالية بالبيانات الموجودة في النسخة المختارة.", color = MaterialTheme.colorScheme.error)
    }

    if (error.isNotBlank()) AlertDialog(
        onDismissRequest = { error = "" },
        title = { Text("تنبيه") }, text = { Text(error) },
        confirmButton = { TextButton(onClick = { error = "" }) { Text("حسناً") } }
    )

    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("تأكيد الاستعادة") },
            text = { Text("سيتم استبدال قاعدة البيانات والإعدادات الحالية. تأكد من وجود نسخة حديثة قبل المتابعة.") },
            confirmButton = {
                TextButton(onClick = {
                    val uri = restoreUri
                    restoreUri = null
                    if (uri != null) runCatching {
                        BackupRestore.restore(context, db, uri)
                    }.onSuccess {
                        error = ""
                        onSaved("تمت استعادة النسخة الاحتياطية")
                    }.onFailure {
                        error = it.message ?: "تعذرت الاستعادة"
                    }
                }) { Text("استعادة") }
            },
            dismissButton = {
                TextButton(onClick = { restoreUri = null }) { Text("إلغاء") }
            }
        )
    }
}


@Composable
fun AnnualClosingScreen(db: BaqalatiDatabase, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("baqalati_settings", android.content.Context.MODE_PRIVATE) }
    val month = prefs.getInt("fiscal_start_month", 1).coerceIn(1, 12)
    val day = prefs.getInt("fiscal_start_day", 1).coerceIn(1, 28)
    val period = remember {
        val currentStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.MONTH, month - 1); set(java.util.Calendar.DAY_OF_MONTH, day)
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            if (after(java.util.Calendar.getInstance())) add(java.util.Calendar.YEAR, -1)
        }
        val previousStart = (currentStart.clone() as java.util.Calendar).apply { add(java.util.Calendar.YEAR, -1) }
        val previousEnd = (currentStart.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
        previousStart to previousEnd
    }
    val start = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(period.first.time)
    val end = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(period.second.time)
    val year = period.first.get(java.util.Calendar.YEAR)
    val closingSummary = remember(start, end) { db.report(start, end) }
    val closingBalances = remember(end) { db.annualBalancePreview(end) }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val existing = db.annualClosings()
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الإقفال السنوي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("سيحفظ النظام ملخص السنة وأرصدة افتتاحية مرجعية للسنة التالية بحسب الحركات حتى نهاية الفترة. تبقى الفواتير والحركات الأصلية محفوظة؛ لا تُصفّر الأرصدة ولا تُرحّل كقيود إضافية لأن دفتر النظام تراكمي.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("السنة المالية: $year", fontWeight = FontWeight.Bold)
                Text("من $start إلى $end")
                Text("المبيعات: ${"%.2f".format(Locale.US, closingSummary.sales)}")
                Text("المشتريات: ${"%.2f".format(Locale.US, closingSummary.purchases)}")
                Text("صافي الربح التشغيلي: ${"%.2f".format(Locale.US, closingSummary.netProfit)}")
                Text("الأرصدة حتى نهاية الفترة — الصندوق: ${"%.2f".format(Locale.US, closingBalances["cash"] ?: 0.0)} | المخزون: ${"%.2f".format(Locale.US, closingBalances["stock"] ?: 0.0)}")
                Text("ذمم العملاء: ${"%.2f".format(Locale.US, closingBalances["customerDebt"] ?: 0.0)} | ذمم الموردين: ${"%.2f".format(Locale.US, closingBalances["supplierDebt"] ?: 0.0)}")
                Text("عدد السنوات المقفلة سابقاً: ${existing.size}")
                Text("الأرصدة الافتتاحية المرجعية للسنة ${year + 1}: ${db.annualOpeningBalances(year + 1).size} حساباً/بنداً")
            }
        }
        Button(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("مراجعة ثم تنفيذ الإقفال") }
        if (existing.isNotEmpty()) {
            Text("سجل الإقفالات السابقة", fontWeight = FontWeight.Bold)
            existing.forEach { row -> Text("السنة ${row["year"]}: ${row["from"]} — ${row["to"]} | صافي الربح: ${row["profit"]}") }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("تأكيد الإقفال السنوي") },
        text = { Text("سيتم حفظ ملخص السنة المالية $year للفترة $start إلى $end، وإنشاء سجل أرصدة افتتاحية مرجعية للسنة ${year + 1} حسب العملات والحسابات والمخزون. لن تُحذف أو تُصفّر الحركات، ولن تُضاف قيود افتتاحية مكررة إلى الدفتر التراكمي. هل تريد المتابعة؟") },
        confirmButton = { TextButton(onClick = {
            confirm = false
            runCatching { db.closeFiscalYear(year, start, end) }
                .onSuccess { error = ""; onSaved("تم حفظ إقفال السنة $year") }
                .onFailure { error = it.message ?: "تعذر تنفيذ الإقفال" }
        }) { Text("تأكيد الإقفال") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } }
    )
    if (error.isNotBlank()) AlertDialog(
        onDismissRequest = { error = "" }, title = { Text("تعذر الإقفال") },
        text = { Text(error) }, confirmButton = { TextButton(onClick = { error = "" }) { Text("حسناً") } }
    )
}

@Composable
fun ReportsScreen(db: BaqalatiDatabase, revision: Int) {
    val context = LocalContext.current
    val reportPrefs = remember { context.getSharedPreferences("baqalati_settings", android.content.Context.MODE_PRIVATE) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val fiscalStart = remember {
        val month = reportPrefs.getInt("fiscal_start_month", 1).coerceIn(1, 12)
        val day = reportPrefs.getInt("fiscal_start_day", 1).coerceIn(1, 28)
        val todayCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val cal = (todayCal.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.MONTH, month - 1)
            set(java.util.Calendar.DAY_OF_MONTH, day)
            if (after(todayCal)) add(java.util.Calendar.YEAR, -1)
        }
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    var fromDate by remember { mutableStateOf(fiscalStart) }
    var toDate by remember { mutableStateOf(today) }
    var reportSection by remember { mutableStateOf("SUMMARY") } // SUMMARY, SALES, PURCHASES, STATEMENT, EXPENSES, CASH
    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var partySearch by remember { mutableStateOf("") }
    var expenseFilter by remember { mutableStateOf("") }
    var invoiceSearch by remember { mutableStateOf("") }

    val report = remember(revision, fromDate, toDate) { db.report(fromDate, toDate) }
    val allInvoices = remember(revision) { db.invoices(allRecords = true) }
    val filteredInvoices = allInvoices.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate) &&
        (invoiceSearch.isBlank() || it.number.contains(invoiceSearch.trim(), true) || it.party.contains(invoiceSearch.trim(), true) || it.product.contains(invoiceSearch.trim(), true))
    }
    val salesInvoices = filteredInvoices.filter { it.type == "SALE" }
    val purchaseInvoices = filteredInvoices.filter { it.type == "PURCHASE" }

    val cashEntries = remember(revision) { db.cashEntries(allRecords = true) }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate)
    }
    val expensesList = remember(revision) { db.expenses(allRecords = true) }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate) &&
        (expenseFilter.isBlank() ||
            it.category.contains(expenseFilter.trim(), ignoreCase = true) ||
            it.title.contains(expenseFilter.trim(), ignoreCase = true) ||
            it.partyName.contains(expenseFilter.trim(), ignoreCase = true))
    }

    val customers = remember(revision) { db.parties("CUSTOMER") }
    val suppliers = remember(revision) { db.parties("SUPPLIER") }
    val allParties = customers + suppliers
    val chosenParty = allParties.firstOrNull { it.id == selectedPartyId }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("التقارير التفصيلية والمالية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { reportSection = "SUMMARY" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "SUMMARY") "✓ ملخص" else "ملخص")
            }
            Button(onClick = { reportSection = "SALES" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "SALES") "✓ المبيعات" else "المبيعات")
            }
            Button(onClick = { reportSection = "PURCHASES" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "PURCHASES") "✓ المشتريات" else "المشتريات")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { reportSection = "STATEMENT" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "STATEMENT") "✓ كشف حساب" else "كشف حساب")
            }
            Button(onClick = { reportSection = "EXPENSES" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "EXPENSES") "✓ المصروفات" else "المصروفات")
            }
            Button(onClick = { reportSection = "CASH" }, modifier = Modifier.weight(1f)) {
                Text(if (reportSection == "CASH") "✓ الصندوق" else "الصندوق")
            }
        }

        OutlinedTextField(
            value = fromDate, onValueChange = { fromDate = it },
            label = { Text("من تاريخ YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = toDate, onValueChange = { toDate = it },
            label = { Text("إلى تاريخ YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        if (fromDate.isNotBlank() || toDate.isNotBlank()) {
            OutlinedButton(onClick = { fromDate = ""; toDate = "" }, modifier = Modifier.fillMaxWidth()) {
                Text("مسح فلتر التاريخ")
            }
        }
        if (reportSection == "SALES" || reportSection == "PURCHASES") {
            OutlinedTextField(
                value = invoiceSearch,
                onValueChange = { invoiceSearch = it },
                label = { Text("بحث برقم الفاتورة أو اسم الطرف أو الصنف") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        when (reportSection) {
            "SALES" -> {
                Text("تقرير فواتير المبيعات (${salesInvoices.size} فاتورة)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportMetric("إجمالي المبيعات المكافئ بالريال اليمني", salesInvoices.sumOf { it.total * it.exchangeRate })
                        ReportMetric("المدفوع نقداً المكافئ بالريال اليمني", salesInvoices.sumOf { it.paid * it.exchangeRate })
                        ReportMetric("المتبقي على العملاء المكافئ بالريال اليمني", salesInvoices.sumOf { (it.total - it.paid).coerceAtLeast(0.0) * it.exchangeRate }, true)
                    }
                }
                if (salesInvoices.isEmpty()) Text("لا توجد فواتير مبيعات في الفترة المحددة")
                salesInvoices.forEach { invoice ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("فاتورة بيع ${invoice.number} — ${invoice.party.ifBlank { "عميل نقدي" }}", fontWeight = FontWeight.Bold)
                            Text("الأصناف: ${invoice.product}")
                            Text("الإجمالي ${reportMoney(invoice.total)} ${invoice.currencyCode} | المدفوع ${reportMoney(invoice.paid)} | المتبقي ${reportMoney(invoice.total - invoice.paid)}")
                            Text("التاريخ: ${invoice.date}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            "PURCHASES" -> {
                Text("تقرير فواتير المشتريات (${purchaseInvoices.size} فاتورة)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportMetric("إجمالي المشتريات المكافئ بالريال اليمني", purchaseInvoices.sumOf { it.total * it.exchangeRate })
                        ReportMetric("المدفوع للموردين المكافئ بالريال اليمني", purchaseInvoices.sumOf { it.paid * it.exchangeRate })
                        ReportMetric("المتبقي للموردين المكافئ بالريال اليمني", purchaseInvoices.sumOf { (it.total - it.paid).coerceAtLeast(0.0) * it.exchangeRate }, true)
                    }
                }
                if (purchaseInvoices.isEmpty()) Text("لا توجد فواتير مشتريات في الفترة المحددة")
                purchaseInvoices.forEach { invoice ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("فاتورة شراء ${invoice.number} — ${invoice.party.ifBlank { "مورد نقدي" }}", fontWeight = FontWeight.Bold)
                            Text("الأصناف: ${invoice.product}")
                            Text("الإجمالي ${reportMoney(invoice.total)} ${invoice.currencyCode} | المدفوع ${reportMoney(invoice.paid)} | المتبقي ${reportMoney(invoice.total - invoice.paid)}")
                            Text("التاريخ: ${invoice.date}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            "STATEMENT" -> {
                Text("تقرير كشف حساب تفصيلي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = partySearch,
                    onValueChange = { partySearch = it },
                    label = { Text("ابحث باسم العميل أو المورد") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                val filteredParties = if (partySearch.isBlank()) allParties else allParties.filter {
                    it.name.contains(partySearch.trim(), ignoreCase = true) ||
                    it.phone.contains(partySearch.trim(), ignoreCase = true)
                }
                filteredParties.forEach { party ->
                    val roleLabel = if (customers.any { it.id == party.id }) "عميل" else "مورد"
                    TextButton(onClick = { selectedPartyId = party.id }) {
                        Text(
                            (if (chosenParty?.id == party.id) "✓ " else "") +
                            "[$roleLabel] ${party.name} — الرصيد: ${reportMoney(party.balance)}"
                        )
                    }
                }

                if (chosenParty == null) {
                    if (allParties.isEmpty()) {
                        Text("لا يوجد عملاء أو موردون مسجلون لعرض كشف الحساب.")
                    } else {
                        Text("اختر عميلاً أو مورداً من القائمة أعلاه لعرض كشف حسابه.")
                    }
                } else {
                    val stmtAll = remember(revision, chosenParty.id) { db.partyStatement(chosenParty.id) }
                    val prevBal = stmtAll.filter { fromDate.isNotBlank() && it.date.take(10) < fromDate }
                        .sumOf { it.increase - it.decrease }
                    val stmtRows = stmtAll.filter {
                        val d = it.date.take(10)
                        (fromDate.isBlank() || d >= fromDate) && (toDate.isBlank() || d <= toDate)
                    }
                    var running = prevBal

                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("كشف حساب: ${chosenParty.name}", fontWeight = FontWeight.Bold)
                            ReportMetric("الرصيد السابق", prevBal)
                            ReportMetric("إجمالي الحركات المدينة (+)", stmtRows.sumOf { it.increase })
                            ReportMetric("إجمالي السداد / الدائن (-)", stmtRows.sumOf { it.decrease })
                            ReportMetric("الرصيد الختامي", prevBal + stmtRows.sumOf { it.increase - it.decrease }, true)
                        }
                    }

                    if (stmtRows.isEmpty()) Text("لا توجد حركات لهذا الحساب في الفترة المحددة")
                    stmtRows.forEach { row ->
                        running += row.increase - row.decrease
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(row.description, fontWeight = FontWeight.Bold)
                                Text("التاريخ: ${row.date} | الرصيد بعد الحركة: ${reportMoney(running)}")
                            }
                        }
                    }
                }
            }

            "EXPENSES" -> {
                Text("تقرير مصروفات النشاط التجاري (${expensesList.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = expenseFilter,
                    onValueChange = { expenseFilter = it },
                    label = { Text("تصفية بالتصنيف أو البيان أو الجهة") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportMetric("إجمالي المصروفات المكافئ بالريال اليمني", expensesList.sumOf { it.amount * it.exchangeRate }, true)
                        ReportMetric("المدفوعة من الصندوق المكافئة بالريال اليمني", expensesList.filter { it.fromCash }.sumOf { it.amount * it.exchangeRate })
                    }
                }
                if (expensesList.isEmpty()) Text("لا توجد مصروفات مسجلة في الفترة المحددة")
                expensesList.forEach { exp ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${exp.title} [${exp.category}] — ${reportMoney(exp.amount)} ${exp.currencyCode}", fontWeight = FontWeight.Bold)
                            if (exp.partyName.isNotBlank()) Text("الجهة المستفيدة: ${exp.partyName}")
                            Text("${if (exp.fromCash) "مدفوع من الصندوق" else "مستحق / غير نقدي"} | ${exp.date}", style = MaterialTheme.typography.bodySmall)
                            if (exp.note.isNotBlank()) Text("ملاحظة: ${exp.note}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            "CASH" -> {
                Text("تقرير حركة الصندوق (${cashEntries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportMetric("إجمالي المقبوضات المكافئ بالريال اليمني", cashEntries.filter { it.type == "IN" }.sumOf { it.amount * it.exchangeRate })
                        ReportMetric("إجمالي المدفوعات المكافئ بالريال اليمني", cashEntries.filter { it.type == "OUT" }.sumOf { it.amount * it.exchangeRate })
                        ReportMetric("رصيد الصندوق المكافئ بالريال اليمني", report.cashBalance, true)
                    }
                }
                if (cashEntries.isEmpty()) Text("لا توجد حركات نقدية في الفترة")
                cashEntries.forEach { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${if (entry.type == "IN") "سند قبض" else "سند صرف"}: ${reportMoney(entry.amount)} ${entry.currencyCode}", fontWeight = FontWeight.Bold)
                            if (entry.partyName.isNotBlank()) Text("الطرف المرتبط: ${entry.partyName}")
                            Text(entry.note)
                            Text(entry.date, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            else -> {
                Text("ملخص الفترة", fontWeight = FontWeight.Bold)
                ReportMetric("إجمالي المبيعات المكافئ بالريال اليمني", report.sales)
                ReportMetric("إجمالي المشتريات المكافئ بالريال اليمني", report.purchases)
                ReportMetric("تكلفة البضاعة المباعة", report.costOfSales)
                ReportMetric("مصروفات النشاط التجاري", report.expenses)
                ReportMetric("الإيرادات الأخرى", report.otherIncome)
                ReportMetric("صافي الربح التشغيلي التقديري", report.netProfit, true)
                Spacer(Modifier.height(5.dp))
                Text("الأرصدة الحالية", fontWeight = FontWeight.Bold)
                ReportMetric("رصيد الصندوق الحالي", report.cashBalance)
                ReportMetric("قيمة المخزون بالتكلفة", report.stockValue)
                ReportMetric("ديون العملاء", report.customerDebt)
                ReportMetric("مستحقات الموردين", report.supplierDebt)
                Spacer(Modifier.height(5.dp))
                Text("أرصدة العملاء", fontWeight = FontWeight.Bold)
                customers.forEach { party -> Text("${party.name}: ${reportMoney(party.balance)}") }
                Text("أرصدة الموردين", fontWeight = FontWeight.Bold)
                suppliers.forEach { party -> Text("${party.name}: ${reportMoney(party.balance)}") }
            }
        }
    }
}

@Composable
private fun ReportMetric(label: String, value: Double, emphasize: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal)
        Text(reportMoney(value), fontWeight = FontWeight.Bold, color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

private fun reportMoney(value: Double): String = String.format(Locale.US, "%,.2f", value)

@Composable
fun CurrencySettingsScreen(
    db: BaqalatiDatabase,
    refreshKey: Int,
    onChanged: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val currencies = remember(refreshKey) { db.currencies(includeInactive = true) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("إدارة العملات وأسعار الصرف", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("أضف عملات منشأتك وحدّث سعر تحويلها إلى الريال اليمني. تبقى الحركات القديمة محفوظة بعملتها وسعرها وقت التسجيل.")

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("إضافة عملة جديدة", fontWeight = FontWeight.Bold)
                OutlinedTextField(code, { code = it.uppercase(Locale.US).filter { ch -> ch.isLetterOrDigit() }.take(8) }, label = { Text("رمز العملة (مثال: EUR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, label = { Text("اسم العملة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rate, { rate = it }, label = { Text("قيمة وحدة العملة بالريال اليمني") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    runCatching { db.addCurrency(code, name, rate.toDouble()) }
                        .onSuccess {
                            code = ""; name = ""; rate = ""; error = ""
                            onChanged("تمت إضافة العملة وتفعيلها في العمليات المالية")
                        }
                        .onFailure { error = it.message ?: "تعذر إضافة العملة" }
                }, modifier = Modifier.fillMaxWidth()) { Text("إضافة العملة") }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        }

        Text("العملات المسجلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        currencies.forEach { currency ->
            var rateText by remember(currency.code, currency.rateToYer) { mutableStateOf(currency.rateToYer.toString()) }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(currency.code, fontWeight = FontWeight.Bold)
                            Text(currency.name, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = currency.active,
                            onCheckedChange = { active ->
                                runCatching { db.setCurrencyActive(currency.code, active) }
                                    .onSuccess { onChanged(if (active) "تم تفعيل ${currency.code}" else "تم إيقاف ${currency.code} عن العمليات الجديدة") }
                                    .onFailure { error = it.message ?: "تعذر تغيير حالة العملة" }
                            }
                        )
                    }
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("سعر الصرف إلى YER") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        runCatching { db.updateCurrencyRate(currency.code, rateText.toDouble()) }
                            .onSuccess { onChanged("تم تحديث سعر صرف ${currency.code}") }
                            .onFailure { error = it.message ?: "تعذر تحديث سعر الصرف" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("حفظ سعر الصرف") }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    }
}
