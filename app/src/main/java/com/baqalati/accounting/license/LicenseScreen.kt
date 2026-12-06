package com.baqalati.accounting.license

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LICENSE_PREFS = "baqalati_license_prefs"
private const val KEY_LICENSE_CODE = "saved_license_key"
private const val SECRET_SALT_KEY = "St@rN3t_B@q@l@ti_98xK2#mP7vL4zQ"

private fun sha256Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

private fun getCurrentDeviceId(context: Context): String {
    val rawId = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ANDROID_ID
    ) ?: "UNKNOWN_DEVICE"
    return sha256Hex("$rawId|$SECRET_SALT_KEY").take(8).uppercase(Locale.US)
}

private fun verifyLicenseCode(code: String, deviceId: String): Pair<Boolean, Long?> {
    val clean = code.trim().uppercase(Locale.US)
    val parts = clean.split("-")
    if (parts.size != 4 || parts[0] != "LIC") return false to null

    val keyDevice = parts[1]
    val expiryPart = parts[2]
    val providedSig = parts[3]

    if (keyDevice != deviceId) return false to null

    val expiryMillis = if (expiryPart == "PERM") {
        0L
    } else {
        expiryPart.toLongOrNull() ?: return false to null
    }

    val expectedSig = sha256Hex("$keyDevice|$expiryMillis|$SECRET_SALT_KEY")
        .take(6)
        .uppercase(Locale.US)

    if (providedSig != expectedSig) return false to null

    if (expiryMillis > 0L && System.currentTimeMillis() > expiryMillis) {
        return false to expiryMillis
    }

    return true to if (expiryMillis > 0L) expiryMillis else null
}

@Composable
fun LicenseScreen(
    licenseManager: Any? = null,
    onLicenseActivated: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(LICENSE_PREFS, Context.MODE_PRIVATE) }
    val deviceId = remember { getCurrentDeviceId(context) }

    val initialCheck = remember {
        val saved = prefs.getString(KEY_LICENSE_CODE, null).orEmpty()
        if (saved.isBlank()) {
            false to "التطبيق غير مفعّل. يرجى إدخال مفتاح الترخيص."
        } else {
            val (ok, exp) = verifyLicenseCode(saved, deviceId)
            if (ok) {
                val expText = exp?.let {
                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    " (ينتهي في: ${sdf.format(Date(it))})"
                } ?: " (دائم)"
                true to "الترخيص ساري المفعول$expText"
            } else if (exp != null) {
                false to "انتهت صلاحية الترخيص"
            } else {
                false to "مفتاح الترخيص غير صالح أو مخصص لجهاز آخر"
            }
        }
    }

    var licenseKeyInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf(initialCheck.second) }
    var isError by remember { mutableStateOf(!initialCheck.first) }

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

            Card(modifier = Modifier.fillMaxWidth()) {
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
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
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
                    val trimmed = licenseKeyInput.trim().uppercase(Locale.US)
                    val (ok, exp) = verifyLicenseCode(trimmed, deviceId)
                    if (ok) {
                        prefs.edit().putString(KEY_LICENSE_CODE, trimmed).apply()
                        val expText = exp?.let {
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                            " (ينتهي في: ${sdf.format(Date(it))})"
                        } ?: " (دائم)"
                        statusMessage = "تم تفعيل الترخيص بنجاح$expText"
                        isError = false
                        Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
                        onLicenseActivated()
                    } else {
                        statusMessage = if (exp != null) {
                            "انتهت صلاحية الترخيص"
                        } else {
                            "مفتاح الترخيص غير صحيح أو غير مطابق لهذا الجهاز"
                        }
                        isError = true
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
