package com.baqalati.accounting.license

import android.content.Context
import android.provider.Settings
import android.util.Base64
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.security.MessageDigest
import java.util.Locale

data class LicenseStatus(
    val isValid: Boolean,
    val message: String,
    val deviceId: String,
    val expiresAtMillis: Long? = null
)

class LicenseManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "baqalati_license_prefs"
        private const val KEY_LICENSE = "saved_license_key"
        private const val KEY_EXPIRY = "saved_expiry_millis"

        // قيمة ثابتة عامة للمحافظة على معرّفات الأجهزة القديمة
        private const val DEVICE_ID_NAMESPACE =
            "St@rN3t_B@q@l@ti_98xK2#mP7vL4zQ"

        private const val PUBLIC_KEY_PEM = """
-----BEGIN PUBLIC KEY-----
MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAnKn9Y1LspD+Pd5ILOdPO
7dUof3kvWIKryuJ7E5s6pMMpvQYXJsm3kyoIIA3oF9xU6xppSVzbPz3dX+TP+3BL
MU5fZzqtBXANhDhyUMIb6PvxE0fgfmPW4F3puxiOXXFrJOvdUhO46DNxg0SCa6Ac
vqxbEst/Ec9Lat+zqA4U3YecEsI29L98T7MosBRPb0aJAx7jUXNKq9P7z+XmesB9
r3DsrrU5RAVWxag+BasiOHoDSxnfe2WfILTH55bZ/BKZDeJcWyoPnxj1kQMLy4kY
h+AIYgDBCLQEnOeVCuvkGMWD0os6NBw3icxJvGByCodB3x7nFuRmUOIAbsYwRQOW
pQIDAQAB
-----END PUBLIC KEY-----
"""
    }

    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDeviceId(): String {
        val rawId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "UNKNOWN_DEVICE"

        return sha256("$rawId|$DEVICE_ID_NAMESPACE")
            .take(8)
            .uppercase(Locale.US)
    }

    fun activateLicense(inputKey: String): LicenseStatus {
        val result = verifyLicense(inputKey)

        if (result.isValid) {
            prefs.edit()
                .putString(KEY_LICENSE, inputKey.trim())
                .putLong(KEY_EXPIRY, result.expiresAtMillis ?: 0L)
                .apply()
        }

        return result
    }

    fun checkLicenseStatus(): LicenseStatus {
        val saved = prefs.getString(KEY_LICENSE, null).orEmpty()

        if (saved.isBlank()) {
            return LicenseStatus(
                false,
                "التطبيق غير مفعّل. يرجى إدخال مفتاح الترخيص.",
                getDeviceId()
            )
        }

        return verifyLicense(saved)
    }

    fun isLicensed(): Boolean = checkLicenseStatus().isValid

    fun clearLicense() {
        prefs.edit()
            .remove(KEY_LICENSE)
            .remove(KEY_EXPIRY)
            .apply()
    }

    private fun verifyLicense(input: String): LicenseStatus {
        val deviceId = getDeviceId()
        val parts = input.trim().split(".")

        if (parts.size != 4 || parts[0] != "BQL1") {
            return invalid("صيغة مفتاح الترخيص غير صحيحة", deviceId)
        }

        val keyDevice = parts[1].uppercase(Locale.US)

        if (keyDevice != deviceId) {
            return invalid("هذا المفتاح مخصص لجهاز آخر", deviceId)
        }

        val expiryMillis = if (parts[2] == "PERM") {
            0L
        } else {
            parts[2].toLongOrNull()
                ?: return invalid("تاريخ صلاحية الترخيص غير صحيح", deviceId)
        }

        if (expiryMillis < 0L) {
            return invalid("تاريخ صلاحية الترخيص غير صحيح", deviceId)
        }

        val signatureBytes = try {
            Base64.decode(
                parts[3],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
        } catch (_: Exception) {
            return invalid("توقيع الترخيص غير صالح", deviceId)
        }

        val payload = "BAQALATI-LICENSE-V1|$keyDevice|${parts[2]}"

        val verified = try {
            val publicBytes = Base64.decode(
                PUBLIC_KEY_PEM
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replace("\\s".toRegex(), ""),
                Base64.DEFAULT
            )

            val publicKey = KeyFactory.getInstance("RSA")
                .generatePublic(X509EncodedKeySpec(publicBytes))

            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey)
            verifier.update(payload.toByteArray(Charsets.UTF_8))
            verifier.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }

        if (!verified) {
            return invalid("مفتاح الترخيص غير صحيح أو تم تعديله", deviceId)
        }

        if (expiryMillis > 0L &&
            System.currentTimeMillis() > expiryMillis
        ) {
            return LicenseStatus(
                false,
                "انتهت صلاحية الترخيص",
                deviceId,
                expiryMillis
            )
        }

        return LicenseStatus(
            true,
            "الترخيص ساري المفعول",
            deviceId,
            if (expiryMillis > 0L) expiryMillis else null
        )
    }

    private fun invalid(message: String, deviceId: String) =
        LicenseStatus(false, message, deviceId)

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))

        return bytes.joinToString("") { "%02x".format(it) }
    }
}
