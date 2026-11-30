package com.muss.app.ui.pro

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.muss.app.BuildConfig
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

val PRO_EXP_CATS = listOf(
    "إيجار", "رواتب", "كهرباء وماء", "اتصالات وإنترنت", "تسويق وإعلان",
    "نقل وشحن", "صيانة", "مستلزمات", "رسوم حكومية", "أخرى"
)

@Composable
fun ProExpensesView(
    repo: MussRepository,
    db: ProDatabase,
    onOpenExpForm: (ProExpense?) -> Unit
) {
    val m = remember(db) { repo.proReport(db, "month") }
    val cats = remember(m) { m.byCat.keys.sortedByDescending { m.byCat[it] ?: 0.0 } }
    val mx = maxOf(1.0, m.exp)
    val baseSym = repo.proSym(db, db.base)
    val arr = remember(db) { db.expenses.sortedByDescending { it.date }.take(80) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("المصروفات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = { onOpenExpForm(null) }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("مصروف جديد")
            }
        }

        MussCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("إجمالي هذا الشهر", fontWeight = FontWeight.Bold)
                Text(Formatters.moneyText(m.exp, baseSym), fontWeight = FontWeight.Bold)
            }
            cats.forEach { cat ->
                val v = m.byCat[cat] ?: 0.0
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat)
                    Text(Formatters.moneyText(v, baseSym))
                }
                Spacer(Modifier.height(3.dp))
                Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(modifier = Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
            }
        }

        if (arr.isEmpty()) {
            MussCard { Text("لا توجد مصروفات مسجلة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            arr.forEach { e ->
                val accName = db.accounts.find { it.id == e.acc }?.name ?: ""
                val methodName = if (e.method == "transfer") "تحويل" else "كاش"
                MussCard(onClick = { onOpenExpForm(e) }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(e.cat, fontWeight = FontWeight.Bold)
                            val notePart = if (e.note.isNotBlank()) " · ${e.note}" else ""
                            Text("${Formatters.dshow(e.date)} · $methodName · $accName$notePart", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(Formatters.moneyText(e.amt, repo.proSym(db, e.cur), e.cur == "USD"), color = MussColors.BadLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ProAccountsView(
    repo: MussRepository,
    db: ProDatabase,
    onNewAccount: () -> Unit,
    onNewTransfer: () -> Unit,
    onOpenMoves: (ProAccount) -> Unit
) {
    val tot = remember(db) { db.accounts.sumOf { repo.proAccountBalance(db, it.id) * repo.proRateOf(db, it.cur) } }
    val baseSym = repo.proSym(db, db.base)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("الحسابات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNewTransfer) { Text("تحويل") }
                Button(onClick = onNewAccount) { Text("+ حساب") }
            }
        }
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("إجمالي الأرصدة بالريال اليمني")
                Text(Formatters.moneyText(tot, baseSym), fontWeight = FontWeight.Bold)
            }
        }
        db.accounts.forEach { a ->
            val b = repo.proAccountBalance(db, a.id)
            val movesCount = repo.proAccountMoves(db, a.id).size
            MussCard(onClick = { onOpenMoves(a) }) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.Bold)
                        Text("$movesCount حركة · ${a.cur}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        Formatters.moneyText(b, repo.proSym(db, a.cur), a.cur == "USD"),
                        color = if (b < 0) MussColors.BadLight else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ProContactsView(
    repo: MussRepository,
    db: ProDatabase,
    onNewContact: (String) -> Unit,
    onOpenContact: (ProContact) -> Unit
) {
    var tab by remember { mutableStateOf("c") }
    val list = remember(db, tab) { db.contacts.filter { it.type == tab } }
    val baseSym = repo.proSym(db, db.base)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("العملاء والموردون", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = { onNewContact(tab) }) { Text("+ إضافة") }
        }
        FilterChipsRow(listOf("c" to "العملاء", "s" to "الموردون"), tab, { tab = it })
        if (list.isEmpty()) {
            MussCard { Text(if (tab == "c") "لا يوجد عملاء بعد." else "لا يوجد موردون بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            list.forEach { c ->
                val b = repo.proContactBalance(db, c.id)
                MussCard(onClick = { onOpenContact(c) }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            if (c.phone.isNotBlank()) Text(c.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (b > 0) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.moneyText(b, baseSym), color = if (tab == "c") MussColors.GoodLight else MussColors.BadLight, fontWeight = FontWeight.Bold)
                                Text(if (tab == "c") "مستحق لك" else "مستحق عليه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            Text("لا رصيد", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProReportsView(
    repo: MussRepository,
    db: ProDatabase
) {
    var period by remember { mutableStateOf("month") }
    val R = remember(db, period) { repo.proReport(db, period) }
    val baseSym = repo.proSym(db, db.base)
    val cats = remember(R) { R.byCat.keys.sortedByDescending { R.byCat[it] ?: 0.0 } }
    val tops = remember(R) { R.top.keys.sortedByDescending { R.top[it]?.rev ?: 0.0 }.take(6) }
    val recv = remember(db) { db.contacts.filter { it.type == "c" && repo.proContactBalance(db, it.id) > 0 }.sortedByDescending { repo.proContactBalance(db, it.id) }.take(5) }
    val payb = remember(db) { db.contacts.filter { it.type == "s" && repo.proContactBalance(db, it.id) > 0 }.sortedByDescending { repo.proContactBalance(db, it.id) }.take(5) }
    val invVal = remember(db) { db.products.sumOf { maxOf(0.0, repo.proStock(db, it.id)) * it.cost } }
    val margin = if (R.rev > 0) ((R.net / R.rev) * 100).roundToInt() else 0

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("التقارير", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        FilterChipsRow(
            items = listOf("month" to "هذا الشهر", "last" to "الشهر الماضي", "q" to "3 أشهر", "year" to "هذه السنة", "all" to "الكل"),
            selectedKey = period,
            onSelect = { period = it }
        )

        // Income Statement
        MussCard {
            Text("قائمة الدخل", fontWeight = FontWeight.Bold)
            KvRow("المبيعات (قبل الضريبة)", Formatters.moneyText(R.rev, baseSym))
            KvRow("تكلفة البضاعة المباعة", Formatters.moneyText(R.cogs, baseSym))
            KvRow("مجمل الربح", Formatters.moneyText(R.gross, baseSym), bold = true)
            KvRow("المصروفات", Formatters.moneyText(R.exp, baseSym))
            KvRow("صافي الربح", Formatters.moneyText(R.net, baseSym), bold = true, valueColor = if (R.net < 0) MussColors.BadLight else MussColors.GoodLight)
            Spacer(Modifier.height(4.dp))
            Text("هامش الربح الصافي $margin% · عدد الفواتير ${R.nS}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Expenses by category
        MussCard {
            Text("المصروفات حسب البند", fontWeight = FontWeight.Bold)
            if (cats.isEmpty()) Text("لا مصروفات في هذه الفترة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else cats.forEach { c ->
                val v = R.byCat[c] ?: 0.0
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c); Text(Formatters.moneyText(v, baseSym))
                }
                Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(modifier = Modifier.fillMaxWidth((v / maxOf(1.0, R.exp)).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
            }
        }

        // Payment Methods
        MussCard {
            Text("طرق الدفع (المحصّل من المبيعات)", fontWeight = FontWeight.Bold)
            KvRow("كاش", Formatters.moneyText(R.pmCash, baseSym))
            KvRow("تحويل", Formatters.moneyText(R.pmTransfer, baseSym))
        }

        // VAT
        MussCard {
            Text("ضريبة المبيعات (${Formatters.fmt(db.biz.vatRate)}%)", fontWeight = FontWeight.Bold)
            KvRow("ضريبة المبيعات", Formatters.moneyText(R.vatOut, baseSym))
            KvRow("ضريبة المشتريات", Formatters.moneyText(R.vatIn, baseSym))
            val netVat = R.vatOut - R.vatIn
            KvRow(if (netVat >= 0) "الصافي المستحق للضرائب" else "الصافي المسترد", Formatters.moneyText(abs(netVat), baseSym), bold = true)
            Text("ملخص تقريبي من فواتير النظام. راجع محاسبك قبل تقديم الإقرار.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Top Selling Products
        MussCard {
            Text("أكثر الأصناف مبيعاً", fontWeight = FontWeight.Bold)
            if (tops.isEmpty()) Text("لا مبيعات في هذه الفترة.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                tops.forEach { pid ->
                    val st = R.top[pid]!!
                    val name = db.products.find { it.id == pid }?.name ?: "محذوف"
                    KvRow("$name (${Formatters.fmtQ(st.qty)})", "بيع ${Formatters.fmt(st.rev)} · ربح ${Formatters.fmt(st.profit)}")
                }
            }
        }

        // Receivables & Payables
        MussCard {
            Text("الذمم المدينة والدائنة (الحالية)", fontWeight = FontWeight.Bold)
            Text("أكبر العملاء المدينين", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (recv.isEmpty()) Text("لا توجد مستحقات.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else recv.forEach { c -> KvRow(c.name, Formatters.moneyText(repo.proContactBalance(db, c.id), baseSym), valueColor = MussColors.GoodLight) }
            Spacer(Modifier.height(8.dp))
            Text("أكبر الموردين الدائنين", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (payb.isEmpty()) Text("لا توجد التزامات.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else payb.forEach { c -> KvRow(c.name, Formatters.moneyText(repo.proContactBalance(db, c.id), baseSym), valueColor = MussColors.BadLight) }
        }

        // Inventory Valuation
        MussCard {
            Text("تقييم المخزون", fontWeight = FontWeight.Bold)
            db.products.forEach { p ->
                val s = repo.proStock(db, p.id)
                val v = maxOf(0.0, s) * p.cost
                KvRow("${p.name} (${Formatters.fmtQ(s)} × ${Formatters.fmt(p.cost)})", Formatters.fmt(v))
            }
            KvRow("الإجمالي", Formatters.moneyText(invVal, baseSym), bold = true)
        }
    }
}

@Composable
fun ProAboutView(
    db: ProDatabase,
    onCheckUpdates: () -> Unit
) {
    val context = LocalContext.current
    val b = db.biz
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MussCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (b.logo.isNotBlank()) {
                    DataUrlImage(b.logo, b.name, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                }
                Column {
                    Text(b.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (b.vatNo.isNotBlank()) Text("الرقم الضريبي: ${b.vatNo}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (b.address.isNotBlank()) KvRow("العنوان", b.address)
            if (b.phone.isNotBlank()) KvRow("الهاتف", b.phone)
            if (b.wa.isNotBlank() || b.phone.isNotBlank()) {
                val wa = b.wa.ifBlank { b.phone }
                TextButton(onClick = { openWhatsApp(context, wa) }) { Text("تواصل واتساب: $wa") }
            }
            if (b.email.isNotBlank()) KvRow("البريد", b.email)
            if (b.web.isNotBlank()) KvRow("الموقع", b.web)
            if (b.address.isBlank() && b.phone.isBlank() && b.email.isBlank() && b.web.isBlank()) {
                Text("أضف الشعار والعنوان وأرقام التواصل من الإعدادات لتظهر هنا وفي الفواتير.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        MussCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("MUSS PRO · الإصدار v${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onCheckUpdates) { Text("فحص التحديثات") }
            }
        }
    }
}

@Composable
fun ProSettingsView(
    repo: MussRepository,
    db: ProDatabase,
    onOpenSyncScreen: () -> Unit,
    onChangeLicense: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(db.biz) { mutableStateOf(db.biz.name) }
    var vatNo by remember(db.biz) { mutableStateOf(db.biz.vatNo) }
    var vatRate by remember(db.biz) { mutableStateOf(db.biz.vatRate.toString()) }
    var address by remember(db.biz) { mutableStateOf(db.biz.address) }
    var phone by remember(db.biz) { mutableStateOf(db.biz.phone) }
    var wa by remember(db.biz) { mutableStateOf(db.biz.wa) }
    var email by remember(db.biz) { mutableStateOf(db.biz.email) }
    var web by remember(db.biz) { mutableStateOf(db.biz.web) }
    var foot by remember(db.biz) { mutableStateOf(db.biz.foot) }

    val rateInputs = remember(db.cur) {
        mutableStateMapOf<String, String>().apply {
            db.cur.filter { it.code != db.base }.forEach { put(it.code, it.rate.toString()) }
        }
    }
    var newCurCode by remember { mutableStateOf("") }
    var newCurSym by remember { mutableStateOf("") }
    var newCurName by remember { mutableStateOf("") }
    var newCurRate by remember { mutableStateOf("") }
    var restoreText by remember { mutableStateOf("") }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val dataUrl = encodeImageUriToDataUrl(context, uri, maxDimension = 320, pngFormat = true)
            if (dataUrl != null) {
                repo.proSaveBiz(db.biz.copy(logo = dataUrl))
                showToast(context, "تم حفظ الشعار")
            } else {
                showToast(context, "تعذر قراءة الصورة")
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MussCard {
            Text("الشعار", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (db.biz.logo.isNotBlank()) {
                DataUrlImage(db.biz.logo, "logo", modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { logoPicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("اختر صورة الشعار") }
                if (db.biz.logo.isNotBlank()) {
                    OutlinedButton(onClick = {
                        repo.proSaveBiz(db.biz.copy(logo = ""))
                        showToast(context, "تم حذف الشعار")
                    }) { Text("حذف الشعار") }
                }
            }
        }

        MussCard {
            Text("بيانات المنشأة", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المنشأة") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = vatNo, onValueChange = { vatNo = it }, label = { Text("الرقم الضريبي") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = vatRate, onValueChange = { vatRate = it }, label = { Text("نسبة ضريبة المبيعات %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = wa, onValueChange = { wa = it }, label = { Text("رقم واتساب") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("البريد الإلكتروني") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = web, onValueChange = { web = it }, label = { Text("الموقع أو الصفحة") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = foot, onValueChange = { foot = it }, label = { Text("ملاحظة أسفل الفاتورة") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    repo.proSaveBiz(
                        db.biz.copy(
                            name = name.trim().ifBlank { db.biz.name },
                            vatNo = vatNo.trim(),
                            vatRate = Formatters.parseNum(vatRate),
                            address = address.trim(),
                            phone = phone.trim(),
                            wa = wa.trim(),
                            email = email.trim(),
                            web = web.trim(),
                            foot = foot.trim()
                        )
                    )
                    showToast(context, "تم الحفظ")
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ") }
        }

        MussCard {
            Text("العملات وأسعار الصرف", fontWeight = FontWeight.Bold)
            Text("العملة الأساسية: ${repo.proSym(db, db.base)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            db.cur.filter { it.code != db.base }.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateInputs[c.code] ?: c.rate.toString(),
                        onValueChange = { rateInputs[c.code] = it },
                        label = { Text("1 ${c.name} (${c.code}) =") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        if (!repo.proDeleteCurrency(c.code)) showToast(context, "لا يمكن حذف عملة مستخدمة")
                        else showToast(context, "تم الحذف")
                    }) { Text("حذف") }
                }
                Spacer(Modifier.height(6.dp))
            }
            Button(
                onClick = {
                    val map = rateInputs.mapValues { Formatters.parseNum(it.value) }
                    repo.proSaveCurrencyRates(map)
                    showToast(context, "تم حفظ أسعار الصرف")
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("حفظ الأسعار") }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text("إضافة عملة", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = newCurCode, onValueChange = { newCurCode = it }, label = { Text("الرمز EN") }, placeholder = { Text("EUR") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = newCurSym, onValueChange = { newCurSym = it }, label = { Text("الرمز") }, placeholder = { Text("€") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = newCurName, onValueChange = { newCurName = it }, label = { Text("الاسم") }, placeholder = { Text("يورو") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = newCurRate, onValueChange = { newCurRate = it }, label = { Text("كم ${repo.proSym(db, db.base)} يساوي 1") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    val err = repo.proAddCurrency(newCurCode, newCurSym, newCurName, Formatters.parseNum(newCurRate))
                    if (err != null) showToast(context, err)
                    else {
                        newCurCode = ""; newCurSym = ""; newCurName = ""; newCurRate = ""
                        showToast(context, "تمت إضافة العملة")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("إضافة عملة") }
        }

        MussCard {
            Text("النسخ الاحتياطي والمزامنة", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Button(onClick = onOpenSyncScreen, modifier = Modifier.fillMaxWidth()) { Text("فتح إدارة المزامنة التلقائية والملفات") }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { copyText(context, repo.exportAllJson(), "تم نسخ النسخة الاحتياطية") }, modifier = Modifier.fillMaxWidth()) { Text("نسخ النسخة الاحتياطية") }
            OutlinedTextField(value = restoreText, onValueChange = { restoreText = it }, label = { Text("للاستعادة، الصق النسخة هنا") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                scope.launch {
                    val (_, msg) = repo.importBackupRaw(restoreText, "لصق MUSS PRO")
                    showToast(context, msg)
                    restoreText = ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("استعادة البيانات") }
        }

        MussCard {
            Text("إعادة الضبط والاشتراك", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TwoTapDeleteButton("تحميل بيانات تجريبية", "سيستبدل بياناتك، تأكيد", onConfirmed = {
                    repo.proLoadDemo(); showToast(context, "تم تحميل البيانات التجريبية")
                }, modifier = Modifier.weight(1f))
                TwoTapDeleteButton("مسح كل البيانات", "اضغط للتأكيد", onConfirmed = {
                    repo.proWipeEmpty(); showToast(context, "تم تجهيز نظام فارغ")
                }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onChangeLicense, modifier = Modifier.fillMaxWidth()) { Text("تغيير / تسجيل خروج كود الاشتراك") }
        }
    }
}

@Composable
fun KvRow(label: String, value: String, bold: Boolean = false, valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = valueColor)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}
