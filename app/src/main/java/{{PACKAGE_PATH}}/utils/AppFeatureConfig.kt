package {{PACKAGE_NAME}}.utils

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.UserContentRepository
import org.json.JSONArray
import java.util.Locale

enum class GestureSide {
    LEFT,
    RIGHT,
    NONE
}

enum class UiSkin {
    CLEAN_FLAT,
    SOFT_ELEVATED,
    GLASS_MODERN,
    BOLD_CONTRAST
}

enum class HeaderStyle {
    COMPACT_LOGO,
    HERO_GREETING,
    CENTER_MINIMAL
}

enum class FontPersonality {
    MODERN_SANS,
    EDITORIAL_SERIF,
    TECH_MONO
}

/**
 * Compatibility facade delegating directly to the reactive [AppBlueprint] engine
 * and [UserContentRepository] so all 20 modes reflect live Owner Studio overrides
 * automatically without breaking any existing property signatures.
 */
object AppFeatureConfig {

    // 1. Video & Media Gestures / Controls
    val BRIGHTNESS_GESTURE_SIDE: GestureSide
        get() = parseGestureSide(AppBlueprint.state.brightnessGestureSide, GestureSide.LEFT)

    val VOLUME_GESTURE_SIDE: GestureSide
        get() = parseGestureSide(AppBlueprint.state.volumeGestureSide, GestureSide.RIGHT)

    val DOUBLE_TAP_SEEK_SEC: Int
        get() = AppBlueprint.state.doubleTapSeekSec

    val ENABLE_SPEED_CONTROL: Boolean
        get() = AppBlueprint.state.enableSpeedControl

    // 2. WebView Controls
    val ENABLE_AD_BLOCKER: Boolean
        get() = AppBlueprint.state.enableAdBlocker

    val ENABLE_PULL_REFRESH: Boolean
        get() = AppBlueprint.state.enablePullRefresh

    val SHOW_WEB_CONTROLS: Boolean
        get() = AppBlueprint.state.showWebControls

    // 3. Layout, Interaction & Localization
    val GRID_COLUMNS: Int
        get() = AppBlueprint.state.effectiveGridColumns()

    val CARD_CORNER_DP: Int
        get() = AppBlueprint.state.cardCornerDp

    val SHOW_SEARCH_BAR: Boolean
        get() = AppBlueprint.state.showSearchBar

    val ALLOW_USER_ADD_ITEMS: Boolean
        get() = AppBlueprint.state.allowUserAddItems && AppBlueprint.state.showFabAddButton

    val QUIZ_TIMER_SECONDS: Int
        get() = AppBlueprint.state.quizTimerSeconds

    val ENABLE_HAPTICS_SOUND: Boolean
        get() = AppBlueprint.state.enableHapticsSound

    val CURRENCY_SYMBOL: String
        get() = AppBlueprint.state.currencySymbol

    // 4. Custom Bottom Navigation Labels
    val CUSTOM_HOME_TAB: String
        get() = AppBlueprint.state.customHomeTab

    val CUSTOM_EXTRA_TAB: String?
        get() = AppBlueprint.state.customExtraTab.takeIf { it.isNotBlank() }

    val CUSTOM_SETTINGS_TAB: String
        get() = AppBlueprint.state.customSettingsTab

    // 5. White-Label Brand Identity & Layout Morphing
    val UI_SKIN: UiSkin
        get() = parseUiSkin(AppBlueprint.state.uiSkin)

    val HEADER_STYLE: HeaderStyle
        get() = parseHeaderStyle(AppBlueprint.state.headerStyle)

    val FONT_STYLE: FontPersonality
        get() = parseFontPersonality(AppBlueprint.state.fontStyle)

    val ICON_BG_COLOR: Color
        get() = parseHexColor(AppBlueprint.state.iconBgHex, Color(0xFF6750A4))

    val BRAND_TAGLINE: String?
        get() = AppBlueprint.state.brandTagline.takeIf { it.isNotBlank() }

    val DEVELOPER_NAME: String
        get() = AppBlueprint.state.developerName

    val SOCIAL_URL: String?
        get() = AppBlueprint.state.socialUrl.takeIf { it.isNotBlank() }

    val CONTACT_EMAIL: String?
        get() = AppBlueprint.state.contactEmail.takeIf { it.contains('@') }

    val PRIVACY_URL: String?
        get() = AppBlueprint.state.privacyUrl.takeIf { it.isNotBlank() }

    // Shared Convenience Helpers
    val cardShape: RoundedCornerShape
        get() = RoundedCornerShape(CARD_CORNER_DP.dp)

    fun formatCurrency(amount: Double, decimals: Int = 2): String {
        val symbol = CURRENCY_SYMBOL
        val pattern = if (decimals <= 0) "%,.0f" else "%,.${decimals}f"
        val formatted = String.format(Locale.US, pattern, amount)
        val sep = if (symbol.length > 1) " " else ""
        return "$symbol$sep$formatted"
    }

    fun resolveExtraTabLabel(defaultLabel: String): String =
        CUSTOM_EXTRA_TAB?.takeIf { it.isNotBlank() } ?: defaultLabel

    fun parseInitialJsonArray(vararg wrapperKeys: String): JSONArray? =
        UserContentRepository.parseRawBuildArray(*wrapperKeys)

    fun parseHexColor(rawHex: String, fallback: Color): Color {
        val cleaned = rawHex.trim()
            .removePrefix("#")
            .removePrefix("0x")
            .removePrefix("0X")
        return runCatching {
            when (cleaned.length) {
                6 -> Color(("FF$cleaned").toLong(16))
                8 -> Color(cleaned.toLong(16))
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    private fun parseGestureSide(raw: String, default: GestureSide): GestureSide =
        when (raw.trim().uppercase(Locale.ROOT)) {
            "LEFT" -> GestureSide.LEFT
            "RIGHT" -> GestureSide.RIGHT
            "NONE", "OFF", "DISABLED" -> GestureSide.NONE
            else -> default
        }

    private fun parseUiSkin(raw: String): UiSkin =
        when (raw.trim().uppercase(Locale.ROOT)) {
            "CLEAN_FLAT" -> UiSkin.CLEAN_FLAT
            "SOFT_ELEVATED" -> UiSkin.SOFT_ELEVATED
            "GLASS_MODERN" -> UiSkin.GLASS_MODERN
            "BOLD_CONTRAST" -> UiSkin.BOLD_CONTRAST
            else -> UiSkin.SOFT_ELEVATED
        }

    private fun parseHeaderStyle(raw: String): HeaderStyle =
        when (raw.trim().uppercase(Locale.ROOT)) {
            "COMPACT_LOGO" -> HeaderStyle.COMPACT_LOGO
            "HERO_GREETING" -> HeaderStyle.HERO_GREETING
            "CENTER_MINIMAL" -> HeaderStyle.CENTER_MINIMAL
            else -> HeaderStyle.COMPACT_LOGO
        }

    private fun parseFontPersonality(raw: String): FontPersonality =
        when (raw.trim().uppercase(Locale.ROOT)) {
            "MODERN_SANS", "SANS" -> FontPersonality.MODERN_SANS
            "EDITORIAL_SERIF", "SERIF" -> FontPersonality.EDITORIAL_SERIF
            "TECH_MONO", "MONO" -> FontPersonality.TECH_MONO
            else -> FontPersonality.MODERN_SANS
        }
}
