package com.baqalati.accounting

import android.content.Context
import android.content.SharedPreferences
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.Locale

private fun invoiceHtmlEscape(value: String): String =
    value.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\\", "&#92;")
        .replace("\"", "&quot;").replace("'", "&#39;")

private fun invoiceMoney(value: Double, currency: String): String =
    String.format(Locale.US, "%,.2f", value) + " " + invoiceHtmlEscape(currency)

fun printInvoiceReceipt(
    context: Context,
    number: String,
    type: String,
    party: String,
    product: String,
    qty: Double,
    unitPrice: Double,
    paid: Double,
    prefs: SharedPreferences
) {
    printMultiItemInvoiceReceipt(
        context = context,
        number = number,
        type = type,
        party = party,
        lines = listOf(InvoiceDraftLine(0L, product, "", qty, unitPrice)),
        paid = paid,
        prefs = prefs
    )
}

fun printMultiItemInvoiceReceipt(
    context: Context,
    number: String,
    type: String,
    party: String,
    lines: List<InvoiceDraftLine>,
    paid: Double,
    prefs: SharedPreferences
) {
    val total = lines.sumOf { it.qty * it.unitPrice }
    val currency = prefs.getString("currency_name", "ريال يمني") ?: "ريال يمني"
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

    val itemRows = lines.joinToString("") { line ->
        val lineTotal = line.qty * line.unitPrice
        "<tr>" +
            "<td style='text-align:right'>${invoiceHtmlEscape(line.productName)}</td>" +
            "<td>${String.format(Locale.US, "%,.2f", line.qty)}</td>" +
            "<td>${invoiceMoney(line.unitPrice, currency)}</td>" +
            "<td style='text-align:left;font-weight:bold'>${invoiceMoney(lineTotal, currency)}</td>" +
        "</tr>"
    }

    val html = """
        <!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
        <style>
        body{font-family:sans-serif;direction:rtl;margin:24px;color:#111;${if (receiptWidth) "width:72mm;margin:4mm auto;font-size:12px" else "max-width:190mm;margin:12mm auto"}}
        h2{text-align:center;margin-bottom:4px}
        .brand{text-align:center;margin-bottom:6px}
        .center{text-align:center}
        .muted{color:#555;font-size:12px}
        hr{border:0;border-top:1px dashed #777;margin:14px 0}
        table{width:100%;border-collapse:collapse;margin-top:16px}
        th{background:#f1f5f9;padding:8px 4px;border-bottom:2px solid #999;text-align:center}
        td{padding:9px 4px;border-bottom:1px solid #ddd;text-align:center}
        .summary-table td{text-align:right}
        .summary-table td:last-child{text-align:left;font-weight:bold}
        .total{font-size:18px;font-weight:bold}
        .footer{text-align:center;margin-top:28px}
        </style></head><body>
        $logoHeaderHtml
        <h2>${invoiceHtmlEscape(storeName)}</h2>
        <div class="center muted">${invoiceHtmlEscape(storeAddress)}</div>
        <div class="center muted">${invoiceHtmlEscape(storePhone)}</div>
        <hr><h3 class="center">${invoiceHtmlEscape(title)}</h3>
        <div>رقم الفاتورة: ${invoiceHtmlEscape(number)}</div>
        <div>التاريخ: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date())}</div>
        <div>الحساب: ${invoiceHtmlEscape(party)}</div>
        <table>
        <thead><tr><th style="text-align:right">الصنف</th><th>الكمية</th><th>السعر</th><th style="text-align:left">الإجمالي</th></tr></thead>
        <tbody>$itemRows</tbody>
        </table>
        <table class="summary-table">
        <tr><td>الإجمالي الكلي</td><td class="total">${invoiceMoney(total, currency)}</td></tr>
        <tr><td>المدفوع</td><td>${invoiceMoney(paid, currency)}</td></tr>
        <tr><td>المتبقي</td><td class="total">${invoiceMoney((total-paid).coerceAtLeast(0.0), currency)}</td></tr>
        </table>
        <div class="footer">${invoiceHtmlEscape(prefs.getString("receipt_footer", "شكراً لتعاملكم معنا") ?: "")}</div>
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
