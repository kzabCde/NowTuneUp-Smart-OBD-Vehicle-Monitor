package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DigitalRingConfig
import com.nowtuneup.app.domain.model.PrimaryGaugePresentation
import com.nowtuneup.app.domain.model.primaryGaugePresentation
import com.nowtuneup.app.domain.model.primaryGaugeTypes

/** Presentation is derived from type, never from the editable sensor title. */
internal fun DashboardWidgetType.presentationLabel(): String = when (primaryGaugePresentation()) {
    PrimaryGaugePresentation.DIAL -> "Analog Gauge"
    PrimaryGaugePresentation.DIGITAL -> "Digital Gauge"
    null -> when (this) {
        DashboardWidgetType.LINE_CHART -> "Legacy Live Chart"
        DashboardWidgetType.DTC_CARD -> "DTC Status"
        DashboardWidgetType.SHIFT_LIGHT -> "Shift Light"
        else -> error("Unknown presentation")
    }
}

/** A library source must be an ordinary sensor gauge, never a chart or diagnostic utility. */
internal fun DashboardWidgetConfig.libraryGaugeType(): DashboardWidgetType? =
    if (pid < 0) null else primaryGaugeTypes.firstOrNull {
        it.primaryGaugePresentation() == type.primaryGaugePresentation() && type.primaryGaugePresentation() != null
    }

internal fun DashboardWidgetConfig.canDuplicateInEditor(): Boolean =
    type != DashboardWidgetType.LINE_CHART

/** Explicit conversion only. Leave imported aliases and automatic segments intact until edited. */
internal fun DashboardWidgetConfig.changeGaugePresentation(target: DashboardWidgetType): DashboardWidgetConfig {
    require(target.primaryGaugePresentation() != null ||
        (target == DashboardWidgetType.DTC_CARD && type == DashboardWidgetType.DTC_CARD)) {
        "Only Analog/Digital gauges and the existing DTC utility can be created in the editor"
    }
    val canonical = when (target.primaryGaugePresentation()) {
        PrimaryGaugePresentation.DIAL -> DashboardWidgetType.ANALOG
        PrimaryGaugePresentation.DIGITAL -> DashboardWidgetType.DIGITAL
        null -> target
    }
    val ring = if (canonical == DashboardWidgetType.DIGITAL &&
        type.primaryGaugePresentation() != PrimaryGaugePresentation.DIGITAL && digitalRing == null
    ) DigitalRingConfig() else digitalRing
    // Existing chart records are retained by the codec. An explicit conversion never creates a new chart.
    return copy(type = canonical, digitalRing = ring)
}
