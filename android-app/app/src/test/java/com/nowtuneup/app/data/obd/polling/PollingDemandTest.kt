package com.nowtuneup.app.data.obd.polling

import com.nowtuneup.app.data.dashboard.DashboardDefaults
import com.nowtuneup.app.data.dashboard.dashboardPollingDemand
import com.nowtuneup.app.data.obd.pid.DerivedPids
import com.nowtuneup.app.domain.model.ShiftLightConfig
import com.nowtuneup.app.domain.model.WarningThreshold
import org.junit.Assert.assertEquals
import org.junit.Test

class PollingDemandTest {
    private val rpm = 0x0C
    private val speed = 0x0D
    private val map = 0x0B
    private val baro = 0x33
    private val coolant = 0x05

    @Test fun physicalDependenciesAreDeduplicatedAndUnsupportedAreExcluded() {
        val pollable = setOf(rpm, speed, map, baro)
        val requested = setOf(rpm, map, DerivedPids.TURBO_PRESSURE, 0x99)
        assertEquals(setOf(rpm, map, baro), PhysicalPidDemand.resolve(requested, pollable))
        assertEquals(pollable, PhysicalPidDemand.resolve(null, pollable))
        assertEquals(emptySet<Int>(), PhysicalPidDemand.resolve(emptySet(), pollable))
        assertEquals(setOf(speed), PhysicalPidDemand.resolve(setOf(speed, DerivedPids.TURBO_PRESSURE), setOf(speed, map)))
        assertEquals(setOf(map, baro), PhysicalPidDemand.resolve(setOf(DerivedPids.TURBO_PRESSURE), setOf(map, baro)))
    }

    @Test fun orientationAndRouteDemandRetainOnlyVisibleWidgetsAndConfiguredAlerts() {
        val profile = DashboardDefaults.newProfile()
        val speedWidget = DashboardDefaults.widgetCatalog.first { it.pid == speed }
            .copy(shiftLight = ShiftLightConfig(true, listOf(3000.0, 4000.0), 5000.0))
        val coolantWidget = DashboardDefaults.widgetCatalog.first { it.pid == coolant }
            .copy(threshold = WarningThreshold(warningHigh = 105.0))
        val mapWidget = DashboardDefaults.widgetCatalog.first { it.pid == map }
        val configured = profile.copy(
            portrait = profile.portrait.copy(widgets = listOf(speedWidget, speedWidget.copy(id = "duplicate"))),
            landscape = profile.landscape.copy(widgets = listOf(coolantWidget, mapWidget)),
        )
        assertEquals(setOf(speed, rpm, coolant), dashboardPollingDemand(configured, true, false, false, false))
        assertEquals(setOf(coolant, map), dashboardPollingDemand(configured, true, true, false, false))
        assertEquals(setOf(coolant), dashboardPollingDemand(configured, false, false, false, false))
        assertEquals(null, dashboardPollingDemand(configured, false, false, true, false))
        assertEquals(null, dashboardPollingDemand(configured, false, false, false, true))
        assertEquals(emptySet<Int>(), dashboardPollingDemand(null, true, false, false, false))
    }

    @Test fun deletingWidgetDropsDemandUnlessAnotherConsumerNeedsIt() {
        val profile = DashboardDefaults.newProfile()
        val speedWidget = DashboardDefaults.widgetCatalog.first { it.pid == speed }
        val configured = profile.copy(portrait = profile.portrait.copy(widgets = listOf(speedWidget)))
        assertEquals(setOf(speed), dashboardPollingDemand(configured, true, false, false, false))
        assertEquals(emptySet<Int>(), dashboardPollingDemand(profile, true, false, false, false))
        assertEquals(null, dashboardPollingDemand(profile, true, false, false, true))
    }
}
