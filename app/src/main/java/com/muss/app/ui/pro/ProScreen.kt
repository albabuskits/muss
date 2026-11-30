package com.muss.app.ui.pro

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muss.app.BuildConfig
import com.muss.app.core.model.*
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import kotlinx.coroutines.launch

private val PRO_TITLES = mapOf(
    "home" to "الرئيسية",
    "sales" to "المبيعات",
    "purchases" to "المشتريات",
    "stock" to "المخزون",
    "more" to "المزيد",
    "expenses" to "المصروفات",
    "accounts" to "الحسابات",
    "contacts" to "العملاء والموردون",
    "reports" to "التقارير",
    "settings" to "الإعدادات",
    "about" to "عن المنشأة والدعم"
)

private val PRO_NAV_OF = mapOf(
    "home" to "home",
    "sales" to "sales",
    "purchases" to "purchases",
    "stock" to "stock",
    "more" to "more",
    "expenses" to "more",
    "accounts" to "more",
    "contacts" to "more",
    "reports" to "more",
    "settings" to "more",
    "about" to "more"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProScreen(
    repo: MussRepository,
    db: ProDatabase,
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
            title = "MUSS PRO",
            onSubmitCode = { code, cb ->
                scope.launch {
                    val (ok, msg) = repo.submitAccessCode(code)
                    cb(ok, msg)
                }
            },
            onRetry = { scope.launch { repo.verifySavedLicense() } },
            onWhatsAppRequest = { openWhatsApp(context, BuildConfig.OWNER_WHATSAPP, "السلام عليكم، أرغب بالاشتراك في MUSS PRO") },
            onBackToHub = onBackToHub
        )
        return
    }

    var route by remember { mutableStateOf("home") }

    // Sheet states
    var newDocKind by remember { mutableStateOf<String?>(null) }
    var openDocPair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var openProdId by remember { mutableStateOf<String?>(null) }
    var prodFormState by remember { mutableStateOf<Pair<Boolean, ProProduct?>>(false to null) }
    var adjustProd by remember { mutableStateOf<ProProduct?>(null) }
    var expFormState by remember { mutableStateOf<Pair<Boolean, ProExpense?>>(false to null) }
    var showNewAcc by remember { mutableStateOf(false) }
    var showTransfer by remember { mutableStateOf(false) }
    var accMovesTarget by remember { mutableStateOf<ProAccount?>(null) }
    var contactFormState by remember { mutableStateOf<Triple<Boolean, String, ProContact?>>(Triple(false, "c", null)) }
    var openContactId by remember { mutableStateOf<String?>(null) }

    val navRoute = PRO_NAV_OF[route] ?: "home"
    val isSubRoute = navRoute != route

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (isSubRoute) route = "more" else onBackToHub() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (db.biz.logo.isNotBlank()) {
                            DataUrlImage(db.biz.logo, "", modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                        }
                        Column {
                            Text(db.biz.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(PRO_TITLES[route] ?: "MUSS PRO", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                val navItems = listOf(
                    Triple("home", "الرئيسية", Icons.Default.Home),
                    Triple("sales", "المبيعات", Icons.AutoMirrored.Filled.ReceiptLong),
                    Triple("purchases", "المشتريات", Icons.Default.ShoppingCart),
                    Triple("stock", "المخزون", Icons.Default.Inventory2),
                    Triple("more", "المزيد", Icons.Default.Apps)
                )
                navItems.forEach { (key, label, icon) ->
                    NavigationBarItem(
                        selected = navRoute == key,
                        onClick = { route = key },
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
                onRenewClick = { openWhatsApp(context, BuildConfig.OWNER_WHATSAPP, "السلام عليكم، أرغب بتجديد اشتراك MUSS PRO") }
            )

            Box(modifier = Modifier.weight(1f)) {
                when (route) {
                    "home" -> ProHomeTab(
                        repo = repo,
                        db = db,
                        onNewDoc = { newDocKind = it },
                        onNewExpense = { expFormState = true to null },
                        onNewProd = { prodFormState = true to null },
                        onOpenDoc = { k, id -> openDocPair = k to id },
                        onGoTab = { route = it }
                    )
                    "sales" -> ProDocListTab(repo, db, "sales", { newDocKind = "sales" }, { openDocPair = "sales" to it })
                    "purchases" -> ProDocListTab(repo, db, "purchases", { newDocKind = "purchases" }, { openDocPair = "purchases" to it })
                    "stock" -> ProStockTab(repo, db, { prodFormState = true to null }, { openProdId = it.id })
                    "more" -> ProMoreMenuTab({ route = it }, onOpenSyncScreen)
                    "expenses" -> ProExpensesView(repo, db) { expFormState = true to it }
                    "accounts" -> ProAccountsView(repo, db, { showNewAcc = true }, { showTransfer = true }, { accMovesTarget = it })
                    "contacts" -> ProContactsView(repo, db, { t -> contactFormState = Triple(true, t, null) }, { openContactId = it.id })
                    "reports" -> ProReportsView(repo, db)
                    "about" -> ProAboutView(db) {
                        scope.launch {
                            val (rel, msg) = repo.checkForUpdates(manual = true)
                            if (rel == null && msg.isNotBlank()) showToast(context, msg)
                        }
                    }
                    "settings" -> ProSettingsView(repo, db, onOpenSyncScreen) {
                        scope.launch { repo.clearLicense() }
                    }
                }
            }
        }
    }

    // Bottom sheets
    newDocKind?.let { kind ->
        ProNewInvoiceSheet(repo, db, kind, onDismiss = { newDocKind = null }, onNeedProductFirst = { prodFormState = true to null })
    }
    openDocPair?.let { (k, id) ->
        ProInvoiceDetailSheet(repo, db, k, id, onDismiss = { openDocPair = null })
    }
    openProdId?.let { pid ->
        ProProductDetailSheet(
            repo = repo, db = db, prodId = pid,
            onDismiss = { openProdId = null },
            onEdit = { prodFormState = true to it },
            onAdjust = { adjustProd = it }
        )
    }
    if (prodFormState.first) {
        ProProductFormSheet(repo, prodFormState.second, onDismiss = { prodFormState = false to null })
    }
    adjustProd?.let { p ->
        ProAdjustSheet(repo, db, p, onDismiss = { adjustProd = null })
    }
    if (expFormState.first) {
        ProExpenseFormSheet(repo, db, expFormState.second, onDismiss = { expFormState = false to null })
    }
    if (showNewAcc) {
        ProAccountFormSheet(repo, db, onDismiss = { showNewAcc = false })
    }
    if (showTransfer) {
        ProTransferSheet(repo, db, onDismiss = { showTransfer = false })
    }
    accMovesTarget?.let { acc ->
        ProAccountMovesSheet(repo, db, acc, onDismiss = { accMovesTarget = null })
    }
    if (contactFormState.first) {
        ProContactFormSheet(repo, contactFormState.second, contactFormState.third, onDismiss = { contactFormState = Triple(false, "c", null) })
    }
    openContactId?.let { cid ->
        ProContactDetailSheet(
            repo = repo, db = db, contactId = cid,
            onDismiss = { openContactId = null },
            onEdit = { c -> contactFormState = Triple(true, c.type, c) },
            onOpenDoc = { k, did -> openDocPair = k to did }
        )
    }
}
