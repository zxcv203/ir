package com.example.data

import android.content.Context
import androidx.core.content.edit

/**
 * Lightweight client-only SharedPreferences wrapper shared across Compose UI,
 * Home Screen Widget, and Quick Settings Tile.
 */
object AppPrefs {
    private const val PREFS_NAME = "pulse_ir_prefs"
    private const val KEY_LANGUAGE = "app_language" // "system", "ar", "en"
    private const val KEY_ACTIVE_REMOTE_ID = "active_remote_id"
    private const val KEY_KEEP_SCREEN_AWAKE = "keep_screen_awake"
    private const val KEY_OLED_DIM_MODE = "oled_dim_mode"
    private const val KEY_HW_VOLUME_KEYS = "hw_volume_keys"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect"
    private const val KEY_NOTIFICATION_BAR = "notification_bar_enabled"
    private const val KEY_COMPACT_GRID = "compact_key_grid"

    fun getLanguageCode(context: Context): String =
        prefs(context).getString(KEY_LANGUAGE, "system") ?: "system"

    fun setLanguageCode(context: Context, code: String) {
        prefs(context).edit { putString(KEY_LANGUAGE, code) }
    }

    fun getActiveRemoteId(context: Context): Long =
        prefs(context).getLong(KEY_ACTIVE_REMOTE_ID, -1L)

    fun setActiveRemoteId(context: Context, remoteId: Long) {
        prefs(context).edit { putLong(KEY_ACTIVE_REMOTE_ID, remoteId) }
    }

    fun isKeepScreenAwake(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEP_SCREEN_AWAKE, true)

    fun setKeepScreenAwake(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_KEEP_SCREEN_AWAKE, enabled) }
    }

    fun isOledDimMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OLED_DIM_MODE, false)

    fun setOledDimMode(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_OLED_DIM_MODE, enabled) }
    }

    fun isHardwareVolumeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HW_VOLUME_KEYS, true)

    fun setHardwareVolumeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_HW_VOLUME_KEYS, enabled) }
    }

    fun isAutoReconnect(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_RECONNECT, true)

    fun setAutoReconnect(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_AUTO_RECONNECT, enabled) }
    }

    fun isNotificationBarEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATION_BAR, false)

    fun setNotificationBarEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_NOTIFICATION_BAR, enabled) }
    }

    fun isCompactGrid(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COMPACT_GRID, false)

    fun setCompactGrid(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_COMPACT_GRID, enabled) }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
