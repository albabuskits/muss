package com.muss.app.ui.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.ProDatabase
import com.muss.app.core.model.ProInvoice
import com.muss.app.core.model.ProProduct
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.theme.MussColors

@Composable
fun ProHomeTab(
    repo: MussRepository,
    db: ProDatabase,
    onNewDoc: (String) -> Unit,
    onNewExpense: () -> Unit,
    onNewProd: () -> Unit,
    onOpenDoc: (String, String) -> Unit,
    onGoTab: (String) -> Unit
) {
    val m = remember(db) { repo.proReport(db, "month") }
    val cashAll = remember(db) { db.accounts.sumOf { repo.proAccountBalance(db, it.id) * repo.proRateOf(db, it.cur) } }
    val recv = remember(db) { db.sales.sumOf { repo.proRemaining(it) * it.rate } }
    val pay = remember(db) { db.purchases.sumOf { repo.proRemaining(it) * it.rate } }
    val low = remember(db) { db.products.filter { repo.proStock(db, it.id) <= it.min } }
    val ser = remember(db) { repo.proMonthSeries(db, 6) }
    val mx = remember(ser) { maxOf(1.0, ser.maxOfOrNull { maxOf(it.rev, it.exp) } ?: 1.0) }
    val baseSym = repo.proSym(db, db.base)
    val isUsd = db.base == "USD"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (db.demo) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MussColors.WarnSoftLight
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("هذي بيانات تجريبية لتجربة النظام.", color = MussColors.WarnLight, modifier = Modifier.weight(1f))
                    TwoTapDeleteButton("ابدأ ببياناتك", "اضغط للتأكيد", onConfirmed = { repo.proWipeEmpty() })
                }
            }
        }

        // Quick 4 buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile("بيع", Icons.AutoMirrored.Filled.ReceiptLong, Modifier.weight(1f)) { onNewDoc("sales") }
            QuickTile("شراء", Icons.Default.ShoppingCart, Modifier.weight(1f)) { onNewDoc("purchases") }
            QuickTile("مصروف", Icons.Default.Payments, Modifier.weight(1f), onNewExpense)
            QuickTile("صنف", Icons.Default.Inventory2, Modifier.weight(1f), onNewProd)
        }

        // 6 KPIs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiBox("صافي ربح هذا الشهر", Formatters.moneyText(m.net, baseSym, isUsd), Modifier.weight(1f), highlighted = true)
            KpiBox("مبيعات هذا الشهر", Formatters.moneyText(m.rev, baseSym, isUsd), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiBox("مصروفات هذا الشهر", Formatters.moneyText(m.exp, baseSym, isUsd), Modifier.weight(1f))
            KpiBox("رصيد الخزينة والبنك", Formatters.moneyText(cashAll, baseSym, isUsd), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiBox("مستحق لك", Formatters.moneyText(recv, baseSym, isUsd), Modifier.weight(1f), MussColors.GoodLight)
            KpiBox("مستحق عليك", Formatters.moneyText(pay, baseSym, isUsd), Modifier.weight(1f), MussColors.BadLight)
        }

        // 6-Month Chart
        MussCard {
            Text("المبيعات والمصروفات، آخر 6 أشهر", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                ser.forEach { pt ->
                    val h1 = (pt.rev / mx).toFloat().coerceIn(0.02f, 1f)
                    val h2 = (pt.exp / mx).toFloat().coerceIn(0.02f, 1f)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(Formatters.compact(pt.rev), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .fillMaxHeight(h1)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .width(12.dp)
                                    .fillMaxHeight(h2)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(MussColors.WarnLight.copy(alpha = 0.85f))
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(pt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendItem("مبيعات", MaterialTheme.colorScheme.primary)
                LegendItem("مصروفات", MussColors.WarnLight.copy(alpha = 0.85f))
            }
        }

        // Low stock alerts
        MussCard {
            Text("تنبيهات المخزون", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (low.isEmpty()) {
                Text("كل الأصناف فوق الحد الأدنى.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                low.take(6).forEach { p ->
                    val s = repo.proStock(db, p.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(p.name, modifier = Modifier.weight(1f))
                        Text(
                            "${Formatters.fmtQ(s)} ${p.unit}",
                            color = if (s <= 0) MussColors.BadLight else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }

        // Recent invoices
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("آخر الفواتير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = { onGoTab("sales") }) { Text("عرض الكل") }
        }
        val rec = remember(db) { db.sales.sortedWith(compareByDescending<ProInvoice> { it.date }.thenByDescending { it.no }).take(4) }
        if (rec.isEmpty()) {
            MussCard { Text("لا توجد فواتير بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            rec.forEach { d ->
                ProDocRowCard(repo, db, "sales", d) { onOpenDoc("sales", d.id) }
            }
        }
    }
}

@Composable
private fun QuickTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    MussCard(modifier = modifier, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ProDocRowCard(
    repo: MussRepository,
    db: ProDatabase,
    kind: String,
    doc: ProInvoice,
    onClick: () -> Unit
) {
    val rem = repo.proRemaining(doc)
    val paid = repo.proPaid(doc)
    val (pText, pTone) = when {
        rem <= 0.004 -> "مدفوعة" to PillTone.GOOD
        paid > 0 -> "جزئي" to PillTone.WARN
        else -> "غير مدفوعة" to PillTone.BAD
    }
    MussCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(repo.proPartyName(db, doc, kind), fontWeight = FontWeight.Bold)
                Text("${doc.no} · ${Formatters.dshow(doc.date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(Formatters.moneyText(doc.total, repo.proSym(db, doc.cur), doc.cur == "USD"), fontWeight = FontWeight.Bold)
                StatusPill(pText, pTone)
            }
        }
    }
}

@Composable
fun ProDocListTab(
    repo: MussRepository,
    db: ProDatabase,
    kind: String,
    onNewDoc: () -> Unit,
    onOpenDoc: (String) -> Unit
) {
    var filter by remember(kind) { mutableStateOf("all") }
    var query by remember(kind) { mutableStateOf("") }
    val isSales = kind == "sales"
    val list = if (isSales) db.sales else db.purchases
    val openTotal = remember(list) { list.sumOf { repo.proRemaining(it) * it.rate } }
    val baseSym = repo.proSym(db, db.base)

    val filtered = remember(list, filter, query, db.contacts) {
        val q = query.trim().lowercase()
        list.sortedWith(compareByDescending<ProInvoice> { it.date }.thenByDescending { it.no })
            .filter { d ->
                val rem = repo.proRemaining(d)
                val fltOk = filter == "all" || (filter == "open" && rem > 0.004) || (filter == "paid" && rem <= 0.004)
                val qOk = q.isEmpty() || "${d.no} ${repo.proPartyName(db, d, kind)}".lowercase().contains(q)
                fltOk && qOk
            }
            .take(150)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (isSales) "فواتير البيع" else "فواتير الشراء", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onNewDoc) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("فاتورة جديدة")
            }
        }

        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(if (isSales) "مستحق لك عند العملاء" else "مستحق عليك للموردين")
                Text(Formatters.moneyText(openTotal, baseSym, db.base == "USD"), fontWeight = FontWeight.Bold)
            }
        }

        FilterChipsRow(
            items = listOf("all" to "الكل", "open" to "غير مسددة", "paid" to "مسددة"),
            selectedKey = filter,
            onSelect = { filter = it }
        )

        SearchField(query, { query = it }, "بحث بالرقم أو الاسم")

        if (filtered.isEmpty()) {
            MussCard {
                Text(
                    if (list.isEmpty()) "لا توجد فواتير بعد. اضغط «فاتورة جديدة» للبدء." else "لا توجد نتائج مطابقة.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            filtered.forEach { d -> ProDocRowCard(repo, db, kind, d) { onOpenDoc(d.id) } }
        }
    }
}

@Composable
fun ProStockTab(
    repo: MussRepository,
    db: ProDatabase,
    onNewProd: () -> Unit,
    onOpenProd: (ProProduct) -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }

    val totalVal = remember(db) { db.products.sumOf { maxOf(0.0, repo.proStock(db, it.id)) * it.cost } }
    val lowCount = remember(db) { db.products.count { repo.proStock(db, it.id) <= it.min } }
    val baseSym = repo.proSym(db, db.base)

    val filtered = remember(db, filter, query) {
        val q = query.trim().lowercase()
        db.products.filter { p ->
            val s = repo.proStock(db, p.id)
            (filter == "all" || s <= p.min) && (q.isEmpty() || "${p.name} ${p.sku}".lowercase().contains(q))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("الأصناف", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onNewProd) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("صنف جديد")
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiBox("قيمة المخزون بالتكلفة", Formatters.moneyText(totalVal, baseSym, db.base == "USD"), Modifier.weight(1f))
            KpiBox("أصناف تحتاج طلب", "$lowCount من ${db.products.size}", Modifier.weight(1f), if (lowCount > 0) MussColors.BadLight else MaterialTheme.colorScheme.onSurface)
        }

        FilterChipsRow(
            items = listOf("all" to "الكل", "low" to "منخفض أو نافد"),
            selectedKey = filter,
            onSelect = { filter = it }
        )

        SearchField(query, { query = it }, "بحث باسم الصنف أو الرمز")

        if (filtered.isEmpty()) {
            MussCard {
                Text(
                    if (db.products.isEmpty()) "لا توجد أصناف. اضغط «صنف جديد»." else "لا توجد أصناف مطابقة.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            filtered.forEach { p ->
                val s = repo.proStock(db, p.id)
                MussCard(onClick = { onOpenProd(p) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            val skuPart = if (p.sku.isNotBlank()) "${p.sku} · " else ""
                            Text("${skuPart}بيع ${Formatters.moneyText(p.price, baseSym)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${Formatters.fmtQ(s)} ${p.unit}", fontWeight = FontWeight.Bold)
                            if (s <= 0) StatusPill("نفد", PillTone.BAD)
                            else if (s <= p.min) StatusPill("منخفض", PillTone.WARN)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProMoreMenuTab(
    onOpenRoute: (String) -> Unit,
    onOpenSyncScreen: () -> Unit
) {
    val items = listOf(
        Triple("expenses", "المصروفات", "إيجار، رواتب، فواتير"),
        Triple("accounts", "الحسابات", "الخزينة والبنك والتحويلات"),
        Triple("contacts", "العملاء والموردون", "الأرصدة وكشف الحساب"),
        Triple("reports", "التقارير", "الأرباح والضريبة والمخزون"),
        Triple("about", "عن المنشأة والدعم", "بيانات التواصل والدعم الفني"),
        Triple("settings", "الإعدادات", "الشعار والعنوان والعملات")
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (route, title, sub) ->
                    MussCard(modifier = Modifier.weight(1f), onClick = { onOpenRoute(route) }) {
                        Text(title, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        MussCard(onClick = onOpenSyncScreen) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("المزامنة التلقائية والاستيراد/التصدير", fontWeight = FontWeight.Bold)
                    Text("مزامنة SQLite مع ملف الجهاز وجدولة الأوقات", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
