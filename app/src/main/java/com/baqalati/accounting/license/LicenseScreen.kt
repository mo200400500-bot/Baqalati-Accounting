package com.baqalati.accounting.license

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LicenseScreen(
    licenseManager: Any? = null,
    onLicenseActivated: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { LicenseManager(context) }
    val deviceId = remember { manager.getDeviceId() }
    val initialStatus = remember { manager.checkLicenseStatus() }

    var licenseKeyInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf(initialStatus.message) }
    var isError by remember { mutableStateOf(!initialStatus.isValid) }
    var showLicenseErrorDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "تفعيل ترخيص التطبيق",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:771610510"))
                        )
                    }.onFailure {
                        Toast.makeText(
                            context,
                            "تعذر فتح تطبيق الاتصال",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("التواصل مع مسؤول الترخيص: 771610510")
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "معرّف الجهاز (Device ID):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        deviceId,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(
                                Context.CLIPBOARD_SERVICE
                            ) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Device ID", deviceId)
                            )
                            Toast.makeText(
                                context,
                                "تم نسخ معرّف الجهاز",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Text("نسخ معرّف الجهاز")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = licenseKeyInput,
                onValueChange = { licenseKeyInput = it },
                label = { Text("أدخل مفتاح الترخيص") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val result = manager.activateLicense(licenseKeyInput)

                    if (result.isValid) {
                        val expiryText = result.expiresAtMillis?.let {
                            val formatter = SimpleDateFormat(
                                "yyyy-MM-dd",
                                Locale.US
                            )
                            " (ينتهي في: ${formatter.format(Date(it))})"
                        } ?: " (دائم)"

                        statusMessage = "تم تفعيل الترخيص بنجاح$expiryText"
                        isError = false
                        showLicenseErrorDialog = false

                        Toast.makeText(
                            context,
                            statusMessage,
                            Toast.LENGTH_LONG
                        ).show()

                        onLicenseActivated()
                    } else {
                        statusMessage = result.message
                        isError = true
                        showLicenseErrorDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تفعيل الآن")
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = statusMessage,
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    if (showLicenseErrorDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseErrorDialog = false },
            title = { Text("تعذر تفعيل الترخيص") },
            text = { Text(statusMessage) },
            confirmButton = {
                TextButton(
                    onClick = { showLicenseErrorDialog = false }
                ) {
                    Text("حسناً")
                }
            }
        )
    }
}
