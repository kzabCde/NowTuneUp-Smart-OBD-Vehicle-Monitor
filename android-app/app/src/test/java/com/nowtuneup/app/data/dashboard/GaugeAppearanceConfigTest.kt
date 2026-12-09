package com.nowtuneup.app.data.dashboard

import com.google.gson.JsonParser
import com.nowtuneup.app.data.obd.pid.DerivedPids
import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeColorScheme
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.ThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GaugeAppearanceConfigTest {
    @Test
    fun defaultAppearanceUsesGraphiteBlueAndDerivesTheFaceFromTheAppTheme() {
        val graphite = ThemeConfig()
        val daylight = graphite.copy(
            background = 0xFFF5F6F8,
            card = 0xFFFFFFFF,
            text = 0xFF17202D,
            secondary = 0xFF586474,
            border = 0xFF7B8490,
        )
        val saved = DashboardPreferences().gaugeAppearance
        val darkGauge = GaugeAppearanceResolver.resolve(saved, graphite)
        val lightGauge = GaugeAppearanceResolver.resolve(saved, daylight)

        assertEquals(GaugePalette.GRAPHITE_BLUE, saved.palette)
        assertEquals(0xFF4F8EF7, darkGauge.colors.accent)
        assertEquals(darkGauge.colors.accent, lightGauge.colors.accent)
        assertEquals(graphite.card, darkGauge.colors.background)
        assertEquals(daylight.card, lightGauge.colors.background)
        assertNotEquals(darkGauge.colors.numericValue, lightGauge.colors.numericValue)
        assertEquals(GaugeNumberFont.TECHNICAL, darkGauge.numberFont)
        assertEquals(100, darkGauge.numberScalePercent)
        assertEquals(GaugeNumberWeight.BOLD, darkGauge.numberWeight)
        assertEquals(darkGauge, GaugeAppearanceResolver.resolve(saved, graphite))
    }

    @Test
    fun numberScaleIsClampedAndRoundedBeforeResolvingAppearance() {
        val cases = listOf(Int.MIN_VALUE to 80, 82 to 80, 83 to 85, 100 to 100, 138 to 140, Int.MAX_VALUE to 140)
        for ((raw, expected) in cases) {
            val appearance = GaugeAppearanceConfig(numberScalePercent = raw)
            val normalized = appearance.normalized()

            assertEquals("Scale for $raw", expected, normalized.numberScalePercent)
            assertEquals(normalized, normalized.normalized())
            assertEquals(expected, GaugeAppearanceResolver.resolve(appearance, ThemeConfig()).numberScalePercent)
        }
    }

    @Test
    fun validGlobalCustomColorsAndTypographyResolveTogether() {
        val saved = GaugeAppearanceConfig(
            palette = GaugePalette.CUSTOM,
            customColors = customColors,
            numberFont = GaugeNumberFont.MODERN,
            numberScalePercent = 115,
            numberWeight = GaugeNumberWeight.MEDIUM,
        )
        val resolved = GaugeAppearanceResolver.resolve(saved, ThemeConfig())

        assertTrue(customColors.isValid())
        assertEquals(saved, saved.normalized())
        assertEquals(customColors, resolved.colors)
        assertEquals(GaugeNumberFont.MODERN, resolved.numberFont)
        assertEquals(115, resolved.numberScalePercent)
        assertEquals(GaugeNumberWeight.MEDIUM, resolved.numberWeight)
    }

    @Test
    fun incompleteInvalidAndFutureAppearanceConfigurationsHaveDeterministicFallbacks() {
        val invalid = customColors.copy(numericValue = 0x00123456)
        val outOfRange = customColors.copy(accent = 0x1FFFFFFFF)
        assertFalse(invalid.isValid())
        assertFalse(outOfRange.isValid())

        val theme = ThemeConfig(card = -1L)
        val defaults = GaugeAppearanceConfig()
        val resolvedDefault = GaugeAppearanceResolver.resolve(defaults, theme)
        assertTrue(resolvedDefault.colors.isValid())
        for (colors in listOf(null, invalid, outOfRange)) {
            val invalidAppearance = defaults.copy(palette = GaugePalette.CUSTOM, customColors = colors)
            val recovered = invalidAppearance.normalized()
            assertEquals(GaugePalette.GRAPHITE_BLUE, recovered.palette)
            assertEquals(recovered, recovered.normalized())
            assertEquals(resolvedDefault, GaugeAppearanceResolver.resolve(invalidAppearance, theme))
        }

        val future = defaults.copy(schemaVersion = 2, palette = GaugePalette.CUSTOM, customColors = customColors)
        assertEquals(defaults, future.normalized())
    }

    @Test
    fun baselineDashboardExportRetainsBothOrientationsAndPollingDemand() {
        // Generated using DashboardCodec.export from production v1.19.5 main at 5b62494.
        val json = checkNotNull(javaClass.getResource("/dashboards/mixed-gauges-v1.19.5.json")).readText()
        val dashboard = DashboardCodec.import(json).getOrThrow()
        val appearance = GaugeAppearanceConfig(palette = GaugePalette.CUSTOM, customColors = customColors)
        val updatedPreferences = DashboardPreferences(selectedDashboardId = dashboard.id).copy(gaugeAppearance = appearance)
        val resolved = GaugeAppearanceResolver.resolve(updatedPreferences.gaugeAppearance, updatedPreferences.theme)
        val dial = dashboard.portrait.widgets.first()
        val ring = dashboard.landscape.widgets.last()

        assertEquals(dashboard.id, updatedPreferences.selectedDashboardId)
        assertEquals(customColors, resolved.colors)
        assertNotEquals(dial.colors.value, resolved.colors.numericValue)
        assertNotEquals(checkNotNull(ring.digitalRing).digitColor, resolved.colors.numericValue)
        val exported = DashboardCodec.export(dashboard)
        assertEquals(JsonParser.parseString(json), JsonParser.parseString(exported))
        val reopened = DashboardCodec.import(exported).getOrThrow()
        assertEquals(dashboard, reopened)

        val rpm = StandardPids.ENGINE_RPM
        val speed = 0x0D
        val coolant = 0x05
        assertEquals(setOf(rpm, speed, coolant), dashboardPollingDemand(reopened, true, false, false, false))
        assertEquals(setOf(rpm, coolant, DerivedPids.TURBO_PRESSURE), dashboardPollingDemand(reopened, true, true, false, false))
        assertEquals(setOf(rpm, coolant), dashboardPollingDemand(reopened, false, false, false, false))
    }

    private val customColors = GaugeColorScheme(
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
