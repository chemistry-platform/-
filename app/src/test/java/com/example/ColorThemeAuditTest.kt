package com.example

import com.example.ui.theme.ARABIC_BLUE
import com.example.ui.theme.CAUTION_YELLOW
import com.example.ui.theme.CORRECT_GREEN
import com.example.ui.theme.ContrastMath
import com.example.ui.theme.DarkCanvas
import com.example.ui.theme.DarkSectionPalette
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ERROR_RED
import com.example.ui.theme.HighContrastDarkSectionPalette
import com.example.ui.theme.HighContrastLightSectionPalette
import com.example.ui.theme.HcDarkSurface
import com.example.ui.theme.HcLightSurface
import com.example.ui.theme.LightSectionAccentColors
import com.example.ui.theme.LightSectionPalette
import com.example.ui.theme.LightSurface
import com.example.ui.theme.OnAccentDarkText
import com.example.ui.theme.OnAccentLightText
import com.example.ui.theme.SectionAccentColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ColorThemeAuditTest {

    private fun resolveMainSourceRoot(): File {
        val candidates = listOf(
            File("app/src/main/java"),
            File("src/main/java")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate main/java directory from cwd=${File("").absolutePath}")
    }

    @Test
    fun sourceCodeContainsZeroGradientsZeroAlphaTintsAndZeroHardcodedComposeColorsOutsideTheme() {
        val root = resolveMainSourceRoot()
        val ktFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(ktFiles.isNotEmpty())

        val gradientRegex = Regex("Brush\\.(linear|radial|sweep)Gradient")
        val alphaCopyRegex = Regex("\\.copy\\(\\s*alpha\\s*=")
        val colorHexRegex = Regex("\\bColor\\(0x[0-9A-Fa-f]{6,8}\\)")

        val violations = mutableListOf<String>()
        for (file in ktFiles) {
            val normalizedPath = file.path.replace('\\', '/')
            val isThemeFile = normalizedPath.endsWith("/ui/theme/Color.kt") ||
                normalizedPath.endsWith("/ui/theme/Theme.kt")
            file.readLines().forEachIndexed { idx, line ->
                val lineNo = idx + 1
                if (gradientRegex.containsMatchIn(line)) {
                    violations += "$normalizedPath:$lineNo contains gradient: ${line.trim()}"
                }
                if (alphaCopyRegex.containsMatchIn(line)) {
                    violations += "$normalizedPath:$lineNo contains .copy(alpha=...): ${line.trim()}"
                }
                if (!isThemeFile && colorHexRegex.containsMatchIn(line)) {
                    violations += "$normalizedPath:$lineNo contains hardcoded Color(0x...): ${line.trim()}"
                }
            }
        }
        assertTrue("Change 4 flat-color violations found:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun sectionColorsAreVividMediumWithValidHslAndWcagContrastAndPreservedSemantics() {
        assertEquals(0xFF6CB4FFUL, ARABIC_BLUE.value shr 32)
        assertEquals(0xFFE5484DUL, ERROR_RED.value shr 32)
        assertEquals(0xFF3DD68CUL, CORRECT_GREEN.value shr 32)
        assertEquals(0xFFFFE9A0UL, CAUTION_YELLOW.value shr 32)

        assertEquals(7, SectionAccentColors.size)
        assertEquals(7, SectionAccentColors.toSet().size)
        SectionAccentColors.forEachIndexed { idx, color ->
            val lPct = ContrastMath.hslLightness(color) * 100.0
            val sPct = ContrastMath.hslSaturation(color) * 100.0
            assertTrue("Dark accent #$idx lightness $lPct% not in 50..62%", lPct in 49.9..62.1)
            assertTrue("Dark accent #$idx saturation $sPct% < 70%", sPct >= 70.0)
            assertTrue(
                "Dark accent #$idx contrast on DarkSurface < 4.5",
                ContrastMath.contrastRatio(color, DarkSurface) >= 4.5
            )
            assertTrue(
                "Dark accent #$idx contrast on DarkCanvas < 4.5",
                ContrastMath.contrastRatio(color, DarkCanvas) >= 4.5
            )
            assertTrue(
                "Dark text contrast on accent #$idx < 4.5",
                ContrastMath.contrastRatio(OnAccentDarkText, color) >= 4.5
            )
        }

        assertEquals(7, LightSectionAccentColors.size)
        assertEquals(7, LightSectionAccentColors.toSet().size)
        LightSectionAccentColors.forEachIndexed { idx, color ->
            assertTrue(
                "Light accent #$idx contrast on LightSurface < 4.5",
                ContrastMath.contrastRatio(color, LightSurface) >= 4.5
            )
            assertTrue(
                "White text contrast on Light accent #$idx < 4.5",
                ContrastMath.contrastRatio(OnAccentLightText, color) >= 4.5
            )
        }

        // Neutral card containers across all 4 palettes
        val palettes = listOf(
            DarkSectionPalette to DarkSurface,
            LightSectionPalette to LightSurface,
            HighContrastDarkSectionPalette to HcDarkSurface,
            HighContrastLightSectionPalette to HcLightSurface
        )
        for ((palette, surface) in palettes) {
            palette.allAccentColors().forEach { (kind, _) ->
                assertEquals("Container for $kind must equal neutral surface", surface, palette.styleFor(kind).container)
            }
        }
    }
}
