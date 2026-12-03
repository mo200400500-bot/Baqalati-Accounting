package com.baqalati.accounting

import android.os.Bundle
import android.widget.Toast
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var database: BaqalatiDatabase
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = BaqalatiDatabase(this)
        setContent { MaterialTheme { BaqalatiApp(database, getSharedPreferences("baqalati_settings", MODE_PRIVATE)) } }
    }
    override fun onDestroy() { if (::database.isInitialized) database.close(); super.onDestroy() }
}

private data class MenuItem(val title: String, val description: String, val screen: String)
private val menuItems = listOf(
    MenuItem("الأصناف والمخزون", "إضافة الأصناف ومتابعة الكميات", "products"),
    MenuItem("فاتورة بيع جديدة", "بيع صنف وتحديث المخزون والصندوق", "sale"),
    MenuItem("فواتير المبيعات", "سجل آخر فواتير البيع", "sales"),
    MenuItem("فاتورة شراء جديدة", "شراء صنف وتحديث المخزون والمورد", "purchase"),
    MenuItem("فواتير المشتريات", "سجل آخر فواتير الشراء", "purchases"),
    MenuItem("العملاء والديون", "حسابات العملاء والأرصدة المدينة", "customers"),
    MenuItem("الموردون", "حسابات الموردين والأرصدة المستحقة", "suppliers"),
    MenuItem("الصندوق", "حركة المقبوضات والمدفوعات", "cash"),
    MenuItem("تحصيل وسداد الديون", "تحصيل أرصدة العملاء وسداد الموردين", "settlements"),
    MenuItem("التقارير", "ملخص المخزون والمبيعات والذمم", "reports"),
    MenuItem("بيانات البقالة", "اسم النشاط وبيانات التواصل", "store"),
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

    val title = menuItems.firstOrNull { it.screen == screen }?.title ?: "بقالتي"
    val bottomItems = listOf(
        Triple("الرئيسية", "home", "⌂"),
        Triple("بيع", "sale", "🛒"),
        Triple("الحسابات", "customers", "👥"),
        Triple("التقارير", "reports", "▤")
    )

    BackHandler(enabled = screen != "home") {
        screen = "home"
        message = ""
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_baqalati_logo),
                                contentDescription = "شعار بقالتي",
                                modifier = Modifier.size(34.dp),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(title, fontWeight = FontWeight.Bold)
                                if (screen == "home") {
                                    Text(
                                        "إدارة البقالة والمبيعات",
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
                    storeName = prefs.getString("store_name", "").orEmpty().ifBlank { "بقالتي" },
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
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                        revision++
                        message = text
                        screen = "home"
                    }
                )
            } else if (screen == "settings") {
                SettingsScreen(
                    prefs = prefs,
                    modifier = Modifier.padding(padding),
                    onSaved = { text ->
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                        revision++
                        message = text
                        screen = "home"
                    }
                )
            } else if (screen == "backup") {
                BackupScreen(
                    db = db,
                    modifier = Modifier.padding(padding),
                    onSaved = { text ->
                        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                        revision++
                        message = text
                        screen = "home"
                    }
                )
            } else {
                DataScreen(
                    db = db,
                    screen = screen,
                    revision = revision,
                    modifier = Modifier.padding(padding),
                    onSaved = { text ->
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                        revision++
                        message = text
                        screen = if (screen == "products") "products" else "home"
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    db: BaqalatiDatabase,
    storeName: String,
    revision: Int,
    message: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = remember(revision) { db.dashboard() }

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
                Image(
                    painter = painterResource(id = R.drawable.ic_baqalati_logo),
                    contentDescription = "شعار بقالتي",
                    modifier = Modifier.size(68.dp),
                    contentScale = ContentScale.Fit
                )
                Text(
                    "مرحباً بك في $storeName",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "تابع مبيعاتك ومخزونك وحساباتك من مكان واحد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "البيانات محفوظة محلياً على هذا الجهاز",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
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
            QuickActionCard("💵", "الصندوق", Modifier.weight(1f)) {
                onOpen("cash")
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

        Text(
            "البيانات محفوظة على الجهاز. أنشئ نسخة احتياطية دورياً من قائمة النسخ الاحتياطي.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )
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
    var storeName by remember {
        mutableStateOf(prefs.getString("store_name", "").orEmpty())
    }
    var address by remember {
        mutableStateOf(prefs.getString("store_address", "").orEmpty())
    }
    var phone by remember {
        mutableStateOf(prefs.getString("store_phone", "").orEmpty())
    }
    var phone2 by remember {
        mutableStateOf(prefs.getString("store_phone2", "").orEmpty())
    }
    var error by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "بيانات البقالة",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            "أدخل بيانات نشاطك التجاري. ستبقى محفوظة على هذا الجهاز.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Field("اسم البقالة *", storeName, { storeName = it })
        Field("العنوان", address, { address = it })
        Field("رقم الهاتف", phone, { phone = it })
        Field("رقم هاتف إضافي", phone2, { phone2 = it })

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = {
                if (storeName.isBlank()) {
                    error = "يرجى إدخال اسم البقالة"
                } else {
                    prefs.edit()
                        .putString("store_name", storeName.trim())
                        .putString("store_address", address.trim())
                        .putString("store_phone", phone.trim())
                        .putString("store_phone2", phone2.trim())
                        .apply()
                    error = ""
                    onSaved("تم حفظ بيانات البقالة")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ بيانات البقالة")
        }
    }
}

@Composable
private fun SettingsScreen(
    prefs: SharedPreferences,
    modifier: Modifier = Modifier,
    onSaved: (String) -> Unit
) {
    var currency by remember {
        mutableStateOf(
            prefs.getString("currency_name", "ريال يمني").orEmpty()
        )
    }
    var receiptFooter by remember {
        mutableStateOf(
            prefs.getString("receipt_footer", "شكراً لتعاملكم معنا").orEmpty()
        )
    }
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
        Text(
            "إعدادات التطبيق",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Text(
            "التفضيلات التالية تحفظ محلياً على الجهاز.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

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
        Text("يُستخدم الشعار وبيانات البقالة والعملة والتفضيلات أعلاه مباشرة عند طباعة الفواتير.")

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
                    onSaved("تم حفظ الإعدادات")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("حفظ الإعدادات")
        }
    }
}

@Composable
private fun DataScreen(db: BaqalatiDatabase, screen: String, revision: Int, modifier: Modifier = Modifier, onSaved: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember(screen) { mutableStateOf("") }
    var sku by remember(screen) { mutableStateOf("") }
    var unit by remember(screen) { mutableStateOf("حبة") }
    var cost by remember(screen) { mutableStateOf("0") }
    var price by remember(screen) { mutableStateOf("0") }
    var qty by remember(screen) { mutableStateOf("0") }
    var minQty by remember(screen) { mutableStateOf("0") }
    var phone by remember(screen) { mutableStateOf("") }
    var selectedProduct by remember(screen) { mutableStateOf<Product?>(null) }
    var selectedParty by remember(screen) { mutableStateOf<Party?>(null) }
    var statementParty by remember(screen) { mutableStateOf<Party?>(null) }
    BackHandler(enabled = statementParty != null) { statementParty = null }
    var invoiceQty by remember(screen) { mutableStateOf("1") }
    var invoicePrice by remember(screen) { mutableStateOf("") }
    var paid by remember(screen) { mutableStateOf("0") }
    var cashAmount by remember(screen) { mutableStateOf("") }
    var settlementAmount by remember(screen) { mutableStateOf("") }
    var settlementType by remember(screen) { mutableStateOf("CUSTOMER") }
    var cashType by remember(screen) { mutableStateOf("OUT") }
    var note by remember(screen) { mutableStateOf("") }
    var error by remember(screen) { mutableStateOf("") }
    var successMessage by remember(screen) { mutableStateOf("") }
    var productSearch by remember(screen) { mutableStateOf("") }
    var productPickerExpanded by remember(screen) { mutableStateOf(false) }
    val products = remember(revision) { db.products() }

    val barcodeScanner = rememberLauncherForActivityResult(
        contract = ScanContract()
    ) { result ->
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
                    invoicePrice = if (screen == "sale") found.price.toString()
                                   else found.cost.toString()
                    productSearch = ""
                    productPickerExpanded = false
                    error = ""
                }
            }
        }
    }

    val visibleProducts = if (productSearch.isBlank()) products else products.filter {
        it.name.startsWith(productSearch.trim(), ignoreCase = true) ||
        it.sku.startsWith(productSearch.trim(), ignoreCase = true)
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
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        if (successMessage.isNotBlank()) Text(successMessage, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        when (screen) {
            "products" -> {
                Text("إضافة صنف", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Field("اسم الصنف *", name, { name = it })
                Field("الباركود / الرمز", sku, { sku = it })
                Button(onClick = {
                    barcodeScanner.launch(
                        ScanOptions().setPrompt("وجّه الكاميرا نحو باركود الصنف")
                            .setBeepEnabled(false).setOrientationLocked(true)
                    )
                }, modifier = Modifier.fillMaxWidth()) { Text("مسح باركود بالكاميرا") }
                Field("الوحدة", unit, { unit = it })
                Field("تكلفة الوحدة", cost, { cost = it })
                Field("سعر البيع", price, { price = it })
                Field("رصيد افتتاحي", qty, { qty = it })
                Field("حد التنبيه", minQty, { minQty = it })
                Button(onClick = {
                    runCatching {
                        require(name.isNotBlank()) { "أدخل اسم الصنف" }
                        db.addProduct(
                            name, sku, unit,
                            cost.toDoubleOrNull() ?: error("تكلفة الوحدة غير صحيحة"),
                            price.toDoubleOrNull() ?: error("سعر البيع غير صحيح"),
                            qty.toDoubleOrNull() ?: error("الرصيد الافتتاحي غير صحيح"),
                            minQty.toDoubleOrNull() ?: error("حد التنبيه غير صحيح")
                        )
                    }.onSuccess {
                        error = ""
                        successMessage = "تم حفظ الصنف بنجاح. يمكنك إضافة صنف آخر."
                        name = ""; sku = ""; cost = "0"; price = "0"
                        qty = "0"; minQty = "0"; unit = "حبة"
                        onSaved("تم حفظ الصنف")
                    }.onFailure {
                        error = it.message ?: "تعذر حفظ الصنف"
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الصنف") }
                Text("الأصناف المسجلة (${products.size})", fontWeight = FontWeight.Bold)
                products.forEach { ProductRow(it) }
            }
            "customers", "suppliers" -> {
                val type = if(screen=="customers") "CUSTOMER" else "SUPPLIER"
                Text(if(type=="CUSTOMER") "إضافة عميل" else "إضافة مورد",
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Field("الاسم *",name,{name=it})
                Field("رقم الهاتف",phone,{phone=it})
                Button(onClick = {
                    runCatching { db.addParty(name,phone,type) }
                        .onSuccess {
                            name = ""
                            phone = ""
                            onSaved("تم حفظ الحساب")
                        }
                        .onFailure { error=it.message ?: "تعذر الحفظ" }
                }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الحساب") }

                val list = if(type=="CUSTOMER") customers else suppliers
                Text("الحسابات (${list.size})", fontWeight = FontWeight.Bold)
                list.forEach { party ->
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            statementParty = party
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = if(statementParty?.id == party.id)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(party.name,fontWeight=FontWeight.Bold)
                            Text("${party.phone} | الرصيد: ${money(party.balance)}")
                            Text("اضغط لعرض كشف الحساب", style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }

            }
            "sale", "purchase" -> {
                Text(if(isSale) "فاتورة بيع جديدة" else "فاتورة شراء جديدة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Text("1. اختر الصنف", fontWeight = FontWeight.Bold)
                Button(onClick = { productPickerExpanded = !productPickerExpanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (productPickerExpanded) "إغلاق قائمة الأصناف" else "اختيار صنف من القائمة")
                }
                Field("ابحث باسم الصنف أو بداية الباركود", productSearch, {
                    productSearch = it
                    productPickerExpanded = it.isNotBlank()
                })
                Button(onClick = {
                    barcodeScanner.launch(
                        ScanOptions().setPrompt("امسح باركود الصنف لاختياره")
                            .setBeepEnabled(false).setOrientationLocked(true)
                    )
                }, modifier = Modifier.fillMaxWidth()) { Text("مسح الباركود واختيار الصنف") }

                if (productPickerExpanded || productSearch.isNotBlank()) {
                if (visibleProducts.isEmpty()) {
                    Text(
                        if (products.isEmpty()) "لا توجد أصناف محفوظة. أضف صنفاً أولاً من شاشة الأصناف والمخزون."
                        else "لا يوجد صنف يبدأ بهذا النص.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                visibleProducts.forEach { p ->
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            selectedProduct = p
                            invoicePrice = if (isSale) p.price.toString() else p.cost.toString()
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
                            Text("الباركود: ${p.sku.ifBlank { "غير محدد" }}")
                            Text("المتاح: ${qtyText(p.qty)} ${p.unit} | ${if(isSale) "سعر البيع" else "التكلفة"}: ${money(if(isSale) p.price else p.cost)}")
                        }
                    }
                }
                }
                selectedProduct?.let {
                    Text("الصنف المختار: ${it.name}", fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                }
                Text("2. اختر ${if(isSale) "العميل" else "المورد"} (اختياري)", fontWeight=FontWeight.Bold)
                partyList.forEach { party -> TextButton(onClick={selectedParty=party}) { Text((if(selectedParty?.id==party.id) "✓ " else "")+party.name+" — رصيد "+money(party.balance)) } }
                TextButton(onClick={selectedParty=null}) { Text("بدون حساب / نقدي") }
                Text("3. تفاصيل الفاتورة",fontWeight=FontWeight.Bold)
                Field("الكمية",invoiceQty,{invoiceQty=it}); Field("سعر الوحدة",invoicePrice,{invoicePrice=it}); Field("المدفوع الآن",paid,{paid=it})
                val total = (invoiceQty.toDoubleOrNull() ?: 0.0)*(invoicePrice.toDoubleOrNull() ?: 0.0)
                Text("الإجمالي: ${money(total)}   |   المتبقي: ${money((total-(paid.toDoubleOrNull()?:0.0)).coerceAtLeast(0.0))}",fontWeight=FontWeight.Bold)
                Button(onClick = {
                    runCatching {
                        val p = selectedProduct ?: error("اختر صنفاً أولاً")
                        val number = db.createInvoice(
                            if (isSale) "SALE" else "PURCHASE",
                            selectedParty?.id, p.id,
                            invoiceQty.toDouble(), invoicePrice.toDouble(), paid.toDouble()
                        )
                        Pair(number, p)
                    }.onSuccess { (number, p) ->
                        val prefs = context.getSharedPreferences("baqalati_settings", android.content.Context.MODE_PRIVATE)
                        onSaved(if (isSale) "تم ترحيل فاتورة البيع بنجاح" else "تم ترحيل فاتورة الشراء بنجاح")
                        runCatching {
                            printInvoiceReceipt(
                                context = context,
                                number = number,
                                type = if (isSale) "SALE" else "PURCHASE",
                                party = selectedParty?.name ?: "نقدي",
                                product = p.name,
                                qty = invoiceQty.toDouble(),
                                unitPrice = invoicePrice.toDouble(),
                                paid = paid.toDouble(),
                                prefs = prefs
                            )
                        }.onFailure {
                            Toast.makeText(context, "تم ترحيل الفاتورة لكن تعذرت الطباعة: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    }.onFailure { error = it.message ?: "تعذر إنشاء الفاتورة" }
                }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وترحيل وطباعة الفاتورة") }
            }
            "sales", "purchases" -> {
                val list = remember(revision,screen) { db.invoices(if(screen=="sales") "SALE" else "PURCHASE") }
                Text("آخر الفواتير (${list.size})",fontWeight=FontWeight.Bold)
                list.forEach { inv -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(inv.number,fontWeight=FontWeight.Bold); Text("${inv.product} × ${qtyText(inv.qty)} بسعر ${money(inv.unitPrice)}"); Text("${inv.party.ifBlank { "بدون حساب" }} | ${inv.date}"); Text("الإجمالي ${money(inv.total)} — المدفوع ${money(inv.paid)} — المتبقي ${money(inv.total-inv.paid)}") } } }
            }
            "cash" -> {
                Text("تسجيل سند قبض أو صرف",fontWeight=FontWeight.Bold,
                    style=MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick={cashType="IN";selectedParty=null}) {
                        Text(if(cashType=="IN") "✓ قبض" else "قبض")
                    }
                    Button(onClick={cashType="OUT";selectedParty=null}) {
                        Text(if(cashType=="OUT") "✓ صرف" else "صرف")
                    }
                }
                Field("المبلغ",cashAmount,{cashAmount=it})
                Field("البيان",note,{note=it})

                val cashParties = if(cashType=="IN") customers else suppliers
                Text(
                    if(cashType=="IN") "ربط سند القبض بعميل (اختياري)"
                    else "ربط سند الصرف بمورد (اختياري)",
                    fontWeight=FontWeight.Bold
                )
                TextButton(onClick={selectedParty=null}) {
                    Text(if(selectedParty==null) "✓ حركة عامة غير مرتبطة" else "تسجيل كحركة عامة")
                }
                cashParties.forEach { party ->
                    TextButton(onClick={selectedParty=party}) {
                        Text(
                            (if(selectedParty?.id==party.id) "✓ " else "") +
                            "${party.name} — الرصيد ${money(party.balance)}"
                        )
                    }
                }

                Button(onClick={
                    runCatching {
                        db.addCash(cashType,cashAmount.toDouble(),note,selectedParty?.id)
                    }.fold(
                        { onSaved("تم تسجيل السند وتحديث الصندوق والحساب") },
                        { error=it.message ?: "تعذر تسجيل الحركة" }
                    )
                }, modifier = Modifier.fillMaxWidth()) { Text("تسجيل السند") }

                Text("آخر الحركات",fontWeight=FontWeight.Bold)
                remember(revision) { db.cashEntries() }.forEach { e ->
                    Text("${if(e.type=="IN") "قبض" else "صرف"} ${money(e.amount)} — ${e.note} (${e.date})")
                }
            }
            "settlements" -> {
                Text("تحصيل وسداد الأرصدة",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick={settlementType="CUSTOMER";selectedParty=null}) { Text(if(settlementType=="CUSTOMER") "✓ تحصيل عميل" else "تحصيل عميل") }
                    Button(onClick={settlementType="SUPPLIER";selectedParty=null}) { Text(if(settlementType=="SUPPLIER") "✓ سداد مورد" else "سداد مورد") }
                }
                val settlementParties = if(settlementType=="CUSTOMER") customers else suppliers
                settlementParties.forEach { party ->
                    Card(Modifier.fillMaxWidth().clickable { selectedParty=party }, colors=CardDefaults.cardColors(containerColor=if(selectedParty?.id==party.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp)) { Text(party.name,fontWeight=FontWeight.Bold); Text("الرصيد المستحق: ${money(party.balance)}") }
                    }
                }
                Field("مبلغ التحصيل / السداد",settlementAmount,{settlementAmount=it})
                Button(onClick={runCatching { val p=selectedParty ?: error("اختر الحساب أولاً"); db.settleParty(p.id,settlementAmount.toDouble()) }.onSuccess { onSaved("تم تسجيل التحصيل / السداد وتحديث الصندوق والرصيد") }.onFailure { error=it.message ?: "تعذر تسجيل العملية" }}, modifier = Modifier.fillMaxWidth()) { Text("تأكيد العملية") }
            }
            "reports" -> {
                ReportsScreen(db = db, revision = revision)
            }
        }
    }
    }
}

@Composable private fun Field(label:String,value:String,onValue:(String)->Unit) { OutlinedTextField(value=value,onValueChange=onValue,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }
@Composable private fun ProductRow(p:Product) { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(p.name,fontWeight=FontWeight.Bold); Text("${p.sku} | ${p.qty} ${p.unit} | تكلفة ${money(p.cost)} | بيع ${money(p.price)} | حد ${p.minQty}") } } }
@Composable private fun ReportLine(label:String,value:Double) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label); Text(money(value),fontWeight=FontWeight.Bold) } }
private fun money(value:Double):String = String.format(Locale.US,"%,.2f",value)
private fun qtyText(value:Double):String = String.format(Locale.US,"%.2f",value).trimEnd('0').trimEnd('.')
