package com.muss.app.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muss.app.core.crypto.MussHash
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.OwnerAuthState
import com.muss.app.core.model.Subscriber
import com.muss.app.core.network.FirebaseApi
import com.muss.app.core.network.FirebaseException
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch

private const val OWNER_APP_LINK = "https://github.com/albabuskits/muss/releases"

private val DURATIONS = listOf(
    "7d" to "تجربة ٧ أيام",
    "1m" to "شهر",
    "3m" to "٣ أشهر",
    "6m" to "٦ أشهر",
    "12m" to "سنة"
)

private fun endForDuration(key: String, fromIso: String): String = when (key) {
    "7d" -> Formatters.addDays(fromIso, 7)
    else -> Formatters.addMonths(fromIso, key.removeSuffix("m").toIntOrNull() ?: 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerAdminScreen(
    repo: MussRepository,
    ownerAuth: OwnerAuthState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var subs by remember { mutableStateOf<List<Subscriber>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf("") }
    var showAddSheet by remember { mutableStateOf(false) }
    var extendTarget by remember { mutableStateOf<Subscriber?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val isSignedIn = ownerAuth.refreshToken.isNotBlank()

    fun friendlyError(e: Throwable): String {
        val msg = e.message ?: ""
        return when {
            msg == "NO_AUTH" -> "سجّل الدخول من جديد"
            (e is FirebaseException && e.statusCode == 403) || msg.contains("PERMISSION", ignoreCase = true) ->
                "لا توجد صلاحية. تحقق من قواعد Firestore ومن بريد المالك"
            msg.contains("INVALID", ignoreCase = true) || msg.contains("EMAIL", ignoreCase = true) ||
                msg.contains("PASSWORD", ignoreCase = true) || msg.contains("CREDENTIAL", ignoreCase = true) ->
                "البريد أو كلمة المرور غير صحيحة."
            else -> "تعذّر الاتصال: $msg"
        }
    }

    fun reloadSubs() {
        if (!isSignedIn) return
        busy = true
        scope.launch {
            runCatching { FirebaseApi.loadSubscribers(ownerAuth) }
                .onSuccess { (freshAuth, list) ->
                    repo.saveOwnerAuth(freshAuth)
                    subs = list
                    authError = ""
                }
                .onFailure { e ->
                    val errText = friendlyError(e)
                    showToast(context, errText)
                    if (e.message == "NO_AUTH") {
                        repo.clearOwnerAuth()
                        authError = errText
                    }
                }
            busy = false
        }
    }

    LaunchedEffect(ownerAuth.refreshToken) {
        if (isSignedIn) reloadSubs()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = { Text("لوحة مالك الدفتر", fontWeight = FontWeight.Bold) },
                actions = {
                    if (isSignedIn) {
                        IconButton(onClick = { reloadSubs() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                        }
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "الإعدادات")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (isSignedIn) {
                ExtendedFloatingActionButton(
                    onClick = { showAddSheet = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("مشترك جديد") }
                )
            }
        }
    ) { padding ->
        if (!isSignedIn) {
            var email by remember(ownerAuth.email) { mutableStateOf(ownerAuth.email) }
            var password by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("م", color = MaterialTheme.colorScheme.onPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("دخول المالك", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("البريد") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("كلمة المرور") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (authError.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(authError, color = MussColors.BadLight, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val em = email.trim()
                        if (em.isBlank() || password.isBlank()) {
                            authError = "اكتب البريد وكلمة المرور."
                            return@Button
                        }
                        busy = true
                        authError = ""
                        scope.launch {
                            runCatching { FirebaseApi.signInOwner(em, password) }
                                .onSuccess { newAuth ->
                                    repo.saveOwnerAuth(newAuth)
                                    val (freshAuth, list) = FirebaseApi.loadSubscribers(newAuth)
                                    repo.saveOwnerAuth(freshAuth)
                                    subs = list
                                }
                                .onFailure { e ->
                                    authError = friendlyError(e)
                                }
                            busy = false
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("دخول", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            val activeCount = subs.count { it.active && Formatters.daysBetween(it.exp) >= 0 }
            val soonCount = subs.count { it.active && Formatters.daysBetween(it.exp) in 0..7 }
            val endedCount = subs.count { !it.active || Formatters.daysBetween(it.exp) < 0 }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    if (busy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiBox("نشطون", activeCount.toString(), Modifier.weight(1f), MussColors.GoodLight)
                        KpiBox("ينتهون قريباً", soonCount.toString(), Modifier.weight(1f), MussColors.WarnLight)
                        KpiBox("منتهون/موقوفون", endedCount.toString(), Modifier.weight(1f), MussColors.BadLight)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("المشتركون (${subs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                if (subs.isEmpty() && !busy) {
                    item {
                        MussCard {
                            Text(
                                "لا يوجد مشتركون بعد.\nاضغط «+ مشترك جديد». أضف نفسك أولاً بمدة سنة لتجرّب الدفتر بكودك.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(subs, key = { it.id }) { x ->
                    val dLeft = Formatters.daysBetween(x.exp)
                    val (stText, stTone) = when {
                        !x.active -> "موقوف" to PillTone.BAD
                        dLeft < 0 -> "منتهي منذ ${-dLeft} يوم" to PillTone.BAD
                        dLeft == 0 -> "ينتهي اليوم" to PillTone.WARN
                        dLeft <= 7 -> "ينتهي بعد $dLeft يوم" to PillTone.WARN
                        else -> "نشط · حتى ${Formatters.dshow(x.exp)}" to PillTone.GOOD
                    }

                    MussCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(x.name, fontWeight = FontWeight.Bold)
                                val metaLine = listOf(x.phone, x.note).filter { it.isNotBlank() }.joinToString(" · ")
                                if (metaLine.isNotBlank()) {
                                    Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusPill(stText, stTone)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { copyText(context, x.code, "تم نسخ الكود") }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(x.code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Icon(Icons.Default.ContentCopy, contentDescription = "نسخ", modifier = Modifier.size(16.dp))
                                }
                            }
                            Text("اضغط الكود لنسخه", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val welcome = "أهلاً ${x.name}،\nهذا رابط تحميل تطبيق MUSS:\n$OWNER_APP_LINK\n\nكود الاشتراك: ${x.code}\nصالح حتى: ${Formatters.dshow(x.exp)}\n\nافتح التطبيق واكتب الكود للدخول."
                                    openWhatsApp(context, x.phone, welcome)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("إرسال الكود") }

                            if (stTone != PillTone.GOOD && x.active) {
                                OutlinedButton(onClick = {
                                    val remind = "أهلاً ${x.name}، اشتراكك في دفتر الديون ${if (dLeft < 0) "انتهى" else "ينتهي"} بتاريخ ${Formatters.dshow(x.exp)}. للتجديد تواصل معنا."
                                    openWhatsApp(context, x.phone, remind)
                                }) { Text("تذكير بالتجديد") }
                            }

                            OutlinedButton(onClick = { extendTarget = x }) { Text("تمديد") }

                            OutlinedButton(onClick = {
                                val updated = x.copy(active = !x.active)
                                busy = true
                                scope.launch {
                                    runCatching {
                                        val auth2 = FirebaseApi.putSubscriber(ownerAuth, updated)
                                        repo.saveOwnerAuth(auth2)
                                        val (auth3, list) = FirebaseApi.loadSubscribers(auth2)
                                        repo.saveOwnerAuth(auth3)
                                        subs = list
                                        showToast(context, if (updated.active) "تم التفعيل" else "تم الإيقاف فوراً")
                                    }.onFailure { showToast(context, friendlyError(it)) }
                                    busy = false
                                }
                            }) { Text(if (x.active) "إيقاف" else "تفعيل") }

                            TwoTapDeleteButton(
                                label = "حذف",
                                confirmLabel = "تأكيد الحذف",
                                onConfirmed = {
                                    busy = true
                                    scope.launch {
                                        runCatching {
                                            val auth2 = FirebaseApi.deleteSubscriber(ownerAuth, x.id)
                                            repo.saveOwnerAuth(auth2)
                                            val (auth3, list) = FirebaseApi.loadSubscribers(auth2)
                                            repo.saveOwnerAuth(auth3)
                                            subs = list
                                            showToast(context, "تم الحذف")
                                        }.onFailure { showToast(context, friendlyError(it)) }
                                        busy = false
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var dur by remember { mutableStateOf("1m") }
        var err by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("مشترك جديد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, placeholder = { Text("مثال: بقالة النور") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الواتساب (لإرسال الكود)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                Text("مدة الاشتراك", style = MaterialTheme.typography.labelMedium)
                FilterChipsRow(DURATIONS, dur, { dur = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة (اختياري)") }, modifier = Modifier.fillMaxWidth())
                if (err.isNotBlank()) Text(err, color = MussColors.BadLight)
                Button(
                    onClick = {
                        val n = name.trim()
                        if (n.isBlank()) { err = "اكتب اسم المشترك."; return@Button }
                        var code: String
                        do {
                            code = (100000 + (Math.random() * 900000).toInt()).toString()
                        } while (subs.any { it.code == code })
                        val sub = Subscriber(
                            id = MussHash.hashAccessCode(code),
                            name = n,
                            phone = phone.trim(),
                            note = note.trim(),
                            code = code,
                            exp = endForDuration(dur, Formatters.todayIso()),
                            active = true,
                            created = System.currentTimeMillis()
                        )
                        showAddSheet = false
                        busy = true
                        scope.launch {
                            runCatching {
                                val auth2 = FirebaseApi.putSubscriber(ownerAuth, sub)
                                repo.saveOwnerAuth(auth2)
                                val (auth3, list) = FirebaseApi.loadSubscribers(auth2)
                                repo.saveOwnerAuth(auth3)
                                subs = list
                                showToast(context, "تم إنشاء الكود وهو يعمل الآن")
                            }.onFailure { showToast(context, friendlyError(it)) }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("إنشاء الكود") }
            }
        }
    }

    extendTarget?.let { target ->
        var dur by remember { mutableStateOf("1m") }
        ModalBottomSheet(onDismissRequest = { extendTarget = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("تمديد · ${target.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "ينتهي الآن في ${Formatters.dshow(target.exp)}${if (Formatters.daysBetween(target.exp) < 0) " (منتهي)" else ""}. التمديد يبدأ من اليوم إن كان منتهياً، ومن تاريخ الانتهاء إن كان ساري.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChipsRow(DURATIONS, dur, { dur = it })
                Button(
                    onClick = {
                        val from = if (Formatters.daysBetween(target.exp) < 0) Formatters.todayIso() else target.exp
                        val updated = target.copy(exp = endForDuration(dur, from), active = true)
                        extendTarget = null
                        busy = true
                        scope.launch {
                            runCatching {
                                val auth2 = FirebaseApi.putSubscriber(ownerAuth, updated)
                                repo.saveOwnerAuth(auth2)
                                val (auth3, list) = FirebaseApi.loadSubscribers(auth2)
                                repo.saveOwnerAuth(auth3)
                                subs = list
                                showToast(context, "تم التمديد حتى ${Formatters.dshow(updated.exp)}")
                            }.onFailure { showToast(context, friendlyError(it)) }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تمديد") }
            }
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("الحساب", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("مسجّل الدخول: ${ownerAuth.email}")
                OutlinedButton(
                    onClick = {
                        showSettingsSheet = false
                        scope.launch {
                            repo.clearOwnerAuth()
                            subs = emptyList()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تسجيل الخروج") }
            }
        }
    }
}
