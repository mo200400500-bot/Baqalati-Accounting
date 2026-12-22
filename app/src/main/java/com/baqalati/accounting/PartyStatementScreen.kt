package com.baqalati.accounting

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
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
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE) }
    val defaultPeriod = remember {
        val todayCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val month = prefs.getInt("fiscal_start_month", 1).coerceIn(1, 12)
        val day = prefs.getInt("fiscal_start_day", 1).coerceIn(1, 28)
        val start = (todayCal.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.MONTH, month - 1); set(java.util.Calendar.DAY_OF_MONTH, day)
            if (after(todayCal)) add(java.util.Calendar.YEAR, -1)
        }
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(start.time) to SimpleDateFormat("yyyy-MM-dd", Locale.US).format(todayCal.time)
    }
    var fromDate by remember(party.id) { mutableStateOf(defaultPeriod.first) }
    var toDate by remember(party.id) { mutableStateOf(defaultPeriod.second) }
    val storeName = StoreBranding.getStoreName(prefs)
    val customBitmap = remember { StoreBranding.loadCustomLogoBitmap(context, prefs) }
    val showFallbackLogo = StoreBranding.useDefaultLogoFallback(prefs)

    val allEntries = remember(party.id) { db.partyStatement(party.id) }
    val currencyBalances = remember(party.id) { db.partyCurrencyBalances(party.id) }
    val statementCurrencies = remember(party.id) { db.currencies(includeInactive = true) }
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
                statementCurrencies.forEach { currency ->
                    Text("${currency.name} (${currency.code}): ${statementMoney(currencyBalances[currency.code] ?: 0.0)}")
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

        Spacer(Modifier.height(8.dp))
        val summaryMsg = "كشف حساب من $storeName\nالاسم: ${party.name}\nإجمالي عليكم: ${statementMoney(totalDebits)}\nإجمالي لكم واصل: ${statementMoney(totalCredits)}\nالرصيد المتبقي: ${statementMoney(closingBalance)}"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    sendStatementImageViaWhatsApp(
                        context = context,
                        prefs = prefs,
                        storeName = storeName,
                        party = party,
                        fromDate = fromDate,
                        toDate = toDate,
                        openingBalance = previousBalance,
                        totalDebits = totalDebits,
                        totalCredits = totalCredits,
                        closingBalance = closingBalance,
                        entries = entries
                    )
                },
                modifier = Modifier.weight(1f)
            ) { Text("إرسال الكشف واتساب (صورة)") }

            if (party.phone.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        val digits = party.phone.filter { it.isDigit() || it == '+' }
                        runCatching {
                            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits"))
                            i.putExtra("sms_body", summaryMsg)
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        }.onFailure { showCenteredError(context, "تعذر فتح الرسائل") }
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

private fun normalizeStatementPhone(rawPhone: String): String {
    val digits = rawPhone.filter { it.isDigit() }
    return when {
        digits.startsWith("00967") -> digits.removePrefix("00")
        digits.startsWith("967") -> digits
        digits.startsWith("7") && digits.length == 9 -> "967$digits"
        else -> digits
    }
}

private fun buildStatementImageBitmap(
    context: Context,
    prefs: android.content.SharedPreferences,
    storeName: String,
    party: Party,
    fromDate: String,
    toDate: String,
    openingBalance: Double,
    totalDebits: Double,
    totalCredits: Double,
    closingBalance: Double,
    entries: List<PartyStatementEntry>
): Bitmap {
    val width = 820
    val rowHeight = 68
    val height = (370 + entries.size.coerceAtLeast(1) * rowHeight + 130).coerceAtLeast(680)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.parseColor("#F4F6F9"))

    val cardPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
    val headerPaint = Paint().apply { color = Color.parseColor("#0F766E"); isAntiAlias = true }
    val boxPaint = Paint().apply { color = Color.parseColor("#F8FAFC"); isAntiAlias = true }
    val borderPaint = Paint().apply { color = Color.parseColor("#E2E8F0"); style = Paint.Style.STROKE; strokeWidth = 2f; isAntiAlias = true }
    val dividerPaint = Paint().apply { color = Color.parseColor("#E5E7EB"); strokeWidth = 1.5f; isAntiAlias = true }

    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, cardPaint)
    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, borderPaint)
    canvas.drawRoundRect(24f, 24f, width - 24f, 185f, 24f, 24f, headerPaint)
    canvas.drawRect(24f, 145f, width - 24f, 185f, headerPaint)

    val customLogo = StoreBranding.loadCustomLogoBitmap(context, prefs)
    val logoSize = 82
    if (customLogo != null) {
        val scaled = Bitmap.createScaledBitmap(customLogo, logoSize, logoSize, true)
        canvas.drawBitmap(scaled, width - 48f - logoSize, 46f, null)
    }

    val titlePaint = Paint().apply {
        color = Color.WHITE; textSize = 30f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val subPaint = Paint().apply {
        color = Color.parseColor("#E2E8F0"); textSize = 20f; textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val datePaint = Paint().apply {
        color = Color.WHITE; textSize = 18f; textAlign = Paint.Align.LEFT; isAntiAlias = true
    }

    val rightX = if (customLogo != null) width - 148f else width - 48f
    canvas.drawText(storeName.ifBlank { "بقالتي" }, rightX, 74f, titlePaint)
    canvas.drawText("كشف حساب: ${party.name}${if (party.phone.isNotBlank()) " (${party.phone})" else ""}", rightX, 114f, subPaint)
    val rangeLabel = "الفترة: ${fromDate.ifBlank { "البداية" }} إلى ${toDate.ifBlank { "النهاية" }}"
    canvas.drawText(rangeLabel, rightX, 152f, subPaint)
    canvas.drawText(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), 48f, 152f, datePaint)

    canvas.drawRoundRect(44f, 206f, width - 44f, 326f, 16f, 16f, boxPaint)
    canvas.drawRoundRect(44f, 206f, width - 44f, 326f, 16f, 16f, borderPaint)

    val sumLabelPaint = Paint().apply { color = Color.parseColor("#334155"); textSize = 19f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val sumValPaint = Paint().apply { color = Color.parseColor("#0F172A"); textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.LEFT; isAntiAlias = true }
    val balValPaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 22f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.LEFT; isAntiAlias = true }

    canvas.drawText("الرصيد السابق: ${statementMoney(openingBalance)}", width - 64f, 240f, sumLabelPaint)
    canvas.drawText("عليكم: ${statementMoney(totalDebits)}", width / 2f + 20f, 240f, sumLabelPaint)
    canvas.drawText("لكم واصل: ${statementMoney(totalCredits)}", width - 64f, 274f, sumLabelPaint)
    canvas.drawText("المتبقي: ${statementMoney(closingBalance)}", 64f, 308f, balValPaint)
    canvas.drawText("الرصيد الختامي", width - 64f, 308f, sumValPaint)

    var y = 366f
    val descPaint = Paint().apply { color = Color.parseColor("#0F172A"); textSize = 19f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val subRowPaint = Paint().apply { color = Color.parseColor("#64748B"); textSize = 17f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val amtPaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 19f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.LEFT; isAntiAlias = true }

    var running = openingBalance
    if (entries.isEmpty()) {
        canvas.drawText("لا توجد حركات مسجلة في الفترة المحددة", width - 56f, y, descPaint)
    } else {
        entries.forEach { entry ->
            running += entry.increase - entry.decrease
            val amt = if (entry.increase > 0) entry.increase else entry.decrease
            canvas.drawText(entry.description, width - 56f, y, descPaint)
            canvas.drawText("${formatStatementRowDate12h(entry.date)} | الرصيد: ${statementMoney(running)}", width - 56f, y + 24f, subRowPaint)
            canvas.drawText(statementMoney(amt), 56f, y + 10f, amtPaint)
            y += rowHeight.toFloat()
            canvas.drawLine(52f, y - 14f, width - 52f, y - 14f, dividerPaint)
        }
    }

    val footer = prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty().ifBlank { "شكراً لتعاملكم معنا" }
    val footerPaint = Paint().apply { color = Color.parseColor("#475569"); textSize = 19f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
    canvas.drawText(footer, width / 2f, height - 42f, footerPaint)

    return bitmap
}

private fun sendStatementImageViaWhatsApp(
    context: Context,
    prefs: android.content.SharedPreferences,
    storeName: String,
    party: Party,
    fromDate: String,
    toDate: String,
    openingBalance: Double,
    totalDebits: Double,
    totalCredits: Double,
    closingBalance: Double,
    entries: List<PartyStatementEntry>
) {
    runCatching {
        val bmp = buildStatementImageBitmap(
            context = context,
            prefs = prefs,
            storeName = storeName,
            party = party,
            fromDate = fromDate,
            toDate = toDate,
            openingBalance = openingBalance,
            totalDebits = totalDebits,
            totalCredits = totalCredits,
            closingBalance = closingBalance,
            entries = entries
        )
        val dir = File(context.cacheDir, "statements").apply { mkdirs() }
        val file = File(dir, "statement_${party.id}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            out.flush()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val normalized = normalizeStatementPhone(party.phone)
            if (normalized.isNotBlank()) {
                putExtra("jid", "$normalized@s.whatsapp.net")
            }
        }
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        val targetPkg = whatsappPackages.firstOrNull { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (targetPkg != null) {
            intent.`package` = targetPkg
            context.startActivity(intent)
        } else {
            context.startActivity(Intent.createChooser(intent, "إرسال صورة كشف الحساب عبر واتساب").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }.onFailure {
        showCenteredError(context, "تعذر إرسال صورة كشف الحساب: ${it.message}")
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
