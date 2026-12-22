package {{PACKAGE_NAME}}.utils

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists the user's theme preference ("SYSTEM", "LIGHT", "DARK") in SharedPreferences
 * and exposes it as a reactive StateFlow for live Compose theme switching.
 */
object ThemeManager {

    const val MODE_SYSTEM = "SYSTEM"
    const val MODE_LIGHT = "LIGHT"
    const val MODE_DARK = "DARK"

    val ALL_MODES: List<String> = listOf(MODE_SYSTEM, MODE_LIGHT, MODE_DARK)

    private const val PREFS_NAME = "app_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    private val _themeMode = MutableStateFlow(MODE_SYSTEM)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getString(KEY_THEME_MODE, MODE_SYSTEM)
            _themeMode.value = normalizeMode(saved)
            initialized = true
        }
    }

    fun getThemeMode(context: Context): String {
        init(context)
        return _themeMode.value
    }

    fun setThemeMode(context: Context, mode: String) {
        val normalized = normalizeMode(mode)
        _themeMode.value = normalized
        initialized = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, normalized)
            .apply()
    }

    fun isDarkTheme(mode: String, systemInDarkTheme: Boolean): Boolean {
        return when (normalizeMode(mode)) {
            MODE_LIGHT -> false
            MODE_DARK -> true
            else -> systemInDarkTheme
        }
    }

    fun labelForMode(mode: String): String {
        return when (normalizeMode(mode)) {
            MODE_LIGHT -> "Light"
            MODE_DARK -> "Dark"
            else -> "System"
        }
    }

    private fun normalizeMode(raw: String?): String {
        return when (raw?.trim()?.uppercase()) {
            MODE_LIGHT -> MODE_LIGHT
            MODE_DARK -> MODE_DARK
            else -> MODE_SYSTEM
        }
    }
}
