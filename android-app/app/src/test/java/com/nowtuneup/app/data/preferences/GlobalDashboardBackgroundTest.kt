package com.nowtuneup.app.data.preferences

import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.ThemeConfig
import org.junit.Assert.*
import org.junit.Test

class GlobalDashboardBackgroundTest {
    @Test fun themeDefaultAndCustomCanvasDoNotChangeGaugeFace() {
        val theme = ThemeConfig(background = 0xFFF5F6F8)
        val default = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), theme)
        val custom = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(dashboardBackground = 0xFF123456), theme)
        assertEquals(theme.background, default.canvasBackground())
        assertEquals(0xFF123456L, custom.canvasBackground())
        assertEquals(0xFF000000L, custom.canvasBackground(hudProjection = true))
        assertEquals(default.colors, custom.colors)
        assertEquals(default.numberFont, custom.numberFont)
    }

    @Test fun additiveFieldRoundTripsAndLeavesSiblingPreferencesIntact() {
        val before = DashboardPreferences(selectedDashboardId = "night", hudMirror = false,
            gaugeAppearance = GaugeAppearanceConfig(palette = GaugePalette.AMBER, numberScalePercent = 125))
        val updated = updateDashboardPreferencesJson(encodeDashboardPreferences(before)) {
            it.copy(gaugeAppearance = it.gaugeAppearance.copy(dashboardBackground = 0xFF234567))
        }
        val decoded = decodeDashboardPreferences(updated)
        assertEquals(before.copy(gaugeAppearance = before.gaugeAppearance.copy(dashboardBackground = 0xFF234567)), decoded)
        assertEquals(decoded, decodeDashboardPreferences(encodeDashboardPreferences(decoded)))
    }

    @Test fun missingInvalidAndFutureFieldsFallBackWithoutResettingOtherPreferences() {
        val values = listOf("", ",\"dashboardBackground\":null", ",\"dashboardBackground\":123",
            ",\"dashboardBackground\":\"bad\"", ",\"dashboardBackground\":4294967296")
        values.forEach { field ->
            val decoded = decodeDashboardPreferences("""{"selectedDashboardId":"saved","gaugeAppearance":{"schemaVersion":1,"palette":"CYAN"$field}}""")
            assertEquals("saved", decoded.selectedDashboardId)
            assertEquals(GaugePalette.CYAN, decoded.gaugeAppearance.palette)
            assertNull(decoded.gaugeAppearance.dashboardBackground)
        }
    }
}
