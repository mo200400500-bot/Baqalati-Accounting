package com.baqalati.accounting

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.baqalati.accounting.license.LicenseScreen
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAIN_LICENSE_PREFS = "baqalati_license_prefs"
private const val MAIN_KEY_LICENSE = "saved_license_key"
private const val MAIN_KEY_FREE_OPS = "free_operations_used"
private const val FREE_OPERATIONS_LIMIT = 5
private fun isAppLicensed(context: Context): Boolean {
    return com.baqalati.accounting.license.LicenseManager(context)
        .checkLicenseStatus().isValid
}

private fun getFreeOperationsUsed(context: Context): Int {
    val prefs = context.getSharedPreferences(MAIN_LICENSE_PREFS, Context.MODE_PRIVATE)
    return prefs.getInt(MAIN_KEY_FREE_OPS, 0)
}

private fun incrementFreeOperationsUsed(context: Context): Int {
    val prefs = context.getSharedPreferences(MAIN_LICENSE_PREFS, Context.MODE_PRIVATE)
    val next = prefs.getInt(MAIN_KEY_FREE_OPS, 0) + 1
    prefs.edit().putInt(MAIN_KEY_FREE_OPS, next).apply()
    return next
}

class MainActivity : ComponentActivity() {
    private lateinit var database: BaqalatiDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        NotificationsHelper.ensureChannel(this)
        database = BaqalatiDatabase(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = ComposeColor(0xFF45594B),
                    onPrimary = ComposeColor.White,
                    primaryContainer = ComposeColor(0xFFC9D2C5),
                    onPrimaryContainer = ComposeColor(0xFF26372D),
                    secondary = ComposeColor(0xFF697768),
                    onSecondary = ComposeColor.White,
                    secondaryContainer = ComposeColor(0xFFD5D9CF),
                    onSecondaryContainer = ComposeColor(0xFF344236),
                    tertiary = ComposeColor(0xFF927D61),
                    onTertiary = ComposeColor.White,
                    tertiaryContainer = ComposeColor(0xFFE0D6C5),
                    onTertiaryContainer = ComposeColor(0xFF493C2D),
                    background = ComposeColor(0xFFE5E0D6),
                    onBackground = ComposeColor(0xFF292D28),
                    surface = ComposeColor(0xFFECE7DD),
                    onSurface = ComposeColor(0xFF292D28),
                    surfaceVariant = ComposeColor(0xFFD8D8CE),
                    onSurfaceVariant = ComposeColor(0xFF596056),
                    outline = ComposeColor(0xFFB8B7A9),
                    error = ComposeColor(0xFFA85D50)
                )
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    BaqalatiApp(
                        db = database,
                        prefs = getSharedPreferences("baqalati_settings", MODE_PRIVATE)
                    )
                }
            }
        }
    }
    override fun onDestroy() {
        if (::database.isInitialized) database.close()
        super.onDestroy()
    }
}

private data class MenuItem(val title: String, val description: String, val screen: String, val icon: String = "•")
private val menuItems = listOf(
    MenuItem("الأصناف والمخزون", "إضافة وتعديل الأصناف والوحدات والتصنيفات", "products", "📦"),
    MenuItem("حركة المخزون", "مراجعة حركات البيع والشراء والأرصدة", "stock_movements", "📊"),
    MenuItem("فاتورة بيع جديدة", "كاشير بيع متعدد الأصناف والوحدات", "sale", "🛒"),
    MenuItem("فواتير المبيعات", "سجل آخر فواتير البيع", "sales", "🧾"),
    MenuItem("فاتورة شراء جديدة", "شراء صنف أو أكثر وتحديث المخزون والمورد", "purchase", "📥"),
    MenuItem("فواتير المشتريات", "سجل آخر فواتير الشراء", "purchases", "📋"),
    MenuItem("العملاء والديون", "البحث عن عميل وعرض حسابه وكشف حسابه", "customers", "👥"),
    MenuItem("الموردون", "حسابات الموردين والأرصدة المستحقة", "suppliers", "🚚"),
    MenuItem("الصندوق والسندات", "سندات القبض والصرف وربطها بالعميل أو المورد", "cash", "💵"),
    MenuItem("مصروفات النشاط التجاري", "تسجيل ومتابعة مصروفات البقالة والتشغيل", "expenses", "💸"),
    MenuItem("سندات القيود اليومية", "إضافة قيد مدين ودائن ومتابعة سجل القيود", "journal_vouchers", "📒"),
    MenuItem("تحصيل وسداد الديون", "تحصيل أرصدة العملاء وسداد الموردين", "settlements", "🔄"),
    MenuItem("التقارير التفصيلية", "فواتير المبيعات والمشتريات وكشف الحساب والمصروفات", "reports", "📊"),
    MenuItem("بيانات وشعار البقالة", "اختيار اسم وشعار المحل وبيانات التواصل", "store", "🏪"),
    MenuItem("الإعدادات", "العملة وتنسيق الفواتير والترخيص", "settings", "⚙️"),
    MenuItem("الإقفال السنوي", "حفظ ملخص وإقفال رقابي للسنة المالية", "annual_close", "🔒"),
    MenuItem("النسخ الاحتياطي", "حفظ نسخة أو استعادة بيانات البقالة", "backup", "💾")
)

private data class ServiceVisualStyle(
    val containerColor: ComposeColor,
    val badgeColor: ComposeColor,
    val accentColor: ComposeColor
)

private fun serviceStyleFor(screen: String): ServiceVisualStyle = when (screen) {
    "products" -> ServiceVisualStyle(ComposeColor(0xFFE8F5E9), ComposeColor(0xFF2E7D32), ComposeColor(0xFF1B5E20))
    "stock_movements" -> ServiceVisualStyle(ComposeColor(0xFFE3F2FD), ComposeColor(0xFF1565C0), ComposeColor(0xFF0D47A1))
    "sale" -> ServiceVisualStyle(ComposeColor(0xFFE0F2F1), ComposeColor(0xFF00796B), ComposeColor(0xFF004D40))
    "sales" -> ServiceVisualStyle(ComposeColor(0xFFE8EAF6), ComposeColor(0xFF3949AB), ComposeColor(0xFF1A237E))
    "purchase" -> ServiceVisualStyle(ComposeColor(0xFFFFF3E0), ComposeColor(0xFFEF6C00), ComposeColor(0xFFE65100))
    "purchases" -> ServiceVisualStyle(ComposeColor(0xFFFBE9E7), ComposeColor(0xFFD84315), ComposeColor(0xFFBF360C))
    "customers" -> ServiceVisualStyle(ComposeColor(0xFFF3E5F5), ComposeColor(0xFF7B1FA2), ComposeColor(0xFF4A148C))
    "suppliers" -> ServiceVisualStyle(ComposeColor(0xFFE1F5FE), ComposeColor(0xFF0277BD), ComposeColor(0xFF01579B))
    "cash" -> ServiceVisualStyle(ComposeColor(0xFFE8F5E9), ComposeColor(0xFF388E3C), ComposeColor(0xFF1B5E20))
    "expenses" -> ServiceVisualStyle(ComposeColor(0xFFFFEBEE), ComposeColor(0xFFC62828), ComposeColor(0xFFB71C1C))
    "journal_vouchers" -> ServiceVisualStyle(ComposeColor(0xFFFFF8E1), ComposeColor(0xFFF9A825), ComposeColor(0xFFF57F17))
    "settlements" -> ServiceVisualStyle(ComposeColor(0xFFE0F7FA), ComposeColor(0xFF00838F), ComposeColor(0xFF006064))
    "reports" -> ServiceVisualStyle(ComposeColor(0xFFEDE7F6), ComposeColor(0xFF512DA8), ComposeColor(0xFF311B92))
    "store" -> ServiceVisualStyle(ComposeColor(0xFFFCE4EC), ComposeColor(0xFFC2185B), ComposeColor(0xFF880E4F))
    "settings" -> ServiceVisualStyle(ComposeColor(0xFFECEFF1), ComposeColor(0xFF455A64), ComposeColor(0xFF263238))
    "annual_close" -> ServiceVisualStyle(ComposeColor(0xFFFFFDE7), ComposeColor(0xFFAFB42B), ComposeColor(0xFF827717))
    else -> ServiceVisualStyle(ComposeColor(0xFFEFEBE9), ComposeColor(0xFF5D4037), ComposeColor(0xFF3E2723))
}

@Composable
private fun ProductMiniBadge(productName: String, category: String = "", modifier: Modifier = Modifier) {
    val palette = listOf(
        ComposeColor(0xFF1B5E20) to ComposeColor(0xFFC8E6C9),
        ComposeColor(0xFF0D47A1) to ComposeColor(0xFFBBDEFB),
        ComposeColor(0xFF4A148C) to ComposeColor(0xFFE1BEE7),
        ComposeColor(0xFFE65100) to ComposeColor(0xFFFFE0B2),
        ComposeColor(0xFF006064) to ComposeColor(0xFFB2EBF2),
        ComposeColor(0xFF880E4F) to ComposeColor(0xFFF8BBD0),
        ComposeColor(0xFF33691E) to ComposeColor(0xFFDCEDC8)
    )
    val seed = (productName + category).hashCode().let { if (it < 0) -it else it }
    val (fg, bg) = palette[seed % palette.size]
    val initials = productName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1) }
        .ifBlank { "ص" }

    Box(
        modifier = modifier
            .size(38.dp)
            .background(bg, RoundedCornerShape(10.dp))
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = fg,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

private data class PendingInvoiceNotification(
    val phone: String = "",
    val text: String = "",
    val invoiceNumber: String = "",
    val isSale: Boolean = true,
    val partyName: String = "",
    val lines: List<InvoiceDraftLine> = emptyList(),
    val total: Double = 0.0,
    val paid: Double = 0.0,
    val currencyCode: String = "YER"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaqalatiApp(
    db: BaqalatiDatabase,
    prefs: SharedPreferences
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    var lastNotifyPhone by remember { mutableStateOf("") }
    var lastNotifyText by remember { mutableStateOf("") }
    var pendingInvoiceNotify by remember { mutableStateOf<PendingInvoiceNotification?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var isLicensed by remember { mutableStateOf(isAppLicensed(context)) }
    var freeOpsUsed by remember { mutableIntStateOf(getFreeOperationsUsed(context)) }
    var showLicenseGate by remember { mutableStateOf(false) }
    var editingInvoiceId by remember { mutableStateOf<Long?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && lastNotifyPhone.isNotBlank() && lastNotifyText.isNotBlank()) {
            runCatching {
                val manager = SmsManager.getDefault()
                val normalized = normalizePhoneForMessaging(lastNotifyPhone)
                val parts = manager.divideMessage(lastNotifyText)
                manager.sendMultipartTextMessage(normalized, null, parts, null, null)
                Toast.makeText(context, "تم إرسال الرسالة النصية تلقائياً", Toast.LENGTH_SHORT).show()
            }.onFailure {
                showCenteredError(context, "تعذر إرسال SMS: ${it.message}")
            }
        }
        lastNotifyPhone = ""
        lastNotifyText = ""
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val storeName = remember(revision) { StoreBranding.getStoreName(prefs) }
    val customLogoBitmap = remember(revision) { StoreBranding.loadCustomLogoBitmap(context, prefs) }
    val useFallbackLogo = remember(revision) { StoreBranding.useDefaultLogoFallback(prefs) }

    val title = if (screen == "home") storeName else (menuItems.firstOrNull { it.screen == screen }?.title ?: storeName)
    val bottomItems = listOf(
        Triple("الرئيسية", "home", "⌂"),
        Triple("بيع", "sale", "🛒"),
        Triple("العملاء", "customers", "👥"),
        Triple("التقارير", "reports", "▤")
    )

    BackHandler(enabled = screen != "home") {
        screen = "home"
        message = ""
    }

    fun triggerOperationFeedback(opTitle: String, opDetails: String, targetScreen: String = "home") {
        Toast.makeText(context, opDetails, Toast.LENGTH_SHORT).show()
        NotificationsHelper.notifyOperation(context, opTitle, opDetails)

        val invNotify = pendingInvoiceNotify
        if (invNotify != null) {
            val waType = prefs.getString("whatsapp_invoice_type", "TEXT") ?: "TEXT"
            if (waType == "IMAGE") {
                sendWhatsAppInvoiceImage(
                    context = context,
                    prefs = prefs,
                    storeName = storeName,
                    invoiceNumber = invNotify.invoiceNumber,
                    isSale = invNotify.isSale,
                    partyName = invNotify.partyName,
                    lines = invNotify.lines,
                    total = invNotify.total,
                    paid = invNotify.paid,
                    currencyCode = invNotify.currencyCode,
                    rawPhone = invNotify.phone
                )
            } else {
                sendWhatsAppNotification(context, invNotify.phone, invNotify.text)
            }
            pendingInvoiceNotify = null
            lastNotifyPhone = ""
            lastNotifyText = ""
        } else if (lastNotifyPhone.isNotBlank() && lastNotifyText.isNotBlank()) {
            when (prefs.getString("message_send_mode", "SMS")) {
                "SMS" -> {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                        runCatching {
                            val manager = SmsManager.getDefault()
                            val normalized = normalizePhoneForMessaging(lastNotifyPhone)
                            manager.sendMultipartTextMessage(normalized, null, manager.divideMessage(lastNotifyText), null, null)
                        }.onFailure { showCenteredError(context, "تعذر إرسال SMS: ${it.message}") }
                        lastNotifyPhone = ""; lastNotifyText = ""
                    } else {
                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                    }
                }
                "WHATSAPP" -> {
                    sendWhatsAppNotification(context, lastNotifyPhone, lastNotifyText)
                    lastNotifyPhone = ""; lastNotifyText = ""
                }
            }
        }
        revision++
        message = opDetails

        val currentlyLicensed = isAppLicensed(context)
        isLicensed = currentlyLicensed
        if (!currentlyLicensed) {
            val updatedUsed = incrementFreeOperationsUsed(context)
            freeOpsUsed = updatedUsed
            val remaining = (FREE_OPERATIONS_LIMIT - updatedUsed).coerceAtLeast(0)
            if (updatedUsed >= FREE_OPERATIONS_LIMIT) {
                showLicenseGate = true
                return
            } else if (remaining > 0) {
                Toast.makeText(
                    context,
                    "حركة مجانية: تبقّى $remaining من أصل $FREE_OPERATIONS_LIMIT حركات مجانية",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        screen = targetScreen
    }

    if (showLicenseGate && !isLicensed) {
        LicenseScreen(
            onLicenseActivated = {
                isLicensed = isAppLicensed(context)
                if (isLicensed) {
                    showLicenseGate = false
                }
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (customLogoBitmap != null) {
                            Image(
                                bitmap = customLogoBitmap.asImageBitmap(),
                                contentDescription = storeName,
                                modifier = Modifier.size(34.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.width(8.dp))
                        } else if (useFallbackLogo) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_baqalati_logo),
                                contentDescription = storeName,
                                modifier = Modifier.size(34.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Column {
                            Text(title, fontWeight = FontWeight.Bold)
                            if (screen == "home") {
                                Text(
                                    "إدارة النشاط التجاري والمبيعات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (screen != "home") {
                        TextButton(onClick = {
                            screen = "home"
                            message = ""
                        }) {
                            Text("الرئيسية")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                bottomItems.forEach { item ->
                    NavigationBarItem(
                        selected = screen == item.second,
                        onClick = {
                            screen = item.second
                            message = ""
                        },
                        icon = { Text(item.third, fontSize = 19.sp) },
                        label = { Text(item.first) }
                    )
                }
            }
        }
    ) { padding ->
        if (screen == "home") {
            HomeScreen(
                db = db,
                prefs = prefs,
                storeName = storeName,
                revision = revision,
                message = message,
                onOpen = { screen = it; message = "" },
                modifier = Modifier.padding(padding)
            )
        } else if (screen == "store") {
            StoreProfileScreen(
                prefs = prefs,
                modifier = Modifier.padding(padding),
                onSaved = { text ->
                    triggerOperationFeedback("تحديث هوية المحل", text, "home")
                }
            )
        } else if (screen == "settings") {
            SettingsScreen(
                prefs = prefs,
                db = db,
                isLicensed = isLicensed,
                freeOpsUsed = freeOpsUsed,
                freeOpsLimit = FREE_OPERATIONS_LIMIT,
                onLicenseUpdated = {
                    isLicensed = isAppLicensed(context)
                    if (isLicensed) {
                        showLicenseGate = false
                    }
                },
                modifier = Modifier.padding(padding),
                onSaved = { text ->
                    triggerOperationFeedback("تحديث الإعدادات", text, "home")
                }
            )
        } else if (screen == "annual_close") {
            AnnualClosingScreen(
                db = db,
                onSaved = { text -> triggerOperationFeedback("الإقفال السنوي", text, "home") }
            )
        } else if (screen == "backup") {
            BackupScreen(
                db = db,
                modifier = Modifier.padding(padding),
                onSaved = { text ->
                    triggerOperationFeedback("النسخ الاحتياطي", text, "home")
                }
            )
        } else {
            DataScreen(
                db = db,
                screen = screen,
                revision = revision,
                lastNotifyPhone = lastNotifyPhone,
                lastNotifyText = lastNotifyText,
                editingInvoiceId = editingInvoiceId,
                onStartEditInvoice = { invId, targetScreen ->
                    editingInvoiceId = invId
                    screen = targetScreen
                    message = ""
                },
                onClearEditInvoice = { editingInvoiceId = null },
                onUpdateNotify = { phoneVal, textVal ->
                    lastNotifyPhone = phoneVal
                    lastNotifyText = textVal
                },
                onSetPendingInvoiceNotify = { pendingInvoiceNotify = it },
                onRefreshRevision = { revision++ },
                modifier = Modifier.padding(padding),
                onSaved = { text ->
                    val wasEditingInvoice = editingInvoiceId != null
                    editingInvoiceId = null
                    val nextScreen = if (wasEditingInvoice) {
                        if (screen == "sale") "sales" else "purchases"
                    } else if (screen == "products" || screen == "customers" || screen == "suppliers" || screen == "journal_vouchers") screen else "home"
                    triggerOperationFeedback("عملية جديدة في $storeName", text, nextScreen)
                }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    db: BaqalatiDatabase,
    prefs: SharedPreferences,
    storeName: String,
    revision: Int,
    message: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val summary = remember(revision) { db.dashboard() }
    val customLogoBitmap = remember(revision) { StoreBranding.loadCustomLogoBitmap(context, prefs) }
    val useFallbackLogo = remember(revision) { StoreBranding.useDefaultLogoFallback(prefs) }

    val quickIcons = remember {
        menuItems.map { item ->
            val shortLabel = when (item.screen) {
                "products" -> "الأصناف"
                "sale" -> "بيع جديد"
                "sales" -> "المبيعات"
                "purchase" -> "شراء جديد"
                "purchases" -> "المشتريات"
                "customers" -> "العملاء"
                "suppliers" -> "الموردون"
                "cash" -> "الصندوق"
                "expenses" -> "المصروفات"
                "journal_vouchers" -> "القيود"
                "settlements" -> "السداد"
                "reports" -> "التقارير"
                "store" -> "المحل"
                "settings" -> "الإعدادات"
                "backup" -> "النسخ"
                else -> item.title
            }
            Triple(item.icon, shortLabel, item.screen)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(Modifier.padding(18.dp)) {
                if (customLogoBitmap != null) {
                    Image(
                        bitmap = customLogoBitmap.asImageBitmap(),
                        contentDescription = storeName,
                        modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(6.dp))
                } else if (useFallbackLogo) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_baqalati_logo),
                        contentDescription = storeName,
                        modifier = Modifier.size(64.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    "مرحباً بك في $storeName",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "تابع مبيعاتك ومشترياتك ومصروفاتك وحسابات عملائك من مكان واحد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { onOpen("store") }) {
                    Text("تخصيص اسم وشعار المحل")
                }
            }
        }

        Text(
            "أيقونات الوصول السريع (جميع الخدمات)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        quickIcons.chunked(4).forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { (emoji, label, target) ->
                    QuickActionCard(emoji, label, target, Modifier.weight(1f)) {
                        onOpen(target)
                    }
                }
                repeat(4 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        Text(
            "ملخص النشاط",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("مبيعات اليوم", money(summary.todaySales), Modifier.weight(1f))
            MetricCard("الصندوق (مكافئ بالريال اليمني)", money(summary.cash), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("قيمة المخزون", money(summary.stockValue), Modifier.weight(1f))
            MetricCard("إجمالي كميات المخزون", qtyText(summary.totalStockQty), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("كمية مبيعات الآجل اليوم", qtyText(summary.todayCreditSalesQty), Modifier.weight(1f))
            MetricCard("أصناف تحت حد المخزون", summary.lowStock.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("ديون العملاء", money(summary.customerDebt), Modifier.weight(1f))
            MetricCard("مستحقات الموردين", money(summary.supplierDebt), Modifier.weight(1f))
        }

        Text(
            "جميع الخدمات",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        menuItems.forEach { item ->
            val style = serviceStyleFor(item.screen)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, style.badgeColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    .clickable { onOpen(item.screen) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = style.containerColor
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(style.badgeColor, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.icon, fontSize = 21.sp, color = ComposeColor.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = style.accentColor
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        "‹",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = style.accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(7.dp))
            Text(
                value,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    symbol: String,
    label: String,
    screenKey: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val style = serviceStyleFor(screenKey)
    Card(
        modifier = modifier
            .border(1.dp, style.badgeColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = style.containerColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(style.badgeColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(symbol, fontSize = 18.sp, color = ComposeColor.White)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = style.accentColor
            )
        }
    }
}

@Composable
private fun StoreProfileScreen(
    prefs: SharedPreferences,
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    var storeName by remember { mutableStateOf(prefs.getString("store_name", "").orEmpty()) }
    var address by remember { mutableStateOf(prefs.getString("store_address", "").orEmpty()) }
    var phone by remember { mutableStateOf(prefs.getString("store_phone", "").orEmpty()) }
    var phone2 by remember { mutableStateOf(prefs.getString("store_phone2", "").orEmpty()) }
    var logoRevision by remember { mutableIntStateOf(0) }
    var useDefaultFallback by remember { mutableStateOf(StoreBranding.useDefaultLogoFallback(prefs)) }
    var error by remember { mutableStateOf("") }

    val customBitmap = remember(logoRevision) { StoreBranding.loadCustomLogoBitmap(context, prefs) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val saved = StoreBranding.saveCustomLogoFromUri(context, prefs, uri)
            if (saved) {
                logoRevision++
                error = ""
            } else {
                error = "تعذر تحميل صورة الشعار المختارة"
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "هوية وشعار المحل",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            "اختر اسم المحل وشعاره الخاص ليظهر في كشف حساب العميل والفواتير. يمكنك أيضاً عدم عرض أي شعار.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("شعار المحل", fontWeight = FontWeight.Bold)
                if (customBitmap != null) {
                    Image(
                        bitmap = customBitmap.asImageBitmap(),
                        contentDescription = "شعار المحل",
                        modifier = Modifier.size(84.dp),
                        contentScale = ContentScale.Fit
                    )
                } else if (useDefaultFallback) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_baqalati_logo),
                        contentDescription = "الشعار الافتراضي",
                        modifier = Modifier.size(84.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("لا يوجد شعار مفعل حالياً (سيظهر اسم المحل فقط)", style = MaterialTheme.typography.bodySmall)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { logoPicker.launch("image/*") }, modifier = Modifier.weight(1f)) {
                        Text(if (customBitmap != null) "تغيير شعار المحل" else "اختيار شعار من المعرض")
                    }
                    if (customBitmap != null) {
                        OutlinedButton(onClick = {
                            StoreBranding.clearCustomLogo(context, prefs)
                            logoRevision++
                        }) {
                            Text("حذف الشعار")
                        }
                    }
                }

                if (customBitmap == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("استخدام شعار التطبيق الافتراضي عند عدم اختيار شعار", modifier = Modifier.weight(1f))
                        Switch(checked = useDefaultFallback, onCheckedChange = {
                            useDefaultFallback = it
                            prefs.edit().putBoolean("use_default_logo_fallback", it).apply()
                        })
                    }
                }
            }
        }

        Field("اسم البقالة / المحل *", storeName, { storeName = it })
        Field("العنوان", address, { address = it })
        Field("رقم الهاتف", phone, { phone = it })
        Field("رقم هاتف إضافي", phone2, { phone2 = it })

        if (error.isNotBlank()) CenteredErrorDialog(error) { error = "" }

        Button(
            onClick = {
                if (storeName.isBlank()) {
                    error = "يرجى إدخال اسم البقالة أو المحل"
                } else {
                    prefs.edit()
                        .putString("store_name", storeName.trim())
                        .putString("store_address", address.trim())
                        .putString("store_phone", phone.trim())
                        .putString("store_phone2", phone2.trim())
                        .putBoolean("use_default_logo_fallback", useDefaultFallback)
                        .apply()
                    error = ""
                    onSaved("تم حفظ بيانات وشعار المحل: ${storeName.trim()}")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ بيانات وشعار المحل")
        }
    }
}

@Composable
private fun SettingsScreen(
    prefs: SharedPreferences,
    db: BaqalatiDatabase,
    isLicensed: Boolean,
    freeOpsUsed: Int,
    freeOpsLimit: Int,
    onLicenseUpdated: () -> Unit,
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val licenseManager = remember { com.baqalati.accounting.license.LicenseManager(context) }
    val deviceId = remember { licenseManager.getDeviceId() }

    var currency by remember { mutableStateOf(prefs.getString("currency_name", "ريال يمني").orEmpty()) }
    var defaultCashCurrency by remember { mutableStateOf(prefs.getString("default_cash_currency", "YER").orEmpty()) }
    var sendMode by remember { mutableStateOf(prefs.getString("message_send_mode", "WHATSAPP").orEmpty()) }
    var whatsappInvoiceType by remember { mutableStateOf(prefs.getString("whatsapp_invoice_type", "TEXT").orEmpty()) }
    var autoPrintInvoice by remember { mutableStateOf(prefs.getBoolean("auto_print_invoice", false)) }
    var sarRate by remember { mutableStateOf(prefs.getString("exchange_SAR", "140").orEmpty()) }
    var usdRate by remember { mutableStateOf(prefs.getString("exchange_USD", "530").orEmpty()) }
    var receiptFooter by remember { mutableStateOf(prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty()) }
    var saleInvoiceTitle by remember { mutableStateOf(prefs.getString("invoice_title_sale", "فاتورة مبيعات").orEmpty()) }
    var purchaseInvoiceTitle by remember { mutableStateOf(prefs.getString("invoice_title_purchase", "فاتورة مشتريات").orEmpty()) }
    var paperSize by remember { mutableStateOf(prefs.getString("paper_size", "A4").orEmpty()) }
    var fiscalStartMonth by remember { mutableStateOf(prefs.getInt("fiscal_start_month", 1).toString()) }
    var fiscalStartDay by remember { mutableStateOf(prefs.getInt("fiscal_start_day", 1).toString()) }
    var showAddress by remember { mutableStateOf(prefs.getBoolean("print_address", true)) }
    var showPhone by remember { mutableStateOf(prefs.getBoolean("print_phone", true)) }
    var error by remember { mutableStateOf("") }

    var licenseInput by remember { mutableStateOf("") }
    var licenseFeedback by remember {
        mutableStateOf(
            if (isLicensed) "التطبيق مفعّل بالكامل"
            else "تم استخدام $freeOpsUsed من أصل $freeOpsLimit حركات مجانية"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("إعدادات التطبيق", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("العملات المتاحة", fontWeight = FontWeight.Bold)
        Text("الريال اليمني (YER) — الريال السعودي (SAR) — الدولار الأمريكي (USD)")
        Text("العملة الافتراضية للصندوق", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("YER" to "يمني", "SAR" to "سعودي", "USD" to "دولار").forEach { (code, label) ->
                FilterChip(selected = defaultCashCurrency == code, onClick = { defaultCashCurrency = code }, label = { Text(label) })
            }
        }
        Field("سعر صرف الريال السعودي مقابل اليمني", sarRate, { sarRate = it })
        Field("سعر صرف الدولار مقابل اليمني", usdRate, { usdRate = it })

        Text("بداية السنة المالية للتقارير والإقفال", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = fiscalStartMonth, onValueChange = { fiscalStartMonth = it }, label = { Text("الشهر (1-12)") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = fiscalStartDay, onValueChange = { fiscalStartDay = it }, label = { Text("اليوم (1-28)") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Text("الافتراضي 1 يناير. غيّر الشهر واليوم إذا كانت سنتك المالية تبدأ في تاريخ آخر.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("نوع إشعار الواتساب بعد فواتير البيع والشراء", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = whatsappInvoiceType == "TEXT",
                onClick = { whatsappInvoiceType = "TEXT" },
                label = { Text("إشعار نصي") }
            )
            FilterChip(
                selected = whatsappInvoiceType == "IMAGE",
                onClick = { whatsappInvoiceType = "IMAGE" },
                label = { Text("صورة الفاتورة") }
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("طباعة الفاتورة تلقائياً بعد الحفظ (اختياري؛ الإيقاف يبقي الطباعة اختيارية)", modifier = Modifier.weight(1f))
            Switch(checked = autoPrintInvoice, onCheckedChange = { autoPrintInvoice = it })
        }

        Text("طريقة إرسال رسائل العملاء الأخرى", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sendMode == "SMS", onClick = { sendMode = "SMS" }, label = { Text("SMS") })
            FilterChip(selected = sendMode == "WHATSAPP", onClick = { sendMode = "WHATSAPP" }, label = { Text("واتساب") })
        }
        Text("إشعار الواتساب بعد فواتير البيع والشراء له الأولوية مباشرة بعد حفظ الفاتورة، بينما تبقى الطباعة اختيارية ولا تعيق الإرسال.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Field("اسم العملة المعروض على الفواتير", currency, { currency = it })
        Field("عنوان فاتورة البيع", saleInvoiceTitle, { saleInvoiceTitle = it })
        Field("عنوان فاتورة الشراء", purchaseInvoiceTitle, { purchaseInvoiceTitle = it })
        Field("عبارة أسفل الفاتورة", receiptFooter, { receiptFooter = it })
        Text("حجم الورق", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { paperSize = "A4" }) { Text(if (paperSize == "A4") "✓ A4" else "A4") }
            Button(onClick = { paperSize = "RECEIPT" }) { Text(if (paperSize == "RECEIPT") "✓ إيصال" else "إيصال") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("إظهار عنوان البقالة في الفاتورة", modifier = Modifier.weight(1f))
            Switch(checked = showAddress, onCheckedChange = { showAddress = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("إظهار الهاتف في الفاتورة", modifier = Modifier.weight(1f))
            Switch(checked = showPhone, onCheckedChange = { showPhone = it })
        }

        if (error.isNotBlank()) CenteredErrorDialog(error) { error = "" }

        Button(
            onClick = {
                if (currency.isBlank()) {
                    error = "يرجى إدخال اسم عملة الأساس"
                } else if ((sarRate.toDoubleOrNull() ?: 0.0) <= 0 || (usdRate.toDoubleOrNull() ?: 0.0) <= 0) {
                    error = "أسعار الصرف يجب أن تكون أرقاماً موجبة وأكبر من صفر"
                } else if ((fiscalStartMonth.toIntOrNull() ?: 0) !in 1..12 || (fiscalStartDay.toIntOrNull() ?: 0) !in 1..28) {
                    error = "بداية السنة المالية: الشهر من 1 إلى 12 واليوم من 1 إلى 28"
                } else {
                    db.updateCurrencyRate("SAR", sarRate.toDouble())
                    db.updateCurrencyRate("USD", usdRate.toDouble())
                    prefs.edit()
                        .putString("currency_name", currency.trim())
                        .putString("default_cash_currency", defaultCashCurrency)
                        .putString("message_send_mode", sendMode)
                        .putString("whatsapp_invoice_type", whatsappInvoiceType)
                        .putBoolean("auto_print_invoice", autoPrintInvoice)
                        .putString("exchange_SAR", sarRate.trim())
                        .putString("exchange_USD", usdRate.toDouble().toString())
                        .putString("receipt_footer", receiptFooter.trim())
                        .putString("invoice_title_sale", saleInvoiceTitle.trim())
                        .putString("invoice_title_purchase", purchaseInvoiceTitle.trim())
                        .putString("paper_size", paperSize)
                        .putBoolean("print_address", showAddress)
                        .putBoolean("print_phone", showPhone)
                        .putInt("fiscal_start_month", fiscalStartMonth.toInt())
                        .putInt("fiscal_start_day", fiscalStartDay.toInt())
                        .apply()
                    error = ""
                    onSaved("تم حفظ الإعدادات بنجاح")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ الإعدادات")
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ترخيص التطبيق والنسخة المجانية", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("معرّف الجهاز (Device ID): $deviceId", fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
                        Toast.makeText(context, "تم نسخ معرّف الجهاز", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("نسخ معرّف الجهاز")
                }

                if (!isLicensed) {
                    val remaining = (freeOpsLimit - freeOpsUsed).coerceAtLeast(0)
                    Text("الحركات المجانية المتبقية: $remaining من $freeOpsLimit", style = MaterialTheme.typography.bodySmall)
                    Field("مفتاح الترخيص", licenseInput, { licenseInput = it })
                    Button(
                        onClick = {
                            val trimmed = licenseInput.trim()
                            val licenseStatus = licenseManager.activateLicense(trimmed)

                            if (licenseStatus.isValid) {
                                val expText = licenseStatus.expiresAtMillis?.let {
                                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    " (ينتهي في: ${sdf.format(Date(it))})"
                                } ?: " (دائم)"

                                licenseFeedback = "تم تفعيل الترخيص بنجاح$expText"
                                Toast.makeText(
                                    context,
                                    licenseFeedback,
                                    Toast.LENGTH_LONG
                                ).show()
                                onLicenseUpdated()
                            } else {
                                licenseFeedback = licenseStatus.message
                                showCenteredError(context, licenseFeedback)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تفعيل الترخيص")
                    }
                } else {
                    Text("حالة الترخيص: مفعّل", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }

                Text(
                    licenseFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLicensed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:771610510"))) }.onFailure { showCenteredError(context, "تعذر فتح تطبيق الاتصال") } },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("التواصل مع مسؤول الترخيص: 771610510") }
            }
        }
    }
}

private fun portraitScanOptions(promptText: String): ScanOptions {
    return ScanOptions()
        .setCaptureActivity(CaptureActivity::class.java)
        .setDesiredBarcodeFormats(ScanOptions.ALL_CODE_TYPES)
        .setPrompt(promptText)
        .setCameraId(0)
        .setBeepEnabled(false)
        .setBarcodeImageEnabled(false)
        .setOrientationLocked(true)
}

@Composable
private fun DataScreen(
    db: BaqalatiDatabase,
    screen: String,
    revision: Int,
    lastNotifyPhone: String,
    lastNotifyText: String,
    editingInvoiceId: Long? = null,
    onStartEditInvoice: (Long, String) -> Unit = { _, _ -> },
    onClearEditInvoice: () -> Unit = {},
    onUpdateNotify: (String, String) -> Unit,
    onSetPendingInvoiceNotify: (PendingInvoiceNotification?) -> Unit,
    onRefreshRevision: () -> Unit,
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val settingsPrefs = remember { context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE) }
    val storeName = remember(revision) { StoreBranding.getStoreName(settingsPrefs) }
    fun rateFor(code: String): Double = when (code) {
        "SAR" -> settingsPrefs.getString("exchange_SAR", "140")?.toDoubleOrNull() ?: 140.0
        "USD" -> settingsPrefs.getString("exchange_USD", "530")?.toDoubleOrNull() ?: 530.0
        else -> 1.0
    }
    fun currencyLabel(code: String): String = when (code) { "SAR" -> "ريال سعودي"; "USD" -> "دولار أمريكي"; else -> "ريال يمني" }

    var editingProduct by remember(screen) { mutableStateOf<Product?>(null) }
    var name by remember(screen) { mutableStateOf("") }
    var sku by remember(screen) { mutableStateOf("") }
    var category by remember(screen) { mutableStateOf("الحليبات والألبان") }
    var customCategory by remember(screen) { mutableStateOf("") }
    var unit by remember(screen) { mutableStateOf("حبة") }
    var cost by remember(screen) { mutableStateOf("0") }
    var price by remember(screen) { mutableStateOf("0") }
    var qty by remember(screen) { mutableStateOf("0") }
    var minQty by remember(screen) { mutableStateOf("0") }
    var productManageSearch by remember(screen) { mutableStateOf("") }
    var selectedCategoryFilter by remember(screen) { mutableStateOf("الكل") }

    var extraUnitName by remember(screen) { mutableStateOf("") }
    var extraUnitFactor by remember(screen) { mutableStateOf("12") }
    var extraUnitPrice by remember(screen) { mutableStateOf("0") }
    var extraUnitBarcode by remember(screen) { mutableStateOf("") }
    var draftExtraUnits by remember(screen) { mutableStateOf<List<ProductUnitDraft>>(emptyList()) }

    var phone by remember(screen) { mutableStateOf("") }
    var partySearchQuery by remember(screen) { mutableStateOf("") }
    var selectedParty by remember(screen) { mutableStateOf<Party?>(null) }
    var statementParty by remember(screen) { mutableStateOf<Party?>(null) }
    BackHandler(enabled = statementParty != null) { statementParty = null }

    var selectedProduct by remember(screen) { mutableStateOf<Product?>(null) }
    var selectedUnitName by remember(screen) { mutableStateOf("") }
    var selectedUnitFactor by remember(screen) { mutableStateOf(1.0) }
    var invoiceQty by remember(screen) { mutableStateOf("1") }
    var invoicePrice by remember(screen) { mutableStateOf("") }
    var invoiceLines by remember(screen) { mutableStateOf<List<InvoiceDraftLine>>(emptyList()) }
    var paid by remember(screen) { mutableStateOf("0") }
    var printAfterSave by remember(screen) { mutableStateOf(settingsPrefs.getBoolean("auto_print_invoice", false)) }
    var invoiceCurrency by remember(screen) { mutableStateOf(settingsPrefs.getString("default_cash_currency", "YER").orEmpty().ifBlank { "YER" }) }
    fun changeInvoiceCurrency(nextCode: String) {
        if (nextCode == invoiceCurrency) return
        val oldRate = rateFor(invoiceCurrency)
        val newRate = rateFor(nextCode)
        val conversion = oldRate / newRate
        invoicePrice = invoicePrice.toDoubleOrNull()?.times(conversion)?.toString().orEmpty()
        paid = paid.toDoubleOrNull()?.times(conversion)?.toString().orEmpty()
        invoiceLines = invoiceLines.map { it.copy(unitPrice = it.unitPrice * conversion) }
        invoiceCurrency = nextCode
    }

    var cashAmount by remember(screen) { mutableStateOf("") }
    var cashCurrency by remember(screen) { mutableStateOf(settingsPrefs.getString("default_cash_currency", "YER").orEmpty().ifBlank { "YER" }) }
    var settlementCurrency by remember(screen) { mutableStateOf(settingsPrefs.getString("default_cash_currency", "YER").orEmpty().ifBlank { "YER" }) }
    var settlementAmount by remember(screen) { mutableStateOf("") }
    var settlementType by remember(screen) { mutableStateOf("CUSTOMER") }
    var settlementSearch by remember(screen) { mutableStateOf("") }
    var showSettlementSearch by remember(screen) { mutableStateOf(false) }
    var cashType by remember(screen) { mutableStateOf("IN") }
    var cashPartyMode by remember(screen) { mutableStateOf("CUSTOMER") }
    var cashExternalEntity by remember(screen) { mutableStateOf("") }
    var note by remember(screen) { mutableStateOf("") }

    var expenseTitle by remember(screen) { mutableStateOf("") }
    var expenseCategory by remember(screen) { mutableStateOf("إيجار") }
    var expenseAmount by remember(screen) { mutableStateOf("") }
    var expenseParty by remember(screen) { mutableStateOf("") }
    var expenseFromCash by remember(screen) { mutableStateOf(true) }
    var expenseNote by remember(screen) { mutableStateOf("") }
    var journalDescription by remember(screen) { mutableStateOf("") }
    var journalReference by remember(screen) { mutableStateOf("") }
    var journalDebitAccount by remember(screen) { mutableStateOf("") }
    var journalCreditAccount by remember(screen) { mutableStateOf("") }
    var journalAmount by remember(screen) { mutableStateOf("") }

    var error by remember(screen) { mutableStateOf("") }
    var successMessage by remember(screen) { mutableStateOf("") }
    var productSearch by remember(screen) { mutableStateOf("") }
    var productPickerExpanded by remember(screen) { mutableStateOf(true) }

    val products = remember(revision) { db.products() }
    val categories = remember(revision) { db.categories() }

    fun selectProductWithDefaultUnit(prod: Product, isSaleMode: Boolean) {
        selectedProduct = prod
        selectedUnitName = prod.unit
        selectedUnitFactor = 1.0
        invoicePrice = ((if (isSaleMode) prod.price else prod.cost) / rateFor(invoiceCurrency)).toString()
        invoiceQty = "1"
        error = ""
    }

    val barcodeScanner = rememberLauncherForActivityResult(
        contract = ScanContract()
    ) { result ->
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val scanned = result.contents?.trim().orEmpty()
        if (scanned.isNotEmpty()) {
            if (screen == "products") {
                sku = scanned
                error = ""
            } else {
                val matchedProductAndUnit = products.firstNotNullOfOrNull { p ->
                    if (p.sku.equals(scanned, ignoreCase = true)) {
                        Triple(p, p.unit to 1.0, (if (screen == "sale") p.price else p.cost) / rateFor(invoiceCurrency))
                    } else {
                        val uMatch = p.extraUnits.firstOrNull { it.barcode.equals(scanned, ignoreCase = true) }
                        if (uMatch != null) {
                            Triple(p, uMatch.unitName to uMatch.factor, (if (screen == "sale") uMatch.price else p.cost * uMatch.factor) / rateFor(invoiceCurrency))
                        } else null
                    }
                }
                if (matchedProductAndUnit == null) {
                    error = "لا يوجد صنف مسجل بهذا الباركود: $scanned"
                } else {
                    val (found, unitInfo, unitPriceVal) = matchedProductAndUnit
                    selectedProduct = found
                    selectedUnitName = unitInfo.first
                    selectedUnitFactor = unitInfo.second
                    invoicePrice = unitPriceVal.toString()
                    invoiceQty = "1"
                    productSearch = ""
                    productPickerExpanded = false
                    error = ""
                }
            }
        }
    }

    val categoryFilteredProducts = if (selectedCategoryFilter == "الكل") {
        products
    } else {
        products.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
    }

    val visibleProducts = if (productSearch.isBlank()) {
        categoryFilteredProducts
    } else {
        categoryFilteredProducts.filter {
            it.name.contains(productSearch.trim(), ignoreCase = true) ||
            it.sku.contains(productSearch.trim(), ignoreCase = true) ||
            it.category.contains(productSearch.trim(), ignoreCase = true)
        }
    }

    val customers = remember(revision) { db.parties("CUSTOMER") }
    val suppliers = remember(revision) { db.parties("SUPPLIER") }
    val isPurchase = screen == "purchase"
    val isSale = screen == "sale"
    val partyList = if (isPurchase) suppliers else customers
    val isCashSale = isSale && selectedParty == null

    if (statementParty != null && (screen == "customers" || screen == "suppliers")) {
        PartyStatementScreen(
            db = db,
            party = statementParty!!,
            onBack = { statementParty = null },
            modifier = modifier
        )
    } else {
        Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (error.isNotBlank()) CenteredErrorDialog(error) { error = "" }
            if (successMessage.isNotBlank()) Text(successMessage, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

            when (screen) {
                "stock_movements" -> {
                    Text("سجل حركة المخزون", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("آخر 150 حركة مسجلة في الأصناف")
                    var movementSearch by remember(screen) { mutableStateOf("") }
                    Field("البحث باسم الصنف", movementSearch, { movementSearch = it })
                    val movements = remember(revision) { db.stockMovements() }
                    val filteredMovements = movements.filter {
                        movementSearch.isBlank() || it.product.contains(movementSearch.trim(), ignoreCase = true)
                    }
                    Text("عدد الحركات: ${filteredMovements.size}", fontWeight = FontWeight.Bold)
                    if (filteredMovements.isEmpty()) {
                        Text(if (movementSearch.isBlank()) "لا توجد حركات مخزون مسجلة حتى الآن" else "لا توجد حركات مطابقة")
                    }
                    filteredMovements.forEach { movement ->
                        val isSaleMovement = movement.qtyChange < 0
                        val movementLabel = when (movement.source) {
                            "SALE" -> "بيع"
                            "PURCHASE" -> "شراء"
                            else -> movement.source
                        }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(movement.product, fontWeight = FontWeight.Bold)
                                Text(
                                    "$movementLabel — الكمية: ${if (movement.qtyChange > 0) "+" else ""}${movement.qtyChange}",
                                    color = if (isSaleMovement) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("الرصيد الحالي: ${movement.currentQty}")
                                Text("تكلفة الوحدة: ${money(movement.unitCost)}")
                                Text("رقم الصنف: ${movement.productId}")
                                Text(movement.date, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                "products" -> {
                    val isEditing = editingProduct != null
                    Text(
                        if (isEditing) "تعديل بيانات الصنف: ${editingProduct?.name}" else "إضافة صنف جديد",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )

                    Text("شجرة التصنيفات (اختر القسم):", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { catName ->
                            FilterChip(
                                selected = category == catName && customCategory.isBlank(),
                                onClick = {
                                    category = catName
                                    customCategory = ""
                                },
                                label = { Text(catName) }
                            )
                        }
                    }
                    Field("تصنيف مخصص جديد (اختياري)", customCategory, { customCategory = it })

                    Field("اسم الصنف *", name, { name = it })
                    Field("الباركود / الرمز", sku, { sku = it })
                    Button(onClick = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        barcodeScanner.launch(portraitScanOptions("وجّه الكاميرا نحو باركود الصنف"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("مسح باركود بالكاميرا") }

                    Field("الوحدة الأساسية (مثال: حبة / كيس / علبة)", unit, { unit = it })
                    Field("تكلفة الوحدة الأساسية", cost, { cost = it })
                    Field("سعر بيع الوحدة الأساسية", price, { price = it })
                    Field(if (isEditing) "الكمية الحالية في المخزون (بالوحدة الأساسية)" else "رصيد افتتاحي (بالوحدة الأساسية)", qty, { qty = it })
                    Field("حد التنبيه", minQty, { minQty = it })

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("وحدات إضافية للصنف (مثل: شدة، كرتون، درزن)", fontWeight = FontWeight.Bold)
                            Field("اسم الوحدة الإضافية", extraUnitName, { extraUnitName = it })
                            Field("معامل التحويل (كم وحدة أساسية داخلها؟)", extraUnitFactor, { extraUnitFactor = it })
                            Field("سعر بيع هذه الوحدة", extraUnitPrice, { extraUnitPrice = it })
                            Field("باركود هذه الوحدة (اختياري)", extraUnitBarcode, { extraUnitBarcode = it })
                            OutlinedButton(
                                onClick = {
                                    val uName = extraUnitName.trim()
                                    val fac = extraUnitFactor.toDoubleOrNull() ?: 0.0
                                    val pr = extraUnitPrice.toDoubleOrNull() ?: -1.0
                                    if (uName.isBlank() || fac <= 0 || pr < 0) {
                                        error = "أدخل اسم الوحدة ومعاملاً أكبر من صفر وسعراً صحيحاً"
                                    } else {
                                        draftExtraUnits = draftExtraUnits + ProductUnitDraft(
                                            unitName = uName,
                                            factor = fac,
                                            price = pr,
                                            barcode = extraUnitBarcode.trim()
                                        )
                                        extraUnitName = ""
                                        extraUnitFactor = "12"
                                        extraUnitPrice = "0"
                                        extraUnitBarcode = ""
                                        error = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("+ إضافة وحدة للصنف")
                            }

                            draftExtraUnits.forEachIndexed { idx, u ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${u.unitName} (×${qtyText(u.factor)}) — سعر: ${money(u.price)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        draftExtraUnits = draftExtraUnits.toMutableList().also { it.removeAt(idx) }
                                    }) {
                                        Text("حذف", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    Button(onClick = {
                        runCatching {
                            require(name.isNotBlank()) { "أدخل اسم الصنف" }
                            val parsedCost = cost.toDoubleOrNull() ?: error("تكلفة الوحدة غير صحيحة")
                            val parsedPrice = price.toDoubleOrNull() ?: error("سعر البيع غير صحيح")
                            val parsedQty = qty.toDoubleOrNull() ?: error("الكمية غير صحيحة")
                            val parsedMinQty = minQty.toDoubleOrNull() ?: error("حد التنبيه غير صحيح")
                            val finalCat = customCategory.trim().ifBlank { category.trim().ifBlank { "عام" } }

                            val currentEdit = editingProduct
                            val savedName = name.trim()
                            if (currentEdit != null) {
                                db.updateProduct(
                                    id = currentEdit.id,
                                    name = savedName,
                                    sku = sku,
                                    unit = unit,
                                    cost = parsedCost,
                                    price = parsedPrice,
                                    qty = parsedQty,
                                    minQty = parsedMinQty,
                                    category = finalCat,
                                    extraUnits = draftExtraUnits
                                )
                            } else {
                                db.addProduct(
                                    name = savedName,
                                    sku = sku,
                                    unit = unit,
                                    cost = parsedCost,
                                    price = parsedPrice,
                                    openingQty = parsedQty,
                                    minQty = parsedMinQty,
                                    category = finalCat,
                                    extraUnits = draftExtraUnits
                                )
                            }
                            Pair(isEditing, savedName)
                        }.onSuccess { (wasEditing, savedName) ->
                            error = ""
                            successMessage = if (wasEditing) "تم تعديل الصنف: $savedName" else "تم حفظ الصنف: $savedName"
                            editingProduct = null
                            name = ""; sku = ""; cost = "0"; price = "0"
                            qty = "0"; minQty = "0"; unit = "حبة"; customCategory = ""
                            draftExtraUnits = emptyList()
                            onSaved(if (wasEditing) "تم تعديل الصنف: $savedName" else "تم إضافة صنف جديد: $savedName")
                        }.onFailure {
                            error = it.message ?: "تعذر حفظ بيانات الصنف"
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isEditing) "حفظ التعديلات" else "حفظ الصنف")
                    }

                    if (isEditing) {
                        OutlinedButton(
                            onClick = {
                                editingProduct = null
                                name = ""; sku = ""; cost = "0"; price = "0"
                                qty = "0"; minQty = "0"; unit = "حبة"; customCategory = ""
                                draftExtraUnits = emptyList()
                                error = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إلغاء التعديل")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text("شجرة الأصناف المسجلة (${products.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("الكل").plus(categories).distinct().forEach { filterCat ->
                            FilterChip(
                                selected = selectedCategoryFilter == filterCat,
                                onClick = { selectedCategoryFilter = filterCat },
                                label = { Text(filterCat) }
                            )
                        }
                    }

                    Field("بحث في الأصناف بالاسم أو الباركود", productManageSearch, { productManageSearch = it })

                    val filteredManageProducts = categoryFilteredProducts.filter {
                        productManageSearch.isBlank() ||
                        it.name.contains(productManageSearch.trim(), ignoreCase = true) ||
                        it.sku.contains(productManageSearch.trim(), ignoreCase = true) ||
                        it.category.contains(productManageSearch.trim(), ignoreCase = true)
                    }

                    filteredManageProducts.forEach { item ->
                        ProductRow(
                            p = item,
                            isSelectedForEdit = editingProduct?.id == item.id,
                            onEdit = {
                                editingProduct = item
                                name = item.name
                                sku = item.sku
                                category = item.category
                                customCategory = ""
                                unit = item.unit
                                cost = qtyText(item.cost)
                                price = qtyText(item.price)
                                qty = qtyText(item.qty)
                                minQty = qtyText(item.minQty)
                                draftExtraUnits = item.extraUnits.map {
                                    ProductUnitDraft(it.unitName, it.factor, it.price, it.barcode)
                                }
                                error = ""
                                successMessage = "جاري تعديل: ${item.name}"
                            }
                        )
                    }
                }

                "customers", "suppliers" -> {
                    val type = if (screen == "customers") "CUSTOMER" else "SUPPLIER"
                    val isCustomerScreen = type == "CUSTOMER"
                    Text(
                        if (isCustomerScreen) "إضافة عميل" else "إضافة مورد",
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge
                    )
                    Field("الاسم *", name, { name = it })
                    Field("رقم الهاتف", phone, { phone = it })
                    Button(onClick = {
                        runCatching {
                            val savedName = name.trim()
                            db.addParty(savedName, phone, type)
                            savedName
                        }.onSuccess { savedName ->
                            name = ""
                            phone = ""
                            error = ""
                            val msg = if (isCustomerScreen) "تم تسجيل العميل: $savedName" else "تم تسجيل المورد: $savedName"
                            successMessage = msg
                            onSaved(msg)
                        }.onFailure { error = it.message ?: "تعذر الحفظ" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الحساب") }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    val list = if (isCustomerScreen) customers else suppliers

                    Text(if (isCustomerScreen) "العملاء (${list.size})" else "الموردون (${list.size})", fontWeight = FontWeight.Bold)
                    Field("بحث بالاسم أو الهاتف", partySearchQuery, { partySearchQuery = it })
                    val query = partySearchQuery.trim()
                    val visibleList = if (query.isBlank()) list else list.filter {
                        it.name.contains(query, ignoreCase = true) ||
                        it.phone.contains(query, ignoreCase = true)
                    }
                    visibleList.forEach { party ->
                        Card(
                            Modifier.fillMaxWidth().clickable { statementParty = party },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(party.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                if (party.phone.isNotBlank()) Text("الهاتف: ${party.phone}")
                                Text("الرصيد المستحق: ${money(party.balance)}", fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { statementParty = party },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("كشف الحساب")
                                    }
                                    Button(
                                        onClick = {
                                            sendWhatsAppPartyStatementImage(
                                                context = context,
                                                prefs = settingsPrefs,
                                                db = db,
                                                storeName = storeName,
                                                party = party
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("إرسال كشف صورة")
                                    }
                                }
                            }
                        }
                    }
                }

                "sale", "purchase" -> {
                    LaunchedEffect(editingInvoiceId, screen) {
                        val editId = editingInvoiceId
                        if (editId != null && (screen == "sale" || screen == "purchase")) {
                            runCatching { db.getInvoiceForEdit(editId) }.onSuccess { loaded ->
                                invoiceCurrency = loaded.currencyCode
                                invoiceLines = loaded.lines
                                paid = qtyText(loaded.paid)
                                selectedParty = partyList.firstOrNull { it.id == loaded.partyId }
                                selectedProduct = null
                                error = ""
                            }.onFailure {
                                error = it.message ?: "تعذر تحميل الفاتورة للتعديل"
                            }
                        }
                    }
                    Text(
                        if (editingInvoiceId != null) {
                            if (isSale) "تعديل فاتورة مبيعات" else "تعديل فاتورة مشتريات"
                        } else {
                            if (isSale) "فاتورة بيع جديدة (كاشير شجرة الأصناف والوحدات)" else "فاتورة شراء جديدة"
                        },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (editingInvoiceId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text("عملة الفاتورة", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("YER" to "يمني", "SAR" to "سعودي", "USD" to "دولار").forEach { (code, label) ->
                            FilterChip(selected = invoiceCurrency == code, onClick = { changeInvoiceCurrency(code) }, label = { Text(label) })
                        }
                    }
                    Text("سعر الصرف: 1 ${currencyLabel(invoiceCurrency)} = ${money(rateFor(invoiceCurrency))} ريال يمني", style = MaterialTheme.typography.bodySmall)
                    Text("1. شجرة الأصناف والبحث السريع", fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("الكل").plus(categories).distinct().forEach { catName ->
                            FilterChip(
                                selected = selectedCategoryFilter == catName,
                                onClick = {
                                    selectedCategoryFilter = catName
                                    productPickerExpanded = true
                                },
                                label = { Text(catName) }
                            )
                        }
                    }

                    Field("ابحث باسم الصنف أو الباركود", productSearch, {
                        productSearch = it
                        productPickerExpanded = true
                    })

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = { productPickerExpanded = !productPickerExpanded }, modifier = Modifier.weight(1f)) {
                            Text(if (productPickerExpanded) "إخفاء شبكة الأصناف" else "إظهار شبكة الأصناف")
                        }
                        OutlinedButton(onClick = {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            barcodeScanner.launch(portraitScanOptions("امسح باركود الصنف لاختياره"))
                        }, modifier = Modifier.weight(1f)) { Text("مسح باركود") }
                    }

                    if (productPickerExpanded) {
                        if (visibleProducts.isEmpty()) {
                            Text("لا توجد أصناف مطابقة للتصنيف أو البحث الحالي", style = MaterialTheme.typography.bodySmall)
                        }
                        visibleProducts.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { p ->
                                    val isChosen = selectedProduct?.id == p.id
                                    Card(
                                        modifier = Modifier.weight(1f).clickable {
                                            selectProductWithDefaultUnit(p, isSale)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isChosen)
                                                MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(p.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text("المتاح: ${qtyText(p.qty)} ${p.unit}", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                "${if (isSale) "بيع" else "تكلفة"}: ${money(if (isSale) p.price else p.cost)}",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    selectedProduct?.let { prod ->
                        val availableUnits = buildList {
                            add(Triple(prod.unit, 1.0, (if (isSale) prod.price else prod.cost) / rateFor(invoiceCurrency)))
                            prod.extraUnits.forEach { eu ->
                                add(Triple(eu.unitName, eu.factor, (if (isSale) eu.price else prod.cost * eu.factor) / rateFor(invoiceCurrency)))
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("الصنف المحدد: ${prod.name} (${prod.category})", fontWeight = FontWeight.Bold)
                                Text("اختر الوحدة:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    availableUnits.forEach { (uName, uFactor, uPrice) ->
                                        FilterChip(
                                            selected = selectedUnitName == uName,
                                            onClick = {
                                                selectedUnitName = uName
                                                selectedUnitFactor = uFactor
                                                invoicePrice = uPrice.toString()
                                            },
                                            label = { Text("$uName (×${qtyText(uFactor)})") }
                                        )
                                    }
                                }

                                Field("الكمية (${selectedUnitName.ifBlank { prod.unit }})", invoiceQty, { invoiceQty = it })
                                Field("سعر الوحدة", invoicePrice, { invoicePrice = it })
                                Button(
                                    onClick = {
                                        val q = invoiceQty.toDoubleOrNull() ?: 0.0
                                        val pr = invoicePrice.toDoubleOrNull() ?: -1.0
                                        val activeFactor = if (selectedUnitFactor > 0) selectedUnitFactor else 1.0
                                        val activeUnit = selectedUnitName.ifBlank { prod.unit }
                                        val unitCostThreshold = prod.cost * activeFactor

                                        if (q <= 0 || pr < 0) {
                                            error = "أدخل كمية وسعراً صحيحين للصنف"
                                        } else if (isSale && (pr * rateFor(invoiceCurrency)) + 0.000001 < unitCostThreshold) {
                                            error = "مرفوض: لا يمكن بيع (${prod.name} - $activeUnit) بسعر (${money(pr)}) أقل من سعر التكلفة (${money(unitCostThreshold / rateFor(invoiceCurrency))})"
                                        } else {
                                            val alreadyInCartBaseQty = invoiceLines
                                                .filter { it.productId == prod.id }
                                                .sumOf { it.qty * it.unitFactor }
                                            if (isSale && prod.qty + 0.000001 < alreadyInCartBaseQty + (q * activeFactor)) {
                                                error = "الكمية المطلوبة من (${prod.name}) تتجاوز المتاح (${qtyText(prod.qty)} ${prod.unit})"
                                            } else {
                                                val updated = invoiceLines.toMutableList()
                                                val idx = updated.indexOfFirst {
                                                    it.productId == prod.id &&
                                                    it.unit == activeUnit &&
                                                    kotlin.math.abs(it.unitPrice - pr) < 0.0001
                                                }
                                                if (idx >= 0) {
                                                    val old = updated[idx]
                                                    updated[idx] = old.copy(qty = old.qty + q)
                                                } else {
                                                    updated.add(
                                                        InvoiceDraftLine(
                                                            productId = prod.id,
                                                            productName = prod.name,
                                                            unit = activeUnit,
                                                            qty = q,
                                                            unitPrice = pr,
                                                            unitFactor = activeFactor
                                                        )
                                                    )
                                                }
                                                invoiceLines = updated
                                                selectedProduct = null
                                                invoiceQty = "1"
                                                invoicePrice = ""
                                                error = ""
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("+ إضافة الصنف إلى الفاتورة")
                                }
                            }
                        }
                    }

                    if (invoiceLines.isNotEmpty()) {
                        Text("الأصناف المضافة في الفاتورة (${invoiceLines.size})", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        invoiceLines.forEachIndexed { index, line ->
                            val matchedProd = products.firstOrNull { it.id == line.productId }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProductMiniBadge(
                                        productName = line.productName,
                                        category = matchedProd?.category.orEmpty()
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text("${index + 1}. ${line.productName} [${line.unit}]", fontWeight = FontWeight.Bold)
                                        Text(
                                            "الكمية: ${qtyText(line.qty)} × ${money(line.unitPrice)} = ${money(line.qty * line.unitPrice)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    TextButton(onClick = {
                                        invoiceLines = invoiceLines.toMutableList().also { it.removeAt(index) }
                                    }) {
                                        Text("حذف", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    Text("2. اختر ${if (isSale) "العميل" else "المورد"} (اختياري)", fontWeight = FontWeight.Bold)
                    partyList.forEach { party ->
                        TextButton(onClick = { selectedParty = party }) {
                            Text((if (selectedParty?.id == party.id) "✓ " else "") + party.name + " — رصيد " + money(party.balance))
                        }
                    }
                    TextButton(onClick = { selectedParty = null }) {
                        Text(if (selectedParty == null) "✓ بدون حساب / نقدي" else "بدون حساب / نقدي")
                    }

                    Text("3. الدفع والترحيل", fontWeight = FontWeight.Bold)
                    val effectiveLines = remember(invoiceLines, selectedProduct, invoiceQty, invoicePrice, selectedUnitName, selectedUnitFactor) {
                        val pendingLine = selectedProduct?.let { product ->
                            val q = invoiceQty.toDoubleOrNull() ?: 0.0
                            val pr = invoicePrice.toDoubleOrNull() ?: 0.0
                            val fac = if (selectedUnitFactor > 0) selectedUnitFactor else 1.0
                            val uName = selectedUnitName.ifBlank { product.unit }
                            if (q > 0 && pr >= 0) InvoiceDraftLine(product.id, product.name, uName, q, pr, fac) else null
                        }
                        if (pendingLine == null) invoiceLines else invoiceLines + pendingLine
                    }
                    val total = effectiveLines.sumOf { it.qty * it.unitPrice }

                    if (!isCashSale) {
                        Field("المدفوع الآن", paid, { paid = it })
                    } else {
                        Text("البيع نقدي: يتم تحصيل كامل المبلغ تلقائياً (${money(total)} $invoiceCurrency)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("طباعة الفاتورة بعد الحفظ (اختياري)", modifier = Modifier.weight(1f))
                        Switch(checked = printAfterSave, onCheckedChange = { printAfterSave = it })
                    }

                    val activeWaType = settingsPrefs.getString("whatsapp_invoice_type", "TEXT") ?: "TEXT"
                    Text(
                        "إشعار الواتساب التلقائي بعد الفاتورة: ${if (activeWaType == "IMAGE") "صورة الفاتورة" else "إشعار نصي"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val effectivePaid = if (isCashSale) total else (paid.toDoubleOrNull() ?: 0.0)
                    if (!isCashSale) {
                        Text(
                            "الإجمالي الكلي: ${money(total)}   |   المتبقي: ${money((total - effectivePaid).coerceAtLeast(0.0))}",
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text("الإجمالي الكلي: ${money(total)}", fontWeight = FontWeight.Bold)
                    }

                    Button(onClick = {
                        runCatching {
                            val linesToSave = if (invoiceLines.isNotEmpty()) {
                                if (selectedProduct != null) {
                                    val q = invoiceQty.toDoubleOrNull() ?: 0.0
                                    val pr = invoicePrice.toDoubleOrNull() ?: 0.0
                                    val fac = if (selectedUnitFactor > 0) selectedUnitFactor else 1.0
                                    val uName = selectedUnitName.ifBlank { selectedProduct!!.unit }
                                    if (q > 0 && pr >= 0) {
                                        invoiceLines + InvoiceDraftLine(selectedProduct!!.id, selectedProduct!!.name, uName, q, pr, fac)
                                    } else invoiceLines
                                } else invoiceLines
                            } else {
                                val p = selectedProduct ?: error("أضف صنفاً واحداً على الأقل للفاتورة")
                                val q = invoiceQty.toDoubleOrNull() ?: error("الكمية غير صحيحة")
                                val pr = invoicePrice.toDoubleOrNull() ?: error("السعر غير صحيح")
                                val fac = if (selectedUnitFactor > 0) selectedUnitFactor else 1.0
                                val uName = selectedUnitName.ifBlank { p.unit }
                                listOf(InvoiceDraftLine(p.id, p.name, uName, q, pr, fac))
                            }

                            if (isSale) {
                                linesToSave.forEach { draftLine ->
                                    val prod = products.firstOrNull { it.id == draftLine.productId }
                                    val unitCost = (prod?.cost ?: 0.0) * draftLine.unitFactor
                                    if ((draftLine.unitPrice * rateFor(invoiceCurrency)) + 0.000001 < unitCost) {
                                        error("مرفوض: لا يمكن بيع (${draftLine.productName} - ${draftLine.unit}) بسعر (${money(draftLine.unitPrice)}) أقل من سعر التكلفة (${money(unitCost / rateFor(invoiceCurrency))} ${invoiceCurrency})")
                                    }
                                }
                            }
                            val invTotal = linesToSave.sumOf { it.qty * it.unitPrice }
                            val paidAmt = if (isCashSale) invTotal else (paid.toDoubleOrNull() ?: error("المبلغ المدفوع غير صحيح"))
                            val activeEditId = editingInvoiceId
                            val number = if (activeEditId != null) {
                                db.updateMultiItemInvoice(
                                    invoiceId = activeEditId,
                                    partyId = selectedParty?.id,
                                    lines = linesToSave,
                                    paid = paidAmt,
                                    currencyCode = invoiceCurrency,
                                    exchangeRate = rateFor(invoiceCurrency)
                                )
                            } else {
                                db.createMultiItemInvoice(
                                    type = if (isSale) "SALE" else "PURCHASE",
                                    partyId = selectedParty?.id,
                                    lines = linesToSave,
                                    paid = paidAmt,
                                    currencyCode = invoiceCurrency,
                                    exchangeRate = rateFor(invoiceCurrency)
                                )
                            }
                            Triple(number, linesToSave, Pair(paidAmt, invTotal))
                        }.onSuccess { (number, savedLines, amounts) ->
                            val (paidAmt, invTotal) = amounts
                            val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
                            val partyName = selectedParty?.name ?: "نقدي"
                            val custPhone = selectedParty?.phone.orEmpty()
                            val remAmt = (invTotal - paidAmt).coerceAtLeast(0.0)
                            val itemsBrief = savedLines.joinToString("، ") { "${it.productName} (${it.unit} × ${qtyText(it.qty)})" }
                            val notifyMsg = buildFormattedTextWithStoreHeader(
                                context = context,
                                prefs = prefs,
                                storeName = storeName,
                                body = if (isSale) {
                                    "فاتورة بيع رقم $number\nالعميل: $partyName\nالأصناف: $itemsBrief\nالإجمالي: ${money(invTotal)} $invoiceCurrency\nالمدفوع: ${money(paidAmt)}\nالمتبقي: ${money(remAmt)}"
                                } else {
                                    "فاتورة شراء رقم $number\nالمورد: $partyName\nالأصناف: $itemsBrief\nالإجمالي: ${money(invTotal)} $invoiceCurrency\nالمدفوع: ${money(paidAmt)}\nالمتبقي: ${money(remAmt)}"
                                }
                            )

                            onSetPendingInvoiceNotify(
                                PendingInvoiceNotification(
                                    phone = custPhone,
                                    text = notifyMsg,
                                    invoiceNumber = number,
                                    isSale = isSale,
                                    partyName = partyName,
                                    lines = savedLines,
                                    total = invTotal,
                                    paid = paidAmt,
                                    currencyCode = invoiceCurrency
                                )
                            )
                            onUpdateNotify(custPhone, notifyMsg)

                            invoiceLines = emptyList()
                            selectedProduct = null
                            val opMsg = if (isSale) {
                                "فاتورة بيع ($number) للعميل: $partyName بقيمة ${money(invTotal)} $invoiceCurrency"
                            } else {
                                "فاتورة شراء ($number) من المورد: $partyName بقيمة ${money(invTotal)} $invoiceCurrency"
                            }

                            if (printAfterSave) {
                                runCatching {
                                    printMultiItemInvoiceReceipt(
                                        context = context,
                                        number = number,
                                        type = if (isSale) "SALE" else "PURCHASE",
                                        party = partyName,
                                        lines = savedLines,
                                        paid = paidAmt,
                                        prefs = prefs,
                                        currencyCode = invoiceCurrency
                                    )
                                }.onFailure {
                                    showCenteredError(context, "تم ترحيل الفاتورة لكن تعذرت الطباعة: ${it.message}")
                                }
                            }

                            onSaved(opMsg)
                        }.onFailure { error = it.message ?: "تعذر إنشاء الفاتورة" }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (printAfterSave) "حفظ وترحيل وطباعة الفاتورة" else "حفظ وترحيل الفاتورة وإرسال الواتساب")
                    }
                }

                "sales", "purchases" -> {
                    val list = remember(revision, screen) { db.invoices(if (screen == "sales") "SALE" else "PURCHASE") }
                    Text("آخر الفواتير (${list.size})", fontWeight = FontWeight.Bold)
                    list.forEach { inv ->
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(inv.number, fontWeight = FontWeight.Bold)
                                    OutlinedButton(onClick = {
                                        onStartEditInvoice(inv.id, if (screen == "sales") "sale" else "purchase")
                                    }) {
                                        Text("تعديل الفاتورة")
                                    }
                                }
                                Text(inv.product)
                                Text("${inv.party.ifBlank { "بدون حساب" }} | ${inv.date}")
                                Text("الإجمالي ${money(inv.total)} ${inv.currencyCode} — المدفوع ${money(inv.paid)} — المتبقي ${money(inv.total - inv.paid)}")
                            }
                        }
                    }
                }

                "cash" -> {
                    Text("تسجيل سند قبض أو صرف", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("الأرصدة المستقلة حسب العملة", fontWeight = FontWeight.Bold)
                    val balancesByCurrency = db.cashBalancesByCurrency()
                    listOf("YER" to "ريال يمني", "SAR" to "ريال سعودي", "USD" to "دولار أمريكي").forEach { (code, label) ->
                        Text("$label: ${money(balancesByCurrency[code] ?: 0.0)}")
                    }
                    Text("عملة السند", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("YER" to "يمني", "SAR" to "سعودي", "USD" to "دولار").forEach { (code, label) ->
                            FilterChip(selected = cashCurrency == code, onClick = { cashCurrency = code; cashAmount = "" }, label = { Text(label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            cashType = "IN"
                            cashPartyMode = "CUSTOMER"
                            selectedParty = null
                        }, modifier = Modifier.weight(1f)) {
                            Text(if (cashType == "IN") "✓ سند قبض" else "سند قبض")
                        }
                        Button(onClick = {
                            cashType = "OUT"
                            cashPartyMode = "SUPPLIER"
                            selectedParty = null
                        }, modifier = Modifier.weight(1f)) {
                            Text(if (cashType == "OUT") "✓ سند صرف" else "سند صرف")
                        }
                    }

                    Text("نوع الطرف المرتبط بالسند:", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (cashType == "IN") {
                            Button(onClick = { cashPartyMode = "CUSTOMER"; selectedParty = null }, modifier = Modifier.weight(1f)) {
                                Text(if (cashPartyMode == "CUSTOMER") "✓ عميل" else "عميل")
                            }
                        } else {
                            Button(onClick = { cashPartyMode = "SUPPLIER"; selectedParty = null }, modifier = Modifier.weight(1f)) {
                                Text(if (cashPartyMode == "SUPPLIER") "✓ مورد" else "مورد")
                            }
                        }
                        Button(onClick = { cashPartyMode = "OTHER"; selectedParty = null }, modifier = Modifier.weight(1f)) {
                            Text(if (cashPartyMode == "OTHER") "✓ جهة أخرى / عام" else "جهة أخرى / عام")
                        }
                    }

                    Field("المبلغ *", cashAmount, { cashAmount = it })
                    Field("البيان / سبب السند *", note, { note = it })

                    if (cashPartyMode == "CUSTOMER") {
                        Text("اختر العميل:", fontWeight = FontWeight.Bold)
                        customers.forEach { party ->
                            TextButton(onClick = { selectedParty = party }) {
                                Text((if (selectedParty?.id == party.id) "✓ " else "") + "${party.name} — الرصيد ${money(party.balance)}")
                            }
                        }
                    } else if (cashPartyMode == "SUPPLIER") {
                        Text("اختر المورد:", fontWeight = FontWeight.Bold)
                        suppliers.forEach { party ->
                            TextButton(onClick = { selectedParty = party }) {
                                Text((if (selectedParty?.id == party.id) "✓ " else "") + "${party.name} — الرصيد ${money(party.balance)}")
                            }
                        }
                    } else {
                        Field("اسم الجهة الخارجية (اختياري)", cashExternalEntity, { cashExternalEntity = it })
                    }

                    Button(onClick = {
                        runCatching {
                            val amt = cashAmount.toDoubleOrNull() ?: error("أدخل مبلغاً صحيحاً")
                            val partyIdToLink = if (cashPartyMode == "CUSTOMER" || cashPartyMode == "SUPPLIER") {
                                selectedParty?.id ?: error(if (cashPartyMode == "CUSTOMER") "اختر العميل أولاً" else "اختر المورد أولاً")
                            } else null

                            db.addCash(
                                type = cashType,
                                amount = amt,
                                note = note,
                                partyId = partyIdToLink,
                                externalEntity = if (cashPartyMode == "OTHER") cashExternalEntity else "",
                                currencyCode = cashCurrency,
                                exchangeRate = rateFor(cashCurrency)
                            )
                            val targetLabel = selectedParty?.name ?: cashExternalEntity.trim().ifBlank { "حركة عامة" }
                            val voucherName = if (cashType == "IN") "سند قبض" else "سند صرف"
                            val partyPhoneVal = selectedParty?.phone.orEmpty()
                            val detailText = buildFormattedTextWithStoreHeader(
                                context = context,
                                prefs = settingsPrefs,
                                storeName = storeName,
                                body = "$voucherName\nالطرف: $targetLabel\nالمبلغ: ${money(amt)} ${currencyLabel(cashCurrency)}\nالبيان: ${note.trim()}"
                            )
                            Triple("$voucherName بقيمة ${money(amt)} ${currencyLabel(cashCurrency)} ($targetLabel)", partyPhoneVal, detailText)
                        }.onSuccess { (msg, pPhone, dText) ->
                            if (pPhone.isNotBlank()) {
                                onUpdateNotify(pPhone, dText)
                            }
                            cashAmount = ""
                            note = ""
                            cashExternalEntity = ""
                            selectedParty = null
                            onSaved("تم تسجيل $msg وتحديث الصندوق")
                        }.onFailure { error = it.message ?: "تعذر تسجيل السند" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وترحيل السند") }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text("آخر حركات الصندوق", fontWeight = FontWeight.Bold)
                    remember(revision) { db.cashEntries() }.forEach { e ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${if (e.type == "IN") "سند قبض" else "سند صرف"}: ${money(e.amount)} ${e.currencyCode}", fontWeight = FontWeight.Bold)
                                if (e.partyName.isNotBlank()) Text("الطرف: ${e.partyName}")
                                Text(e.note)
                                Text(e.date, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                "expenses" -> {
                    Text("تسجيل مصروفات النشاط التجاري", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("سجّل مصاريف البقالة مثل الإيجار، الكهرباء، الرواتب، النقل أو الصيانة.", style = MaterialTheme.typography.bodySmall)

                    val quickCategories = listOf("إيجار", "كهرباء ومياه", "رواتب وعمال", "نقل وتوصيل", "صيانة", "مصروفات عامة")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        quickCategories.take(3).forEach { cat ->
                            OutlinedButton(onClick = { expenseCategory = cat }, modifier = Modifier.weight(1f)) {
                                Text(if (expenseCategory == cat) "✓ $cat" else cat)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        quickCategories.drop(3).forEach { cat ->
                            OutlinedButton(onClick = { expenseCategory = cat }, modifier = Modifier.weight(1f)) {
                                Text(if (expenseCategory == cat) "✓ $cat" else cat)
                            }
                        }
                    }

                    Field("بيان المصروف *", expenseTitle, { expenseTitle = it })
                    Field("تصنيف المصروف", expenseCategory, { expenseCategory = it })
                    Field("المبلغ *", expenseAmount, { expenseAmount = it })
                    Field("الجهة المستفيدة (اختياري)", expenseParty, { expenseParty = it })
                    Field("ملاحظات إضافية (اختياري)", expenseNote, { expenseNote = it })

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("خصم المبلغ مباشرة من الصندوق النقدي", modifier = Modifier.weight(1f))
                        Switch(checked = expenseFromCash, onCheckedChange = { expenseFromCash = it })
                    }

                    Button(onClick = {
                        runCatching {
                            val amt = expenseAmount.toDoubleOrNull() ?: error("أدخل مبلغ المصروف بشكل صحيح")
                            val savedTitle = expenseTitle.trim()
                            db.addExpense(
                                title = savedTitle,
                                category = expenseCategory,
                                amount = amt,
                                partyName = expenseParty,
                                fromCash = expenseFromCash,
                                note = expenseNote,
                                currencyCode = cashCurrency,
                                exchangeRate = rateFor(cashCurrency)
                            )
                            "مصروف ($savedTitle) بقيمة ${money(amt)}"
                        }.onSuccess { msg ->
                            expenseTitle = ""
                            expenseAmount = ""
                            expenseParty = ""
                            expenseNote = ""
                            onSaved("تم تسجيل $msg")
                        }.onFailure { error = it.message ?: "تعذر تسجيل المصروف" }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("حفظ المصروف")
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    val recentExpenses = remember(revision) { db.expenses() }
                    Text("آخر المصروفات المسجلة (${recentExpenses.size})", fontWeight = FontWeight.Bold)
                    recentExpenses.forEach { exp ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${exp.title} [${exp.category}] — ${money(exp.amount)} ${exp.currencyCode}", fontWeight = FontWeight.Bold)
                                if (exp.partyName.isNotBlank()) Text("الجهة: ${exp.partyName}")
                                Text("${if (exp.fromCash) "مدفوع من الصندوق" else "مستحق / غير نقدي"} | ${exp.date}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                "journal_vouchers" -> {
                    Text("سندات القيود اليومية", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("كل سند يُرحّل إلى دفتر اليومية بقيد متوازن: مدين ودائن. العملة المستخدمة حالياً هي الريال اليمني.")

                    Field("بيان القيد *", journalDescription, { journalDescription = it })
                    Field("رقم المرجع (اختياري)", journalReference, { journalReference = it })
                    Field("الحساب المدين *", journalDebitAccount, { journalDebitAccount = it })
                    Field("الحساب الدائن *", journalCreditAccount, { journalCreditAccount = it })
                    Field("المبلغ بالريال اليمني *", journalAmount, { journalAmount = it })

                    Button(
                        onClick = {
                            runCatching {
                                val amountValue = journalAmount.toDoubleOrNull()
                                    ?: error("أدخل مبلغ القيد بشكل صحيح")
                                db.createJournalVoucher(
                                    description = journalDescription,
                                    reference = journalReference,
                                    debitAccount = journalDebitAccount,
                                    creditAccount = journalCreditAccount,
                                    amount = amountValue
                                )
                            }.onSuccess { number ->
                                journalDescription = ""
                                journalReference = ""
                                journalDebitAccount = ""
                                journalCreditAccount = ""
                                journalAmount = ""
                                onSaved("تم ترحيل سند القيد $number بنجاح")
                            }.onFailure {
                                error = it.message ?: "تعذر حفظ سند القيد"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ وترحيل سند القيد")
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("سجل سندات القيود", fontWeight = FontWeight.Bold)

                    val vouchers = remember(revision) { db.journalVouchers() }
                    if (vouchers.isEmpty()) {
                        Text("لا توجد سندات قيود مسجلة حتى الآن")
                    }
                    vouchers.forEach { voucher ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${voucher.number} — ${voucher.description}", fontWeight = FontWeight.Bold)
                                Text("مدين: ${voucher.debitAccount}")
                                Text("دائن: ${voucher.creditAccount}")
                                Text("المبلغ: ${money(voucher.amount)} ريال يمني")
                                if (voucher.reference.isNotBlank()) Text("المرجع: ${voucher.reference}")
                                Text(voucher.date, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                "settlements" -> {
                    Text("تحصيل وسداد الأرصدة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { settlementType = "CUSTOMER"; selectedParty = null; settlementSearch = ""; showSettlementSearch = false }) { Text(if (settlementType == "CUSTOMER") "✓ تحصيل عميل" else "تحصيل عميل") }
                        Button(onClick = { settlementType = "SUPPLIER"; selectedParty = null; settlementSearch = ""; showSettlementSearch = false }) { Text(if (settlementType == "SUPPLIER") "✓ سداد مورد" else "سداد مورد") }
                    }
                    val settlementParties = if (settlementType == "CUSTOMER") customers else suppliers
                    OutlinedButton(onClick = { showSettlementSearch = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedParty?.let { "الحساب المختار: ${it.name} — تغيير الحساب" } ?: if (settlementType == "CUSTOMER") "فتح نافذة البحث عن عميل" else "فتح نافذة البحث عن مورد")
                    }
                    selectedParty?.let { chosen ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("الحساب المختار", fontWeight = FontWeight.Bold)
                                Text(chosen.name)
                                Text("الرصيد بهذه العملة: ${money(db.partyCurrencyBalances(chosen.id)[settlementCurrency] ?: 0.0)} $settlementCurrency")
                            }
                        }
                    }
                    if (showSettlementSearch) {
                        AlertDialog(
                            onDismissRequest = { showSettlementSearch = false },
                            containerColor = ComposeColor(0xFFE8F5E9),
                            titleContentColor = ComposeColor(0xFF1B5E20),
                            title = { Text(if (settlementType == "CUSTOMER") "البحث عن عميل" else "البحث عن مورد", fontWeight = FontWeight.Bold) },
                            text = {
                                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Field("الاسم أو رقم الهاتف", settlementSearch, { settlementSearch = it })
                                    val matches = if (settlementSearch.isBlank()) emptyList() else settlementParties.filter {
                                        it.name.contains(settlementSearch.trim(), ignoreCase = true) || it.phone.contains(settlementSearch.trim())
                                    }.take(30)
                                    if (settlementSearch.isBlank()) Text("أدخل جزءاً من الاسم أو رقم الهاتف لعرض النتائج")
                                    if (settlementSearch.isNotBlank() && matches.isEmpty()) Text("لا توجد نتائج مطابقة")
                                    matches.forEach { party ->
                                        TextButton(onClick = {
                                            selectedParty = party
                                            showSettlementSearch = false
                                        }, modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.fillMaxWidth()) {
                                                Text(party.name, fontWeight = FontWeight.Bold)
                                                Text("الرصيد: ${money(db.partyCurrencyBalances(party.id)[settlementCurrency] ?: 0.0)} $settlementCurrency", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = { TextButton(onClick = { showSettlementSearch = false }) { Text("إغلاق") } },
                            dismissButton = { TextButton(onClick = { settlementSearch = "" }) { Text("مسح البحث") } }
                        )
                    }
                    Text("عملة التحصيل / السداد", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("YER" to "يمني", "SAR" to "سعودي", "USD" to "دولار").forEach { (code, label) ->
                            FilterChip(selected = settlementCurrency == code, onClick = { settlementCurrency = code; settlementAmount = "" }, label = { Text(label) })
                        }
                    }
                    Field("مبلغ التحصيل / السداد (${currencyLabel(settlementCurrency)})", settlementAmount, { settlementAmount = it })
                    Button(onClick = {
                        runCatching {
                            val p = selectedParty ?: error("اختر الحساب أولاً")
                            val amt = settlementAmount.toDoubleOrNull() ?: error("أدخل المبلغ بشكل صحيح")
                            db.settleParty(p.id, amt, settlementCurrency, rateFor(settlementCurrency))
                            val action = if (settlementType == "CUSTOMER") "تحصيل من العميل" else "سداد للمورد"
                            val notifyBody = buildFormattedTextWithStoreHeader(
                                context = context,
                                prefs = settingsPrefs,
                                storeName = storeName,
                                body = "$action: ${p.name}\nالمبلغ: ${money(amt)} ${currencyLabel(settlementCurrency)}"
                            )
                            Triple("$action ${p.name} بقيمة ${money(amt)} ${currencyLabel(settlementCurrency)}", p.phone, notifyBody)
                        }.onSuccess { (msg, pPhone, notifyBody) ->
                            if (pPhone.isNotBlank()) {
                                onUpdateNotify(pPhone, notifyBody)
                            }
                            settlementAmount = ""
                            selectedParty = null
                            onSaved("تم تسجيل $msg")
                        }.onFailure { error = it.message ?: "تعذر تسجيل العملية" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("تأكيد العملية") }
                }

                "reports" -> {
                    ReportsScreenWithActions(
                        db = db,
                        prefs = settingsPrefs,
                        storeName = storeName,
                        revision = revision
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportsScreenWithActions(
    db: BaqalatiDatabase,
    prefs: SharedPreferences,
    storeName: String,
    revision: Int
) {
    val context = LocalContext.current
    val parties = remember(revision) { db.parties("CUSTOMER") + db.parties("SUPPLIER") }
    var chosenParty by remember(revision) { mutableStateOf(parties.firstOrNull()) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ReportsScreen(db = db, revision = revision)

        if (parties.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("طباعة وإرسال كشف حساب", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                parties.forEach { p ->
                    FilterChip(
                        selected = chosenParty?.id == p.id,
                        onClick = { chosenParty = p },
                        label = { Text(p.name) }
                    )
                }
            }
            chosenParty?.let { party ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            sendWhatsAppPartyStatementImage(
                                context = context,
                                prefs = prefs,
                                db = db,
                                storeName = storeName,
                                party = party
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("إرسال كشف صورة")
                    }
                    OutlinedButton(
                        onClick = {
                            printPartyStatementReceipt(
                                context = context,
                                prefs = prefs,
                                db = db,
                                storeName = storeName,
                                party = party
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("طباعة الكشف")
                    }
                }
            }
        }
    }
}

private fun buildFormattedTextWithStoreHeader(
    context: Context,
    prefs: SharedPreferences,
    storeName: String,
    body: String
): String {
    val name = storeName.ifBlank { "بقالتي" }
    val address = if (prefs.getBoolean("print_address", true)) prefs.getString("store_address", "").orEmpty() else ""
    val phone = if (prefs.getBoolean("print_phone", true)) prefs.getString("store_phone", "").orEmpty() else ""
    val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    val headerLines = buildList {
        add(name)
        if (address.isNotBlank()) add("العنوان: $address")
        if (phone.isNotBlank()) add("هاتف: $phone")
        add("التاريخ والوقت: $now")
        add("--------------------")
    }
    return headerLines.joinToString("\n") + "\n" + body
}

private fun buildPartyStatementBitmap(
    context: Context,
    prefs: SharedPreferences,
    db: BaqalatiDatabase,
    storeName: String,
    party: Party
): Bitmap {
    val entries = runCatching { db.partyStatement(party.id) }.getOrDefault(emptyList())
    val width = 820
    val rowHeight = 68
    val height = (300 + entries.size.coerceAtLeast(1) * rowHeight + 160).coerceAtLeast(640)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.parseColor("#F4F6F9"))

    val cardPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
    val headerPaint = Paint().apply { color = Color.parseColor("#1E3A8A"); isAntiAlias = true }
    val borderPaint = Paint().apply { color = Color.parseColor("#E2E8F0"); style = Paint.Style.STROKE; strokeWidth = 2f; isAntiAlias = true }
    val dividerPaint = Paint().apply { color = Color.parseColor("#E5E7EB"); strokeWidth = 1.5f; isAntiAlias = true }

    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, cardPaint)
    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, borderPaint)
    canvas.drawRoundRect(24f, 24f, width - 24f, 185f, 24f, 24f, headerPaint)
    canvas.drawRect(24f, 145f, width - 24f, 185f, headerPaint)

    val customLogo = StoreBranding.loadCustomLogoBitmap(context, prefs)
    val logoSize = 82
    if (customLogo != null) {
        val scaled = Bitmap.createScaledBitmap(customLogo, logoSize, logoSize, true)
        canvas.drawBitmap(scaled, width - 48f - logoSize, 46f, null)
    }

    val titlePaint = Paint().apply {
        color = Color.WHITE; textSize = 31f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val subPaint = Paint().apply {
        color = Color.parseColor("#E2E8F0"); textSize = 20f; textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val datePaint = Paint().apply {
        color = Color.WHITE; textSize = 19f; textAlign = Paint.Align.LEFT; isAntiAlias = true
    }

    val rightX = if (customLogo != null) width - 148f else width - 48f
    canvas.drawText(storeName.ifBlank { "بقالتي" }, rightX, 74f, titlePaint)
    val address = if (prefs.getBoolean("print_address", true)) prefs.getString("store_address", "").orEmpty() else ""
    val phone = if (prefs.getBoolean("print_phone", true)) prefs.getString("store_phone", "").orEmpty() else ""
    val contact = listOfNotNull(address.takeIf { it.isNotBlank() }, phone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" }).joinToString("  |  ")
    if (contact.isNotBlank()) canvas.drawText(contact, rightX, 112f, subPaint)
    canvas.drawText("كشف حساب: ${party.name}", rightX, 152f, subPaint)
    canvas.drawText(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), 48f, 152f, datePaint)

    var y = 228f
    val partyPaint = Paint().apply {
        color = Color.parseColor("#0F172A"); textSize = 22f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.RIGHT; isAntiAlias = true
    }
    val balPaint = Paint().apply {
        color = Color.parseColor("#1E3A8A"); textSize = 23f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.LEFT; isAntiAlias = true
    }
    canvas.drawText("الحساب: ${party.name}${if (party.phone.isNotBlank()) " (${party.phone})" else ""}", width - 48f, y, partyPaint)
    canvas.drawText("الرصيد: ${money(party.balance)}", 48f, y, balPaint)
    y += 28f
    canvas.drawLine(44f, y, width - 44f, y, dividerPaint)
    y += 36f

    val descPaint = Paint().apply { color = Color.parseColor("#0F172A"); textSize = 19f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val subRowPaint = Paint().apply { color = Color.parseColor("#64748B"); textSize = 17f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
    val amtPaint = Paint().apply { color = Color.parseColor("#1E3A8A"); textSize = 19f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.LEFT; isAntiAlias = true }

    if (entries.isEmpty()) {
        canvas.drawText("لا توجد حركات مسجلة لهذا الحساب حتى الآن", width - 56f, y, descPaint)
    } else {
        entries.forEach { row ->
            val label = row.description
            val rowAmount = if (row.increase > 0) row.increase else row.decrease
            val amtText = money(rowAmount)
            canvas.drawText(label, width - 56f, y, descPaint)
            canvas.drawText("${row.date} | الرصيد: ${money(row.balance)}", width - 56f, y + 24f, subRowPaint)
            canvas.drawText(amtText, 56f, y + 10f, amtPaint)
            y += rowHeight.toFloat()
            canvas.drawLine(52f, y - 14f, width - 52f, y - 14f, dividerPaint)
        }
    }

    val footer = prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty().ifBlank { "شكراً لتعاملكم معنا" }
    val footerPaint = Paint().apply { color = Color.parseColor("#475569"); textSize = 20f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
    canvas.drawText(footer, width / 2f, height - 44f, footerPaint)

    return bitmap
}

private fun sendWhatsAppPartyStatementImage(
    context: Context,
    prefs: SharedPreferences,
    db: BaqalatiDatabase,
    storeName: String,
    party: Party
) {
    runCatching {
        val bmp = buildPartyStatementBitmap(context, prefs, db, storeName, party)
        val dir = File(context.cacheDir, "statements").apply { mkdirs() }
        val file = File(dir, "statement_${party.id}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            out.flush()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val normalized = normalizePhoneForMessaging(party.phone)
            if (normalized.isNotBlank()) {
                putExtra("jid", "$normalized@s.whatsapp.net")
            }
        }
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        val targetPkg = whatsappPackages.firstOrNull { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (targetPkg != null) {
            intent.`package` = targetPkg
            context.startActivity(intent)
        } else {
            context.startActivity(Intent.createChooser(intent, "إرسال كشف الحساب عبر واتساب").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }.onFailure {
        showCenteredError(context, "تعذر إرسال صورة كشف الحساب: ${it.message}")
    }
}

private fun printPartyStatementReceipt(
    context: Context,
    prefs: SharedPreferences,
    db: BaqalatiDatabase,
    storeName: String,
    party: Party
) {
    runCatching {
        val entries = runCatching { db.partyStatement(party.id) }.getOrDefault(emptyList())
        val lines = entries.mapIndexed { i, e ->
            val amt = if (e.increase > 0) e.increase else e.decrease
            InvoiceDraftLine(
                productId = i.toLong() + 1L,
                productName = e.description,
                unit = "حركة",
                qty = 1.0,
                unitPrice = amt,
                unitFactor = 1.0
            )
        }.ifEmpty {
            listOf(
                InvoiceDraftLine(
                    productId = 1L,
                    productName = "رصيد الحساب",
                    unit = "حساب",
                    qty = 1.0,
                    unitPrice = party.balance,
                    unitFactor = 1.0
                )
            )
        }
        printMultiItemInvoiceReceipt(
            context = context,
            number = "STMT-${party.id}",
            type = "SALE",
            party = "${storeName.ifBlank { "بقالتي" }} — ${party.name}",
            lines = lines,
            paid = 0.0,
            prefs = prefs,
            currencyCode = prefs.getString("default_cash_currency", "YER") ?: "YER"
        )
    }.onFailure {
        showCenteredError(context, "تعذرت طباعة كشف الحساب: ${it.message}")
    }
}

@Composable private fun Field(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onValue, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
}

@Composable private fun ProductRow(p: Product, isSelectedForEdit: Boolean = false, onEdit: () -> Unit = {}) {
    Card(
        Modifier.fillMaxWidth().clickable { onEdit() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectedForEdit) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("${p.name} [${p.category}]", fontWeight = FontWeight.Bold)
                Text("${p.sku.ifBlank { "بدون باركود" }} | ${qtyText(p.qty)} ${p.unit} | تكلفة ${money(p.cost)} | بيع ${money(p.price)}")
                if (p.extraUnits.isNotEmpty()) {
                    Text(
                        "وحدات إضافية: " + p.extraUnits.joinToString("، ") { "${it.unitName} (×${qtyText(it.factor)} - ${money(it.price)})" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            TextButton(onClick = onEdit) {
                Text("تعديل", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)
private fun qtyText(value: Double): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

private fun normalizePhoneForMessaging(rawPhone: String): String {
    val digits = rawPhone.filter { it.isDigit() }
    return when {
        digits.startsWith("00967") -> digits.removePrefix("00")
        digits.startsWith("967") -> digits
        digits.startsWith("7") && digits.length == 9 -> "967$digits"
        else -> digits
    }
}

private fun buildStyledInvoiceBitmap(
    context: Context,
    prefs: SharedPreferences,
    storeName: String,
    invoiceNumber: String,
    isSale: Boolean,
    partyName: String,
    lines: List<InvoiceDraftLine>,
    total: Double,
    paid: Double,
    currencyCode: String
): Bitmap {
    val width = 820
    val rowHeight = 68
    val headerBlockHeight = 250
    val summaryBlockHeight = 250
    val height = (headerBlockHeight + (lines.size.coerceAtLeast(1) * rowHeight) + summaryBlockHeight).coerceAtLeast(680)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    canvas.drawColor(Color.parseColor("#F4F6F9"))

    val cardPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
    }
    val headerBgPaint = Paint().apply {
        color = if (isSale) Color.parseColor("#14532D") else Color.parseColor("#1E3A8A")
        isAntiAlias = true
    }
    val accentBgPaint = Paint().apply {
        color = Color.parseColor("#F8FAFC")
        isAntiAlias = true
    }
    val borderPaint = Paint().apply {
        color = Color.parseColor("#E2E8F0")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }
    val dividerPaint = Paint().apply {
        color = Color.parseColor("#E5E7EB")
        strokeWidth = 1.5f
        isAntiAlias = true
    }

    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, cardPaint)
    canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 24f, 24f, borderPaint)

    canvas.drawRoundRect(24f, 24f, width - 24f, 185f, 24f, 24f, headerBgPaint)
    canvas.drawRect(24f, 145f, width - 24f, 185f, headerBgPaint)

    val customLogo = StoreBranding.loadCustomLogoBitmap(context, prefs)
    val logoSize = 84
    if (customLogo != null) {
        val scaledLogo = Bitmap.createScaledBitmap(customLogo, logoSize, logoSize, true)
        canvas.drawBitmap(scaledLogo, width - 48f - logoSize, 46f, null)
    }

    val storeTitlePaint = Paint().apply {
        color = Color.WHITE
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val subHeaderPaint = Paint().apply {
        color = Color.parseColor("#E2E8F0")
        textSize = 20f
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }

    val titleRightX = if (customLogo != null) width - 148f else width - 48f
    val displayStoreName = storeName.ifBlank { "بقالتي" }
    canvas.drawText(displayStoreName, titleRightX, 74f, storeTitlePaint)

    val address = if (prefs.getBoolean("print_address", true)) prefs.getString("store_address", "").orEmpty() else ""
    val phone1 = if (prefs.getBoolean("print_phone", true)) prefs.getString("store_phone", "").orEmpty() else ""
    val contactLine = listOfNotNull(
        address.takeIf { it.isNotBlank() },
        phone1.takeIf { it.isNotBlank() }?.let { "هاتف: $it" }
    ).joinToString("  |  ")
    if (contactLine.isNotBlank()) {
        canvas.drawText(contactLine, titleRightX, 112f, subHeaderPaint)
    }

    val nowStamp = SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US).format(Date())
    val docTypeLabel = if (isSale) {
        prefs.getString("invoice_title_sale", "فاتورة مبيعات").orEmpty().ifBlank { "فاتورة مبيعات" }
    } else {
        prefs.getString("invoice_title_purchase", "فاتورة مشتريات").orEmpty().ifBlank { "فاتورة مشتريات" }
    }
    canvas.drawText("$docTypeLabel #$invoiceNumber", titleRightX, 152f, subHeaderPaint)

    val datePaint = Paint().apply {
        color = Color.WHITE
        textSize = 19f
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }
    canvas.drawText(nowStamp, 48f, 152f, datePaint)

    var y = 224f
    val partyLabelPaint = Paint().apply {
        color = Color.parseColor("#0F172A")
        textSize = 23f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val partyTitle = if (isSale) "العميل: $partyName" else "المورد: $partyName"
    canvas.drawText(partyTitle, width - 48f, y, partyLabelPaint)

    val currencyBadgePaint = Paint().apply {
        color = Color.parseColor("#334155")
        textSize = 21f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }
    canvas.drawText("العملة: $currencyCode", 48f, y, currencyBadgePaint)

    y += 22f
    canvas.drawLine(44f, y, width - 44f, y, dividerPaint)
    y += 32f

    canvas.drawRoundRect(44f, y - 24f, width - 44f, y + 18f, 10f, 10f, accentBgPaint)
    val tableHeaderRight = Paint().apply {
        color = Color.parseColor("#1E293B")
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val tableHeaderLeft = Paint().apply {
        color = Color.parseColor("#1E293B")
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }
    canvas.drawText("الصنف والوحدة", width - 60f, y + 4f, tableHeaderRight)
    canvas.drawText("الإجمالي", 60f, y + 4f, tableHeaderLeft)
    y += 42f

    val itemNamePaint = Paint().apply {
        color = Color.parseColor("#0F172A")
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val itemSubPaint = Paint().apply {
        color = Color.parseColor("#64748B")
        textSize = 19f
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val itemTotalPaint = Paint().apply {
        color = Color.parseColor("#0F172A")
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }

    lines.forEach { line ->
        val subTotal = line.qty * line.unitPrice
        canvas.drawText("${line.productName} (${line.unit})", width - 60f, y, itemNamePaint)
        canvas.drawText("${qtyText(line.qty)} × ${money(line.unitPrice)}", width - 60f, y + 26f, itemSubPaint)
        canvas.drawText("${money(subTotal)} $currencyCode", 60f, y + 10f, itemTotalPaint)
        y += 56f
        canvas.drawLine(56f, y - 10f, width - 56f, y - 10f, dividerPaint)
    }

    y += 14f
    val rem = (total - paid).coerceAtLeast(0.0)
    canvas.drawRoundRect(44f, y - 10f, width - 44f, y + 132f, 16f, 16f, accentBgPaint)
    canvas.drawRoundRect(44f, y - 10f, width - 44f, y + 132f, 16f, 16f, borderPaint)

    val summaryLabelPaint = Paint().apply {
        color = Color.parseColor("#334155")
        textSize = 22f
        textAlign = Paint.Align.RIGHT
        isAntiAlias = true
    }
    val summaryValuePaint = Paint().apply {
        color = Color.parseColor("#0F172A")
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }
    val totalValuePaint = Paint().apply {
        color = Color.parseColor("#14532D")
        textSize = 25f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        isAntiAlias = true
    }

    canvas.drawText("الإجمالي الكلي", width - 64f, y + 26f, partyLabelPaint)
    canvas.drawText("${money(total)} $currencyCode", 64f, y + 26f, totalValuePaint)

    canvas.drawText("المدفوع", width - 64f, y + 64f, summaryLabelPaint)
    canvas.drawText("${money(paid)} $currencyCode", 64f, y + 64f, summaryValuePaint)

    canvas.drawText("المتبقي", width - 64f, y + 102f, summaryLabelPaint)
    canvas.drawText("${money(rem)} $currencyCode", 64f, y + 102f, summaryValuePaint)

    val footerText = prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty().ifBlank { "شكراً لتعاملكم معنا" }
    val footerPaint = Paint().apply {
        color = Color.parseColor("#475569")
        textSize = 20f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    canvas.drawText(footerText, width / 2f, height - 46f, footerPaint)

    return bitmap
}

private fun sendWhatsAppInvoiceImage(
    context: Context,
    prefs: SharedPreferences,
    storeName: String,
    invoiceNumber: String,
    isSale: Boolean,
    partyName: String,
    lines: List<InvoiceDraftLine>,
    total: Double,
    paid: Double,
    currencyCode: String,
    rawPhone: String
) {
    runCatching {
        val bmp = buildStyledInvoiceBitmap(
            context = context,
            prefs = prefs,
            storeName = storeName,
            invoiceNumber = invoiceNumber,
            isSale = isSale,
            partyName = partyName,
            lines = lines,
            total = total,
            paid = paid,
            currencyCode = currencyCode
        )
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val file = File(dir, "invoice_$invoiceNumber.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
            out.flush()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val normalized = normalizePhoneForMessaging(rawPhone)
            if (normalized.isNotBlank()) {
                putExtra("jid", "$normalized@s.whatsapp.net")
            }
        }
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        val targetPkg = whatsappPackages.firstOrNull { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (targetPkg != null) {
            intent.`package` = targetPkg
            context.startActivity(intent)
        } else {
            context.startActivity(Intent.createChooser(intent, "إرسال صورة الفاتورة عبر واتساب").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }.onFailure {
        showCenteredError(context, "تعذر إرسال صورة الفاتورة: ${it.message}")
    }
}

private fun sendWhatsAppNotification(context: Context, rawPhone: String, text: String) {
    val phone = normalizePhoneForMessaging(rawPhone)
    val encodedText = Uri.encode(text)
    val url = if (phone.isNotBlank()) {
        "https://wa.me/$phone?text=$encodedText"
    } else {
        "https://wa.me/?text=$encodedText"
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        val targetPkg = whatsappPackages.firstOrNull { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (targetPkg != null) {
            intent.`package` = targetPkg
        }
        context.startActivity(intent)
    }.onFailure {
        showCenteredError(context, "تعذر فتح واتساب")
    }
}

private fun sendSmsNotification(context: Context, rawPhone: String, text: String) {
    val digits = rawPhone.filter { it.isDigit() || it == '+' }
    if (digits.isBlank()) {
        showCenteredError(context, "لا يوجد رقم هاتف مسجل")
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits"))
        intent.putExtra("sms_body", text)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        showCenteredError(context, "تعذر فتح تطبيق الرسائل النصية")
    }
}
