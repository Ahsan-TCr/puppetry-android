package {{PACKAGE_NAME}}.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.FontPersonality

import java.util.Locale

private fun resolveFontFamily(personality: FontPersonality): FontFamily = when (personality) {
    FontPersonality.MODERN_SANS -> FontFamily.SansSerif
    FontPersonality.EDITORIAL_SERIF -> FontFamily.Serif
    FontPersonality.TECH_MONO -> FontFamily.Monospace
}

private val BaseTypography = Typography()

fun buildAppTypography(fontStyleName: String): Typography {
    val family = when (fontStyleName.uppercase(Locale.ROOT)) {
        "EDITORIAL_SERIF" -> FontFamily.Serif
        "TECH_MONO" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    return Typography(
        displayLarge = BaseTypography.displayLarge.copy(fontFamily = family),
        displayMedium = BaseTypography.displayMedium.copy(fontFamily = family),
        displaySmall = BaseTypography.displaySmall.copy(fontFamily = family),
        headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = family),
        headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = family),
        headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = family),
        titleLarge = BaseTypography.titleLarge.copy(fontFamily = family),
        titleMedium = BaseTypography.titleMedium.copy(fontFamily = family),
        titleSmall = BaseTypography.titleSmall.copy(fontFamily = family),
        bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = family),
        bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = family),
        bodySmall = BaseTypography.bodySmall.copy(fontFamily = family),
        labelLarge = BaseTypography.labelLarge.copy(fontFamily = family),
        labelMedium = BaseTypography.labelMedium.copy(fontFamily = family),
        labelSmall = BaseTypography.labelSmall.copy(fontFamily = family)
    )
}

private val ActiveFontFamily = resolveFontFamily(AppFeatureConfig.FONT_STYLE)

val AppTypography: Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = ActiveFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = ActiveFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = ActiveFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = ActiveFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = ActiveFontFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = ActiveFontFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = ActiveFontFamily),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = ActiveFontFamily),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = ActiveFontFamily),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = ActiveFontFamily),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = ActiveFontFamily),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = ActiveFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = ActiveFontFamily),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = ActiveFontFamily),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = ActiveFontFamily)
)
