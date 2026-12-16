@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.openthinking.blankassistant.ui

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.openthinking.blankassistant.LocalShowDescriptions
import android.graphics.Color as AndroidColor

/*
 * Settings > Appearance, ported from Solene's AppearanceScreen.kt and ThemePickers.kt. Every change is saved at once
 * and OtsTheme recolours the whole app, so the preview card at the top shows the result.
 */

private typealias GroupRow = @Composable () -> Unit
private typealias Update = ((DesignSettings) -> DesignSettings) -> Unit

/** Seed colours offered next to the wallpaper, brand purple first. From Solene's Color.kt. */
private val Swatches = listOf(
    "Purple" to Color(DesignConfig.BRAND_SEED),
    "Rose" to Color(0xFFE8467C),
    "Coral" to Color(0xFFFF6F5B),
    "Amber" to Color(0xFFFFB300),
    "Lime" to Color(0xFF9CCC3C),
    "Teal" to Color(0xFF00A39A),
    "Sky" to Color(0xFF3BA7F5),
    "Indigo" to Color(0xFF3F51B5),
    "Violet" to Color(0xFF8E44EC),
    "Magenta" to Color(0xFFD81B9C),
    "Sand" to Color(0xFFC8A97E),
    "Graphite" to Color(0xFF5F6368),
)

private val Families = listOf(
    "Catppuccin" to listOf(
        ThemePreset.CatppuccinLatte, ThemePreset.CatppuccinFrappe, ThemePreset.CatppuccinMacchiato, ThemePreset.CatppuccinMocha,
    ),
    "Nord" to listOf(ThemePreset.Nord, ThemePreset.NordDark),
    "Gruvbox" to listOf(ThemePreset.GruvboxLight, ThemePreset.GruvboxDark),
    "Rosé Pine" to listOf(ThemePreset.RosePineDawn, ThemePreset.RosePine),
    "Solarized" to listOf(ThemePreset.SolarizedLight, ThemePreset.SolarizedDark),
    "More" to listOf(ThemePreset.Dracula, ThemePreset.TokyoNight, ThemePreset.Everforest),
)

@Composable
fun AppearanceSettings() {
    val context = LocalContext.current
    val prefs = remember { appPrefs(context) }
    var settings by remember { mutableStateOf(DesignSettings.read(prefs)) }
    val update: Update = { transform -> settings = transform(settings).also { it.write(prefs) } }
    val systemDark = isSystemInDarkTheme()
    val dark = settings.palette()?.dark ?: when (settings.mode) {
        DesignConfig.ThemeMode.System -> systemDark
        DesignConfig.ThemeMode.Light -> false
        DesignConfig.ThemeMode.Dark -> true
    }
    val s = settings
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Group(
            "Appearance",
            buildList<GroupRow> {
                add { PreviewCard() }
                add {
                    SwitchRow(
                        Icons.Rounded.Palette, "Named themes", "Catppuccin, Nord, Dracula and more, or your own colours.",
                        s.preset != null,
                    ) { on ->
                        val preset = if (!on) null else if (dark) ThemePreset.CatppuccinMocha else ThemePreset.CatppuccinLatte
                        update { it.copy(preset = preset) }
                    }
                }
                if (s.preset == null) {
                    add {
                        ChoiceRow("Theme", DesignConfig.ThemeMode.entries.map { it to it.label }, s.mode) { mode ->
                            update { it.copy(mode = mode) }
                        }
                    }
                    add {
                        SwitchRow(
                            Icons.Rounded.DarkMode, "Pure black",
                            "Uses true black in dark mode. This can save battery on some screens.", s.pureBlack,
                            enabled = s.mode != DesignConfig.ThemeMode.Light,
                        ) { on -> update { it.copy(pureBlack = on) } }
                    }
                }
            },
        )
        if (s.preset == null) SeedSettings(s, dark, update) else PresetPicker(s, update)
    }
}

/** Colour source, palette style and contrast for the seed colour engine. */
@Composable
private fun SeedSettings(s: DesignSettings, dark: Boolean, update: Update) {
    val context = LocalContext.current
    val wallpaper = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wallpaperSeed(context) else null }
    var picking by remember { mutableStateOf(false) }
    Group(
        "Colours",
        listOf<GroupRow>(
            {
                Titled("Colour") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (wallpaper != null) {
                            Swatch(Color(wallpaper), "Wallpaper", s.seed == null, Icons.Rounded.Wallpaper) { update { it.copy(seed = null) } }
                        }
                        Swatches.forEach { (name, color) ->
                            val argb = color.toArgb()
                            // Without a wallpaper colour, "no seed" means brand purple.
                            val selected = s.seed == argb || (wallpaper == null && s.seed == null && argb == DesignConfig.BRAND_SEED)
                            Swatch(color, name, selected) { update { it.copy(seed = argb) } }
                        }
                        val own = s.seed?.takeIf { seed -> Swatches.none { it.second.toArgb() == seed } }
                        Swatch(own?.let(::Color) ?: MaterialTheme.colorScheme.surfaceContainerHighest, "Pick a colour", own != null, Icons.Rounded.Colorize) {
                            picking = true
                        }
                    }
                }
            },
            {
                Titled("Style") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(DesignConfig.STYLES) { (style, name) ->
                            StyleTile(name, appColorScheme(context, dark, s.copy(style = style)), s.style == style) {
                                update { it.copy(style = style) }
                            }
                        }
                    }
                }
            },
            {
                ChoiceRow("Contrast", DesignConfig.Contrast.entries.map { it to it.label }, s.contrast) { contrast ->
                    update { it.copy(contrast = contrast) }
                }
            },
        ),
    )
    if (picking) {
        ColorPickerDialog(
            title = "Pick a colour",
            initial = Color(s.seed ?: wallpaper ?: DesignConfig.BRAND_SEED),
            onDismiss = { picking = false },
            onPick = { color ->
                picking = false
                update { it.copy(seed = color.toArgb()) }
            },
        )
    }
}

/** Named themes grouped by family, two tiles a row, then the user's own palette. */
@Composable
private fun PresetPicker(s: DesignSettings, update: Update) {
    // Until the user edits it, the custom palette starts as a copy of the theme they're on.
    val custom = s.custom ?: s.palette()?.toCustom() ?: return
    val familyRows = Families.map<Pair<String, List<ThemePreset>>, GroupRow> { (family, presets) ->
        {
            Titled(family) {
                presets.chunked(2).forEach { pair ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { preset ->
                            PresetTile(
                                name = preset.label.removePrefix(family).trim().ifEmpty { preset.label },
                                label = preset.label,
                                palette = preset.palette,
                                selected = preset == s.preset,
                                onClick = { update { it.copy(preset = preset) } },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    val customRow: GroupRow = {
        Titled("Custom") {
            PresetTile(
                name = "Custom",
                label = "Custom palette",
                palette = custom.palette(),
                selected = s.preset == ThemePreset.Custom,
                onClick = { update { it.copy(preset = ThemePreset.Custom, custom = custom) } },
                modifier = Modifier.fillMaxWidth(),
            )
            if (s.preset == ThemePreset.Custom) CustomPaletteEditor(custom) { edited -> update { it.copy(custom = edited) } }
        }
    }
    Group("Named themes", familyRows + customRow)
}

/** Light or dark base, then the four colours the user can set. Everything else is derived. */
@Composable
private fun CustomPaletteEditor(custom: CustomPalette, onChange: (CustomPalette) -> Unit) {
    Connected(listOf(false to "Light", true to "Dark"), custom.palette().dark) { dark ->
        val base = if (dark) ThemePreset.CatppuccinMocha else ThemePreset.CatppuccinLatte
        onChange(custom.copy(background = base.palette.background.toArgb()))
    }
    val colors = listOf<Triple<String, Int, (Int) -> CustomPalette>>(
        Triple("Background", custom.background) { custom.copy(background = it) },
        Triple("Primary", custom.primary) { custom.copy(primary = it) },
        Triple("Secondary", custom.secondary) { custom.copy(secondary = it) },
        Triple("Tertiary", custom.tertiary) { custom.copy(tertiary = it) },
    )
    var editing by remember { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxWidth()) {
        colors.forEachIndexed { index, (name, argb) -> ColorButton(name, Color(argb), Modifier.weight(1f)) { editing = index } }
    }
    colors.getOrNull(editing)?.let { (name, argb, set) ->
        ColorPickerDialog(name, Color(argb), onDismiss = { editing = -1 }, onPick = { editing = -1; onChange(set(it.toArgb())) })
    }
}

/** A small note drawn with the live theme. */
@Composable
private fun PreviewCard() {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = c.onPrimary) }
            Column(Modifier.weight(1f)) {
                Text("Groceries for Sunday", style = MaterialTheme.typography.titleMediumEmphasized)
                Text("Eggs, oat milk, basil and lemons", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("To-do", c.primaryContainer, c.onPrimaryContainer)
            Pill("Tomorrow, 9:00", c.secondaryContainer, c.onSecondaryContainer)
            Pill("Shopping", c.tertiaryContainer, c.onTertiaryContainer)
        }
    }
}

@Composable
private fun Pill(text: String, container: Color, content: Color) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = content,
    maxLines = 1,
    modifier = Modifier.background(container, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
)

/** A palette thumbnail: primary, secondary, tertiary and primary container in four quarters. */
@Composable
private fun StyleTile(name: String, scheme: ColorScheme, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        if (selected) 1f else 0.86f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "tileScale",
    )
    Column(
        modifier = Modifier
            .widthIn(min = 92.dp)
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) c.secondaryContainer else c.surfaceContainerHighest)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(60.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(if (selected) MaterialShapes.Cookie9Sided.toShape() else CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(Modifier.matchParentSize()) {
                Row(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(scheme.primary))
                    Box(Modifier.weight(1f).fillMaxHeight().background(scheme.secondary))
                }
                Row(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(scheme.tertiary))
                    Box(Modifier.weight(1f).fillMaxHeight().background(scheme.primaryContainer))
                }
            }
            if (selected) {
                Box(Modifier.size(26.dp).background(c.surface, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(name, style = MaterialTheme.typography.labelMedium, color = if (selected) c.onSecondaryContainer else c.onSurface, maxLines = 1)
    }
}

@Composable
private fun Swatch(color: Color, name: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = name }
            .then(if (selected) Modifier.border(3.dp, c.primary, CircleShape) else Modifier)
            .padding(6.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Box(Modifier.size(24.dp).background(c.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** A card painted in the theme's own page colour, with its name in its text colour and its accents as dots. */
@Composable
private fun PresetTile(name: String, label: String, palette: Palette, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.background)
            .border(if (selected) 3.dp else 1.dp, if (selected) c.primary else c.outlineVariant, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = label }
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 26.dp), // clear of the check in the corner
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(palette.primary, palette.secondary, palette.tertiary, palette.error, palette.muted).forEach {
                    Box(Modifier.size(14.dp).background(it, CircleShape))
                }
            }
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).size(24.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(16.dp)) }
        }
    }
}

/** A labelled colour circle that opens the picker. */
@Composable
private fun ColorButton(name: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClickLabel = "Change colour", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$name, #${color.toHex()}" }
            .padding(6.dp),
    ) {
        Box(Modifier.size(44.dp).border(1.dp, c.outline, CircleShape).padding(3.dp).background(color, CircleShape))
        ButtonText(name, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

/** Six hex digits, with or without a leading #. Anything else is null. */
private fun parseHex(text: String): Color? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || !digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return Color(0xFF000000 or digits.toLong(16))
}

private fun Color.toHex(): String = "%06X".format(toArgb() and 0xFFFFFF)

/** Hue, saturation and brightness sliders, a hex field and quick swatches. */
@Composable
private fun ColorPickerDialog(title: String, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val start = remember { FloatArray(3).also { AndroidColor.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    var hex by remember { mutableStateOf(initial.toHex()) }
    val color = Color.hsv(hue, sat, value)

    fun setHsv(h: Float = hue, s: Float = sat, v: Float = value, keepHex: Boolean = false) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        if (!keepHex) hex = Color.hsv(hue, sat, value).toHex()
    }
    fun setColor(picked: Color, keepHex: Boolean = false) {
        val hsv = FloatArray(3).also { AndroidColor.colorToHSV(picked.toArgb(), it) }
        setHsv(hsv[0], hsv[1], hsv[2], keepHex)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(64.dp).clip(MaterialTheme.shapes.large).background(color))
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { text ->
                            hex = text.take(7)
                            parseHex(hex)?.let { setColor(it, keepHex = true) }
                        },
                        label = { Text("Hex") },
                        prefix = { Text("#") },
                        singleLine = true,
                        isError = parseHex(hex) == null,
                        supportingText = if (parseHex(hex) == null) ({ Text("6 digits, like FF79C6") }) else null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                    )
                }
                GradientSlider("Hue", hue / 360f, Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 1f, 1f) })) { setHsv(h = it * 360f) }
                GradientSlider("Saturation", sat, Brush.horizontalGradient(listOf(Color.hsv(hue, 0f, value), Color.hsv(hue, 1f, value)))) {
                    setHsv(s = it)
                }
                GradientSlider("Brightness", value, Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue, sat, 1f)))) { setHsv(v = it) }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(Swatches) { (name, swatch) -> Swatch(swatch, name, swatch.toArgb() == color.toArgb()) { setColor(swatch) } }
                }
            }
        },
    )
}

/** A slider drawn over a gradient track that shows what moving it does. */
@Composable
private fun GradientSlider(label: String, value: Float, track: Brush, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(14.dp).clip(CircleShape).background(track))
            Slider(
                value = value,
                onValueChange = onChange,
                colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

// Group and SwitchRow below match Section and SettingRow in MainActivity's Settings, which are private there.
// ChoiceRow is shared with it.

/** A titled group of rows. Outer corners are big, the corners between rows are small, so they read as one list. */
@Composable
private fun Group(title: String, rows: List<GroupRow>) {
    val design = LocalDesign.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        rows.forEachIndexed { i, row ->
            val top = if (i == 0) design.heroCorner else design.joinCorner
            val bottom = if (i == rows.lastIndex) design.heroCorner else design.joinCorner
            Surface(
                shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) { row() }
        }
    }
}

@Composable
private fun Titled(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        content()
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .alpha(contentAlpha)
                .clip(MaterialShapes.Cookie6Sided.toShape())
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Column(Modifier.weight(1f).alpha(contentAlpha), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            if (LocalShowDescriptions.current) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit) =
    Titled(title) { Connected(options, selected, onChange) }

/** Connected toggle buttons, one per option, equal widths. Long labels wrap or shrink (see [ButtonText]). */
@Composable
private fun <T> Connected(options: List<Pair<T, String>>, selected: T, onChange: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, label) ->
            ToggleButton(
                checked = selected == value,
                onCheckedChange = { onChange(value) },
                modifier = Modifier.weight(1f),
                colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { ButtonText(label) }
        }
    }
}
