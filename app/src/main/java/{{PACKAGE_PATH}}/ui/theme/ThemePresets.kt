package {{PACKAGE_NAME}}.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import java.util.Locale

data class ThemePresetSpec(
    val id: String,
    val label: String,
    val lightPrimary: Color,
    val lightAccent: Color,
    val lightBackground: Color? = null,
    val lightSurface: Color? = null,
    val darkPrimary: Color,
    val darkAccent: Color,
    val darkBackground: Color? = null,
    val darkSurface: Color? = null
)

/**
 * 8 Curated Visual Theme Presets controlled by `theme_preset` in MODE_EXTRAS_JSON.
 */
object ThemePresets {

    val ALL_PRESETS: List<ThemePresetSpec> = listOf(
        ThemePresetSpec(
            id = "CUSTOM",
            label = "Custom",
            lightPrimary = Color(0xFF6750A4),
            lightAccent = Color(0xFF625B71),
            darkPrimary = Color(0xFFD0BCFF),
            darkAccent = Color(0xFFCCC2DC)
        ),
        ThemePresetSpec(
            id = "MIDNIGHT_GOLD",
            label = "Midnight Gold",
            lightPrimary = Color(0xFF8B6914),
            lightAccent = Color(0xFF1E293B),
            lightBackground = Color(0xFFFCF9F2),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFFF5C451),
            darkAccent = Color(0xFFD97706),
            darkBackground = Color(0xFF0B101B),
            darkSurface = Color(0xFF131A29)
        ),
        ThemePresetSpec(
            id = "EMERALD_NOOR",
            label = "Emerald Noor",
            lightPrimary = Color(0xFF047857),
            lightAccent = Color(0xFFB45309),
            lightBackground = Color(0xFFF4FBF7),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFF34D399),
            darkAccent = Color(0xFFFBBF24),
            darkBackground = Color(0xFF071712),
            darkSurface = Color(0xFF0F241D)
        ),
        ThemePresetSpec(
            id = "ROYAL_INDIGO",
            label = "Royal Indigo",
            lightPrimary = Color(0xFF4338CA),
            lightAccent = Color(0xFFDB2777),
            lightBackground = Color(0xFFF6F6FE),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFFA5B4FC),
            darkAccent = Color(0xFFF472B6),
            darkBackground = Color(0xFF0C0B1D),
            darkSurface = Color(0xFF171632)
        ),
        ThemePresetSpec(
            id = "SUNSET_CORAL",
            label = "Sunset Coral",
            lightPrimary = Color(0xFFEA580C),
            lightAccent = Color(0xFFE11D48),
            lightBackground = Color(0xFFFFF8F4),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFFFB923C),
            darkAccent = Color(0xFFFB7185),
            darkBackground = Color(0xFF190E0B),
            darkSurface = Color(0xFF271713)
        ),
        ThemePresetSpec(
            id = "NORDIC_SLATE",
            label = "Nordic Slate",
            lightPrimary = Color(0xFF0F4C81),
            lightAccent = Color(0xFF0284C7),
            lightBackground = Color(0xFFF4F7FA),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFF7DD3FC),
            darkAccent = Color(0xFF38BDF8),
            darkBackground = Color(0xFF0D141C),
            darkSurface = Color(0xFF16212C)
        ),
        ThemePresetSpec(
            id = "CYBER_NEON",
            label = "Cyber Neon",
            lightPrimary = Color(0xFF0891B2),
            lightAccent = Color(0xFFC026D3),
            lightBackground = Color(0xFFF3FBFF),
            lightSurface = Color(0xFFFFFFFF),
            darkPrimary = Color(0xFF22D3EE),
            darkAccent = Color(0xFFE879F9),
            darkBackground = Color(0xFF070914),
            darkSurface = Color(0xFF11152B)
        ),
        ThemePresetSpec(
            id = "DESERT_SAND",
            label = "Desert Sand",
            lightPrimary = Color(0xFFA16207),
            lightAccent = Color(0xFF4D7C0F),
            lightBackground = Color(0xFFFAF6EE),
            lightSurface = Color(0xFFFFFCF7),
            darkPrimary = Color(0xFFEAB308),
            darkAccent = Color(0xFFA3E635),
            darkBackground = Color(0xFF17130C),
            darkSurface = Color(0xFF241E14)
        )
    )

    fun resolve(rawId: String): ThemePresetSpec {
        val norm = rawId.trim().uppercase(Locale.ROOT)
        return ALL_PRESETS.firstOrNull { it.id == norm } ?: ALL_PRESETS.first()
    }

    fun buildColorScheme(
        presetId: String,
        darkTheme: Boolean,
        customPrimary: Color,
        customAccent: Color
    ): ColorScheme {
        val spec = resolve(presetId)
        if (spec.id == "CUSTOM") {
            return if (darkTheme) {
                darkColorScheme(
                    primary = customPrimary,
                    secondary = customAccent,
                    tertiary = customAccent
                )
            } else {
                lightColorScheme(
                    primary = customPrimary,
                    secondary = customAccent,
                    tertiary = customAccent
                )
            }
        }

        return if (darkTheme) {
            darkColorScheme(
                primary = spec.darkPrimary,
                secondary = spec.darkAccent,
                tertiary = spec.darkAccent,
                background = spec.darkBackground ?: Color(0xFF121212),
                surface = spec.darkSurface ?: Color(0xFF1B1B1B)
            )
        } else {
            lightColorScheme(
                primary = spec.lightPrimary,
                secondary = spec.lightAccent,
                tertiary = spec.lightAccent,
                background = spec.lightBackground ?: Color(0xFFFCFCFC),
                surface = spec.lightSurface ?: Color(0xFFFFFFFF)
            )
        }
    }
}
