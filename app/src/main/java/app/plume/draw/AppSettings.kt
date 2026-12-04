package app.plume.draw

import app.plume.draw.engine.SignatureStamp
import android.content.Context
import android.content.SharedPreferences
import android.hardware.input.InputManager
import android.view.InputDevice
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import kotlin.math.pow

enum class ColorPickerStyle(val labelRes: Int) {
    SQUARE(R.string.picker_square), TRIANGLE(R.string.picker_triangle)
}

/** What the S Pen side button does. */
enum class PenButtonAction(val labelRes: Int, val descRes: Int) {
    TOGGLE_ERASER(R.string.pen_btn_toggle_eraser, R.string.pen_btn_toggle_eraser_desc),
    HOLD_ERASER(R.string.pen_btn_hold_eraser, R.string.pen_btn_hold_eraser_desc),
    HOLD_EYEDROPPER(R.string.pen_btn_hold_eyedropper, R.string.pen_btn_hold_eyedropper_desc),
    UNDO(R.string.pen_btn_undo, R.string.pen_btn_undo_desc),
    NONE(R.string.pen_btn_none, R.string.pen_btn_none_desc),
}

/** Pressure response presets; CUSTOM uses [AppSettings.pressureGamma]. */
enum class PressureCurve(val labelRes: Int, val gamma: Float) {
    SOFT(R.string.curve_soft, 0.6f), NORMAL(R.string.curve_normal, 1f), FIRM(R.string.curve_firm, 1.6f), CUSTOM(R.string.curve_custom, 1f)
}

/** How many works hang on the atelier wall. */
const val ATELIER_WALL = 6

/**
 * Season shown outside the atelier window. FIXED = spring afternoon by day and a warm
 * summer night in dark mode; AUTO follows the date and the hemisphere of the time zone.
 */
enum class AtelierSeasonMode(val labelRes: Int) {
    FIXED(R.string.season_fixed), AUTO(R.string.season_auto),
    SPRING(R.string.season_spring), SUMMER(R.string.season_summer), AUTUMN(R.string.season_autumn), WINTER(R.string.season_winter),
}

/** Which scene the home screen shows. */
enum class HomeScene(val labelRes: Int, val descRes: Int) {
    CLASSIC(R.string.home_classic, R.string.home_classic_desc),
    STUDIO(R.string.home_studio, R.string.home_studio_desc),
}

/** A language the app is translated into. Names are shown in their own language. */
data class AppLanguage(val tag: String, val nativeName: String)

/**
 * App-wide preferences. Each value is Compose state, so the UI updates at once,
 * and is written to SharedPreferences so it survives restarts and new artworks.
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

    var colorPickerStyle by mutableStateOf(ColorPickerStyle.TRIANGLE); private set
    /** Fingers never draw; they only pan, zoom and use the buttons. */
    var stylusOnly by mutableStateOf(false); private set
    /** Ignores large contacts (a resting hand) and touches right after the pen was near the screen. */
    var palmRejection by mutableStateOf(true); private set
    var leftHanded by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set
    var penButton by mutableStateOf(PenButtonAction.TOGGLE_ERASER); private set
    var pressureCurve by mutableStateOf(PressureCurve.NORMAL); private set
    var pressureGamma by mutableFloatStateOf(1f); private set
    /** Holding still on the canvas picks a color. */
    var holdEyedropper by mutableStateOf(true); private set
    /** Holding still at the end of a stroke turns it into a clean line, circle or ellipse. */
    var holdShape by mutableStateOf(true); private set
    var recordTimelapse by mutableStateOf(true); private set
    var gestureTipsShown by mutableStateOf(false); private set
    /** Blocks screenshots, screen recording and the recent-apps preview (off by default). */
    var blockScreenshots by mutableStateOf(false); private set
    var seasonMode by mutableStateOf(AtelierSeasonMode.FIXED); private set
    var homeScene by mutableStateOf(HomeScene.CLASSIC); private set
    /** Put the signature on exported and shared images (the user places it each time). */
    var signOnExport by mutableStateOf(false); private set
    /** Where the signature went last time, offered again next time. */
    var signStamp by mutableStateOf(SignatureStamp(0.84f, 0.9f, 0.22f)); private set
    /** Turn the light paper of a photographed signature into transparency when importing it. */
    var signClearLight by mutableStateOf(true); private set
    /** Changes whenever the signature image changes, so its previews refresh. */
    var signVersion by mutableStateOf(0); private set
    /** Small labels in the atelier saying what each thing opens. */
    var studioHints by mutableStateOf(true); private set
    /** Composite the layers on the graphics chip (GPU). Off: the original CPU path. */
    var gpuRendering by mutableStateOf(true); private set
    /** Works chosen to hang in the atelier (project ids, at most [ATELIER_WALL]); empty spots show the latest works. */
    var atelierPicks by mutableStateOf<List<String>>(emptyList()); private set
    /** True once the S Pen setting was chosen by the user or set automatically. */
    private var stylusDecided = false

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        colorPickerStyle = enumPref("picker", ColorPickerStyle.TRIANGLE)
        palmRejection = prefs.getBoolean("palmRejection", true)
        leftHanded = prefs.getBoolean("leftHanded", false)
        haptics = prefs.getBoolean("haptics", true)
        penButton = enumPref("penButton", PenButtonAction.TOGGLE_ERASER)
        pressureCurve = enumPref("pressureCurve", PressureCurve.NORMAL)
        pressureGamma = prefs.getFloat("pressureGamma", 1f)
        holdEyedropper = prefs.getBoolean("holdEyedropper", true)
        holdShape = prefs.getBoolean("holdShape", true)
        recordTimelapse = prefs.getBoolean("recordTimelapse", true)
        gestureTipsShown = prefs.getBoolean("gestureTipsShown", false)
        blockScreenshots = prefs.getBoolean("blockScreenshots", false)
        seasonMode = enumPref("seasonMode", AtelierSeasonMode.FIXED)
        studioHints = prefs.getBoolean("studioHints", true)
        gpuRendering = prefs.getBoolean("gpuRendering", true)
        homeScene = enumPref("homeScene", HomeScene.CLASSIC)
        signOnExport = prefs.getBoolean("signOnExport", false)
        signClearLight = prefs.getBoolean("signClearLight", true)
        signStamp = SignatureStamp(
            prefs.getFloat("signX", 0.84f).coerceIn(0f, 1f),
            prefs.getFloat("signY", 0.9f).coerceIn(0f, 1f),
            prefs.getFloat("signW", 0.22f).coerceIn(0.03f, 1f),
        )
        atelierPicks = (prefs.getString("atelierPicks", "") ?: "").split(',')
            .filter { it.matches(Regex("[A-Za-z0-9-]{1,64}")) }.distinct().take(ATELIER_WALL)
        stylusDecided = prefs.contains("stylusOnly")
        // On devices with a built-in pen (like the S Pen), only the pen draws by default.
        stylusOnly = if (stylusDecided) prefs.getBoolean("stylusOnly", false) else deviceHasStylus(context)
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        runCatching { enumValueOf<T>(prefs.getString(key, null) ?: "") }.getOrDefault(default)

    private fun deviceHasStylus(context: Context): Boolean {
        val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return false
        return im.inputDeviceIds.any { id ->
            im.getInputDevice(id)?.supportsSource(InputDevice.SOURCE_STYLUS) == true
        }
    }

    /**
     * Called the first time a pen touches the screen on a device that was not detected
     * as having one. Returns true when "S Pen only" was turned on automatically.
     */
    fun onStylusSeen(): Boolean {
        if (stylusDecided || stylusOnly) return false
        updateStylusOnly(true)
        return true
    }

    /** Applies the pressure curve to raw pen pressure (0..1). */
    fun curvedPressure(p: Float): Float {
        val g = if (pressureCurve == PressureCurve.CUSTOM) pressureGamma else pressureCurve.gamma
        return p.coerceIn(0f, 1f).pow(g)
    }

    fun updateColorPickerStyle(v: ColorPickerStyle) { colorPickerStyle = v; prefs.edit().putString("picker", v.name).apply() }
    fun updateStylusOnly(v: Boolean) { stylusOnly = v; stylusDecided = true; prefs.edit().putBoolean("stylusOnly", v).apply() }
    fun updatePalmRejection(v: Boolean) { palmRejection = v; prefs.edit().putBoolean("palmRejection", v).apply() }
    fun updateLeftHanded(v: Boolean) { leftHanded = v; prefs.edit().putBoolean("leftHanded", v).apply() }
    fun updateHaptics(v: Boolean) { haptics = v; prefs.edit().putBoolean("haptics", v).apply() }
    fun updatePenButton(v: PenButtonAction) { penButton = v; prefs.edit().putString("penButton", v.name).apply() }
    fun updatePressureCurve(v: PressureCurve) { pressureCurve = v; prefs.edit().putString("pressureCurve", v.name).apply() }
    fun updatePressureGamma(v: Float) { pressureGamma = v; prefs.edit().putFloat("pressureGamma", v).apply() }
    fun updateHoldEyedropper(v: Boolean) { holdEyedropper = v; prefs.edit().putBoolean("holdEyedropper", v).apply() }
    fun updateHoldShape(v: Boolean) { holdShape = v; prefs.edit().putBoolean("holdShape", v).apply() }
    fun updateRecordTimelapse(v: Boolean) { recordTimelapse = v; prefs.edit().putBoolean("recordTimelapse", v).apply() }
    /**
     * True when the last launch did not get far (the app closed by itself soon after opening).
     * The home screen then starts in a simpler form, so a problem there cannot repeat on every launch.
     */
    var safeStart = false
        private set

    fun beginLaunch() {
        safeStart = !prefs.getBoolean("lastLaunchOk", true)
        prefs.edit().putBoolean("lastLaunchOk", false).commit()
    }

    fun launchSucceeded() {
        if (!prefs.getBoolean("lastLaunchOk", true)) prefs.edit().putBoolean("lastLaunchOk", true).apply()
    }

    /** Hangs a work in the atelier or takes it down. False when the wall is already full. */
    fun toggleAtelierPick(id: String): Boolean {
        val next = when {
            id in atelierPicks -> atelierPicks - id
            atelierPicks.size >= ATELIER_WALL -> return false
            else -> atelierPicks + id
        }
        atelierPicks = next
        prefs.edit().putString("atelierPicks", next.joinToString(",")).apply()
        return true
    }

    /** Forgets a deleted work. */
    fun forgetAtelierPick(id: String) {
        if (id !in atelierPicks) return
        atelierPicks = atelierPicks - id
        prefs.edit().putString("atelierPicks", atelierPicks.joinToString(",")).apply()
    }

    fun updateSignOnExport(v: Boolean) { signOnExport = v; prefs.edit().putBoolean("signOnExport", v).apply() }
    fun updateSignClearLight(v: Boolean) { signClearLight = v; prefs.edit().putBoolean("signClearLight", v).apply() }
    fun updateSignStamp(v: SignatureStamp) {
        signStamp = v
        prefs.edit().putFloat("signX", v.x).putFloat("signY", v.y).putFloat("signW", v.width).apply()
    }
    fun signatureChanged() { signVersion++ }
    fun updateHomeScene(v: HomeScene) { homeScene = v; prefs.edit().putString("homeScene", v.name).apply() }
    fun updateGpuRendering(v: Boolean) { gpuRendering = v; prefs.edit().putBoolean("gpuRendering", v).apply() }
    fun updateStudioHints(v: Boolean) { studioHints = v; prefs.edit().putBoolean("studioHints", v).apply() }
    fun updateSeasonMode(v: AtelierSeasonMode) { seasonMode = v; prefs.edit().putString("seasonMode", v.name).apply() }
    fun updateBlockScreenshots(v: Boolean) { blockScreenshots = v; prefs.edit().putBoolean("blockScreenshots", v).apply() }
    fun updateGestureTipsShown(v: Boolean) { gestureTipsShown = v; prefs.edit().putBoolean("gestureTipsShown", v).apply() }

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
