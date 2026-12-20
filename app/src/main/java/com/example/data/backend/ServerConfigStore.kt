package com.example.data.backend

import android.content.Context
import com.example.BuildConfig

/**
 * Private on-device storage for the configurable self-hosted LUFASH 1.0.0 — SERVER URL
 * and optional server access credential. Never exposes or stores third-party provider API keys.
 */
object ServerConfigStore {
    private const val PREFS_NAME = "lufash_server_config"
    private const val KEY_CUSTOM_SERVER_URL = "custom_server_url"
    private const val KEY_SERVER_ACCESS_KEY = "server_access_key"

    @Volatile
    private var cachedOverrideUrl: String = ""

    @Volatile
    private var cachedAccessKey: String = ""

    fun loadFromPrefs(context: Context): String {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        cachedOverrideUrl = prefs.getString(KEY_CUSTOM_SERVER_URL, "").orEmpty().trim().trimEnd('/')
        cachedAccessKey = prefs.getString(KEY_SERVER_ACCESS_KEY, "").orEmpty().trim()
        return effectiveServerUrl()
    }

    fun effectiveServerUrl(): String {
        val override = cachedOverrideUrl.trim().trimEnd('/')
        if (override.isNotEmpty()) return override
        return BuildConfig.VIDEO_BACKEND_URL.trim().trimEnd('/')
    }

    fun effectiveServerAccessKey(): String = cachedAccessKey.trim()

    fun getCustomOverrideUrl(context: Context): String {
        val stored = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_SERVER_URL, "")
            .orEmpty()
            .trim()
            .trimEnd('/')
        cachedOverrideUrl = stored
        return stored
    }

    fun getServerAccessKey(context: Context): String {
        val stored = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SERVER_ACCESS_KEY, "")
            .orEmpty()
            .trim()
        cachedAccessKey = stored
        return stored
    }

    fun saveCustomServerUrl(context: Context, rawUrl: String): Result<String> {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isEmpty()) {
            cachedOverrideUrl = ""
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_CUSTOM_SERVER_URL)
                .apply()
            return Result.success("")
        }
        val lower = clean.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return Result.failure(IllegalArgumentException("Server URL must start with https:// or http://"))
        }
        val withoutScheme = clean.substringAfter("://")
        if (withoutScheme.isBlank() || withoutScheme.contains(" ")) {
            return Result.failure(IllegalArgumentException("Enter a valid Lufash server URL."))
        }
        cachedOverrideUrl = clean
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_SERVER_URL, clean)
            .apply()
        return Result.success(clean)
    }

    fun saveServerAccessKey(context: Context, rawKey: String) {
        val clean = rawKey.trim()
        cachedAccessKey = clean
        val editor = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
        if (clean.isEmpty()) {
            editor.remove(KEY_SERVER_ACCESS_KEY)
        } else {
            editor.putString(KEY_SERVER_ACCESS_KEY, clean)
        }
        editor.apply()
    }
}
