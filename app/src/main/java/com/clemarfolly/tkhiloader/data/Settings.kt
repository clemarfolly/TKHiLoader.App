package com.clemarfolly.tkhiloader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LoaderMode { TK85_NATIVE, HILOAD_48K }

data class PlayerSettings(
    val mode: LoaderMode = LoaderMode.TK85_NATIVE,
    val invertPolarity: Boolean = false,
    val silenceMs: Int = 1000,
    val showAllFiles: Boolean = false,
    val uploadPort: Int = 8080,
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<PlayerSettings> = _settings.asStateFlow()

    private fun read() = PlayerSettings(
        mode = runCatching { LoaderMode.valueOf(prefs.getString("mode", null)!!) }.getOrDefault(LoaderMode.TK85_NATIVE),
        invertPolarity = prefs.getBoolean("invert", false),
        silenceMs = prefs.getInt("silenceMs", 1000),
        showAllFiles = prefs.getBoolean("showAll", false),
        uploadPort = prefs.getInt("uploadPort", 8080),
    )

    fun update(transform: (PlayerSettings) -> PlayerSettings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putString("mode", s.mode.name)
            .putBoolean("invert", s.invertPolarity)
            .putInt("silenceMs", s.silenceMs)
            .putBoolean("showAll", s.showAllFiles)
            .putInt("uploadPort", s.uploadPort)
            .apply()
        _settings.value = s
    }
}
