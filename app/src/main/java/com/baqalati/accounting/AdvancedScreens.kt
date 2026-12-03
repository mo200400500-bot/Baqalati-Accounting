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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("يحتوي الملف على قاعدة بيانات البقالة وإعدادات الفواتير. احتفظ بنسخة خارج الهاتف، وأنشئ نسخة جديدة بانتظام.")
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
        Text("تنبيه: الاستعادة تستبدل بيانات التطبيق الحالية بالبيانات الموجودة في النسخة المختارة.", color = MaterialTheme.colorScheme.error)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    }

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
fun ReportsScreen(db: BaqalatiDatabase, revision: Int) {
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    val report = remember(revision, fromDate, toDate) { db.report(fromDate, toDate) }
    val invoices = remember(revision) { db.invoices() }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate)
    }
    val cashEntries = remember(revision) { db.cashEntries() }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate)
    }
    val journalEntries = remember(revision) { db.journalEntries() }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate)
    }
    val stockMovements = remember(revision) { db.stockMovements() }.filter {
        (fromDate.isBlank() || it.date.take(10) >= fromDate) &&
        (toDate.isBlank() || it.date.take(10) <= toDate)
    }
    val customers = remember(revision) { db.parties("CUSTOMER") }
    val suppliers = remember(revision) { db.parties("SUPPLIER") }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("التقارير المالية والحركة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = fromDate, onValueChange = { fromDate = it },
            label = { Text("من تاريخ YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = toDate, onValueChange = { toDate = it },
            label = { Text("إلى تاريخ YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Text("ملخص الفترة", fontWeight = FontWeight.Bold)
        ReportMetric("إجمالي المبيعات", report.sales)
        ReportMetric("إجمالي المشتريات", report.purchases)
        ReportMetric("تكلفة البضاعة المباعة", report.costOfSales)
        ReportMetric("المصروفات النقدية المسجلة", report.expenses)
        ReportMetric("الإيرادات الأخرى", report.otherIncome)
        ReportMetric("صافي الربح التشغيلي التقديري", report.netProfit, true)
        Spacer(Modifier.height(5.dp))
        Text("الأرصدة الحالية", fontWeight = FontWeight.Bold)
        ReportMetric("رصيد الصندوق الحالي", report.cashBalance)
        ReportMetric("قيمة المخزون بالتكلفة", report.stockValue)
        ReportMetric("ديون العملاء", report.customerDebt)
        ReportMetric("مستحقات الموردين", report.supplierDebt)
        Spacer(Modifier.height(5.dp))
        Text("حركة النقد والقيود خلال الفترة", fontWeight = FontWeight.Bold)
        ReportMetric("إجمالي المقبوضات", report.cashIn)
        ReportMetric("إجمالي المدفوعات", report.cashOut)
        ReportMetric("إجمالي مدين القيود", report.journalDebits)
        ReportMetric("إجمالي دائن القيود", report.journalCredits)
        Text("عدد الفواتير: ${report.invoiceCount} | عدد حركات الصندوق: ${report.cashCount}")
        Spacer(Modifier.height(5.dp))
        Text("الفواتير المسجلة في الفترة (آخر 100 فاتورة)", fontWeight = FontWeight.Bold)
        if (invoices.isEmpty()) Text("لا توجد فواتير في الفترة")
        invoices.forEach { invoice ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text("${invoice.number} — ${if (invoice.type == "SALE") "بيع" else "شراء"}", fontWeight = FontWeight.Bold)
                    Text("${invoice.product} × ${invoice.qty} | ${invoice.party.ifBlank { "نقدي" }}")
                    Text("الإجمالي ${reportMoney(invoice.total)} | المدفوع ${reportMoney(invoice.paid)} | المتبقي ${reportMoney(invoice.total - invoice.paid)}")
                    Text(invoice.date, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("حركات الصندوق (آخر 100 حركة)", fontWeight = FontWeight.Bold)
        if (cashEntries.isEmpty()) Text("لا توجد حركات نقدية في الفترة")
        cashEntries.forEach { entry ->
            Text("${if (entry.type == "IN") "قبض" else "صرف"} ${reportMoney(entry.amount)} — ${entry.note} (${entry.date})")
        }
        Text("القيود المحاسبية (آخر 150 قيداً)", fontWeight = FontWeight.Bold)
        if (journalEntries.isEmpty()) Text("لا توجد قيود في الفترة")
        journalEntries.forEach { entry ->
            Text("${entry.account}: مدين ${reportMoney(entry.debit)} / دائن ${reportMoney(entry.credit)} — ${entry.source} #${entry.sourceId} (${entry.date})")
        }
        Text("حركة المخزون (آخر 150 حركة)", fontWeight = FontWeight.Bold)
        if (stockMovements.isEmpty()) Text("لا توجد حركات مخزون في الفترة")
        stockMovements.forEach { movement ->
            Text("${movement.product}: ${movement.qtyChange} بسعر تكلفة ${reportMoney(movement.unitCost)} — ${movement.source} (${movement.date})")
        }
        Text("أرصدة العملاء", fontWeight = FontWeight.Bold)
        customers.forEach { party -> Text("${party.name}: ${reportMoney(party.balance)}") }
        Text("أرصدة الموردين", fontWeight = FontWeight.Bold)
        suppliers.forEach { party -> Text("${party.name}: ${reportMoney(party.balance)}") }
        Text(
            "ملاحظة محاسبية: صافي الربح تقديري من المبيعات وتكلفة البضاعة والمصروفات والإيرادات اليدوية المسجلة. لا يشمل مرتجعات أو ضرائب أو استحقاقات غير مسجلة.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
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
