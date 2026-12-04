package com.baqalati.accounting

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun PartyStatementScreen(
    db: BaqalatiDatabase,
    party: Party,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var fromDate by remember(party.id) { mutableStateOf("") }
    var toDate by remember(party.id) { mutableStateOf("") }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE) }
    val storeName = StoreBranding.getStoreName(prefs)
    val customBitmap = remember { StoreBranding.loadCustomLogoBitmap(context, prefs) }
    val showFallbackLogo = StoreBranding.useDefaultLogoFallback(prefs)

    val allEntries = remember(party.id) { db.partyStatement(party.id) }
    val previousBalance = allEntries
        .filter { fromDate.isNotBlank() && it.date.take(10) < fromDate }
        .sumOf { it.increase - it.decrease }

    val entries = allEntries.filter {
        val date = it.date.take(10)
        (fromDate.isBlank() || date >= fromDate) &&
        (toDate.isBlank() || date <= toDate)
    }

    val totalDebits = entries.sumOf { it.increase }
    val totalCredits = entries.sumOf { it.decrease }
    val closingBalance = previousBalance + totalDebits - totalCredits

    Column(
        modifier = modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("رجوع") }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (customBitmap != null) {
                Image(
                    bitmap = customBitmap.asImageBitmap(),
                    contentDescription = storeName,
                    modifier = Modifier.size(44.dp),
                    contentScale = ContentScale.Fit
                )
            } else if (showFallbackLogo) {
                Image(
                    painter = painterResource(id = R.drawable.ic_baqalati_logo),
                    contentDescription = storeName,
                    modifier = Modifier.size(44.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Column {
                Text(storeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("كشف حساب ${party.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = fromDate,
            onValueChange = { fromDate = it },
            label = { Text("من تاريخ (YYYY-MM-DD)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = toDate,
            onValueChange = { toDate = it },
            label = { Text("إلى تاريخ (YYYY-MM-DD)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(12.dp)) {
                SummaryLine("الرصيد السابق", previousBalance)
                SummaryLine("إجمالي عليكم (الفواتير)", totalDebits)
                SummaryLine("إجمالي لكم واصل (سندات القبض/الصرف)", totalCredits)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SummaryLine("الرصيد المتبقي الحالي", closingBalance, bold = true)
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                printPartyStatement(
                    context, party.name, fromDate, toDate,
                    previousBalance, entries
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("طباعة / حفظ PDF")
        }

        Spacer(Modifier.height(12.dp))
        Text("تفاصيل الحركات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        var runningBalance = previousBalance

        if (entries.isEmpty()) {
            Text("لا توجد حركات في الفترة المحددة")
        }

        entries.forEach { entry ->
            runningBalance += entry.increase - entry.decrease
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (entry.kind == "INVOICE")
                        MaterialTheme.colorScheme.surfaceContainerLow
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                )
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (entry.kind == "INVOICE") "تفاصيل الفاتورة" else "تفاصيل سند القبض / السداد",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "التاريخ: ${entry.date}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        entry.description,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "الرصيد بعد الحركة: ${statementMoney(runningBalance)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: Double, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(statementMoney(value), fontWeight = FontWeight.Bold)
    }
}

private fun statementMoney(value: Double): String =
    String.format(Locale.US, "%,.2f", value)

private fun printPartyStatement(
    context: Context,
    partyName: String,
    fromDate: String,
    toDate: String,
    openingBalance: Double,
    entries: List<PartyStatementEntry>
) {
    val rows = StringBuilder()
    var balance = openingBalance

    entries.forEach { entry ->
        balance += entry.increase - entry.decrease
        val debitText = if (entry.increase > 0) statementMoney(entry.increase) else "-"
        val creditText = if (entry.decrease > 0) statementMoney(entry.decrease) else "-"
        rows.append(
            "<tr><td>${entry.date.htmlEscape()}</td>" +
            "<td style='text-align:right'>${entry.description.htmlEscape()}</td>" +
            "<td>$debitText</td>" +
            "<td>$creditText</td>" +
            "<td>${statementMoney(balance)}</td></tr>"
        )
    }

    val totalDebits = entries.sumOf { it.increase }
    val totalCredits = entries.sumOf { it.decrease }
    val closingBalance = openingBalance + totalDebits - totalCredits
    val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
    val storeName = StoreBranding.getStoreName(prefs)
    val logoHeaderHtml = StoreBranding.buildHtmlLogoHeader(context, prefs)

    val html = """
        <html><head><meta charset="UTF-8">
        <style>
        @page{size:A4;margin:15mm}
        body{font-family:sans-serif;direction:rtl;padding:20px;color:#202938}
        h2{text-align:center;font-size:24px;margin-bottom:8px}
        .subtitle{text-align:center;color:#64748b;margin-bottom:24px}
        .summary{background:#f1f5f9;padding:12px;border-radius:8px;margin:16px 0}
        table{width:100%;border-collapse:collapse;margin-top:18px}
        th{background:#1e3a5f;color:white}
        th,td{border:1px solid #cbd5e1;padding:9px;text-align:center}
        tr:nth-child(even){background:#f8fafc}
        .footer{margin-top:30px;text-align:center;color:#64748b;font-size:12px}
        </style></head><body>
        $logoHeaderHtml
        <h2>${storeName.htmlEscape()}</h2><div class="subtitle">كشف حساب: ${partyName.htmlEscape()}</div>
        <p>الفترة: ${(fromDate.ifBlank { "البداية" }).htmlEscape()} إلى ${(toDate.ifBlank { "النهاية" }).htmlEscape()}</p>
        <div class="summary"><p>الرصيد السابق: ${statementMoney(openingBalance)}</p>
        <p>إجمالي عليكم: ${statementMoney(totalDebits)}</p>
        <p>إجمالي لكم واصل: ${statementMoney(totalCredits)}</p>
        <p><b>الرصيد المتبقي: ${statementMoney(closingBalance)}</b></p></div>
        <table><tr><th>التاريخ</th><th>البيان والتفاصيل</th>
        <th>عليكم</th><th>لكم واصل</th><th>الرصيد</th></tr>
        $rows
        </table><div class="footer">تم استخراج الكشف من ${storeName.htmlEscape()}</div>
        </body></html>
    """.trimIndent()

    val webView = WebView(context)
    webView.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
            val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(
                "كشف حساب $partyName",
                view.createPrintDocumentAdapter("كشف الحساب"),
                PrintAttributes.Builder().build()
            )
        }
    }
    webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
}

private fun String.htmlEscape(): String =
    replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")
        .replace("'", "&#39;")
