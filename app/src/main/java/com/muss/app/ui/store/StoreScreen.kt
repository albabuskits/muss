package com.muss.app.ui.store

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.*
import com.muss.app.ui.pro.ProDropdownField
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val STORE_CATS = listOf("ملابس رجالية", "ملابس نسائية", "ملابس أطفال", "أحذية", "أدوات منزلية", "أدوات وعدد")
private val TONE_NAMES = listOf("أزرق", "وردي", "ذهبي", "أخضر", "بنفسجي", "مرجاني")
private val TONE_COLORS = listOf(
    Color(0xFFDDE8FA), Color(0xFFFCE2EC), Color(0xFFFAEDD0),
    Color(0xFFD9F3E6), Color(0xFFEBE2FB), Color(0xFFFCE2DC)
)
private val TONE_ICONS = listOf(
    Icons.Default.Checkroom, Icons.Default.ShoppingBag, Icons.Default.ChildCare,
    Icons.Default.Hiking, Icons.Default.Kitchen, Icons.Default.Build
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    repo: MussRepository,
    db: StoreDatabase,
    onBackToHub: () -> Unit,
    onOpenSyncScreen: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cur by remember { mutableStateOf("YER") }
    var catFilter by remember { mutableStateOf(-1) }
    var searchQuery by remember { mutableStateOf("") }
    var sortKey by remember { mutableStateOf("new") }

    // 5 taps on brand opens admin (just like store.html!) + direct icon button
    var brandTaps by remember { mutableStateOf(0) }
    var lastTapMillis by remember { mutableStateOf(0L) }

    // Sheets
    var openProd by remember { mutableStateOf<StoreProduct?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var showAdmin by remember { mutableStateOf(false) }
    var adminAuthed by remember { mutableStateOf(false) }

    val cartCount = db.cart.sumOf { it.q }
    val filteredProducts = remember(db.products, catFilter, searchQuery, sortKey) {
        val q = searchQuery.trim().lowercase()
        db.products.filter { p ->
            val catOk = catFilter < 0 || p.cat == catFilter
            val catName = STORE_CATS.getOrElse(p.cat) { "" }
            val qOk = q.isEmpty() || "${p.name} ${p.desc} $catName".lowercase().contains(q)
            catOk && qOk
        }.let { list ->
            when (sortKey) {
                "low" -> list.sortedBy { it.price }
                "high" -> list.sortedByDescending { it.price }
                else -> list.sortedByDescending { it.t }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackToHub) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.clickable {
                            val now = System.currentTimeMillis()
                            brandTaps = if (now - lastTapMillis < 1500) brandTaps + 1 else 1
                            lastTapMillis = now
                            if (brandTaps >= 5) {
                                brandTaps = 0
                                showAdmin = true
                            }
                        }
                    ) {
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                val letter = db.cfg.name.replace("متجر", "").trim().ifBlank { db.cfg.name }.take(1)
                                Text(letter, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(db.cfg.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        cur = when (cur) { "YER" -> "SAR"; "SAR" -> "USD"; else -> "YER" }
                    }) {
                        Text(when (cur) { "SAR" -> "ر.س"; "USD" -> "$"; else -> "ر.ي" }, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { showAdmin = true }) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = "لوحة تحكم المتجر")
                    }
                    BadgedBox(
                        badge = {
                            if (cartCount > 0) Badge { Text("$cartCount") }
                        }
                    ) {
                        IconButton(onClick = { showCart = true }) {
                            Icon(Icons.Default.ShoppingCart, contentDescription = "السلة")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (Formatters.waNum(db.cfg.wa).isNotBlank()) {
                ExtendedFloatingActionButton(
                    onClick = { openWhatsApp(context, db.cfg.wa, "السلام عليكم، أريد الاستفسار عن منتجات ${db.cfg.name}") },
                    containerColor = MussColors.WhatsAppGreen,
                    contentColor = Color.White,
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
                    text = { Text("واتساب") }
                )
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 165.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 92.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(db.cfg.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (db.cfg.tag.isNotBlank()) Text(db.cfg.tag, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusPill("اطلب عبر واتساب", PillTone.GOOD)
                        StatusPill("الدفع بالتحويل البنكي", PillTone.NEUTRAL)
                    }
                    SearchField(searchQuery, { searchQuery = it }, "ابحث عن منتج…")
                    FilterChipsRow(
                        listOf("-1" to "الكل") + STORE_CATS.mapIndexed { idx, name -> idx.toString() to name },
                        catFilter.toString(),
                        { catFilter = it.toInt() }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${filteredProducts.size} منتج", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilterChipsRow(
                            listOf("new" to "الأحدث", "low" to "الأقل سعراً", "high" to "الأعلى سعراً"),
                            sortKey,
                            { sortKey = it },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MussCard { Text("لا توجد منتجات مطابقة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                items(filteredProducts, key = { it.id }) { p ->
                    StoreProductCard(
                        repo = repo,
                        cfg = db.cfg,
                        product = p,
                        cur = cur,
                        onOpen = { openProd = p },
                        onQuickAdd = {
                            if (p.sizes.isNotEmpty() || p.colors.isNotEmpty()) {
                                openProd = p
                            } else {
                                val err = repo.storeAddToCart(p.id, "", "", 1)
                                showToast(context, err ?: "أضيف إلى السلة")
                            }
                        }
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                MussCard {
                    Text(db.cfg.name, fontWeight = FontWeight.Bold)
                    Text(db.cfg.addr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text("الدفع والتوصيل", fontWeight = FontWeight.Bold)
                    Text("الدفع بالتحويل البنكي فقط.\n${db.cfg.policy}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // Product Detail Sheet
    openProd?.let { p ->
        var selSize by remember(p.id) { mutableStateOf(p.sizes.firstOrNull() ?: "") }
        var selColor by remember(p.id) { mutableStateOf(p.colors.firstOrNull() ?: "") }
        var qty by remember(p.id) { mutableStateOf(1) }

        ModalBottomSheet(onDismissRequest = { openProd = null }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StoreProductTile(p, modifier = Modifier.fillMaxWidth().height(190.dp))
                Text(STORE_CATS.getOrElse(p.cat) { "" }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(repo.storeMoney(db.cfg, p.price, cur), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (p.old > p.price) {
                        Text(repo.storeMoney(db.cfg, p.old, cur), textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (p.desc.isNotBlank()) Text(p.desc, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (p.sizes.isNotEmpty()) {
                    Text("المقاس", fontWeight = FontWeight.SemiBold)
                    FilterChipsRow(p.sizes.map { it to it }, selSize, { selSize = it })
                }
                if (p.colors.isNotEmpty()) {
                    Text("اللون", fontWeight = FontWeight.SemiBold)
                    FilterChipsRow(p.colors.map { it to it }, selColor, { selColor = it })
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("الكمية:")
                    OutlinedButton(onClick = { if (qty > 1) qty-- }) { Text("−") }
                    Text("$qty", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    OutlinedButton(onClick = { if (qty < p.stock) qty++ }) { Text("+") }
                    Text("المتوفر: ${p.stock}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Button(
                    onClick = {
                        val err = repo.storeAddToCart(p.id, selSize, selColor, qty)
                        if (err != null) showToast(context, err)
                        else {
                            showToast(context, "أضيف إلى السلة")
                            openProd = null
                            showCart = true
                        }
                    },
                    enabled = p.stock > 0,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text(if (p.stock > 0) "أضف للسلة" else "غير متوفر", fontWeight = FontWeight.Bold) }
            }
        }
    }

    // Cart & Checkout Sheet
    if (showCart) {
        val totals = repo.storeCartTotals(db)
        var cn by remember(db.cust.name) { mutableStateOf(db.cust.name) }
        var cp by remember(db.cust.phone) { mutableStateOf(db.cust.phone) }
        var ca by remember(db.cust.addr) { mutableStateOf(db.cust.addr) }
        var cm by remember(db.cust.notes) { mutableStateOf(db.cust.notes) }
        var err by remember { mutableStateOf("") }

        fun syncCust() {
            repo.storeUpdateCustomer(StoreCustomer(cn, cp, ca, cm, "bank"))
        }

        ModalBottomSheet(onDismissRequest = { showCart = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("سلة المشتريات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (db.cart.isEmpty()) {
                    MussCard { Text("السلة فارغة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } else {
                    db.cart.forEachIndexed { idx, item ->
                        val p = db.products.find { it.id == item.id }
                        if (p != null) {
                            MussCard {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    StoreProductTile(p, modifier = Modifier.size(56.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.name, fontWeight = FontWeight.Bold)
                                        val opts = listOf(item.size, item.color).filter { it.isNotBlank() }.joinToString(" · ")
                                        Text("$opts ${repo.storeMoney(db.cfg, p.price, cur)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { repo.storeUpdateCartQty(idx, -1) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("−") }
                                            Text("${item.q}", fontWeight = FontWeight.Bold)
                                            OutlinedButton(onClick = {
                                                repo.storeUpdateCartQty(idx, 1)?.let { showToast(context, it) }
                                            }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+") }
                                            TextButton(onClick = { repo.storeRemoveCartItem(idx) }) { Text("حذف", color = MussColors.BadLight) }
                                        }
                                    }
                                    Text(repo.storeMoney(db.cfg, p.price * item.q, cur), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    MussCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المجموع"); Text(repo.storeMoney(db.cfg, totals.sub, cur))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("التوصيل"); Text(if (totals.ship > 0) repo.storeMoney(db.cfg, totals.ship, cur) else "مجاني")
                        }
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الإجمالي", fontWeight = FontWeight.Bold); Text(repo.storeMoney(db.cfg, totals.tot, cur), fontWeight = FontWeight.Bold)
                        }
                        if (db.cfg.free > 0 && totals.ship > 0) {
                            Text("التوصيل مجاني عند طلب بقيمة ${repo.storeMoney(db.cfg, db.cfg.free, cur)} أو أكثر.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = cn, onValueChange = { cn = it; syncCust() }, label = { Text("الاسم") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = cp, onValueChange = { cp = it; syncCust() }, label = { Text("رقم الجوال") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = ca, onValueChange = { ca = it; syncCust() }, label = { Text("العنوان (المحافظة، المدينة، الحي)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cm, onValueChange = { cm = it; syncCust() }, label = { Text("ملاحظات (اختياري)") }, modifier = Modifier.fillMaxWidth())

                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            "طريقة الدفع: تحويل بنكي فقط.\n" + db.cfg.bank.ifBlank { "سيرسل لك المتجر بيانات الحساب بعد استلام الطلب." },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                    if (err.isNotBlank()) Text(err, color = MussColors.BadLight)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (cn.isBlank() || cp.isBlank() || ca.isBlank()) {
                                    err = "اكتب الاسم ورقم الجوال والعنوان."; return@Button
                                }
                                if (Formatters.waNum(db.cfg.wa).isBlank()) {
                                    err = "رقم واتساب المتجر غير مضبوط بعد. أضفه من لوحة التحكم."; return@Button
                                }
                                syncCust()
                                val text = repo.storeOrderText(repo.store.value)
                                repo.storeFinishOrder()
                                showCart = false
                                openWhatsApp(context, db.cfg.wa, text)
                                showToast(context, "تم تجهيز الطلب في واتساب. اضغط إرسال هناك")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MussColors.WhatsAppGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) { Text("إرسال عبر واتساب") }
                        OutlinedButton(
                            onClick = {
                                if (cn.isBlank() || cp.isBlank() || ca.isBlank()) {
                                    err = "اكتب الاسم ورقم الجوال والعنوان."; return@OutlinedButton
                                }
                                syncCust()
                                copyText(context, repo.storeOrderText(repo.store.value))
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("نسخ نص الطلب") }
                    }
                }
            }
        }
    }

    // Store Admin Panel Sheet
    if (showAdmin) {
        StoreAdminSheet(
            repo = repo,
            db = db,
            authed = adminAuthed,
            onAuthed = { adminAuthed = true },
            onDismiss = { showAdmin = false },
            onOpenSyncScreen = onOpenSyncScreen
        )
    }
}

@Composable
private fun StoreProductTile(p: StoreProduct, modifier: Modifier = Modifier) {
    val bg = TONE_COLORS.getOrElse(p.tone) { TONE_COLORS[0] }
    val icon = TONE_ICONS.getOrElse(p.cat) { Icons.Default.ShoppingBag }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (p.img.isNotBlank()) {
            DataUrlImage(p.img, p.name, modifier = Modifier.fillMaxSize())
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color(0xFF1C2A52).copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun StoreProductCard(
    repo: MussRepository,
    cfg: StoreConfig,
    product: StoreProduct,
    cur: String,
    onOpen: () -> Unit,
    onQuickAdd: () -> Unit
) {
    val off = if (product.old > product.price && product.old > 0) ((1.0 - product.price / product.old) * 100.0).roundToInt() else 0
    MussCard(onClick = onOpen) {
        Box {
            StoreProductTile(product, modifier = Modifier.fillMaxWidth().height(130.dp))
            if (off > 0) {
                Surface(color = MussColors.StoreHotLight, shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.TopStart).padding(6.dp)) {
                    Text("-$off%", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (product.isNew && product.stock > 0) {
                Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    Text("جديد", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            if (product.stock <= 0) {
                Surface(color = Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                    Text("نفدت الكمية", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(STORE_CATS.getOrElse(product.cat) { "" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(product.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(repo.storeMoney(cfg, product.price, cur), fontWeight = FontWeight.Bold)
            if (product.old > product.price) {
                Text(repo.storeMoney(cfg, product.old, cur), style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = onQuickAdd,
            enabled = product.stock > 0,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            Text(if (product.stock <= 0) "غير متوفر" else "أضف للسلة", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreAdminSheet(
    repo: MussRepository,
    db: StoreDatabase,
    authed: Boolean,
    onAuthed: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSyncScreen: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("p") }
    var editProd by remember { mutableStateOf<Pair<Boolean, StoreProduct>?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("لوحة تحكم المتجر", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!authed) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    label = { Text("الرقم السري") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                if (pinErr.isNotBlank()) Text(pinErr, color = MussColors.BadLight)
                Button(
                    onClick = {
                        if (pinInput == db.cfg.pin) onAuthed()
                        else pinErr = "الرقم السري غير صحيح."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("دخول") }
                Text("الرقم السري الافتراضي: ${db.cfg.pin}. يمكنك تغييره من الإعدادات.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FilterChipsRow(
                    listOf("p" to "المنتجات", "o" to "الطلبات (${db.orders.size})", "s" to "الإعدادات"),
                    tab,
                    { tab = it; editProd = null }
                )

                when (tab) {
                    "p" -> {
                        val ed = editProd
                        if (ed != null) {
                            var name by remember(ed) { mutableStateOf(ed.second.name) }
                            var cat by remember(ed) { mutableStateOf(ed.second.cat) }
                            var stock by remember(ed) { mutableStateOf(ed.second.stock.toString()) }
                            var price by remember(ed) { mutableStateOf(ed.second.price.toString()) }
                            var old by remember(ed) { mutableStateOf(if (ed.second.old > 0) ed.second.old.toString() else "") }
                            var sizes by remember(ed) { mutableStateOf(ed.second.sizes.joinToString(",")) }
                            var colors by remember(ed) { mutableStateOf(ed.second.colors.joinToString(",")) }
                            var desc by remember(ed) { mutableStateOf(ed.second.desc) }
                            var tone by remember(ed) { mutableStateOf(ed.second.tone) }
                            var img by remember(ed) { mutableStateOf(ed.second.img) }
                            var isNew by remember(ed) { mutableStateOf(ed.second.isNew) }

                            val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                                if (uri != null) {
                                    val dataUrl = encodeImageUriToDataUrl(context, uri, 700, pngFormat = false)
                                    if (dataUrl != null) img = dataUrl else showToast(context, "تعذر قراءة الصورة")
                                }
                            }

                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم المنتج") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProDropdownField("القسم", STORE_CATS.mapIndexed { i, n -> i.toString() to n }, cat.toString(), { cat = it.toInt() }, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = stock, onValueChange = { stock = it }, label = { Text("المخزون") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("السعر (ر.ي)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = old, onValueChange = { old = it }, label = { Text("قبل الخصم (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            }
                            OutlinedTextField(value = sizes, onValueChange = { sizes = it }, label = { Text("المقاسات (افصل بفاصلة)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = colors, onValueChange = { colors = it }, label = { Text("الألوان (افصل بفاصلة)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("الوصف") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            ProDropdownField("لون البطاقة", TONE_NAMES.mapIndexed { i, n -> i.toString() to n }, tone.toString(), { tone = it.toInt() })
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { imgPicker.launch("image/*") }) { Text("اختيار صورة") }
                                if (img.isNotBlank()) OutlinedButton(onClick = { img = "" }) { Text("إزالة الصورة") }
                                Checkbox(checked = isNew, onCheckedChange = { isNew = it })
                                Text("جديد")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val pr = Formatters.parseNum(price)
                                    if (name.isBlank() || pr <= 0) { showToast(context, "اكتب اسم المنتج وسعره."); return@Button }
                                    val saved = StoreProduct(
                                        id = ed.second.id, name = name.trim(), cat = cat, price = pr, old = Formatters.parseNum(old),
                                        desc = desc.trim(),
                                        sizes = sizes.split(',', '،').map { it.trim() }.filter { it.isNotBlank() },
                                        colors = colors.split(',', '،').map { it.trim() }.filter { it.isNotBlank() },
                                        stock = Formatters.parseNum(stock).toInt(), tone = tone, img = img, isNew = isNew, t = ed.second.t
                                    )
                                    repo.storeSaveProduct(saved, ed.first)
                                    editProd = null
                                    showToast(context, "تم الحفظ")
                                }, modifier = Modifier.weight(1f)) { Text("حفظ") }
                                OutlinedButton(onClick = { editProd = null }, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                            }
                        } else {
                            Button(onClick = {
                                editProd = true to StoreProduct(id = "p${System.currentTimeMillis().toString(36)}", name = "", stock = 1, isNew = true)
                            }, modifier = Modifier.fillMaxWidth()) { Text("+ منتج جديد") }
                            db.products.forEach { p ->
                                MussCard {
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StoreProductTile(p, modifier = Modifier.size(48.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.name, fontWeight = FontWeight.Bold)
                                            Text("${STORE_CATS.getOrElse(p.cat) { "" }} · ${Formatters.fmt(p.price, 0)} ر.ي · المخزون ${p.stock}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        OutlinedButton(onClick = { editProd = false to p }) { Text("تعديل") }
                                        TwoTapDeleteButton("حذف", "تأكيد", onConfirmed = {
                                            repo.storeDeleteProduct(p.id); showToast(context, "تم الحذف")
                                        })
                                    }
                                }
                            }
                        }
                    }

                    "o" -> {
                        if (db.orders.isEmpty()) {
                            MussCard { Text("لا توجد طلبات محفوظة على هذا الجهاز.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            db.orders.forEach { o ->
                                MussCard {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(o.cust.name, fontWeight = FontWeight.Bold)
                                        Text("${Formatters.fmt(o.total, 0)} ر.ي", fontWeight = FontWeight.Bold)
                                    }
                                    Text("${Formatters.formatDateTime(o.at)} · ${o.cust.phone} · تحويل", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(o.text, style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { copyText(context, o.text) }, modifier = Modifier.weight(1f)) { Text("نسخ") }
                                        OutlinedButton(onClick = { repo.storeDeleteOrder(o.id) }, modifier = Modifier.weight(1f)) { Text("حذف") }
                                    }
                                }
                            }
                        }
                    }

                    "s" -> {
                        var sName by remember(db.cfg) { mutableStateOf(db.cfg.name) }
                        var sTag by remember(db.cfg) { mutableStateOf(db.cfg.tag) }
                        var sWa by remember(db.cfg) { mutableStateOf(db.cfg.wa) }
                        var sAddr by remember(db.cfg) { mutableStateOf(db.cfg.addr) }
                        var sShip by remember(db.cfg) { mutableStateOf(db.cfg.ship.toString()) }
                        var sFree by remember(db.cfg) { mutableStateOf(db.cfg.free.toString()) }
                        var sSar by remember(db.cfg) { mutableStateOf(db.cfg.sar.toString()) }
                        var sUsd by remember(db.cfg) { mutableStateOf(db.cfg.usd.toString()) }
                        var sBank by remember(db.cfg) { mutableStateOf(db.cfg.bank) }
                        var sPolicy by remember(db.cfg) { mutableStateOf(db.cfg.policy) }
                        var sPin by remember(db.cfg) { mutableStateOf(db.cfg.pin) }
                        var impText by remember { mutableStateOf("") }

                        OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("اسم المتجر") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sTag, onValueChange = { sTag = it }, label = { Text("وصف قصير") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sWa, onValueChange = { sWa = it }, label = { Text("رقم واتساب المتجر") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sAddr, onValueChange = { sAddr = it }, label = { Text("عنوان المتجر") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = sShip, onValueChange = { sShip = it }, label = { Text("رسوم التوصيل") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = sFree, onValueChange = { sFree = it }, label = { Text("مجاني فوق") }, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = sSar, onValueChange = { sSar = it }, label = { Text("١ ر.س = ر.ي") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = sUsd, onValueChange = { sUsd = it }, label = { Text("١ $ = ر.ي") }, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = sBank, onValueChange = { sBank = it }, label = { Text("بيانات الحساب البنكي") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sPolicy, onValueChange = { sPolicy = it }, label = { Text("نص التوصيل") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sPin, onValueChange = { sPin = it }, label = { Text("الرقم السري للوحة التحكم") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            repo.storeSaveConfig(
                                StoreConfig(
                                    name = sName.trim().ifBlank { db.cfg.name }, tag = sTag.trim(), wa = sWa.trim(), addr = sAddr.trim(),
                                    ship = Formatters.parseNum(sShip), free = Formatters.parseNum(sFree),
                                    sar = Formatters.parseNum(sSar).takeIf { it > 0 } ?: db.cfg.sar,
                                    usd = Formatters.parseNum(sUsd).takeIf { it > 0 } ?: db.cfg.usd,
                                    pin = sPin.trim().ifBlank { db.cfg.pin }, bank = sBank.trim(), policy = sPolicy.trim()
                                )
                            )
                            showToast(context, "تم حفظ الإعدادات")
                        }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الإعدادات") }

                        HorizontalDivider()
                        Button(onClick = onOpenSyncScreen, modifier = Modifier.fillMaxWidth()) { Text("المزامنة التلقائية والاستيراد/التصدير") }
                        OutlinedButton(onClick = { copyText(context, repo.exportAllJson()) }, modifier = Modifier.fillMaxWidth()) { Text("نسخ بيانات المتجر") }
                        OutlinedTextField(value = impText, onValueChange = { impText = it }, label = { Text("ألصق البيانات للاستيراد") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            scope.launch {
                                val (_, msg) = repo.importBackupRaw(impText, "لصق المتجر")
                                showToast(context, msg)
                                impText = ""
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("استيراد الآن") }
                        TwoTapDeleteButton(
                            label = "إعادة المنتجات التجريبية",
                            confirmLabel = "تأكيد: إعادة المنتجات التجريبية",
                            onConfirmed = {
                                repo.storeResetDemoProducts()
                                showToast(context, "تمت الإعادة")
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
