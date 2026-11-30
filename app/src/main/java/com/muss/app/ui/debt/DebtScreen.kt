package com.muss.app.ui.debt

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muss.app.BuildConfig
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.core.print.InvoicePrinter
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.pro.ProDropdownField
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtScreen(
    repo: MussRepository,
    db: DebtDatabase,
    licenseState: LicenseState,
    onBackToHub: () -> Unit,
    onOpenSyncScreen: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (licenseState.status == "UNCHECKED" || licenseState.status == "CHECKING") {
            repo.verifySavedLicense()
        }
    }

    if (licenseState.status != "OK") {
        LicenseGateDialogOrScreen(
            licenseState = licenseState,
            title = "دفتر ديون MUSS",
            onSubmitCode = { code, cb ->
                scope.launch {
                    val (ok, msg) = repo.submitAccessCode(code)
                    cb(ok, msg)
                }
            },
            onRetry = { scope.launch { repo.verifySavedLicense() } },
            onWhatsAppRequest = { openWhatsApp(context, BuildConfig.OWNER_WHATSAPP, "السلام عليكم، أريد الاشتراك في دفتر الديون") },
            onBackToHub = onBackToHub
        )
        return
    }

    var locked by remember(db.cfg.pin) { mutableStateOf(db.cfg.pin.isNotBlank()) }
    var tab by remember { mutableStateOf("book") }
    var activeCur by remember(db.cfg.cur) { mutableStateOf(db.cfg.cur) }

    // Sheet states
    var openPersonId by remember { mutableStateOf<String?>(null) }
    var personFormTarget by remember { mutableStateOf<Pair<Boolean, DebtPerson?>>(false to null) }
    var txFormTarget by remember { mutableStateOf<Triple<Boolean, Int, DebtTx?>>(Triple(false, 1, null)) }
    var cashFormTarget by remember { mutableStateOf<Triple<Boolean, String, DebtCash?>>(Triple(false, "in", null)) }
    var remSheetPerson by remember { mutableStateOf<DebtPerson?>(null) }
    var stmtSheetPerson by remember { mutableStateOf<DebtPerson?>(null) }

    if (locked && db.cfg.pin.isNotBlank()) {
        var pinInput by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf("") }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text("د", color = MaterialTheme.colorScheme.onPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(12.dp))
                Text("دفتر الديون", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    placeholder = { Text("الرقم السري") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontSize = 20.sp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (pinErr.isNotBlank()) Text(pinErr, color = MussColors.BadLight)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (pinInput == db.cfg.pin) locked = false
                        else pinErr = "الرقم غير صحيح."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("فتح") }
                TextButton(onClick = onBackToHub) { Text("العودة للقائمة الرئيسية") }
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackToHub) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = { Text(db.cfg.shop.ifBlank { "دفتر الديون" }, fontWeight = FontWeight.Bold) },
                actions = {
                    if (db.cfg.pin.isNotBlank()) {
                        IconButton(onClick = { locked = true }) {
                            Icon(Icons.Default.Lock, contentDescription = "قفل التطبيق")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (tab == "book") {
                ExtendedFloatingActionButton(
                    onClick = { personFormTarget = true to null },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("شخص جديد") }
                )
            }
        },
        bottomBar = {
            NavigationBar {
                val navs = listOf(
                    Triple("book", "الدفتر", Icons.AutoMirrored.Filled.MenuBook),
                    Triple("cash", "الصندوق", Icons.Default.AccountBalanceWallet),
                    Triple("due", "التذكيرات", Icons.Default.Alarm),
                    Triple("rep", "التقارير", Icons.Default.BarChart),
                    Triple("more", "المزيد", Icons.Default.Settings)
                )
                navs.forEach { (key, label, icon) ->
                    NavigationBarItem(
                        selected = tab == key,
                        onClick = { tab = key },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SubscriptionExpiryBanner(
                expIso = licenseState.exp,
                onRenewClick = { openWhatsApp(context, BuildConfig.OWNER_WHATSAPP, "السلام عليكم، أريد تجديد اشتراكي في دفتر الديون") }
            )
            Box(modifier = Modifier.weight(1f)) {
                when (tab) {
                    "book" -> DebtBookTab(
                        repo = repo, db = db, activeCur = activeCur,
                        onSelectCur = { activeCur = it },
                        onGoLate = { tab = "due" },
                        onOpenPerson = { openPersonId = it.id },
                        onNewPerson = { personFormTarget = true to null }
                    )
                    "cash" -> DebtCashTab(
                        repo = repo, db = db, activeCur = activeCur,
                        onSelectCur = { activeCur = it },
                        onNewCash = { t -> cashFormTarget = Triple(true, t, null) },
                        onEditCash = { c -> cashFormTarget = Triple(true, c.type, c) }
                    )
                    "due" -> DebtRemindersTab(repo, db)
                    "rep" -> DebtReportsTab(repo, db, activeCur) { activeCur = it }
                    "more" -> DebtMoreTab(repo, db, { locked = it }, onOpenSyncScreen) {
                        scope.launch { repo.clearLicense() }
                    }
                }
            }
        }
    }

    // Person Detail Sheet
    openPersonId?.let { pid ->
        val p = db.people.find { it.id == pid } ?: run { openPersonId = null; null }
        if (p != null) {
            val bal = repo.debtBalance(db, p.id)
            val txs = repo.debtBalance(db, p.id).let {
                db.tx.filter { it.pid == p.id }.sortedWith(compareByDescending<DebtTx> { it.date }.thenByDescending { it.t })
            }
            ModalBottomSheet(onDismissRequest = { openPersonId = null }) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (p.phone.isNotBlank()) Text(p.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (p.note.isNotBlank()) Text(p.note, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (bal.isEmpty()) {
                        Text("لا يوجد دين ✓", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        bal.forEach { (k, v) ->
                            Text(
                                "${repo.debtMoneyText(kotlin.math.abs(v), k)} (${if (v > 0) "عليه لك" else "عليك له"})",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (v > 0) MussColors.GoodLight else MussColors.BadLight
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { txFormTarget = Triple(true, 1, null) },
                            colors = ButtonDefaults.buttonColors(containerColor = MussColors.GoodLight, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("أعطيته") }
                        Button(
                            onClick = { txFormTarget = Triple(true, -1, null) },
                            colors = ButtonDefaults.buttonColors(containerColor = MussColors.BadLight, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("أخذت منه") }
                    }
                    Text("أعطيته: بعت له بالأجل أو سلّفته. أخذت منه: سدّد لك أو أخذت منه بالأجل.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (bal.values.any { it > 0 }) {
                            Button(
                                onClick = { remSheetPerson = p },
                                colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) { Text("تذكير بواتساب") }
                        }
                        OutlinedButton(onClick = { stmtSheetPerson = p }, modifier = Modifier.weight(1f)) { Text("كشف حساب") }
                    }

                    Text("الحركات", fontWeight = FontWeight.Bold)
                    if (txs.isEmpty()) Text("لا توجد حركات بعد. اضغط «أعطيته» أو «أخذت منه».", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else txs.forEach { t ->
                        val late = t.dir == 1 && t.due.isNotBlank() && Formatters.daysBetween(t.due) < 0 && (bal[t.cur] ?: 0.0) > 0
                        MussCard(onClick = { txFormTarget = Triple(true, t.dir, t) }) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (t.dir == 1) "أعطيته" else "أخذت منه", fontWeight = FontWeight.Bold)
                                        if (t.dir == 1 && t.due.isNotBlank()) {
                                            StatusPill((if (late) "متأخر · " else "استحقاق ") + Formatters.dshow(t.due), if (late) PillTone.BAD else PillTone.NEUTRAL)
                                        }
                                    }
                                    val mStr = if (t.method == "bank") " · تحويل" else ""
                                    val nStr = if (t.note.isNotBlank()) " · ${t.note}" else ""
                                    Text("${Formatters.dshow(t.date)}$mStr$nStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    (if (t.dir == 1) "+" else "−") + repo.debtMoneyText(t.amt, t.cur),
                                    color = if (t.dir == 1) MussColors.GoodLight else MussColors.BadLight,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { personFormTarget = true to p }, modifier = Modifier.weight(1f)) { Text("تعديل البيانات") }
                        TwoTapDeleteButton(
                            label = "حذف الشخص",
                            confirmLabel = "تأكيد حذف الشخص",
                            onConfirmed = {
                                repo.debtDeletePerson(p.id)
                                showToast(context, "تم حذف الشخص")
                                openPersonId = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Person Add / Edit Sheet
    if (personFormTarget.first) {
        val existing = personFormTarget.second
        var name by remember { mutableStateOf(existing?.name ?: "") }
        var phone by remember { mutableStateOf(existing?.phone ?: "") }
        var kind by remember { mutableStateOf(existing?.kind ?: "cust") }
        var note by remember { mutableStateOf(existing?.note ?: "") }
        var initAmt by remember { mutableStateOf("") }
        var initDir by remember { mutableStateOf("1") }
        var initCur by remember { mutableStateOf(db.cfg.cur) }

        ModalBottomSheet(onDismissRequest = { personFormTarget = false to null }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (existing != null) "تعديل البيانات" else "شخص جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الجوال (للواتساب)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                ProDropdownField("النوع", listOf("cust" to "عميل", "supp" to "مورد"), kind, { kind = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة (اختياري)") }, modifier = Modifier.fillMaxWidth())
                if (existing == null) {
                    Text("هل بينكم مبلغ الآن؟ اتركه فارغاً إن لم يكن.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = initAmt, onValueChange = { initAmt = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        ProDropdownField("النوع", listOf("1" to "أعطيته", "-1" to "أخذت منه"), initDir, { initDir = it }, modifier = Modifier.weight(1f))
                    }
                    FilterChipsRow(listOf("YER" to "ر.ي", "SAR" to "ر.س", "USD" to "$"), initCur, { initCur = it })
                }
                Button(
                    onClick = {
                        if (name.isBlank()) { showToast(context, "اكتب اسم الشخص."); return@Button }
                        val saved = repo.debtSavePerson(
                            existing?.id, name, phone, note, kind,
                            Formatters.parseNum(initAmt), initDir.toInt(), initCur
                        )
                        personFormTarget = false to null
                        openPersonId = saved.id
                        showToast(context, if (existing != null) "تم الحفظ" else "تمت الإضافة")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حفظ") }
            }
        }
    }

    // Transaction Add / Edit Sheet
    if (txFormTarget.first && openPersonId != null) {
        val pid = openPersonId!!
        val existing = txFormTarget.third
        val dir = existing?.dir ?: txFormTarget.second
        var amt by remember { mutableStateOf(existing?.amt?.toString() ?: "") }
        var cur by remember { mutableStateOf(existing?.cur ?: db.cfg.cur) }
        var note by remember { mutableStateOf(existing?.note ?: "") }
        var method by remember { mutableStateOf(existing?.method ?: "cash") }
        var date by remember { mutableStateOf(existing?.date ?: Formatters.todayIso()) }
        var due by remember { mutableStateOf(existing?.due ?: "") }

        ModalBottomSheet(onDismissRequest = { txFormTarget = Triple(false, 1, null) }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text((if (existing != null) "تعديل: " else "") + if (dir == 1) "أعطيته" else "أخذت منه", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                FilterChipsRow(listOf("YER" to "ر.ي", "SAR" to "ر.س", "USD" to "$"), cur, { cur = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة (اختياري)") }, modifier = Modifier.fillMaxWidth())
                FilterChipsRow(listOf("cash" to "نقداً", "bank" to "تحويل بنكي"), method, { method = it })
                DatePickerField("التاريخ", date, { date = it })
                if (dir == 1) DatePickerField("موعد السداد (اختياري)", due, { due = it })
                Button(
                    onClick = {
                        val v = Formatters.parseNum(amt)
                        if (v <= 0) { showToast(context, "اكتب المبلغ."); return@Button }
                        repo.debtSaveTx(existing?.id, pid, dir, v, cur, note, method, date, due)
                        txFormTarget = Triple(false, 1, null)
                        showToast(context, "تم الحفظ")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حفظ") }
                if (existing != null) {
                    TwoTapDeleteButton(
                        label = "حذف الحركة",
                        onConfirmed = {
                            repo.debtDeleteTx(existing.id)
                            txFormTarget = Triple(false, 1, null)
                            showToast(context, "تم الحذف")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // Reminder Sheet
    remSheetPerson?.let { p ->
        var tone by remember { mutableStateOf(0) }
        var msg by remember(p.id, tone) { mutableStateOf(repo.debtReminderText(db, p, tone)) }
        ModalBottomSheet(onDismissRequest = { remSheetPerson = null }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("تذكير · ${p.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                FilterChipsRow(listOf("0" to "ودّية", "1" to "رسمية", "2" to "أخيرة"), tone.toString(), { tone = it.toInt() })
                OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("نص الرسالة") }, minLines = 5, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copyText(context, msg) }, modifier = Modifier.weight(1f)) { Text("نسخ") }
                    Button(
                        onClick = {
                            repo.debtMarkReminderSent(p.id)
                            openWhatsApp(context, p.phone, msg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) { Text("إرسال بواتساب") }
                }
            }
        }
    }

    // Statement Sheet
    stmtSheetPerson?.let { p ->
        val stmtText = remember(db, p.id) { repo.debtStatementText(db, p) }
        ModalBottomSheet(onDismissRequest = { stmtSheetPerson = null }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("كشف حساب · ${p.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = stmtText, onValueChange = {}, readOnly = true, minLines = 8, maxLines = 12, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copyText(context, stmtText) }, modifier = Modifier.weight(1f)) { Text("نسخ") }
                    Button(
                        onClick = { openWhatsApp(context, p.phone, stmtText) },
                        colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) { Text("إرسال بواتساب") }
                }
                OutlinedButton(
                    onClick = {
                        val txs = db.tx.filter { it.pid == p.id }
                        val bal = repo.debtBalance(db, p.id)
                        val html = InvoicePrinter.buildDebtStatementHtml(db.cfg, p, txs, bal) { a, c -> repo.debtMoneyText(a, c) }
                        InvoicePrinter.printHtml(context, "كشف حساب - ${p.name}", html)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("طباعة / حفظ PDF") }
            }
        }
    }

    // Cash Form Sheet
    if (cashFormTarget.first) {
        val existing = cashFormTarget.third
        val type = existing?.type ?: cashFormTarget.second
        var amt by remember { mutableStateOf(existing?.amt?.toString() ?: "") }
        var cur by remember { mutableStateOf(existing?.cur ?: activeCur) }
        var cat by remember { mutableStateOf(existing?.cat ?: "") }
        var note by remember { mutableStateOf(existing?.note ?: "") }
        var date by remember { mutableStateOf(existing?.date ?: Formatters.todayIso()) }
        val cats = if (type == "in") DEBT_CASH_IN else DEBT_CASH_OUT

        ModalBottomSheet(onDismissRequest = { cashFormTarget = Triple(false, "in", null) }) {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text((if (existing != null) "تعديل: " else "") + if (type == "in") "مبلغ داخل" else "مبلغ خارج", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("المبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                FilterChipsRow(listOf("YER" to "ر.ي", "SAR" to "ر.س", "USD" to "$"), cur, { cur = it })
                Text("البند", style = MaterialTheme.typography.labelMedium)
                FilterChipsRow(cats.map { it to it }, cat, { cat = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة (اختياري)") }, modifier = Modifier.fillMaxWidth())
                DatePickerField("التاريخ", date, { date = it })
                Button(
                    onClick = {
                        val v = Formatters.parseNum(amt)
                        if (v <= 0) { showToast(context, "اكتب المبلغ."); return@Button }
                        repo.debtSaveCash(existing?.id, type, v, cur, cat, note, date)
                        cashFormTarget = Triple(false, "in", null)
                        showToast(context, "تم الحفظ")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (type == "in") MussColors.GoodLight else MussColors.BadLight, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حفظ") }
                if (existing != null) {
                    TwoTapDeleteButton(
                        label = "حذف الحركة",
                        onConfirmed = {
                            repo.debtDeleteCash(existing.id)
                            cashFormTarget = Triple(false, "in", null)
                            showToast(context, "تم الحذف")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
