package com.baqalati.accounting

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors

@Composable
internal fun CloudAccountScreen(db: BaqalatiDatabase, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var organizationName by remember { mutableStateOf("") }
    var session by remember { mutableStateOf(BaqalatiCloud.session(context)) }
    var orgUuid by remember { mutableStateOf(db.organizationUuid()) }
    var role by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    fun runCloud(block: () -> String) {
        if (busy) return
        busy = true
        message = "جارٍ الاتصال بالخادم..."
        executor.execute {
            val result = runCatching(block)
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                busy = false
                message = result.getOrElse { "تعذر إكمال العملية: ${it.message ?: "خطأ اتصال"}" }
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("الحساب السحابي والمنشأة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("تسجيل الدخول وربط هذا الهاتف بمنشأة واحدة. تبقى بيانات المحاسبة المحلية كما هي.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (session == null) {
                    OutlinedTextField(username, { username = it }, label = { Text("اسم المستخدم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (username.isBlank() || password.isBlank()) { message = "أدخل اسم المستخدم وكلمة المرور"; return@Button }
                            runCloud {
                                val signed = BaqalatiCloud.signIn(context, username, password)
                                session = signed
                                "تم تسجيل الدخول بنجاح. اربط المنشأة الآن."
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Icon(Icons.Default.Cloud, null); Spacer(Modifier.width(8.dp)); Text("تسجيل الدخول") }
                } else {
                    Text("الحساب: ${session!!.username}", fontWeight = FontWeight.SemiBold)
                    Text(if (orgUuid.isBlank()) "هذا الحساب لم يُربط بهذه القاعدة المحلية بعد." else "معرّف المنشأة: $orgUuid")
                    if (orgUuid.isBlank()) {
                        OutlinedTextField(organizationName, { organizationName = it }, label = { Text("اسم المنشأة (للمالك الجديد)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Button(onClick = {
                            runCloud {
                                val current = session ?: error("انتهت الجلسة")
                                val membership = BaqalatiCloud.findMembership(current)
                                val organization = if (membership != null) membership.first else {
                                    require(organizationName.isNotBlank()) { "أدخل اسم المنشأة لإنشائها بحساب المالك" }
                                    BaqalatiCloud.createOrganization(current, organizationName)
                                }
                                BaqalatiCloud.registerDevice(current, db.deviceUuid(), "${Build.MANUFACTURER} ${Build.MODEL}")
                                db.setOrganizationProfile(organization, organizationName)
                                db.seedInitialSyncOutbox()
                                BaqalatiSyncWorker.schedule(context)
                                BaqalatiSyncWorker.runNow(context)
                                orgUuid = organization
                                role = membership?.second ?: "OWNER"
                                "تم ربط الهاتف بالمنشأة بنجاح. الدور: ${role.ifBlank { "عضو" }}"
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.CloudDone, null); Spacer(Modifier.width(8.dp)); Text("ربط / إنشاء المنشأة وتسجيل الجهاز")
                        }
                    } else {
                        Text("المزامنة السحابية تعمل على رفع سجل التغييرات واستقبال أحداث الأجهزة الأخرى. تطبيق السجلات المرتبطة محلياً ينتظر استكمال ربط UUID للعلاقات لضمان سلامة الفواتير والمخزون.")
                        Text(db.syncRuntimeSummary(), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            db.seedInitialSyncOutbox()
                            BaqalatiSyncWorker.schedule(context)
                            BaqalatiSyncWorker.runNow(context)
                            message = "تم وضع المزامنة في قائمة التنفيذ؛ ستعمل عند توفر الإنترنت."
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.CloudDone, null); Spacer(Modifier.width(8.dp)); Text("مزامنة الآن")
                        }
                    }
                    OutlinedButton(onClick = {
                        BaqalatiCloud.clearSession(context)
                        session = null
                        message = "تم تسجيل الخروج من الحساب السحابي"
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text("تسجيل الخروج")
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
        Text("مهم: لا تنشئ منشأة ثانية إذا كان الحساب عضواً في منشأة موجودة. يجب استخدام حساب المالك لإنشاء المنشأة لأول مرة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
