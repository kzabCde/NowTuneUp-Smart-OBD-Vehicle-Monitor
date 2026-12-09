package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class PerWidgetGaugeColorsTest {
    private val theme = ThemeConfig()
    private val legacy = GaugeAppearanceConfig(palette = GaugePalette.AMBER, numberScalePercent = 125)
    private val shared = GaugeAppearanceResolver.resolve(legacy, theme)
    private val rpm = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }
    private val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }
    private val red = shared.colors.copy(bezel = 0xFFFF0000, background = 0xFF111111)
    private val blue = shared.colors.copy(bezel = 0xFF0000FF, background = 0xFF222222)

    @Test fun individualColorsOverrideOnlyColorAndSurviveTypeSwitch() {
        val a = rpm.copy(gaugeColors = red)
        val b = speed.copy(gaugeColors = blue)
        assertEquals(shared.copy(colors = red), shared.forWidget(a))
        assertEquals(shared.copy(colors = blue), shared.forWidget(b))
        assertEquals(shared, shared.forWidget(rpm))
        assertEquals(red, a.changeGaugePresentation(DashboardWidgetType.DIGITAL).gaugeColors)
        assertEquals(legacy.palette, legacy.resetSharedAppearance().palette)
        val updated = GaugeAppearanceResolver.resolve(legacy.copy(numberScalePercent = 140), theme)
        assertEquals(140, updated.forWidget(a).numberScalePercent)
        assertEquals(red, updated.forWidget(a).colors)
    }

    @Test fun exportImportPreservesIndependentColorsAndRejectsInvalidArgb() {
        val p = DashboardDefaults.newProfile(id = "colors", name = "Colors")
        val a = rpm.copy(gaugeColors = red)
        val b = speed.copy(gaugeColors = blue, canvasX = 6)
        val profile = p.copy(portrait = p.portrait.copy(widgets = listOf(a, b)),
            landscape = p.landscape.copy(widgets = listOf(rpm)))
        val decoded = DashboardCodec.import(DashboardCodec.export(profile)).getOrThrow()
        assertEquals(profile.portrait, decoded.portrait)
        assertEquals(profile.landscape, decoded.landscape)
        assertNull(decoded.landscape.widgets.single().gaugeColors)
        val invalid = profile.copy(portrait = profile.portrait.copy(widgets = listOf(a.copy(gaugeColors = red.copy(bezel = 1)))))
        assertTrue(runCatching { DashboardCodec.import(DashboardCodec.export(invalid)).getOrThrow() }.isFailure)
    }
}
