package com.example.ui.theme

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

val InterFontFamily = FontFamily(Font(R.font.inter, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
val FrauncesFontFamily = FontFamily(Font(R.font.fraunces, FontWeight.Normal))

enum class ThemeFontStyle { SANS, MONO, SERIF }

@Immutable
data class PromptThemeSpec(
    val id: String,
    val name: String,
    val description: String,
    val isDark: Boolean,
    val fontStyle: ThemeFontStyle,
    val cornerRadius: Dp,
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

/**
 * All 15 authentic designs ported verbatim from PromptOptimizer's shared/theme.css.
 */
val PROMPT_THEMES: List<PromptThemeSpec> = listOf(
    PromptThemeSpec(
        id = "dark", name = "Ink", description = "Dark · slate, steel blue", isDark = true,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 12.dp,
        canvas = Color(0xFF0B0D12), surface = Color(0xFF12151C), raised = Color(0xFF1A1E28), sunken = Color(0xFF08090D),
        textPrimary = Color(0xFFECEFF5), textSecondary = Color(0xFFACB4C5), border = Color(0xFF282E3B),
        accent = Color(0xFF3B72C4), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF8FB4E8),
        success = Color(0xFF34D399), warning = Color(0xFFFBBF24), danger = Color(0xFFF87171)
    ),
    PromptThemeSpec(
        id = "terminal", name = "Terminal", description = "Dark · phosphor green, monospace", isDark = true,
        fontStyle = ThemeFontStyle.MONO, cornerRadius = 4.dp,
        canvas = Color(0xFF080B08), surface = Color(0xFF0E130E), raised = Color(0xFF151C15), sunken = Color(0xFF050705),
        textPrimary = Color(0xFFD6E8D2), textSecondary = Color(0xFF9EB79B), border = Color(0xFF253525),
        accent = Color(0xFF4FBF63), onAccent = Color(0xFF04130A), accentFg = Color(0xFF7BD88B),
        success = Color(0xFF4FBF63), warning = Color(0xFFE0B84A), danger = Color(0xFFEF8277)
    ),
    PromptThemeSpec(
        id = "ember", name = "Ember", description = "Dark · warm charcoal, burnt orange", isDark = true,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 10.dp,
        canvas = Color(0xFF110E0C), surface = Color(0xFF191512), raised = Color(0xFF221D19), sunken = Color(0xFF0C0A08),
        textPrimary = Color(0xFFF2EAE2), textSecondary = Color(0xFFBFB2A6), border = Color(0xFF332B25),
        accent = Color(0xFFB8531B), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFFF0A56E),
        success = Color(0xFF4CC38A), warning = Color(0xFFE6C14F), danger = Color(0xFFF28B82)
    ),
    PromptThemeSpec(
        id = "harbor", name = "Harbor", description = "Dark · deep teal, soft corners", isDark = true,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 16.dp,
        canvas = Color(0xFF071214), surface = Color(0xFF0C1C1F), raised = Color(0xFF122A2E), sunken = Color(0xFF040C0E),
        textPrimary = Color(0xFFE3F1F0), textSecondary = Color(0xFFA9C2C1), border = Color(0xFF1F3C41),
        accent = Color(0xFF17807C), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF5CCAC4),
        success = Color(0xFF52D68F), warning = Color(0xFFF2C14E), danger = Color(0xFFF58A80)
    ),
    PromptThemeSpec(
        id = "contrast", name = "Contrast", description = "Dark · black and white, high legibility", isDark = true,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 2.dp,
        canvas = Color(0xFF000000), surface = Color(0xFF080808), raised = Color(0xFF141414), sunken = Color(0xFF000000),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFE0E0E0), border = Color(0xFF8C8C8C),
        accent = Color(0xFFFFFFFF), onAccent = Color(0xFF000000), accentFg = Color(0xFFFFFFFF),
        success = Color(0xFF4DFF9C), warning = Color(0xFFFFE14D), danger = Color(0xFFFF7B7B)
    ),
    PromptThemeSpec(
        id = "amethyst", name = "Amethyst", description = "Dark · deep violet, elegant serif", isDark = true,
        fontStyle = ThemeFontStyle.SERIF, cornerRadius = 14.dp,
        canvas = Color(0xFF0D0915), surface = Color(0xFF16101F), raised = Color(0xFF1F182B), sunken = Color(0xFF08050E),
        textPrimary = Color(0xFFF0E8FA), textSecondary = Color(0xFFBAABD1), border = Color(0xFF342748),
        accent = Color(0xFFA855F7), onAccent = Color(0xFF0D0915), accentFg = Color(0xFFD6B4FC),
        success = Color(0xFF4ADE80), warning = Color(0xFFFDE047), danger = Color(0xFFFB7185)
    ),
    PromptThemeSpec(
        id = "midnight", name = "Midnight", description = "Dark · rich indigo, gold accent", isDark = true,
        fontStyle = ThemeFontStyle.SERIF, cornerRadius = 16.dp,
        canvas = Color(0xFF060915), surface = Color(0xFF0C1428), raised = Color(0xFF121F3A), sunken = Color(0xFF03060D),
        textPrimary = Color(0xFFF0EBE0), textSecondary = Color(0xFFC2B499), border = Color(0xFF2A3248),
        accent = Color(0xFFF59E0B), onAccent = Color(0xFF060915), accentFg = Color(0xFFFDE68A),
        success = Color(0xFF34D399), warning = Color(0xFFFBBF24), danger = Color(0xFFF87171)
    ),
    PromptThemeSpec(
        id = "aurora", name = "Aurora", description = "Dark · teal-cyan, technical mono", isDark = true,
        fontStyle = ThemeFontStyle.MONO, cornerRadius = 6.dp,
        canvas = Color(0xFF051014), surface = Color(0xFF0A1F26), raised = Color(0xFF0F2D36), sunken = Color(0xFF030A0D),
        textPrimary = Color(0xFFD0F5EB), textSecondary = Color(0xFF8FD4C1), border = Color(0xFF18424D),
        accent = Color(0xFF06D6A0), onAccent = Color(0xFF02100C), accentFg = Color(0xFF5EF7CC),
        success = Color(0xFF06D6A0), warning = Color(0xFFFFB700), danger = Color(0xFFFF6B6B)
    ),
    PromptThemeSpec(
        id = "light", name = "Paper", description = "Light · crisp white, steel blue", isDark = false,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 12.dp,
        canvas = Color(0xFFF6F7F9), surface = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), sunken = Color(0xFFF1F3F6),
        textPrimary = Color(0xFF10131A), textSecondary = Color(0xFF434A56), border = Color(0xFFDDE1E8),
        accent = Color(0xFF2F62AE), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF27548F),
        success = Color(0xFF047857), warning = Color(0xFFB45309), danger = Color(0xFFDC2626)
    ),
    PromptThemeSpec(
        id = "manuscript", name = "Manuscript", description = "Light · cream, serif, oxblood", isDark = false,
        fontStyle = ThemeFontStyle.SERIF, cornerRadius = 6.dp,
        canvas = Color(0xFFF1EADB), surface = Color(0xFFFBF7EC), raised = Color(0xFFFFFDF6), sunken = Color(0xFFE9E0CC),
        textPrimary = Color(0xFF2A2118), textSecondary = Color(0xFF473D32), border = Color(0xFFD8CDB4),
        accent = Color(0xFF8C2F2B), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF862D29),
        success = Color(0xFF2F6B3A), warning = Color(0xFF8A5700), danger = Color(0xFFA12622)
    ),
    PromptThemeSpec(
        id = "sand", name = "Sand", description = "Light · warm stone, terracotta", isDark = false,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 18.dp,
        canvas = Color(0xFFEEE8E0), surface = Color(0xFFFAF8F4), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE6DFD5),
        textPrimary = Color(0xFF231F1B), textSecondary = Color(0xFF433D37), border = Color(0xFFDAD1C4),
        accent = Color(0xFFA8461F), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF813416),
        success = Color(0xFF2F6B4A), warning = Color(0xFF946100), danger = Color(0xFFB3261E)
    ),
    PromptThemeSpec(
        id = "glacier", name = "Glacier", description = "Light · cool grey, deep teal", isDark = false,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 8.dp,
        canvas = Color(0xFFE9F0F4), surface = Color(0xFFF7FAFC), raised = Color(0xFFFFFFFF), sunken = Color(0xFFDFE8EE),
        textPrimary = Color(0xFF0E1A22), textSecondary = Color(0xFF36444E), border = Color(0xFFD0DBE4),
        accent = Color(0xFF0F6483), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF0B5069),
        success = Color(0xFF0B7A55), warning = Color(0xFF9A5B00), danger = Color(0xFFC62828)
    ),
    PromptThemeSpec(
        id = "meadow", name = "Meadow", description = "Light · pale sage, forest green", isDark = false,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 14.dp,
        canvas = Color(0xFFECF1E7), surface = Color(0xFFF8FAF4), raised = Color(0xFFFFFFFF), sunken = Color(0xFFE3EADC),
        textPrimary = Color(0xFF17201A), textSecondary = Color(0xFF3A463D), border = Color(0xFFCFD9C6),
        accent = Color(0xFF2F6B3F), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF25572F),
        success = Color(0xFF1F7A44), warning = Color(0xFF8F5C00), danger = Color(0xFFB3261E)
    ),
    PromptThemeSpec(
        id = "rose", name = "Rose", description = "Light · blush pink, soft rounded", isDark = false,
        fontStyle = ThemeFontStyle.SANS, cornerRadius = 18.dp,
        canvas = Color(0xFFFFF1F3), surface = Color(0xFFFFFDFE), raised = Color(0xFFFFFFFF), sunken = Color(0xFFFDEEF2),
        textPrimary = Color(0xFF4A0E2A), textSecondary = Color(0xFF7A2D50), border = Color(0xFFF8BBD9),
        accent = Color(0xFFBE185D), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFFA01D4C),
        success = Color(0xFF047857), warning = Color(0xFFB45309), danger = Color(0xFFDC2626)
    ),
    PromptThemeSpec(
        id = "ochre", name = "Ochre", description = "Light · earthy clay, warm serif", isDark = false,
        fontStyle = ThemeFontStyle.SERIF, cornerRadius = 10.dp,
        canvas = Color(0xFFF5EFE6), surface = Color(0xFFFDFBF7), raised = Color(0xFFFFFFFF), sunken = Color(0xFFEDE4D7),
        textPrimary = Color(0xFF2D1F14), textSecondary = Color(0xFF4E3F30), border = Color(0xFFD8CCB8),
        accent = Color(0xFFA0522D), onAccent = Color(0xFFFFFFFF), accentFg = Color(0xFF813A20),
        success = Color(0xFF2F6B4A), warning = Color(0xFF8A5700), danger = Color(0xFFB3261E)
    )
)

fun findPromptTheme(id: String): PromptThemeSpec =
    PROMPT_THEMES.find { it.id == id } ?: PROMPT_THEMES.first()

private fun PromptThemeSpec.toColorScheme(): ColorScheme {
    val primaryContainer = accent.copy(alpha = if (isDark) 0.22f else 0.14f)
    return if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = primaryContainer,
            onPrimaryContainer = accentFg,
            secondary = accentFg,
            onSecondary = onAccent,
            secondaryContainer = raised,
            onSecondaryContainer = textPrimary,
            tertiary = success,
            background = canvas,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = raised,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = sunken,
            surfaceContainerLow = canvas,
            surfaceContainer = surface,
            surfaceContainerHigh = raised,
            surfaceContainerHighest = raised,
            outline = border,
            outlineVariant = border.copy(alpha = 0.6f),
            error = danger,
            onError = Color.Black
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = primaryContainer,
            onPrimaryContainer = accentFg,
            secondary = accentFg,
            onSecondary = onAccent,
            secondaryContainer = sunken,
            onSecondaryContainer = textPrimary,
            tertiary = success,
            background = canvas,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = sunken,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = surface,
            surfaceContainerLow = canvas,
            surfaceContainer = surface,
            surfaceContainerHigh = sunken,
            surfaceContainerHighest = sunken,
            outline = border,
            outlineVariant = border.copy(alpha = 0.7f),
            error = danger,
            onError = Color.White
        )
    }
}

private fun buildTypography(fontStyle: ThemeFontStyle): Typography {
    val displayFamily = when (fontStyle) {
        ThemeFontStyle.MONO -> JetBrainsMonoFontFamily
        ThemeFontStyle.SERIF -> FrauncesFontFamily
        ThemeFontStyle.SANS -> InterFontFamily
    }
    val bodyFamily = when (fontStyle) {
        ThemeFontStyle.MONO -> JetBrainsMonoFontFamily
        ThemeFontStyle.SERIF -> InterFontFamily
        ThemeFontStyle.SANS -> InterFontFamily
    }
    return Typography(
        headlineMedium = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
        titleLarge = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
        titleMedium = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        labelMedium = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
    )
}

@Composable
fun PromptOptimizerTheme(
    themeId: String,
    content: @Composable () -> Unit
) {
    val spec = findPromptTheme(themeId)
    val extended = ExtendedColors(
        canvas = spec.canvas,
        sunken = spec.sunken,
        raised = spec.raised,
        borderSubtle = spec.border,
        accentSoft = spec.accent.copy(alpha = if (spec.isDark) 0.16f else 0.10f),
        accentFg = spec.accentFg,
        success = spec.success,
        successSoft = spec.success.copy(alpha = 0.14f),
        warning = spec.warning,
        warningSoft = spec.warning.copy(alpha = 0.14f),
        danger = spec.danger,
        dangerSoft = spec.danger.copy(alpha = 0.14f)
    )
    val r = spec.cornerRadius
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((r * 0.35f).coerceAtLeast(2.dp)),
        small = RoundedCornerShape((r * 0.6f).coerceAtLeast(2.dp)),
        medium = RoundedCornerShape(r),
        large = RoundedCornerShape((r * 1.25f).coerceAtMost(24.dp)),
        extraLarge = RoundedCornerShape((r * 1.5f).coerceAtMost(28.dp))
    )

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = spec.toColorScheme(),
            typography = buildTypography(spec.fontStyle),
            shapes = shapes,
            content = content
        )
    }
}
