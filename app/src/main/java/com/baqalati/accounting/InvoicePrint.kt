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
    val total = qty * unitPrice
    val currency = prefs.getString("currency_name", "ريال") ?: "ريال"
    val title = if (type == "SALE") "فاتورة بيع" else "فاتورة شراء"
    val html = """
        <!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
        <style>
        body{font-family:sans-serif;direction:rtl;margin:24px;color:#111}
        h2{text-align:center;margin-bottom:4px}
        .center{text-align:center}
        .muted{color:#555;font-size:12px}
        hr{border:0;border-top:1px dashed #777;margin:14px 0}
        table{width:100%;border-collapse:collapse;margin-top:16px}
        td{padding:9px 4px;border-bottom:1px solid #ddd}
        td:last-child{text-align:left;font-weight:bold}
        .total{font-size:18px;font-weight:bold}
        .footer{text-align:center;margin-top:28px}
        </style></head><body>
        <h2>${invoiceHtmlEscape(prefs.getString("store_name", "بقالتي") ?: "بقالتي")}</h2>
        <div class="center muted">${invoiceHtmlEscape(prefs.getString("store_address", "") ?: "")}</div>
        <div class="center muted">${invoiceHtmlEscape(prefs.getString("store_phone", "") ?: "")}
        ${invoiceHtmlEscape(prefs.getString("store_phone2", "") ?: "")}</div>
        <hr><h3 class="center">$title</h3>
        <div>رقم الفاتورة: ${invoiceHtmlEscape(number)}</div>
        <div>التاريخ: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date())}</div>
        <div>الحساب: ${invoiceHtmlEscape(party)}</div>
        <table>
        <tr><td>الصنف</td><td>${invoiceHtmlEscape(product)}</td></tr>
        <tr><td>الكمية</td><td>${String.format(Locale.US, "%,.2f", qty)}</td></tr>
        <tr><td>سعر الوحدة</td><td>${invoiceMoney(unitPrice, currency)}</td></tr>
        <tr><td>الإجمالي</td><td class="total">${invoiceMoney(total, currency)}</td></tr>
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
            manager.print(
                "Invoice-$number",
                adapter,
                PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
            )
        }
    }
    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}
