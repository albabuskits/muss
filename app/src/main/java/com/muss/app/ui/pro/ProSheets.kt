package com.muss.app.ui.pro

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.core.print.InvoicePrinter
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.theme.MussColors
import java.io.File
import kotlin.math.roundToInt

private val PRO_UNITS = listOf("قطعة", "كرتون", "كيس", "علبة", "كيلو", "لتر", "متر", "ساعة")

data class DraftInvoiceLine(
    val pid: String = "",
    val qty: String = "1",
    val price: String = "0"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProDropdownField(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.find { it.first == selectedKey }?.second ?: ""
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(key)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProNewInvoiceSheet(
    repo: MussRepository,
    db: ProDatabase,
    kind: String,
    onDismiss: () -> Unit,
    onNeedProductFirst: () -> Unit
) {
    val context = LocalContext.current
    val isSales = kind == "sales"

    if (db.products.isEmpty()) {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("أضف صنفاً أولاً", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("لازم يكون عندك صنف واحد على الأقل قبل إنشاء فاتورة.")
                Button(onClick = { onDismiss(); onNeedProductFirst() }, modifier = Modifier.fillMaxWidth()) {
                    Text("إضافة صنف")
                }
            }
        }
        return
    }

    var date by remember { mutableStateOf(Formatters.todayIso()) }
    var cid by remember { mutableStateOf("") }
    var newPartyName by remember { mutableStateOf("") }
    var cur by remember { mutableStateOf(db.base) }
    var rateStr by remember { mutableStateOf("1") }
    var discStr by remember { mutableStateOf("0") }
    var vatOn by remember { mutableStateOf(db.biz.vatRate > 0) }
    var payStr by remember { mutableStateOf("0") }
    var method by remember { mutableStateOf("cash") }
    var ref by remember { mutableStateOf("") }
    var accId by remember { mutableStateOf(db.accounts.firstOrNull()?.id ?: "") }
    var note by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf(DraftInvoiceLine()) }

    val parties = remember(db.contacts, kind) {
        listOf("" to (if (isSales) "عميل نقدي" else "مورد غير محدد")) +
            db.contacts.filter { it.type == (if (isSales) "c" else "s") }.map { it.id to it.name }
    }
    val curOptions = remember(db.cur) { db.cur.map { it.code to "${it.name} (${it.sym})" } }
    val accOptions = remember(db.accounts) { db.accounts.map { it.id to "${it.name} · ${it.cur}" } }
    val prodOptions = remember(db.products) { listOf("" to "اختر صنفاً") + db.products.map { it.id to it.name } }

    fun effRate(): Double = if (cur == db.base) 1.0 else Formatters.parseNum(rateStr).takeIf { it > 0 } ?: repo.proRateOf(db, cur)

    val parsedLines = lines.mapNotNull { l ->
        val q = Formatters.parseNum(l.qty)
        val p = Formatters.parseNum(l.price)
        if (l.pid.isNotBlank()) ProInvoiceLine(l.pid, q, price = p) else null
    }
    val totals = repo.proCalcDoc(parsedLines, Formatters.parseNum(discStr), vatOn, db.biz.vatRate)
    val sym = repo.proSym(db, cur)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (isSales) "فاتورة بيع جديدة" else "فاتورة شراء جديدة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            DatePickerField("التاريخ", date, { date = it })
            ProDropdownField(if (isSales) "العميل" else "المورد", parties, cid, { cid = it })
            OutlinedTextField(
                value = newPartyName,
                onValueChange = { newPartyName = it },
                label = { Text("أو اكتب اسم ${if (isSales) "عميل" else "مورد"} جديد (اختياري)") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProDropdownField("عملة الفاتورة", curOptions, cur, { newCur ->
                    cur = newCur
                    val r = repo.proRateOf(db, newCur)
                    rateStr = Formatters.fmt(r)
                    for (i in lines.indices) {
                        val prod = db.products.find { it.id == lines[i].pid }
                        if (prod != null) {
                            val basePrice = if (isSales) prod.price else prod.cost
                            lines[i] = lines[i].copy(price = Formatters.r2(basePrice / r).toString())
                        }
                    }
                }, modifier = Modifier.weight(1f))
                if (cur != db.base) {
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text("سعر الصرف (1=${repo.proSym(db, db.base)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("الأصناف", fontWeight = FontWeight.Bold)
            lines.forEachIndexed { idx, line ->
                val prod = db.products.find { it.id == line.pid }
                val q = Formatters.parseNum(line.qty)
                val pr = Formatters.parseNum(line.price)
                MussCard {
                    ProDropdownField("الصنف", prodOptions, line.pid, { pid ->
                        val p = db.products.find { it.id == pid }
                        val defaultPr = if (p != null) {
                            val bp = if (isSales) p.price else p.cost
                            Formatters.r2(bp / effRate()).toString()
                        } else "0"
                        lines[idx] = line.copy(pid = pid, price = defaultPr)
                    })
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = line.qty,
                            onValueChange = { lines[idx] = line.copy(qty = it) },
                            label = { Text("الكمية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = line.price,
                            onValueChange = { lines[idx] = line.copy(price = it) },
                            label = { Text(if (isSales) "سعر البيع" else "سعر الشراء") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Formatters.fmt(q * pr), fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                if (lines.size > 1) lines.removeAt(idx)
                                else lines[idx] = DraftInvoiceLine()
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "حذف السطر")
                            }
                        }
                    }
                    if (isSales && prod != null && q > repo.proStock(db, prod.id)) {
                        Text(
                            "المتوفر في المخزون: ${Formatters.fmtQ(repo.proStock(db, prod.id))}",
                            color = MussColors.WarnLight,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            OutlinedButton(onClick = { lines.add(DraftInvoiceLine()) }) { Text("+ إضافة صنف") }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = discStr,
                    onValueChange = { discStr = it },
                    label = { Text("خصم") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Checkbox(checked = vatOn, onCheckedChange = { vatOn = it })
                    Text("ضريبة ${Formatters.fmt(db.biz.vatRate)}%")
                }
            }

            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    KvRow("المجموع", Formatters.moneyText(totals.sub, sym))
                    KvRow("الخصم", Formatters.moneyText(totals.disc, sym))
                    KvRow("الضريبة", Formatters.moneyText(totals.vat, sym))
                    KvRow("الإجمالي", Formatters.moneyText(totals.total, sym), bold = true)
                    if (cur != db.base) {
                        Text(
                            "بالريال اليمني ≈ ${Formatters.moneyText(totals.total * effRate(), repo.proSym(db, db.base))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(if (isSales) "التحصيل" else "الدفع", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = payStr,
                    onValueChange = { payStr = it },
                    label = { Text(if (isSales) "المبلغ المحصّل الآن" else "المبلغ المدفوع الآن") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                ProDropdownField("طريقة الدفع", listOf("cash" to "كاش", "transfer" to "تحويل"), method, { method = it }, modifier = Modifier.weight(1f))
            }
            TextButton(onClick = { payStr = totals.total.toString() }) {
                Text(if (isSales) "تحصيل المبلغ كامل" else "دفع المبلغ كامل")
            }
            if (method == "transfer") {
                OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("رقم الحوالة أو المرجع (اختياري)") }, modifier = Modifier.fillMaxWidth())
            }
            ProDropdownField(if (isSales) "إلى حساب" else "من حساب", accOptions, accId, { accId = it })
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())

            Button(
                onClick = {
                    val validLines = lines.mapNotNull { l ->
                        val q = Formatters.parseNum(l.qty)
                        val p = Formatters.parseNum(l.price)
                        if (l.pid.isNotBlank() && q > 0) Triple(l.pid, q, p) else null
                    }
                    if (validLines.isEmpty()) {
                        showToast(context, "أضف صنفاً واحداً على الأقل بكمية أكبر من صفر")
                        return@Button
                    }
                    val r = effRate()
                    if (r <= 0) {
                        showToast(context, "أدخل سعر الصرف")
                        return@Button
                    }
                    val inv = repo.proAddInvoice(
                        kind = kind,
                        date = date,
                        existingCid = cid,
                        newPartyName = newPartyName,
                        cur = cur,
                        rate = r,
                        linesInput = validLines,
                        disc = Formatters.parseNum(discStr),
                        vatOn = vatOn,
                        payNow = Formatters.parseNum(payStr),
                        accId = accId,
                        method = method,
                        ref = ref,
                        note = note
                    )
                    showToast(context, "تم حفظ ${inv.no}")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("حفظ الفاتورة", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProInvoiceDetailSheet(
    repo: MussRepository,
    db: ProDatabase,
    kind: String,
    docId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val doc = (if (kind == "sales") db.sales else db.purchases).find { it.id == docId } ?: run {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val isSales = kind == "sales"
    val sym = repo.proSym(db, doc.cur)
    val paidAmt = repo.proPaid(doc)
    val remAmt = repo.proRemaining(doc)

    var payAmt by remember(doc.id, remAmt) { mutableStateOf(remAmt.toString()) }
    var payMethod by remember { mutableStateOf("cash") }
    var payRef by remember { mutableStateOf("") }
    var payAcc by remember { mutableStateOf(db.accounts.firstOrNull()?.id ?: "") }
    var payDate by remember { mutableStateOf(Formatters.todayIso()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(doc.no, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${Formatters.dshow(doc.date)} · ${repo.proPartyName(db, doc, kind)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    if (remAmt <= 0.004) "مدفوعة" else if (paidAmt > 0) "جزئي" else "غير مدفوعة",
                    if (remAmt <= 0.004) PillTone.GOOD else if (paidAmt > 0) PillTone.WARN else PillTone.BAD
                )
            }
            if (doc.cur != db.base) {
                Text(
                    "سعر الصرف وقت الفاتورة: 1 $sym = ${Formatters.fmt(doc.rate)} ${repo.proSym(db, db.base)} · الإجمالي ≈ ${Formatters.moneyText(doc.total * doc.rate, repo.proSym(db, db.base))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text("الأصناف", fontWeight = FontWeight.Bold)
            doc.lines.forEach { l ->
                val name = db.products.find { it.id == l.pid }?.name ?: "صنف محذوف"
                val pr = l.price ?: l.cost ?: 0.0
                KvRow("$name (${Formatters.fmtQ(l.qty)} × ${Formatters.fmt(pr)})", Formatters.moneyText(l.qty * pr, sym))
            }

            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    KvRow("المجموع", Formatters.moneyText(doc.sub, sym))
                    if (doc.disc > 0) KvRow("الخصم", Formatters.moneyText(doc.disc, sym))
                    KvRow("الضريبة", Formatters.moneyText(doc.vat, sym))
                    KvRow("الإجمالي", Formatters.moneyText(doc.total, sym), bold = true)
                    KvRow(if (isSales) "المحصّل" else "المدفوع", Formatters.moneyText(paidAmt, sym), valueColor = MussColors.GoodLight)
                    KvRow("المتبقي", Formatters.moneyText(remAmt, sym), bold = true, valueColor = if (remAmt > 0.004) MussColors.BadLight else MaterialTheme.colorScheme.onSurface)
                }
            }

            if (doc.pays.isNotEmpty()) {
                Text("الدفعات", fontWeight = FontWeight.Bold)
                doc.pays.forEach { x ->
                    val m = if (x.method == "transfer") "تحويل" else "كاش"
                    val accName = db.accounts.find { it.id == x.acc }?.name ?: ""
                    val rPart = if (x.ref.isNotBlank()) " · ${x.ref}" else ""
                    KvRow("${Formatters.dshow(x.date)} · $m$rPart · $accName", Formatters.moneyText(x.amt, sym))
                }
            }
            if (doc.note.isNotBlank()) Text(doc.note, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (remAmt > 0.004) {
                HorizontalDivider()
                Text("${if (isSales) "تسجيل تحصيل" else "تسجيل دفعة"} ($sym)", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = payAmt, onValueChange = { payAmt = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    ProDropdownField("الطريقة", listOf("cash" to "كاش", "transfer" to "تحويل"), payMethod, { payMethod = it }, modifier = Modifier.weight(1f))
                }
                if (payMethod == "transfer") {
                    OutlinedTextField(value = payRef, onValueChange = { payRef = it }, label = { Text("رقم الحوالة أو المرجع") }, modifier = Modifier.fillMaxWidth())
                }
                ProDropdownField("الحساب", db.accounts.map { it.id to "${it.name} · ${it.cur}" }, payAcc, { payAcc = it })
                DatePickerField("التاريخ", payDate, { payDate = it })
                Button(
                    onClick = {
                        val a = Formatters.parseNum(payAmt)
                        if (a <= 0) showToast(context, "أدخل مبلغاً صحيحاً")
                        else {
                            repo.proAddPayment(kind, doc.id, a, payAcc, payMethod, payDate, payRef)
                            showToast(context, "تم تسجيل الدفعة")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تسجيل") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val html = InvoicePrinter.buildProInvoiceHtml(db, kind, doc)
                        InvoicePrinter.printHtml(context, doc.no, html)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("طباعة / PDF")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val html = InvoicePrinter.buildProInvoiceHtml(db, kind, doc)
                            val f = File(context.cacheDir, "${doc.no}.html")
                            f.writeText(html, Charsets.UTF_8)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/html"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة"))
                        }.onFailure { showToast(context, "تعذرت المشاركة") }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("مشاركة HTML")
                }
            }

            TwoTapDeleteButton(
                label = "حذف الفاتورة",
                onConfirmed = {
                    repo.proDeleteInvoice(kind, doc.id)
                    showToast(context, "تم الحذف")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProProductDetailSheet(
    repo: MussRepository,
    db: ProDatabase,
    prodId: String,
    onDismiss: () -> Unit,
    onEdit: (ProProduct) -> Unit,
    onAdjust: (ProProduct) -> Unit
) {
    val context = LocalContext.current
    val p = db.products.find { it.id == prodId } ?: run { LaunchedEffect(Unit) { onDismiss() }; return }
    val s = repo.proStock(db, p.id)
    val baseSym = repo.proSym(db, db.base)
    val mv = repo.proProductMoves(db, p.id)
    val margin = if (p.price > 0) ((p.price - p.cost) / p.price * 100).roundToInt() else 0

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiBox("المتوفر", "${Formatters.fmtQ(s)} ${p.unit}", Modifier.weight(1f))
                KpiBox("قيمته بالتكلفة", Formatters.moneyText(maxOf(0.0, s) * p.cost, baseSym), Modifier.weight(1f))
            }
            MussCard {
                KvRow("سعر البيع", Formatters.moneyText(p.price, baseSym))
                KvRow("متوسط التكلفة", Formatters.moneyText(p.cost, baseSym))
                KvRow("هامش الربح", "$margin%")
                KvRow("حد إعادة الطلب", Formatters.fmtQ(p.min))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onDismiss(); onEdit(p) }, modifier = Modifier.weight(1f)) { Text("تعديل") }
                Button(onClick = { onDismiss(); onAdjust(p) }, modifier = Modifier.weight(1f)) { Text("جرد وتسوية") }
            }
            Text("حركة الصنف", fontWeight = FontWeight.Bold)
            if (mv.isEmpty()) Text("لا حركة بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else mv.take(25).forEach { x ->
                val dateLbl = if (x.date == "0000") "" else "${Formatters.dshow(x.date)} · "
                KvRow("$dateLbl${x.label}", "${if (x.q > 0) "+" else ""}${Formatters.fmtQ(x.q)}", valueColor = if (x.q < 0) MussColors.BadLight else MussColors.GoodLight)
            }
            TwoTapDeleteButton(
                label = "حذف الصنف",
                onConfirmed = {
                    if (!repo.proDeleteProduct(p.id)) showToast(context, "لا يمكن حذف صنف عليه فواتير")
                    else {
                        showToast(context, "تم الحذف")
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProProductFormSheet(
    repo: MussRepository,
    existing: ProProduct?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var unit by remember { mutableStateOf(existing?.unit ?: "قطعة") }
    var cost by remember { mutableStateOf(existing?.cost?.toString() ?: "") }
    var price by remember { mutableStateOf(existing?.price?.toString() ?: "") }
    var openQty by remember { mutableStateOf("0") }
    var minQty by remember { mutableStateOf(existing?.min?.toString() ?: "5") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing != null) "تعديل الصنف" else "صنف جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الصنف") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("الرمز (اختياري)") }, modifier = Modifier.weight(1f))
                ProDropdownField("الوحدة", PRO_UNITS.map { it to it }, unit, { unit = it }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("سعر التكلفة") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("سعر البيع") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing == null) {
                    OutlinedTextField(value = openQty, onValueChange = { openQty = it }, label = { Text("الكمية الحالية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = minQty, onValueChange = { minQty = it }, label = { Text("حد إعادة الطلب") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            }
            Button(
                onClick = {
                    if (name.isBlank()) { showToast(context, "اكتب اسم الصنف"); return@Button }
                    repo.proSaveProduct(existing?.id, name, sku, unit, Formatters.parseNum(cost), Formatters.parseNum(price), Formatters.parseNum(openQty), Formatters.parseNum(minQty))
                    showToast(context, "تم الحفظ")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProAdjustSheet(
    repo: MussRepository,
    db: ProDatabase,
    product: ProProduct,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val curStock = repo.proStock(db, product.id)
    var actual by remember { mutableStateOf(curStock.toString()) }
    var note by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("جرد وتسوية · ${product.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("الكمية في النظام: ${Formatters.fmtQ(curStock)} ${product.unit}. اكتب الكمية الفعلية بعد العد وسيسجل النظام الفرق.")
            OutlinedTextField(value = actual, onValueChange = { actual = it }, label = { Text("الكمية الفعلية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("سبب الفرق (تالف، فاقد، جرد دوري)") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val changed = repo.proAdjustStock(product.id, Formatters.parseNum(actual), note)
                    showToast(context, if (changed) "تم تسجيل الفرق" else "الكمية مطابقة")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("اعتماد") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProExpenseFormSheet(
    repo: MussRepository,
    db: ProDatabase,
    existing: ProExpense?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(existing?.date ?: Formatters.todayIso()) }
    var cat by remember { mutableStateOf(existing?.cat ?: PRO_EXP_CATS.first()) }
    var amt by remember { mutableStateOf(existing?.amt?.toString() ?: "") }
    var cur by remember { mutableStateOf(existing?.cur ?: db.base) }
    var accId by remember { mutableStateOf(existing?.acc ?: db.accounts.firstOrNull()?.id ?: "") }
    var method by remember { mutableStateOf(existing?.method ?: "cash") }
    var ref by remember { mutableStateOf(existing?.ref ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing != null) "تعديل المصروف" else "مصروف جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            DatePickerField("التاريخ", date, { date = it })
            ProDropdownField("البند", PRO_EXP_CATS.map { it to it }, cat, { cat = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                ProDropdownField("العملة", db.cur.map { it.code to "${it.name} (${it.sym})" }, cur, { cur = it }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProDropdownField("من حساب", db.accounts.map { it.id to "${it.name} · ${it.cur}" }, accId, { accId = it }, modifier = Modifier.weight(1f))
                ProDropdownField("الطريقة", listOf("cash" to "كاش", "transfer" to "تحويل"), method, { method = it }, modifier = Modifier.weight(1f))
            }
            if (method == "transfer") OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("رقم الحوالة أو المرجع") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val v = Formatters.parseNum(amt)
                    if (v <= 0) { showToast(context, "أدخل المبلغ"); return@Button }
                    repo.proSaveExpense(existing?.id, date, cat, v, cur, accId, method, ref, note)
                    showToast(context, "تم الحفظ")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
            if (existing != null) {
                TwoTapDeleteButton(
                    label = "حذف المصروف",
                    onConfirmed = {
                        repo.proDeleteExpense(existing.id)
                        showToast(context, "تم الحذف")
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProAccountFormSheet(repo: MussRepository, db: ProDatabase, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var cur by remember { mutableStateOf(db.base) }
    var open by remember { mutableStateOf("0") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("حساب جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الحساب") }, placeholder = { Text("مثال: محفظة، بنك الكريمي") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProDropdownField("العملة", db.cur.map { it.code to "${it.name} (${it.sym})" }, cur, { cur = it }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = open, onValueChange = { open = it }, label = { Text("الرصيد الافتتاحي") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            }
            Button(
                onClick = {
                    if (name.isBlank()) { showToast(context, "اكتب اسم الحساب"); return@Button }
                    repo.proAddAccount(name, cur, Formatters.parseNum(open))
                    showToast(context, "تمت إضافة الحساب")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("إضافة") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProTransferSheet(repo: MussRepository, db: ProDatabase, onDismiss: () -> Unit) {
    val context = LocalContext.current
    if (db.accounts.size < 2) {
        LaunchedEffect(Unit) { showToast(context, "تحتاج حسابين على الأقل"); onDismiss() }
        return
    }
    var fromId by remember { mutableStateOf(db.accounts[0].id) }
    var toId by remember { mutableStateOf(db.accounts[1].id) }
    var amt by remember { mutableStateOf("") }
    var toAmt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Formatters.todayIso()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("تحويل بين الحسابات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            ProDropdownField("من", db.accounts.map { it.id to "${it.name} · ${it.cur}" }, fromId, { fromId = it })
            ProDropdownField("إلى", db.accounts.map { it.id to "${it.name} · ${it.cur}" }, toId, { toId = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("المبلغ المحوَّل") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                DatePickerField("التاريخ", date, { date = it }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = toAmt, onValueChange = { toAmt = it }, label = { Text("المبلغ المستلم (اختياري؛ يُحسب تلقائياً)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    if (fromId == toId) { showToast(context, "اختر حسابين مختلفين"); return@Button }
                    val v = Formatters.parseNum(amt)
                    if (v <= 0) { showToast(context, "أدخل المبلغ"); return@Button }
                    val custom = toAmt.takeIf { it.isNotBlank() }?.let { Formatters.parseNum(it) }
                    repo.proTransfer(fromId, toId, v, custom, date)
                    showToast(context, "تم التحويل")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("تحويل") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProAccountMovesSheet(repo: MussRepository, db: ProDatabase, acc: ProAccount, onDismiss: () -> Unit) {
    val moves = repo.proAccountMoves(db, acc.id)
    val sym = repo.proSym(db, acc.cur)
    val bal = repo.proAccountBalance(db, acc.id)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(acc.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            KpiBox("الرصيد الحالي (${acc.cur})", Formatters.moneyText(bal, sym, acc.cur == "USD"), highlighted = true, modifier = Modifier.fillMaxWidth())
            Text("الحركات", fontWeight = FontWeight.Bold)
            if (moves.isEmpty()) Text("لا حركات.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else moves.take(60).forEach { m ->
                KvRow("${Formatters.dshow(m.date)} · ${m.label}", Formatters.moneyText(m.amt, sym, acc.cur == "USD"), valueColor = if (m.amt < 0) MussColors.BadLight else MussColors.GoodLight)
            }
            KvRow("رصيد افتتاحي", Formatters.moneyText(acc.open, sym, acc.cur == "USD"))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProContactFormSheet(repo: MussRepository, defaultType: String, existing: ProContact?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(existing?.type ?: defaultType) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (existing != null) "تعديل البيانات" else "إضافة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            ProDropdownField("النوع", listOf("c" to "عميل", "s" to "مورد"), type, { type = it })
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("الجوال") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    if (name.isBlank()) { showToast(context, "اكتب الاسم"); return@Button }
                    repo.proSaveContact(existing?.id, type, name, phone)
                    showToast(context, "تم الحفظ")
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProContactDetailSheet(
    repo: MussRepository,
    db: ProDatabase,
    contactId: String,
    onDismiss: () -> Unit,
    onEdit: (ProContact) -> Unit,
    onOpenDoc: (String, String) -> Unit
) {
    val context = LocalContext.current
    val c = db.contacts.find { it.id == contactId } ?: run { LaunchedEffect(Unit) { onDismiss() }; return }
    val kind = if (c.type == "c") "sales" else "purchases"
    val invs = (if (kind == "sales") db.sales else db.purchases).filter { it.cid == c.id }.sortedByDescending { it.date }
    val bal = repo.proContactBalance(db, c.id)
    val baseSym = repo.proSym(db, db.base)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiBox(if (c.type == "c") "مستحق لك" else "مستحق عليك", Formatters.moneyText(bal, baseSym), Modifier.weight(1f))
                KpiBox("الجوال", c.phone.ifBlank { "-" }, Modifier.weight(1f))
            }
            Text("الفواتير", fontWeight = FontWeight.Bold)
            if (invs.isEmpty()) Text("لا فواتير.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else invs.take(40).forEach { d ->
                ProDocRowCard(repo, db, kind, d) { onDismiss(); onOpenDoc(kind, d.id) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onDismiss(); onEdit(c) }, modifier = Modifier.weight(1f)) { Text("تعديل") }
                TwoTapDeleteButton(
                    label = "حذف",
                    onConfirmed = {
                        if (!repo.proDeleteContact(c.id)) showToast(context, "لا يمكن حذف جهة عليها فواتير")
                        else {
                            showToast(context, "تم الحذف")
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
