package {{PACKAGE_NAME}}.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.ThemeManager
import {{PACKAGE_NAME}}.utils.UiSkin
import java.util.Locale

private val DefaultPrimaryColor = AppFeatureConfig.parseHexColor("{{PRIMARY_COLOR_HEX}}", Color(0xFF6750A4))
private val DefaultAccentColor = AppFeatureConfig.parseHexColor("{{ACCENT_COLOR_HEX}}", Color(0xFF625B71))

val LocalUiSkin = staticCompositionLocalOf<UiSkin> { UiSkin.SOFT_ELEVATED }

@Composable
fun AppTheme(
    darkTheme: Boolean = resolveIsDarkTheme(),
    content: @Composable () -> Unit
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val activeSkin = when (blueprint.uiSkin.uppercase(Locale.ROOT)) {
        "CLEAN_FLAT" -> UiSkin.CLEAN_FLAT
        "GLASS_MODERN" -> UiSkin.GLASS_MODERN
        "BOLD_CONTRAST" -> UiSkin.BOLD_CONTRAST
        else -> UiSkin.SOFT_ELEVATED
    }
    val primaryColor = remember(blueprint.primaryColorHex) {
        AppFeatureConfig.parseHexColor(blueprint.primaryColorHex, DefaultPrimaryColor)
    }
    val accentColor = remember(blueprint.accentColorHex) {
        AppFeatureConfig.parseHexColor(blueprint.accentColorHex, DefaultAccentColor)
    }
    val presetId = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("theme_preset", "CUSTOM")
    }
    val colorScheme = remember(darkTheme, primaryColor, accentColor, presetId) {
        ThemePresets.buildColorScheme(
            presetId = presetId,
            darkTheme = darkTheme,
            customPrimary = primaryColor,
            customAccent = accentColor
        )
    }
    val activeTypography = remember(blueprint.fontStyle) {
        buildAppTypography(blueprint.fontStyle)
    }

    CompositionLocalProvider(LocalUiSkin provides activeSkin) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = activeTypography,
            content = content
        )
    }
}

@Composable
private fun resolveIsDarkTheme(): Boolean {
    val context = LocalContext.current
    ThemeManager.init(context)
    val themeMode by ThemeManager.themeMode.collectAsState()
    return ThemeManager.isDarkTheme(
        mode = themeMode,
        systemInDarkTheme = isSystemInDarkTheme()
    )
}
