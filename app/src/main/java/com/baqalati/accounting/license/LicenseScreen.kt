package com.baqalati.accounting.license

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    licenseManager: LicenseManager,
    onLicenseActivated: () -> Unit
) {
    val context = LocalContext.current
    val initialStatus = remember { licenseManager.checkLicenseStatus() }
    val deviceId = remember { initialStatus.deviceId }

    var licenseKeyInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf(initialStatus.message) }
    var isError by remember { mutableStateOf(!initialStatus.isValid) }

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

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "معرّف الجهاز (Device ID):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = deviceId,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            copyToClipboard(context, "Device ID", deviceId)
                            Toast.makeText(context, "تم نسخ معرّف الجهاز", Toast.LENGTH_SHORT).show()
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
                    val result = licenseManager.activateLicense(licenseKeyInput)
                    statusMessage = result.message
                    isError = !result.isValid
                    if (result.isValid) {
                        val expiryText = result.expiresAtMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                            " (ينتهي في: ${sdf.format(Date(millis))})"
                        } ?: " (دائم)"
                        Toast.makeText(
                            context,
                            "${result.message}$expiryText",
                            Toast.LENGTH_LONG
                        ).show()
                        onLicenseActivated()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تفعيل الآن")
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = statusMessage,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    clipboard.setPrimaryClip(clip)
}
