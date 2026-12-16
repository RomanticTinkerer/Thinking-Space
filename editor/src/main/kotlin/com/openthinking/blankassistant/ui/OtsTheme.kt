package com.openthinking.blankassistant.ui

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import com.dot.gallery.R
import com.materialkolor.dynamicColorScheme
import java.util.concurrent.atomic.AtomicBoolean

fun appPrefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE)

// getWallpaperColors is a binder call into the system, so the seed is read once per process and kept until the
// wallpaper's colours change. Every screen, the capture overlay and the note cards used to ask again on the main thread.
@Volatile private var seedCache: Int? = null
private val watchingWallpaper = AtomicBoolean(false)

/** Bumped when the wallpaper's colours change, so [OtsTheme] rebuilds its scheme. */
private val wallpaperTick = mutableIntStateOf(0)

/** The wallpaper's own main colour, or null when it gives none. Settings shows it as a swatch. */
fun wallpaperSeed(context: Context): Int? {
    seedCache?.let { return it }
    val wm = WallpaperManager.getInstance(context.applicationContext)
    if (watchingWallpaper.compareAndSet(false, true)) {
        wm.addOnColorsChangedListener({ colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                seedCache = colors?.primaryColor?.toArgb()
                wallpaperTick.intValue++
            }
        }, Handler(Looper.getMainLooper()))
    }
    return runCatching { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb() }
        .getOrNull()?.also { seedCache = it }
}

private val schemeCache = HashMap<Triple<DesignSettings, Int, Boolean>, ColorScheme>()

/** Black page and surface for OLED screens. Containers keep their dark greys so cards still stand apart. */
fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color.Black,
)

/**
 * The app's colours, for Compose ([OtsTheme]) and for the View code (capture overlay, note cards) alike. A named
 * theme is used as is when its light or dark matches [dark]; otherwise the seed engine runs on its accent, the picked
 * colour, or the wallpaper's own colour (Android 12+). The system Material You palette can be a preset that has
 * nothing to do with the wallpaper, so we never use it. Brand purple when there's no wallpaper colour.
 */
fun appColorScheme(
    context: Context,
    dark: Boolean,
    settings: DesignSettings = DesignSettings.read(appPrefs(context)),
): ColorScheme {
    val palette = settings.palette()
    val seed = palette?.primary?.toArgb() ?: settings.seed
        ?: (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wallpaperSeed(context) else null)
        ?: DesignConfig.BRAND_SEED
    return synchronized(schemeCache) {
        if (schemeCache.size > 64) schemeCache.clear() // ponytail: only grows while someone plays with the colour picker
        schemeCache.getOrPut(Triple(settings, seed, dark)) {
            if (palette != null && palette.dark == dark) return@getOrPut palette.colorScheme()
            val scheme = dynamicColorScheme(
                seedColor = Color(seed), isDark = dark, style = settings.style, contrastLevel = settings.contrast.level,
            )
            if (dark && settings.pureBlack && palette == null) scheme.pureBlack() else scheme
        }
    }
}

// Ported from Solene's Type.kt: one family per text style, with a font for each weight bucket. The style's own weight
// sits in its bucket and the other buckets keep their real weights, so `fontWeight = Bold` on a Text renders the real
// bold instead of a faked one. Google Sans Flex is variable, so it's still one font file.
private val buckets = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private fun bucketOf(weight: Int) = buckets.last { it.weight <= weight.coerceAtLeast(400) }

private fun family(f: Face, weight: Int): FontFamily {
    val own = bucketOf(weight)
    return FontFamily(
        buckets.map { bucket ->
            Font(
                R.font.google_sans_flex,
                bucket,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(if (bucket == own) weight else bucket.weight),
                    FontVariation.width(f.width),
                    FontVariation.Setting("ROND", f.round),
                    FontVariation.Setting("opsz", f.opticalSize),
                ),
            )
        },
    )
}

// The M3 defaults carry Roboto's tracking (up to 0.5sp on body and label text). Google Sans Flex already spaces
// itself for each optical size, and on top of the wider wdth those extra gaps made text look loose. So 0.
private fun TextStyle.face(f: Face, boost: Int = 0): TextStyle {
    val w = (f.weight + boost).coerceIn(100, 1000)
    return copy(fontFamily = family(f, w), fontWeight = bucketOf(w), letterSpacing = 0.sp)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun flexTypography(f: TypeScale): Typography {
    val t = Typography()
    val b = f.emphasisBoost
    return Typography(
        displayLarge = t.displayLarge.face(f.displayLarge), displayMedium = t.displayMedium.face(f.displayMedium),
        displaySmall = t.displaySmall.face(f.displaySmall),
        headlineLarge = t.headlineLarge.face(f.headlineLarge), headlineMedium = t.headlineMedium.face(f.headlineMedium),
        headlineSmall = t.headlineSmall.face(f.headlineSmall),
        titleLarge = t.titleLarge.face(f.titleLarge), titleMedium = t.titleMedium.face(f.titleMedium),
        titleSmall = t.titleSmall.face(f.titleSmall),
        bodyLarge = t.bodyLarge.face(f.bodyLarge), bodyMedium = t.bodyMedium.face(f.bodyMedium),
        bodySmall = t.bodySmall.face(f.bodySmall),
        labelLarge = t.labelLarge.face(f.labelLarge), labelMedium = t.labelMedium.face(f.labelMedium),
        labelSmall = t.labelSmall.face(f.labelSmall),
        displayLargeEmphasized = t.displayLargeEmphasized.face(f.displayLarge, b),
        displayMediumEmphasized = t.displayMediumEmphasized.face(f.displayMedium, b),
        displaySmallEmphasized = t.displaySmallEmphasized.face(f.displaySmall, b),
        headlineLargeEmphasized = t.headlineLargeEmphasized.face(f.headlineLarge, b),
        headlineMediumEmphasized = t.headlineMediumEmphasized.face(f.headlineMedium, b),
        headlineSmallEmphasized = t.headlineSmallEmphasized.face(f.headlineSmall, b),
        titleLargeEmphasized = t.titleLargeEmphasized.face(f.titleLarge, b),
        titleMediumEmphasized = t.titleMediumEmphasized.face(f.titleMedium, b),
        titleSmallEmphasized = t.titleSmallEmphasized.face(f.titleSmall, b),
        bodyLargeEmphasized = t.bodyLargeEmphasized.face(f.bodyLarge, b),
        bodyMediumEmphasized = t.bodyMediumEmphasized.face(f.bodyMedium, b),
        bodySmallEmphasized = t.bodySmallEmphasized.face(f.bodySmall, b),
        labelLargeEmphasized = t.labelLargeEmphasized.face(f.labelLarge, b),
        labelMediumEmphasized = t.labelMediumEmphasized.face(f.labelMedium, b),
        labelSmallEmphasized = t.labelSmallEmphasized.face(f.labelSmall, b),
    )
}

/**
 * The active [DesignLanguage] (Material 3 Expressive by default) applied to Material 3, with colours from
 * [appColorScheme]. Light, dark or system comes from Settings, unless a named theme picks it. [forceDark] overrides
 * both (the editor uses it). Lives in the editor module so the app shares it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OtsTheme(forceDark: Boolean? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { appPrefs(context) }
    var settings by remember { mutableStateOf(DesignSettings.read(prefs)) }
    // Settings changes things from another activity; follow it live.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ -> settings = DesignSettings.read(p) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val lang = settings.language
    val dark = forceDark ?: settings.palette()?.dark ?: when (settings.mode) {
        DesignConfig.ThemeMode.System -> isSystemInDarkTheme()
        DesignConfig.ThemeMode.Light -> false
        DesignConfig.ThemeMode.Dark -> true
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val bars = WindowInsetsControllerCompat(window, view)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }
    val colors = remember(settings, dark, wallpaperTick.intValue) { appColorScheme(context, dark, settings) }
    MaterialExpressiveTheme(
        colorScheme = colors.animated(),
        motionScheme = if (lang.expressiveMotion) MotionScheme.expressive() else MotionScheme.standard(),
        shapes = lang.shapes,
        typography = remember(lang) { flexTypography(lang.type) },
    ) {
        CompositionLocalProvider(LocalDesign provides lang, content = content)
    }
}

/** Fades between schemes over 350ms so switching themes or colours doesn't snap. From Solene's Theme.kt. */
@Composable
private fun ColorScheme.animated(): ColorScheme = copy(
    primary = primary.animated(), onPrimary = onPrimary.animated(),
    primaryContainer = primaryContainer.animated(), onPrimaryContainer = onPrimaryContainer.animated(),
    inversePrimary = inversePrimary.animated(),
    secondary = secondary.animated(), onSecondary = onSecondary.animated(),
    secondaryContainer = secondaryContainer.animated(), onSecondaryContainer = onSecondaryContainer.animated(),
    tertiary = tertiary.animated(), onTertiary = onTertiary.animated(),
    tertiaryContainer = tertiaryContainer.animated(), onTertiaryContainer = onTertiaryContainer.animated(),
    background = background.animated(), onBackground = onBackground.animated(),
    surface = surface.animated(), onSurface = onSurface.animated(),
    surfaceVariant = surfaceVariant.animated(), onSurfaceVariant = onSurfaceVariant.animated(),
    surfaceTint = surfaceTint.animated(),
    inverseSurface = inverseSurface.animated(), inverseOnSurface = inverseOnSurface.animated(),
    error = error.animated(), onError = onError.animated(),
    errorContainer = errorContainer.animated(), onErrorContainer = onErrorContainer.animated(),
    outline = outline.animated(), outlineVariant = outlineVariant.animated(),
    scrim = scrim.animated(),
    surfaceBright = surfaceBright.animated(), surfaceDim = surfaceDim.animated(),
    surfaceContainer = surfaceContainer.animated(),
    surfaceContainerHigh = surfaceContainerHigh.animated(), surfaceContainerHighest = surfaceContainerHighest.animated(),
    surfaceContainerLow = surfaceContainerLow.animated(), surfaceContainerLowest = surfaceContainerLowest.animated(),
)

@Composable
private fun Color.animated(): Color = animateColorAsState(this, tween(350), label = "colorScheme").value

/**
 * The label of a button, chip or segment that has to share its width. It wraps at spaces up to [maxLines] lines,
 * and when a word still doesn't fit (a big system font in a narrow segment) it steps the size down instead of
 * splitting the word or cutting it off. Only when even the smallest size doesn't fit does the end get an ellipsis.
 * At normal font sizes it is plain Text.
 */
@Composable
fun ButtonText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    textAlign: TextAlign = TextAlign.Center,
    style: TextStyle = LocalTextStyle.current,
) {
    Text(
        text, modifier, textAlign = textAlign, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = style,
        autoSize = if (style.fontSize.isSp) WholeWords(style.fontSize) else null,
    )
}

/** The biggest size, from [max] down to 60% of it, at which nothing overflows and no word is split across lines. */
private data class WholeWords(val max: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var size = max.value
        while (size > max.value * 0.6f) {
            val layout = performLayout(constraints, text, size.sp)
            val split = (0 until layout.lineCount - 1).any { splitsWord(text, layout.getLineEnd(it)) }
            if (!layout.hasVisualOverflow && !split) break
            size -= 1f
        }
        return size.sp
    }
}

/** True when a line ending at [end] breaks inside a word rather than at a space or a hyphen. */
fun splitsWord(text: CharSequence, end: Int): Boolean =
    end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
