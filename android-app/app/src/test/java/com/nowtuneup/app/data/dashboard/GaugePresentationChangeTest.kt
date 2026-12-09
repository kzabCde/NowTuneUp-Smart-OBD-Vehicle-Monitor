package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class GaugePresentationChangeTest {
    private val analog = DashboardWidgetConfig(
        id = "rpm", pid = 0x0C, type = DashboardWidgetType.ANALOG,
        title = "Custom RPM", unit = DisplayUnit.RPM, decimals = 0,
        canvasX = 2, canvasY = 3, canvasWidth = 5, canvasHeight = 7, zIndex = 4, locked = true,
        scaleMinimum = 0.0, scaleMaximum = 8000.0,
        threshold = WarningThreshold(warningHigh = 6000.0, criticalHigh = 7000.0),
        shiftLight = ShiftLightConfig(enabled = true, thresholdsRpm = listOf(4500.0, 5500.0)),
    )

    @Test fun explicitAnalogToDigitalPreservesTechnicalSettingsAndTitle() {
        val digital = analog.changeGaugePresentation(DashboardWidgetType.DIGITAL)
        assertEquals(analog.copy(type = DashboardWidgetType.DIGITAL, digitalRing = DigitalRingConfig()), digital)
        assertEquals("Digital Gauge", digital.type.presentationLabel())
        val edited = digital.copy(digitalRing = DigitalRingConfig(segmentCount = 48, showScaleLabels = false))
        val back = edited.changeGaugePresentation(DashboardWidgetType.ANALOG)
        assertEquals(edited.copy(type = DashboardWidgetType.ANALOG), back)
        assertEquals("Analog Gauge", back.type.presentationLabel())
        assertEquals(edited, back.changeGaugePresentation(DashboardWidgetType.DIGITAL))
    }

    @Test fun legacyTypesResolveToSameTwoPresentationNames() {
        listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.MINI_GAUGE).forEach {
            assertEquals("Analog Gauge", it.presentationLabel())
        }
        listOf(DashboardWidgetType.DIGITAL, DashboardWidgetType.DIGITAL_RING, DashboardWidgetType.PROGRESS).forEach {
            assertEquals("Digital Gauge", it.presentationLabel())
        }
        assertEquals("Legacy Live Chart", DashboardWidgetType.LINE_CHART.presentationLabel())
        assertEquals("DTC Status", DashboardWidgetType.DTC_CARD.presentationLabel())
    }

    @Test fun existingAutomaticDigitalRemainsAutomaticAndAliasesNormalizeOnlyOnExplicitConversion() {
        val automatic = analog.copy(type = DashboardWidgetType.DIGITAL)
        assertEquals(automatic, automatic.changeGaugePresentation(DashboardWidgetType.DIGITAL))
        val legacy = automatic.copy(type = DashboardWidgetType.DIGITAL_RING)
        assertEquals(automatic, legacy.changeGaugePresentation(DashboardWidgetType.DIGITAL))
        val mini = analog.copy(type = DashboardWidgetType.MINI_GAUGE)
        assertEquals(analog, mini.changeGaugePresentation(DashboardWidgetType.ANALOG))
    }

    @Test fun convertedGaugeSurvivesCodecRoundTripAndOtherOrientationIsUntouched() {
        val profile = DashboardDefaults.newProfile(id = "switch", name = "Switch")
        val converted = analog.changeGaugePresentation(DashboardWidgetType.DIGITAL)
        val changed = profile.copy(portrait = profile.portrait.copy(widgets = listOf(converted)),
            landscape = profile.landscape.copy(widgets = listOf(analog)))
        val restored = DashboardCodec.import(DashboardCodec.export(changed)).getOrThrow()
        assertEquals(changed.portrait, restored.portrait)
        assertEquals(changed.landscape, restored.landscape)
    }
}
