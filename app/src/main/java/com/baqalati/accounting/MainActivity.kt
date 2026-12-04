package com.baqalati.accounting

import android.Manifest
import android.app.Activity
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var database: BaqalatiDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        NotificationsHelper.ensureChannel(this)
        database = BaqalatiDatabase(this)
        setContent {
            MaterialTheme {
                BaqalatiApp(
                    database,
                    getSharedPreferences("baqalati_settings", MODE_PRIVATE)
                )
            }
        }
    }
    override fun onDestroy() { if (::database.isInitialized) database.close(); super.onDestroy() }
}

private data class MenuItem(val title: String, val description: String, val screen: String)
private val menuItems = listOf(
    MenuItem("الأصناف والمخزون", "إضافة وتعديل الأصناف ومتابعة الكميات", "products"),
    MenuItem("فاتورة بيع جديدة", "بيع صنف أو أكثر وتحديث المخزون والصندوق", "sale"),
    MenuItem("فواتير المبيعات", "سجل آخر فواتير البيع", "sales"),
    MenuItem("فاتورة شراء جديدة", "شراء صنف أو أكثر وتحديث المخزون والمورد", "purchase"),
    MenuItem("فواتير المشتريات", "سجل آخر فواتير الشراء", "purchases"),
    MenuItem("العملاء والديون", "البحث عن عميل وعرض حسابه وكشف حسابه", "customers"),
    MenuItem("الموردون", "حسابات الموردين والأرصدة المستحقة", "suppliers"),
    MenuItem("الصندوق والسندات", "سندات القبض والصرف وربطها بالعميل أو المورد", "cash"),
    MenuItem("مصروفات النشاط التجاري", "تسجيل ومتابعة مصروفات البقالة والتشغيل", "expenses"),
    MenuItem("تحصيل وسداد الديون", "تحصيل أرصدة العملاء وسداد الموردين", "settlements"),
    MenuItem("التقارير التفصيلية", "فواتير المبيعات والمشتريات وكشف الحساب والمصروفات", "reports"),
    MenuItem("بيانات وشعار البقالة", "اختيار اسم وشعار المحل وبيانات التواصل", "store"),
    MenuItem("الإعدادات", "العملة وتنسيق الفواتير", "settings"),
    MenuItem("النسخ الاحتياطي", "حفظ نسخة أو استعادة بيانات البقالة", "backup")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaqalatiApp(db: BaqalatiDatabase, prefs: SharedPreferences) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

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
        revision++
        message = opDetails
        screen = targetScreen
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
                    modifier = Modifier.padding(padding),
                    onSaved = { text ->
                        triggerOperationFeedback("تحديث الإعدادات", text, "home")
                    }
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
                    modifier = Modifier.padding(padding),
                    onSaved = { text ->
                        val nextScreen = if (screen == "products") "products" else "home"
                        triggerOperationFeedback("عملية جديدة في $storeName", text, nextScreen)
                    }
                )
            }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(Modifier.padding(20.dp)) {
                if (customLogoBitmap != null) {
                    Image(
                        bitmap = customLogoBitmap.asImageBitmap(),
                        contentDescription = storeName,
                        modifier = Modifier.size(68.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(6.dp))
                } else if (useFallbackLogo) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_baqalati_logo),
                        contentDescription = storeName,
                        modifier = Modifier.size(68.dp),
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
                Spacer(Modifier.height(6.dp))
                Text(
                    "تابع مبيعاتك ومشترياتك ومصروفاتك وحسابات عملائك من مكان واحد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { onOpen("store") }) {
                    Text("تخصيص اسم وشعار المحل")
                }
            }
        }

        if (message.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Text(
                    message,
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            "ملخص النشاط",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("مبيعات اليوم", money(summary.todaySales), Modifier.weight(1f))
            MetricCard("الصندوق", money(summary.cash), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("قيمة المخزون", money(summary.stockValue), Modifier.weight(1f))
            MetricCard("نقص المخزون", summary.lowStock.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("ديون العملاء", money(summary.customerDebt), Modifier.weight(1f))
            MetricCard("مستحقات الموردين", money(summary.supplierDebt), Modifier.weight(1f))
        }

        Text(
            "العمليات السريعة",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickActionCard("🛒", "فاتورة بيع", Modifier.weight(1f)) {
                onOpen("sale")
            }
            QuickActionCard("📦", "فاتورة شراء", Modifier.weight(1f)) {
                onOpen("purchase")
            }
            QuickActionCard("🧾", "مصروفات", Modifier.weight(1f)) {
                onOpen("expenses")
            }
        }

        Text(
            "جميع الخدمات",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        menuItems.forEach { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(item.screen) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "‹",
                        fontSize = 26.sp,
                        color = MaterialTheme.colorScheme.primary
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
        ) {
            Text(symbol, fontSize = 23.sp)
            Spacer(Modifier.height(7.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer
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
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }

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
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    var currency by remember { mutableStateOf(prefs.getString("currency_name", "ريال يمني").orEmpty()) }
    var receiptFooter by remember { mutableStateOf(prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty()) }
    var saleInvoiceTitle by remember { mutableStateOf(prefs.getString("invoice_title_sale", "فاتورة مبيعات").orEmpty()) }
    var purchaseInvoiceTitle by remember { mutableStateOf(prefs.getString("invoice_title_purchase", "فاتورة مشتريات").orEmpty()) }
    var paperSize by remember { mutableStateOf(prefs.getString("paper_size", "A4").orEmpty()) }
    var showAddress by remember { mutableStateOf(prefs.getBoolean("print_address", true)) }
    var showPhone by remember { mutableStateOf(prefs.getBoolean("print_phone", true)) }
    var error by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("إعدادات التطبيق", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Field("اسم العملة", currency, { currency = it })
        Field("عنوان فاتورة البيع", saleInvoiceTitle, { saleInvoiceTitle = it })
        Field("عنوان فاتورة الشراء", purchaseInvoiceTitle, { purchaseInvoiceTitle = it })
        Field("عبارة أسفل الفاتورة", receiptFooter, { receiptFooter = it })
        Text("حجم الورق", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { paperSize = "A4" }) { Text(if (paperSize == "A4") "✓ A4" else "A4") }
            Button(onClick = { paperSize = "RECEIPT" }) { Text(if (paperSize == "RECEIPT") "✓ إيصال" else "إيصال") }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("إظهار عنوان البقالة في الفاتورة", modifier = Modifier.weight(1f))
            Switch(checked = showAddress, onCheckedChange = { showAddress = it })
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("إظهار الهاتف في الفاتورة", modifier = Modifier.weight(1f))
            Switch(checked = showPhone, onCheckedChange = { showPhone = it })
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = {
                if (currency.isBlank()) {
                    error = "يرجى إدخال اسم العملة"
                } else {
                    prefs.edit()
                        .putString("currency_name", currency.trim())
                        .putString("receipt_footer", receiptFooter.trim())
                        .putString("invoice_title_sale", saleInvoiceTitle.trim())
                        .putString("invoice_title_purchase", purchaseInvoiceTitle.trim())
                        .putString("paper_size", paperSize)
                        .putBoolean("print_address", showAddress)
                        .putBoolean("print_phone", showPhone)
                        .apply()
                    error = ""
                    onSaved("تم حفظ الإعدادات بنجاح")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ الإعدادات")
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
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // Product form states
    var editingProduct by remember(screen) { mutableStateOf<Product?>(null) }
    var name by remember(screen) { mutableStateOf("") }
    var sku by remember(screen) { mutableStateOf("") }
    var unit by remember(screen) { mutableStateOf("حبة") }
    var cost by remember(screen) { mutableStateOf("0") }
    var price by remember(screen) { mutableStateOf("0") }
    var qty by remember(screen) { mutableStateOf("0") }
    var minQty by remember(screen) { mutableStateOf("0") }
    var productManageSearch by remember(screen) { mutableStateOf("") }

    // Party & statement states
    var phone by remember(screen) { mutableStateOf("") }
    var partySearchQuery by remember(screen) { mutableStateOf("") }
    var selectedParty by remember(screen) { mutableStateOf<Party?>(null) }
    var statementParty by remember(screen) { mutableStateOf<Party?>(null) }
    BackHandler(enabled = statementParty != null) { statementParty = null }

    // Multi-item invoice states
    var selectedProduct by remember(screen) { mutableStateOf<Product?>(null) }
    var invoiceQty by remember(screen) { mutableStateOf("1") }
    var invoicePrice by remember(screen) { mutableStateOf("") }
    var invoiceLines by remember(screen) { mutableStateOf<List<InvoiceDraftLine>>(emptyList()) }
    var paid by remember(screen) { mutableStateOf("0") }

    // Cash & settlement states
    var cashAmount by remember(screen) { mutableStateOf("") }
    var settlementAmount by remember(screen) { mutableStateOf("") }
    var settlementType by remember(screen) { mutableStateOf("CUSTOMER") }
    var cashType by remember(screen) { mutableStateOf("IN") }
    var cashPartyMode by remember(screen) { mutableStateOf("CUSTOMER") } // CUSTOMER, SUPPLIER, OTHER
    var cashExternalEntity by remember(screen) { mutableStateOf("") }
    var note by remember(screen) { mutableStateOf("") }

    // Business expenses states
    var expenseTitle by remember(screen) { mutableStateOf("") }
    var expenseCategory by remember(screen) { mutableStateOf("إيجار") }
    var expenseAmount by remember(screen) { mutableStateOf("") }
    var expenseParty by remember(screen) { mutableStateOf("") }
    var expenseFromCash by remember(screen) { mutableStateOf(true) }
    var expenseNote by remember(screen) { mutableStateOf("") }

    var error by remember(screen) { mutableStateOf("") }
    var successMessage by remember(screen) { mutableStateOf("") }
    var productSearch by remember(screen) { mutableStateOf("") }
    var productPickerExpanded by remember(screen) { mutableStateOf(false) }

    val products = remember(revision) { db.products() }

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
                val found = products.firstOrNull {
                    it.sku.equals(scanned, ignoreCase = true)
                }
                if (found == null) {
                    error = "لا يوجد صنف مسجل بهذا الباركود: $scanned"
                } else {
                    selectedProduct = found
                    invoicePrice = if (screen == "sale") found.price.toString() else found.cost.toString()
                    invoiceQty = "1"
                    productSearch = ""
                    productPickerExpanded = false
                    error = ""
                }
            }
        }
    }

    val visibleProducts = if (productSearch.isBlank()) products else products.filter {
        it.name.contains(productSearch.trim(), ignoreCase = true) ||
        it.sku.contains(productSearch.trim(), ignoreCase = true)
    }
    val customers = remember(revision) { db.parties("CUSTOMER") }
    val suppliers = remember(revision) { db.parties("SUPPLIER") }
    val isPurchase = screen == "purchase"
    val isSale = screen == "sale"
    val partyList = if (isPurchase) suppliers else customers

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
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            if (successMessage.isNotBlank()) Text(successMessage, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)

            when (screen) {
                "products" -> {
                    val isEditing = editingProduct != null
                    Text(
                        if (isEditing) "تعديل بيانات الصنف: ${editingProduct?.name}" else "إضافة صنف جديد",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Field("اسم الصنف *", name, { name = it })
                    Field("الباركود / الرمز", sku, { sku = it })
                    Button(onClick = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        barcodeScanner.launch(portraitScanOptions("وجّه الكاميرا نحو باركود الصنف"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("مسح باركود بالكاميرا") }
                    Field("الوحدة", unit, { unit = it })
                    Field("تكلفة الوحدة", cost, { cost = it })
                    Field("سعر البيع", price, { price = it })
                    Field(if (isEditing) "الكمية الحالية في المخزون" else "رصيد افتتاحي", qty, { qty = it })
                    Field("حد التنبيه", minQty, { minQty = it })

                    Button(onClick = {
                        runCatching {
                            require(name.isNotBlank()) { "أدخل اسم الصنف" }
                            val parsedCost = cost.toDoubleOrNull() ?: error("تكلفة الوحدة غير صحيحة")
                            val parsedPrice = price.toDoubleOrNull() ?: error("سعر البيع غير صحيح")
                            val parsedQty = qty.toDoubleOrNull() ?: error("الكمية غير صحيحة")
                            val parsedMinQty = minQty.toDoubleOrNull() ?: error("حد التنبيه غير صحيح")

                            val currentEdit = editingProduct
                            val savedName = name.trim()
                            if (currentEdit != null) {
                                db.updateProduct(currentEdit.id, savedName, sku, unit, parsedCost, parsedPrice, parsedQty, parsedMinQty)
                            } else {
                                db.addProduct(savedName, sku, unit, parsedCost, parsedPrice, parsedQty, parsedMinQty)
                            }
                            Pair(isEditing, savedName)
                        }.onSuccess { (wasEditing, savedName) ->
                            error = ""
                            successMessage = if (wasEditing) "تم تعديل الصنف: $savedName" else "تم حفظ الصنف: $savedName"
                            editingProduct = null
                            name = ""; sku = ""; cost = "0"; price = "0"
                            qty = "0"; minQty = "0"; unit = "حبة"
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
                                qty = "0"; minQty = "0"; unit = "حبة"
                                error = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إلغاء التعديل")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Text("الأصناف المسجلة (${products.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Field("بحث في الأصناف بالاسم أو الباركود", productManageSearch, { productManageSearch = it })

                    val filteredManageProducts = if (productManageSearch.isBlank()) products else products.filter {
                        it.name.contains(productManageSearch.trim(), ignoreCase = true) ||
                        it.sku.contains(productManageSearch.trim(), ignoreCase = true)
                    }

                    filteredManageProducts.forEach { item ->
                        ProductRow(
                            p = item,
                            isSelectedForEdit = editingProduct?.id == item.id,
                            onEdit = {
                                editingProduct = item
                                name = item.name
                                sku = item.sku
                                unit = item.unit
                                cost = qtyText(item.cost)
                                price = qtyText(item.price)
                                qty = qtyText(item.qty)
                                minQty = qtyText(item.minQty)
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
                            onSaved(if (isCustomerScreen) "تم تسجيل العميل: $savedName" else "تم تسجيل المورد: $savedName")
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
                            Column(Modifier.padding(12.dp)) {
                                Text(party.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                if (party.phone.isNotBlank()) Text("الهاتف: ${party.phone}")
                                Text("الرصيد المستحق: ${money(party.balance)}", fontWeight = FontWeight.Bold)
                                Text("اضغط لعرض كشف الحساب التفصيلي", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                "sale", "purchase" -> {
                    Text(if (isSale) "فاتورة بيع جديدة" else "فاتورة شراء جديدة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text("1. اختيار وإضافة الأصناف للفاتورة", fontWeight = FontWeight.Bold)
                    Button(onClick = { productPickerExpanded = !productPickerExpanded }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (productPickerExpanded) "إغلاق قائمة الأصناف" else "اختيار صنف من القائمة")
                    }
                    Field("ابحث باسم الصنف أو الباركود", productSearch, {
                        productSearch = it
                        productPickerExpanded = it.isNotBlank()
                    })
                    Button(onClick = {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        barcodeScanner.launch(portraitScanOptions("امسح باركود الصنف لاختياره"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("مسح الباركود واختيار الصنف") }

                    if (productPickerExpanded || productSearch.isNotBlank()) {
                        visibleProducts.forEach { p ->
                            Card(
                                Modifier.fillMaxWidth().clickable {
                                    selectedProduct = p
                                    invoicePrice = if (isSale) p.price.toString() else p.cost.toString()
                                    invoiceQty = "1"
                                    productSearch = ""
                                    productPickerExpanded = false
                                    error = ""
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selectedProduct?.id == p.id)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(p.name, fontWeight = FontWeight.Bold)
                                    Text("المتاح: ${qtyText(p.qty)} ${p.unit} | ${if (isSale) "سعر البيع" else "التكلفة"}: ${money(if (isSale) p.price else p.cost)}")
                                }
                            }
                        }
                    }

                    selectedProduct?.let { prod ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("الصنف المحدد للإضافة: ${prod.name}", fontWeight = FontWeight.Bold)
                                Field("الكمية", invoiceQty, { invoiceQty = it })
                                Field("سعر الوحدة", invoicePrice, { invoicePrice = it })
                                Button(
                                    onClick = {
                                        val q = invoiceQty.toDoubleOrNull() ?: 0.0
                                        val pr = invoicePrice.toDoubleOrNull() ?: -1.0
                                        if (q <= 0 || pr < 0) {
                                            error = "أدخل كمية وسعراً صحيحين للصنف"
                                        } else {
                                            val alreadyInCartQty = invoiceLines.filter { it.productId == prod.id }.sumOf { it.qty }
                                            if (isSale && prod.qty + 0.000001 < alreadyInCartQty + q) {
                                                error = "الكمية المطلوبة من (${prod.name}) تتجاوز المتاح (${qtyText(prod.qty)})"
                                            } else {
                                                val updated = invoiceLines.toMutableList()
                                                val idx = updated.indexOfFirst { it.productId == prod.id && kotlin.math.abs(it.unitPrice - pr) < 0.0001 }
                                                if (idx >= 0) {
                                                    val old = updated[idx]
                                                    updated[idx] = old.copy(qty = old.qty + q)
                                                } else {
                                                    updated.add(InvoiceDraftLine(prod.id, prod.name, prod.unit, q, pr))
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
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${index + 1}. ${line.productName}", fontWeight = FontWeight.Bold)
                                        Text("الكمية: ${qtyText(line.qty)} × ${money(line.unitPrice)} = ${money(line.qty * line.unitPrice)}")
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
                    Field("المدفوع الآن", paid, { paid = it })

                    val effectiveLines = remember(invoiceLines, selectedProduct, invoiceQty, invoicePrice) {
                        val pendingLine = selectedProduct?.let { product ->
                            val q = invoiceQty.toDoubleOrNull() ?: 0.0
                            val pr = invoicePrice.toDoubleOrNull() ?: 0.0
                            if (q > 0 && pr >= 0) InvoiceDraftLine(product.id, product.name, product.unit, q, pr) else null
                        }
                        if (pendingLine == null) invoiceLines else invoiceLines + pendingLine
                    }

                    val total = effectiveLines.sumOf { it.qty * it.unitPrice }
                    Text(
                        "الإجمالي الكلي: ${money(total)}   |   المتبقي: ${money((total - (paid.toDoubleOrNull() ?: 0.0)).coerceAtLeast(0.0))}",
                        fontWeight = FontWeight.Bold
                    )

                    Button(onClick = {
                        runCatching {
                            val linesToSave = if (invoiceLines.isNotEmpty()) {
                                if (selectedProduct != null) {
                                    val q = invoiceQty.toDoubleOrNull() ?: 0.0
                                    val pr = invoicePrice.toDoubleOrNull() ?: 0.0
                                    if (q > 0 && pr >= 0) {
                                        invoiceLines + InvoiceDraftLine(selectedProduct!!.id, selectedProduct!!.name, selectedProduct!!.unit, q, pr)
                                    } else invoiceLines
                                } else invoiceLines
                            } else {
                                val p = selectedProduct ?: error("أضف صنفاً واحداً على الأقل للفاتورة")
                                val q = invoiceQty.toDoubleOrNull() ?: error("الكمية غير صحيحة")
                                val pr = invoicePrice.toDoubleOrNull() ?: error("السعر غير صحيح")
                                listOf(InvoiceDraftLine(p.id, p.name, p.unit, q, pr))
                            }

                            val paidAmt = paid.toDoubleOrNull() ?: error("المبلغ المدفوع غير صحيح")
                            val invTotal = linesToSave.sumOf { it.qty * it.unitPrice }
                            val number = db.createMultiItemInvoice(
                                type = if (isSale) "SALE" else "PURCHASE",
                                partyId = selectedParty?.id,
                                lines = linesToSave,
                                paid = paidAmt
                            )
                            Triple(number, linesToSave, Pair(paidAmt, invTotal))
                        }.onSuccess { (number, savedLines, amounts) ->
                            val (paidAmt, invTotal) = amounts
                            val prefs = context.getSharedPreferences("baqalati_settings", android.content.Context.MODE_PRIVATE)
                            val partyName = selectedParty?.name ?: "نقدي"
                            invoiceLines = emptyList()
                            selectedProduct = null
                            val opMsg = if (isSale) {
                                "فاتورة بيع ($number) للعميل: $partyName بقيمة ${money(invTotal)}"
                            } else {
                                "فاتورة شراء ($number) من المورد: $partyName بقيمة ${money(invTotal)}"
                            }
                            onSaved(opMsg)
                            runCatching {
                                printMultiItemInvoiceReceipt(
                                    context = context,
                                    number = number,
                                    type = if (isSale) "SALE" else "PURCHASE",
                                    party = partyName,
                                    lines = savedLines,
                                    paid = paidAmt,
                                    prefs = prefs
                                )
                            }.onFailure {
                                Toast.makeText(context, "تم ترحيل الفاتورة لكن تعذرت الطباعة: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                        }.onFailure { error = it.message ?: "تعذر إنشاء الفاتورة" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وترحيل وطباعة الفاتورة") }
                }

                "sales", "purchases" -> {
                    val list = remember(revision, screen) { db.invoices(if (screen == "sales") "SALE" else "PURCHASE") }
                    Text("آخر الفواتير (${list.size})", fontWeight = FontWeight.Bold)
                    list.forEach { inv ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(inv.number, fontWeight = FontWeight.Bold)
                                Text(inv.product)
                                Text("${inv.party.ifBlank { "بدون حساب" }} | ${inv.date}")
                                Text("الإجمالي ${money(inv.total)} — المدفوع ${money(inv.paid)} — المتبقي ${money(inv.total - inv.paid)}")
                            }
                        }
                    }
                }

                "cash" -> {
                    Text("تسجيل سند قبض أو صرف", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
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
                                externalEntity = if (cashPartyMode == "OTHER") cashExternalEntity else ""
                            )
                            val targetLabel = selectedParty?.name ?: cashExternalEntity.trim().ifBlank { "حركة عامة" }
                            val voucherName = if (cashType == "IN") "سند قبض" else "سند صرف"
                            "$voucherName بقيمة ${money(amt)} ($targetLabel)"
                        }.onSuccess { msg ->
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
                                Text("${if (e.type == "IN") "سند قبض" else "سند صرف"}: ${money(e.amount)}", fontWeight = FontWeight.Bold)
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

                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
                                note = expenseNote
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
                                Text("${exp.title} [${exp.category}] — ${money(exp.amount)}", fontWeight = FontWeight.Bold)
                                if (exp.partyName.isNotBlank()) Text("الجهة: ${exp.partyName}")
                                Text("${if (exp.fromCash) "مدفوع من الصندوق" else "مستحق / غير نقدي"} | ${exp.date}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                "settlements" -> {
                    Text("تحصيل وسداد الأرصدة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { settlementType = "CUSTOMER"; selectedParty = null }) { Text(if (settlementType == "CUSTOMER") "✓ تحصيل عميل" else "تحصيل عميل") }
                        Button(onClick = { settlementType = "SUPPLIER"; selectedParty = null }) { Text(if (settlementType == "SUPPLIER") "✓ سداد مورد" else "سداد مورد") }
                    }
                    val settlementParties = if (settlementType == "CUSTOMER") customers else suppliers
                    settlementParties.forEach { party ->
                        Card(
                            Modifier.fillMaxWidth().clickable { selectedParty = party },
                            colors = CardDefaults.cardColors(containerColor = if (selectedParty?.id == party.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(Modifier.padding(12.dp)) { Text(party.name, fontWeight = FontWeight.Bold); Text("الرصيد المستحق: ${money(party.balance)}") }
                        }
                    }
                    Field("مبلغ التحصيل / السداد", settlementAmount, { settlementAmount = it })
                    Button(onClick = {
                        runCatching {
                            val p = selectedParty ?: error("اختر الحساب أولاً")
                            val amt = settlementAmount.toDoubleOrNull() ?: error("أدخل المبلغ بشكل صحيح")
                            db.settleParty(p.id, amt)
                            val action = if (settlementType == "CUSTOMER") "تحصيل من العميل" else "سداد للمورد"
                            "$action ${p.name} بقيمة ${money(amt)}"
                        }.onSuccess { msg ->
                            settlementAmount = ""
                            selectedParty = null
                            onSaved("تم تسجيل $msg")
                        }.onFailure { error = it.message ?: "تعذر تسجيل العملية" }
                    }, modifier = Modifier.fillMaxWidth()) { Text("تأكيد العملية") }
                }

                "reports" -> {
                    ReportsScreen(db = db, revision = revision)
                }
            }
        }
    }
}

@Composable private fun Field(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onValue, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
}

@Composable private fun ProductRow(p: Product, isSelectedForEdit: Boolean = false, onEdit: () -> Unit = {}) {
    Card(
        Modifier.fillMaxWidth().clickable { onEdit() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectedForEdit) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                private fun normalizePhoneForMessaging(rawPhone: String): String {
    val digits = rawPhone.filter { it.isDigit() }
    return when {
        digits.startsWith("00967") -> digits.removePrefix("00")
        digits.startsWith("967") -> digits
        digits.startsWith("7") && digits.length == 9 -> "967$digits"
        else -> digits
    }
}

private fun sendWhatsAppNotification(context: android.content.Context, rawPhone: String, text: String) {
    val phone = normalizePhoneForMessaging(rawPhone)
    if (phone.isBlank()) {
        Toast.makeText(context, "لا يوجد رقم هاتف مسجل", Toast.LENGTH_SHORT).show()
        return
    }
    val url = "https://wa.me/$phone?text=${android.net.Uri.encode(text)}"
    runCatching {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "تعذر فتح واتساب", Toast.LENGTH_SHORT).show()
    }
}

private fun sendSmsNotification(context: android.content.Context, rawPhone: String, text: String) {
    val digits = rawPhone.filter { it.isDigit() || it == '+' }
    if (digits.isBlank()) {
        Toast.makeText(context, "لا يوجد رقم هاتف مسجل", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:$digits"))
        intent.putExtra("sms_body", text)
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "تعذر فتح تطبيق الرسائل النصية", Toast.LENGTH_SHORT).show()
    }
}

                Text(p.name, fontWeight = FontWeight.Bold)
                Text("${p.sku.ifBlank { "بدون باركود" }} | ${qtyText(p.qty)} ${p.unit} | تكلفة ${money(p.cost)} | بيع ${money(p.price)} | حد ${qtyText(p.minQty)}")
            }
            TextButton(onClick = onEdit) {
                Text("تعديل", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)
private fun qtyText(value: Double): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
