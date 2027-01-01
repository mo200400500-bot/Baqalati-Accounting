package com.baqalati.accounting

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.baqalati.accounting.license.LicenseScreen
import com.baqalati.sync.EmployeeWritePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val EmeraldPrimary = Color(0xFF065F46)
private val EmeraldBright = Color(0xFF10B981)
private val EmeraldSoft = Color(0xFFD1FAE5)
private val AmberAccent = Color(0xFFB45309)
private val AmberSoft = Color(0xFFFEF3C7)
private val SlateCanvas = Color(0xFFF3F6F5)
private val SurfacePure = Color(0xFFFFFFFF)
private val InkDark = Color(0xFF0F172A)
private val InkMuted = Color(0xFF475569)
private val BorderSoft = Color(0xFFE2E8F0)
private val DangerRed = Color(0xFFDC2626)
private val DangerSoft = Color(0xFFFEE2E2)
private val InfoBlue = Color(0xFF1D4ED8)
private val InfoSoft = Color(0xFFDBEAFE)

private data class ServiceStyleTheme(
    val id: String,
    val title: String,
    val subtitle: String,
    val primaryColor: Color,
    val accentColor: Color,
    val softBadgeColor: Color,
    val containerColor: Color
)

private fun serviceStyleFor(screen: String): ServiceStyleTheme = when (screen) {
    "home" -> ServiceStyleTheme(
        id = "dashboard_service",
        title = "مركز العمليات اليومية",
        subtitle = "متابعة لحظية للسيولة والمخزون والعمليات",
        primaryColor = EmeraldPrimary,
        accentColor = EmeraldBright,
        softBadgeColor = EmeraldSoft,
        containerColor = Color(0xFFECFDF5)
    )
    "products" -> ServiceStyleTheme(
        id = "inventory_service",
        title = "خدمة إدارة الأصناف والمخزون",
        subtitle = "شجرة التصنيفات، وحدات القياس، والباركود",
        primaryColor = Color(0xFF0F766E),
        accentColor = Color(0xFF14B8A6),
        softBadgeColor = Color(0xFFCCFBF1),
        containerColor = Color(0xFFF0FDFA)
    )
    "parties" -> ServiceStyleTheme(
        id = "parties_service",
        title = "خدمة حسابات العملاء والموردين",
        subtitle = "كشوف الحساب التفصيلية والأرصدة والذمم",
        primaryColor = InfoBlue,
        accentColor = Color(0xFF3B82F6),
        softBadgeColor = InfoSoft,
        containerColor = Color(0xFFEFF6FF)
    )
    "sale", "purchase" -> ServiceStyleTheme(
        id = "pos_service",
        title = "خدمة الكاشير والفواتير",
        subtitle = "كاشير سريع، شجرة تصنيفات ووحدات، وبحث فوري",
        primaryColor = Color(0xFF047857),
        accentColor = EmeraldBright,
        softBadgeColor = EmeraldSoft,
        containerColor = Color(0xFFECFDF5)
    )
    "cash" -> ServiceStyleTheme(
        id = "treasury_service",
        title = "خدمة الخزينة والسندات",
        subtitle = "سندات القبض والصرف وتسويات الحسابات",
        primaryColor = AmberAccent,
        accentColor = Color(0xFFD97706),
        softBadgeColor = AmberSoft,
        containerColor = Color(0xFFFFFBEB)
    )
    "expenses" -> ServiceStyleTheme(
        id = "expenses_service",
        title = "خدمة المصروفات التشغيلية",
        subtitle = "تسجيل ومراقبة المصروفات اليومية والشهرية",
        primaryColor = Color(0xFF9A3412),
        accentColor = Color(0xFFEA580C),
        softBadgeColor = Color(0xFFFFEDD5),
        containerColor = Color(0xFFFFF7ED)
    )
    "ledger" -> ServiceStyleTheme(
        id = "ledger_service",
        title = "خدمة القيود والحركات",
        subtitle = "اليومية المحاسبية وحركة المخزون والسندات",
        primaryColor = Color(0xFF4338CA),
        accentColor = Color(0xFF6366F1),
        softBadgeColor = Color(0xFFE0E7FF),
        containerColor = Color(0xFFEEF2FF)
    )
    "reports" -> ServiceStyleTheme(
        id = "reports_service",
        title = "خدمة التقارير والختام السنوي",
        subtitle = "الأرباح والخسائر، الأرصدة، وإقفال السنوات المالية",
        primaryColor = Color(0xFF6D28D9),
        accentColor = Color(0xFF8B5CF6),
        softBadgeColor = Color(0xFFEDE9FE),
        containerColor = Color(0xFFF5F3FF)
    )
    else -> ServiceStyleTheme(
        id = "general_service",
        title = "الخدمات المحاسبية",
        subtitle = "إدارة شاملة لنقاط البيع والحسابات",
        primaryColor = EmeraldPrimary,
        accentColor = EmeraldBright,
        softBadgeColor = EmeraldSoft,
        containerColor = Color(0xFFECFDF5)
    )
}

@Composable
private fun ServiceStyleBanner(
    screen: String,
    modifier: Modifier = Modifier
) {
    val style = serviceStyleFor(screen)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = style.containerColor,
        border = BorderStroke(1.dp, style.primaryColor.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(style.accentColor)
                )
                Column {
                    Text(
                        text = style.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = style.primaryColor
                    )
                    Text(
                        text = style.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = style.softBadgeColor
            ) {
                Text(
                    text = "نمط الخدمة",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.primaryColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun ensureAppVisible(activity: Activity) {
    activity.window.decorView.post {
        val root = activity.window.decorView.findViewById<View>(android.R.id.content)
        root?.alpha = 1f
        root?.visibility = View.VISIBLE
        (root as? ViewGroup)?.let { forceVisibleRecursive(it) }
    }
}

private fun forceVisibleRecursive(group: ViewGroup) {
    for (i in 0 until group.childCount) {
        val child = group.getChildAt(i)
        child.alpha = 1f
        child.visibility = View.VISIBLE
        if (child is ViewGroup) {
            forceVisibleRecursive(child)
        }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var database: BaqalatiDatabase
    private var activeBarcodeCallback: ((String) -> Unit)? = null
    private var activeErrorCallback: ((String) -> Unit)? = null

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        val callback = activeBarcodeCallback
        activeBarcodeCallback = null
        val contents = result.contents?.trim().orEmpty()
        if (contents.isNotEmpty()) {
            callback?.invoke(contents)
        } else {
            activeErrorCallback?.invoke("لم يتم التقاط أي باركود أو رمز QR")
        }
        activeErrorCallback = null
    }

    private var pendingExportAction: ((Uri) -> Unit)? = null
    private var pendingImportAction: ((Uri) -> Unit)? = null

    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val action = pendingExportAction
        pendingExportAction = null
        if (uri != null) action?.invoke(uri)
    }

    private val openBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val action = pendingImportAction
        pendingImportAction = null
        if (uri != null) action?.invoke(uri)
    }

    fun launchBarcodeScanner(
        onScanned: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        activeBarcodeCallback = onScanned
        activeErrorCallback = onError
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.ALL_CODE_TYPES)
            setPrompt("وجّه الكاميرا نحو باركود الصنف أو رمز QR")
            setCameraId(0)
            setBeepEnabled(true)
            setBarcodeImageEnabled(false)
            setOrientationLocked(false)
        }
        runCatching {
            barcodeLauncher.launch(options)
        }.onFailure {
            activeBarcodeCallback = null
            activeErrorCallback = null
            onError(it.message ?: "تعذر تشغيل ماسح الباركود")
        }
    }

    fun requestBackupExport(defaultFileName: String, onTargetReady: (Uri) -> Unit) {
        pendingExportAction = onTargetReady
        createBackupLauncher.launch(defaultFileName)
    }

    fun requestBackupImport(onSourceReady: (Uri) -> Unit) {
        pendingImportAction = onSourceReady
        openBackupLauncher.launch(arrayOf("*/*"))
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationsHelper.ensureChannel(this)
        ensureAppVisible(this)
        database = BaqalatiDatabase(this)
        val cloudLinked = database.isCloudLinked()
        EmployeeLocalWriteGate.configure(
            linked = cloudLinked,
            activeRole = null,
            entityOverrides = emptyMap(),
            membershipVerified = !cloudLinked
        )
        if (BaqalatiCloud.session(this) != null && database.organizationUuid().isNotBlank()) {
            BaqalatiSyncWorker.schedule(this)
            BaqalatiSyncWorker.runNow(this)
        }
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isWideScreen = windowSizeClass.widthSizeClass >= WindowWidthSizeClass.Medium
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BaqalatiTheme {
                    BaqalatiApp(
                        db = database,
                        isWideScreen = isWideScreen,
                        onScanBarcode = { onScanned, onErr -> launchBarcodeScanner(onScanned, onErr) },
                        onExportBackup = { fileName, onDone -> requestBackupExport(fileName, onDone) },
                        onImportBackup = { onDone -> requestBackupImport(onDone) }
                    )
                }
            }
        }
        ensureAppVisible(this)
    }

    override fun onResume() {
        super.onResume()
        ensureAppVisible(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::database.isInitialized) {
            runCatching { database.close() }
        }
    }
}

@Composable
private fun BaqalatiTheme(content: @Composable () -> Unit) {
    val colorScheme = lightColorScheme(
        primary = EmeraldPrimary,
        onPrimary = Color.White,
        primaryContainer = EmeraldSoft,
        onPrimaryContainer = EmeraldPrimary,
        secondary = AmberAccent,
        onSecondary = Color.White,
        secondaryContainer = AmberSoft,
        onSecondaryContainer = AmberAccent,
        background = SlateCanvas,
        onBackground = InkDark,
        surface = SurfacePure,
        onSurface = InkDark,
        surfaceVariant = Color(0xFFF8FAFC),
        onSurfaceVariant = InkMuted,
        outline = BorderSoft,
        error = DangerRed,
        onError = Color.White,
        errorContainer = DangerSoft,
        onErrorContainer = DangerRed
    )
    MaterialTheme(colorScheme = colorScheme, content = content)
}

private data class NavItem(val route: String, val label: String, val icon: ImageVector)

private fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)

private fun qtyText(value: Double): String =
    if (abs(value - value.toLong()) < 0.0001) value.toLong().toString()
    else String.format(Locale.US, "%,.2f", value)

private fun formatInvoiceTotalWithCurrency(total: Double, currencyCode: String): String =
    "${money(total)} ${currencyLabel(currencyCode)}"

private fun showMainActivityCenteredError(context: Context, message: String) {
    val cleanMessage = message.trim().ifBlank { "حدث خطأ غير متوقع" }
    val activity = context as? Activity
    if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
        val rootView = activity.window?.decorView as? ViewGroup
        if (rootView != null) {
            rootView.findViewWithTag<View>("centered_error_overlay")?.let { existing ->
                rootView.removeView(existing)
            }

            val overlay = FrameLayout(activity).apply {
                tag = "centered_error_overlay"
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.parseColor("#880F172A"))
                isClickable = true
                isFocusable = true
            }

            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpToPx(activity, 22), dpToPx(activity, 20), dpToPx(activity, 22), dpToPx(activity, 18))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(AndroidColor.WHITE)
                    cornerRadius = dpToPx(activity, 20).toFloat()
                    setStroke(dpToPx(activity, 1), AndroidColor.parseColor("#FECACA"))
                }
                elevation = dpToPx(activity, 12).toFloat()
                layoutParams = FrameLayout.LayoutParams(
                    dpToPx(activity, 320).coerceAtMost(
                        (activity.resources.displayMetrics.widthPixels * 0.88f).toInt()
                    ),
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.CENTER
                )
            }

            val titleView = TextView(activity).apply {
                text = "تنبيه"
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AndroidColor.parseColor("#991B1B"))
                gravity = android.view.Gravity.START
                textDirection = View.TEXT_DIRECTION_LOCALE
            }

            val messageView = TextView(activity).apply {
                text = cleanMessage
                textSize = 15f
                setTextColor(AndroidColor.parseColor("#1E293B"))
                gravity = android.view.Gravity.START
                textDirection = View.TEXT_DIRECTION_LOCALE
                setLineSpacing(dpToPx(activity, 4).toFloat(), 1.15f)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = dpToPx(activity, 10)
                layoutParams = lp
            }

            val okButton = android.widget.Button(activity).apply {
                text = "حسناً"
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(AndroidColor.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(AndroidColor.parseColor("#DC2626"))
                    cornerRadius = dpToPx(activity, 12).toFloat()
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(activity, 44)
                )
                lp.topMargin = dpToPx(activity, 16)
                layoutParams = lp
                setOnClickListener { rootView.removeView(overlay) }
            }

            overlay.setOnClickListener { rootView.removeView(overlay) }
            card.addView(titleView)
            card.addView(messageView)
            card.addView(okButton)
            overlay.addView(card)
            rootView.addView(overlay)
            return
        }
    }

    val toast = android.widget.Toast.makeText(context, cleanMessage, android.widget.Toast.LENGTH_LONG)
    toast.setGravity(android.view.Gravity.CENTER, 0, 0)
    toast.show()
}

@Composable
private fun MainActivityCenteredErrorDialog(
    message: String,
    onDismiss: () -> Unit
) {
    if (message.isBlank()) return
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfacePure,
            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.25f)),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(DangerSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = DangerRed
                        )
                    }
                    Text(
                        text = "تنبيه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DangerRed
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkDark,
                    lineHeight = 22.sp
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حسناً", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MissingProductSearchDialog(
    query: String,
    onDismiss: () -> Unit,
    onGoToAddProduct: (String) -> Unit
) {
    if (query.isBlank()) return
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfacePure,
            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(AmberSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AmberAccent
                        )
                    }
                    Text(
                        text = "الصنف غير موجود",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AmberAccent
                    )
                }
                Text(
                    text = "لم يتم العثور على أي صنف مطابق لـ \"$query\" في المخزون أو الباركود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkDark,
                    lineHeight = 22.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إغلاق")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onGoToAddProduct(query.trim())
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("إضافة صنف")
                    }
                }
            }
        }
    }
}

private fun currencyLabel(code: String): String = when (code) {
    "YER" -> "ريال يمني"
    "SAR" -> "ريال سعودي"
    "USD" -> "دولار أمريكي"
    else -> code
}

private fun currencyShortLabel(code: String): String = when (code) {
    "YER" -> "ر.ي"
    "SAR" -> "ر.س"
    "USD" -> "$"
    else -> code
}

private data class StoreBrandingData(
    val storeName: String = "",
    val phone: String = "",
    val address: String = "",
    val notes: String = ""
)

private fun loadStoreBranding(context: Context): StoreBrandingData {
    val prefs = context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE)
    val settingsPrefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
    val name = prefs.getString("store_name", null)
        ?: settingsPrefs.getString("store_name", "")
    val phone = prefs.getString("store_phone", null)
        ?: settingsPrefs.getString("store_phone", "")
    val address = prefs.getString("store_address", null)
        ?: settingsPrefs.getString("store_address", "")
    val notes = prefs.getString("store_notes", null)
        ?: settingsPrefs.getString("receipt_footer", "")
    return StoreBrandingData(
        storeName = name.orEmpty().trim().let { if (it == "بقالة الجنوبي التجارية") "" else it },
        phone = phone.orEmpty().trim(),
        address = address.orEmpty().trim(),
        notes = notes.orEmpty().trim()
    )
}

private fun saveStoreBranding(context: Context, branding: StoreBrandingData) {
    val cleanName = branding.storeName.trim()
    val cleanPhone = branding.phone.trim()
    val cleanAddress = branding.address.trim()
    val cleanNotes = branding.notes.trim()
    context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE)
        .edit()
        .putString("store_name", cleanName)
        .putString("store_phone", cleanPhone)
        .putString("store_address", cleanAddress)
        .putString("store_notes", cleanNotes)
        .apply()
    context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        .edit()
        .putString("store_name", cleanName)
        .putString("store_phone", cleanPhone)
        .putString("store_address", cleanAddress)
        .putString("receipt_footer", cleanNotes)
        .apply()
}

private fun dpToPx(context: Context, dp: Int): Int =
    (dp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

private fun renderViewToBitmap(view: View, widthPx: Int): Bitmap {
    val measureSpecWidth = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
    val measureSpecHeight = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    view.measure(measureSpecWidth, measureSpecHeight)
    val measuredHeight = view.measuredHeight.coerceAtLeast(dpToPx(view.context, 120))
    view.layout(0, 0, widthPx, measuredHeight)
    val bitmap = Bitmap.createBitmap(widthPx, measuredHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(AndroidColor.WHITE)
    view.draw(canvas)
    return bitmap
}

private fun buildReceiptPaperView(
    context: Context,
    branding: StoreBrandingData,
    docTitle: String,
    docNumber: String,
    dateText: String,
    partyName: String,
    lines: List<Pair<String, String>>,
    summaryRows: List<Pair<String, String>>,
    footerNote: String,
    qrPayload: String? = null
): View {
    val pad = dpToPx(context, 14)
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(AndroidColor.WHITE)
        setPadding(pad, pad, pad, pad)
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        textDirection = View.TEXT_DIRECTION_RTL
    }

    fun addCenteredText(txt: String, sizeSp: Float, bold: Boolean, colorHex: String = "#0F172A", topDp: Int = 2) {
        val tv = TextView(context).apply {
            text = txt
            textSize = sizeSp
            setTextColor(AndroidColor.parseColor(colorHex))
            setTypeface(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            gravity = android.view.Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dpToPx(context, topDp)
            layoutParams = lp
        }
        container.addView(tv)
    }

    fun addDivider(topDp: Int = 8, bottomDp: Int = 8) {
        val v = View(context).apply {
            setBackgroundColor(AndroidColor.parseColor("#CBD5E1"))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(context, 1))
            lp.topMargin = dpToPx(context, topDp)
            lp.bottomMargin = dpToPx(context, bottomDp)
            layoutParams = lp
        }
        container.addView(v)
    }

    fun addKeyValueRow(label: String, value: String, boldValue: Boolean = false, valueColorHex: String = "#0F172A") {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dpToPx(context, 3)
            layoutParams = lp
        }
        val tvLabel = TextView(context).apply {
            text = label
            textSize = 12.5f
            setTextColor(AndroidColor.parseColor("#475569"))
            setTypeface(Typeface.SANS_SERIF, Typeface.NORMAL)
            gravity = android.view.Gravity.START
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvVal = TextView(context).apply {
            text = value
            textSize = 12.5f
            setTextColor(AndroidColor.parseColor(valueColorHex))
            setTypeface(Typeface.SANS_SERIF, if (boldValue) Typeface.BOLD else Typeface.NORMAL)
            gravity = android.view.Gravity.END
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        row.addView(tvLabel)
        row.addView(tvVal)
        container.addView(row)
    }

    if (branding.storeName.isNotBlank()) {
        addCenteredText(branding.storeName, 16f, bold = true, colorHex = "#065F46", topDp = 0)
    }
    if (branding.phone.isNotBlank()) addCenteredText("هاتف: ${branding.phone}", 11.5f, bold = false, colorHex = "#475569", topDp = 2)
    if (branding.address.isNotBlank()) addCenteredText(branding.address, 11.5f, bold = false, colorHex = "#475569", topDp = 1)
    addCenteredText(docTitle, 13.5f, bold = true, colorHex = "#0F172A", topDp = 6)

    addDivider()
    addKeyValueRow("رقم المستند:", docNumber, boldValue = true)
    addKeyValueRow("التاريخ:", dateText)
    if (partyName.isNotBlank()) addKeyValueRow("الطرف / الحساب:", partyName, boldValue = true)

    if (lines.isNotEmpty()) {
        addDivider()
        lines.forEach { (itemTitle, itemMeta) ->
            val itemBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.topMargin = dpToPx(context, 4)
                layoutParams = lp
            }
            val tvTitle = TextView(context).apply {
                text = itemTitle
                textSize = 12.5f
                setTextColor(AndroidColor.parseColor("#0F172A"))
                setTypeface(Typeface.SANS_SERIF, Typeface.BOLD)
                gravity = android.view.Gravity.START
                ellipsize = TextUtils.TruncateAt.END
                maxLines = 2
            }
            val tvMeta = TextView(context).apply {
                text = itemMeta
                textSize = 11.5f
                setTextColor(AndroidColor.parseColor("#334155"))
                setTypeface(Typeface.SANS_SERIF, Typeface.NORMAL)
                gravity = android.view.Gravity.START
            }
            itemBox.addView(tvTitle)
            itemBox.addView(tvMeta)
            container.addView(itemBox)
        }
    }

    if (summaryRows.isNotEmpty()) {
        addDivider()
        summaryRows.forEachIndexed { idx, (k, v) ->
            val isLast = idx == summaryRows.lastIndex
            addKeyValueRow(
                label = k,
                value = v,
                boldValue = isLast || idx == 0,
                valueColorHex = if (isLast) "#065F46" else "#0F172A"
            )
        }
    }

    if (!qrPayload.isNullOrBlank()) {
        val qrBmp = generateQrBitmap(qrPayload, sizePx = dpToPx(context, 132))
        if (qrBmp != null) {
            addDivider(topDp = 8, bottomDp = 6)
            val qrView = android.widget.ImageView(context).apply {
                setImageBitmap(qrBmp)
                val lp = LinearLayout.LayoutParams(dpToPx(context, 132), dpToPx(context, 132)).apply {
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                }
                layoutParams = lp
            }
            container.addView(qrView)
            addCenteredText("رمز تحقق الفاتورة", 10.5f, bold = false, colorHex = "#64748B", topDp = 3)
        }
    }

    if (footerNote.isNotBlank()) {
        addDivider(topDp = 8, bottomDp = 6)
        addCenteredText(footerNote, 11.5f, bold = true, colorHex = "#334155", topDp = 0)
    }

    return container
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    if (content.isBlank() || sizePx <= 0) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp
    }.getOrNull()
}

private fun saveBitmapToGalleryOrCache(context: Context, bitmap: Bitmap, baseFileName: String): Uri? {
    val safeName = baseFileName.replace(Regex("[^A-Za-z0-9_\\-]"), "_") + "_" + System.currentTimeMillis()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$safeName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Baqalati")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
            runCatching {
                val output = resolver.openOutputStream(uri) ?: error("تعذر فتح ملف صورة الطباعة")
                output.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "تعذر حفظ صورة الطباعة" }
                    out.flush()
                }
                val doneValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, doneValues, null, null)
            }.onFailure {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            return uri
        }
    }
    val dir = File(context.cacheDir, "prints").apply { mkdirs() }
    val outFile = File(dir, "$safeName.png")
    FileOutputStream(outFile).use { out ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "تعذر حفظ صورة الطباعة" }
        out.flush()
    }
    check(outFile.isFile && outFile.length() > 0L) { "ملف صورة الطباعة فارغ" }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
}

private fun saveBitmapToPdfCache(context: Context, bitmap: Bitmap, baseFileName: String): Uri? {
    val safeName = baseFileName.replace(Regex("[^A-Za-z0-9_\\-]"), "_") + "_" + System.currentTimeMillis()
    val dir = File(context.cacheDir, "prints").apply { mkdirs() }
    val pdfFile = File(dir, "$safeName.pdf")
    val pdfDoc = PdfDocument()
    try {
        val pageWidth = 595
        val margin = 24
        val contentWidth = pageWidth - (margin * 2)
        val scale = contentWidth.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val scaledHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val pageHeight = (scaledHeight + margin * 2).coerceAtLeast(320)

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDoc.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(AndroidColor.WHITE)
        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, contentWidth, scaledHeight, true)
        canvas.drawBitmap(scaledBitmap, margin.toFloat(), margin.toFloat(), null)
        if (scaledBitmap !== bitmap) scaledBitmap.recycle()
        pdfDoc.finishPage(page)

        FileOutputStream(pdfFile).use { out ->
            pdfDoc.writeTo(out)
        }
    } finally {
        pdfDoc.close()
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
}

private fun shareFileUri(context: Context, uri: Uri, mimeType: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}

private fun shareTextPlain(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}

@Composable
private fun PrintableDocumentDialog(
    title: String,
    baseFileName: String,
    plainTextFallback: String,
    paperViewFactory: (Context, StoreBrandingData) -> View,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val branding = remember { loadStoreBranding(context) }
    var paperWidthMm by remember { mutableIntStateOf(80) }
    var statusMessage by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfacePure,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }

                Text("مقاس ورقة الطباعة الحرارية:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(58, 80).forEach { widthMm ->
                        val selected = paperWidthMm == widthMm
                        FilterChip(
                            selected = selected,
                            onClick = { paperWidthMm = widthMm },
                            label = { Text(if (widthMm == 58) "ورقة 58mm" else "ورقة 80mm") }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, BorderSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val previewWidthPx = dpToPx(context, if (paperWidthMm == 58) 230 else 300)
                        val previewBitmap = remember(paperWidthMm, branding, baseFileName) {
                            val paperView = paperViewFactory(context, branding)
                            renderViewToBitmap(paperView, previewWidthPx)
                        }
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "معاينة الإيصال",
                            modifier = Modifier
                                .fillMaxWidth(if (paperWidthMm == 58) 0.72f else 0.95f)
                                .background(Color.White)
                        )
                    }
                }

                if (statusMessage.isNotBlank()) {
                    Text(statusMessage, color = EmeraldPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            runCatching {
                                val widthPx = dpToPx(context, if (paperWidthMm == 58) 240 else 320)
                                val bmp = renderViewToBitmap(paperViewFactory(context, branding), widthPx)
                                val uri = saveBitmapToGalleryOrCache(context, bmp, "${baseFileName}_${paperWidthMm}mm")
                                    ?: error("تعذر حفظ صورة الإيصال")
                                statusMessage = "تم حفظ صورة الإيصال (${paperWidthMm}mm) بنجاح"
                                shareFileUri(context, uri, "image/png", "طباعة أو مشاركة صورة الإيصال")
                            }.onFailure {
                                showMainActivityCenteredError(context, it.message ?: "تعذر إنشاء صورة الإيصال")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("صورة / طباعة")
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val widthPx = dpToPx(context, if (paperWidthMm == 58) 240 else 320)
                                val bmp = renderViewToBitmap(paperViewFactory(context, branding), widthPx)
                                val pdfUri = saveBitmapToPdfCache(context, bmp, "${baseFileName}_${paperWidthMm}mm")
                                    ?: error("تعذر إنشاء ملف PDF")
                                statusMessage = "تم إنشاء ملف PDF (${paperWidthMm}mm) بنجاح"
                                shareFileUri(context, pdfUri, "application/pdf", "مشاركة أو طباعة PDF")
                            }.onFailure {
                                showMainActivityCenteredError(context, it.message ?: "تعذر إنشاء ملف PDF")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(title, plainTextFallback))
                                statusMessage = "تم نسخ النص إلى الحافظة"
                            }.onFailure {
                                showMainActivityCenteredError(context, "تعذر النسخ إلى الحافظة")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نسخ نص")
                    }

                    OutlinedButton(
                        onClick = { shareTextPlain(context, plainTextFallback, title) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة نص")
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreBrandingDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val current = remember { loadStoreBranding(context) }
    val prefs = remember { context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE) }
    var storeName by remember { mutableStateOf(current.storeName) }
    var phone by remember { mutableStateOf(current.phone) }
    var address by remember { mutableStateOf(current.address) }
    var notes by remember { mutableStateOf(current.notes) }
    var imageRevision by remember { mutableIntStateOf(0) }
    var imageError by remember { mutableStateOf("") }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            if (StoreBranding.saveCustomLogoFromUri(context, prefs, uri)) {
                imageRevision++
                imageError = "تم حفظ شعار البقالة"
            } else imageError = "تعذر قراءة الصورة المختارة"
        }
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            if (StoreBranding.saveCustomBackgroundFromUri(context, prefs, uri)) {
                imageRevision++
                imageError = "تم حفظ خلفية البقالة"
            } else imageError = "تعذر قراءة صورة الخلفية"
        }
    }
    val logo = remember(imageRevision) { StoreBranding.loadCustomLogoBitmap(context, prefs) }
    val background = remember(imageRevision) { StoreBranding.loadCustomBackgroundBitmap(context, prefs) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = SurfacePure, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("هوية المتجر وبيانات الفواتير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("اسم المتجر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("تذييل الفاتورة / رسالة الشكر") }, modifier = Modifier.fillMaxWidth())
                HorizontalDivider()
                Text("شعار المتجر", fontWeight = FontWeight.Bold)
                if (logo != null) Image(bitmap = logo.asImageBitmap(), contentDescription = "معاينة الشعار", modifier = Modifier.size(92.dp).align(Alignment.CenterHorizontally))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { logoPicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("اختيار الشعار") }
                    OutlinedButton(onClick = { StoreBranding.clearCustomLogo(context, prefs); imageRevision++ }, modifier = Modifier.weight(1f)) { Text("إزالة الشعار") }
                }
                Text("خلفية المتجر", fontWeight = FontWeight.Bold)
                if (background != null) Image(bitmap = background.asImageBitmap(), contentDescription = "معاينة الخلفية", modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp)))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { backgroundPicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("اختيار الخلفية") }
                    OutlinedButton(onClick = { StoreBranding.clearCustomBackground(context, prefs); imageRevision++ }, modifier = Modifier.weight(1f)) { Text("إزالة الخلفية") }
                }
                if (imageError.isNotBlank()) Text(imageError, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("إغلاق") }
                    Button(onClick = {
                        saveStoreBranding(context, StoreBrandingData(storeName, phone, address, notes))
                        onSaved()
                        onDismiss()
                    }, modifier = Modifier.weight(1f)) { Text("حفظ البيانات") }
                }
            }
        }
    }
}

@Composable
private fun WhatsappSettingsDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var autoSend by remember { mutableStateOf(StoreBranding.isWhatsappAutoSendEnabled(context)) }
    var sendFormat by remember { mutableStateOf(StoreBranding.getWhatsappSendFormat(context)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = SurfacePure, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "إعدادات إرسال الفواتير عبر واتساب",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("إرسال تلقائي بعد حفظ الفاتورة", fontWeight = FontWeight.Bold)
                        Text(
                            text = "الانتقال التلقائي إلى واتساب فور اعتماد الفاتورة",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                    Switch(checked = autoSend, onCheckedChange = { autoSend = it })
                }

                HorizontalDivider()
                Text("أفضلية صيغة إرسال الفاتورة:", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = sendFormat == StoreBranding.WHATSAPP_FORMAT_IMAGE,
                        onClick = { sendFormat = StoreBranding.WHATSAPP_FORMAT_IMAGE },
                        label = { Text("صورة فاتورة") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = sendFormat == StoreBranding.WHATSAPP_FORMAT_TEXT,
                        onClick = { sendFormat = StoreBranding.WHATSAPP_FORMAT_TEXT },
                        label = { Text("فاتورة كتابية (نص)") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                    Button(
                        onClick = {
                            StoreBranding.setWhatsappAutoSendEnabled(context, autoSend)
                            StoreBranding.setWhatsappSendFormat(context, sendFormat)
                            onSaved()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("حفظ") }
                }
            }
        }
    }
}

private fun exportDatabaseToUri(context: Context, db: BaqalatiDatabase, targetUri: Uri) {
    db.close()
    val dbFile = context.getDatabasePath("baqalati.db")
    if (!dbFile.exists()) error("ملف قاعدة البيانات غير موجود")
    val outStream: OutputStream = context.contentResolver.openOutputStream(targetUri, "wt")
        ?: error("تعذر فتح ملف النسخة الاحتياطية للكتابة")
    outStream.use { out ->
        FileInputStream(dbFile).use { input ->
            input.copyTo(out)
        }
    }
    db.writableDatabase
}

private fun importDatabaseFromUri(context: Context, db: BaqalatiDatabase, sourceUri: Uri) {
    db.close()
    val dbFile = context.getDatabasePath("baqalati.db")
    dbFile.parentFile?.mkdirs()
    val inStream: InputStream = context.contentResolver.openInputStream(sourceUri)
        ?: error("تعذر قراءة ملف النسخة الاحتياطية")
    val tempFile = File(context.cacheDir, "restore_check_${System.currentTimeMillis()}.db")
    inStream.use { input ->
        FileOutputStream(tempFile).use { out ->
            input.copyTo(out)
        }
    }
    if (!tempFile.exists() || tempFile.length() < 16) {
        tempFile.delete()
        error("الملف المحدد فارغ أو غير صالح")
    }
    val header = ByteArray(16)
    FileInputStream(tempFile).use { it.read(header) }
    val sqlHeader = String(header, Charsets.UTF_8)
    if (!sqlHeader.startsWith("SQLite format 3")) {
        tempFile.delete()
        error("الملف المحدد ليس قاعدة بيانات SQLite صالحة")
    }
    FileInputStream(tempFile).use { input ->
        FileOutputStream(dbFile, false).use { out ->
            input.copyTo(out)
        }
    }
    tempFile.delete()
    File(dbFile.path + "-wal").delete()
    File(dbFile.path + "-shm").delete()
    File(dbFile.path + "-journal").delete()
    db.writableDatabase
}

@Composable
private fun SettingActionCard(title: String, description: String, icon: ImageVector, action: () -> Unit) {
    Card(onClick = action, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SurfacePure)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(30.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = InkMuted)
        }
    }
}

@Composable
private fun SettingsHubScreen(
    onStore: () -> Unit,
    onWhatsapp: () -> Unit,
    onBackup: () -> Unit,
    onLicense: () -> Unit,
    onAnnual: () -> Unit,
    onCloud: () -> Unit,
    onCurrencies: () -> Unit
) {
    val context = LocalContext.current
    val autoEnabled = StoreBranding.isWhatsappAutoSendEnabled(context)
    val formatLabel = if (StoreBranding.getWhatsappSendFormat(context) == StoreBranding.WHATSAPP_FORMAT_TEXT) {
        "نص كتابي"
    } else {
        "صورة فاتورة"
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مركز إعدادات التطبيق", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("إدارة هوية المتجر والسحابة والعملات والنسخ الاحتياطي والترخيص والإقفال المالي.", color = InkMuted)
        SettingActionCard("بيانات المتجر والشعار والخلفية", "تخصيص الاسم والبيانات والصور", Icons.Default.Storefront, onStore)
        SettingActionCard(
            title = "إرسال واتساب التلقائي وصيغة الفاتورة",
            description = "الحالة: ${if (autoEnabled) "مفعّل" else "معطّل"} • الصيغة المفضلة: $formatLabel",
            icon = Icons.Default.Share,
            action = onWhatsapp
        )
        SettingActionCard("النسخ الاحتياطي والاستعادة", "نسخ محلي وخارجي وجدولة يومية", Icons.Default.Backup, onBackup)
        SettingActionCard("ترخيص التطبيق", "معرّف الجهاز والتحقق من مفتاح RSA", Icons.Default.VerifiedUser, onLicense)
        SettingActionCard("الإقفال السنوي", "مراجعة الأرصدة وحفظ سجل السنة المالية", Icons.Default.EventAvailable, onAnnual)
        SettingActionCard("العملات وأسعار الصرف", "إضافة عملات جديدة وتفعيلها وتحديث أسعار التحويل", Icons.Default.AttachMoney, onCurrencies)
        SettingActionCard("الحساب السحابي والموظفون", "تسجيل الدخول وربط المنشأة وهذا الجهاز", Icons.Default.Cloud, onCloud)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaqalatiApp(
    db: BaqalatiDatabase,
    isWideScreen: Boolean,
    onScanBarcode: ((String) -> Unit, (String) -> Unit) -> Unit,
    onExportBackup: (String, (Uri) -> Unit) -> Unit,
    onImportBackup: ((Uri) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    var refresh by remember { mutableIntStateOf(0) }
    var drawerOpen by remember { mutableStateOf(false) }
    var editingInvoiceId by remember { mutableStateOf<Long?>(null) }
    var statementParty by remember { mutableStateOf<Party?>(null) }
    var showBrandingDialog by remember { mutableStateOf(false) }
    var showWhatsappDialog by remember { mutableStateOf(false) }
    var globalDialogError by remember { mutableStateOf("") }
    var globalBannerMessage by remember { mutableStateOf("") }
    var membershipRefresh by remember { mutableIntStateOf(0) }
    var employeeMembership by remember { mutableStateOf<BaqalatiCloud.Membership?>(null) }
    var membershipLoading by remember { mutableStateOf(db.isCloudLinked()) }
    var membershipError by remember { mutableStateOf("") }

    LaunchedEffect(membershipRefresh) {
        EmployeeLocalWriteGate.configure(
            linked = db.isCloudLinked(),
            activeRole = null,
            entityOverrides = emptyMap(),
            membershipVerified = !db.isCloudLinked()
        )
        if (!db.isCloudLinked()) {
            employeeMembership = null
            membershipError = ""
            membershipLoading = false
            return@LaunchedEffect
        }
        membershipLoading = true
        membershipError = ""
        val localOrganization = db.organizationUuid()
        val session = BaqalatiCloud.session(context)
        if (session == null) {
            employeeMembership = null
            membershipError = "يلزم تسجيل الدخول للتحقق من صلاحيات المنشأة"
            EmployeeLocalWriteGate.configure(true, null, emptyMap(), false)
            membershipLoading = false
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val active = BaqalatiCloud.activeSession(context) ?: error("انتهت الجلسة")
                val membership = BaqalatiCloud.findMembership(active)
                    ?: error("لا توجد عضوية نشطة لهذا الحساب")
                require(com.baqalati.sync.SyncEntityPolicy.isSameOrganization(
                    localOrganization, membership.organizationId
                )) { "عضوية الحساب لا تطابق المنشأة المحلية" }
                BaqalatiCloud.cacheMembership(context, active, membership)
                membership
            }.recoverCatching {
                BaqalatiCloud.cachedMembership(context, session, localOrganization)
                    ?: throw it
            }
        }
        employeeMembership = result.getOrNull()
        val resolvedMembership = result.getOrNull()
        val resolvedOverrides = buildMap {
            val permissions = resolvedMembership?.permissions ?: return@buildMap
            val keys = permissions.keys()
            while (keys.hasNext()) {
                val entity = keys.next()
                val configured = permissions.optJSONObject(entity)
                if (configured?.has("write") == true) put(entity, configured.optBoolean("write"))
            }
        }
        EmployeeLocalWriteGate.configure(
            linked = true,
            activeRole = resolvedMembership?.role,
            entityOverrides = resolvedOverrides,
            membershipVerified = resolvedMembership != null
        )
        membershipError = result.exceptionOrNull()?.message.orEmpty()
        membershipLoading = false
    }

    val cloudRestricted = db.isCloudLinked()
    val employeeOverrides = remember(employeeMembership) {
        buildMap {
            val permissions = employeeMembership?.permissions ?: return@buildMap
            val keys = permissions.keys()
            while (keys.hasNext()) {
                val entity = keys.next()
                val configured = permissions.optJSONObject(entity)
                if (configured?.has("write") == true) put(entity, configured.optBoolean("write"))
            }
        }
    }
    fun canOpenEmployeeRoute(route: String): Boolean {
        if (!cloudRestricted) return true
        val membership = employeeMembership ?: return route == "home" || route == "cloud"
        return EmployeeWritePolicy.canAccessScreen(membership.role, route, employeeOverrides)
    }

    val navItems = remember {
        listOf(
            NavItem("home", "الرئيسية", Icons.Default.Dashboard),
            NavItem("products", "الأصناف", Icons.Default.Inventory2),
            NavItem("parties", "الحسابات", Icons.Default.People),
            NavItem("sale", "بيع", Icons.Default.PointOfSale),
            NavItem("purchase", "شراء", Icons.Default.ShoppingCart),
            NavItem("cash", "الخزينة", Icons.Default.AccountBalanceWallet),
            NavItem("expenses", "المصروفات", Icons.Default.Payments),
            NavItem("ledger", "القيود", Icons.Default.ReceiptLong),
            NavItem("reports", "التقارير", Icons.Default.TrendingUp),
            NavItem("settings", "الضبط", Icons.Default.Settings),
            NavItem("cloud", "الحساب السحابي", Icons.Default.Cloud)
        )
    }

    val visibleNavItems = navItems.filter { canOpenEmployeeRoute(it.route) }
    LaunchedEffect(screen, cloudRestricted, employeeMembership, membershipLoading) {
        if (!canOpenEmployeeRoute(screen)) {
            screen = "home"
            editingInvoiceId = null
            statementParty = null
            globalBannerMessage = if (membershipLoading) {
                "جارٍ التحقق من عضوية الموظف..."
            } else {
                membershipError.ifBlank { "ليس لديك صلاحية فتح هذه الشاشة" }
            }
        }
    }

    val summary = remember(refresh) { db.dashboard() }
    val products = remember(refresh) { db.products() }
    val customers = remember(refresh) { db.parties("CUSTOMER") }
    val suppliers = remember(refresh) { db.parties("SUPPLIER") }
    val storeTitleName = remember(refresh) { loadStoreBranding(context).storeName.ifBlank { "بقالتي" } }

    val currentTitle = when (screen) {
        "home" -> "$storeTitleName — المحاسبة ونقاط البيع"
        "products" -> "إدارة الأصناف والمخزون"
        "parties" -> "حسابات العملاء والموردين"
        "statement" -> statementParty?.let { "كشف حساب: ${it.name}" } ?: "كشف الحساب"
        "sale" -> if (editingInvoiceId != null) "تعديل فاتورة مبيعات" else "كاشير المبيعات والفواتير"
        "purchase" -> if (editingInvoiceId != null) "تعديل فاتورة مشتريات" else "فاتورة شراء جديدة"
        "cash" -> "الخزينة وسندات القبض والصرف"
        "expenses" -> "المصروفات التشغيلية"
        "ledger" -> "القيود المحاسبية وحركة المخزون"
        "reports" -> "التقارير والختام السنوي"
        "settings" -> "إعدادات بقالتي"
        "cloud" -> "الحساب السحابي وربط المنشأة"
        "backup" -> "النسخ الاحتياطي والاستعادة"
        "license" -> "ترخيص التطبيق"
        "annual" -> "الإقفال السنوي"
        "currencies" -> "إدارة العملات وأسعار الصرف"
        else -> storeTitleName
    }

    val contentBody: @Composable (PaddingValues) -> Unit = { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SlateCanvas)
                .padding(innerPadding)
                .padding(horizontal = if (isWideScreen) 24.dp else 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ServiceStyleBanner(screen = screen)
            if (globalBannerMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldSoft,
                    border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = globalBannerMessage,
                            color = EmeraldPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { globalBannerMessage = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = EmeraldPrimary)
                        }
                    }
                }
            }

            if (!canOpenEmployeeRoute(screen)) {
                Card(Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الوصول مقيّد", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (membershipLoading) "جارٍ التحقق من صلاحيات العضوية..."
                            else membershipError.ifBlank { "هذا الدور لا يملك صلاحية فتح هذه الشاشة." }
                        )
                        OutlinedButton(onClick = { membershipRefresh++ }) { Text("إعادة التحقق") }
                    }
                }
            } else Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (screen) {
                    "home" -> DashboardScreen(
                        summary = summary,
                        db = db,
                        refreshKey = refresh,
                        isWideScreen = isWideScreen,
                        onNavigate = { target ->
                            if (canOpenEmployeeRoute(target)) {
                                if (target != "sale" && target != "purchase") editingInvoiceId = null
                                if (target != "statement") statementParty = null
                                screen = target
                            } else globalBannerMessage = "ليس لديك صلاحية فتح هذه الشاشة"
                        },
                        onEditInvoice = { invoice ->
                            val target = if (invoice.type == "PURCHASE") "purchase" else "sale"
                            if (canOpenEmployeeRoute(target)) {
                                editingInvoiceId = invoice.id
                                screen = target
                            } else globalBannerMessage = "ليس لديك صلاحية تعديل هذه الفاتورة"
                        }
                    )

                    "products" -> ProductsScreen(
                        db = db,
                        products = products,
                        onScanBarcode = onScanBarcode,
                        onShowError = { msg -> globalDialogError = msg },
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) globalBannerMessage = msg
                        }
                    )

                    "parties" -> PartiesScreen(
                        db = db,
                        customers = customers,
                        suppliers = suppliers,
                        refreshKey = refresh,
                        onOpenFullStatement = { party ->
                            statementParty = party
                            screen = "statement"
                        },
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) globalBannerMessage = msg
                        }
                    )

                    "statement" -> {
                        val target = statementParty
                        if (target != null) {
                            PartyStatementScreen(
                                db = db,
                                party = target,
                                onBack = {
                                    statementParty = null
                                    screen = "parties"
                                },
                                refreshKey = refresh
                            )
                        } else {
                            screen = "parties"
                        }
                    }

                    "sale", "purchase" -> {
                        LaunchedEffect(editingInvoiceId, screen) {
                            val editId = editingInvoiceId
                            if (editId != null && (screen == "sale" || screen == "purchase")) {
                                runCatching { db.getInvoiceForEdit(editId) }.onSuccess { loaded ->
                                    val expectedScreen = if (loaded.type == "PURCHASE") "purchase" else "sale"
                                    if (screen != expectedScreen) screen = expectedScreen
                                }.onFailure {
                                    globalDialogError = it.message ?: "تعذر تحميل بيانات الفاتورة للتعديل"
                                    editingInvoiceId = null
                                }
                            }
                        }
                        InvoiceScreen(
                            db = db,
                            isSale = screen == "sale",
                            editingInvoiceId = editingInvoiceId,
                            products = products,
                            customers = customers,
                            suppliers = suppliers,
                            onScanBarcode = onScanBarcode,
                            onCancelEdit = { editingInvoiceId = null },
                            onOpenProductsForAdd = { screen = "products" },
                            onDone = { msg ->
                                editingInvoiceId = null
                                refresh++
                                if (msg.isNotBlank()) {
                                    globalBannerMessage = msg
                                    NotificationsHelper.notifyOperation(context, "تمت العملية", msg)
                                }
                            }
                        )
                    }

                    "cash" -> CashScreen(
                        db = db,
                        customers = customers,
                        suppliers = suppliers,
                        refreshKey = refresh,
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) {
                                globalBannerMessage = msg
                                NotificationsHelper.notifyOperation(context, "حركة خزينة", msg)
                            }
                        }
                    )

                    "expenses" -> ExpensesScreen(
                        db = db,
                        refreshKey = refresh,
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) {
                                globalBannerMessage = msg
                                NotificationsHelper.notifyOperation(context, "مصروف تشغيلي", msg)
                            }
                        }
                    )

                    "ledger" -> LedgerScreen(
                        db = db,
                        refreshKey = refresh,
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) {
                                globalBannerMessage = msg
                                NotificationsHelper.notifyOperation(context, "قيد محاسبي", msg)
                            }
                        }
                    )

                    "reports" -> ReportsScreen(
                        db = db,
                        refreshKey = refresh,
                        onChanged = { msg ->
                            refresh++
                            if (msg.isNotBlank()) globalBannerMessage = msg
                        }
                    )

                    "settings" -> SettingsHubScreen(
                        onStore = { showBrandingDialog = true },
                        onWhatsapp = { showWhatsappDialog = true },
                        onBackup = { screen = "backup" },
                        onLicense = { screen = "license" },
                        onAnnual = { screen = "annual" },
                        onCloud = { screen = "cloud" },
                        onCurrencies = { screen = "currencies" }
                    )
                    "currencies" -> CurrencySettingsScreen(db = db, refreshKey = refresh, onChanged = { msg -> refresh++; globalBannerMessage = msg })
                    "cloud" -> CloudAccountScreen(db = db, onMessage = { msg ->
                        globalBannerMessage = msg
                        membershipRefresh++
                    })
                    "backup" -> BackupScreen(db = db, onSaved = { msg -> refresh++; globalBannerMessage = msg })
                    "license" -> LicenseScreen(onLicenseActivated = { globalBannerMessage = "تم تحديث حالة الترخيص"; refresh++ })
                    "annual" -> AnnualClosingScreen(db = db, onSaved = { msg -> refresh++; globalBannerMessage = msg })
                }
            }
        }
    }

    if (showBrandingDialog) {
        StoreBrandingDialog(
            onDismiss = { showBrandingDialog = false },
            onSaved = {
                refresh++
                globalBannerMessage = "تم حفظ بيانات المتجر والفواتير والهوية البصرية"
            }
        )
    }

    if (showWhatsappDialog) {
        WhatsappSettingsDialog(
            onDismiss = { showWhatsappDialog = false },
            onSaved = {
                refresh++
                globalBannerMessage = "تم حفظ إعدادات إرسال الفواتير عبر واتساب"
            }
        )
    }

    MainActivityCenteredErrorDialog(
        message = globalDialogError,
        onDismiss = { globalDialogError = "" }
    )

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    LaunchedEffect(drawerOpen) {
        if (drawerOpen) drawerState.open() else drawerState.close()
    }
    LaunchedEffect(drawerState.currentValue) {
        drawerOpen = drawerState.currentValue == DrawerValue.Open
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfacePure) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = storeTitleName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "إدارة الحسابات، المخزون، والفواتير",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    visibleNavItems.forEach { item ->
                        NavigationDrawerItem(
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                            selected = screen == item.route,
                            onClick = {
                                if (item.route != "sale" && item.route != "purchase") editingInvoiceId = null
                                if (item.route != "statement") statementParty = null
                                screen = item.route
                                drawerOpen = false
                            }
                        )
                    }
                    if (!cloudRestricted || employeeMembership?.role in setOf("OWNER", "MANAGER")) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                        label = { Text("بيانات المتجر والفواتير") },
                        selected = false,
                        onClick = {
                            drawerOpen = false
                            showBrandingDialog = true
                        }
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Share, contentDescription = null) },
                        label = { Text("إعدادات إرسال واتساب") },
                        selected = false,
                        onClick = {
                            drawerOpen = false
                            showWhatsappDialog = true
                        }
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Backup, contentDescription = null) },
                        label = { Text("تصدير نسخة احتياطية") },
                        selected = false,
                        onClick = {
                            drawerOpen = false
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            onExportBackup("baqalati_backup_$stamp.zip") { targetUri ->
                                runCatching {
                                    BackupRestore.export(context, db, targetUri)
                                    refresh++
                                    globalBannerMessage = "تم تصدير النسخة الاحتياطية بنجاح"
                                }.onFailure {
                                    globalDialogError = it.message ?: "تعذر تصدير النسخة الاحتياطية"
                                }
                            }
                        }
                    )
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Restore, contentDescription = null) },
                        label = { Text("استعادة نسخة احتياطية") },
                        selected = false,
                        onClick = {
                            drawerOpen = false
                            onImportBackup { sourceUri ->
                                runCatching {
                                    BackupRestore.restore(context, db, sourceUri)
                                    refresh++
                                    globalBannerMessage = "تم استعادة النسخة الاحتياطية بنجاح"
                                }.onFailure {
                                    globalDialogError = it.message ?: "تعذر استعادة النسخة الاحتياطية"
                                }
                            }
                        }
                    )
                }
            }
        }
    }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = currentTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (screen != "home") {
                            IconButton(onClick = {
                                editingInvoiceId = null
                                statementParty = null
                                screen = "home"
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للرئيسية")
                            }
                        } else {
                            IconButton(onClick = { drawerOpen = true }) {
                                Icon(Icons.Default.Menu, contentDescription = "القائمة")
                            }
                        }
                    },
                    actions = {
                        if (!cloudRestricted || employeeMembership?.role in setOf("OWNER", "MANAGER")) {
                            IconButton(onClick = { showBrandingDialog = true }) {
                                Icon(Icons.Default.Storefront, contentDescription = "بيانات المتجر")
                            }
                            IconButton(onClick = {
                                screen = "settings"
                                editingInvoiceId = null
                                statementParty = null
                            }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "الضبط والإعدادات")
                            }
                        }
                        IconButton(onClick = { refresh++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = EmeraldPrimary,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    )
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    val quickTabs = listOf(
                        NavItem("home", "الرئيسية", Icons.Default.Dashboard),
                        NavItem("products", "الأصناف", Icons.Default.Inventory2),
                        NavItem("sale", "بيع", Icons.Default.PointOfSale),
                        NavItem("parties", "الحسابات", Icons.Default.People),
                        NavItem("reports", "التقارير", Icons.Default.TrendingUp)
                    )
                    NavigationBar(containerColor = SurfacePure) {
                        quickTabs.filter { canOpenEmployeeRoute(it.route) }.forEach { item ->
                            NavigationBarItem(
                                selected = screen == item.route,
                                onClick = {
                                    if (item.route != "sale" && item.route != "purchase") editingInvoiceId = null
                                    if (item.route != "statement") statementParty = null
                                    screen = item.route
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    NavigationRail(
                        containerColor = SurfacePure,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        visibleNavItems.forEach { item ->
                            NavigationRailItem(
                                selected = screen == item.route,
                                onClick = {
                                    if (item.route != "sale" && item.route != "purchase") editingInvoiceId = null
                                    if (item.route != "statement") statementParty = null
                                    screen = item.route
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        contentBody(PaddingValues(0.dp))
                    }
                }
            } else {
                contentBody(innerPadding)
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    summary: Dashboard,
    db: BaqalatiDatabase,
    refreshKey: Int,
    isWideScreen: Boolean,
    onNavigate: (String) -> Unit,
    onEditInvoice: (Invoice) -> Unit
) {
    val context = LocalContext.current
    val brandPrefs = remember { context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE) }
    val customDashboardBackground = remember(refreshKey) { StoreBranding.loadCustomBackgroundBitmap(context, brandPrefs) }
    val customDashboardLogo = remember(refreshKey) { StoreBranding.loadCustomLogoBitmap(context, brandPrefs) }
    val dashboardStoreName = remember(refreshKey) { loadStoreBranding(context).storeName }
    val recentInvoices = remember(refreshKey) { db.invoices().take(8) }
    var printableInvoice by remember { mutableStateOf<Invoice?>(null) }

    printableInvoice?.let { inv ->
        val itemsList = remember(inv.id) {
            runCatching {
                db.getInvoiceForEdit(inv.id).lines.map { line ->
                    val lineTotal = line.qty * line.unitPrice
                    "${line.productName} (${line.unit})" to "${qtyText(line.qty)} × ${money(line.unitPrice)} = ${money(lineTotal)} ${currencyShortLabel(inv.currencyCode)}"
                }
            }.getOrElse {
                listOf(inv.product to "${qtyText(inv.qty)} × ${money(inv.unitPrice)} = ${formatInvoiceTotalWithCurrency(inv.total, inv.currencyCode)}")
            }
        }
        val remaining = (inv.total - inv.paid).coerceAtLeast(0.0)
        val summaryRows = listOf(
            "الإجمالي:" to formatInvoiceTotalWithCurrency(inv.total, inv.currencyCode),
            "المدفوع:" to formatInvoiceTotalWithCurrency(inv.paid, inv.currencyCode),
            "المتبقي:" to formatInvoiceTotalWithCurrency(remaining, inv.currencyCode)
        )
        val plainText = buildString {
            val b = loadStoreBranding(context)
            if (b.storeName.isNotBlank()) appendLine(b.storeName)
            appendLine(if (inv.type == "SALE") "فاتورة مبيعات رقم: ${inv.number}" else "فاتورة مشتريات رقم: ${inv.number}")
            appendLine("التاريخ: ${inv.date}")
            if (inv.party.isNotBlank()) appendLine("الطرف: ${inv.party}")
            appendLine("-------------------------")
            itemsList.forEach { (k, v) -> appendLine("$k -> $v") }
            appendLine("-------------------------")
            summaryRows.forEach { (k, v) -> appendLine("$k $v") }
        }
        PrintableDocumentDialog(
            title = if (inv.type == "SALE") "طباعة فاتورة مبيعات ${inv.number}" else "طباعة فاتورة مشتريات ${inv.number}",
            baseFileName = "invoice_${inv.number}",
            plainTextFallback = plainText,
            paperViewFactory = { ctx, branding ->
                buildReceiptPaperView(
                    context = ctx,
                    branding = branding,
                    docTitle = if (inv.type == "SALE") "فاتورة مبيعات" else "فاتورة مشتريات",
                    docNumber = inv.number,
                    dateText = inv.date,
                    partyName = inv.party,
                    lines = itemsList,
                    summaryRows = summaryRows,
                    footerNote = branding.notes,
                    qrPayload = "BAQALATI|INV|${inv.number}|${inv.total}|${inv.currencyCode}|${inv.date}"
                )
            },
            onDismiss = { printableInvoice = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(EmeraldPrimary, Color(0xFF047857), EmeraldBright)
                            )
                        )
                        .padding(18.dp)
                ) {
                    if (customDashboardBackground != null) {
                        Image(
                            bitmap = customDashboardBackground.asImageBitmap(),
                            contentDescription = "خلفية المتجر",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(22.dp)),
                            alpha = 0.22f
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (customDashboardLogo != null) {
                            Image(bitmap = customDashboardLogo.asImageBitmap(), contentDescription = "شعار المتجر", modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)))
                        }
                        Text(
                            text = if (dashboardStoreName.isNotBlank()) "مرحباً بك في $dashboardStoreName" else "مرحباً بك في نظام المحاسبة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "إدارة المبيعات، المشتريات، المخزون، والذمم بدقة فورية",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onNavigate("sale") },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = EmeraldPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PointOfSale, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("كاشير البيع", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onNavigate("purchase") },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.8f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("فاتورة شراء", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item {
            val cols = if (isWideScreen) 4 else 2
            val cards = listOf(
                Triple("مبيعات اليوم", money(summary.todaySales), EmeraldPrimary),
                Triple("رصيد الخزينة", money(summary.cash), InfoBlue),
                Triple("قيمة المخزون", money(summary.stockValue), Color(0xFF0F766E)),
                Triple("إجمالي كميات المخزون", qtyText(summary.totalStockQty), Color(0xFF0369A1)),
                Triple("كمية مبيعات الآجل اليوم", qtyText(summary.todayCreditSalesQty), AmberAccent),
                Triple("مصروفات اليوم", money(summary.todayExpenses), AmberAccent),
                Triple("صافي ربح اليوم", money(summary.todayNetProfit), if (summary.todayNetProfit >= 0.0) EmeraldPrimary else DangerRed),
                Triple("ديون العملاء", money(summary.customerDebt), AmberAccent),
                Triple("ديون الموردين", money(summary.supplierDebt), Color(0xFF7C3AED)),
                Triple("أصناف منخفضة المخزون", summary.lowStock.toString(), if (summary.lowStock > 0) DangerRed else EmeraldPrimary)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.chunked(cols).forEach { rowCards ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        rowCards.forEach { (label, value, color) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = SurfacePure,
                                border = BorderStroke(1.dp, BorderSoft),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                    )
                                }
                            }
                        }
                        repeat(cols - rowCards.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "الوصول السريع",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = InkDark
            )
        }

        item {
            val quickActions = listOf(
                Triple("products", "الأصناف والمخزون", Icons.Default.Inventory2),
                Triple("parties", "العملاء والموردون", Icons.Default.People),
                Triple("cash", "الخزينة والسندات", Icons.Default.AccountBalanceWallet),
                Triple("expenses", "المصروفات", Icons.Default.Payments),
                Triple("ledger", "القيود والحركات", Icons.Default.ReceiptLong),
                Triple("reports", "التقارير والختام", Icons.Default.TrendingUp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickActions.chunked(if (isWideScreen) 3 else 2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { (route, title, icon) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfacePure,
                                border = BorderStroke(1.dp, BorderSoft),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onNavigate(route) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(icon, contentDescription = null, tint = EmeraldPrimary)
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = InkDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "أحدث الفواتير",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = InkDark
            )
        }

        items(recentInvoices, key = { it.id }) { inv ->
            val isSaleInv = inv.type == "SALE"
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSaleInv) EmeraldSoft else AmberSoft
                            ) {
                                Text(
                                    text = if (isSaleInv) "مبيعات" else "مشتريات",
                                    color = if (isSaleInv) EmeraldPrimary else AmberAccent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = inv.number,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = InkDark
                            )
                        }
                        Text(
                            text = formatInvoiceTotalWithCurrency(inv.total, inv.currencyCode),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSaleInv) EmeraldPrimary else AmberAccent
                        )
                    }
                    Text(
                        text = inv.product,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkDark
                    )
                    val remaining = (inv.total - inv.paid).coerceAtLeast(0.0)
                    val paymentStatus = when {
                        remaining <= 0.000001 -> "مدفوعة بالكامل"
                        inv.paid > 0.000001 -> "مدفوعة جزئياً • المتبقي: ${formatInvoiceTotalWithCurrency(remaining, inv.currencyCode)}"
                        else -> "غير مدفوعة • المستحق: ${formatInvoiceTotalWithCurrency(remaining, inv.currencyCode)}"
                    }
                    Text(
                        text = "حالة الدفع: $paymentStatus",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (remaining <= 0.000001) EmeraldPrimary else AmberAccent
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (inv.party.isNotBlank()) "الطرف: ${inv.party} • ${inv.date}" else inv.date,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { onEditInvoice(inv) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل الفاتورة", tint = InfoBlue)
                            }
                            IconButton(onClick = { printableInvoice = inv }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Print, contentDescription = "طباعة الفاتورة", tint = EmeraldPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductsScreen(
    db: BaqalatiDatabase,
    products: List<Product>,
    onScanBarcode: ((String) -> Unit, (String) -> Unit) -> Unit,
    onShowError: (String) -> Unit,
    onChanged: (String) -> Unit
) {
    val categories = remember(products) { db.categories() }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("الكل") }
    var editingProduct by remember { mutableStateOf<Product?>(null) }

    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("حبة") }
    var cost by remember { mutableStateOf("0") }
    var price by remember { mutableStateOf("0") }
    var qty by remember { mutableStateOf("0") }
    var minQty by remember { mutableStateOf("0") }
    var category by remember { mutableStateOf("عام") }
    var customCategory by remember { mutableStateOf("") }
    var draftExtraUnits by remember { mutableStateOf(listOf<ProductUnitDraft>()) }
    var newUnitName by remember { mutableStateOf("") }
    var newUnitFactor by remember { mutableStateOf("") }
    var newUnitPrice by remember { mutableStateOf("") }
    var newUnitBarcode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            val matchCat = selectedCategory == "الكل" || p.category == selectedCategory
            val matchText = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.category.lowercase().contains(q) ||
                p.extraUnits.any { it.unitName.lowercase().contains(q) || it.barcode.lowercase().contains(q) }
            matchCat && matchText
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (editingProduct != null) "تعديل صنف: ${editingProduct?.name}" else "إضافة صنف جديد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الصنف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = sku,
                            onValueChange = { sku = it },
                            label = { Text("الباركود (SKU)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                onScanBarcode(
                                    { scanned -> sku = scanned },
                                    { err -> onShowError(err) }
                                )
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("مسح")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("الوحدة الأساسية") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minQty,
                            onValueChange = { minQty = it },
                            label = { Text("الحد الأدنى") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = cost,
                            onValueChange = { cost = it },
                            label = { Text("سعر التكلفة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = price,
                            onValueChange = { price = it },
                            label = { Text("سعر البيع") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = qty,
                            onValueChange = { qty = it },
                            label = { Text(if (editingProduct != null) "الكمية الحالية" else "الكمية الافتتاحية") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("التصنيف:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (categories + "تصنيف جديد").distinct().forEach { catOption ->
                            val isSelected = if (catOption == "تصنيف جديد") category == "تصنيف جديد" else category == catOption
                            FilterChip(
                                selected = isSelected,
                                onClick = { category = catOption },
                                label = { Text(catOption) }
                            )
                        }
                    }

                    if (category == "تصنيف جديد") {
                        OutlinedTextField(
                            value = customCategory,
                            onValueChange = { customCategory = it },
                            label = { Text("اسم التصنيف الجديد") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, BorderSoft),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("وحدات إضافية للصنف (كرتون، باكت، درزن...):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = newUnitName,
                                    onValueChange = { newUnitName = it },
                                    label = { Text("اسم الوحدة") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = newUnitFactor,
                                    onValueChange = { newUnitFactor = it },
                                    label = { Text("معامل التحويل") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = newUnitPrice,
                                    onValueChange = { newUnitPrice = it },
                                    label = { Text("سعر الوحدة") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = newUnitBarcode,
                                    onValueChange = { newUnitBarcode = it },
                                    label = { Text("باركود الوحدة (اختياري)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val f = newUnitFactor.toDoubleOrNull()
                                        val p = newUnitPrice.toDoubleOrNull()
                                        if (newUnitName.isBlank() || f == null || f <= 0.0 || p == null || p < 0.0) {
                                            error = "أدخل اسم الوحدة ومعامل تحويل أكبر من صفر وسعر صحيح"
                                        } else {
                                            error = ""
                                            draftExtraUnits = draftExtraUnits + ProductUnitDraft(
                                                unitName = newUnitName.trim(),
                                                factor = f,
                                                price = p,
                                                barcode = newUnitBarcode.trim()
                                            )
                                            newUnitName = ""; newUnitFactor = ""; newUnitPrice = ""; newUnitBarcode = ""
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text("إضافة وحدة")
                                }
                            }
                            draftExtraUnits.forEachIndexed { idx, uDraft ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${uDraft.unitName} × ${qtyText(uDraft.factor)} — سعر: ${money(uDraft.price)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkDark
                                    )
                                    IconButton(
                                        onClick = { draftExtraUnits = draftExtraUnits.filterIndexed { i, _ -> i != idx } },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف الوحدة", tint = DangerRed)
                                    }
                                }
                            }
                        }
                    }

                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    if (successMessage.isNotBlank()) {
                        Text(successMessage, color = EmeraldPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val parsedCost = cost.toDoubleOrNull()
                            val parsedPrice = price.toDoubleOrNull()
                            val parsedQty = qty.toDoubleOrNull()
                            val parsedMinQty = minQty.toDoubleOrNull()
                            if (parsedCost == null || parsedPrice == null || parsedQty == null || parsedMinQty == null) {
                                error = "تحقق من صحة الأرقام المدخلة للتكلفة والسعر والكميات"
                                return@Button
                            }
                            val finalCat = if (category == "تصنيف جديد") customCategory.trim().ifBlank { "عام" } else category
                            val isEditing = editingProduct != null
                            val savedName = name.trim()
                            runCatching {
                                if (editingProduct != null) {
                                    db.updateProduct(
                                        id = editingProduct!!.id,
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
                            }.onSuccess { (wasEditing, sName) ->
                                error = ""
                                successMessage = if (wasEditing) "تم تعديل الصنف: $sName" else "تم حفظ الصنف: $sName"
                                editingProduct = null
                                name = ""; sku = ""; cost = "0"; price = "0"
                                qty = "0"; minQty = "0"; unit = "حبة"; customCategory = ""
                                draftExtraUnits = emptyList()
                                onChanged(if (wasEditing) "تم تعديل الصنف: $sName" else "تم إضافة صنف جديد: $sName")
                            }.onFailure {
                                error = it.message ?: "تعذر حفظ بيانات الصنف"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (editingProduct != null) "حفظ التعديلات" else "حفظ الصنف")
                    }

                    if (editingProduct != null) {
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
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "قائمة الأصناف (${filteredProducts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InkDark
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("بحث باسم الصنف أو الباركود أو التصنيف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (listOf("الكل") + categories).distinct().forEach { filterCat ->
                            FilterChip(
                                selected = selectedCategory == filterCat,
                                onClick = { selectedCategory = filterCat },
                                label = { Text(filterCat) }
                            )
                        }
                    }
                }
            }
        }

        items(filteredProducts, key = { it.id }) { item ->
            val isLow = item.qty <= item.minQty
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, if (isLow) DangerRed.copy(alpha = 0.4f) else BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = InkDark
                            )
                            Text(
                                text = "تصنيف: ${item.category}${if (item.sku.isNotBlank()) " • باركود: ${item.sku}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isLow) DangerSoft else EmeraldSoft
                        ) {
                            Text(
                                text = "الرصيد: ${qtyText(item.qty)} ${item.unit}",
                                color = if (isLow) DangerRed else EmeraldPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "التكلفة: ${money(item.cost)} • البيع: ${money(item.price)} • الحد الأدنى: ${qtyText(item.minQty)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkDark
                    )

                    if (item.extraUnits.isNotEmpty()) {
                        Text(
                            text = "وحدات إضافية: " + item.extraUnits.joinToString(" | ") {
                                "${it.unitName} (${qtyText(it.factor)}) بسعر ${money(it.price)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = InfoBlue
                        )
                    }

                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = {
                                editingProduct = item
                                name = item.name
                                sku = item.sku
                                unit = item.unit
                                cost = qtyText(item.cost)
                                price = qtyText(item.price)
                                qty = qtyText(item.qty)
                                minQty = qtyText(item.minQty)
                                if (categories.contains(item.category)) {
                                    category = item.category
                                    customCategory = ""
                                } else {
                                    category = "تصنيف جديد"
                                    customCategory = item.category
                                }
                                draftExtraUnits = item.extraUnits.map {
                                    ProductUnitDraft(it.unitName, it.factor, it.price, it.barcode)
                                }
                                error = ""
                            }
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تعديل")
                        }
                        TextButton(
                            onClick = {
                                runCatching { db.deleteProduct(item.id) }
                                    .onSuccess { onChanged("تم حذف الصنف: ${item.name}") }
                                    .onFailure { error = it.message ?: "تعذر حذف الصنف" }
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حذف", color = DangerRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartiesScreen(
    db: BaqalatiDatabase,
    customers: List<Party>,
    suppliers: List<Party>,
    refreshKey: Int,
    onOpenFullStatement: (Party) -> Unit,
    onChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val currencyOptions = remember(db, refreshKey) { db.currencies() }
    var partyType by remember { mutableStateOf("CUSTOMER") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var selectedPartyForStatement by remember { mutableStateOf<Party?>(null) }
    var partySearchQuery by remember { mutableStateOf("") }
    var printableStatement by remember { mutableStateOf<Pair<Party, List<PartyStatementEntry>>?>(null) }

    var settlePartyTarget by remember { mutableStateOf<Party?>(null) }
    var settleAmount by remember { mutableStateOf("") }
    var settleCurrency by remember { mutableStateOf("YER") }
    var settleRate by remember { mutableStateOf("1") }

    val activeList = if (partyType == "CUSTOMER") customers else suppliers
    val filteredParties = remember(activeList, partySearchQuery) {
        val query = partySearchQuery.trim().lowercase()
        if (query.isBlank()) activeList else activeList.filter {
            it.name.lowercase().contains(query) || it.phone.lowercase().contains(query) || it.id.toString().contains(query)
        }
    }

    printableStatement?.let { (party, entries) ->
        val finalBal = entries.lastOrNull()?.balance ?: party.balance
        val plainText = buildString {
            val b = loadStoreBranding(context)
            if (b.storeName.isNotBlank()) appendLine(b.storeName)
            appendLine("كشف حساب: ${party.name}")
            if (party.phone.isNotBlank()) appendLine("هاتف: ${party.phone}")
            appendLine("-------------------------")
            entries.forEach { e ->
                appendLine("${e.date} | ${e.description}")
                appendLine("مدين: ${money(e.increase)} | دائن: ${money(e.decrease)} | الرصيد: ${money(e.balance)}")
            }
            appendLine("-------------------------")
            appendLine("الرصيد النهائي: ${money(finalBal)} ر.ي")
        }
        PrintableDocumentDialog(
            title = "طباعة كشف حساب ${party.name}",
            baseFileName = "statement_${party.id}",
            plainTextFallback = plainText,
            paperViewFactory = { ctx, branding ->
                buildReceiptPaperView(
                    context = ctx,
                    branding = branding,
                    docTitle = "كشف حساب (${if (partyType == "CUSTOMER") "عميل" else "مورد"})",
                    docNumber = "ACC-${party.id}",
                    dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
                    partyName = party.name,
                    lines = entries.map { e ->
                        "${e.date} — ${e.description}" to "مدين: ${money(e.increase)} | دائن: ${money(e.decrease)} | رصيد: ${money(e.balance)}"
                    },
                    summaryRows = listOf("الرصيد النهائي:" to "${money(finalBal)} ر.ي"),
                    footerNote = branding.notes
                )
            },
            onDismiss = { printableStatement = null }
        )
    }

    settlePartyTarget?.let { target ->
        Dialog(onDismissRequest = { settlePartyTarget = null }) {
            Surface(shape = RoundedCornerShape(20.dp), color = SurfacePure, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تسوية رصيد: ${target.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Text("الرصيد الإجمالي الحالي: ${money(target.balance)} ر.ي", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        currencyOptions.forEach { currency ->
                            val code = currency.code
                            FilterChip(
                                selected = settleCurrency == code,
                                onClick = {
                                    settleCurrency = code
                                    settleRate = qtyText(runCatching { db.currencyRate(code) }.getOrDefault(1.0))
                                },
                                label = { Text(code) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = settleAmount,
                        onValueChange = { settleAmount = it },
                        label = { Text("مبلغ التسوية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settleRate,
                        onValueChange = { settleRate = it },
                        label = { Text("سعر الصرف إلى الريال اليمني") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { settlePartyTarget = null }, modifier = Modifier.weight(1f)) {
                            Text("إلغاء")
                        }
                        Button(
                            onClick = {
                                val amt = settleAmount.toDoubleOrNull()
                                val rate = settleRate.toDoubleOrNull()
                                if (amt == null || amt <= 0.0 || rate == null || rate <= 0.0) {
                                    error = "أدخل مبلغاً وسعر صرف صحيحين"
                                    return@Button
                                }
                                runCatching {
                                    db.settleParty(target.id, amt, settleCurrency, rate)
                                }.onSuccess {
                                    error = ""
                                    settlePartyTarget = null
                                    settleAmount = ""
                                    onChanged("تمت تسوية رصيد ${target.name}")
                                }.onFailure {
                                    error = it.message ?: "تعذر إتمام التسوية"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تأكيد التسوية")
                        }
                    }
                }
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = partyType == "CUSTOMER",
                    onClick = { partyType = "CUSTOMER"; selectedPartyForStatement = null },
                    label = { Text("العملاء (${customers.size})") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = partyType == "SUPPLIER",
                    onClick = { partyType = "SUPPLIER"; selectedPartyForStatement = null },
                    label = { Text("الموردون (${suppliers.size})") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            OutlinedTextField(
                value = partySearchQuery,
                onValueChange = { partySearchQuery = it },
                label = { Text(if (partyType == "CUSTOMER") "بحث عن عميل بالاسم أو الهاتف" else "بحث عن مورد بالاسم أو الهاتف") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (partyType == "CUSTOMER") "إضافة عميل جديد" else "إضافة مورد جديد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الهاتف / الجوال") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            runCatching {
                                db.addParty(name, phone, partyType)
                            }.onSuccess {
                                error = ""
                                val addedName = name.trim()
                                name = ""; phone = ""
                                onChanged("تم إضافة الحساب: $addedName")
                            }.onFailure {
                                error = it.message ?: "تعذر إضافة الحساب"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ الحساب")
                    }
                }
            }
        }

        selectedPartyForStatement?.let { targetParty ->
            item {
                val statementEntries = remember(targetParty.id, refreshKey) {
                    runCatching { db.partyStatement(targetParty.id) }.getOrDefault(emptyList())
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "كشف حساب: ${targetParty.name}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = InfoBlue,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(onClick = { onOpenFullStatement(targetParty) }) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة وطباعة الكشف", tint = InfoBlue)
                                }
                                IconButton(onClick = { printableStatement = targetParty to statementEntries }) {
                                    Icon(Icons.Default.Print, contentDescription = "طباعة الكشف", tint = EmeraldPrimary)
                                }
                                IconButton(onClick = { selectedPartyForStatement = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "إغلاق الكشف")
                                }
                            }
                        }

                        if (statementEntries.isEmpty()) {
                            Text("لا توجد حركات مسجلة لهذا الحساب بعد.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        } else {
                            statementEntries.forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF8FAFC),
                                    border = BorderStroke(1.dp, BorderSoft),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(entry.description, style = MaterialTheme.typography.bodyMedium, color = InkDark)
                                        Text(
                                            text = "${entry.date} • مدين: ${money(entry.increase)} • دائن: ${money(entry.decrease)} • الرصيد: ${money(entry.balance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(filteredParties, key = { it.id }) { party ->
            val currencyBals = remember(party.id, refreshKey) { db.partyCurrencyBalances(party.id) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(party.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkDark)
                            if (party.phone.isNotBlank()) {
                                Text("هاتف: ${party.phone}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                            }
                        }
                        Text(
                            text = "${money(party.balance)} ر.ي",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (party.balance > 0) AmberAccent else EmeraldPrimary
                        )
                    }

                    if (currencyBals.isNotEmpty()) {
                        Text(
                            text = "أرصدة العملات: " + currencyBals.entries.joinToString(" | ") { "${it.key}: ${money(it.value)}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onOpenFullStatement(party) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("كشف الحساب")
                        }
                        Button(
                            onClick = {
                                error = ""
                                settlePartyTarget = party
                                settleCurrency = "YER"
                                settleRate = qtyText(runCatching { db.currencyRate("YER") }.getOrDefault(1.0))
                                settleAmount = if (party.balance > 0) qtyText(party.balance) else ""
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تسوية رصيد")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceScreen(
    db: BaqalatiDatabase,
    isSale: Boolean,
    editingInvoiceId: Long?,
    products: List<Product>,
    customers: List<Party>,
    suppliers: List<Party>,
    onScanBarcode: ((String) -> Unit, (String) -> Unit) -> Unit,
    onCancelEdit: () -> Unit,
    onOpenProductsForAdd: () -> Unit,
    onDone: (String) -> Unit
) {
    val context = LocalContext.current
    val currencyOptions = remember(db) { db.currencies() }
    val parties = if (isSale) customers else suppliers
    val categories = remember(products) { listOf("الكل") + db.categories() }

    var cashierMode by remember(isSale) { mutableStateOf(isSale) }
    var selectedCategory by remember { mutableStateOf("الكل") }
    var posSearchQuery by remember { mutableStateOf("") }
    var partySearchQuery by remember { mutableStateOf("") }
    var missingProductQuery by remember { mutableStateOf("") }

    var selectedParty by remember(isSale) { mutableStateOf<Party?>(null) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var selectedUnitName by remember { mutableStateOf("") }
    var selectedUnitFactor by remember { mutableStateOf(1.0) }
    var unitPriceText by remember { mutableStateOf("") }
    var qtyTextInput by remember { mutableStateOf("1") }
    var paidTextInput by remember { mutableStateOf("0") }
    var isCashSale by remember { mutableStateOf(isSale) }
    var invoiceCurrency by remember { mutableStateOf("YER") }
    var invoiceRateText by remember { mutableStateOf("1") }
    var draftLines by remember { mutableStateOf(listOf<InvoiceDraftLine>()) }
    var quantityInputs by remember { mutableStateOf(mapOf<String, String>()) }
    var error by remember { mutableStateOf("") }
    var lastSavedReceipt by remember { mutableStateOf<Triple<String, String, List<InvoiceDraftLine>>?>(null) }

    val filteredInvoiceParties = remember(parties, partySearchQuery) {
        val query = partySearchQuery.trim().lowercase()
        if (query.isBlank()) parties else parties.filter {
            it.name.lowercase().contains(query) || it.phone.lowercase().contains(query) || it.id.toString().contains(query)
        }
    }

    val filteredPosProducts = remember(products, selectedCategory, posSearchQuery) {
        val q = posSearchQuery.trim().lowercase()
        products.filter { prod ->
            val catMatch = selectedCategory == "الكل" || prod.category == selectedCategory
            val textMatch = q.isEmpty() ||
                prod.name.lowercase().contains(q) ||
                prod.sku.lowercase().contains(q) ||
                prod.unit.lowercase().contains(q) ||
                prod.extraUnits.any { it.unitName.lowercase().contains(q) || it.barcode.lowercase().contains(q) }
            catMatch && textMatch
        }
    }

    LaunchedEffect(invoiceCurrency) {
        invoiceRateText = qtyText(runCatching { db.currencyRate(invoiceCurrency) }.getOrDefault(1.0))
    }

    LaunchedEffect(editingInvoiceId, parties) {
        val editId = editingInvoiceId
        if (editId != null) {
            runCatching { db.getInvoiceForEdit(editId) }.onSuccess { loaded ->
                invoiceCurrency = loaded.currencyCode
                invoiceRateText = qtyText(loaded.exchangeRate)
                draftLines = loaded.lines
                paidTextInput = qtyText(loaded.paid)
                selectedParty = parties.firstOrNull { it.id == loaded.partyId }
                val total = loaded.lines.sumOf { it.qty * it.unitPrice }
                isCashSale = isSale && abs(loaded.paid - total) < 0.001
                error = ""
            }.onFailure {
                error = it.message ?: "تعذر تحميل الفاتورة للتعديل"
            }
        } else {
            draftLines = emptyList()
            paidTextInput = "0"
            selectedParty = null
            isCashSale = isSale
            error = ""
        }
    }

    fun applyProductSelection(prod: Product) {
        selectedProduct = prod
        selectedUnitName = prod.unit
        selectedUnitFactor = 1.0
        val rate = invoiceRateText.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        val basePrice = if (isSale) prod.price else prod.cost
        unitPriceText = qtyText(basePrice / rate)
    }

    fun addOrIncrementCartLine(
        prod: Product,
        uName: String,
        uFactor: Double,
        uPrice: Double,
        addQty: Double = 1.0
    ) {
        val factorSafe = uFactor.takeIf { it > 0 } ?: 1.0
        val existingIdx = draftLines.indexOfFirst {
            it.productId == prod.id && it.unit == uName && abs(it.unitPrice - uPrice) < 0.0001
        }
        draftLines = if (existingIdx >= 0) {
            draftLines.mapIndexed { idx, line ->
                if (idx == existingIdx) line.copy(qty = line.qty + addQty) else line
            }
        } else {
            draftLines + InvoiceDraftLine(
                productId = prod.id,
                productName = prod.name,
                unit = uName.ifBlank { prod.unit },
                qty = addQty,
                unitPrice = uPrice,
                unitFactor = factorSafe
            )
        }
        error = ""
    }

    fun quickTapProduct(prod: Product) {
        applyProductSelection(prod)
        val rate = invoiceRateText.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        val basePrice = if (isSale) prod.price else prod.cost
        addOrIncrementCartLine(
            prod = prod,
            uName = prod.unit,
            uFactor = 1.0,
            uPrice = basePrice / rate,
            addQty = 1.0
        )
    }

    fun tryFindAndSelectByBarcode(code: String) {
        val clean = code.trim()
        val direct = products.firstOrNull { it.sku.equals(clean, ignoreCase = true) }
        if (direct != null) {
            quickTapProduct(direct)
            return
        }
        products.forEach { prod ->
            val matchedUnit = prod.extraUnits.firstOrNull { it.barcode.equals(clean, ignoreCase = true) }
            if (matchedUnit != null) {
                selectedProduct = prod
                selectedUnitName = matchedUnit.unitName
                selectedUnitFactor = matchedUnit.factor.takeIf { it > 0 } ?: 1.0
                val rate = invoiceRateText.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                val rawPrice = if (isSale) matchedUnit.price else (prod.cost * selectedUnitFactor)
                val converted = rawPrice / rate
                unitPriceText = qtyText(converted)
                addOrIncrementCartLine(
                    prod = prod,
                    uName = matchedUnit.unitName,
                    uFactor = selectedUnitFactor,
                    uPrice = converted,
                    addQty = 1.0
                )
                return
            }
        }
        missingProductQuery = clean
    }

    MissingProductSearchDialog(
        query = missingProductQuery,
        onDismiss = { missingProductQuery = "" },
        onGoToAddProduct = { onOpenProductsForAdd() }
    )

    lastSavedReceipt?.let { (invNum, partyLabel, savedLines) ->
        val invTotal = savedLines.sumOf { it.qty * it.unitPrice }
        val invPaid = if (isSale && isCashSale) invTotal else (paidTextInput.toDoubleOrNull() ?: 0.0)
        val invRem = (invTotal - invPaid).coerceAtLeast(0.0)
        val plainText = buildString {
            val b = loadStoreBranding(context)
            if (b.storeName.isNotBlank()) appendLine(b.storeName)
            appendLine(if (isSale) "فاتورة مبيعات رقم: $invNum" else "فاتورة مشتريات رقم: $invNum")
            if (partyLabel.isNotBlank()) appendLine("الطرف: $partyLabel")
            savedLines.forEach {
                appendLine("${it.productName} (${it.unit}) ${qtyText(it.qty)} × ${money(it.unitPrice)} = ${money(it.qty * it.unitPrice)}")
            }
            appendLine("الإجمالي: ${formatInvoiceTotalWithCurrency(invTotal, invoiceCurrency)}")
            appendLine("المدفوع: ${formatInvoiceTotalWithCurrency(invPaid, invoiceCurrency)}")
            appendLine("المتبقي: ${formatInvoiceTotalWithCurrency(invRem, invoiceCurrency)}")
        }
        PrintableDocumentDialog(
            title = "طباعة الفاتورة $invNum",
            baseFileName = "invoice_$invNum",
            plainTextFallback = plainText,
            paperViewFactory = { ctx, branding ->
                buildReceiptPaperView(
                    context = ctx,
                    branding = branding,
                    docTitle = if (isSale) "فاتورة مبيعات" else "فاتورة مشتريات",
                    docNumber = invNum,
                    dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
                    partyName = partyLabel,
                    lines = savedLines.map { l ->
                        "${l.productName} (${l.unit})" to "${qtyText(l.qty)} × ${money(l.unitPrice)} = ${money(l.qty * l.unitPrice)} ${currencyShortLabel(invoiceCurrency)}"
                    },
                    summaryRows = listOf(
                        "الإجمالي:" to formatInvoiceTotalWithCurrency(invTotal, invoiceCurrency),
                        "المدفوع:" to formatInvoiceTotalWithCurrency(invPaid, invoiceCurrency),
                        "المتبقي:" to formatInvoiceTotalWithCurrency(invRem, invoiceCurrency)
                    ),
                    footerNote = branding.notes,
                    qrPayload = "BAQALATI|INV|$invNum|$invTotal|$invoiceCurrency"
                )
            },
            onDismiss = { lastSavedReceipt = null }
        )
    }

    val totalDraft = draftLines.sumOf { it.qty * it.unitPrice }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingInvoiceId != null) {
                                if (isSale) "تعديل فاتورة مبيعات" else "تعديل فاتورة مشتريات"
                            } else {
                                if (isSale) "كاشير المبيعات والفواتير" else "فاتورة شراء جديدة"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                        if (editingInvoiceId != null) {
                            TextButton(onClick = onCancelEdit) {
                                Text("إلغاء التعديل", color = DangerRed)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = cashierMode,
                            onClick = { cashierMode = true },
                            label = { Text("كاشير سريع") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !cashierMode,
                            onClick = { cashierMode = false },
                            label = { Text("إدخال مخصص") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("عملة الفاتورة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        currencyOptions.forEach { currency ->
                            val code = currency.code
                            FilterChip(
                                selected = invoiceCurrency == code,
                                onClick = { invoiceCurrency = code },
                                label = { Text(code) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = invoiceRateText,
                        onValueChange = { invoiceRateText = it },
                        label = { Text("سعر الصرف إلى الريال اليمني") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = if (isSale) "العميل (اختياري للبيع النقدي):" else "المورد:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = partySearchQuery,
                        onValueChange = { partySearchQuery = it },
                        label = { Text("بحث عن ${if (isSale) "عميل" else "مورد"}") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSale) {
                            FilterChip(
                                selected = selectedParty == null,
                                onClick = { selectedParty = null },
                                label = { Text("نقدي / عام") }
                            )
                        }
                        filteredInvoiceParties.forEach { party ->
                            FilterChip(
                                selected = selectedParty?.id == party.id,
                                onClick = { selectedParty = party },
                                label = { Text("${party.name} (${money(party.balance)})") }
                            )
                        }
                    }

                    // بحث فوري + ماسح باركود + حوار بحث عن صنف غير موجود
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = posSearchQuery,
                            onValueChange = { posSearchQuery = it },
                            label = { Text("بحث بالاسم أو الباركود أو الوحدة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                if (posSearchQuery.isNotBlank() && filteredPosProducts.isEmpty()) {
                                    missingProductQuery = posSearchQuery.trim()
                                } else {
                                    onScanBarcode(
                                        { scanned -> tryFindAndSelectByBarcode(scanned) },
                                        { err -> error = err }
                                    )
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = if (posSearchQuery.isNotBlank() && filteredPosProducts.isEmpty()) Icons.Default.Search else Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (posSearchQuery.isNotBlank() && filteredPosProducts.isEmpty()) "بحث" else "مسح")
                        }
                    }

                    // شجرة التصنيفات للأصناف
                    Text("شجرة التصنيفات:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.distinct().forEach { catName ->
                            FilterChip(
                                selected = selectedCategory == catName,
                                onClick = { selectedCategory = catName },
                                label = { Text(catName) }
                            )
                        }
                    }

                    if (cashierMode) {
                        if (filteredPosProducts.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AmberSoft,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (posSearchQuery.isNotBlank()) "الصنف \"${posSearchQuery.trim()}\" غير موجود" else "لا توجد أصناف في هذا التصنيف",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AmberAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            missingProductQuery = posSearchQuery.trim().ifBlank { selectedCategory }
                                        }
                                    ) {
                                        Text("تفاصيل / إضافة", color = AmberAccent, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            // شبكة بطاقات الأصناف بلمسة واحدة للكاشير
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredPosProducts.chunked(2).forEach { rowProds ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        rowProds.forEach { prod ->
                                            val isSelected = selectedProduct?.id == prod.id
                                            val rate = invoiceRateText.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                                            val displayPrice = (if (isSale) prod.price else prod.cost) / rate
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) EmeraldSoft else Color(0xFFF8FAFC),
                                                border = BorderStroke(1.dp, if (isSelected) EmeraldPrimary else BorderSoft),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { quickTapProduct(prod) }
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = prod.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = InkDark,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Clip
                                                    )
                                                    Text(
                                                        text = "${money(displayPrice)} $invoiceCurrency • ${qtyText(prod.qty)} ${prod.unit}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = EmeraldPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (prod.extraUnits.isNotEmpty()) {
                                                        Text(
                                                            text = "وحدات: " + prod.extraUnits.joinToString(", ") { it.unitName },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = InfoBlue,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (rowProds.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredPosProducts.forEach { prod ->
                                FilterChip(
                                    selected = selectedProduct?.id == prod.id,
                                    onClick = { applyProductSelection(prod) },
                                    label = { Text("${prod.name} (${qtyText(prod.qty)})") }
                                )
                            }
                        }
                    }

                    // وحدات الصنف (الأساسية + الإضافية)
                    selectedProduct?.let { prod ->
                        val availableUnits = listOf(Triple(prod.unit, 1.0, prod.price)) +
                            prod.extraUnits.map { Triple(it.unitName, it.factor, it.price) }
                        Text("وحدات الصنف (${prod.name}):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableUnits.forEach { (uName, uFactor, uPrice) ->
                                FilterChip(
                                    selected = selectedUnitName == uName,
                                    onClick = {
                                        selectedUnitName = uName
                                        selectedUnitFactor = uFactor.takeIf { it > 0 } ?: 1.0
                                        val rate = invoiceRateText.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
                                        val rawVal = if (isSale) uPrice else (prod.cost * selectedUnitFactor)
                                        val converted = rawVal / rate
                                        unitPriceText = qtyText(converted)
                                        if (cashierMode) {
                                            addOrIncrementCartLine(
                                                prod = prod,
                                                uName = uName,
                                                uFactor = selectedUnitFactor,
                                                uPrice = converted,
                                                addQty = 1.0
                                            )
                                        }
                                    },
                                    label = { Text("$uName (×${qtyText(uFactor)})") }
                                )
                            }
                        }
                    }

                    if (!cashierMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = qtyTextInput,
                                onValueChange = { qtyTextInput = it },
                                label = { Text("الكمية") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = unitPriceText,
                                onValueChange = { unitPriceText = it },
                                label = { Text("سعر الوحدة ($invoiceCurrency)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                val prod = selectedProduct
                                if (prod == null) {
                                    error = "اختر صنفاً أولاً"
                                    return@Button
                                }
                                val q = qtyTextInput.toDoubleOrNull()
                                val pr = unitPriceText.toDoubleOrNull()
                                if (q == null || q <= 0.0 || pr == null || pr < 0.0) {
                                    error = "أدخل كمية أكبر من صفر وسعراً صحيحاً"
                                    return@Button
                                }
                                addOrIncrementCartLine(
                                    prod = prod,
                                    uName = selectedUnitName.ifBlank { prod.unit },
                                    uFactor = selectedUnitFactor,
                                    uPrice = pr,
                                    addQty = q
                                )
                                qtyTextInput = "1"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة السطر إلى الفاتورة")
                        }
                    }
                }
            }
        }

        // سلة الفاتورة التفاعلية مع أزرار + و - للكميات والبيع الآجل
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "سلة الفاتورة (${draftLines.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InkDark
                    )
                    if (draftLines.isEmpty()) {
                        Text("اضغط على أي صنف لإضافته مباشرة إلى السلة.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    } else {
                        draftLines.forEachIndexed { idx, line ->
                            val quantityKey = "${line.productId}:${line.unit}"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${line.productName} (${line.unit})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedTextField(
                                        value = quantityInputs[quantityKey] ?: qtyText(line.qty),
                                        onValueChange = { raw ->
                                            quantityInputs = quantityInputs + (quantityKey to raw)
                                            val parsed = raw.toDoubleOrNull()
                                            if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                                                draftLines = draftLines.mapIndexed { i, current ->
                                                    if (i == idx) current.copy(qty = parsed) else current
                                                }
                                                quantityInputs = quantityInputs - quantityKey
                                            }
                                        },
                                        label = { Text("الكمية") },
                                        singleLine = true,
                                        modifier = Modifier.width(112.dp)
                                    )
                                    Text(
                                        text = "${money(line.unitPrice)} للوحدة = ${money(line.qty * line.unitPrice)} $invoiceCurrency",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkMuted
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            draftLines = draftLines.mapIndexed { i, l ->
                                                if (i == idx) l.copy(qty = l.qty + 1.0) else l
                                            }
                                            quantityInputs = quantityInputs - quantityKey
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "زيادة الكمية", tint = EmeraldPrimary)
                                    }
                                    IconButton(
                                        onClick = {
                                            draftLines = draftLines.mapIndexedNotNull { i, l ->
                                                if (i != idx) l
                                                else if (l.qty - 1.0 <= 0.0001) null
                                                else l.copy(qty = l.qty - 1.0)
                                            }
                                            quantityInputs = quantityInputs - quantityKey
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "إنقاص الكمية", tint = AmberAccent)
                                    }
                                    IconButton(
                                        onClick = {
                                            draftLines = draftLines.filterIndexed { i, _ -> i != idx }
                                            quantityInputs = quantityInputs - quantityKey
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف السطر", tint = DangerRed)
                                    }
                                }
                            }
                            if (idx < draftLines.lastIndex) HorizontalDivider()
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "إجمالي الفاتورة: ${formatInvoiceTotalWithCurrency(totalDraft, invoiceCurrency)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )

                    if (isSale) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isCashSale,
                                onClick = {
                                    isCashSale = true
                                    paidTextInput = qtyText(totalDraft)
                                },
                                label = { Text("بيع نقدي بالكامل") }
                            )
                            FilterChip(
                                selected = !isCashSale,
                                onClick = {
                                    isCashSale = false
                                    paidTextInput = "0"
                                },
                                label = { Text("آجل / دفعة جزئية") }
                            )
                        }
                    }

                    if (!isSale || !isCashSale) {
                        OutlinedTextField(
                            value = paidTextInput,
                            onValueChange = { paidTextInput = it },
                            label = { Text("المبلغ المدفوع (اختياري — الافتراضي 0 للآجل)") },
                            placeholder = { Text("0") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            if (quantityInputs.values.any { raw ->
                                    val parsed = raw.toDoubleOrNull()
                                    parsed == null || !parsed.isFinite() || parsed <= 0.0
                                }) {
                                error = "أكمل إدخال الكميات بقيم رقمية أكبر من صفر، أو صحح القيم غير المكتملة"
                                return@Button
                            }
                            val rate = invoiceRateText.toDoubleOrNull()
                            if (rate == null || rate <= 0.0) {
                                error = "أدخل سعر صرف صحيح أكبر من صفر"
                                return@Button
                            }
                            val paidAmt = if (isSale && isCashSale) {
                                totalDraft
                            } else {
                                if (paidTextInput.isBlank()) {
                                    0.0
                                } else {
                                    val pVal = paidTextInput.toDoubleOrNull()
                                    if (pVal == null || pVal < 0.0) {
                                        error = "أدخل مبلغاً مدفوعاً صحيحاً أو اتركه فارغاً للصفر"
                                        return@Button
                                    }
                                    pVal
                                }
                            }
                            runCatching {
                                if (editingInvoiceId != null) {
                                    db.updateMultiItemInvoice(
                                        invoiceId = editingInvoiceId,
                                        partyId = selectedParty?.id,
                                        lines = draftLines,
                                        paid = paidAmt,
                                        currencyCode = invoiceCurrency,
                                        exchangeRate = rate
                                    )
                                } else {
                                    db.createMultiItemInvoice(
                                        type = if (isSale) "SALE" else "PURCHASE",
                                        partyId = selectedParty?.id,
                                        lines = draftLines,
                                        paid = paidAmt,
                                        currencyCode = invoiceCurrency,
                                        exchangeRate = rate
                                    )
                                }
                            }.onSuccess { savedNumber ->
                                val partyLabel = selectedParty?.name.orEmpty()
                                val partyPhone = selectedParty?.phone
                                val linesCopy = draftLines.toList()
                                val savedTotal = linesCopy.sumOf { it.qty * it.unitPrice }
                                val savedRemaining = (savedTotal - paidAmt).coerceAtLeast(0.0)
                                error = ""
                                if (editingInvoiceId == null) {
                                    draftLines = emptyList()
                                    paidTextInput = "0"
                                }
                                if (editingInvoiceId == null) {
                                    InvoicePrint.sendInvoiceViaWhatsAppAutoIfEnabled(
                                    context = context,
                                    invoiceNumber = savedNumber,
                                    invoiceTypeLabel = if (isSale) "فاتورة مبيعات" else "فاتورة مشتريات",
                                    partyName = partyLabel.ifBlank { null },
                                    partyPhone = partyPhone,
                                    paymentMethodLabel = if (isSale && isCashSale) "نقدي" else if (paidAmt <= 0.0) "آجل" else "دفعة جزئية",
                                    currencyLabel = currencyLabel(invoiceCurrency),
                                    items = linesCopy.map { l ->
                                        InvoicePrintItem(
                                            name = l.productName,
                                            unitName = l.unit,
                                            quantity = l.qty,
                                            unitPrice = l.unitPrice,
                                            lineTotal = l.qty * l.unitPrice
                                        )
                                    },
                                    totalAmount = savedTotal,
                                    paidAmount = paidAmt,
                                    remainingAmount = savedRemaining
                                )
                                }
                                lastSavedReceipt = Triple(savedNumber, partyLabel, linesCopy)
                                onDone(
                                    if (editingInvoiceId != null) "تم تحديث الفاتورة رقم $savedNumber"
                                    else "تم حفظ الفاتورة رقم $savedNumber"
                                )
                            }.onFailure {
                                error = it.message ?: "تعذر حفظ الفاتورة"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (editingInvoiceId != null) "حفظ تعديلات الفاتورة" else "اعتماد وحفظ الفاتورة",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CashScreen(
    db: BaqalatiDatabase,
    customers: List<Party>,
    suppliers: List<Party>,
    refreshKey: Int,
    onChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val currencyOptions = remember(db, refreshKey) { db.currencies() }
    var entryType by remember { mutableStateOf("IN") }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var externalEntityText by remember { mutableStateOf("") }
    var currencyCode by remember { mutableStateOf("YER") }
    var rateText by remember { mutableStateOf("1") }
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var error by remember { mutableStateOf("") }
    var openingCashAmountText by remember { mutableStateOf("") }
    var openingCashCurrencyCode by remember { mutableStateOf("YER") }
    var openingCashRateText by remember { mutableStateOf("1") }
    var openingCashError by remember { mutableStateOf("") }
    var printableCash by remember { mutableStateOf<CashEntry?>(null) }

    val cashBalances = remember(refreshKey) { db.cashBalancesByCurrency() }
    val openingCashCurrencies = remember(refreshKey) { db.openingCashCurrencies() }
    val entries = remember(refreshKey) { db.cashEntries() }
    val eligibleParties = if (entryType == "IN") customers else suppliers

    LaunchedEffect(currencyCode) {
        rateText = qtyText(runCatching { db.currencyRate(currencyCode) }.getOrDefault(1.0))
    }

    LaunchedEffect(openingCashCurrencyCode) {
        openingCashRateText = qtyText(runCatching { db.currencyRate(openingCashCurrencyCode) }.getOrDefault(1.0))
    }

    LaunchedEffect(entryType) {
        selectedParty = null
    }

    printableCash?.let { ce ->
        val titleText = if (ce.type == "IN") "سند قبض" else "سند صرف"
        val plainText = buildString {
            val b = loadStoreBranding(context)
            if (b.storeName.isNotBlank()) appendLine(b.storeName)
            appendLine("$titleText رقم: ${ce.id}")
            appendLine("التاريخ: ${ce.date}")
            if (ce.partyName.isNotBlank()) appendLine("الطرف: ${ce.partyName}")
            appendLine("المبلغ: ${money(ce.amount)} ${ce.currencyCode}")
            appendLine("البيان: ${ce.note}")
        }
        PrintableDocumentDialog(
            title = "طباعة $titleText #${ce.id}",
            baseFileName = "cash_${ce.id}",
            plainTextFallback = plainText,
            paperViewFactory = { ctx, branding ->
                buildReceiptPaperView(
                    context = ctx,
                    branding = branding,
                    docTitle = titleText,
                    docNumber = "CV-${ce.id}",
                    dateText = ce.date,
                    partyName = ce.partyName,
                    lines = listOf("البيان" to ce.note),
                    summaryRows = listOf("المبلغ:" to "${money(ce.amount)} ${currencyLabel(ce.currencyCode)}"),
                    footerNote = branding.notes
                )
            },
            onDismiss = { printableCash = null }
        )
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الصندوق الرئيسي — الأرصدة حسب العملة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AmberAccent)
                    Text("تُحدّث الأرصدة تلقائياً من سندات القبض والصرف والعمليات المسجلة.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        currencyOptions.forEach { currency ->
                            val code = currency.code
                            val bal = cashBalances[code] ?: 0.0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFFBEB),
                                border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.25f)),
                                modifier = Modifier.width(116.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(code, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AmberAccent)
                                    Text(money(bal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkDark)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تهيئة الرصيد الافتتاحي للصندوق", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AmberAccent)
                    Text("للمالك والمدير فقط. تُسجّل مرة واحدة لكل عملة قبل أول حركة نقدية، ويُنشأ مقابلها قيد افتتاحي متوازن.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        currencyOptions.forEach { currency ->
                            FilterChip(
                                selected = openingCashCurrencyCode == currency.code,
                                onClick = { openingCashCurrencyCode = currency.code },
                                label = { Text(currency.code) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = openingCashAmountText,
                            onValueChange = { openingCashAmountText = it },
                            label = { Text("الرصيد ($openingCashCurrencyCode)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = openingCashRateText,
                            onValueChange = { openingCashRateText = it },
                            label = { Text("سعر الصرف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (openingCashCurrencyCode in openingCashCurrencies) {
                        Text("تم تسجيل الرصيد الافتتاحي لهذه العملة بالفعل.", color = EmeraldPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    if (openingCashError.isNotBlank()) {
                        Text(openingCashError, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        enabled = openingCashCurrencyCode !in openingCashCurrencies,
                        onClick = {
                            val openingAmount = openingCashAmountText.toDoubleOrNull()
                            val openingRate = openingCashRateText.toDoubleOrNull()
                            if (openingAmount == null || !openingAmount.isFinite() || openingAmount <= 0.0 ||
                                openingRate == null || !openingRate.isFinite() || openingRate <= 0.0) {
                                openingCashError = "أدخل رصيداً وسعر صرف صحيحين أكبر من صفر"
                                return@Button
                            }
                            runCatching {
                                db.createOpeningCashBalance(openingAmount, openingCashCurrencyCode, openingRate)
                            }.onSuccess {
                                openingCashAmountText = ""
                                openingCashError = ""
                                onChanged("تم تسجيل الرصيد الافتتاحي للصندوق بعملة $openingCashCurrencyCode")
                            }.onFailure {
                                openingCashError = it.message ?: "تعذر تسجيل الرصيد الافتتاحي للصندوق"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ الرصيد الافتتاحي")
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تسجيل سند جديد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = entryType == "IN",
                            onClick = { entryType = "IN" },
                            label = { Text("سند قبض (إيراد / تحصيل)") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = entryType == "OUT",
                            onClick = { entryType = "OUT" },
                            label = { Text("سند صرف") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        currencyOptions.forEach { currency ->
                            val code = currency.code
                            FilterChip(
                                selected = currencyCode == code,
                                onClick = { currencyCode = code },
                                label = { Text(code) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("المبلغ ($currencyCode)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("سعر الصرف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = if (entryType == "IN") "ربط بعميل (اختياري):" else "ربط بمورد (اختياري):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedParty == null,
                            onClick = { selectedParty = null },
                            label = { Text("بدون ربط حساب") }
                        )
                        eligibleParties.forEach { p ->
                            FilterChip(
                                selected = selectedParty?.id == p.id,
                                onClick = { selectedParty = p },
                                label = { Text(p.name) }
                            )
                        }
                    }

                    if (selectedParty == null) {
                        OutlinedTextField(
                            value = externalEntityText,
                            onValueChange = { externalEntityText = it },
                            label = { Text("جهة خارجية (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("البيان / الملاحظات") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val amt = amountText.toDoubleOrNull()
                            val rate = rateText.toDoubleOrNull()
                            if (amt == null || amt <= 0.0 || rate == null || rate <= 0.0) {
                                error = "أدخل مبلغاً وسعر صرف صحيحين أكبر من صفر"
                                return@Button
                            }
                            runCatching {
                                db.addCash(
                                    type = entryType,
                                    amount = amt,
                                    note = noteText,
                                    partyId = selectedParty?.id,
                                    externalEntity = externalEntityText,
                                    currencyCode = currencyCode,
                                    exchangeRate = rate
                                )
                            }.onSuccess {
                                error = ""
                                amountText = ""; noteText = ""; externalEntityText = ""; selectedParty = null
                                onChanged("تم حفظ سند ${if (entryType == "IN") "القبض" else "الصرف"}")
                            }.onFailure {
                                error = it.message ?: "تعذر حفظ السند"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ السند")
                    }
                }
            }
        }

        items(entries, key = { it.id }) { item ->
            val isIn = item.type == "IN"
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${if (isIn) "سند قبض" else "سند صرف"} #${item.id} — ${money(item.amount)} ${item.currencyCode}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isIn) EmeraldPrimary else DangerRed
                        )
                        Text(item.note, style = MaterialTheme.typography.bodyMedium, color = InkDark)
                        Text(item.date, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    IconButton(onClick = { printableCash = item }) {
                        Icon(Icons.Default.Print, contentDescription = "طباعة السند", tint = EmeraldPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpensesScreen(
    db: BaqalatiDatabase,
    refreshKey: Int,
    onChanged: (String) -> Unit
) {
    val currencyOptions = remember(db, refreshKey) { db.currencies() }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("مصروفات عامة") }
    var amountText by remember { mutableStateOf("") }
    var partyName by remember { mutableStateOf("") }
    var fromCash by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var currencyCode by remember { mutableStateOf("YER") }
    var rateText by remember { mutableStateOf("1") }
    var error by remember { mutableStateOf("") }

    val expenseCategories = remember {
        listOf("مصروفات عامة", "كهرباء ومياه", "إيجار", "رواتب وأجور", "صيانة ونقل", "اتصالات وإنترنت")
    }
    val expensesList = remember(refreshKey) { db.expenses() }

    LaunchedEffect(currencyCode) {
        rateText = qtyText(runCatching { db.currencyRate(currencyCode) }.getOrDefault(1.0))
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إضافة مصروف تشغيلي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF9A3412))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان / بيان المصروف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        currencyOptions.forEach { currency ->
                            val code = currency.code
                            FilterChip(
                                selected = currencyCode == code,
                                onClick = { currencyCode = code },
                                label = { Text(code) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("المبلغ ($currencyCode)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("سعر الصرف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it },
                        label = { Text("الجهة المستفيدة (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = fromCash,
                            onClick = { fromCash = true },
                            label = { Text("خصم من الصندوق نقداً") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !fromCash,
                            onClick = { fromCash = false },
                            label = { Text("مصروف مستحق") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظات إضافية") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val amt = amountText.toDoubleOrNull()
                            val rate = rateText.toDoubleOrNull()
                            if (amt == null || amt <= 0.0 || rate == null || rate <= 0.0) {
                                error = "أدخل مبلغاً وسعر صرف صحيحين أكبر من صفر"
                                return@Button
                            }
                            runCatching {
                                db.addExpense(
                                    title = title,
                                    category = category,
                                    amount = amt,
                                    partyName = partyName,
                                    fromCash = fromCash,
                                    note = note,
                                    currencyCode = currencyCode,
                                    exchangeRate = rate
                                )
                            }.onSuccess {
                                error = ""
                                val savedTitle = title.trim()
                                title = ""; amountText = ""; partyName = ""; note = ""
                                onChanged("تم تسجيل المصروف: $savedTitle")
                            }.onFailure {
                                error = it.message ?: "تعذر تسجيل المصروف"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ المصروف")
                    }
                }
            }
        }

        items(expensesList, key = { it.id }) { exp ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(exp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkDark)
                        Text("${money(exp.amount)} ${exp.currencyCode}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF9A3412))
                    }
                    Text(
                        text = "${exp.category} • ${if (exp.fromCash) "من الصندوق" else "مستحق"}${if (exp.partyName.isNotBlank()) " • ${exp.partyName}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Text(exp.date, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
        }
    }
}

private data class OpeningJournalLineDraft(
    val account: String = "",
    val debit: String = "",
    val credit: String = ""
)

@Composable
private fun LedgerScreen(
    db: BaqalatiDatabase,
    refreshKey: Int,
    onChanged: (String) -> Unit
) {
    var tab by remember { mutableStateOf("journal") }
    var openingYearText by remember { mutableStateOf(SimpleDateFormat("yyyy", Locale.US).format(Date())) }
    var openingDateText by remember { mutableStateOf(SimpleDateFormat("yyyy", Locale.US).format(Date()) + "-01-01") }
    var openingDescription by remember { mutableStateOf("الأرصدة الافتتاحية") }
    var openingLines by remember {
        mutableStateOf(listOf(OpeningJournalLineDraft(), OpeningJournalLineDraft()))
    }
    var openingError by remember { mutableStateOf("") }
    val journalEntries = remember(refreshKey) { db.journalEntries() }
    val movements = remember(refreshKey) { db.stockMovements() }
    val vouchers = remember(refreshKey) { db.journalVouchers() }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = tab == "journal",
                    onClick = { tab = "journal" },
                    label = { Text("اليومية المحاسبية (${journalEntries.size})") }
                )
                FilterChip(
                    selected = tab == "stock",
                    onClick = { tab = "stock" },
                    label = { Text("حركة المخزون (${movements.size})") }
                )
                FilterChip(
                    selected = tab == "vouchers",
                    onClick = { tab = "vouchers" },
                    label = { Text("قيود اليومية اليدوية (${vouchers.size})") }
                )
                FilterChip(
                    selected = tab == "opening",
                    onClick = { tab = "opening" },
                    label = { Text("سند قيد افتتاحي") }
                )
            }
        }

        when (tab) {
            "journal" -> items(journalEntries, key = { it.id }) { je ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, BorderSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(je.account, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkDark)
                            Text("${je.source} #${je.sourceId}", style = MaterialTheme.typography.labelMedium, color = InfoBlue)
                        }
                        Text(
                            text = "مدين: ${money(je.debit)} • دائن: ${money(je.credit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldPrimary
                        )
                        Text(je.date, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
            }

            "stock" -> items(movements, key = { it.id }) { sm ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, BorderSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sm.product, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InkDark)
                            Text(
                                text = (if (sm.qtyChange >= 0) "+" else "") + qtyText(sm.qtyChange),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (sm.qtyChange >= 0) EmeraldPrimary else DangerRed
                            )
                        }
                        Text(
                            text = "المصدر: ${sm.source} • تكلفة الوحدة: ${money(sm.unitCost)} • الرصيد بعد الحركة: ${qtyText(sm.currentQty)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                        Text(sm.date, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
            }

            "vouchers" -> items(vouchers, key = { it.id }) { jv ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, BorderSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(jv.number, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = InfoBlue)
                            Text("${money(jv.amount)} ر.ي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Text(jv.description, style = MaterialTheme.typography.bodyMedium, color = InkDark)
                        if (jv.reference.startsWith("OPENING:")) {
                            Text("قيد افتتاحي للسنة ${jv.reference.substringAfter(':')}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF4338CA), fontWeight = FontWeight.Bold)
                        } else if (jv.reference.startsWith("OPENING_CASH:")) {
                            Text("قيد افتتاحي للصندوق (${jv.reference.substringAfter(':')})", style = MaterialTheme.typography.labelSmall, color = Color(0xFF4338CA), fontWeight = FontWeight.Bold)
                        }
                        Text("مدين: ${jv.debitAccount} • دائن: ${jv.creditAccount}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        Text(jv.date, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
            }

            "opening" -> item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, Color(0xFF4338CA).copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("سند قيد افتتاحي متوازن", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF4338CA))
                        Text("أدخل أرصدة الحسابات المدينة والدائنة بعملة الأساس (الريال اليمني). يجب أن يتساوى الإجمالي، ويسمح النظام بقيد افتتاحي واحد فقط لكل سنة مالية. سجّل الصندوق حسب العملة من شاشة الخزينة ولا تضف حساب CASH هنا.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = openingYearText,
                                onValueChange = { openingYearText = it },
                                label = { Text("السنة المالية") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = openingDateText,
                                onValueChange = { openingDateText = it },
                                label = { Text("تاريخ القيد YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1.5f)
                            )
                        }
                        OutlinedTextField(
                            value = openingDescription,
                            onValueChange = { openingDescription = it },
                            label = { Text("بيان القيد") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        openingLines.forEachIndexed { index, line ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SlateCanvas,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("الحساب ${index + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        IconButton(
                                            enabled = openingLines.size > 2,
                                            onClick = { openingLines = openingLines.filterIndexed { i, _ -> i != index } }
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف الحساب", tint = DangerRed)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = line.account,
                                        onValueChange = { value -> openingLines = openingLines.mapIndexed { i, old -> if (i == index) old.copy(account = value) else old } },
                                        label = { Text("اسم الحساب") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedTextField(
                                            value = line.debit,
                                            onValueChange = { value -> openingLines = openingLines.mapIndexed { i, old -> if (i == index) old.copy(debit = value, credit = if (value.isNotBlank()) "" else old.credit) else old } },
                                            label = { Text("مدين") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = line.credit,
                                            onValueChange = { value -> openingLines = openingLines.mapIndexed { i, old -> if (i == index) old.copy(credit = value, debit = if (value.isNotBlank()) "" else old.debit) else old } },
                                            label = { Text("دائن") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                        TextButton(onClick = { openingLines = openingLines + OpeningJournalLineDraft() }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text("إضافة حساب")
                        }
                        val debitTotal = openingLines.sumOf { it.debit.toDoubleOrNull()?.takeIf { value -> value.isFinite() && value > 0.0 } ?: 0.0 }
                        val creditTotal = openingLines.sumOf { it.credit.toDoubleOrNull()?.takeIf { value -> value.isFinite() && value > 0.0 } ?: 0.0 }
                        Text("إجمالي المدين: ${money(debitTotal)} ر.ي  •  إجمالي الدائن: ${money(creditTotal)} ر.ي", fontWeight = FontWeight.Bold, color = if (kotlin.math.abs(debitTotal - creditTotal) < 0.000001 && debitTotal > 0.0) EmeraldPrimary else DangerRed)
                        if (openingError.isNotBlank()) {
                            Text(openingError, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val year = openingYearText.toIntOrNull()
                                if (year == null) {
                                    openingError = "أدخل سنة مالية صحيحة"
                                    return@Button
                                }
                                val lines = openingLines.map { line ->
                                    OpeningJournalLine(
                                        account = line.account,
                                        debit = line.debit.toDoubleOrNull() ?: Double.NaN,
                                        credit = line.credit.toDoubleOrNull() ?: Double.NaN
                                    )
                                }
                                runCatching {
                                    db.createOpeningJournalVoucher(year, openingDateText.trim(), openingDescription, lines)
                                }.onSuccess { number ->
                                    openingError = ""
                                    openingDescription = "الأرصدة الافتتاحية"
                                    openingLines = listOf(OpeningJournalLineDraft(), OpeningJournalLineDraft())
                                    onChanged("تم حفظ سند القيد الافتتاحي $number")
                                }.onFailure {
                                    openingError = it.message ?: "تعذر حفظ القيد الافتتاحي"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("حفظ القيد الافتتاحي")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsScreen(
    db: BaqalatiDatabase,
    refreshKey: Int,
    onChanged: (String) -> Unit
) {
    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val monthStartStr = remember {
        val sdf = SimpleDateFormat("yyyy-MM-01", Locale.US)
        sdf.format(Date())
    }

    var fromDate by remember { mutableStateOf(monthStartStr) }
    var toDate by remember { mutableStateOf(todayStr) }
    var closingYearText by remember { mutableStateOf("2025") }
    var closingStart by remember { mutableStateOf("2025-01-01") }
    var closingEnd by remember { mutableStateOf("2025-12-31") }
    var error by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    val rep = remember(fromDate, toDate, refreshKey) { db.report(fromDate, toDate) }
    val closings = remember(refreshKey) { db.annualClosings() }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الفترة الزمنية للتقرير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF6D28D9))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = fromDate,
                            onValueChange = { fromDate = it },
                            label = { Text("من تاريخ (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toDate,
                            onValueChange = { toDate = it },
                            label = { Text("إلى تاريخ (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            val metrics = listOf(
                "إجمالي المبيعات" to money(rep.sales),
                "إجمالي المشتريات" to money(rep.purchases),
                "تكلفة البضاعة المباعة" to money(rep.costOfSales),
                "المصروفات" to money(rep.expenses),
                "إيرادات أخرى" to money(rep.otherIncome),
                "صافي الربح / الخسارة" to money(rep.netProfit),
                "إجمالي المقبوضات" to money(rep.cashIn),
                "إجمالي المدفوعات" to money(rep.cashOut),
                "رصيد الخزينة الحالي" to money(rep.cashBalance),
                "قيمة المخزون" to money(rep.stockValue),
                "ديون العملاء" to money(rep.customerDebt),
                "ديون الموردين" to money(rep.supplierDebt),
                "عدد الفواتير" to rep.invoiceCount.toString(),
                "عدد السندات" to rep.cashCount.toString()
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ملخص الأداء والحسابات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InkDark)
                    metrics.forEach { (label, valStr) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                            Text(valStr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = InkDark)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfacePure,
                border = BorderStroke(1.dp, BorderSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إقفال سنة مالية وترحيل الأرصدة الافتتاحية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    OutlinedTextField(
                        value = closingYearText,
                        onValueChange = { closingYearText = it },
                        label = { Text("السنة المالية (مثال: 2025)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = closingStart,
                            onValueChange = { closingStart = it },
                            label = { Text("بداية السنة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = closingEnd,
                            onValueChange = { closingEnd = it },
                            label = { Text("نهاية السنة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (error.isNotBlank()) {
                        Text(error, color = DangerRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    if (status.isNotBlank()) {
                        Text(status, color = EmeraldPrimary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val fy = closingYearText.toIntOrNull()
                            if (fy == null) {
                                error = "أدخل سنة مالية صحيحة"
                                return@Button
                            }
                            runCatching {
                                db.closeFiscalYear(fy, closingStart.trim(), closingEnd.trim())
                            }.onSuccess {
                                error = ""
                                status = "تم إقفال السنة المالية $fy وترحيل الأرصدة الافتتاحية بنجاح"
                                onChanged(status)
                            }.onFailure {
                                error = it.message ?: "تعذر إقفال السنة المالية"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تنفيذ الإقفال السنوي")
                    }
                }
            }
        }

        if (closings.isNotEmpty()) {
            item {
                Text("السنوات المالية المقفلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = InkDark)
            }
            items(closings.size) { idx ->
                val row = closings[idx]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfacePure,
                    border = BorderStroke(1.dp, BorderSoft),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "السنة المالية ${row["year"]} (${row["from"]} إلى ${row["to"]})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "المبيعات: ${money((row["sales"] as? Double) ?: 0.0)} • صافي الربح: ${money((row["profit"] as? Double) ?: 0.0)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkDark
                        )
                    }
                }
            }
        }
    }
}
