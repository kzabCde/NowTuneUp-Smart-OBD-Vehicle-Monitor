package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DigitalRingConfig
import com.nowtuneup.app.domain.model.PrimaryGaugePresentation
import com.nowtuneup.app.domain.model.primaryGaugePresentation

/** Presentation is derived from type, never from the editable sensor title. */
internal fun DashboardWidgetType.presentationLabel(): String = when (primaryGaugePresentation()) {
    PrimaryGaugePresentation.DIAL -> "Analog Gauge"
    PrimaryGaugePresentation.DIGITAL -> "Digital Gauge"
    null -> when (this) {
        DashboardWidgetType.LINE_CHART -> "Live Chart"
        DashboardWidgetType.DTC_CARD -> "DTC Status"
        DashboardWidgetType.SHIFT_LIGHT -> "Shift Light"
        else -> error("Unknown presentation")
    }
}

/** Explicit conversion only. Leave imported aliases and automatic segments intact until edited. */
internal fun DashboardWidgetConfig.changeGaugePresentation(target: DashboardWidgetType): DashboardWidgetConfig {
    val canonical = when (target.primaryGaugePresentation()) {
        PrimaryGaugePresentation.DIAL -> DashboardWidgetType.ANALOG
        PrimaryGaugePresentation.DIGITAL -> DashboardWidgetType.DIGITAL
        null -> target
    }
    val ring = if (canonical == DashboardWidgetType.DIGITAL &&
        type.primaryGaugePresentation() != PrimaryGaugePresentation.DIGITAL && digitalRing == null
    ) DigitalRingConfig() else digitalRing
    // A chart is still supported until M03. The editor owns its existing shift-light validation.
    return copy(type = canonical, digitalRing = ring)
}
