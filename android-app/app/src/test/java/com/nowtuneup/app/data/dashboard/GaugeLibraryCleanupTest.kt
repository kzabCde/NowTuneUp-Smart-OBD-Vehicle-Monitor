package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class GaugeLibraryCleanupTest {
    private val chart = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }.copy(
        id = "legacy-chart", title = "Historical configuration", type = DashboardWidgetType.LINE_CHART,
        canvasX = 1, canvasY = 2, canvasWidth = 8, canvasHeight = 5,
        digitalRing = null, shiftLight = null,
    )

    @Test fun onlyPrimaryTypesAreLibraryGaugeSources() {
        val catalog = DashboardDefaults.widgetCatalog
        val gauges = catalog.mapNotNull { it.libraryGaugeType() }
        assertEquals(10, gauges.size)
        assertEquals(primaryGaugeTypes.toSet(), gauges.toSet())
        assertNull(chart.libraryGaugeType())
        assertNull(catalog.first { it.type == DashboardWidgetType.DTC_CARD }.libraryGaugeType())
        assertNull(chart.copy(type = DashboardWidgetType.SHIFT_LIGHT).libraryGaugeType())
        assertFalse(chart.canDuplicateInEditor())
        assertTrue(chart.copy(type = DashboardWidgetType.ANALOG).canDuplicateInEditor())
        assertTrue(DashboardDefaults.presets().flatMap { it.portrait.widgets + it.landscape.widgets }
            .none { it.type == DashboardWidgetType.LINE_CHART })
    }

    @Test fun chartCreationAndGaugeToChartConversionAreRejected() {
        val gauge = chart.copy(type = DashboardWidgetType.ANALOG)
        assertTrue(runCatching { gauge.changeGaugePresentation(DashboardWidgetType.LINE_CHART) }.isFailure)
        assertTrue(runCatching { chart.changeGaugePresentation(DashboardWidgetType.LINE_CHART) }.isFailure)
        assertTrue(runCatching { gauge.changeGaugePresentation(DashboardWidgetType.DTC_CARD) }.isFailure)
        val dtc = DashboardDefaults.widgetCatalog.first { it.type == DashboardWidgetType.DTC_CARD }
        assertEquals(dtc, dtc.changeGaugePresentation(DashboardWidgetType.DTC_CARD))
    }

    @Test fun legacyChartImportAndExportRetainBothLayoutsAndPollingDemand() {
        val original = DashboardDefaults.newProfile(id = "legacy", name = "Legacy")
        val profile = original.copy(portrait = original.portrait.copy(widgets = listOf(chart)),
            landscape = original.landscape.copy(widgets = listOf(chart.copy(title = "Landscape chart"))))
        val restored = DashboardCodec.import(DashboardCodec.export(profile)).getOrThrow()
        assertEquals(profile.portrait, restored.portrait)
        assertEquals(profile.landscape, restored.landscape)
        assertEquals(setOf(chart.pid), dashboardPollingDemand(restored, true, false, false, false))
        val converted = chart.changeGaugePresentation(DashboardWidgetType.DIGITAL)
        assertEquals(chart.copy(type = DashboardWidgetType.DIGITAL, digitalRing = DigitalRingConfig()), converted)
        val updated = restored.copy(portrait = restored.portrait.copy(widgets = listOf(converted)))
        assertEquals(restored.landscape, updated.landscape)
        assertEquals(dashboardPollingDemand(restored, true, false, false, false),
            dashboardPollingDemand(updated, true, false, false, false))
    }
}
