package com.baqalati.accounting

import android.os.Bundle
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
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
        setContent { MaterialTheme { BaqalatiApp(database) } }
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
    MenuItem("التقارير", "ملخص المخزون والمبيعات والذمم", "reports")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaqalatiApp(db: BaqalatiDatabase) {
    var screen by remember { mutableStateOf("home") }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    val title = menuItems.firstOrNull { it.screen == screen }?.title ?: "بقالتي"
    BackHandler(enabled = screen != "home") { screen = "home"; message = "" }
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = {
            if (screen != "home") TextButton(onClick = { screen = "home"; message = "" }) { Text("الرئيسية") }
        })
    }) { padding ->
        if (screen == "home") {
            HomeScreen(db, revision, message, onOpen = { screen = it; message = "" }, modifier = Modifier.padding(padding))
        } else {
            DataScreen(db, screen, revision, modifier = Modifier.padding(padding),
                onSaved = { text ->
                revision++
                message = text
                screen = if (screen == "products") "products" else "home"
            })
        }
    }
}

@Composable
private fun HomeScreen(db: BaqalatiDatabase, revision: Int, message: String, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val summary = remember(revision) { db.dashboard() }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("نظام إدارة البقالة", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("لوحة متابعة محلية — تعمل دون اتصال بالإنترنت", color = MaterialTheme.colorScheme.secondary)
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("مبيعات اليوم", money(summary.todaySales), Modifier.weight(1f))
            MetricCard("الصندوق", money(summary.cash), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("قيمة المخزون", money(summary.stockValue), Modifier.weight(1f))
            MetricCard("نقص المخزون", summary.lowStock.toInt().toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("ديون العملاء", money(summary.customerDebt), Modifier.weight(1f))
            MetricCard("مستحقات الموردين", money(summary.supplierDebt), Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        menuItems.forEach { item ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(item.screen) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp)) {
                    Text(item.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(item.description, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("تنبيه: النسخة الحالية تحفظ بيانات هذا الجهاز محلياً. المزامنة السحابية وتعدد المتاجر غير مفعّلين بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) { Column(Modifier.padding(12.dp)) { Text(label, style = MaterialTheme.typography.bodySmall); Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp) } }
}

@Composable
private fun DataScreen(db: BaqalatiDatabase, screen: String, revision: Int, modifier: Modifier = Modifier, onSaved: (String) -> Unit) {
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
                    productSearch = scanned
                    error = ""
                }
            }
        }
    }

    val visibleProducts = products.filter {
        productSearch.isBlank() ||
        it.name.contains(productSearch.trim(), ignoreCase = true) ||
        it.sku.contains(productSearch.trim(), ignoreCase = true)
    }
    val customers = remember(revision) { db.parties("CUSTOMER") }
    val suppliers = remember(revision) { db.parties("SUPPLIER") }
    val isPurchase = screen == "purchase"
    val isSale = screen == "sale"
    val partyList = if (isPurchase) suppliers else customers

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
                            .setBeepEnabled(false).setOrientationLocked(false)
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
                            statementParty = if(statementParty?.id == party.id) null else party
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

                statementParty?.let { party ->
                    Text("كشف حساب: ${party.name}", fontWeight=FontWeight.Bold,
                        style=MaterialTheme.typography.titleLarge)
                    val entries = db.partyStatement(party.id)
                    if(entries.isEmpty()) {
                        Text("لا توجد حركات مسجلة لهذا الحساب")
                    } else {
                        entries.forEach { entry ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(entry.description, fontWeight=FontWeight.Bold)
                                    Text(entry.date)
                                    Text(
                                        "زيادة: ${money(entry.increase)} | إنقاص: ${money(entry.decrease)}"
                                    )
                                    Text("الرصيد بعد الحركة: ${money(entry.balance)}",
                                        fontWeight=FontWeight.Bold,
                                        color=MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
            "sale", "purchase" -> {
                Text(if(isSale) "فاتورة بيع جديدة" else "فاتورة شراء جديدة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Text("1. ابحث عن الصنف بالاسم أو الباركود", fontWeight = FontWeight.Bold)
                Field("بحث عن صنف أو أدخل الباركود", productSearch, { productSearch = it })
                Button(onClick = {
                    barcodeScanner.launch(
                        ScanOptions().setPrompt("امسح باركود الصنف لاختياره")
                            .setBeepEnabled(false).setOrientationLocked(false)
                    )
                }, modifier = Modifier.fillMaxWidth()) { Text("مسح الباركود واختيار الصنف") }

                if (visibleProducts.isEmpty()) {
                    Text(
                        if (products.isEmpty()) "لا توجد أصناف محفوظة. أضف صنفاً أولاً من شاشة الأصناف والمخزون."
                        else "لا يوجد صنف مطابق للبحث.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                visibleProducts.forEach { p ->
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            selectedProduct = p
                            invoicePrice = if (isSale) p.price.toString() else p.cost.toString()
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
                Button(onClick = { runCatching { val p=selectedProduct ?: error("اختر صنفاً أولاً"); db.createInvoice(if(isSale) "SALE" else "PURCHASE",selectedParty?.id,p.id,invoiceQty.toDouble(),invoicePrice.toDouble(),paid.toDouble()) }.onSuccess { onSaved(if(isSale) "تم ترحيل فاتورة البيع وتحديث المخزون والصندوق والقيود" else "تم ترحيل فاتورة الشراء وتحديث المخزون والمورد والقيود") }.onFailure { error=it.message ?: "تعذر إنشاء الفاتورة" } }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وترحيل الفاتورة") }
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
                val d = remember(revision) { db.dashboard() }
                Text("ملخص النشاط",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
                ReportLine("مبيعات اليوم",d.todaySales); ReportLine("رصيد الصندوق",d.cash); ReportLine("قيمة المخزون بالتكلفة",d.stockValue); ReportLine("ذمم العملاء",d.customerDebt); ReportLine("مستحقات الموردين",d.supplierDebt)
                Text("عدد الأصناف تحت حد التنبيه: ${d.lowStock.toInt()}")
                Text("الأرباح التفصيلية وتقارير الفترات والضريبة والمرتجعات تحتاج استكمال دورة القيود والتقارير قبل اعتمادها محاسبياً.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable private fun Field(label:String,value:String,onValue:(String)->Unit) { OutlinedTextField(value=value,onValueChange=onValue,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true) }
@Composable private fun ProductRow(p:Product) { Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(p.name,fontWeight=FontWeight.Bold); Text("${p.sku} | ${p.qty} ${p.unit} | تكلفة ${money(p.cost)} | بيع ${money(p.price)} | حد ${p.minQty}") } } }
@Composable private fun ReportLine(label:String,value:Double) { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(label); Text(money(value),fontWeight=FontWeight.Bold) } }
private fun money(value:Double):String = String.format(Locale.US,"%,.2f",value)
private fun qtyText(value:Double):String = String.format(Locale.US,"%.2f",value).trimEnd('0').trimEnd('.')
