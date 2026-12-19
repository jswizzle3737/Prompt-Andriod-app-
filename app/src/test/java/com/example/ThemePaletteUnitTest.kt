package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.ui.theme.FONT_SCALE_STEPS
import com.example.ui.theme.PROMPT_PALETTES
import com.example.ui.theme.ThemeColors
import com.example.ui.theme.findPalette
import com.example.ui.theme.legacyThemeIsDark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteUnitTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb).toDouble() / minOf(la, lb).toDouble()
    }

    private fun assertReadable(name: String, c: ThemeColors) {
        // WCAG AA: 4.5:1 for body text, 3:1 for large/bold UI text like button labels.
        assertTrue("$name body text", contrast(c.textPrimary, c.surface) >= 4.5)
        assertTrue("$name secondary text", contrast(c.textSecondary, c.surface) >= 4.5)
        assertTrue("$name button label", contrast(c.onAccent, c.accent) >= 4.5)
        assertTrue("$name accent text", contrast(c.accentFg, c.surface) >= 4.5)
    }

    @Test
    fun exactlySixPalettesWithUniqueIds() {
        assertEquals(6, PROMPT_PALETTES.size)
        assertEquals(6, PROMPT_PALETTES.map { it.id }.toSet().size)
    }

    @Test
    fun everyPaletteIsReadableInLightAndDark() {
        PROMPT_PALETTES.forEach { p ->
            assertReadable("${p.name} light", p.light)
            assertReadable("${p.name} dark", p.dark)
        }
    }

    @Test
    fun legacyThemesMapToNewPalettesAndKeepTheirLook() {
        assertEquals("ink", findPalette("dark").id)
        assertEquals(true, legacyThemeIsDark("dark"))
        assertEquals("ink", findPalette("light").id)
        assertEquals(false, legacyThemeIsDark("light"))
        assertEquals("ember_v6", findPalette("sand").id)
        assertEquals("amethyst_v6", findPalette("midnight").id)
        // Old ids that share a name with a new palette still count as legacy (they were always dark).
        assertEquals("harbor_v6", findPalette("harbor").id)
        assertEquals(true, legacyThemeIsDark("harbor"))
        assertEquals(true, legacyThemeIsDark("contrast"))
        // New ids are not legacy and resolve to themselves; unknown ids fall back to Ink.
        PROMPT_PALETTES.forEach { assertNull(legacyThemeIsDark(it.id)); assertEquals(it.id, findPalette(it.id).id) }
        assertEquals("ink", findPalette("does-not-exist").id)
    }

    @Test
    fun fontScaleStepsAreAscendingAndIncludeDefault() {
        assertTrue(FONT_SCALE_STEPS.zipWithNext().all { (a, b) -> b > a })
        assertTrue(1.0f in FONT_SCALE_STEPS)
    }
}
