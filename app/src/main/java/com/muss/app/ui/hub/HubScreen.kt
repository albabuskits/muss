package com.muss.app.ui.hub

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muss.app.BuildConfig
import com.muss.app.R
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.AppModule
import com.muss.app.core.model.LicenseState
import com.muss.app.core.model.SyncSettings
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.components.MussCard
import com.muss.app.ui.components.PillTone
import com.muss.app.ui.components.StatusPill
import com.muss.app.ui.components.showToast
import com.muss.app.ui.theme.MussColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(
    repo: MussRepository,
    licenseState: LicenseState,
    syncSettings: SyncSettings,
    onOpenModule: (AppModule) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkingUpdate by remember { mutableStateOf(false) }
    var syncingNow by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_muss_logo),
                            contentDescription = "MUSS",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text("منظومة MUSS", fontWeight = FontWeight.Bold)
                            Text(
                                "الإصدار v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (checkingUpdate) return@IconButton
                            checkingUpdate = true
                            scope.launch {
                                val (release, msg) = repo.checkForUpdates(manual = true)
                                checkingUpdate = false
                                if (release == null && msg.isNotBlank()) showToast(context, msg)
                            }
                        }
                    ) {
                        if (checkingUpdate) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.SystemUpdate, contentDescription = "فحص التحديثات")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // License Status Summary
            MussCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("حالة الاشتراك (MUSS PRO ودفتر الديون)", fontWeight = FontWeight.SemiBold)
                        val subText = when (licenseState.status) {
                            "OK" -> "نشط · صالح حتى ${Formatters.dshow(licenseState.exp)}"
                            "EXPIRED" -> "منتهي الصلاحية (${Formatters.dshow(licenseState.exp)})"
                            "STOPPED" -> "موقوف"
                            "CHECKING" -> "جارٍ التحقق..."
                            else -> "يتطلب إدخال كود الاشتراك"
                        }
                        Text(subText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val (pillText, tone) = when (licenseState.status) {
                        "OK" -> "مفعّل" to PillTone.GOOD
                        "CHECKING" -> "..." to PillTone.NEUTRAL
                        "EXPIRED", "STOPPED" -> "غير نشط" to PillTone.BAD
                        else -> "مقفل" to PillTone.WARN
                    }
                    StatusPill(pillText, tone)
                }
            }

            Text("التطبيقات والوحدات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            ModuleEntryCard(
                title = "MUSS PRO · المحاسبة والمخزون",
                subtitle = "فواتير البيع والشراء، المخزون والجرد، الصناديق والبنوك، المصروفات، التقارير والضريبة، وطباعة PDF",
                icon = Icons.Default.AccountBalance,
                accent = MussColors.ProAccentLight,
                badge = if (licenseState.status == "OK") "مفتوح" else "محمي بكود",
                onClick = { onOpenModule(AppModule.PRO) }
            )

            ModuleEntryCard(
                title = "دفتر الديون",
                subtitle = "حسابات العملاء والموردين، أعطيته وأخذت منه، صندوق اليومية، التذكيرات عبر واتساب، كشف الحساب والقفل",
                icon = Icons.Default.Book,
                accent = MussColors.DebtAccentLight,
                badge = if (licenseState.status == "OK") "مفتوح" else "محمي بكود",
                onClick = { onOpenModule(AppModule.DEBT) }
            )

            ModuleEntryCard(
                title = "MUSS STORE · المتجر الإلكتروني",
                subtitle = "واجهة عرض المنتجات، السلة، الطلب عبر واتساب، ولوحة تحكم التاجر لإدارة الأصناف والطلبات",
                icon = Icons.Default.Storefront,
                accent = MussColors.StoreHotLight,
                badge = "مفتوح للجميع",
                onClick = { onOpenModule(AppModule.STORE) }
            )

            ModuleEntryCard(
                title = "لوحة مالك الدفتر (الإدارة)",
                subtitle = "دخول المالك عبر Firebase لإضافة المشتركين، إنشاء الأكواد، التمديد، الإيقاف وإرسال الكود عبر واتساب",
                icon = Icons.Default.AdminPanelSettings,
                accent = MussColors.StoreAccentLight,
                badge = "للمالك",
                onClick = { onOpenModule(AppModule.ADMIN) }
            )

            Spacer(Modifier.height(4.dp))
            Text("البيانات والمزامنة التلقائية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            MussCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("SQLite ومزامنة ملف الجهاز", fontWeight = FontWeight.Bold)
                                Text(
                                    if (syncSettings.enabled) "المزامنة التلقائية مفعّلة" else "المزامنة التلقائية متوقفة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            if (syncSettings.enabled) "مفعّلة" else "يدوية",
                            if (syncSettings.enabled) PillTone.GOOD else PillTone.NEUTRAL
                        )
                    }
                    Text(
                        text = if (syncSettings.lastSyncAt > 0)
                            "آخر مزامنة: ${Formatters.formatDateTime(syncSettings.lastSyncAt)}\n${syncSettings.lastSyncStatus}"
                        else
                            "يتم حفظ كل البيانات في قاعدة SQLite. يمكنك اختيار ملف في ذاكرة الجهاز للمزامنة التلقائية في الأوقات التي تحددها أو التصدير والاستيراد في أي وقت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (syncingNow) return@OutlinedButton
                                syncingNow = true
                                scope.launch {
                                    val (_, msg) = repo.performSyncNow("MANUAL")
                                    syncingNow = false
                                    showToast(context, msg)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (syncingNow) "جارٍ المزامنة..." else "مزامنة الآن")
                        }
                        Button(
                            onClick = { onOpenModule(AppModule.SYNC) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("إعدادات المزامنة والاستيراد")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleEntryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    badge: String,
    onClick: () -> Unit
) {
    MussCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    StatusPill(badge, PillTone.NEUTRAL)
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
