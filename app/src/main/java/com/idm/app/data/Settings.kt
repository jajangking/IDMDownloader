package com.idm.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val segments: Int = 4,
    val maxConcurrent: Int = 3,
    val wifiOnly: Boolean = false,
    /** HTTP tidak terenkripsi; hanya diizinkan setelah pengguna mengaktifkannya secara eksplisit. */
    val allowHttp: Boolean = false
)

class Settings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("idm_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    val current: AppSettings get() = _state.value

    private fun load(): AppSettings = AppSettings(
        segments = prefs.getInt(KEY_SEGMENTS, 4).coerceIn(1, 16),
        maxConcurrent = prefs.getInt(KEY_CONCURRENT, 3).coerceIn(1, 6),
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false),
        allowHttp = prefs.getBoolean(KEY_ALLOW_HTTP, false)
    )

    fun setSegments(value: Int) = save(KEY_SEGMENTS, value.coerceIn(1, 16))

    fun setMaxConcurrent(value: Int) = save(KEY_CONCURRENT, value.coerceIn(1, 6))

    fun setWifiOnly(value: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()
        publish()
    }

    fun setAllowHttp(value: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_HTTP, value).apply()
        publish()
    }

    private fun save(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
        publish()
    }

    private fun publish() {
        _state.value = load()
    }

    private companion object {
        const val KEY_SEGMENTS = "segments"
        const val KEY_CONCURRENT = "concurrent"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_ALLOW_HTTP = "allow_http"
    }
}
