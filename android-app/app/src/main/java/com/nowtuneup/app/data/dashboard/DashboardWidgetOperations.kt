package com.nowtuneup.app.data.dashboard

import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DashboardLayout
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.primaryGaugePresentation

internal fun DashboardConfig.telemetryPids(): Set<Int> =
    (portrait.widgets + landscape.widgets).telemetryPids()

private fun List<DashboardWidgetConfig>.telemetryPids(): Set<Int> = buildSet {
    for (widget in this@telemetryPids) {
        if (widget.pid >= 0 && widget.type != DashboardWidgetType.DTC_CARD) add(widget.pid)
        if (widget.type.primaryGaugePresentation() != null && widget.shiftLight?.enabled == true) {
            add(StandardPids.ENGINE_RPM)
        }
    }
}

/** Null means all mutually supported readings. Alerts on the selected profile remain monitored
 * even off-screen; recording retains its existing all-supported capture contract. */
internal fun dashboardPollingDemand(
    profile: DashboardConfig?,
    dashboardVisible: Boolean,
    landscape: Boolean,
    liveDataVisible: Boolean,
    recording: Boolean,
): Set<Int>? {
    if (liveDataVisible || recording) return null
    if (profile == null) return emptySet()
    val visibleWidgets = if (!dashboardVisible) emptyList()
        else if (landscape) profile.landscape.widgets else profile.portrait.widgets
    val alertPids = (profile.portrait.widgets + profile.landscape.widgets)
        .filter { widget ->
            widget.pid >= 0 && widget.type != DashboardWidgetType.DTC_CARD &&
                with(widget.threshold) {
                    listOf(warningLow, warningHigh, criticalLow, criticalHigh).any { it?.isFinite() == true }
                }
        }.map { it.pid }
    return visibleWidgets.telemetryPids() + alertPids
}

/** Editing changes layout references only; telemetry and saved sessions are never touched. */
fun DashboardLayout.removeWidget(id: String): DashboardLayout = copy(widgets = widgets.filterNot { it.id == id })

fun DashboardLayout.moveWidget(id: String, offset: Int): DashboardLayout {
    val ordered = widgets.sortedBy { it.zIndex }.toMutableList()
    val index = ordered.indexOfFirst { it.id == id }
    if (index < 0) return this
    val target = (index + offset).coerceIn(0, ordered.lastIndex)
    if (index == target) return this
    ordered.add(target, ordered.removeAt(index))
    return copy(widgets = ordered.mapIndexed { position, widget -> widget.copy(zIndex = position) })
}

fun DashboardLayout.resizeWidget(id: String, width: Int, height: Int): DashboardLayout = copy(widgets = widgets.map { widget ->
    if (widget.id != id || widget.locked) widget else {
        val w = width.coerceIn(minOf(3, columns), columns)
        val h = height.coerceIn(minOf(3, rows), rows)
        widget.copy(canvasWidth = w, canvasHeight = h,
            canvasX = widget.canvasX.coerceIn(0, columns-w), canvasY = widget.canvasY.coerceIn(0, rows-h))
    }
})
