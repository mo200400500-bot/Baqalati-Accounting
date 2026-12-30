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
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InvoicePrint {

    fun sendInvoiceViaWhatsAppAutoIfEnabled(
        context: Context,
        invoiceNumber: String,
        invoiceTypeLabel: String,
        partyName: String?,
        partyPhone: String?,
        paymentMethodLabel: String,
        currencyLabel: String,
        items: List<InvoicePrintItem>,
        totalAmount: Double,
        paidAmount: Double,
        remainingAmount: Double,
        notes: String? = null,
        issuedAt: Date = Date(),
        forceSend: Boolean = false
    ): Boolean {
        if (!forceSend && !StoreBranding.isWhatsappAutoSendEnabled(context)) {
            return false
        }
        val format = StoreBranding.getWhatsappSendFormat(context)
        return if (format == StoreBranding.WHATSAPP_FORMAT_TEXT) {
            sendInvoiceTextViaWhatsApp(
                context = context,
                invoiceNumber = invoiceNumber,
                invoiceTypeLabel = invoiceTypeLabel,
                partyName = partyName,
                partyPhone = partyPhone,
                paymentMethodLabel = paymentMethodLabel,
                currencyLabel = currencyLabel,
                items = items,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                remainingAmount = remainingAmount,
                notes = notes,
                issuedAt = issuedAt
            )
        } else {
            sendInvoiceImageViaWhatsApp(
                context = context,
                invoiceNumber = invoiceNumber,
                invoiceTypeLabel = invoiceTypeLabel,
                partyName = partyName,
                partyPhone = partyPhone,
                paymentMethodLabel = paymentMethodLabel,
                currencyLabel = currencyLabel,
                items = items,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                remainingAmount = remainingAmount,
                notes = notes,
                issuedAt = issuedAt
            )
        }
    }

    fun sendInvoiceTextViaWhatsApp(
        context: Context,
        invoiceNumber: String,
        invoiceTypeLabel: String,
        partyName: String?,
        partyPhone: String?,
        paymentMethodLabel: String,
        currencyLabel: String,
        items: List<InvoicePrintItem>,
        totalAmount: Double,
        paidAmount: Double,
        remainingAmount: Double,
        notes: String? = null,
        issuedAt: Date = Date()
    ): Boolean {
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val storeName = StoreBranding.getStoreName(prefs).ifBlank { "بقالتي" }
        val dateStr = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)
            .format(issuedAt).replace("AM", "ص").replace("PM", "م")

        val body = buildString {
            appendLine("*$storeName*")
            appendLine("$invoiceTypeLabel رقم: *$invoiceNumber*")
            appendLine("التاريخ: $dateStr")
            if (!partyName.isNullOrBlank()) appendLine("العميل / الطرف: $partyName")
            appendLine("الدفع: $paymentMethodLabel • العملة: $currencyLabel")
            appendLine("------------------------")
            items.forEachIndexed { idx, item ->
                val unitPart = if (item.unitName.isNotBlank()) " (${item.unitName})" else ""
                appendLine("${idx + 1}. ${item.name}$unitPart")
                appendLine("   ${formatQty(item.quantity)} × ${formatMoney(item.unitPrice)} = *${formatMoney(item.lineTotal)}*")
            }
            appendLine("------------------------")
            appendLine("الإجمالي: *${formatMoney(totalAmount)} $currencyLabel*")
            appendLine("المدفوع: ${formatMoney(paidAmount)} $currencyLabel")
            appendLine("المتبقي: *${formatMoney(remainingAmount)} $currencyLabel*")
            if (!notes.isNullOrBlank()) appendLine("ملاحظات: $notes")
        }

        return runCatching {
            val normalizedPhone = normalizePhone(partyPhone.orEmpty())
            val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
            val targetPkg = whatsappPackages.firstOrNull { pkg ->
                runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            }
            val intent = if (normalizedPhone.isNotBlank()) {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$normalizedPhone?text=${Uri.encode(body)}"))
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, body)
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (targetPkg != null && intent.action == Intent.ACTION_SEND) {
                intent.`package` = targetPkg
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendInvoiceImageViaWhatsApp(
        context: Context,
        invoiceNumber: String,
        invoiceTypeLabel: String,
        partyName: String?,
        partyPhone: String?,
        paymentMethodLabel: String,
        currencyLabel: String,
        items: List<InvoicePrintItem>,
        totalAmount: Double,
        paidAmount: Double,
        remainingAmount: Double,
        notes: String? = null,
        issuedAt: Date = Date()
    ): Boolean {
        return runCatching {
            val bmp = buildInvoiceImageBitmap(
                context = context,
                invoiceNumber = invoiceNumber,
                invoiceTypeLabel = invoiceTypeLabel,
                partyName = partyName,
                partyPhone = partyPhone,
                paymentMethodLabel = paymentMethodLabel,
                currencyLabel = currencyLabel,
                items = items,
                totalAmount = totalAmount,
                paidAmount = paidAmount,
                remainingAmount = remainingAmount,
                notes = notes,
                issuedAt = issuedAt
            )
            val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
            val safeNum = invoiceNumber.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            val file = File(dir, "invoice_${safeNum}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                check(bmp.compress(Bitmap.CompressFormat.PNG, 96, out)) { "تعذر إنشاء صورة الملف" }
                out.flush()
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val normalizedPhone = normalizePhone(partyPhone.orEmpty())
                if (normalizedPhone.isNotBlank()) {
                    putExtra("jid", "$normalizedPhone@s.whatsapp.net")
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
                context.startActivity(Intent.createChooser(intent, "إرسال صورة الفاتورة عبر واتساب").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            true
        }.getOrDefault(false)
    }

    private fun buildInvoiceImageBitmap(
        context: Context,
        invoiceNumber: String,
        invoiceTypeLabel: String,
        partyName: String?,
        partyPhone: String?,
        paymentMethodLabel: String,
        currencyLabel: String,
        items: List<InvoicePrintItem>,
        totalAmount: Double,
        paidAmount: Double,
        remainingAmount: Double,
        notes: String?,
        issuedAt: Date
    ): Bitmap {
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val storeName = StoreBranding.getStoreName(prefs).ifBlank { "بقالتي" }
        val customLogo = StoreBranding.loadCustomLogoBitmap(context, prefs)
        val footerText = prefs.getString("receipt_footer", "").orEmpty().ifBlank { "شكراً لتعاملكم معنا" }
        val dateStr = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)
            .format(issuedAt).replace("AM", "ص").replace("PM", "م")

        val width = 800
        val rowHeight = 64
        val height = (340 + items.size.coerceAtLeast(1) * rowHeight + 210).coerceAtLeast(660)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#F1F5F9"))

        val cardPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
        val headerPaint = Paint().apply { color = Color.parseColor("#065F46"); isAntiAlias = true }
        val boxPaint = Paint().apply { color = Color.parseColor("#F8FAFC"); isAntiAlias = true }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2f
            isAntiAlias = true
        }
        val linePaint = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 1.5f; isAntiAlias = true }

        canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, cardPaint)
        canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, borderPaint)
        canvas.drawRoundRect(24f, 24f, width - 24f, 180f, 24f, 24f, headerPaint)
        canvas.drawRect(24f, 140f, width - 24f, 180f, headerPaint)

        val logoSize = 80
        if (customLogo != null) {
            val scaled = Bitmap.createScaledBitmap(customLogo, logoSize, logoSize, true)
            canvas.drawBitmap(scaled, width - 48f - logoSize, 44f, null)
        }

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#ECFDF5")
            textSize = 20f
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val leftHeaderPaint = Paint().apply {
            color = Color.WHITE
            textSize = 18f
            textAlign = Paint.Align.LEFT
            isAntiAlias = true
        }

        val rightX = if (customLogo != null) width - 146f else width - 48f
        canvas.drawText(storeName, rightX, 74f, titlePaint)
        canvas.drawText("$invoiceTypeLabel • رقم: $invoiceNumber", rightX, 114f, subPaint)
        canvas.drawText(partyName?.takeIf { it.isNotBlank() } ?: "عميل نقدي", rightX, 150f, subPaint)
        canvas.drawText(dateStr, 48f, 150f, leftHeaderPaint)

        canvas.drawRoundRect(44f, 200f, width - 44f, 266f, 14f, 14f, boxPaint)
        canvas.drawRoundRect(44f, 200f, width - 44f, 266f, 14f, 14f, borderPaint)
        val metaPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 19f
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val metaLeftPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            isAntiAlias = true
        }
        canvas.drawText("الدفع: $paymentMethodLabel", width - 64f, 240f, metaPaint)
        canvas.drawText("العملة: $currencyLabel", 64f, 240f, metaLeftPaint)

        var y = 306f
        val itemTitlePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val itemSubPaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 18f
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val itemTotalPaint = Paint().apply {
            color = Color.parseColor("#065F46")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            isAntiAlias = true
        }

        if (items.isEmpty()) {
            canvas.drawText("لا توجد أصناف مسجلة في هذه الفاتورة", width - 56f, y, itemTitlePaint)
            y += rowHeight.toFloat()
        } else {
            items.forEach { item ->
                val uLabel = if (item.unitName.isNotBlank()) " (${item.unitName})" else ""
                canvas.drawText("${item.name}$uLabel", width - 56f, y, itemTitlePaint)
                canvas.drawText("${formatQty(item.quantity)} × ${formatMoney(item.unitPrice)}", width - 56f, y + 24f, itemSubPaint)
                canvas.drawText(formatMoney(item.lineTotal), 56f, y + 10f, itemTotalPaint)
                y += rowHeight.toFloat()
                canvas.drawLine(52f, y - 12f, width - 52f, y - 12f, linePaint)
            }
        }

        val summaryTop = y + 8f
        val summaryBottom = summaryTop + 132f
        canvas.drawRoundRect(44f, summaryTop, width - 44f, summaryBottom, 16f, 16f, boxPaint)
        canvas.drawRoundRect(44f, summaryTop, width - 44f, summaryBottom, 16f, 16f, borderPaint)

        fun drawSummaryRow(label: String, value: String, rowY: Float, highlight: Boolean = false) {
            val pRight = Paint().apply {
                color = if (highlight) Color.parseColor("#065F46") else Color.parseColor("#334155")
                textSize = if (highlight) 22f else 20f
                typeface = Typeface.create(Typeface.DEFAULT, if (highlight) Typeface.BOLD else Typeface.NORMAL)
                textAlign = Paint.Align.RIGHT
                isAntiAlias = true
            }
            val pLeft = Paint().apply {
                color = if (highlight) Color.parseColor("#065F46") else Color.parseColor("#0F172A")
                textSize = if (highlight) 23f else 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
                isAntiAlias = true
            }
            canvas.drawText(label, width - 66f, rowY, pRight)
            canvas.drawText("$value $currencyLabel", 66f, rowY, pLeft)
        }

        drawSummaryRow("إجمالي الفاتورة:", formatMoney(totalAmount), summaryTop + 36f)
        drawSummaryRow("المدفوع:", formatMoney(paidAmount), summaryTop + 72f)
        drawSummaryRow("المتبقي:", formatMoney(remainingAmount), summaryTop + 110f, highlight = true)

        val footerPaint = Paint().apply {
            color = Color.parseColor("#475569")
            textSize = 19f
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(footerText, width / 2f, height - 38f, footerPaint)

        return bitmap
    }

    private fun normalizePhone(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.startsWith("00967") -> digits.removePrefix("00")
            digits.startsWith("967") -> digits
            digits.startsWith("7") && digits.length == 9 -> "967$digits"
            else -> digits
        }
    }

    fun printInvoice(
        context: Context,
        invoiceNumber: String,
        invoiceTypeLabel: String,
        partyName: String?,
        partyPhone: String?,
        paymentMethodLabel: String,
        currencyLabel: String,
        items: List<InvoicePrintItem>,
        totalAmount: Double,
        paidAmount: Double,
        remainingAmount: Double,
        notes: String? = null,
        issuedAt: Date = Date()
    ) {
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val storeName = StoreBranding.getStoreName(prefs).ifBlank { "بقالتي" }
        val logoHeaderHtml = StoreBranding.buildHtmlLogoHeader(context, prefs)
        val footerText = prefs.getString("receipt_footer", "شكراً لتعاملكم معنا")
            .orEmpty()
            .ifBlank { "شكراً لتعاملكم معنا" }

        val formattedDate12h = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)
            .format(issuedAt)
            .replace("AM", "ص")
            .replace("PM", "م")

        val itemRows = StringBuilder()
        if (items.isEmpty()) {
            itemRows.append(
                "<tr><td colspan='5' class='empty'>لا توجد أصناف مسجلة في هذه الفاتورة</td></tr>"
            )
        } else {
            items.forEachIndexed { index, item ->
                val unitText = if (item.unitName.isNotBlank()) " (${item.unitName.htmlEscape()})" else ""
                itemRows.append(
                    "<tr>" +
                        "<td class='num'>${index + 1}</td>" +
                        "<td class='desc'>${item.name.htmlEscape()}$unitText</td>" +
                        "<td class='num'>${formatQty(item.quantity)}</td>" +
                        "<td class='num'>${formatMoney(item.unitPrice)}</td>" +
                        "<td class='num total-col'>${formatMoney(item.lineTotal)}</td>" +
                    "</tr>"
                )
            }
        }

        val safeStoreName = storeName.htmlEscape()
        val safeInvoiceNumber = invoiceNumber.htmlEscape()
        val safeInvoiceType = invoiceTypeLabel.htmlEscape()
        val safePartyLine = buildString {
            if (!partyName.isNullOrBlank()) {
                append(partyName.htmlEscape())
                if (!partyPhone.isNullOrBlank()) {
                    append(" • هاتف: ${partyPhone.htmlEscape()}")
                }
            } else {
                append("عميل نقدي")
            }
        }
        val safePaymentMethod = paymentMethodLabel.htmlEscape()
        val safeCurrency = currencyLabel.htmlEscape()
        val safeDate = formattedDate12h.htmlEscape()
        val safeFooter = footerText.htmlEscape()
        val notesBlock = if (!notes.isNullOrBlank()) {
            """<div class="notes"><strong>ملاحظات:</strong> ${notes.htmlEscape()}</div>"""
        } else {
            ""
        }

        val html = """
            <!doctype html>
            <html lang="ar" dir="rtl">
            <head>
                <meta charset="UTF-8">
                <style>
                    @page { size: A4; margin: 12mm; }
                    * { box-sizing: border-box; }
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                        direction: rtl;
                        margin: 0;
                        padding: 12px;
                        background: #f1f5f9;
                        color: #0f172a;
                    }
                    .sheet {
                        background: #ffffff;
                        border: 1.5px solid #94a3b8;
                        border-radius: 14px;
                        padding: 18px;
                    }
                    .hero {
                        background: linear-gradient(135deg, #065f46 0%, #0f766e 100%);
                        color: #ffffff;
                        border-radius: 12px;
                        padding: 16px;
                        text-align: center;
                        margin-bottom: 12px;
                    }
                    .hero h2 {
                        margin: 4px 0 2px;
                        font-size: 21px;
                        font-weight: 800;
                    }
                    .hero .sub {
                        font-size: 13.5px;
                        opacity: 0.96;
                    }
                    .meta-grid {
                        width: 100%;
                        border-collapse: collapse;
                        margin-bottom: 12px;
                    }
                    .meta-grid td {
                        border: 1px solid #cbd5e1;
                        background: #f8fafc;
                        padding: 8px 10px;
                        font-size: 12px;
                        color: #334155;
                    }
                    table.items {
                        width: 100%;
                        border-collapse: collapse;
                        margin-top: 6px;
                        border: 1.5px solid #64748b;
                    }
                    table.items th {
                        background: #0f172a;
                        color: #ffffff;
                        padding: 9px 6px;
                        font-size: 12px;
                        border: 1px solid #334155;
                        text-align: center;
                    }
                    table.items td {
                        border: 1px solid #94a3b8;
                        padding: 8px 6px;
                        font-size: 12px;
                        vertical-align: middle;
                    }
                    table.items tr:nth-child(even) td {
                        background: #f8fafc;
                    }
                    table.items td.desc {
                        text-align: right;
                        font-weight: 600;
                    }
                    table.items td.num {
                        text-align: center;
                    }
                    table.items td.total-col {
                        font-weight: 700;
                        color: #0f172a;
                    }
                    table.items td.empty {
                        text-align: center;
                        color: #64748b;
                        padding: 16px;
                    }
                    .totals-box {
                        width: 100%;
                        max-width: 380px;
                        margin-top: 14px;
                        margin-right: auto;
                        border-collapse: collapse;
                        border: 1.5px solid #94a3b8;
                    }
                    .totals-box th, .totals-box td {
                        border: 1px solid #94a3b8;
                        padding: 8px 10px;
                        font-size: 12.5px;
                    }
                    .totals-box th {
                        background: #f1f5f9;
                        text-align: right;
                        color: #334155;
                    }
                    .totals-box td {
                        text-align: left;
                        font-weight: 700;
                    }
                    .totals-box tr.grand th, .totals-box tr.grand td {
                        background: #dcfce7;
                        color: #166534;
                        font-weight: 800;
                        font-size: 13.5px;
                    }
                    .notes {
                        margin-top: 12px;
                        padding: 10px 12px;
                        background: #f8fafc;
                        border: 1px solid #cbd5e1;
                        border-radius: 8px;
                        font-size: 12px;
                        color: #334155;
                    }
                    .footer {
                        margin-top: 16px;
                        text-align: center;
                        color: #475569;
                        font-size: 11.5px;
                        border-top: 1px dashed #94a3b8;
                        padding-top: 10px;
                    }
                </style>
            </head>
            <body>
                <div class="sheet">
                    <div class="hero">
                        $logoHeaderHtml
                        <h2>$safeStoreName</h2>
                        <div class="sub">$safeInvoiceType • رقم الفاتورة: $safeInvoiceNumber</div>
                    </div>

                    <table class="meta-grid">
                        <tr>
                            <td><strong>الطرف / العميل:</strong> $safePartyLine</td>
                            <td><strong>التاريخ والوقت:</strong> $safeDate</td>
                        </tr>
                        <tr>
                            <td><strong>طريقة الدفع:</strong> $safePaymentMethod</td>
                            <td><strong>العملة:</strong> $safeCurrency</td>
                        </tr>
                    </table>

                    <table class="items">
                        <thead>
                            <tr>
                                <th style="width: 48px;">#</th>
                                <th style="text-align: right;">الصنف</th>
                                <th style="width: 85px;">الكمية</th>
                                <th style="width: 105px;">سعر الوحدة</th>
                                <th style="width: 115px;">الإجمالي</th>
                            </tr>
                        </thead>
                        <tbody>
                            $itemRows
                        </tbody>
                    </table>

                    <table class="totals-box">
                        <tr>
                            <th>إجمالي الفاتورة</th>
                            <td>${formatMoney(totalAmount)}</td>
                        </tr>
                        <tr>
                            <th>المدفوع</th>
                            <td>${formatMoney(paidAmount)}</td>
                        </tr>
                        <tr class="grand">
                            <th>المتبقي</th>
                            <td>${formatMoney(remainingAmount)}</td>
                        </tr>
                    </table>

                    $notesBlock

                    <div class="footer">$safeFooter</div>
                </div>
            </body>
            </html>
        """.trimIndent()

        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = "فاتورة_$invoiceNumber"
                printManager.print(
                    jobName,
                    view.createPrintDocumentAdapter(jobName),
                    PrintAttributes.Builder().build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
    }

    private fun formatMoney(value: Double): String =
        String.format(Locale.US, "%,.2f", value)

    private fun formatQty(qty: Double): String =
        if (qty % 1.0 == 0.0) {
            String.format(Locale.US, "%,.0f", qty)
        } else {
            String.format(Locale.US, "%,.2f", qty)
        }

    private fun String.htmlEscape(): String =
        replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
}

data class InvoicePrintItem(
    val name: String,
    val unitName: String = "",
    val quantity: Double,
    val unitPrice: Double,
    val lineTotal: Double
)
