package com.muss.app.ui.components

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muss.app.BuildConfig
import com.muss.app.R
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.GithubReleaseInfo
import com.muss.app.core.model.LicenseState
import com.muss.app.ui.theme.MussColors
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun showToast(context: Context, msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}

fun copyText(context: Context, text: String, okMsg: String = "تم النسخ") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("MUSS", text))
    showToast(context, okMsg)
}

fun openWhatsApp(context: Context, phone: String?, text: String = "") {
    val url = Formatters.waUrl(phone, text)
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        showToast(context, "تعذر فتح واتساب")
    }
}

fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        showToast(context, "تعذر فتح الرابط")
    }
}

fun downloadUpdateApk(context: Context, release: GithubReleaseInfo) {
    val apkUrl = release.apkDownloadUrl
    if (apkUrl.isNullOrBlank()) {
        openUrl(context, release.htmlUrl)
        return
    }
    try {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val fileName = "MUSS-${release.tagName}.apk"
        val req = DownloadManager.Request(Uri.parse(apkUrl)).apply {
            setTitle("تحديث MUSS ${release.tagName}")
            setDescription("جارٍ تنزيل الإصدار الجديد...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        }
        dm.enqueue(req)
        showToast(context, "بدأ التنزيل في مجلد التنزيلات: $fileName")
    } catch (_: Exception) {
        openUrl(context, apkUrl)
    }
}

fun decodeDataUrlImage(dataUrl: String?): ImageBitmap? {
    if (dataUrl.isNullOrBlank()) return null
    return try {
        val base64Part = if (dataUrl.contains(",")) dataUrl.substringAfter(",") else dataUrl
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

fun encodeImageUriToDataUrl(
    context: Context,
    uri: Uri,
    maxDimension: Int = 640,
    pngFormat: Boolean = false
): String? {
    return try {
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val scale = minOf(1.0f, maxDimension.toFloat() / maxOf(raw.width, raw.height).toFloat())
        val targetW = maxOf(1, (raw.width * scale).toInt())
        val targetH = maxOf(1, (raw.height * scale).toInt())
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(raw, targetW, targetH, true) else raw
        val baos = ByteArrayOutputStream()
        if (pngFormat) {
            scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
            "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } else {
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
fun DataUrlImage(
    dataUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bmp = remember(dataUrl) { decodeDataUrlImage(dataUrl) }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

@Composable
fun MussCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(14.dp), content = content)
        }
    }
}

@Composable
fun KpiBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    highlighted: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = if (highlighted) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimary else valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

enum class PillTone { GOOD, WARN, BAD, NEUTRAL }

@Composable
fun StatusPill(text: String, tone: PillTone) {
    val (bg, fg) = when (tone) {
        PillTone.GOOD -> MussColors.GoodSoftLight to MussColors.GoodLight
        PillTone.WARN -> MussColors.WarnSoftLight to MussColors.WarnLight
        PillTone.BAD -> MussColors.BadSoftLight to MussColors.BadLight
        PillTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun FilterChipsRow(
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (key, label) ->
            FilterChip(
                selected = selectedKey == key,
                onClick = { onSelect(key) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "مسح")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    isoDate: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val display = if (isoDate.isBlank()) "اختر التاريخ" else Formatters.dshow(isoDate)
    OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = { open = true }) {
                Icon(Icons.Default.CalendarMonth, contentDescription = label)
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable { open = true },
        shape = RoundedCornerShape(10.dp)
    )
    if (open) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        onDateSelected(sdf.format(Date(millis)))
                    }
                    open = false
                }) { Text("موافق") }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text("إلغاء") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun TwoTapDeleteButton(
    label: String,
    confirmLabel: String = "اضغط مرة أخرى للتأكيد",
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    var armed by remember { mutableStateOf(false) }
    Button(
        onClick = {
            if (armed) {
                armed = false
                onConfirmed()
            } else {
                armed = true
            }
        },
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (armed) MussColors.BadLight else MussColors.BadSoftLight,
            contentColor = if (armed) Color.White else MussColors.BadLight
        ),
        shape = RoundedCornerShape(11.dp)
    ) {
        Text(if (armed) confirmLabel else label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SubscriptionExpiryBanner(
    expIso: String,
    onRenewClick: () -> Unit
) {
    if (expIso.isBlank()) return
    val left = Formatters.daysBetween(expIso)
    if (left !in 0..7) return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MussColors.WarnSoftLight
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (left == 0) "⏰ ينتهي اشتراكك اليوم" else "⏰ ينتهي اشتراكك خلال $left يوم",
                color = MussColors.WarnLight,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRenewClick) {
                Text("تجديد", color = MussColors.WarnLight, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LicenseGateDialogOrScreen(
    licenseState: LicenseState,
    title: String,
    onSubmitCode: (String, (Boolean, String) -> Unit) -> Unit,
    onRetry: () -> Unit,
    onWhatsAppRequest: () -> Unit,
    onBackToHub: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember(licenseState.errorMessage) { mutableStateOf(licenseState.errorMessage) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_muss_logo),
                contentDescription = "MUSS",
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))

            when (licenseState.status) {
                "CHECKING" -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("جارٍ التحقق من الاشتراك…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                "NET_ERROR" -> {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MussColors.BadLight, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = licenseState.errorMessage.ifBlank { "تعذّر التحقق من الاشتراك. اتصل بالإنترنت وأعد المحاولة." },
                        color = MussColors.BadLight,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                        Text("إعادة المحاولة")
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onBackToHub) { Text("العودة للقائمة الرئيسية") }
                }
                else -> {
                    Text(
                        text = "هذا التطبيق خاص. اكتب كود الاشتراك الذي أعطاك إياه صاحب التطبيق.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (errorMsg.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(errorMsg, color = MussColors.BadLight, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        placeholder = { Text("كود الاشتراك") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!busy) {
                                busy = true
                                onSubmitCode(code) { ok, msg ->
                                    busy = false
                                    if (!ok) errorMsg = msg
                                }
                            }
                        }),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontSize = 20.sp),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            busy = true
                            onSubmitCode(code) { ok, msg ->
                                busy = false
                                if (!ok) errorMsg = msg
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("دخول", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onWhatsAppRequest) {
                        Text("طلب اشتراك أو تجديد عبر واتساب")
                    }
                    TextButton(onClick = onBackToHub) {
                        Text("العودة للرئيسية (المتجر ولوحة المالك)")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "بياناتك محفوظة محلياً في قاعدة بيانات SQLite على جوالك ولا يراها أحد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun GithubUpdateDialog(
    release: GithubReleaseInfo,
    onDownload: () -> Unit,
    onOpenBrowser: () -> Unit,
    onRemindLater: () -> Unit,
    onIgnoreVersion: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onRemindLater,
        icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                "تحديث جديد متوفر (${release.tagName})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "إصدارك الحالي: v${BuildConfig.VERSION_NAME}\nالإصدار الجديد: ${release.tagName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (release.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = release.notes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDownload) {
                Text(if (release.apkDownloadUrl != null) "تحميل التحديث الآن" else "فتح صفحة الإصدار")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onIgnoreVersion) { Text("تجاهل") }
                TextButton(onClick = onRemindLater) { Text("لاحقاً") }
                if (release.apkDownloadUrl != null) {
                    TextButton(onClick = onOpenBrowser) { Text("GitHub") }
                }
            }
        }
    )
}
