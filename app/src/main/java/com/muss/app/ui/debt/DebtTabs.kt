package com.muss.app.ui.debt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.DebtCash
import com.muss.app.core.model.DebtDatabase
import com.muss.app.core.model.DebtPerson
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch
import kotlin.math.abs

val DEBT_CASH_IN = listOf("مبيعات", "سداد دين", "أخرى")
val DEBT_CASH_OUT = listOf("مشتريات", "إيجار", "رواتب", "كهرباء وماء", "نقل", "أخرى")

private fun avatarColor(name: String): Color {
    var x = 0
    name.forEach { ch -> x = (x * 31 + ch.code) % 360 }
    return Color.hsv(x.toFloat(), 0.55f, 0.45f)
}

@Composable
fun DebtBookTab(
    repo: MussRepository,
    db: DebtDatabase,
    activeCur: String,
    onSelectCur: (String) -> Unit,
    onGoLate: () -> Unit,
    onOpenPerson: (DebtPerson) -> Unit,
    onNewPerson: () -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }

    val usedCurs = remember(db) { repo.debtUsedCurrencies(db) }
    val cur = if (activeCur in usedCurs) activeCur else db.cfg.cur
    val (toMe, byMe) = remember(db, cur) { repo.debtTotals(db, cur) }
    val lateCount = remember(db) { db.people.count { p -> repo.debtDueInfo(db, p.id)?.let { it.daysDiff < 0 } == true } }

    val filteredPeople = remember(db, cur, filter, query) {
        val q = query.trim().lowercase()
        db.people.filter { p ->
            val b = repo.debtBalance(db, p.id)
            val matchQ = q.isEmpty() || "${p.name} ${p.phone}".lowercase().contains(q)
            val matchF = when (filter) {
                "to" -> b.values.any { it > 0 }
                "ow" -> b.values.any { it < 0 }
                "late" -> repo.debtDueInfo(db, p.id)?.let { it.daysDiff < 0 } == true
                else -> true
            }
            matchQ && matchF
        }.sortedWith { a, b ->
            val ba = abs(repo.debtBalance(db, a.id)[cur] ?: 0.0)
            val bb = abs(repo.debtBalance(db, b.id)[cur] ?: 0.0)
            val cmp = bb.compareTo(ba)
            if (cmp != 0) cmp else repo.debtLastDate(db, b.id).compareTo(repo.debtLastDate(db, a.id))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 16.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiBox("لي عند الناس", repo.debtMoneyText(toMe, cur), Modifier.weight(1f), MussColors.GoodLight)
            KpiBox("علي للناس", repo.debtMoneyText(byMe, cur), Modifier.weight(1f), MussColors.BadLight)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val net = toMe - byMe
            Text(
                "الصافي: ${repo.debtMoneyText(net, cur)}",
                color = if (net >= 0) MussColors.GoodLight else MussColors.BadLight,
                fontWeight = FontWeight.Bold
            )
            Text("${db.people.size} شخص", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (lateCount > 0) {
            Surface(shape = RoundedCornerShape(12.dp), color = MussColors.BadSoftLight) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("⚠ $lateCount متأخر عن السداد", color = MussColors.BadLight, fontWeight = FontWeight.Bold)
                        Text("أرسل لهم تذكيراً بواتساب الآن", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = onGoLate) { Text("أرسل تذكيرات") }
                }
            }
        }

        if (usedCurs.size > 1) {
            FilterChipsRow(usedCurs.map { it to repo.debtCurrencySymbol(it) }, cur, onSelectCur)
        }

        if (db.people.isEmpty()) {
            MussCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("أهلاً بك في دفتر الديون", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("سجّل من أخذ منك بالأجل ومن أخذت منه، وتابع كل شيء في مكان واحد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("١. اضغط + شخص جديد واكتب اسمه ورقمه.\n٢. سجّل المبلغ: أعطيته أو أخذت منه.\n٣. أرسل تذكيراً بواتساب بضغطة زر.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onNewPerson, modifier = Modifier.fillMaxWidth()) { Text("+ إضافة أول شخص") }
                    OutlinedButton(onClick = { repo.debtLoadDemo() }, modifier = Modifier.fillMaxWidth()) { Text("جرّب ببيانات مثال") }
                }
            }
        } else {
            FilterChipsRow(
                listOf("all" to "الكل", "to" to "عليهم لي", "ow" to "علي لهم", "late" to "متأخر"),
                filter,
                { filter = it }
            )
            SearchField(query, { query = it }, "ابحث باسم الشخص أو رقمه")

            if (filteredPeople.isEmpty()) {
                MussCard { Text("لا نتائج.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                filteredPeople.forEach { p ->
                    val b = repo.debtBalance(db, p.id)
                    val ks = b.keys.sortedByDescending { abs(b[it] ?: 0.0) }
                    val ld = repo.debtLastDate(db, p.id)
                    val avColor = avatarColor(p.name)
                    MussCard(onClick = { onOpenPerson(p) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(avColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(p.name.take(1), fontWeight = FontWeight.Bold, color = avColor)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val supp = if (p.kind == "supp") "مورد · " else ""
                                val dtText = if (ld.isNotBlank()) "آخر حركة ${Formatters.dshow(ld)}" else "بدون حركات"
                                Text("$supp$dtText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (ks.isEmpty()) {
                                Text("مسدّد ✓", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                            } else {
                                val k0 = ks.first()
                                val v0 = b[k0] ?: 0.0
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        repo.debtMoneyText(abs(v0), k0),
                                        color = if (v0 > 0) MussColors.GoodLight else MussColors.BadLight,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val extra = if (ks.size > 1) " +${ks.size - 1}" else ""
                                    Text(
                                        (if (v0 > 0) "عليه لي" else "علي له") + extra,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DebtCashTab(
    repo: MussRepository,
    db: DebtDatabase,
    activeCur: String,
    onSelectCur: (String) -> Unit,
    onNewCash: (String) -> Unit,
    onEditCash: (DebtCash) -> Unit
) {
    var rangeKey by remember { mutableStateOf("day") }
    val usedCurs = remember(db) { repo.debtUsedCurrencies(db) }
    val cur = if (activeCur in usedCurs) activeCur else db.cfg.cur
    val range = remember(rangeKey) { repo.debtCashRange(rangeKey) }
    val (inAmt, outAmt) = remember(db, cur, range) { repo.debtCashSum(db, cur, range) }
    val list = remember(db, cur, range) {
        db.cash.filter { it.cur == cur && it.date >= range.first && it.date <= range.second }
            .sortedWith(compareByDescending<DebtCash> { it.date }.thenByDescending { it.t })
            .take(150)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("صندوق اليومية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("سجّل ما دخل وما خرج من الصندوق يومياً: مبيعات، مصروفات، إيجار، رواتب...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (usedCurs.size > 1) FilterChipsRow(usedCurs.map { it to repo.debtCurrencySymbol(it) }, cur, onSelectCur)
        FilterChipsRow(listOf("day" to "اليوم", "week" to "٧ أيام", "month" to "هذا الشهر", "all" to "الكل"), rangeKey, { rangeKey = it })

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiBox("داخل", repo.debtMoneyText(inAmt, cur), Modifier.weight(1f), MussColors.GoodLight)
            KpiBox("خارج", repo.debtMoneyText(outAmt, cur), Modifier.weight(1f), MussColors.BadLight)
            KpiBox("الصافي", repo.debtMoneyText(inAmt - outAmt, cur), Modifier.weight(1f), if (inAmt >= outAmt) MussColors.GoodLight else MussColors.BadLight)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { onNewCash("in") },
                colors = ButtonDefaults.buttonColors(containerColor = MussColors.GoodLight, contentColor = Color.White),
                modifier = Modifier.weight(1f)
            ) { Text("+ داخل", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { onNewCash("out") },
                colors = ButtonDefaults.buttonColors(containerColor = MussColors.BadLight, contentColor = Color.White),
                modifier = Modifier.weight(1f)
            ) { Text("− خارج", fontWeight = FontWeight.Bold) }
        }

        if (list.isEmpty()) {
            MussCard { Text("لا توجد حركات في هذه الفترة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            var lastDate = ""
            list.forEach { e ->
                if (e.date != lastDate) {
                    lastDate = e.date
                    Text(Formatters.dshow(e.date), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MussCard(onClick = { onEditCash(e) }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.cat.ifBlank { "أخرى" }, fontWeight = FontWeight.Bold)
                            if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            (if (e.type == "in") "+" else "−") + repo.debtMoneyText(e.amt, e.cur),
                            color = if (e.type == "in") MussColors.GoodLight else MussColors.BadLight,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DebtRemindersTab(
    repo: MussRepository,
    db: DebtDatabase
) {
    val context = LocalContext.current
    var tone by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf("late") }

    val list = remember(db, filter) {
        db.people.mapNotNull { p ->
            val b = repo.debtBalance(db, p.id)
            val posKeys = b.keys.filter { (b[it] ?: 0.0) > 0 }
            if (posKeys.isEmpty()) return@mapNotNull null
            val due = repo.debtDueInfo(db, p.id)
            if (filter == "late" && (due == null || due.daysDiff >= 0)) return@mapNotNull null
            Triple(p, b[posKeys.first()]!! to posKeys.first(), due)
        }.sortedBy { it.third?.daysDiff ?: 9999 }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("التذكيرات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("اختر نوع الرسالة، ثم اضغط «أرسل» بجانب كل شخص لفتح محادثة واتساب ومعها الرسالة جاهزة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilterChipsRow(listOf("0" to "ودّية", "1" to "رسمية", "2" to "أخيرة"), tone.toString(), { tone = it.toInt() })
        FilterChipsRow(listOf("late" to "المتأخرون", "all" to "كل من عليه دين"), filter, { filter = it })

        if (list.isEmpty()) {
            MussCard {
                Text(
                    if (filter == "late") "لا يوجد متأخرون. 🎉\nالديون التي لها «موعد سداد» تظهر هنا عند التأخر." else "لا يوجد أحد عليه دين لك.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            list.forEach { (p, amtCur, due) ->
                val statusText = when {
                    due == null -> "بدون موعد"
                    due.daysDiff < 0 -> "متأخر ${-due.daysDiff} يوم"
                    due.daysDiff == 0 -> "الاستحقاق اليوم"
                    else -> "بعد ${due.daysDiff} يوم"
                }
                val statusColor = when {
                    due != null && due.daysDiff < 0 -> MussColors.BadLight
                    due != null && due.daysDiff == 0 -> MussColors.WarnLight
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                MussCard {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold)
                            Text("$statusText · ${repo.debtMoneyText(amtCur.first, amtCur.second)}", style = MaterialTheme.typography.bodySmall, color = statusColor)
                            if (p.lastRem.isNotBlank()) Text("آخر تذكير ${Formatters.dshow(p.lastRem)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                val text = repo.debtReminderText(db, p, tone)
                                repo.debtMarkReminderSent(p.id)
                                openWhatsApp(context, p.phone, text)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White)
                        ) { Text("أرسل") }
                    }
                }
            }
        }
    }
}

@Composable
fun DebtReportsTab(
    repo: MussRepository,
    db: DebtDatabase,
    activeCur: String,
    onSelectCur: (String) -> Unit
) {
    var period by remember { mutableStateOf("month") }
    val usedCurs = remember(db) { repo.debtUsedCurrencies(db) }
    val cur = if (activeCur in usedCurs) activeCur else db.cfg.cur
    val range = remember(period) { repo.debtCashRange(period) }
    val (toMe, byMe) = remember(db, cur) { repo.debtTotals(db, cur) }
    val lateCount = remember(db) { db.people.count { p -> repo.debtDueInfo(db, p.id)?.let { it.daysDiff < 0 } == true } }

    var gave = 0.0
    var got = 0.0
    db.tx.forEach { t ->
        if (t.cur == cur && t.date >= range.first && t.date <= range.second) {
            if (t.dir == 1) gave += t.amt else got += t.amt
        }
    }
    val (cashIn, cashOut) = repo.debtCashSum(db, cur, range)
    val byCat = remember(db, cur, range) {
        val m = mutableMapOf<String, Double>()
        db.cash.filter { it.cur == cur && it.type == "out" && it.date >= range.first && it.date <= range.second }
            .forEach { m[it.cat.ifBlank { "أخرى" }] = (m[it.cat.ifBlank { "أخرى" }] ?: 0.0) + it.amt }
        m.entries.sortedByDescending { it.value }
    }
    val topDebtors = remember(db, cur) {
        db.people.mapNotNull { p -> (repo.debtBalance(db, p.id)[cur] ?: 0.0).takeIf { it > 0 }?.let { p to it } }
            .sortedByDescending { it.second }.take(5)
    }
    val topCreditors = remember(db, cur) {
        db.people.mapNotNull { p -> (repo.debtBalance(db, p.id)[cur] ?: 0.0).takeIf { it < 0 }?.let { p to -it } }
            .sortedByDescending { it.second }.take(5)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("التقارير", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (usedCurs.size > 1) FilterChipsRow(usedCurs.map { it to repo.debtCurrencySymbol(it) }, cur, onSelectCur)
        FilterChipsRow(listOf("week" to "٧ أيام", "month" to "هذا الشهر", "all" to "الكل"), period, { period = it })

        MussCard {
            Text("الديون الآن", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("لي عند الناس"); Text(repo.debtMoneyText(toMe, cur), color = MussColors.GoodLight, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("علي للناس"); Text(repo.debtMoneyText(byMe, cur), color = MussColors.BadLight, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("متأخرون عن السداد"); Text("$lateCount", color = if (lateCount > 0) MussColors.BadLight else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        }

        MussCard {
            Text("حركة الديون في الفترة", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("أعطيته (دين جديد)"); Text(repo.debtMoneyText(gave, cur), fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("أخذت منه (سداد واستلام)"); Text(repo.debtMoneyText(got, cur), fontWeight = FontWeight.Bold)
            }
        }

        MussCard {
            Text("الصندوق في الفترة", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("داخل"); Text(repo.debtMoneyText(cashIn, cur), color = MussColors.GoodLight, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("خارج"); Text(repo.debtMoneyText(cashOut, cur), color = MussColors.BadLight, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("الصافي"); Text(repo.debtMoneyText(cashIn - cashOut, cur), color = if (cashIn >= cashOut) MussColors.GoodLight else MussColors.BadLight, fontWeight = FontWeight.Bold)
            }
            if (byCat.isNotEmpty()) {
                val mx = maxOf(1.0, byCat.first().value)
                Spacer(Modifier.height(6.dp))
                Text("المصروفات حسب البند", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                byCat.forEach { (cat, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(cat); Text(repo.debtMoneyText(v, cur)) }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0.04f, 1f)).fillMaxHeight().background(MussColors.BadLight))
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        MussCard {
            Text("أكثر من عليه لك", fontWeight = FontWeight.Bold)
            if (topDebtors.isEmpty()) Text("لا يوجد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                val mx = maxOf(1.0, topDebtors.first().second)
                topDebtors.forEach { (p, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(p.name); Text(repo.debtMoneyText(v, cur), color = MussColors.GoodLight, fontWeight = FontWeight.Bold) }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0.04f, 1f)).fillMaxHeight().background(MussColors.GoodLight))
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        MussCard {
            Text("أكثر من لهم عندك", fontWeight = FontWeight.Bold)
            if (topCreditors.isEmpty()) Text("لا يوجد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                val mx = maxOf(1.0, topCreditors.first().second)
                topCreditors.forEach { (p, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(p.name); Text(repo.debtMoneyText(v, cur), color = MussColors.BadLight, fontWeight = FontWeight.Bold) }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0.04f, 1f)).fillMaxHeight().background(MussColors.BadLight))
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
fun DebtMoreTab(
    repo: MussRepository,
    db: DebtDatabase,
    onUnlockChanged: (Boolean) -> Unit,
    onOpenSyncScreen: () -> Unit,
    onChangeLicense: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shop by remember(db.cfg) { mutableStateOf(db.cfg.shop) }
    var cur by remember(db.cfg) { mutableStateOf(db.cfg.cur) }
    var m0 by remember(db.cfg) { mutableStateOf(db.cfg.msgs.getOrElse(0) { "" }) }
    var m1 by remember(db.cfg) { mutableStateOf(db.cfg.msgs.getOrElse(1) { "" }) }
    var m2 by remember(db.cfg) { mutableStateOf(db.cfg.msgs.getOrElse(2) { "" }) }
    var newPin by remember { mutableStateOf("") }
    var restoreText by remember { mutableStateOf("") }

    val faqs = remember {
        listOf(
            "ما معنى «أعطيته» و«أخذت منه»؟" to "«أعطيته»: بعت له بالأجل، أو سلّفته مبلغاً، أو دفعت عنه. فيصير عليه لك. «أخذت منه»: سدّد لك دفعة، أو أخذت منه بضاعة أو مبلغاً بالأجل. فيقل ما عليه لك أو يصير عليك له.",
            "كيف أسجل سداداً من العميل؟" to "افتح اسمه، واضغط «أخذت منه»، واكتب المبلغ الذي دفعه. يمكنه السداد على دفعات، والباقي يظهر تلقائياً.",
            "كيف أرسل تذكيراً؟" to "من تبويب «التذكيرات» ترى كل المتأخرين، وتضغط «أرسل» بجانب كل واحد، فتفتح محادثته ومعها رسالة جاهزة. وهناك ثلاثة أنواع: ودّية ورسمية وأخيرة، وتعدّل نصوصها من «المزيد». ويظهر لك تاريخ آخر تذكير حتى لا تكرر.",
            "ما فائدة الصندوق؟" to "تسجّل فيه ما دخل وما خرج يومياً (مبيعات، إيجار، رواتب...) فتعرف صافي يومك وشهرك، ويظهر في التقارير حسب البنود.",
            "ماذا أرى في التقارير؟" to "إجمالي ما لك وما عليك، وحركة الديون، وصافي الصندوق، وأكثر المدينين لك وأكثر من لهم عندك.",
            "هل أضع موعد سداد؟" to "نعم، اختياري. عند تسجيل «أعطيته» اكتب تاريخ الاستحقاق، وتجد الديون المتأخرة في تبويب «التذكيرات».",
            "كيف أرسل كشف حساب؟" to "افتح الشخص واضغط «كشف حساب». يرسل لك كل الحركات والمتبقي كنص جاهز لواتساب أو للطباعة PDF.",
            "أين تُحفظ بياناتي؟" to "على جوالك فقط، داخل قاعدة بيانات SQLite، ويمكنك مزامنتها تلقائياً مع ملف على ذاكرة الجهاز من قسم المزامنة والنسخ الاحتياطي."
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("الإعدادات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        MussCard {
            OutlinedTextField(value = shop, onValueChange = { shop = it }, label = { Text("اسم المحل أو الدفتر") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("العملة الأساسية", style = MaterialTheme.typography.labelMedium)
            FilterChipsRow(listOf("YER" to "ر.ي", "SAR" to "ر.س", "USD" to "$"), cur, { cur = it })
            Spacer(Modifier.height(8.dp))
            Text("رسائل التذكير: {الاسم} {المبلغ} {المحل} {الموعد} تُستبدل تلقائياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = m0, onValueChange = { m0 = it }, label = { Text("رسالة ودّية") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = m1, onValueChange = { m1 = it }, label = { Text("رسالة رسمية") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = m2, onValueChange = { m2 = it }, label = { Text("رسالة أخيرة") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val defs = com.muss.app.core.model.defaultDebtMsgs()
                    repo.debtSaveConfig(
                        db.cfg.copy(
                            shop = shop.trim(),
                            cur = cur,
                            msgs = listOf(m0.trim().ifBlank { defs[0] }, m1.trim().ifBlank { defs[1] }, m2.trim().ifBlank { defs[2] })
                        )
                    )
                    showToast(context, "تم الحفظ")
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
        }

        Text("القفل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        MussCard {
            Text("ضع رقماً سرياً حتى لا يفتح أحد الدفتر على جوالك.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            if (db.cfg.pin.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        repo.debtSaveConfig(db.cfg.copy(pin = ""))
                        onUnlockChanged(false)
                        showToast(context, "أُلغي القفل")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("إلغاء الرقم السري") }
            } else {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("رقم سري جديد (٤ أرقام أو أكثر)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (newPin.length < 4) { showToast(context, "اكتب 4 أرقام على الأقل."); return@Button }
                        repo.debtSaveConfig(db.cfg.copy(pin = newPin))
                        newPin = ""
                        showToast(context, "تم تفعيل القفل")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تفعيل القفل") }
            }
        }

        Text("النسخ الاحتياطي والمزامنة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        MussCard {
            Button(onClick = onOpenSyncScreen, modifier = Modifier.fillMaxWidth()) { Text("المزامنة التلقائية وملفات الجهاز") }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { copyText(context, repo.exportAllJson(), "تم نسخ النسخة الاحتياطية") }, modifier = Modifier.fillMaxWidth()) { Text("نسخ البيانات") }
            OutlinedTextField(value = restoreText, onValueChange = { restoreText = it }, label = { Text("ألصق النسخة هنا للاستعادة") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                scope.launch {
                    val (_, msg) = repo.importBackupRaw(restoreText, "لصق الديون")
                    showToast(context, msg)
                    restoreText = ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("استرجاع") }
            Spacer(Modifier.height(8.dp))
            TwoTapDeleteButton(
                label = "حذف كل البيانات",
                confirmLabel = "تأكيد: احذف كل شيء",
                onConfirmed = {
                    repo.debtWipeAll()
                    showToast(context, "تم حذف كل البيانات")
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onChangeLicense, modifier = Modifier.fillMaxWidth()) { Text("تغيير كود الاشتراك") }
        }

        Text("مساعدة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        faqs.forEach { (q, a) ->
            var open by remember { mutableStateOf(false) }
            MussCard(onClick = { open = !open }) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(q, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                }
                if (open) {
                    Spacer(Modifier.height(6.dp))
                    Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
