package app.plume.draw

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat

enum class ColorPickerStyle(val labelRes: Int) {
    SQUARE(R.string.picker_square), TRIANGLE(R.string.picker_triangle)
}

/** A language the app is translated into. Names are shown in their own language. */
data class AppLanguage(val tag: String, val nativeName: String)

/**
 * App-wide preferences. Each value is Compose state, so the UI updates at once,
 * and is written to SharedPreferences so it survives restarts.
 * None of these change system settings.
 */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    val languages = listOf(
        AppLanguage("en", "English"),
        AppLanguage("pt-BR", "Português (Brasil)"),
        AppLanguage("es", "Español"),
        AppLanguage("fr", "Français"),
        AppLanguage("de", "Deutsch"),
        AppLanguage("it", "Italiano"),
        AppLanguage("ja", "日本語"),
        AppLanguage("zh-CN", "简体中文"),
    )

    var colorPickerStyle by mutableStateOf(ColorPickerStyle.SQUARE)
        private set
    /** Fingers never draw; they only pan, zoom and use the buttons. */
    var stylusOnly by mutableStateOf(false)
        private set
    /** Ignores large contacts (a resting hand) and touches right after the pen was near the screen. */
    var palmRejection by mutableStateOf(true)
        private set
    var leftHanded by mutableStateOf(false)
        private set
    var haptics by mutableStateOf(true)
        private set
    /** Set once a stylus has been used, so the app can suggest "S Pen only" a single time. */
    var stylusHintShown by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        colorPickerStyle = runCatching { ColorPickerStyle.valueOf(prefs.getString("picker", null) ?: "") }
            .getOrDefault(ColorPickerStyle.SQUARE)
        stylusOnly = prefs.getBoolean("stylusOnly", false)
        palmRejection = prefs.getBoolean("palmRejection", true)
        leftHanded = prefs.getBoolean("leftHanded", false)
        haptics = prefs.getBoolean("haptics", true)
        stylusHintShown = prefs.getBoolean("stylusHintShown", false)
    }

    fun updateColorPickerStyle(v: ColorPickerStyle) { colorPickerStyle = v; prefs.edit().putString("picker", v.name).apply() }
    fun updateStylusOnly(v: Boolean) { stylusOnly = v; prefs.edit().putBoolean("stylusOnly", v).apply() }
    fun updatePalmRejection(v: Boolean) { palmRejection = v; prefs.edit().putBoolean("palmRejection", v).apply() }
    fun updateLeftHanded(v: Boolean) { leftHanded = v; prefs.edit().putBoolean("leftHanded", v).apply() }
    fun updateHaptics(v: Boolean) { haptics = v; prefs.edit().putBoolean("haptics", v).apply() }
    fun markStylusHintShown() { stylusHintShown = true; prefs.edit().putBoolean("stylusHintShown", true).apply() }

    /** Empty string = follow the system language. */
    fun currentLanguageTag(): String {
        val list = AppCompatDelegate.getApplicationLocales()
        return if (list.isEmpty) "" else list[0]?.toLanguageTag() ?: ""
    }

    /**
     * Uses Android's per-app language API. On Android 13+ the choice also shows in
     * System settings › Apps › Plume › Language, and can be changed there.
     */
    fun setLanguage(tag: String) {
        val locales = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
