package com.example.data.auth

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class GuestServerSession(
    val guestId: String,
    val token: String,
    val expiresAtIso: String
)

data class GuestLinkResult(
    val guestId: String,
    val userId: String,
    val transferredJobs: Int,
    val transferredUploads: Int
)

/**
 * Manages the device-persisted Anonymous Guest ID and in-memory server-signed
 * guest session bearer token. Never exposes server secrets and never stores
 * session tokens in plaintext SharedPreferences.
 */
object GuestSessionManager {
    private const val PREFS_NAME = "lufash_guest_identity"
    private const val KEY_GUEST_ID = "anonymous_guest_id"
    private val GUEST_ID_REGEX = Regex("^guest_[a-zA-Z0-9_-]{8,64}$")

    @Volatile
    private var cachedSession: GuestServerSession? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun getOrCreateGuestId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_GUEST_ID, null)?.trim().orEmpty()
        if (GUEST_ID_REGEX.matches(existing)) {
            return existing
        }
        val fresh = generateGuestId()
        prefs.edit().putString(KEY_GUEST_ID, fresh).apply()
        return fresh
    }

    fun generateGuestId(): String = "guest_${UUID.randomUUID().toString().replace("-", "")}"

    fun resetGuestIdentity(context: Context): String {
        cachedSession = null
        val fresh = generateGuestId()
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GUEST_ID, fresh)
            .apply()
        return fresh
    }

    fun currentCachedToken(): String? = cachedSession?.token?.takeIf { it.isNotBlank() }

    suspend fun ensureGuestSessionToken(
        context: Context,
        baseUrl: String,
        client: OkHttpClient = httpClient
    ): GuestServerSession = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        require(cleanBase.isNotEmpty()) { "Video backend URL is not configured." }

        val localGuestId = getOrCreateGuestId(context)
        val existing = cachedSession
        if (existing != null && existing.guestId == localGuestId && existing.token.isNotBlank()) {
            return@withContext existing
        }

        val payload = JSONObject().apply {
            put("guestId", localGuestId)
        }
        val req = Request.Builder()
            .url("$cleanBase/api/v1/auth/guest/session")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val msg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "Failed to initialize guest session (HTTP ${res.code})."
                throw IllegalStateException(msg)
            }
            val json = JSONObject(body)
            val resolvedGuestId = json.optString("guestId", localGuestId).ifBlank { localGuestId }
            val token = json.optString("token", "")
            val expiresAt = json.optString("expiresAt", "")
            if (token.isBlank()) {
                throw IllegalStateException("Guest session response did not include a token.")
            }
            if (resolvedGuestId != localGuestId && GUEST_ID_REGEX.matches(resolvedGuestId)) {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_GUEST_ID, resolvedGuestId)
                    .apply()
            }
            GuestServerSession(
                guestId = resolvedGuestId,
                token = token,
                expiresAtIso = expiresAt
            ).also { cachedSession = it }
        }
    }

    suspend fun linkGuestToUser(
        baseUrl: String,
        firebaseIdToken: String,
        guestSessionToken: String,
        client: OkHttpClient = httpClient
    ): Result<GuestLinkResult> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty() || firebaseIdToken.isBlank() || guestSessionToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing credentials for guest account linking."))
        }
        try {
            val payload = JSONObject().apply {
                put("guestSessionToken", guestSessionToken)
            }
            val req = Request.Builder()
                .url("$cleanBase/api/v1/auth/guest/link")
                .addHeader("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "Could not link guest jobs (HTTP ${res.code})."
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val json = JSONObject(body)
                Result.success(
                    GuestLinkResult(
                        guestId = json.optString("guestId", ""),
                        userId = json.optString("userId", ""),
                        transferredJobs = json.optInt("transferredJobs", 0),
                        transferredUploads = json.optInt("transferredUploads", 0)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatShortGuestId(guestId: String): String {
        val clean = guestId.trim()
        if (clean.length <= 16) return clean
        return "${clean.take(11)}…${clean.takeLast(4)}"
    }
}
