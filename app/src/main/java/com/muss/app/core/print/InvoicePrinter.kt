package com.muss.app.core.print

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.DebtConfig
import com.muss.app.core.model.DebtPerson
import com.muss.app.core.model.DebtTx
import com.muss.app.core.model.ProDatabase
import com.muss.app.core.model.ProInvoice

object InvoicePrinter {

    private fun esc(s: String?): String = buildString {
        (s ?: "").forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun buildProInvoiceHtml(db: ProDatabase, kind: String, doc: ProInvoice): String {
        val isSale = kind == "sales"
        val cur = doc.cur
        val sym = db.cur.find { it.code == cur }?.sym ?: cur
        val curName = db.cur.find { it.code == cur }?.name ?: cur
        val baseSym = db.cur.find { it.code == db.base }?.sym ?: db.base
        val party = db.contacts.find { it.id == doc.cid }?.name
            ?: if (isSale) "عميل نقدي" else "مورد غير محدد"
        val paidAmt = doc.pays.sumOf { it.amt }
        val remAmt = Formatters.r2(doc.total - paidAmt)
        fun mt(v: Double) = "${Formatters.fmt(v)} $sym"

        val rows = doc.lines.mapIndexed { idx, line ->
            val pName = db.products.find { it.id == line.pid }?.name ?: "صنف محذوف"
            val unitPrice = line.price ?: line.cost ?: 0.0
            "<tr><td>${idx + 1}</td><td>${esc(pName)}</td><td class='n'>${Formatters.fmtQ(line.qty)}</td><td class='n'>${Formatters.fmt(unitPrice)}</td><td class='n'>${Formatters.fmt(line.qty * unitPrice)}</td></tr>"
        }.joinToString("")

        val paysRows = doc.pays.joinToString("") { p ->
            val mName = if (p.method == "transfer") "تحويل" else "كاش"
            val refText = if (p.ref.isNotBlank()) " - ${esc(p.ref)}" else ""
            "<tr><td>${Formatters.dshow(p.date)}</td><td>$mName$refText</td><td class='n'>${mt(p.amt)}</td></tr>"
        }

        val logoHtml = if (db.biz.logo.isNotBlank()) {
            "<img src='${esc(db.biz.logo)}' style='width:64px;height:64px;object-fit:contain' alt=''>"
        } else ""
        val vatHtml = if (db.biz.vatNo.isNotBlank()) "<div class='m'>الرقم الضريبي: ${esc(db.biz.vatNo)}</div>" else ""
        val addrHtml = if (db.biz.address.isNotBlank()) "<div class='m'>${esc(db.biz.address)}</div>" else ""
        val contactStr = listOf(db.biz.phone, db.biz.email).filter { it.isNotBlank() }.joinToString(" · ")
        val contactHtml = if (contactStr.isNotBlank()) "<div class='m'>${esc(contactStr)}</div>" else ""

        return """
            <!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${esc(doc.no)}</title>
            <style>
            body{font-family:Tahoma,"Segoe UI",Arial,sans-serif;color:#13211e;margin:0;padding:24px;background:#fff;font-size:14px}
            .w{max-width:760px;margin:0 auto}.top{display:flex;justify-content:space-between;gap:16px;border-bottom:3px solid #0a66e8;padding-bottom:12px;margin-bottom:14px}
            h1{margin:0;font-size:22px;color:#0a66e8}.m{color:#5b6c67;font-size:13px}.box{display:flex;gap:24px;flex-wrap:wrap;margin-bottom:14px}
            table{width:100%;border-collapse:collapse;margin-bottom:14px}th,td{border-bottom:1px solid #d8dfdb;padding:7px 6px;text-align:right}th{background:#e9eeeb;font-size:13px}.n{text-align:left;direction:ltr}
            .t{margin-right:auto;width:300px;max-width:100%}.t div{display:flex;justify-content:space-between;padding:5px 0;border-bottom:1px solid #eee}.t .g{font-weight:700;font-size:16px;border-bottom:2px solid #0a66e8}
            </style></head><body><div class="w">
            <div class="top"><div style="display:flex;gap:12px;align-items:center">$logoHtml<div><h1>${esc(db.biz.name)}</h1>$vatHtml$addrHtml$contactHtml</div></div>
            <div style="text-align:left"><div style="font-size:18px;font-weight:700">${if (isSale) "فاتورة بيع" else "فاتورة شراء"}</div><div class="m">رقم: ${esc(doc.no)}</div><div class="m">التاريخ: ${Formatters.dshow(doc.date)}</div></div></div>
            <div class="box"><div><div class="m">${if (isSale) "العميل" else "المورد"}</div><b>${esc(party)}</b></div><div><div class="m">العملة</div><b>${esc(curName)}</b></div>
            ${if (cur != db.base) "<div><div class='m'>سعر الصرف</div><b>1 ${esc(sym)} = ${Formatters.fmt(doc.rate)} ${esc(baseSym)}</b></div>" else ""}</div>
            <table><tr><th>#</th><th>الصنف</th><th class="n">الكمية</th><th class="n">السعر</th><th class="n">المبلغ</th></tr>$rows</table>
            <div class="t"><div><span>المجموع</span><span>${mt(doc.sub)}</span></div>
            ${if (doc.disc > 0) "<div><span>الخصم</span><span>${mt(doc.disc)}</span></div>" else ""}
            <div><span>الضريبة</span><span>${mt(doc.vat)}</span></div><div class="g"><span>الإجمالي</span><span>${mt(doc.total)}</span></div>
            <div><span>${if (isSale) "المحصّل" else "المدفوع"}</span><span>${mt(paidAmt)}</span></div><div><span>المتبقي</span><span>${mt(remAmt)}</span></div></div>
            ${if (paysRows.isNotEmpty()) "<h3 style='margin-top:18px'>الدفعات</h3><table><tr><th>التاريخ</th><th>طريقة الدفع</th><th class='n'>المبلغ</th></tr>$paysRows</table>" else ""}
            ${if (doc.note.isNotBlank()) "<p class='m'>${esc(doc.note)}</p>" else ""}
            ${if (db.biz.foot.isNotBlank()) "<p style='margin-top:24px;text-align:center'>${esc(db.biz.foot)}</p>" else ""}
            <p class="m" style="margin-top:20px;text-align:center">MUSS PRO</p></div></body></html>
        """.trimIndent()
    }

    fun buildDebtStatementHtml(
        cfg: DebtConfig,
        person: DebtPerson,
        transactions: List<DebtTx>,
        balances: Map<String, Double>,
        moneyFmt: (Double, String) -> String
    ): String {
        val sorted = transactions.sortedWith(compareBy<DebtTx> { it.date }.thenBy { it.t })
        val rows = sorted.joinToString("") { x ->
            val debit = if (x.dir == 1) moneyFmt(x.amt, x.cur) else ""
            val credit = if (x.dir == -1) moneyFmt(x.amt, x.cur) else ""
            "<tr><td>${Formatters.dshow(x.date)}</td><td>${esc(x.note)}</td><td>$debit</td><td>$credit</td></tr>"
        }
        val summary = if (balances.isEmpty()) "الحساب مسدّد"
        else balances.entries.joinToString(" | ") { (cur, v) ->
            (if (v > 0) "المتبقي عليه: " else "المتبقي له: ") + moneyFmt(v, cur)
        }
        return """
            <!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><title>كشف حساب - ${esc(person.name)}</title>
            <style>body{font-family:Tahoma,Arial,sans-serif;padding:24px;color:#122022}table{width:100%;border-collapse:collapse;margin:16px 0}th,td{border:1px solid #999;padding:8px;text-align:start}th{background:#e8eeec}</style></head>
            <body><h2>كشف حساب: ${esc(person.name)}</h2>${if (cfg.shop.isNotBlank()) "<p>${esc(cfg.shop)}</p>" else ""}
            <table><tr><th>التاريخ</th><th>البيان</th><th>عليه</th><th>له</th></tr>$rows</table>
            <h3>$summary</h3></body></html>
        """.trimIndent()
    }

    fun printHtml(context: Context, jobName: String, html: String) {
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = false
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
