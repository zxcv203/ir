package com.example.data

import android.content.Context

/**
 * Lightweight client-only SharedPreferences wrapper shared across Compose UI,
 * Home Screen Widget, and Quick Settings Tile.
 */
object AppPrefs {
    private const val PREFS_NAME = "pulse_ir_prefs"
    private const val KEY_LANGUAGE = "app_language" // "system", "ar", "en"
    private const val KEY_ACTIVE_REMOTE_ID = "active_remote_id"

    fun getLanguageCode(context: Context): String {
        return prefs(context).getString(KEY_LANGUAGE, "system") ?: "system"
    }

    fun setLanguageCode(context: Context, code: String) {
        prefs(context).edit().putString(KEY_LANGUAGE, code).apply()
    }

    fun getActiveRemoteId(context: Context): Long {
        return prefs(context).getLong(KEY_ACTIVE_REMOTE_ID, -1L)
    }

    fun setActiveRemoteId(context: Context, remoteId: Long) {
        prefs(context).edit().putLong(KEY_ACTIVE_REMOTE_ID, remoteId).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
