package com.openthinking.blankassistant.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

// Ported from Solene's ThemePresets.kt (same author).

/** ARGB colours the user picked for a custom theme. Text, surfaces and on-colours are derived from them. */
data class CustomPalette(val background: Int, val primary: Int, val secondary: Int, val tertiary: Int)

/**
 * A hand-made theme: a page colour, two surface steps, text colours and three
 * different accents. [colorScheme] turns it into a full Material scheme.
 */
data class Palette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val muted: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val error: Color,
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

/** Official colours of popular editor themes. Primary, secondary and tertiary are three different accents. */
enum class ThemePreset(val label: String, val palette: Palette) {
    CatppuccinLatte(
        "Catppuccin Latte",
        Palette(false, c(0xEFF1F5), c(0xE6E9EF), c(0xDCE0E8), c(0x4C4F69), c(0x6C6F85), c(0x8839EF), c(0x1E66F5), c(0x179299), c(0xD20F39)),
    ),
    CatppuccinFrappe(
        "Catppuccin Frappé",
        Palette(true, c(0x303446), c(0x414559), c(0x51576D), c(0xC6D0F5), c(0xA5ADCE), c(0xCA9EE6), c(0xF4B8E4), c(0x81C8BE), c(0xE78284)),
    ),
    CatppuccinMacchiato(
        "Catppuccin Macchiato",
        Palette(true, c(0x24273A), c(0x363A4F), c(0x494D64), c(0xCAD3F5), c(0xA5ADCB), c(0xC6A0F6), c(0xF5BDE6), c(0x8BD5CA), c(0xED8796)),
    ),
    CatppuccinMocha(
        "Catppuccin Mocha",
        Palette(true, c(0x1E1E2E), c(0x313244), c(0x45475A), c(0xCDD6F4), c(0xA6ADC8), c(0xCBA6F7), c(0xF5C2E7), c(0x94E2D5), c(0xF38BA8)),
    ),
    Nord(
        "Nord",
        Palette(false, c(0xECEFF4), c(0xE5E9F0), c(0xD8DEE9), c(0x2E3440), c(0x4C566A), c(0x5E81AC), c(0xB48EAD), c(0xD08770), c(0xBF616A)),
    ),
    NordDark(
        "Nord Dark",
        Palette(true, c(0x2E3440), c(0x3B4252), c(0x434C5E), c(0xECEFF4), c(0xD8DEE9), c(0x88C0D0), c(0x81A1C1), c(0xB48EAD), c(0xBF616A)),
    ),
    GruvboxLight(
        "Gruvbox Light",
        Palette(false, c(0xFBF1C7), c(0xEBDBB2), c(0xD5C4A1), c(0x3C3836), c(0x7C6F64), c(0xAF3A03), c(0x427B58), c(0x8F3F71), c(0x9D0006)),
    ),
    GruvboxDark(
        "Gruvbox Dark",
        Palette(true, c(0x282828), c(0x3C3836), c(0x504945), c(0xEBDBB2), c(0xA89984), c(0xFE8019), c(0x8EC07C), c(0xD3869B), c(0xFB4934)),
    ),
    RosePineDawn(
        "Rosé Pine Dawn",
        Palette(false, c(0xFAF4ED), c(0xF2E9E1), lerp(c(0xF2E9E1), c(0x9893A5), 0.15f), c(0x575279), c(0x797593), c(0x907AA9), c(0x286983), c(0xD7827E), c(0xB4637A)),
    ),
    RosePine(
        "Rosé Pine",
        Palette(true, c(0x191724), c(0x1F1D2E), c(0x26233A), c(0xE0DEF4), c(0x908CAA), c(0xC4A7E7), c(0xEBBCBA), c(0x9CCFD8), c(0xEB6F92)),
    ),
    SolarizedLight(
        "Solarized Light",
        Palette(false, c(0xFDF6E3), c(0xEEE8D5), lerp(c(0xEEE8D5), c(0x93A1A1), 0.2f), c(0x586E75), c(0x657B83), c(0x268BD2), c(0xD33682), c(0x2AA198), c(0xDC322F)),
    ),
    SolarizedDark(
        "Solarized Dark",
        Palette(true, c(0x002B36), c(0x073642), lerp(c(0x073642), c(0x586E75), 0.25f), c(0x93A1A1), c(0x839496), c(0x268BD2), c(0xD33682), c(0x2AA198), c(0xDC322F)),
    ),
    Dracula(
        "Dracula",
        Palette(true, c(0x282A36), lerp(c(0x282A36), c(0x44475A), 0.5f), c(0x44475A), c(0xF8F8F2), c(0x6272A4), c(0xBD93F9), c(0xFF79C6), c(0x8BE9FD), c(0xFF5555)),
    ),
    TokyoNight(
        "Tokyo Night",
        Palette(true, c(0x1A1B26), lerp(c(0x1A1B26), c(0x292E42), 0.5f), c(0x292E42), c(0xC0CAF5), c(0x565F89), c(0x7AA2F7), c(0xBB9AF7), c(0x7DCFFF), c(0xF7768E)),
    ),
    Everforest(
        "Everforest",
        Palette(true, c(0x2D353B), c(0x343F44), c(0x3D484D), c(0xD3C6AA), lerp(c(0xD3C6AA), c(0x2D353B), 0.35f), c(0xA7C080), c(0x7FBBB3), c(0xD699B6), c(0xE67E80)),
    ),

    /** The user's own colours from [DesignSettings.custom]. This palette is only the fallback. */
    Custom("Custom", CatppuccinMocha.palette),
}

/** The named theme's palette, or null when the seed colour engine is in charge. */
fun DesignSettings.palette(): Palette? =
    if (preset == ThemePreset.Custom) custom?.palette() ?: preset.palette else preset?.palette

/** Text and surfaces come from the background, so whatever the user picks stays readable. */
fun CustomPalette.palette(): Palette {
    val picked = Color(background)
    val dark = contrast(Color.White, picked) >= contrast(Color.Black, picked)
    val far = if (dark) Color.White else Color.Black
    // A mid grey leaves no room for text on the darker card steps, so lighten or darken it a little.
    val bg = nudge(picked, if (dark) Color.Black else Color.White, 7.0, listOf(far))
    val text = lerp(bg, far, 0.88f)
    return Palette(
        dark = dark,
        background = bg,
        surface = lerp(bg, text, 0.06f),
        surfaceHigh = lerp(bg, text, 0.12f),
        text = text,
        muted = lerp(text, bg, 0.3f),
        primary = Color(primary),
        secondary = Color(secondary),
        tertiary = Color(tertiary),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A),
    )
}

fun Palette.toCustom() = CustomPalette(background.toArgb(), primary.toArgb(), secondary.toArgb(), tertiary.toArgb())

/** WCAG contrast ratio, 1 to 21. */
fun contrast(a: Color, b: Color): Double {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** The more readable of [a] and [b] on [background], or black or white when neither reaches 4.5:1. */
fun readableOn(background: Color, a: Color, b: Color = a): Color =
    (if (contrast(a, background) >= contrast(b, background)) a else b).takeIf { contrast(it, background) >= 4.5 }
        ?: if (contrast(Color.Black, background) >= contrast(Color.White, background)) Color.Black else Color.White

/** [color] pushed toward [toward] until it reads at [ratio] on every one of [on]. */
private fun nudge(color: Color, toward: Color, ratio: Double, on: List<Color>): Color {
    for (step in 0..20) {
        val candidate = lerp(color, toward, step / 20f)
        if (on.all { contrast(candidate, it) >= ratio }) return candidate
    }
    return toward
}

/** Fills every colour role from the palette. Containers and surfaces are the palette mixed with the page. */
fun Palette.colorScheme(): ColorScheme {
    val far = if (dark) Color.White else Color.Black
    val bg = background
    val text = nudge(this.text, far, 4.5, listOf(bg, surface, surfaceHigh))
    val muted = nudge(this.muted, far, 4.5, listOf(bg, surface, surfaceHigh))
    val mix = if (dark) 0.3f else 0.2f

    fun on(color: Color) = readableOn(color, bg, text)
    fun container(accent: Color) = lerp(bg, accent, mix)
    fun onContainer(accent: Color) = container(accent).let { box ->
        accent.takeIf { contrast(it, box) >= 4.5 } ?: on(box)
    }

    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = on(primary),
        primaryContainer = container(primary),
        onPrimaryContainer = onContainer(primary),
        inversePrimary = lerp(primary, bg, 0.4f),
        secondary = secondary,
        onSecondary = on(secondary),
        secondaryContainer = container(secondary),
        onSecondaryContainer = onContainer(secondary),
        tertiary = tertiary,
        onTertiary = on(tertiary),
        tertiaryContainer = container(tertiary),
        onTertiaryContainer = onContainer(tertiary),
        error = error,
        onError = on(error),
        errorContainer = container(error),
        onErrorContainer = onContainer(error),
        background = bg,
        onBackground = text,
        surface = bg,
        onSurface = text,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = muted,
        surfaceTint = primary,
        inverseSurface = text,
        inverseOnSurface = readableOn(text, bg),
        outline = lerp(muted, bg, 0.2f),
        outlineVariant = lerp(surfaceHigh, muted, 0.3f),
        scrim = Color.Black,
        surfaceBright = if (dark) surfaceHigh else bg,
        surfaceDim = if (dark) bg else surfaceHigh,
        surfaceContainerLowest = if (dark) lerp(bg, Color.Black, 0.3f) else lerp(bg, Color.White, 0.6f),
        surfaceContainerLow = lerp(bg, surface, 0.5f),
        surfaceContainer = surface,
        surfaceContainerHigh = lerp(surface, surfaceHigh, 0.5f),
        surfaceContainerHighest = surfaceHigh,
        // Fixed roles look the same in light and dark. The note cards use onPrimaryFixed as their page.
        primaryFixed = lerp(primary, Color.White, 0.7f), primaryFixedDim = lerp(primary, Color.White, 0.4f),
        onPrimaryFixed = lerp(primary, Color.Black, 0.85f), onPrimaryFixedVariant = lerp(primary, Color.Black, 0.6f),
        secondaryFixed = lerp(secondary, Color.White, 0.7f), secondaryFixedDim = lerp(secondary, Color.White, 0.4f),
        onSecondaryFixed = lerp(secondary, Color.Black, 0.85f), onSecondaryFixedVariant = lerp(secondary, Color.Black, 0.6f),
        tertiaryFixed = lerp(tertiary, Color.White, 0.7f), tertiaryFixedDim = lerp(tertiary, Color.White, 0.4f),
        onTertiaryFixed = lerp(tertiary, Color.Black, 0.85f), onTertiaryFixedVariant = lerp(tertiary, Color.Black, 0.6f),
    )
}
