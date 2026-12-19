package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppSettings

val InterFontFamily = FontFamily(Font(R.font.inter, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
val FrauncesFontFamily = FontFamily(Font(R.font.fraunces, FontWeight.Normal))

enum class ThemeFontStyle(val id: String, val label: String) {
    SANS("sans", "Sans"),
    SERIF("serif", "Serif"),
    MONO("mono", "Mono");

    companion object {
        fun fromId(id: String): ThemeFontStyle = entries.find { it.id == id } ?: SANS
    }
}

enum class ColorMode(val id: String, val label: String) {
    SYSTEM("system", "Follow phone"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromId(id: String): ColorMode = entries.find { it.id == id } ?: SYSTEM
    }
}

/** One side (light or dark) of a palette. */
@Immutable
data class ThemeColors(
    val canvas: Color,
    val surface: Color,
    val raised: Color,
    val sunken: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val accentFg: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

@Immutable
data class PromptPalette(
    val id: String,
    val name: String,
    val description: String,
    val cornerRadius: Dp,
    val light: ThemeColors,
    val dark: ThemeColors
)

/** A palette resolved to one side, used by the swatch preview and the Material scheme. */
@Immutable
data class PromptThemeSpec(
    val palette: PromptPalette,
    val isDark: Boolean
) {
    val id: String get() = palette.id
    val name: String get() = palette.name
    val colors: ThemeColors get() = if (isDark) palette.dark else palette.light
}

@Immutable
data class ExtendedColors(
    val canvas: Color,
    val sunken: Color,
    val raised: Color,
    val borderSubtle: Color,
    val accentSoft: Color,
    val accentFg: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        canvas = Color(0xFF0B0D12),
        sunken = Color(0xFF08090D),
        raised = Color(0xFF1A1E28),
        borderSubtle = Color(0x1AFFFFFF),
        accentSoft = Color(0x293B72C4),
        accentFg = Color(0xFF8FB4E8),
        success = Color(0xFF34D399),
        successSoft = Color(0x2234D399),
        warning = Color(0xFFFBBF24),
        warningSoft = Color(0x22FBBF24),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x22F87171)
    )
}

/** Spacing scale chosen in Settings → Display. Screens read it instead of hard-coding padding. */
@Immutable
data class Spacing(val screen: Dp, val card: Dp, val gap: Dp)

val ComfortableSpacing = Spacing(screen = 16.dp, card = 16.dp, gap = 12.dp)
val CompactSpacing = Spacing(screen = 12.dp, card = 12.dp, gap = 8.dp)
val LocalSpacing = staticCompositionLocalOf { ComfortableSpacing }

/**
 * Six palettes, each tuned in a light and a dark version so "Follow phone" always looks intentional.
 * Body text on surface meets WCAG AA (≥ 4.5:1) in every variant.
 */
val PROMPT_PALETTES: List<PromptPalette> = listOf(
    PromptPalette(
        id = "ink", name = "Ink", description = "Calm slate with steel blue", cornerRadius = 12.dp,
        light = ThemeColors(
            canvas = Color(0xFFF5F7FA), surface = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), sunken = Color(0xFFEEF1F5),
            textPrimary = Color(0xFF10131A), textSecondary = Color(0xFF4A5261), border = Color(0xFFDCE1E8),
            accent = Color(0xFF2F62AE), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF27548F),
            success = Color(0xFF047857), warning = Color(0xFFB45309), danger = Color(0xFFDC2626)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF0B0D12), surface = Color(0xFF12151C), raised = Color(0xFF1A1E28), sunken = Color(0xFF08090D),
            textPrimary = Color(0xFFECEFF5), textSecondary = Color(0xFFACB4C5), border = Color(0xFF282E3B),
            accent = Color(0xFF3B72C4), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF8FB4E8),
            success = Color(0xFF34D399), warning = Color(0xFFFBBF24), danger = Color(0xFFF87171)
        )
    ),
    PromptPalette(
        id = "ember_v6", name = "Ember", description = "Warm stone with burnt orange", cornerRadius = 14.dp,
        light = ThemeColors(
            canvas = Color(0xFFF4EFE9), surface = Color(0xFFFCFAF7), raised = Color(0xFFFFFFFF), sunken = Color(0xFFECE5DC),
            textPrimary = Color(0xFF231F1B), textSecondary = Color(0xFF524A42), border = Color(0xFFDDD3C6),
            accent = Color(0xFFA8461F), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF813416),
            success = Color(0xFF2F6B4A), warning = Color(0xFF946100), danger = Color(0xFFB3261E)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF110E0C), surface = Color(0xFF191512), raised = Color(0xFF221D19), sunken = Color(0xFF0C0A08),
            textPrimary = Color(0xFFF2EAE2), textSecondary = Color(0xFFBFB2A6), border = Color(0xFF332B25),
            accent = Color(0xFFD9692D), onAccent = Color(0xFF1A0D05), accentFg = Color(0xFFF0A56E),
            success = Color(0xFF4CC38A), warning = Color(0xFFE6C14F), danger = Color(0xFFF28B82)
        )
    ),
    PromptPalette(
        id = "harbor_v6", name = "Harbor", description = "Cool sea glass with deep teal", cornerRadius = 16.dp,
        light = ThemeColors(
            canvas = Color(0xFFEAF2F3), surface = Color(0xFFF8FBFB), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE0EBED),
            textPrimary = Color(0xFF0E1A1C), textSecondary = Color(0xFF3B4C50), border = Color(0xFFCFDDE0),
            accent = Color(0xFF0F6E6A), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF0B5754),
            success = Color(0xFF0B7A55), warning = Color(0xFF9A5B00), danger = Color(0xFFC62828)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF071214), surface = Color(0xFF0C1C1F), raised = Color(0xFF122A2E), sunken = Color(0xFF040C0E),
            textPrimary = Color(0xFFE3F1F0), textSecondary = Color(0xFFA9C2C1), border = Color(0xFF1F3C41),
            accent = Color(0xFF23A39D), onAccent = Color(0xFF021312), accentFg = Color(0xFF5CCAC4),
            success = Color(0xFF52D68F), warning = Color(0xFFF2C14E), danger = Color(0xFFF58A80)
        )
    ),
    PromptPalette(
        id = "amethyst_v6", name = "Amethyst", description = "Soft lavender with rich violet", cornerRadius = 14.dp,
        light = ThemeColors(
            canvas = Color(0xFFF4F1FA), surface = Color(0xFFFDFCFF), raised = Color(0xFFFFFFFF), sunken = Color(0xFFECE7F6),
            textPrimary = Color(0xFF1C1428), textSecondary = Color(0xFF4F4560), border = Color(0xFFDDD5EC),
            accent = Color(0xFF7C3AED), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF6527C9),
            success = Color(0xFF047857), warning = Color(0xFFB45309), danger = Color(0xFFDC2626)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF0D0915), surface = Color(0xFF16101F), raised = Color(0xFF1F182B), sunken = Color(0xFF08050E),
            textPrimary = Color(0xFFF0E8FA), textSecondary = Color(0xFFBAABD1), border = Color(0xFF342748),
            accent = Color(0xFFA872F5), onAccent = Color(0xFF12081F), accentFg = Color(0xFFD6B4FC),
            success = Color(0xFF4ADE80), warning = Color(0xFFFDE047), danger = Color(0xFFFB7185)
        )
    ),
    PromptPalette(
        id = "meadow_v6", name = "Meadow", description = "Pale sage with forest green", cornerRadius = 14.dp,
        light = ThemeColors(
            canvas = Color(0xFFEEF2EA), surface = Color(0xFFF9FBF6), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE4EBDD),
            textPrimary = Color(0xFF17201A), textSecondary = Color(0xFF414E44), border = Color(0xFFD1DBC8),
            accent = Color(0xFF2F6B3F), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF25572F),
            success = Color(0xFF1F7A44), warning = Color(0xFF8F5C00), danger = Color(0xFFB3261E)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF0A100B), surface = Color(0xFF111912), raised = Color(0xFF18231A), sunken = Color(0xFF060A07),
            textPrimary = Color(0xFFE4EEE2), textSecondary = Color(0xFFA9BBA8), border = Color(0xFF263528),
            accent = Color(0xFF5BAE6E), onAccent = Color(0xFF051208), accentFg = Color(0xFF8FD19E),
            success = Color(0xFF5BAE6E), warning = Color(0xFFE0B84A), danger = Color(0xFFEF8277)
        )
    ),
    PromptPalette(
        id = "contrast_v6", name = "Contrast", description = "Pure black and white, easiest to read", cornerRadius = 6.dp,
        light = ThemeColors(
            canvas = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), sunken = Color(0xFFF2F2F2),
            textPrimary = Color(0xFF000000), textSecondary = Color(0xFF262626), border = Color(0xFF595959),
            accent = Color(0xFF000000), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF000000),
            success = Color(0xFF006B2E), warning = Color(0xFF7A4A00), danger = Color(0xFFB00020)
        ),
        dark = ThemeColors(
            canvas = Color(0xFF000000), surface = Color(0xFF080808), raised = Color(0xFF141414), sunken = Color(0xFF000000),
            textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFE0E0E0), border = Color(0xFF8C8C8C),
            accent = Color(0xFFFFFFFF), onAccent = Color(0xFF000000), accentFg = Color(0xFFFFFFFF),
            success = Color(0xFF4DFF9C), warning = Color(0xFFFFE14D), danger = Color(0xFFFF7B7B)
        )
    )
)

/**
 * Pre-v6 theme ids → (new palette, was it dark). Keeps returning users on a matching look.
 * New palette ids carry a _v6 suffix so an old "harbor" (always dark) is never mistaken for the new two-sided one.
 */
private val LEGACY_THEMES: Map<String, Pair<String, Boolean>> = mapOf(
    "dark" to ("ink" to true), "light" to ("ink" to false),
    "terminal" to ("meadow_v6" to true), "aurora" to ("harbor_v6" to true),
    "ember" to ("ember_v6" to true), "sand" to ("ember_v6" to false), "ochre" to ("ember_v6" to false),
    "manuscript" to ("ember_v6" to false), "harbor" to ("harbor_v6" to true), "glacier" to ("harbor_v6" to false),
    "amethyst" to ("amethyst_v6" to true), "midnight" to ("amethyst_v6" to true), "rose" to ("amethyst_v6" to false),
    "meadow" to ("meadow_v6" to false), "contrast" to ("contrast_v6" to true)
)

fun findPalette(id: String): PromptPalette {
    val paletteId = PROMPT_PALETTES.find { it.id == id }?.id ?: LEGACY_THEMES[id]?.first ?: "ink"
    return PROMPT_PALETTES.first { it.id == paletteId }
}

/** True when the stored id is a pre-v6 theme, whose light/dark choice was baked into the theme itself. */
fun legacyThemeIsDark(id: String): Boolean? =
    if (PROMPT_PALETTES.any { it.id == id }) null else LEGACY_THEMES[id]?.second

@Composable
fun resolveThemeSpec(settings: AppSettings): PromptThemeSpec {
    val systemDark = isSystemInDarkTheme()
    val dark = legacyThemeIsDark(settings.themeId) ?: when (ColorMode.fromId(settings.colorMode)) {
        ColorMode.SYSTEM -> systemDark
        ColorMode.LIGHT -> false
        ColorMode.DARK -> true
    }
    return PromptThemeSpec(findPalette(settings.themeId), dark)
}

private fun PromptThemeSpec.toColorScheme(): ColorScheme {
    val c = colors
    val primaryContainer = c.accent.copy(alpha = if (isDark) 0.22f else 0.14f)
    return if (isDark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            primaryContainer = primaryContainer, onPrimaryContainer = c.accentFg,
            secondary = c.accentFg, onSecondary = c.onAccent,
            secondaryContainer = c.raised, onSecondaryContainer = c.textPrimary,
            tertiary = c.success,
            background = c.canvas, onBackground = c.textPrimary,
            surface = c.surface, onSurface = c.textPrimary,
            surfaceVariant = c.raised, onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.sunken, surfaceContainerLow = c.canvas,
            surfaceContainer = c.surface, surfaceContainerHigh = c.raised, surfaceContainerHighest = c.raised,
            outline = c.border, outlineVariant = c.border.copy(alpha = 0.6f),
            error = c.danger, onError = Color.Black
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent,
            primaryContainer = primaryContainer, onPrimaryContainer = c.accentFg,
            secondary = c.accentFg, onSecondary = c.onAccent,
            secondaryContainer = c.sunken, onSecondaryContainer = c.textPrimary,
            tertiary = c.success,
            background = c.canvas, onBackground = c.textPrimary,
            surface = c.surface, onSurface = c.textPrimary,
            surfaceVariant = c.sunken, onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.canvas,
            surfaceContainer = c.surface, surfaceContainerHigh = c.sunken, surfaceContainerHighest = c.sunken,
            outline = c.border, outlineVariant = c.border.copy(alpha = 0.7f),
            error = c.danger, onError = Color.White
        )
    }
}

/** Font size steps offered in Settings → Display. */
val FONT_SCALE_STEPS = listOf(0.9f, 1.0f, 1.1f, 1.2f, 1.35f)

private fun buildTypography(fontStyle: ThemeFontStyle, scale: Float): Typography {
    val displayFamily = when (fontStyle) {
        ThemeFontStyle.MONO -> JetBrainsMonoFontFamily
        ThemeFontStyle.SERIF -> FrauncesFontFamily
        ThemeFontStyle.SANS -> InterFontFamily
    }
    val bodyFamily = if (fontStyle == ThemeFontStyle.MONO) JetBrainsMonoFontFamily else InterFontFamily
    val s = scale.coerceIn(FONT_SCALE_STEPS.first(), FONT_SCALE_STEPS.last())
    fun style(family: FontFamily, weight: FontWeight, size: Float, line: Float) =
        TextStyle(fontFamily = family, fontWeight = weight, fontSize = (size * s).sp, lineHeight = (line * s).sp)
    return Typography(
        headlineMedium = style(displayFamily, FontWeight.Bold, 24f, 30f),
        headlineSmall = style(displayFamily, FontWeight.SemiBold, 20f, 26f),
        titleLarge = style(displayFamily, FontWeight.SemiBold, 20f, 26f),
        titleMedium = style(displayFamily, FontWeight.SemiBold, 16f, 22f),
        titleSmall = style(bodyFamily, FontWeight.SemiBold, 14f, 20f),
        bodyLarge = style(bodyFamily, FontWeight.Normal, 16f, 24f),
        bodyMedium = style(bodyFamily, FontWeight.Normal, 14f, 20f),
        bodySmall = style(bodyFamily, FontWeight.Normal, 12.5f, 18f),
        labelLarge = style(bodyFamily, FontWeight.SemiBold, 14f, 20f),
        labelMedium = style(bodyFamily, FontWeight.Medium, 12.5f, 17f),
        labelSmall = style(bodyFamily, FontWeight.Medium, 11.5f, 15f)
    )
}

@Composable
fun PromptOptimizerTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val spec = resolveThemeSpec(settings)
    val c = spec.colors
    val extended = ExtendedColors(
        canvas = c.canvas,
        sunken = c.sunken,
        raised = c.raised,
        borderSubtle = c.border,
        accentSoft = c.accent.copy(alpha = if (spec.isDark) 0.16f else 0.10f),
        accentFg = c.accentFg,
        success = c.success,
        successSoft = c.success.copy(alpha = 0.14f),
        warning = c.warning,
        warningSoft = c.warning.copy(alpha = 0.14f),
        danger = c.danger,
        dangerSoft = c.danger.copy(alpha = 0.14f)
    )
    val r = spec.palette.cornerRadius
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((r * 0.35f).coerceAtLeast(2.dp)),
        small = RoundedCornerShape((r * 0.6f).coerceAtLeast(2.dp)),
        medium = RoundedCornerShape(r),
        large = RoundedCornerShape((r * 1.25f).coerceAtMost(24.dp)),
        extraLarge = RoundedCornerShape((r * 1.5f).coerceAtMost(28.dp))
    )

    CompositionLocalProvider(
        LocalExtendedColors provides extended,
        LocalSpacing provides if (settings.compactSpacing) CompactSpacing else ComfortableSpacing
    ) {
        MaterialTheme(
            colorScheme = spec.toColorScheme(),
            typography = buildTypography(ThemeFontStyle.fromId(settings.fontStyleId), settings.fontScale),
            shapes = shapes,
            content = content
        )
    }
}
