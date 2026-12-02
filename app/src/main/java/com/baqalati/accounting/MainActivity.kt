package com.baqalati.accounting

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                BaqalatiApp()
            }
        }
    }
}

data class DashboardSection(
    val title: String,
    val description: String,
    val details: List<String>
)

private val dashboardSections = listOf(
    DashboardSection(
        "المبيعات",
        "إدارة فواتير وعمليات البيع",
        listOf("فاتورة بيع جديدة", "سجل فواتير المبيعات", "مرتجعات المبيعات")
    ),
    DashboardSection(
        "المشتريات",
        "إدارة المشتريات والموردين",
        listOf("فاتورة شراء جديدة", "سجل المشتريات", "إدارة الموردين")
    ),
    DashboardSection(
        "المخزون",
        "الأصناف والكميات وحركة المخزون",
        listOf("قائمة الأصناف", "إضافة صنف جديد", "حركة المخزون", "تنبيه نقص المخزون")
    ),
    DashboardSection(
        "العملاء والديون",
        "حسابات العملاء والمبالغ المستحقة",
        listOf("قائمة العملاء", "إضافة عميل", "ديون العملاء", "سجل السداد")
    ),
    DashboardSection(
        "التقارير",
        "ملخص النشاط والأرباح",
        listOf("تقرير المبيعات", "تقرير المشتريات", "تقرير المخزون", "ملخص الأرباح")
    ),
    DashboardSection(
        "الصندوق والمحاسبة",
        "إدارة النقدية والحسابات",
        listOf("رصيد الصندوق", "حركة النقدية", "المصروفات", "الإيرادات")
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaqalatiApp() {
    var currentSection by remember { mutableStateOf<DashboardSection?>(null) }
    var currentItem by remember { mutableStateOf<String?>(null) }

    fun goBack() {
        if (currentItem != null) {
            currentItem = null
        } else {
            currentSection = null
        }
    }

    BackHandler(enabled = currentSection != null) {
        goBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentItem
                            ?: currentSection?.title
                            ?: "بقالتي",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (currentSection != null) {
                        TextButton(onClick = { goBack() }) {
                            Text("رجوع")
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            currentItem != null && currentSection != null -> {
                FeatureScreen(
                    padding = padding,
                    section = currentSection!!,
                    item = currentItem!!
                )
            }

            currentSection != null -> {
                SectionContent(
                    padding = padding,
                    section = currentSection!!,
                    onItemClick = { currentItem = it }
                )
            }

            else -> {
                DashboardContent(
                    padding = padding,
                    onSectionClick = { currentSection = it }
                )
            }
        }
    }
}

@Composable
fun DashboardContent(
    padding: PaddingValues,
    onSectionClick: (DashboardSection) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "نظام إدارة البقالة",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "مرحباً بك في بقالتي",
            style = MaterialTheme.typography.bodyLarge
        )

        dashboardSections.forEach { section ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSectionClick(section) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = section.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = section.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "اضغط لفتح القسم",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SectionContent(
    padding: PaddingValues,
    section: DashboardSection,
    onItemClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = section.description,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        section.details.forEach { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(item) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = item,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اضغط لفتح النافذة",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FeatureScreen(
    padding: PaddingValues,
    section: DashboardSection,
    item: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary
        )

        Text(
            text = item,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "تم فتح النافذة بنجاح",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "هذه شاشة مستقلة ضمن قسم ${section.title}."
                )
                Text(
                    text = "سيتم تطوير وظائف هذه الشاشة وربطها بقاعدة البيانات في مراحل التنفيذ التالية.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
