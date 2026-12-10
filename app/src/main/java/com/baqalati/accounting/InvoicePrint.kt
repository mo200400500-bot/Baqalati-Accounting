package com.baqalati.accounting

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InvoicePrint {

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
        val storeName = StoreBranding.getStoreName(prefs)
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
