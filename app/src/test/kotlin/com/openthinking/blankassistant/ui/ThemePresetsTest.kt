package com.openthinking.blankassistant.ui

import androidx.compose.material3.ColorScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every named theme, and odd custom palettes, keep text readable on every role. Ported from Solene. */
class ThemePresetsTest {

    @Test
    fun everyPresetHasThreeAccentsAndReadableText() {
        val failures = ThemePreset.entries.flatMap { preset ->
            val s = preset.palette.colorScheme()
            val accents = setOf(s.primary, s.secondary, s.tertiary).size
            listOfNotNull("${preset.name} has $accents accents".takeIf { accents != 3 }) +
                problems(s).map { "${preset.name} $it" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun awkwardCustomPalettesStayReadable() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val grey = 0xFF777777.toInt()
        val palettes = listOf(
            CustomPalette(0xFFFFFDF0.toInt(), 0xFFFFF59D.toInt(), 0xFFFFF9C4.toInt(), 0xFFFFFFE0.toInt()),
            CustomPalette(black, black, black, black),
            CustomPalette(white, white, white, white),
            CustomPalette(grey, grey, grey, grey),
        )
        val failures = palettes.flatMap { custom -> problems(custom.palette().colorScheme()).map { "$custom $it" } }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun problems(s: ColorScheme): List<String> = listOf(
        Triple("surface", contrast(s.onSurface, s.surface), 4.5),
        Triple("background", contrast(s.onBackground, s.background), 4.5),
        Triple("primary", contrast(s.onPrimary, s.primary), 4.5),
        Triple("secondary", contrast(s.onSecondary, s.secondary), 4.5),
        Triple("tertiary", contrast(s.onTertiary, s.tertiary), 4.5),
        Triple("error", contrast(s.onError, s.error), 4.5),
        Triple("primaryContainer", contrast(s.onPrimaryContainer, s.primaryContainer), 4.5),
        Triple("secondaryContainer", contrast(s.onSecondaryContainer, s.secondaryContainer), 4.5),
        Triple("tertiaryContainer", contrast(s.onTertiaryContainer, s.tertiaryContainer), 4.5),
        Triple("surfaceContainerHigh", contrast(s.onSurface, s.surfaceContainerHigh), 4.5),
        Triple("surfaceVariant", contrast(s.onSurfaceVariant, s.surfaceVariant), 3.0),
    ).filter { it.second < it.third }.map { "${it.first}: ${"%.2f".format(it.second)}" }
}
