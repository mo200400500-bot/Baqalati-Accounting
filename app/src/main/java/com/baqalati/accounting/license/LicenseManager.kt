package com.example.app.license

import android.content.Context
import android.provider.Settings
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
        private const val PREFS_NAME = "app_license_prefs"
        private const val KEY_LICENSE = "saved_license_key"
        private const val KEY_EXPIRY = "saved_expiry_millis"

        // غيّر هذا المفتاح السري إلى عبارة سرية خاصة بك ولا تشاركها مع أحد
        private const val SECRET_SALT = "St@rN3t_B@q@l@ti_98xK2#mP7vL4zQ"

    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * استخراج معرّف فريد للجهاز وعرضه بشكل مختصر وواضح
     */
    fun getDeviceId(): String {
        val rawId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "UNKNOWN_DEVICE"

        val hash = sha256("$rawId|$SECRET_SALT")
        return hash.take(8).uppercase(Locale.US)
    }

    /**
     * توليد مفتاح تفعيل لجهاز معيّن (يمكنك استخدام هذه الدالة في أداة إدارة أو اختبار)
     * durationDays = 0 يعني ترخيص دائم، أو ضع عدد الأيام مثل 30 أو 365
     */
    fun generateLicenseKey(deviceId: String, durationDays: Int = 0): String {
        val cleanDeviceId = deviceId.trim().uppercase(Locale.US)
        val expiryMillis = if (durationDays > 0) {
            System.currentTimeMillis() + (durationDays.toLong() * 24L * 60L * 60L * 1000L)
        } else {
            0L
        }

        val signature = sha256("$cleanDeviceId|$expiryMillis|$SECRET_SALT")
            .take(6)
            .uppercase(Locale.US)

        return if (expiryMillis > 0L) {
            "LIC-$cleanDeviceId-$expiryMillis-$signature"
        } else {
            "LIC-$cleanDeviceId-PERM-$signature"
        }
    }

    /**
     * التحقق من صحة المفتاح وحفظه إذا كان سليماً
     */
    fun activateLicense(inputKey: String): LicenseStatus {
        val deviceId = getDeviceId()
        val key = inputKey.trim().uppercase(Locale.US)
        val parsed = parseAndVerifyKey(key, deviceId)

        if (!parsed.isValid) {
            return LicenseStatus(
                isValid = false,
                message = parsed.message,
                deviceId = deviceId
            )
        }

        prefs.edit()
            .putString(KEY_LICENSE, key)
            .putLong(KEY_EXPIRY, parsed.expiresAtMillis ?: 0L)
            .apply()

        return LicenseStatus(
            isValid = true,
            message = "تم تفعيل الترخيص بنجاح",
            deviceId = deviceId,
            expiresAtMillis = parsed.expiresAtMillis
        )
    }

    /**
     * فحص حالة الترخيص الحالية عند فتح التطبيق
     */
    fun checkLicenseStatus(): LicenseStatus {
        val deviceId = getDeviceId()
        val savedKey = prefs.getString(KEY_LICENSE, null)

        if (savedKey.isNullOrBlank()) {
            return LicenseStatus(
                isValid = false,
                message = "التطبيق غير مفعّل. يرجى إدخال مفتاح الترخيص.",
                deviceId = deviceId
            )
        }

        val parsed = parseAndVerifyKey(savedKey, deviceId)
        if (!parsed.isValid) {
            return LicenseStatus(
                isValid = false,
                message = parsed.message,
                deviceId = deviceId,
                expiresAtMillis = parsed.expiresAtMillis
            )
        }

        return LicenseStatus(
            isValid = true,
            message = "الترخيص ساري المفعول",
            deviceId = deviceId,
            expiresAtMillis = parsed.expiresAtMillis
        )
    }

    /**
     * إلغاء الترخيص المحفوظ (مفيد جداً أثناء الاختبار)
     */
    fun clearLicense() {
        prefs.edit().clear().apply()
    }

    private fun parseAndVerifyKey(key: String, currentDeviceId: String): LicenseStatus {
        // الصيغة الدائمة: LIC-<DEVICE_ID>-PERM-<SIG>
        // الصيغة المؤقتة: LIC-<DEVICE_ID>-<EXPIRY_MILLIS>-<SIG>
        val parts = key.split("-")
        if (parts.size != 4 || parts[0] != "LIC") {
            return LicenseStatus(
                isValid = false,
                message = "صيغة مفتاح الترخيص غير صحيحة",
                deviceId = currentDeviceId
            )
        }

        val keyDeviceId = parts[1]
        val expiryPart = parts[2]
        val providedSig = parts[3]

        if (keyDeviceId != currentDeviceId) {
            return LicenseStatus(
                isValid = false,
                message = "هذا المفتاح مخصص لجهاز آخر",
                deviceId = currentDeviceId
            )
        }

        val expiryMillis = if (expiryPart == "PERM") {
            0L
        } else {
            expiryPart.toLongOrNull() ?: return LicenseStatus(
                isValid = false,
                message = "تاريخ الصلاحية في المفتاح غير صالح",
                deviceId = currentDeviceId
            )
        }

        val expectedSig = sha256("$keyDeviceId|$expiryMillis|$SECRET_SALT")
            .take(6)
            .uppercase(Locale.US)

        if (providedSig != expectedSig) {
            return LicenseStatus(
                isValid = false,
                message = "مفتاح الترخيص غير صحيح أو تم تعديله",
                deviceId = currentDeviceId
            )
        }

        if (expiryMillis > 0L && System.currentTimeMillis() > expiryMillis) {
            return LicenseStatus(
                isValid = false,
                message = "انتهت صلاحية الترخيص",
                deviceId = currentDeviceId,
                expiresAtMillis = expiryMillis
            )
        }

        return LicenseStatus(
            isValid = true,
            message = "صالح",
            deviceId = currentDeviceId,
            expiresAtMillis = if (expiryMillis > 0L) expiryMillis else null
        )
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
