package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeColorScheme
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.ThemeConfig
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GaugePaletteTest {
    @Test
    fun builtInPalettesProvideDistinctOpaqueSchemesAndKeepTheirNamedAccents() {
        assertEquals(builtInPalettes + GaugePalette.CUSTOM, GaugePalette.entries.toSet())

        for (theme in themes) {
            val schemes = builtInPalettes.map { palette -> resolve(palette, theme) }
            assertEquals(builtInPalettes.size, schemes.distinct().size)
            assertTrue(schemes.all { it.isValid() })

            for ((palette, accent) in accentColors) {
                assertEquals("${theme.name} $palette accent", accent, resolve(palette, theme).accent)
            }

            val neutral = resolve(GaugePalette.MONOCHROME, theme).accent
            assertEquals(channel(neutral, 16), channel(neutral, 8))
            assertEquals(channel(neutral, 8), channel(neutral, 0))
        }

        for (palette in builtInPalettes) {
            assertNotEquals(
                "$palette face should adapt to daylight",
                resolve(palette, graphite).background,
                resolve(palette, daylight).background,
            )
        }
    }

    @Test
    fun stockDarkAndDaylightPalettesKeepReadingsLabelsScalesAndSegmentsLegible() {
        for (theme in themes) {
            for (palette in builtInPalettes) {
                val colors = resolve(palette, theme)
                val context = "${theme.name} $palette"
                assertContrast("$context numeric value", colors.numericValue, colors.background, 4.5)
                assertContrast("$context label", colors.label, colors.background, 4.5)
                assertContrast("$context scale", colors.scale, colors.background, 3.0)
                assertContrast("$context needle", colors.needle, colors.background, 3.0)
                assertContrast("$context active segment", colors.activeSegment, colors.background, 3.0)
                assertContrast("$context active and inactive segments", colors.activeSegment, colors.inactiveSegment, 3.0)
            }
        }
    }

    @Test
    fun warningAndCriticalRemainDistinctFromNormalColorsIncludingRedAndMonochrome() {
        for (theme in themes) {
            for (palette in builtInPalettes) {
                val colors = resolve(palette, theme)
                val context = "${theme.name} $palette"
                val ordinaryColors = setOf(colors.accent, colors.numericValue, colors.needle, colors.activeSegment)
                assertNotEquals("$context warning and critical", colors.warning, colors.critical)
                assertFalse("$context warning must differ from ordinary colors", colors.warning in ordinaryColors)
                assertFalse("$context critical must differ from ordinary colors", colors.critical in ordinaryColors)
                assertContrast("$context warning", colors.warning, colors.background, 3.0)
                assertContrast("$context critical", colors.critical, colors.background, 3.0)
            }
        }
    }

    @Test
    fun customColorsApplyToBothThemesOnlyWhenCustomIsSelected() {
        val appearance = GaugeAppearanceConfig(palette = GaugePalette.CUSTOM, customColors = custom)
        val motorsport = appearance.copy(palette = GaugePalette.MOTORSPORT_RED)

        assertEquals(custom, motorsport.normalized().customColors)
        for (theme in themes) {
            assertEquals(custom, GaugeAppearanceResolver.resolve(appearance, theme).colors)
            assertEquals(
                resolve(GaugePalette.MOTORSPORT_RED, theme),
                GaugeAppearanceResolver.resolve(motorsport, theme).colors,
            )
        }
    }

    @Test
    fun invalidCustomColorsFallbackWithoutDiscardingTypographyOrABuiltInSelection() {
        val appearance = GaugeAppearanceConfig(
            palette = GaugePalette.CUSTOM,
            numberFont = GaugeNumberFont.CLASSIC,
            numberScalePercent = 125,
            numberWeight = GaugeNumberWeight.REGULAR,
        )
        val invalid = custom.copy(needle = 0x80345678)

        for (colors in listOf(null, invalid)) {
            val damaged = appearance.copy(customColors = colors)
            val recovered = damaged.normalized()
            assertEquals(appearance.copy(palette = GaugePalette.GRAPHITE_BLUE), recovered)
            assertEquals(recovered, recovered.normalized())
            for (theme in themes) {
                val resolved = GaugeAppearanceResolver.resolve(damaged, theme)
                assertEquals(resolve(GaugePalette.GRAPHITE_BLUE, theme), resolved.colors)
                assertEquals(appearance.numberFont, resolved.numberFont)
                assertEquals(appearance.numberScalePercent, resolved.numberScalePercent)
                assertEquals(appearance.numberWeight, resolved.numberWeight)
            }
        }

        val emerald = appearance.copy(palette = GaugePalette.EMERALD, customColors = invalid)
        assertNull(emerald.normalized().customColors)
        assertEquals(GaugePalette.EMERALD, emerald.normalized().palette)
        assertEquals(
            resolve(GaugePalette.EMERALD, daylight),
            GaugeAppearanceResolver.resolve(emerald, daylight).colors,
        )
    }

    private fun resolve(palette: GaugePalette, theme: ThemeConfig): GaugeColorScheme =
        GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(palette = palette), theme).colors

    private fun assertContrast(context: String, foreground: Long, background: Long, minimum: Double) {
        val foregroundLuminance = luminance(foreground)
        val backgroundLuminance = luminance(background)
        val ratio = (maxOf(foregroundLuminance, backgroundLuminance) + 0.05) /
            (minOf(foregroundLuminance, backgroundLuminance) + 0.05)
        assertTrue("$context contrast should be at least $minimum:1, actual $ratio:1", ratio >= minimum)
    }

    private fun luminance(color: Long): Double =
        0.2126 * linearChannel(color, 16) + 0.7152 * linearChannel(color, 8) + 0.0722 * linearChannel(color, 0)

    private fun linearChannel(color: Long, shift: Int): Double {
        val srgb = channel(color, shift) / 255.0
        return if (srgb <= 0.04045) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }

    private fun channel(color: Long, shift: Int): Int = ((color shr shift) and 0xFF).toInt()

    private val graphite = ThemeConfig()
    private val daylight = graphite.copy(
        name = "Light",
        primary = 0xFF245FBA,
        secondary = 0xFF586474,
        background = 0xFFF5F6F8,
        card = 0xFFFFFFFF,
        text = 0xFF17202D,
        gaugeNeedle = 0xFF245FBA,
        gaugeTick = 0xFF586474,
        warning = 0xFF855300,
        critical = 0xFFB42332,
        success = 0xFF24734C,
        border = 0xFF7B8490,
    )
    private val themes = listOf(graphite, daylight)

    private val accentColors = mapOf(
        GaugePalette.GRAPHITE_BLUE to 0xFF4F8EF7,
        GaugePalette.MOTORSPORT_RED to 0xFFFF4545,
        GaugePalette.AMBER to 0xFFFFC400,
        GaugePalette.CYAN to 0xFF00C8FF,
        GaugePalette.EMERALD to 0xFF37D67A,
    )
    private val builtInPalettes = accentColors.keys + GaugePalette.MONOCHROME
    private val custom = GaugeColorScheme(
        accent = 0xFF35CECB,
        numericValue = 0xFFF5FDFF,
        needle = 0xFFE4C957,
        activeSegment = 0xFF35CECB,
        inactiveSegment = 0xFF223143,
        scale = 0xFFA6B9CF,
        label = 0xFFC9D9E8,
        background = 0xFF101923,
        bezel = 0xFF38516A,
        warning = 0xFFFFBC4E,
        critical = 0xFFFF5252,
    )
}
