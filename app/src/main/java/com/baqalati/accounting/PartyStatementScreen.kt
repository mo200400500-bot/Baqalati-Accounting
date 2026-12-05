package com.baqalati.accounting

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.text.SimpleDateFormat
import java.util.Date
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
    val currencyBalances = remember(party.id) { db.partyCurrencyBalances(party.id) }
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
        Text("تفاصيل الحركات معروضة بالمكافئ بالريال اليمني وفق سعر الصرف المسجل وقت الحركة.", style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("أرصدة الحساب حسب العملة", fontWeight = FontWeight.Bold)
                listOf("YER" to "ريال يمني", "SAR" to "ريال سعودي", "USD" to "دولار أمريكي").forEach { (code, label) ->
                    Text("$label: ${statementMoney(currencyBalances[code] ?: 0.0)}")
                }
                Text("الرصيد المكافئ بالريال اليمني: ${statementMoney(party.balance)}", fontWeight = FontWeight.Bold)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (customBitmap != null) {
                    Image(
                        bitmap = customBitmap.asImageBitmap(),
                        contentDescription = storeName,
                        modifier = Modifier.size(52.dp),
                        contentScale = ContentScale.Fit
                    )
                } else if (showFallbackLogo) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_baqalati_logo),
                        contentDescription = storeName,
                        modifier = Modifier.size(52.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Column {
                    Text(
                        storeName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "كشف حساب ${party.name}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (party.phone.isNotBlank()) {
                        Text("هاتف: ${party.phone}", style = MaterialTheme.typography.bodySmall)
                    }
                }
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
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp)) {
                SummaryLine("الرصيد السابق", previousBalance)
                SummaryLine("إجمالي عليكم (الفواتير)", totalDebits)
                SummaryLine("إجمالي لكم واصل (سندات القبض/الصرف)", totalCredits)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SummaryLine("الرصيد المتبقي الحالي", closingBalance, bold = true)
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                printPartyStatement(
                    context = context,
                    partyName = party.name,
                    fromDate = fromDate,
                    toDate = toDate,
                    openingBalance = previousBalance,
                    entries = entries
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("طباعة / حفظ PDF بتصميم حديث")
        }

        if (party.phone.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            val summaryMsg = "كشف حساب من $storeName\nالاسم: ${party.name}\nإجمالي عليكم: ${statementMoney(totalDebits)}\nإجمالي لكم واصل: ${statementMoney(totalCredits)}\nالرصيد المتبقي: ${statementMoney(closingBalance)}"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val digits = party.phone.filter { it.isDigit() }
                        val normalized = when {
                            digits.startsWith("00967") -> digits.removePrefix("00")
                            digits.startsWith("967") -> digits
                            digits.startsWith("7") && digits.length == 9 -> "967$digits"
                            else -> digits
                        }
                        runCatching {
                            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$normalized?text=${Uri.encode(summaryMsg)}"))
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        }.onFailure { Toast.makeText(context, "تعذر فتح واتساب", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("إرسال الكشف واتساب") }
                OutlinedButton(
                    onClick = {
                        val digits = party.phone.filter { it.isDigit() || it == '+' }
                        runCatching {
                            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits"))
                            i.putExtra("sms_body", summaryMsg)
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        }.onFailure { Toast.makeText(context, "تعذر فتح الرسائل", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("إرسال الكشف SMS") }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("تفاصيل الحركات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        var runningBalance = previousBalance

        if (entries.isEmpty()) {
            Text("لا توجد حركات في الفترة المحددة")
        }

        entries.forEach { entry ->
            runningBalance += entry.increase - entry.decrease
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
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
                            "التاريخ: ${formatStatementRowDate12h(entry.date)}",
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

private fun formatStatementRowDate12h(rawDate: String): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val dt = parser.parse(rawDate) ?: return rawDate
        SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US).format(dt)
            .replace("AM", "ص").replace("PM", "م")
    }.getOrDefault(rawDate)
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
            "<tr><td>${formatStatementRowDate12h(entry.date).htmlEscape()}</td>" +
            "<td style='text-align:right'>${entry.description.htmlEscape()}</td>" +
            "<td>$debitText</td>" +
            "<td>$creditText</td>" +
            "<td style='font-weight:bold'>${statementMoney(balance)}</td></tr>"
        )
    }

    val totalDebits = entries.sumOf { it.increase }
    val totalCredits = entries.sumOf { it.decrease }
    val closingBalance = openingBalance + totalDebits - totalCredits
    val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
    val storeName = StoreBranding.getStoreName(prefs)
    val logoHeaderHtml = StoreBranding.buildHtmlLogoHeader(context, prefs)
    val printedAt12h = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US).format(Date())
        .replace("AM", "ص").replace("PM", "م")
    val fromLabel = (fromDate.ifBlank { "البداية" }).htmlEscape()
    val toLabel = (toDate.ifBlank { "النهاية" }).htmlEscape()
    val safeStoreName = storeName.htmlEscape()
    val safePartyName = partyName.htmlEscape()
    val safePrintedAt = printedAt12h.htmlEscape()

    val html = """
        <!doctype html><html lang="ar" dir="rtl"><head><meta charset="UTF-8">
        <style>
        @page{size:A4;margin:14mm}
        body{font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif;direction:rtl;margin:0;padding:18px;background:#f1f5f9;color:#0f172a}
        .sheet{background:#fff;border:1px solid #cbd5e1;border-radius:18px;padding:24px;box-shadow:0 12px 32px rgba(15,23,42,0.08)}
        .hero{background:linear-gradient(135deg,#0f172a 0%,#0d9488 100%);color:#fff;border-radius:14px;padding:20px;text-align:center;margin-bottom:16px}
        .hero h2{margin:6px 0 4px;font-size:22px;font-weight:800}
        .hero .sub{font-size:14px;opacity:0.95}
        .meta{display:flex;justify-content:space-between;font-size:12px;color:#475569;margin-bottom:14px}
        .summary{display:grid;grid-template-columns:repeat(4,1fr);gap:10px;margin:14px 0}
        .box{background:#f8fafc;border:1px solid #e2e8f0;border-radius:12px;padding:12px;text-align:center}
        .box .lbl{font-size:11px;color:#64748b}
        .box .val{font-size:15px;font-weight:800;margin-top:4px;color:#0f172a}
        .box.highlight{background:#dcfce7;border:1px solid #86efac}
        .box.highlight .val{color:#166534}
        table{width:100%;border-collapse:collapse;margin-top:14px}
        th{background:#0f172a;color:#fff;padding:10px 8px;font-size:12px}
        th:first-child{border-top-right-radius:10px}
        th:last-child{border-top-left-radius:10px}
        td{border-bottom:1px solid #e2e8f0;padding:9px 8px;text-align:center;font-size:12px}
        tr:nth-child(even){background:#f8fafc}
        .footer{margin-top:22px;text-align:center;color:#64748b;font-size:11px}
        </style></head><body>
        <div class="sheet">
            <div class="hero">
                $logoHeaderHtml
                <h2>$safeStoreName</h2>
                <div class="sub">كشف حساب: $safePartyName</div>
            </div>
            <div class="meta">
                <span>الفترة: $fromLabel إلى $toLabel</span>
                <span>تاريخ الطباعة: $safePrintedAt</span>
            </div>
            <div class="summary">
                <div class="box"><div class="lbl">الرصيد السابق</div><div class="val">${statementMoney(openingBalance)}</div></div>
                <div class="box"><div class="lbl">إجمالي عليكم</div><div class="val">${statementMoney(totalDebits)}</div></div>
                <div class="box"><div class="lbl">إجمالي لكم واصل</div><div class="val">${statementMoney(totalCredits)}</div></div>
                <div class="box highlight"><div class="lbl">الرصيد المتبقي</div><div class="val">${statementMoney(closingBalance)}</div></div>
            </div>
            <table>
                <thead><tr><th>التاريخ</th><th style="text-align:right">البيان والتفاصيل</th><th>عليكم</th><th>لكم واصل</th><th>الرصيد</th></tr></thead>
                <tbody>$rows</tbody>
            </table>
            <div class="footer">تم استخراج الكشف من $safeStoreName</div>
        </div>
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
