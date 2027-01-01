package com.baqalati.accounting

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object BaqalatiCloud {
    const val PROJECT_URL = "https://qssrzsripjfwijbmhldf.supabase.co"
    private val ANON_KEY: String get() = BuildConfig.SUPABASE_ANON_KEY.also { require(it.isNotBlank()) { "مفتاح Supabase العام غير مضبوط في إعدادات البناء" } }
    private const val PREFS = "baqalati_cloud_secure"
    private const val TOKEN = "session_blob"
    private const val MEMBERSHIP_CACHE = "membership_blob"
    private const val KEY_ALIAS = "baqalati_cloud_session_v1"
    private val SESSION_LOCK = Any()

    data class Session(val accessToken: String, val refreshToken: String, val userId: String, val username: String)
    data class Membership(
        val organizationId: String,
        val role: String,
        val permissions: JSONObject
    )
    data class CloudEmployee(
        val userId: String,
        val username: String,
        val displayName: String,
        val role: String,
        val active: Boolean,
        val permissions: JSONObject
    )

    fun session(context: Context): Session? = runCatching {
        val blob = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null) ?: return null
        val raw = decrypt(blob)
        val j = JSONObject(raw)
        Session(j.getString("access_token"), j.getString("refresh_token"), j.getString("user_id"), j.getString("username"))
    }.getOrNull()

    /** Refreshes expiring credentials before background sync while keeping tokens encrypted at rest. */
    fun activeSession(context: Context): Session? = synchronized(SESSION_LOCK) {
        val current = session(context) ?: return@synchronized null
        if (tokenExpiresAt(current.accessToken) > System.currentTimeMillis() / 1000 + 90) return@synchronized current
        val response = request(
            "POST",
            "/auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", current.refreshToken),
            null
        )
        val userId = response.optJSONObject("user")?.optString("id")
            ?.takeIf { it.isNotBlank() } ?: current.userId
        val refreshedToken = response.optString("refresh_token").takeIf { it.isNotBlank() }
            ?: run {
                clearSession(context)
                error("انتهت الجلسة السحابية؛ أعد تسجيل الدخول")
            }
        val renewed = Session(
            response.getString("access_token"),
            refreshedToken,
            userId,
            current.username
        )
        saveSession(context, renewed)
        renewed
    }

    private fun tokenExpiresAt(accessToken: String): Long = runCatching {
        val payload = accessToken.split('.').getOrNull(1) ?: return 0L
        val decoded = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        JSONObject(String(decoded, Charsets.UTF_8)).optLong("exp", 0L)
    }.getOrDefault(0L)

    fun saveSession(context: Context, session: Session) {
        val j = JSONObject().put("access_token", session.accessToken).put("refresh_token", session.refreshToken)
            .put("user_id", session.userId).put("username", session.username)
        synchronized(SESSION_LOCK) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TOKEN, encrypt(j.toString())).apply()
        }
    }

    fun clearSession(context: Context) {
        synchronized(SESSION_LOCK) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(TOKEN).remove(MEMBERSHIP_CACHE).apply()
        }
    }

    fun signIn(context: Context, username: String, password: String): Session {
        val body = JSONObject().put("username", username.trim().lowercase()).put("password", password)
        val response = request("POST", "/functions/v1/sign-in-username", body, null)
        val user = response.getJSONObject("user")
        val session = Session(response.getString("access_token"), response.getString("refresh_token"), user.getString("id"), user.getString("username"))
        saveSession(context, session)
        return session
    }

    fun createOrganization(session: Session, name: String): String {
        val result = request("POST", "/rest/v1/rpc/create_organization",
            JSONObject().put("p_name", name.trim()), session.accessToken, true)
        return result.optString("value", result.toString().trim('"'))
    }

    /** Reads the authenticated user's active membership, including owner-managed entity overrides. */
    fun findMembership(session: Session): Membership? {
        val conn = URL("$PROJECT_URL/rest/v1/organization_members?select=organization_id,role,active,permissions&user_id=eq.${session.userId}&active=eq.true&limit=2").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.setRequestProperty("apikey", ANON_KEY)
            conn.setRequestProperty("Authorization", "Bearer ${session.accessToken}")
            conn.connectTimeout = 15000; conn.readTimeout = 15000
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
            if (code !in 200..299) error("تعذر قراءة عضوية المنشأة (رمز $code)")
            val arr = JSONArray(text)
            if (arr.length() == 0) return null
            require(arr.length() == 1) { "الحساب مرتبط بأكثر من عضوية نشطة؛ أوقف المزامنة وراجع بيانات العضوية" }
            val row = arr.getJSONObject(0)
            require(row.optBoolean("active", false)) { "عضوية الموظف غير نشطة" }
            val role = row.optString("role").trim().uppercase()
            require(role in setOf("OWNER", "MANAGER", "ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER")) {
                "دور الموظف غير معروف: $role"
            }
            return Membership(
                organizationId = row.getString("organization_id"),
                role = role,
                permissions = row.optJSONObject("permissions") ?: JSONObject()
            )
        } finally { conn.disconnect() }
    }

    /** Stores the last server-verified membership encrypted for offline UI enforcement. */
    fun cacheMembership(context: Context, session: Session, membership: Membership) {
        val value = JSONObject()
            .put("user_id", session.userId)
            .put("organization_id", membership.organizationId)
            .put("role", membership.role)
            .put("permissions", membership.permissions)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(MEMBERSHIP_CACHE, encrypt(value.toString())).apply()
    }

    /** Returns only a cache entry matching both the signed-in user and this local organization. */
    fun cachedMembership(context: Context, session: Session, organizationId: String): Membership? =
        runCatching {
            val blob = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(MEMBERSHIP_CACHE, null) ?: error("لا توجد عضوية محفوظة")
            val value = JSONObject(decrypt(blob))
            require(value.getString("user_id") == session.userId)
            require(value.getString("organization_id") == organizationId)
            Membership(
                organizationId = value.getString("organization_id"),
                role = value.getString("role"),
                permissions = value.optJSONObject("permissions") ?: JSONObject()
            )
        }.getOrNull()

    fun registerDevice(session: Session, deviceUuid: String, deviceName: String) {
        request("POST", "/rest/v1/rpc/register_device",
            JSONObject().put("p_device_uuid", deviceUuid).put("p_device_name", deviceName),
            session.accessToken, true)
    }

    fun employees(session: Session): List<CloudEmployee> {
        val response = request("POST", "/functions/v1/manage-employee", JSONObject().put("action", "LIST"), session.accessToken)
        val rows = response.optJSONArray("employees") ?: JSONArray()
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                val profile = row.optJSONObject("profile")
                add(CloudEmployee(
                    userId = row.optString("user_id"),
                    username = profile?.optString("username").orEmpty(),
                    displayName = profile?.optString("display_name").orEmpty(),
                    role = row.optString("role"),
                    active = row.optBoolean("active"),
                    permissions = row.optJSONObject("permissions") ?: JSONObject()
                ))
            }
        }
    }

    fun createEmployee(session: Session, username: String, displayName: String, password: String, role: String) {
        request("POST", "/functions/v1/create-employee",
            JSONObject().put("username", username.trim().lowercase())
                .put("display_name", displayName.trim())
                .put("password", password)
                .put("role", role), session.accessToken)
    }

    fun manageEmployee(session: Session, userId: String, action: String, role: String? = null) {
        val body = JSONObject().put("user_id", userId).put("action", action)
        if (role != null) body.put("role", role)
        request("POST", "/functions/v1/manage-employee", body, session.accessToken)
    }

    fun updateEmployeePermissions(session: Session, userId: String, permissions: JSONObject) {
        request("POST", "/functions/v1/manage-employee",
            JSONObject().put("user_id", userId).put("action", "CHANGE_PERMISSIONS").put("permissions", permissions),
            session.accessToken)
    }

    fun pushSyncEvents(session: Session, events: JSONArray): JSONObject = request(
        "POST", "/rest/v1/rpc/push_sync_events",
        JSONObject().put("p_events", events), session.accessToken
    )

    fun pullSyncEvents(session: Session, afterId: Long, limit: Int = 200): JSONObject = request("POST", "/rest/v1/rpc/pull_sync_events",
        JSONObject().put("p_after_id", afterId).put("p_limit", limit.coerceIn(1, 200)), session.accessToken)

    private fun request(method: String, path: String, body: JSONObject, token: String?, expectScalar: Boolean = false): JSONObject {
        val conn = URL(PROJECT_URL + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20000; conn.readTimeout = 20000
            conn.setRequestProperty("apikey", ANON_KEY)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            else conn.setRequestProperty("Authorization", "Bearer $ANON_KEY")
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
            if (code !in 200..299) error("تعذر إكمال طلب الخادم (رمز $code)")
            if (text.isBlank()) return JSONObject()
            return runCatching { JSONObject(text) }.getOrElse {
                if (expectScalar) JSONObject().put("value", text.trim().trim('"')) else JSONObject().put("raw", text)
            }
        } finally { conn.disconnect() }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, 12)
        val encrypted = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }
}
