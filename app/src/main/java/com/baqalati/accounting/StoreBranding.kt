package com.baqalati.accounting

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object StoreBranding {
    private const val LOGO_FILE_NAME = "custom_store_logo.png"
    private const val BACKGROUND_FILE_NAME = "custom_store_background.png"

    const val WHATSAPP_FORMAT_IMAGE = "IMAGE"
    const val WHATSAPP_FORMAT_TEXT = "TEXT"

    data class StoreProfile(
        val storeName: String = "",
        val phone: String = "",
        val address: String = "",
        val notes: String = ""
    )

    fun getStoreName(prefs: SharedPreferences): String {
        return prefs.getString("store_name", "").orEmpty().trim()
    }

    fun loadStoreProfile(context: Context): StoreProfile {
        val settingsPrefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        val brandingPrefs = context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE)
        val name = settingsPrefs.getString("store_name", null)
            ?: brandingPrefs.getString("store_name", "")
        val phone = settingsPrefs.getString("store_phone", null)
            ?: brandingPrefs.getString("store_phone", "")
        val address = settingsPrefs.getString("store_address", null)
            ?: brandingPrefs.getString("store_address", "")
        val notes = settingsPrefs.getString("receipt_footer", null)
            ?: brandingPrefs.getString("store_notes", "")
        return StoreProfile(
            storeName = name.orEmpty().trim(),
            phone = phone.orEmpty().trim(),
            address = address.orEmpty().trim(),
            notes = notes.orEmpty().trim()
        )
    }

    fun saveStoreProfile(context: Context, profile: StoreProfile) {
        val cleanName = profile.storeName.trim()
        val cleanPhone = profile.phone.trim()
        val cleanAddress = profile.address.trim()
        val cleanNotes = profile.notes.trim()

        context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
            .edit()
            .putString("store_name", cleanName)
            .putString("store_phone", cleanPhone)
            .putString("store_address", cleanAddress)
            .putString("receipt_footer", cleanNotes)
            .apply()

        context.getSharedPreferences("baqalati_store_branding", Context.MODE_PRIVATE)
            .edit()
            .putString("store_name", cleanName)
            .putString("store_phone", cleanPhone)
            .putString("store_address", cleanAddress)
            .putString("store_notes", cleanNotes)
            .apply()
    }

    // إعدادات الإرسال التلقائي إلى واتساب بعد حفظ الفاتورة (الملاحظة 4 و 5)
    fun isWhatsappAutoSendEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        return prefs.getBoolean("whatsapp_auto_send", true)
    }

    fun setWhatsappAutoSendEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("whatsapp_auto_send", enabled)
            .apply()
    }

    fun getWhatsappSendFormat(context: Context): String {
        val prefs = context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
        return prefs.getString("whatsapp_send_format", WHATSAPP_FORMAT_IMAGE)
            .orEmpty()
            .ifBlank { WHATSAPP_FORMAT_IMAGE }
    }

    fun setWhatsappSendFormat(context: Context, format: String) {
        val normalized = if (format == WHATSAPP_FORMAT_TEXT) WHATSAPP_FORMAT_TEXT else WHATSAPP_FORMAT_IMAGE
        context.getSharedPreferences("baqalati_settings", Context.MODE_PRIVATE)
            .edit()
            .putString("whatsapp_send_format", normalized)
            .apply()
    }

    fun hasCustomLogo(context: Context, prefs: SharedPreferences): Boolean {
        val enabled = prefs.getBoolean("use_custom_logo", false)
        val file = File(context.filesDir, LOGO_FILE_NAME)
        return enabled && file.exists() && file.length() > 0
    }

    fun useDefaultLogoFallback(prefs: SharedPreferences): Boolean {
        return prefs.getBoolean("use_default_logo_fallback", false)
    }

    fun loadCustomLogoBitmap(context: Context, prefs: SharedPreferences): Bitmap? {
        if (!hasCustomLogo(context, prefs)) return null
        val file = File(context.filesDir, LOGO_FILE_NAME)
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun saveCustomLogoFromUri(context: Context, prefs: SharedPreferences, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val original = BitmapFactory.decodeStream(input) ?: return false
                val maxDim = 320
                val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
                val w = (original.width * scale).toInt().coerceAtLeast(1)
                val h = (original.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, w, h, true) else original
                val outFile = File(context.filesDir, LOGO_FILE_NAME)
                FileOutputStream(outFile).use { fos ->
                    check(scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)) { "تعذر حفظ الشعار" }
                }
                prefs.edit().putBoolean("use_custom_logo", true).apply()
                true
            } ?: false
        }.getOrDefault(false)
    }

    fun clearCustomLogo(context: Context, prefs: SharedPreferences) {
        runCatching {
            val file = File(context.filesDir, LOGO_FILE_NAME)
            if (file.exists()) file.delete()
        }
        prefs.edit().putBoolean("use_custom_logo", false).apply()
    }

    fun loadCustomBackgroundBitmap(context: Context, prefs: SharedPreferences): Bitmap? {
        if (!prefs.getBoolean("use_custom_background", false)) return null
        val file = File(context.filesDir, BACKGROUND_FILE_NAME)
        return if (file.exists() && file.length() > 0) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
    }

    fun saveCustomBackgroundFromUri(context: Context, prefs: SharedPreferences, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val original = BitmapFactory.decodeStream(input) ?: return false
                val maxDim = 1600
                val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
                val width = (original.width * scale).toInt().coerceAtLeast(1)
                val height = (original.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, width, height, true) else original
                FileOutputStream(File(context.filesDir, BACKGROUND_FILE_NAME)).use { out -> check(scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)) { "تعذر حفظ خلفية المتجر" } }
                prefs.edit().putBoolean("use_custom_background", true).apply()
                true
            } ?: false
        }.getOrDefault(false)
    }

    fun clearCustomBackground(context: Context, prefs: SharedPreferences) {
        runCatching { File(context.filesDir, BACKGROUND_FILE_NAME).delete() }
        prefs.edit().putBoolean("use_custom_background", false).apply()
    }

    fun buildHtmlLogoHeader(context: Context, prefs: SharedPreferences): String {
        val storeName = getStoreName(prefs)
        val customBmp = loadCustomLogoBitmap(context, prefs)
        if (customBmp != null) {
            val baos = ByteArrayOutputStream()
            check(customBmp.compress(Bitmap.CompressFormat.PNG, 90, baos)) { "تعذر تجهيز الشعار" }
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            return "<div class='brand' style='text-align:center;margin-bottom:6px'>" +
                "<img src='data:image/png;base64,$b64' alt='${escapeHtml(storeName)}' style='max-width:74px;max-height:74px;border-radius:12px;object-fit:contain'/>" +
                "</div>"
        }
        if (useDefaultLogoFallback(prefs)) {
            return "<div class='brand' style='text-align:center;margin-bottom:6px'>" +
                "<svg viewBox='0 0 100 100' width='54' height='54' role='img' aria-label='شعار'>" +
                "<rect x='5' y='5' width='90' height='90' rx='22' fill='#16734a'/>" +
                "<path d='M28 39h44l-4 43H32z' fill='#fff'/>" +
                "<path d='M38 40c0-11 5-18 12-18s12 7 12 18' fill='none' stroke='#fff' stroke-width='6' stroke-linecap='round'/>" +
                "<path d='M50 49v23M39 60h22' stroke='#16734a' stroke-width='5' stroke-linecap='round'/>" +
                "<circle cx='72' cy='25' r='8' fill='#f4c542'/>" +
                "</svg></div>"
        }
        return ""
    }

    private fun escapeHtml(v: String): String =
        v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;")
}
