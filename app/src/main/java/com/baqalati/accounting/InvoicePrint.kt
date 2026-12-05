package com.baqalati.accounting

import android.content.Context
import android.content.SharedPreferences
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun invoiceHtmlEscape(value: String): String =
    value.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\\", "&#92;")
        .replace("\"", "&quot;").replace("'", "&#39;")

private fun invoiceMoney(value: Double, currency: String): String =
    String.format(Locale.US, "%,.2f", value) + " " + invoiceHtmlEscape(currency)

private fun formatInvoiceDate12h(): String {
    val raw = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US).format(Date())
    return raw.replace("AM", "ص").replace("PM", "م")
}

fun printInvoiceReceipt(
    context: Context,
    number: String,
    type: String,
    party: String,
    product: String,
    qty: Double,
    unitPrice: Double,
    paid: Double,
    prefs: SharedPreferences,
    currencyCode: String = "YER"
) {
    printMultiItemInvoiceReceipt(
        context = context,
        number = number,
        type = type,
        party = party,
        lines = listOf(InvoiceDraftLine(0L, product, "", qty, unitPrice)),
        paid = paid,
        prefs = prefs,
        currencyCode = currencyCode
    )
}

fun printMultiItemInvoiceReceipt(
    context: Context,
    number: String,
    type: String,
    party: String,
    lines: List<InvoiceDraftLine>,
    paid: Double,
    prefs: SharedPreferences,
    currencyCode: String = "YER"
) {
    val total = lines.sumOf { it.qty * it.unitPrice }
    val remaining = (total - paid).coerceAtLeast(0.0)
    val currency = when (currencyCode) {
        "SAR" -> "ريال سعودي"
        "USD" -> "دولار أمريكي"
        else -> prefs.getString("currency_name", "ريال يمني") ?: "ريال يمني"
    }
    val title = if (type == "SALE") {
        prefs.getString("invoice_title_sale", "فاتورة مبيعات") ?: "فاتورة مبيعات"
    } else {
        prefs.getString("invoice_title_purchase", "فاتورة مشتريات") ?: "فاتورة مشتريات"
    }
    val showAddress = prefs.getBoolean("print_address", true)
    val showPhone = prefs.getBoolean("print_phone", true)
    val receiptWidth = prefs.getString("paper_size", "A4") == "RECEIPT"
    val storeAddress = if (showAddress) prefs.getString("store_address", "").orEmpty() else ""
    val storePhone = if (showPhone) listOf(
        prefs.getString("store_phone", "").orEmpty(),
        prefs.getString("store_phone2", "").orEmpty()
    ).filter { it.isNotBlank() }.joinToString(" | ") else ""
    val storeName = StoreBranding.getStoreName(prefs)
    val logoHeaderHtml = StoreBranding.buildHtmlLogoHeader(context, prefs)
    val formattedDate = formatInvoiceDate12h()

    val bodyPadding = if (receiptWidth) "10px" else "24px"
    val bodyWidthRule = if (receiptWidth) {
        "width: 76mm; margin: 0 auto; font-size: 12px;"
    } else {
        "max-width: 195mm; margin: 0 auto;"
    }
    val sheetPadding = if (receiptWidth) "12px" else "24px"
    val headerPadding = if (receiptWidth) "12px" else "20px"
    val headerTitleSize = if (receiptWidth) "17px" else "24px"
    val docTitleSize = if (receiptWidth) "14px" else "18px"
    val gridColumns = if (receiptWidth) "1fr" else "repeat(3, 1fr)"
    val cellFontSize = if (receiptWidth) "11px" else "13px"
    val statusBadgeText = if (remaining <= 0.001) "مسددة بالكامل" else "آجل / متبقي"
    val badgeBg = if (remaining <= 0.001) "#dcfce7" else "#fef3c7"
    val badgeColor = if (remaining <= 0.001) "#166534" else "#92400e"
    val addressHtml = if (storeAddress.isNotBlank()) "<div>${invoiceHtmlEscape(storeAddress)}</div>" else ""
    val phoneHtml = if (storePhone.isNotBlank()) "<div>${invoiceHtmlEscape(storePhone)}</div>" else ""
    val footerText = invoiceHtmlEscape(prefs.getString("receipt_footer", "شكراً لتعاملكم معنا") ?: "")

    val itemRows = lines.mapIndexed { idx, line ->
        val lineTotal = line.qty * line.unitPrice
        val unitBadge = if (line.unit.isNotBlank()) " <span class='unit-tag'>(${invoiceHtmlEscape(line.unit)})</span>" else ""
        "<tr>" +
            "<td>${idx + 1}</td>" +
            "<td class='item-name'>${invoiceHtmlEscape(line.productName)}$unitBadge</td>" +
            "<td>${String.format(Locale.US, "%,.2f", line.qty).trimEnd('0').trimEnd('.')}</td>" +
            "<td>${invoiceMoney(line.unitPrice, currency)}</td>" +
            "<td class='line-total'>${invoiceMoney(lineTotal, currency)}</td>" +
        "</tr>"
    }.joinToString("")

    val html = """
        <!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
        <style>
        * { box-sizing: border-box; }
        body {
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            direction: rtl;
            margin: 0;
            padding: $bodyPadding;
            background: #f1f5f9;
            color: #0f172a;
            $bodyWidthRule
        }
        .sheet {
            background: #ffffff;
            border: 1px solid #cbd5e1;
            border-radius: 18px;
            padding: $sheetPadding;
            box-shadow: 0 12px 32px rgba(15, 23, 42, 0.08);
        }
        .header-box {
            background: linear-gradient(135deg, #0f172a 0%, #0d9488 100%);
            color: #ffffff;
            border-radius: 14px;
            padding: $headerPadding;
            text-align: center;
            margin-bottom: 16px;
        }
        .header-box h2 { margin: 6px 0 4px; font-size: $headerTitleSize; font-weight: 800; }
        .header-meta { font-size: 12px; opacity: 0.92; line-height: 1.6; }
        .doc-banner {
            display: flex;
            justify-content: space-between;
            align-items: center;
            flex-wrap: wrap;
            gap: 8px;
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            border-right: 5px solid #0d9488;
            padding: 10px 14px;
            border-radius: 12px;
            margin-bottom: 14px;
        }
        .doc-title { font-size: $docTitleSize; font-weight: 800; color: #0f172a; }
        .badge {
            background: $badgeBg;
            color: $badgeColor;
            padding: 4px 12px;
            border-radius: 999px;
            font-size: 11px;
            font-weight: 700;
        }
        .info-grid {
            display: grid;
            grid-template-columns: $gridColumns;
            gap: 8px;
            margin-bottom: 14px;
        }
        .info-card {
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            border-radius: 12px;
            padding: 9px 12px;
        }
        .info-label { font-size: 11px; color: #64748b; }
        .info-val { font-size: 13px; font-weight: 700; color: #0f172a; margin-top: 2px; }
        table { width: 100%; border-collapse: collapse; margin-top: 8px; }
        th {
            background: #0f172a;
            color: #ffffff;
            padding: 10px 6px;
            font-size: $cellFontSize;
            text-align: center;
        }
        th:first-child { border-top-right-radius: 10px; }
        th:last-child { border-top-left-radius: 10px; }
        td {
            padding: 10px 6px;
            border-bottom: 1px solid #e2e8f0;
            text-align: center;
            font-size: $cellFontSize;
        }
        tr:nth-child(even) td { background: #f8fafc; }
        td.item-name { text-align: right; font-weight: 700; }
        .unit-tag { font-size: 11px; color: #0d9488; font-weight: 600; }
        td.line-total { text-align: left; font-weight: 700; color: #0f172a; }
        .summary-box {
            margin-top: 16px;
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            border-radius: 14px;
            padding: 14px 16px;
        }
        .sum-row {
            display: flex;
            justify-content: space-between;
            padding: 5px 0;
            font-size: 13px;
        }
        .sum-row.grand {
            border-top: 1.5px solid #cbd5e1;
            margin-top: 6px;
            padding-top: 10px;
            font-size: 16px;
            font-weight: 800;
            color: #0d9488;
        }
        .footer {
            text-align: center;
            margin-top: 18px;
            padding-top: 12px;
            border-top: 1px dashed #cbd5e1;
            color: #475569;
            font-size: 12px;
        }
        </style></head><body>
        <div class="sheet">
            <div class="header-box">
                $logoHeaderHtml
                <h2>${invoiceHtmlEscape(storeName)}</h2>
                <div class="header-meta">
                    $addressHtml
                    $phoneHtml
                </div>
            </div>

            <div class="doc-banner">
                <span class="doc-title">${invoiceHtmlEscape(title)}</span>
                <span class="badge">$statusBadgeText</span>
            </div>

            <div class="info-grid">
                <div class="info-card">
                    <div class="info-label">رقم الفاتورة</div>
                    <div class="info-val">${invoiceHtmlEscape(number)}</div>
                </div>
                <div class="info-card">
                    <div class="info-label">الحساب / العميل</div>
                    <div class="info-val">${invoiceHtmlEscape(party)}</div>
                </div>
                <div class="info-card">
                    <div class="info-label">التاريخ والوقت (12 ساعة)</div>
                    <div class="info-val">${invoiceHtmlEscape(formattedDate)}</div>
                </div>
            </div>

            <table>
                <thead>
                    <tr>
                        <th>#</th>
                        <th style="text-align:right">الصنف والوحدة</th>
                        <th>الكمية</th>
                        <th>السعر</th>
                        <th style="text-align:left">الإجمالي</th>
                    </tr>
                </thead>
                <tbody>$itemRows</tbody>
            </table>

            <div class="summary-box">
                <div class="sum-row"><span>الإجمالي الكلي</span><strong>${invoiceMoney(total, currency)}</strong></div>
                <div class="sum-row"><span>المدفوع</span><strong>${invoiceMoney(paid, currency)}</strong></div>
                <div class="sum-row grand"><span>المتبقي</span><span>${invoiceMoney(remaining, currency)}</span></div>
            </div>

            <div class="footer">$footerText</div>
        </div>
        </body></html>
    """.trimIndent()

    val webView = WebView(context)
    webView.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val adapter = view.createPrintDocumentAdapter("Invoice-$number")
            val mediaSize = if (receiptWidth) {
                PrintAttributes.MediaSize("BAQALATI_RECEIPT_80MM", "Receipt 80 mm", 3150, 11000)
            } else {
                PrintAttributes.MediaSize.ISO_A4
            }
            manager.print(
                "Invoice-$number",
                adapter,
                PrintAttributes.Builder().setMediaSize(mediaSize).build()
            )
        }
    }
    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}
