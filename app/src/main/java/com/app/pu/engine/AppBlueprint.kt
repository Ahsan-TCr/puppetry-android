package com.app.pu.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class QuickActionConfig(
    val label: String,
    val icon: String = "OpenInNew",
    val url: String = "",
    val internalRoute: String = ""
)

data class ScreenTabConfig(
    val title: String,
    val iconName: String = "Home",
    val mode: String = "DASHBOARD",
    val url: String = "",
    val dataUrl: String = ""
)

/**
 * Immutable snapshot of the complete dynamic app blueprint.
 * Initialized from build-time {{PLACEHOLDERS}} with safe defaults and merged
 * with any live runtime overrides saved by the in-app Owner Studio.
 */
data class BlueprintState(
    // Layout & Geometry
    val listLayoutMode: String = "LIST",
    val buttonStyle: String = "ROUNDED",
    val cardCornerDp: Int = 18,
    val cardElevationDp: Int = 2,
    val contentDensity: String = "COMFORTABLE",
    val uiSkin: String = "SOFT_ELEVATED",

    // Widget Visibility Matrix
    val showHeaderBanner: Boolean = true,
    val showCategoryChips: Boolean = true,
    val showSearchBar: Boolean = true,
    val showItemImages: Boolean = true,
    val showShareButton: Boolean = true,
    val showCopyButton: Boolean = true,
    val showFavoriteButton: Boolean = true,
    val showFabAddButton: Boolean = true,

    // Home Section Blocks & Navigation
    val homeBlocksOrder: String = "BANNER,QUICK_ACTIONS,SEARCH,CATEGORIES,FEATURED_CAROUSEL,MAIN_CONTENT,PROMO_BANNER",
    val quickActionsJson: String = "",
    val navStyle: String = "BOTTOM_BAR",
    val pageTransition: String = "FADE_SCALE",
    val screensConfigJson: String = "",

    // Custom Labels & Commercial Slots
    val emptyStateTitle: String = "Nothing Here Yet",
    val emptyStateSubtitle: String = "Tap + to add your first item or check back later.",
    val primaryActionText: String = "Open",
    val promoBannerImage: String = "",
    val promoBannerLink: String = "",

    // Per-Mode Behavioral Parameters
    val brightnessGestureSide: String = "LEFT",
    val volumeGestureSide: String = "RIGHT",
    val doubleTapSeekSec: Int = 10,
    val enableSpeedControl: Boolean = true,
    val autoPlayNext: Boolean = true,
    val loopPlayback: Boolean = false,
    val enableAdBlocker: Boolean = true,
    val enablePullRefresh: Boolean = true,
    val showWebControls: Boolean = true,
    val enableDesktopMode: Boolean = false,
    val quizTimerSeconds: Int = 20,
    val shuffleQuestions: Boolean = true,
    val showExplanationAfterAnswer: Boolean = true,
    val enableHapticsSound: Boolean = true,
    val currencySymbol: String = "Rs",
    val orderMessageTemplate: String = "Hello! I would like to order:",
    val defaultTasbeehTarget: Int = 33,
    val dailyWaterGoalMl: Int = 2500,

    // Security & Owner Admin
    val appLockPin: String = "",
    val ownerAdminPin: String = "1234",
    val remoteConfigUrl: String = "",

    // White-Label Brand & Tab Labels (unified with legacy AppFeatureConfig)
    val headerStyle: String = "COMPACT_LOGO",
    val fontStyle: String = "MODERN_SANS",
    val iconBgHex: String = "#6750A4",
    val brandTagline: String = "",
    val developerName: String = "App Studio",
    val socialUrl: String = "",
    val contactEmail: String = "",
    val privacyUrl: String = "",
    val customHomeTab: String = "Home",
    val customExtraTab: String = "",
    val customSettingsTab: String = "Settings",
    val gridColumns: Int = 2,
    val allowUserAddItems: Boolean = true,

    // Live Owner Studio Overrides & Onboarding
    val primaryColorHex: String = "#6750A4",
    val accentColorHex: String = "#625B71",
    val appTagline: String = "",
    val whatsappNumber: String = "",
    val customAdminPin: String = "1234",
    val enableOnboarding: Boolean = true,

    // Extensible V4.0 Per-Mode Extras JSON
    val modeExtrasJson: String = ""
) {
    /** Safely reads a string value from [modeExtrasJson], returning [default] if missing or blank. */
    fun extraString(key: String, default: String = ""): String {
        val obj = parseExtrasObject() ?: return default
        if (!obj.has(key) || obj.isNull(key)) return default
        val raw = obj.opt(key)?.toString()?.trim().orEmpty()
        return if (raw.isEmpty() || isUnreplacedToken(raw)) default else raw
    }

    /** Safely reads an integer value from [modeExtrasJson], returning [default] if missing or invalid. */
    fun extraInt(key: String, default: Int = 0): Int {
        val obj = parseExtrasObject() ?: return default
        if (!obj.has(key) || obj.isNull(key)) return default
        val value = obj.opt(key) ?: return default
        return when (value) {
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull() ?: value.trim().toDoubleOrNull()?.toInt() ?: default
            else -> default
        }
    }

    /** Safely reads a boolean value from [modeExtrasJson], returning [default] if missing or invalid. */
    fun extraBool(key: String, default: Boolean = false): Boolean {
        val obj = parseExtrasObject() ?: return default
        if (!obj.has(key) || obj.isNull(key)) return default
        val value = obj.opt(key) ?: return default
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> when (value.trim().lowercase(Locale.ROOT)) {
                "true", "1", "yes", "on" -> true
                "false", "0", "no", "off" -> false
                else -> default
            }
            else -> default
        }
    }

    /** Returns a copy of this blueprint with [key] updated in [modeExtrasJson]. */
    fun withExtra(key: String, value: Any): BlueprintState {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return this
        val obj = parseExtrasObject() ?: JSONObject()
        when (value) {
            is Boolean -> obj.put(cleanKey, value)
            is Int -> obj.put(cleanKey, value)
            is Long -> obj.put(cleanKey, value)
            is Double -> obj.put(cleanKey, value)
            is Float -> obj.put(cleanKey, value.toDouble())
            else -> obj.put(cleanKey, value.toString())
        }
        return copy(modeExtrasJson = obj.toString())
    }

    private fun parseExtrasObject(): JSONObject? {
        val trimmed = modeExtrasJson.trim()
        if (trimmed.isEmpty() || isUnreplacedToken(trimmed)) return null
        return runCatching { JSONObject(trimmed) }.getOrNull()
    }
    /** Returns ordered, normalized home composer block tokens. */
    fun parsedHomeBlocks(): List<String> {
        val rawTokens = homeBlocksOrder.split(',')
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
        return rawTokens.ifEmpty {
            listOf(
                "BANNER",
                "QUICK_ACTIONS",
                "SEARCH",
                "CATEGORIES",
                "FEATURED_CAROUSEL",
                "MAIN_CONTENT",
                "PROMO_BANNER"
            )
        }
    }

    /** Returns valid 4-digit app launch PIN, or null if disabled/invalid. */
    fun validAppLockPinOrNull(): String? {
        val clean = appLockPin.trim()
        return clean.takeIf { it.length == 4 && it.all(Char::isDigit) }
    }

    /** Returns valid 4-digit owner studio PIN, defaulting safely to "1234". */
    fun validOwnerAdminPin(): String {
        val custom = customAdminPin.trim()
        if (custom.length == 4 && custom.all(Char::isDigit)) return custom
        val clean = ownerAdminPin.trim()
        return if (clean.length == 4 && clean.all(Char::isDigit)) clean else "1234"
    }

    /** Parses QUICK_ACTIONS_JSON safely into typed shortcuts. */
    fun parsedQuickActions(): List<QuickActionConfig> {
        val trimmed = quickActionsJson.trim()
        if (trimmed.isEmpty() || isUnreplacedToken(trimmed)) return emptyList()
        val array = runCatching {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("actions")
        }.getOrNull() ?: return emptyList()

        val result = mutableListOf<QuickActionConfig>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val label = o.optString("label").ifBlank { o.optString("title") }.trim()
            if (label.isEmpty()) continue
            result.add(
                QuickActionConfig(
                    label = label,
                    icon = o.optString("icon").trim().ifBlank { "OpenInNew" },
                    url = o.optString("url").trim(),
                    internalRoute = o.optString("route").ifBlank { o.optString("internalRoute") }.trim()
                )
            )
        }
        return result
    }

    /** Parses SCREENS_CONFIG_JSON safely into 1..5 custom tab definitions. */
    fun parsedScreenTabs(): List<ScreenTabConfig> {
        val trimmed = screensConfigJson.trim()
        if (trimmed.isEmpty() || isUnreplacedToken(trimmed)) return emptyList()
        val array = runCatching {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("screens")
        }.getOrNull() ?: return emptyList()

        val result = mutableListOf<ScreenTabConfig>()
        for (i in 0 until minOf(array.length(), 5)) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title").ifBlank { o.optString("label") }.trim()
            val mode = o.optString("mode").trim().uppercase(Locale.ROOT).ifBlank { "DASHBOARD" }
            if (title.isEmpty()) continue
            result.add(
                ScreenTabConfig(
                    title = title,
                    iconName = o.optString("icon").ifBlank { o.optString("iconName") }.trim().ifBlank { "Home" },
                    mode = mode,
                    url = o.optString("url").trim(),
                    dataUrl = o.optString("dataUrl").ifBlank { o.optString("data_url") }.trim()
                )
            )
        }
        return result
    }

    fun effectiveGridColumns(): Int = when (listLayoutMode.uppercase(Locale.ROOT)) {
        "GRID_3" -> 3
        "GRID_2" -> 2
        "LIST" -> 1
        else -> gridColumns.coerceIn(1, 3)
    }
}

/**
 * Centralized reactive Dynamic Blueprint state holder.
 * Reads all build-time {{PLACEHOLDERS}} with safe fallbacks and layers live
 * SharedPreferences overrides on top so Owner Studio changes apply instantly.
 */
object AppBlueprint {

    private const val PREFS_NAME = "supino_blueprint_prefs"
    private const val KEY_OVERRIDES_JSON = "blueprint_overrides_json"

    private const val DEFAULT_HOME_BLOCKS =
        "BANNER,QUICK_ACTIONS,SEARCH,CATEGORIES,FEATURED_CAROUSEL,MAIN_CONTENT,PROMO_BANNER"

    // Raw triple-quoted strings safely hold injected double-quoted JSON payloads.
    private val RAW_QUICK_ACTIONS_JSON: String = """[]"""
    private val RAW_SCREENS_CONFIG_JSON: String = """[{\"title\":\"PDF Reader\",\"iconName\":\"explore\",\"mode\":\"PDF_READER\",\"url\":\"\",\"dataUrl\":\"\"}]"""
    private val RAW_MODE_EXTRAS_JSON: String = """{\"app_language\":\"EN\",\"audio_allow_local\":\"true\",\"audio_repeat_mode\":\"ALL\",\"audio_shuffle_enabled\":\"true\",\"audio_sleep_timer_min\":\"0\",\"audio_visual_style\":\"WAVEFORM\",\"auto_night_mode\":\"false\",\"budget_alert_percent\":\"80\",\"budget_chart_style\":\"DONUT\",\"budget_csv_export\":\"true\",\"budget_monthly_limit\":\"50000\",\"calc_decimal_places\":\"2\",\"calc_enabled_tabs\":\"STANDARD,BMI,AGE,LOAN\",\"countdown_show_seconds\":\"true\",\"countdown_style\":\"FLIP\",\"custom_form_fields\":\"\",\"dashboard_contact_fab\":\"false\",\"dashboard_show_notes\":\"true\",\"dashboard_show_stats\":\"true\",\"enable_assist_fab\":\"false\",\"flashcard_auto_flip_sec\":\"0\",\"flashcard_tts_pronounce\":\"true\",\"free_delivery_threshold\":\"0\",\"gallery_allow_download\":\"true\",\"gallery_allow_wallpaper\":\"true\",\"gallery_layout\":\"MASONRY\",\"gallery_pinch_zoom\":\"true\",\"gallery_watermark_text\":\"\",\"habit_glass_size_ml\":\"250\",\"habit_show_chart\":\"true\",\"islamic_hijri_banner\":\"true\",\"islamic_show_azkar\":\"true\",\"islamic_show_qibla\":\"true\",\"islamic_tasbeeh_sound\":\"true\",\"keep_screen_awake\":\"false\",\"news_font_size_sp\":\"16\",\"news_layout\":\"MAGAZINE\",\"news_read_time_badge\":\"true\",\"news_tts_enabled\":\"true\",\"pdf_footer_text\":\"\",\"pdf_night_mode\":\"false\",\"pdf_scroll_mode\":\"VERTICAL\",\"pinned_mini_widget\":\"NONE\",\"poll_options_csv\":\"\",\"poll_question\":\"\",\"qr_auto_copy\":\"false\",\"qr_bg_color\":\"#FFFFFF\",\"qr_dot_style\":\"ROUNDED\",\"qr_fg_color\":\"#1A1C1E\",\"quiz_lives_count\":\"3\",\"quiz_passing_percent\":\"60\",\"quiz_shuffle_options\":\"true\",\"quote_card_style\":\"MINIMAL\",\"quote_save_as_image\":\"true\",\"quote_tts_enabled\":\"true\",\"recipe_default_servings\":\"2\",\"recipe_servings_scaler\":\"true\",\"recipe_voice_steps\":\"true\",\"scanner_default_filter\":\"ORIGINAL\",\"store_checkout_mode\":\"WHATSAPP\",\"store_delivery_fee\":\"0\",\"store_layout\":\"GRID\",\"store_min_order\":\"0\",\"store_show_discount\":\"true\",\"streak_celebration_days\":\"7\",\"tap_animation\":\"RIPPLE\",\"theme_preset\":\"MIDNIGHT_GOLD\",\"vault_auto_lock_sec\":\"60\",\"vault_gen_length\":\"16\",\"vault_pin_length\":\"4\",\"video_allow_local\":\"true\",\"video_layout\":\"FEED\",\"video_lock_button\":\"true\",\"video_pinch_zoom\":\"true\",\"video_swipe_seek\":\"true\",\"web_chrome_style\":\"BROWSER\",\"web_custom_js\":\"\",\"web_dark_filter\":\"true\",\"web_enable_zoom\":\"true\",\"web_progress_style\":\"SPINNER\",\"welcome_popup_body\":\"\",\"welcome_popup_coupon\":\"\",\"welcome_popup_title\":\"\",\"workout_exercise_sec\":\"45\",\"workout_rest_sec\":\"15\"}"""

    private val buildDefaults: BlueprintState by lazy { loadBuildDefaults() }

    private val _state = MutableStateFlow(loadBuildDefaults())
    val stateFlow: StateFlow<BlueprintState> = _state.asStateFlow()

    val state: BlueprintState
        get() = _state.value

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val savedJson = prefs(context).getString(KEY_OVERRIDES_JSON, null)
            _state.value = if (!savedJson.isNullOrBlank()) {
                applyOverridesJson(buildDefaults, savedJson)
            } else {
                buildDefaults
            }
            initialized = true
        }
    }

    fun updateBlueprint(transform: (BlueprintState) -> BlueprintState) {
        val next = normalizeState(transform(_state.value))
        _state.value = next
        appContext?.let { ctx ->
            prefs(ctx).edit().putString(KEY_OVERRIDES_JSON, serializeToJson(next).toString()).apply()
        }
    }

    fun resetToBuildDefaults() {
        _state.value = buildDefaults
        appContext?.let { ctx ->
            prefs(ctx).edit().remove(KEY_OVERRIDES_JSON).apply()
        }
    }

    fun exportBlueprintJson(): String = serializeToJson(_state.value).toString(2)

    fun importBlueprintJson(rawJson: String): Boolean {
        val obj = runCatching { JSONObject(rawJson.trim()) }.getOrNull() ?: return false
        val merged = normalizeState(applyOverridesObject(buildDefaults, obj))
        _state.value = merged
        appContext?.let { ctx ->
            prefs(ctx).edit().putString(KEY_OVERRIDES_JSON, serializeToJson(merged).toString()).apply()
        }
        return true
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun loadBuildDefaults(): BlueprintState {
        val brightness = parseAllowed(
            raw = "RIGHT",
            allowed = setOf("LEFT", "RIGHT", "NONE"),
            default = "LEFT"
        )
        val rawVolume = parseAllowed(
            raw = "LEFT",
            allowed = setOf("LEFT", "RIGHT", "NONE"),
            default = "RIGHT"
        )
        val volume = if (rawVolume != "NONE" && rawVolume == brightness) "NONE" else rawVolume

        val appNameRaw = parseString("nPuppeet", default = "App")
        val rawDevName = parseString("Saemoid", default = "$appNameRaw Team")
        val devName = if (rawDevName.contains("{{") || rawDevName.contains("}}")) "App Studio" else rawDevName

        val listLayout = parseAllowed(
            raw = "GRID_3",
            allowed = setOf("LIST", "GRID_2", "GRID_3", "CAROUSEL"),
            default = "LIST"
        )
        val rawGridCols = parseIntClamped("3", min = 1, max = 3, default = 2)
        val rawShowFab = parseBoolean("true", default = true)
        val rawAllowAdd = parseBoolean("true", default = true)

        return normalizeState(
            BlueprintState(
                listLayoutMode = listLayout,
                buttonStyle = parseAllowed(
                    raw = "ROUNDED",
                    allowed = setOf("PILL", "ROUNDED", "SHARP"),
                    default = "ROUNDED"
                ),
                cardCornerDp = parseIntClamped("5", min = 0, max = 32, default = 18),
                cardElevationDp = parseIntClamped("4", min = 0, max = 12, default = 2),
                contentDensity = parseAllowed(
                    raw = "COMPACT",
                    allowed = setOf("COMPACT", "COMFORTABLE", "SPACIOUS"),
                    default = "COMFORTABLE"
                ),
                uiSkin = parseAllowed(
                    raw = "CLEAN_FLAT",
                    allowed = setOf("SOFT_ELEVATED", "CLEAN_FLAT", "GLASS_MODERN", "BOLD_CONTRAST"),
                    default = "SOFT_ELEVATED"
                ),

                showHeaderBanner = parseBoolean("true", default = true),
                showCategoryChips = parseBoolean("true", default = true),
                showSearchBar = parseBoolean("true", default = true),
                showItemImages = parseBoolean("true", default = true),
                showShareButton = parseBoolean("true", default = true),
                showCopyButton = parseBoolean("true", default = true),
                showFavoriteButton = parseBoolean("true", default = true),
                showFabAddButton = rawShowFab && rawAllowAdd,

                homeBlocksOrder = parseString("BANNER,SEARCH,CATEGORIES,FEATURED_CAROUSEL,MAIN_CONTENT,PROMO_BANNER", default = DEFAULT_HOME_BLOCKS),
                quickActionsJson = parseOptionalRaw(RAW_QUICK_ACTIONS_JSON),
                navStyle = parseAllowed(
                    raw = "SIDE_DRAWER",
                    allowed = setOf("FLOATING_PILL", "BOTTOM_BAR", "SIDE_DRAWER", "SINGLE_SCREEN"),
                    default = "BOTTOM_BAR"
                ),
                pageTransition = parseAllowed(
                    raw = "SLIDE_HORIZONTAL",
                    allowed = setOf("SLIDE_HORIZONTAL", "FADE_SCALE", "INSTANT"),
                    default = "FADE_SCALE"
                ),
                screensConfigJson = parseOptionalRaw(RAW_SCREENS_CONFIG_JSON),

                emptyStateTitle = parseString("Nothing Here Yet", default = "Nothing Here Yet"),
                emptyStateSubtitle = parseString(
                    "Tap + to add your first item",
                    default = "Tap + to add your first item or check back later."
                ),
                primaryActionText = parseString("Open", default = "Open"),
                promoBannerImage = parseOptionalRaw(""),
                promoBannerLink = parseOptionalRaw(""),

                brightnessGestureSide = brightness,
                volumeGestureSide = volume,
                doubleTapSeekSec = parseIntAllowed("15", setOf(0, 5, 10, 15), default = 10),
                enableSpeedControl = parseBoolean("true", default = true),
                autoPlayNext = parseBoolean("true", default = true),
                loopPlayback = parseBoolean("false", default = false),
                enableAdBlocker = parseBoolean("true", default = true),
                enablePullRefresh = parseBoolean("true", default = true),
                showWebControls = parseBoolean("true", default = true),
                enableDesktopMode = parseBoolean("true", default = false),
                quizTimerSeconds = parseIntAllowed("20", setOf(0, 15, 30, 60), default = 20),
                shuffleQuestions = parseBoolean("true", default = true),
                showExplanationAfterAnswer = parseBoolean("true", default = true),
                enableHapticsSound = parseBoolean("true", default = true),
                currencySymbol = parseString("Rs", default = "Rs"),
                orderMessageTemplate = parseString(
                    "Hello! I would like to order:",
                    default = "Hello! I would like to order:"
                ),
                defaultTasbeehTarget = parseIntClamped("33", min = 1, max = 10000, default = 33),
                dailyWaterGoalMl = parseIntClamped("2500", min = 250, max = 10000, default = 2500),

                appLockPin = parsePinOrEmpty(""),
                ownerAdminPin = parsePinOrDefault("1234", default = "1234"),
                remoteConfigUrl = parseOptionalUrl(""),

                headerStyle = parseAllowed(
                    raw = "COMPACT_LOGO",
                    allowed = setOf("COMPACT_LOGO", "HERO_GREETING", "CENTER_MINIMAL"),
                    default = "COMPACT_LOGO"
                ),
                fontStyle = parseAllowed(
                    raw = "EDITORIAL_SERIF",
                    allowed = setOf("MODERN_SANS", "EDITORIAL_SERIF", "TECH_MONO"),
                    default = "MODERN_SANS"
                ),
                iconBgHex = parseString("#FEF3C7", default = "#6750A4"),
                brandTagline = parseOptionalRaw("You can Upgrade"),
                developerName = devName,
                socialUrl = parseOptionalUrl("dejrdjsshsje.com"),
                contactEmail = parseOptionalRaw("sheo@gmaula.gom").takeIf { it.contains('@') }.orEmpty(),
                privacyUrl = parseOptionalUrl(""),
                customHomeTab = parseString("Webyd", default = "Home"),
                customExtraTab = parseOptionalRaw("Explore"),
                customSettingsTab = parseString("Settings", default = "Settings"),
                gridColumns = rawGridCols,
                allowUserAddItems = rawAllowAdd && rawShowFab,

                primaryColorHex = parseString("0xFF1E293B", default = "#6750A4"),
                accentColorHex = parseString("0xFFF59E0B", default = "#625B71"),
                appTagline = parseOptionalRaw("You can Upgrade"),
                whatsappNumber = parseOptionalRaw(""),
                customAdminPin = parsePinOrDefault("1234", default = "1234"),
                enableOnboarding = parseBoolean("true", default = true),
                modeExtrasJson = parseOptionalJsonObjectRaw(RAW_MODE_EXTRAS_JSON)
            )
        )
    }

    private fun normalizeState(s: BlueprintState): BlueprintState {
        val brightness = s.brightnessGestureSide.uppercase(Locale.ROOT)
            .let { if (it in setOf("LEFT", "RIGHT", "NONE")) it else "LEFT" }
        val volume = s.volumeGestureSide.uppercase(Locale.ROOT)
            .let { if (it in setOf("LEFT", "RIGHT", "NONE")) it else "RIGHT" }
            .let { if (it != "NONE" && it == brightness) "NONE" else it }

        return s.copy(
            listLayoutMode = s.listLayoutMode.uppercase(Locale.ROOT)
                .let { if (it in setOf("LIST", "GRID_2", "GRID_3", "CAROUSEL")) it else "LIST" },
            buttonStyle = s.buttonStyle.uppercase(Locale.ROOT)
                .let { if (it in setOf("PILL", "ROUNDED", "SHARP")) it else "ROUNDED" },
            cardCornerDp = s.cardCornerDp.coerceIn(0, 32),
            cardElevationDp = s.cardElevationDp.coerceIn(0, 12),
            contentDensity = s.contentDensity.uppercase(Locale.ROOT)
                .let { if (it in setOf("COMPACT", "COMFORTABLE", "SPACIOUS")) it else "COMFORTABLE" },
            uiSkin = s.uiSkin.uppercase(Locale.ROOT)
                .let { if (it in setOf("SOFT_ELEVATED", "CLEAN_FLAT", "GLASS_MODERN", "BOLD_CONTRAST")) it else "SOFT_ELEVATED" },
            navStyle = s.navStyle.uppercase(Locale.ROOT)
                .let { if (it in setOf("FLOATING_PILL", "BOTTOM_BAR", "SIDE_DRAWER", "SINGLE_SCREEN")) it else "BOTTOM_BAR" },
            pageTransition = s.pageTransition.uppercase(Locale.ROOT)
                .let { if (it in setOf("SLIDE_HORIZONTAL", "FADE_SCALE", "INSTANT")) it else "FADE_SCALE" },
            brightnessGestureSide = brightness,
            volumeGestureSide = volume,
            doubleTapSeekSec = s.doubleTapSeekSec.coerceIn(0, 60),
            quizTimerSeconds = s.quizTimerSeconds.coerceIn(0, 300),
            defaultTasbeehTarget = s.defaultTasbeehTarget.coerceIn(1, 10000),
            dailyWaterGoalMl = s.dailyWaterGoalMl.coerceIn(250, 10000),
            gridColumns = s.gridColumns.coerceIn(1, 3),
            ownerAdminPin = parsePinOrDefault(s.ownerAdminPin, default = "1234"),
            customAdminPin = parsePinOrDefault(s.customAdminPin, default = parsePinOrDefault(s.ownerAdminPin, default = "1234")),
            appLockPin = parsePinOrEmpty(s.appLockPin),
            brandTagline = s.appTagline.ifBlank { s.brandTagline },
            appTagline = s.appTagline.ifBlank { s.brandTagline },
            modeExtrasJson = parseOptionalJsonObjectRaw(s.modeExtrasJson)
        )
    }

    private fun serializeToJson(s: BlueprintState): JSONObject = JSONObject().apply {
        put("listLayoutMode", s.listLayoutMode)
        put("buttonStyle", s.buttonStyle)
        put("cardCornerDp", s.cardCornerDp)
        put("cardElevationDp", s.cardElevationDp)
        put("contentDensity", s.contentDensity)
        put("uiSkin", s.uiSkin)

        put("showHeaderBanner", s.showHeaderBanner)
        put("showCategoryChips", s.showCategoryChips)
        put("showSearchBar", s.showSearchBar)
        put("showItemImages", s.showItemImages)
        put("showShareButton", s.showShareButton)
        put("showCopyButton", s.showCopyButton)
        put("showFavoriteButton", s.showFavoriteButton)
        put("showFabAddButton", s.showFabAddButton)

        put("homeBlocksOrder", s.homeBlocksOrder)
        put("quickActionsJson", s.quickActionsJson)
        put("navStyle", s.navStyle)
        put("pageTransition", s.pageTransition)
        put("screensConfigJson", s.screensConfigJson)

        put("emptyStateTitle", s.emptyStateTitle)
        put("emptyStateSubtitle", s.emptyStateSubtitle)
        put("primaryActionText", s.primaryActionText)
        put("promoBannerImage", s.promoBannerImage)
        put("promoBannerLink", s.promoBannerLink)

        put("brightnessGestureSide", s.brightnessGestureSide)
        put("volumeGestureSide", s.volumeGestureSide)
        put("doubleTapSeekSec", s.doubleTapSeekSec)
        put("enableSpeedControl", s.enableSpeedControl)
        put("autoPlayNext", s.autoPlayNext)
        put("loopPlayback", s.loopPlayback)
        put("enableAdBlocker", s.enableAdBlocker)
        put("enablePullRefresh", s.enablePullRefresh)
        put("showWebControls", s.showWebControls)
        put("enableDesktopMode", s.enableDesktopMode)
        put("quizTimerSeconds", s.quizTimerSeconds)
        put("shuffleQuestions", s.shuffleQuestions)
        put("showExplanationAfterAnswer", s.showExplanationAfterAnswer)
        put("enableHapticsSound", s.enableHapticsSound)
        put("currencySymbol", s.currencySymbol)
        put("orderMessageTemplate", s.orderMessageTemplate)
        put("defaultTasbeehTarget", s.defaultTasbeehTarget)
        put("dailyWaterGoalMl", s.dailyWaterGoalMl)

        put("appLockPin", s.appLockPin)
        put("ownerAdminPin", s.ownerAdminPin)
        put("remoteConfigUrl", s.remoteConfigUrl)

        put("headerStyle", s.headerStyle)
        put("fontStyle", s.fontStyle)
        put("iconBgHex", s.iconBgHex)
        put("brandTagline", s.brandTagline)
        put("developerName", s.developerName)
        put("socialUrl", s.socialUrl)
        put("contactEmail", s.contactEmail)
        put("privacyUrl", s.privacyUrl)
        put("customHomeTab", s.customHomeTab)
        put("customExtraTab", s.customExtraTab)
        put("customSettingsTab", s.customSettingsTab)
        put("gridColumns", s.gridColumns)
        put("allowUserAddItems", s.allowUserAddItems)

        put("primaryColorHex", s.primaryColorHex)
        put("accentColorHex", s.accentColorHex)
        put("appTagline", s.appTagline)
        put("whatsappNumber", s.whatsappNumber)
        put("customAdminPin", s.customAdminPin)
        put("enableOnboarding", s.enableOnboarding)
        put("modeExtrasJson", s.modeExtrasJson)
    }

    private fun applyOverridesJson(base: BlueprintState, json: String): BlueprintState {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return base
        return applyOverridesObject(base, obj)
    }

    private fun applyOverridesObject(base: BlueprintState, o: JSONObject): BlueprintState = base.copy(
        listLayoutMode = o.optString("listLayoutMode", base.listLayoutMode),
        buttonStyle = o.optString("buttonStyle", base.buttonStyle),
        cardCornerDp = o.optInt("cardCornerDp", base.cardCornerDp),
        cardElevationDp = o.optInt("cardElevationDp", base.cardElevationDp),
        contentDensity = o.optString("contentDensity", base.contentDensity),
        uiSkin = o.optString("uiSkin", base.uiSkin),

        showHeaderBanner = o.optBoolean("showHeaderBanner", base.showHeaderBanner),
        showCategoryChips = o.optBoolean("showCategoryChips", base.showCategoryChips),
        showSearchBar = o.optBoolean("showSearchBar", base.showSearchBar),
        showItemImages = o.optBoolean("showItemImages", base.showItemImages),
        showShareButton = o.optBoolean("showShareButton", base.showShareButton),
        showCopyButton = o.optBoolean("showCopyButton", base.showCopyButton),
        showFavoriteButton = o.optBoolean("showFavoriteButton", base.showFavoriteButton),
        showFabAddButton = o.optBoolean("showFabAddButton", base.showFabAddButton),

        homeBlocksOrder = o.optString("homeBlocksOrder", base.homeBlocksOrder),
        quickActionsJson = o.optString("quickActionsJson", base.quickActionsJson),
        navStyle = o.optString("navStyle", base.navStyle),
        pageTransition = o.optString("pageTransition", base.pageTransition),
        screensConfigJson = o.optString("screensConfigJson", base.screensConfigJson),

        emptyStateTitle = o.optString("emptyStateTitle", base.emptyStateTitle),
        emptyStateSubtitle = o.optString("emptyStateSubtitle", base.emptyStateSubtitle),
        primaryActionText = o.optString("primaryActionText", base.primaryActionText),
        promoBannerImage = o.optString("promoBannerImage", base.promoBannerImage),
        promoBannerLink = o.optString("promoBannerLink", base.promoBannerLink),

        brightnessGestureSide = o.optString("brightnessGestureSide", base.brightnessGestureSide),
        volumeGestureSide = o.optString("volumeGestureSide", base.volumeGestureSide),
        doubleTapSeekSec = o.optInt("doubleTapSeekSec", base.doubleTapSeekSec),
        enableSpeedControl = o.optBoolean("enableSpeedControl", base.enableSpeedControl),
        autoPlayNext = o.optBoolean("autoPlayNext", base.autoPlayNext),
        loopPlayback = o.optBoolean("loopPlayback", base.loopPlayback),
        enableAdBlocker = o.optBoolean("enableAdBlocker", base.enableAdBlocker),
        enablePullRefresh = o.optBoolean("enablePullRefresh", base.enablePullRefresh),
        showWebControls = o.optBoolean("showWebControls", base.showWebControls),
        enableDesktopMode = o.optBoolean("enableDesktopMode", base.enableDesktopMode),
        quizTimerSeconds = o.optInt("quizTimerSeconds", base.quizTimerSeconds),
        shuffleQuestions = o.optBoolean("shuffleQuestions", base.shuffleQuestions),
        showExplanationAfterAnswer = o.optBoolean("showExplanationAfterAnswer", base.showExplanationAfterAnswer),
        enableHapticsSound = o.optBoolean("enableHapticsSound", base.enableHapticsSound),
        currencySymbol = o.optString("currencySymbol", base.currencySymbol),
        orderMessageTemplate = o.optString("orderMessageTemplate", base.orderMessageTemplate),
        defaultTasbeehTarget = o.optInt("defaultTasbeehTarget", base.defaultTasbeehTarget),
        dailyWaterGoalMl = o.optInt("dailyWaterGoalMl", base.dailyWaterGoalMl),

        appLockPin = o.optString("appLockPin", base.appLockPin),
        ownerAdminPin = o.optString("ownerAdminPin", base.ownerAdminPin),
        remoteConfigUrl = o.optString("remoteConfigUrl", base.remoteConfigUrl),

        headerStyle = o.optString("headerStyle", base.headerStyle),
        fontStyle = o.optString("fontStyle", base.fontStyle),
        iconBgHex = o.optString("iconBgHex", base.iconBgHex),
        brandTagline = o.optString("brandTagline", base.brandTagline),
        developerName = o.optString("developerName", base.developerName),
        socialUrl = o.optString("socialUrl", base.socialUrl),
        contactEmail = o.optString("contactEmail", base.contactEmail),
        privacyUrl = o.optString("privacyUrl", base.privacyUrl),
        customHomeTab = o.optString("customHomeTab", base.customHomeTab),
        customExtraTab = o.optString("customExtraTab", base.customExtraTab),
        customSettingsTab = o.optString("customSettingsTab", base.customSettingsTab),
        gridColumns = o.optInt("gridColumns", base.gridColumns),
        allowUserAddItems = o.optBoolean("allowUserAddItems", base.allowUserAddItems),

        primaryColorHex = o.optString("primaryColorHex", base.primaryColorHex),
        accentColorHex = o.optString("accentColorHex", base.accentColorHex),
        appTagline = o.optString("appTagline", o.optString("brandTagline", base.appTagline)),
        whatsappNumber = o.optString("whatsappNumber", base.whatsappNumber),
        customAdminPin = o.optString("customAdminPin", o.optString("ownerAdminPin", base.customAdminPin)),
        enableOnboarding = o.optBoolean("enableOnboarding", base.enableOnboarding),
        modeExtrasJson = o.optString("modeExtrasJson", base.modeExtrasJson)
    )

    private fun parseString(raw: String, default: String): String {
        val t = raw.trim()
        return if (isUnreplacedToken(t)) default else t
    }

    private fun parseOptionalRaw(raw: String): String {
        val t = raw.trim()
        return if (isUnreplacedToken(t)) "" else t
    }

    private fun parseOptionalJsonObjectRaw(raw: String): String {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return ""
        return runCatching { JSONObject(t).toString() }.getOrDefault("")
    }

    private fun parseOptionalUrl(raw: String): String {
        val t = parseOptionalRaw(raw)
        if (t.isEmpty()) return ""
        val candidate = if (t.contains("://")) t else "https://$t"
        return if (candidate.startsWith("https://", ignoreCase = true) ||
            candidate.startsWith("http://", ignoreCase = true)
        ) candidate else ""
    }

    private fun parseBoolean(raw: String, default: Boolean): Boolean {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return default
        return when (t.lowercase(Locale.ROOT)) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> default
        }
    }

    private fun parseIntClamped(raw: String, min: Int, max: Int, default: Int): Int {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return default
        return t.toIntOrNull()?.coerceIn(min, max) ?: default
    }

    private fun parseIntAllowed(raw: String, allowed: Set<Int>, default: Int): Int {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return default
        val parsed = t.toIntOrNull() ?: return default
        return if (parsed in allowed) parsed else default
    }

    private fun parseAllowed(raw: String, allowed: Set<String>, default: String): String {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return default
        val upper = t.uppercase(Locale.ROOT)
        return if (upper in allowed) upper else default
    }

    private fun parsePinOrEmpty(raw: String): String {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return ""
        return if (t.length == 4 && t.all(Char::isDigit)) t else ""
    }

    private fun parsePinOrDefault(raw: String, default: String): String {
        val t = raw.trim()
        if (isUnreplacedToken(t)) return default
        return if (t.length == 4 && t.all(Char::isDigit)) t else default
    }
}

internal fun isUnreplacedToken(raw: String): Boolean {
    val t = raw.trim()
    return t.isEmpty() || (t.contains("{{") && t.contains("}}"))
}
