package com.muss.app.ui.sync

import android.app.TimePickerDialog
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.SyncLogEntry
import com.muss.app.core.model.SyncScheduleMode
import com.muss.app.core.model.SyncSettings
import com.muss.app.data.repository.MussRepository
import com.muss.app.data.sync.SyncManager
import com.muss.app.ui.components.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val INTERVAL_OPTIONS = listOf(
    15 to "كل ١٥ دقيقة",
    30 to "كل ٣٠ دقيقة",
    60 to "كل ساعة",
    180 to "كل ٣ ساعات",
    360 to "كل ٦ ساعات",
    720 to "كل ١٢ ساعة",
    1440 to "كل ٢٤ ساعة"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SyncBackupScreen(
    repo: MussRepository,
    syncSettings: SyncSettings,
    syncLogs: List<SyncLogEntry>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pasteImportText by remember { mutableStateOf("") }
    var showPasteBox by remember { mutableStateOf(false) }
    var syncingNow by remember { mutableStateOf(false) }

    // Pick/create persistent sync file on device storage
    val pickSyncFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val label = SyncManager.takePersistableUriPermission(context, uri)
            scope.launch {
                val next = syncSettings.copy(
                    enabled = true,
                    targetUri = uri.toString(),
                    targetLabel = label
                )
                repo.updateSyncSettings(next)
                val (_, msg) = repo.performSyncNow("MANUAL")
                showToast(context, msg)
            }
        }
    }

    // Manual export JSON to chosen location
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val data = repo.exportAllJson()
                    SyncManager.writeTextToUri(context, uri, data)
                    repo.logExportEvent(uri.lastPathSegment ?: "backup.json", true, "تم تصدير النسخة الاحتياطية بنجاح")
                    showToast(context, "تم تصدير الملف بنجاح")
                }.onFailure {
                    showToast(context, "فشل التصدير: ${it.localizedMessage}")
                }
            }
        }
    }

    // Manual export SQLite .db file
    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val tmp = File(context.cacheDir, "muss_export.db")
                    if (!repo.exportSqliteCopy(tmp)) throw IllegalStateException("تعذر نسخ قاعدة البيانات")
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        tmp.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    tmp.delete()
                    showToast(context, "تم تصدير ملف قاعدة البيانات SQLite")
                }.onFailure {
                    showToast(context, "فشل تصدير SQLite: ${it.localizedMessage}")
                }
            }
        }
    }

    // Manual import JSON file
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = SyncManager.readTextFromUri(context, uri)
                    val (_, msg) = repo.importBackupRaw(text, uri.lastPathSegment ?: "ملف")
                    showToast(context, msg)
                }.onFailure {
                    showToast(context, "تعذر قراءة الملف: ${it.localizedMessage}")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = { Text("المزامنة والنسخ الاحتياطي", fontWeight = FontWeight.Bold) }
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
            // 1. Target Device Storage File
            MussCard {
                Text("١. ملف المزامنة على ذاكرة الجهاز", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "يتم حفظ نسخة محلية دائمة داخل الجهاز، كما يمكنك اختيار ملف محدد (في التنزيلات أو المستندات أو بطاقة الذاكرة) ليتم تحديثه تلقائياً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "الملف المختار: ${syncSettings.targetLabel.ifBlank { "المسار الافتراضي للتطبيق (${SyncManager.DEFAULT_LOCAL_FILENAME})" }}",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "المسار الداخلي الدائم: ${SyncManager.localSyncFile(context).absolutePath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pickSyncFileLauncher.launch("MUSS_Auto_Backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تحديد ملف على الجهاز")
                    }
                    if (syncSettings.targetUri.isNotBlank()) {
                        OutlinedButton(onClick = {
                            scope.launch {
                                repo.updateSyncSettings(syncSettings.copy(targetUri = "", targetLabel = ""))
                            }
                        }) { Text("إلغاء") }
                    }
                }
            }

            // 2. Auto Sync Schedule (User Chosen Times & Intervals)
            MussCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("٢. جدولة المزامنة التلقائية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("اختر الأوقات والتكرار المناسبين لك", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = syncSettings.enabled,
                        onCheckedChange = { enabled ->
                            scope.launch { repo.updateSyncSettings(syncSettings.copy(enabled = enabled)) }
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مزامنة تلقائية عند أي تعديل", modifier = Modifier.weight(1f))
                    Switch(
                        checked = syncSettings.syncOnChange,
                        onCheckedChange = { checked ->
                            scope.launch { repo.updateSyncSettings(syncSettings.copy(syncOnChange = checked)) }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text("نوع الجدولة:", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FilterChipsRow(
                    items = listOf(
                        SyncScheduleMode.DAILY_TIMES.name to "أوقات محددة يومياً",
                        SyncScheduleMode.INTERVAL.name to "كل فترة زمنية",
                        SyncScheduleMode.BOTH.name to "كلاهما معاً"
                    ),
                    selectedKey = syncSettings.scheduleMode.name,
                    onSelect = { key ->
                        val mode = SyncScheduleMode.valueOf(key)
                        scope.launch { repo.updateSyncSettings(syncSettings.copy(scheduleMode = mode)) }
                    }
                )

                if (syncSettings.scheduleMode == SyncScheduleMode.DAILY_TIMES || syncSettings.scheduleMode == SyncScheduleMode.BOTH) {
                    Spacer(Modifier.height(10.dp))
                    Text("أوقات المزامنة اليومية التي اخترتها:", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        syncSettings.dailyTimes.forEach { timeStr ->
                            InputChip(
                                selected = true,
                                onClick = {
                                    val nextTimes = syncSettings.dailyTimes.filterNot { it == timeStr }
                                    scope.launch { repo.updateSyncSettings(syncSettings.copy(dailyTimes = nextTimes)) }
                                },
                                label = { Text(timeStr) },
                                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "حذف الوقت", modifier = Modifier.size(16.dp)) }
                            )
                        }
                        AssistChip(
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                                        val nextTimes = (syncSettings.dailyTimes + formatted).distinct().sorted()
                                        scope.launch {
                                            repo.updateSyncSettings(syncSettings.copy(enabled = true, dailyTimes = nextTimes))
                                        }
                                    },
                                    22, 0, true
                                ).show()
                            },
                            label = { Text("+ إضافة وقت") },
                            leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }

                if (syncSettings.scheduleMode == SyncScheduleMode.INTERVAL || syncSettings.scheduleMode == SyncScheduleMode.BOTH) {
                    Spacer(Modifier.height(10.dp))
                    Text("تكرار المزامنة الدورية:", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        INTERVAL_OPTIONS.forEach { (mins, label) ->
                            FilterChip(
                                selected = syncSettings.intervalMinutes == mins,
                                onClick = {
                                    scope.launch { repo.updateSyncSettings(syncSettings.copy(enabled = true, intervalMinutes = mins)) }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (syncingNow) return@Button
                        syncingNow = true
                        scope.launch {
                            val (_, msg) = repo.performSyncNow("MANUAL")
                            syncingNow = false
                            showToast(context, msg)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (syncingNow) "جارٍ المزامنة..." else "مزامنة الآن فوراً")
                }
            }

            // 3. Manual Export & Import Anytime
            MussCard {
                Text("٣. تصدير واستيراد البيانات في أي وقت", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "يدعم التصدير والاستيراد ملفات النسخة الشاملة للاندرويد وأيضاً ملفات النسخ الاحتياطي المصدرة من الموقع (MUSS PRO / دفتر الديون / MUSS STORE).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportJsonLauncher.launch("MUSS-Backup-${Formatters.todayIso()}.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text("تصدير ملف JSON") }
                    OutlinedButton(
                        onClick = { importFileLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("استيراد من ملف") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val file = File(context.cacheDir, "MUSS-Backup-${Formatters.todayIso()}.json")
                                    file.writeText(repo.exportAllJson(), Charsets.UTF_8)
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "مشاركة النسخة الاحتياطية"))
                                }.onFailure { showToast(context, "تعذرت المشاركة") }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("مشاركة النسخة") }
                    OutlinedButton(
                        onClick = { copyText(context, repo.exportAllJson(), "تم نسخ جميع البيانات") },
                        modifier = Modifier.weight(1f)
                    ) { Text("نسخ النص") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportDbLauncher.launch("muss_app-${Formatters.todayIso()}.db") },
                        modifier = Modifier.weight(1f)
                    ) { Text("تصدير قاعدة SQLite") }
                    OutlinedButton(
                        onClick = { showPasteBox = !showPasteBox },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (showPasteBox) "إخفاء اللصق" else "استيراد بلصق النص") }
                }

                if (showPasteBox) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteImportText,
                        onValueChange = { pasteImportText = it },
                        label = { Text("ألصق بيانات JSON هنا") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                val (ok, msg) = repo.importBackupRaw(pasteImportText, "لصق نص")
                                showToast(context, msg)
                                if (ok) {
                                    pasteImportText = ""
                                    showPasteBox = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("استرجاع البيانات الآن") }
                }
            }

            // 4. Sync Activity History
            MussCard {
                Text("سجل المزامنة والنسخ الاحتياطي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (syncLogs.isEmpty()) {
                    Text("لا توجد عمليات مزامنة مسجلة بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    syncLogs.take(15).forEach { log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${log.kind} · ${log.targetPath}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text("${Formatters.formatDateTime(log.timestamp)} — ${log.message}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(if (log.success) "نجاح" else "خطأ", if (log.success) PillTone.GOOD else PillTone.BAD)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
