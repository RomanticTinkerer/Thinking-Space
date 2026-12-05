package com.openthinking.blankassistant.ui

import android.content.SharedPreferences
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.materialkolor.PaletteStyle

/*
 * The whole look of the app in plain data: corner sizes, the type scale and motion. A [DesignLanguage]
 * is one complete set of those. M3 Expressive is the default and the only one so far; to add another,
 * write a new DesignLanguage below and put it in [DesignLanguages.all]. OtsTheme is the only code that
 * reads it (screens get the active one from [LocalDesign]).
 *
 * The ideas (a rounder corner scale, headlines that are heavier, wider and rounder than body text, labels a
 * bit bolder, light and dark chosen separately, an optional pure black) come from how the LastWave
 * music player is styled. LastWave is GPL-3.0, so none of its code is used here, only the approach.
 */

/**
 * Google Sans Flex axes for one text style: `wght` (weight), `wdth` (100 is normal), `ROND` (0..100, how
 * round the letter ends are) and `opsz` (optical size, set to the style's font size in sp).
 */
class Face(val weight: Int, val width: Float, val round: Float, val opticalSize: Float)

class TypeScale(
    val displayLarge: Face, val displayMedium: Face, val displaySmall: Face,
    val headlineLarge: Face, val headlineMedium: Face, val headlineSmall: Face,
    val titleLarge: Face, val titleMedium: Face, val titleSmall: Face,
    val bodyLarge: Face, val bodyMedium: Face, val bodySmall: Face,
    val labelLarge: Face, val labelMedium: Face, val labelSmall: Face,
    /** The "Emphasized" styles of Material 3 Expressive use the same face, this much heavier. */
    val emphasisBoost: Int = 120,
)

class DesignLanguage(
    val id: String,
    val label: String,
    val shapes: Shapes,
    /** Big surfaces that should read as one soft block (settings groups, hero cards). */
    val heroCorner: Dp,
    /** The small corner between neighbouring rows of one list. */
    val joinCorner: Dp,
    val type: TypeScale,
    /** Springy Material 3 Expressive motion, or the plain standard one. */
    val expressiveMotion: Boolean,
)

object DesignLanguages {
    val M3Expressive = DesignLanguage(
        id = "m3_expressive",
        label = "Material 3 Expressive",
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp),
        ),
        heroCorner = 28.dp,
        joinCorner = 6.dp,
        type = TypeScale(
            displayLarge = Face(760, 122f, 42f, 57f), displayMedium = Face(740, 120f, 40f, 45f), displaySmall = Face(720, 118f, 38f, 36f),
            headlineLarge = Face(800, 122f, 40f, 32f), headlineMedium = Face(780, 120f, 38f, 28f), headlineSmall = Face(760, 116f, 36f, 24f),
            titleLarge = Face(640, 110f, 30f, 22f), titleMedium = Face(600, 106f, 28f, 16f), titleSmall = Face(580, 105f, 26f, 14f),
            bodyLarge = Face(440, 102f, 18f, 16f), bodyMedium = Face(430, 102f, 18f, 14f), bodySmall = Face(420, 100f, 16f, 12f),
            labelLarge = Face(680, 108f, 46f, 14f), labelMedium = Face(660, 108f, 44f, 12f), labelSmall = Face(660, 108f, 44f, 11f),
        ),
        expressiveMotion = true,
    )

    val all = listOf(M3Expressive)
    val default = M3Expressive

    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: default
}

/** The active design language, for screens that need a value from it (OtsTheme provides it). */
val LocalDesign = staticCompositionLocalOf { DesignLanguages.default }

object DesignConfig {
    enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

    /** Contrast levels from the Material colour spec. */
    enum class Contrast(val label: String, val level: Double) { Standard("Standard", 0.0), Medium("Medium", 0.5), High("High", 1.0) }

    /** The palette styles offered in Settings, the same five Android uses for wallpaper themes. */
    val STYLES = listOf(
        PaletteStyle.TonalSpot to "Tonal spot",
        PaletteStyle.Expressive to "Expressive",
        PaletteStyle.Vibrant to "Vibrant",
        PaletteStyle.Monochrome to "Monochrome",
        PaletteStyle.FruitSalad to "Fruit salad",
    )

    /** Seed when the wallpaper gives no colour (Android 11, some live wallpapers) or none is picked. M3 baseline purple. */
    const val BRAND_SEED = 0xFF6750A4.toInt()

    const val DEFAULT_DYNAMIC = true
    val DEFAULT_MODE = ThemeMode.System
    const val DEFAULT_PURE_BLACK = false

    /** True means the seed comes from the wallpaper. Older versions called this "Wallpaper colours". */
    const val KEY_DYNAMIC = "dynamic_color"
    const val KEY_MODE = "theme_mode"
    const val KEY_PURE_BLACK = "pure_black"
    const val KEY_LANGUAGE = "design_language"
    const val KEY_SEED = "theme_seed"
    const val KEY_STYLE = "palette_style"
    const val KEY_CONTRAST = "theme_contrast"
    const val KEY_PRESET = "theme_preset"
    /** Four ARGB ints, comma separated: background, primary, secondary, tertiary. */
    const val KEY_CUSTOM = "custom_palette"
}

/** The choices the user can change in Settings. Stored in the "app" preferences. */
data class DesignSettings(
    val mode: DesignConfig.ThemeMode = DesignConfig.DEFAULT_MODE,
    val pureBlack: Boolean = DesignConfig.DEFAULT_PURE_BLACK,
    val language: DesignLanguage = DesignLanguages.default,
    /** ARGB seed colour. Null means the wallpaper's own colour (brand purple when it has none). */
    val seed: Int? = null,
    val style: PaletteStyle = PaletteStyle.TonalSpot,
    val contrast: DesignConfig.Contrast = DesignConfig.Contrast.Standard,
    /** A named theme like Catppuccin Mocha. It replaces the seed engine while set. */
    val preset: ThemePreset? = null,
    /** The user's own palette, used when [preset] is Custom. Kept while other themes are tried. */
    val custom: CustomPalette? = null,
) {
    fun write(p: SharedPreferences) {
        p.edit()
            .putString(DesignConfig.KEY_MODE, mode.name)
            .putBoolean(DesignConfig.KEY_PURE_BLACK, pureBlack)
            .putString(DesignConfig.KEY_LANGUAGE, language.id)
            .putBoolean(DesignConfig.KEY_DYNAMIC, seed == null)
            .putInt(DesignConfig.KEY_SEED, seed ?: DesignConfig.BRAND_SEED)
            .putString(DesignConfig.KEY_STYLE, style.name)
            .putString(DesignConfig.KEY_CONTRAST, contrast.name)
            .putString(DesignConfig.KEY_PRESET, preset?.name)
            .putString(DesignConfig.KEY_CUSTOM, custom?.run { "$background,$primary,$secondary,$tertiary" })
            .apply()
    }

    companion object {
        /** Unknown stored names fall back to the defaults. */
        fun read(p: SharedPreferences) = DesignSettings(
            mode = DesignConfig.ThemeMode.entries.firstOrNull { it.name == p.getString(DesignConfig.KEY_MODE, null) }
                ?: DesignConfig.DEFAULT_MODE,
            pureBlack = p.getBoolean(DesignConfig.KEY_PURE_BLACK, DesignConfig.DEFAULT_PURE_BLACK),
            language = DesignLanguages.byId(p.getString(DesignConfig.KEY_LANGUAGE, null)),
            // Turning "Wallpaper colours" off used to mean the baseline purple, which is what BRAND_SEED gives.
            seed = if (p.getBoolean(DesignConfig.KEY_DYNAMIC, DesignConfig.DEFAULT_DYNAMIC)) null
            else p.getInt(DesignConfig.KEY_SEED, DesignConfig.BRAND_SEED),
            style = DesignConfig.STYLES.firstOrNull { it.first.name == p.getString(DesignConfig.KEY_STYLE, null) }?.first
                ?: PaletteStyle.TonalSpot,
            contrast = DesignConfig.Contrast.entries.firstOrNull { it.name == p.getString(DesignConfig.KEY_CONTRAST, null) }
                ?: DesignConfig.Contrast.Standard,
            preset = ThemePreset.entries.firstOrNull { it.name == p.getString(DesignConfig.KEY_PRESET, null) },
            custom = p.getString(DesignConfig.KEY_CUSTOM, null)?.split(',')?.mapNotNull { it.toIntOrNull() }
                ?.takeIf { it.size == 4 }?.let { CustomPalette(it[0], it[1], it[2], it[3]) },
        )
    }
}
