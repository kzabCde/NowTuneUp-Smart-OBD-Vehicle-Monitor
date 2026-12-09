package com.nowtuneup.app.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.domain.model.AlertSeverity
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.domain.model.DashboardAlert
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DashboardLayout
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.ReadingStats
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.domain.model.displayableReading
import com.nowtuneup.app.presentation.theme.LocalGaugeAppearance
import com.nowtuneup.app.presentation.theme.contentColorFor
import com.nowtuneup.app.ui.adaptive.AdaptiveLayoutResolver
import com.nowtuneup.app.ui.adaptive.ResolvedDeviceLayout
import com.nowtuneup.app.ui.dashboard.components.DrivingDashboardWidget
import com.nowtuneup.app.ui.dashboard.components.label
import com.nowtuneup.app.ui.liveReadingTimeMillis
import com.nowtuneup.app.ui.readingFreshness
import com.nowtuneup.app.util.DisplayReadingAdapter

/**
 * Runtime renderer for the v2 Custom HUD.
 *
 * There is no separate hard-coded HUD anymore. The same user-created profile is rendered in normal,
 * focus and mirrored projection modes, so Speed/RPM/Turbo are never forced into a fixed layout.
 */
@Composable
fun DashboardScreen(
    config: DashboardConfig,
    readings: List<VehicleReading>,
    readingStats: Map<Int, ReadingStats>,
    preferences: DashboardPreferences,
    connectionState: ConnectionState,
    dtcCount: Int?,
    activeAlerts: List<DashboardAlert>,
    pageIndex: Int,
    pageCount: Int,
    controlsVisible: Boolean,
    onConnectionAction: () -> Unit,
    onEdit: () -> Unit,
    onEnterFocus: () -> Unit,
    onExitFocus: () -> Unit,
    onExitHud: () -> Unit,
    onToggleHudMirror: () -> Unit,
    onToggleControls: () -> Unit,
    onToggleTouchLock: () -> Unit,
    onResetStats: () -> Unit,
    simulated: Boolean = false,
    readingFlow: StateFlow<List<VehicleReading>>? = null,
    statsFlow: StateFlow<Map<Int, ReadingStats>>? = null,
) {
    val device = LocalConfiguration.current
    val landscape = device.screenWidthDp > device.screenHeightDp
    val deviceLayout = AdaptiveLayoutResolver.resolve(
        requested = preferences.adaptiveLayoutProfile,
        screenWidthDp = device.screenWidthDp,
        screenHeightDp = device.screenHeightDp,
        smallestWidthDp = device.smallestScreenWidthDp,
    )
    val layout = if (landscape) config.landscape else config.portrait
    val headUnitImmersive = deviceLayout == ResolvedDeviceLayout.HEAD_UNIT && preferences.headUnitImmersive
    val immersive = preferences.focusMode || preferences.hudMode || headUnitImmersive
    BackHandler(enabled = preferences.focusMode || preferences.hudMode) {
        if (preferences.hudMode) onExitHud() else onExitFocus()
    }
    val compact = landscape || deviceLayout != ResolvedDeviceLayout.PHONE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (preferences.hudMode) Color.Black else MaterialTheme.colorScheme.background)
            .pointerInput(preferences.focusMode, preferences.hudMode, preferences.touchLock) {
                detectTapGestures(
                    onTap = {
                        if ((preferences.focusMode || preferences.hudMode) && !preferences.touchLock) {
                            onToggleControls()
                        }
                    },
                    onLongPress = {
                        if (preferences.focusMode || preferences.hudMode) onToggleTouchLock()
                    },
                )
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            if (simulated) Text("SIMULATED SOURCE — not vehicle telemetry", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
            if (!immersive) {
                DashboardHeader(
                    config = config,
                    landscape = landscape,
                    deviceLayout = deviceLayout,
                    drivingMode = preferences.drivingMode,
                    onEdit = onEdit,
                    onEnterFocus = onEnterFocus,
                )
            }

            if (immersive) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    ConnectionBadge(state = connectionState)
                    PageIndicator(pageIndex = pageIndex, pageCount = pageCount)
                }
            }

            activeAlerts.firstOrNull()?.let { alert ->
                AlertBanner(alert, compact = immersive || compact)
            }

            CustomHudCanvas(
                layout = layout,
                readings = readings,
                readingStats = readingStats,
                readingFlow = readingFlow,
                statsFlow = statsFlow,
                preferences = preferences,
                connectionState = connectionState,
                dtcCount = dtcCount,
                onAddFirstGauge = onEdit.takeUnless { immersive || preferences.drivingMode },
                modifier = Modifier.weight(1f),
            )
        }

        if ((preferences.focusMode || preferences.hudMode) && controlsVisible) {
            ImmersiveControls(
                projectionMode = preferences.hudMode,
                mirrored = preferences.hudMirror,
                touchLocked = preferences.touchLock,
                onToggleMirror = onToggleHudMirror,
                onToggleTouchLock = onToggleTouchLock,
                onResetStats = onResetStats,
                onExit = if (preferences.hudMode) onExitHud else onExitFocus,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun CustomHudCanvas(
    layout: DashboardLayout,
    readings: List<VehicleReading>,
    readingStats: Map<Int, ReadingStats>,
    preferences: DashboardPreferences,
    connectionState: ConnectionState,
    dtcCount: Int?,
    onAddFirstGauge: (() -> Unit)?,
    modifier: Modifier = Modifier,
    readingFlow: StateFlow<List<VehicleReading>>? = null,
    statsFlow: StateFlow<Map<Int, ReadingStats>>? = null,
) {
    val widgets = remember(layout.widgets) { layout.widgets.sortedWith(compareBy({ it.zIndex }, { it.id })) }
    val background = Color(LocalGaugeAppearance.current.canvasBackground(preferences.hudMode))
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(background)
            .graphicsLayer { scaleX = if (preferences.hudMode && preferences.hudMirror) -1f else 1f },
    ) {
        if (layout.widgets.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (onAddFirstGauge != null) {
                    FilledTonalButton(onClick = onAddFirstGauge) { Text("เพิ่มเกจแรก") }
                } else {
                    Text("หน้าปัดยังไม่มีเกจ", color = contentColorFor(background))
                }
            }
            return@BoxWithConstraints
        }

        val cellWidth = maxWidth / layout.columns.coerceAtLeast(1).toFloat()
        val cellHeight = maxHeight / layout.rows.coerceAtLeast(1).toFloat()

        widgets.forEach { widget ->
            val x = widget.canvasX.coerceIn(0, (layout.columns - 1).coerceAtLeast(0))
            val y = widget.canvasY.coerceIn(0, (layout.rows - 1).coerceAtLeast(0))
            val width = widget.canvasWidth.coerceIn(1, (layout.columns - x).coerceAtLeast(1))
            val height = widget.canvasHeight.coerceIn(1, (layout.rows - y).coerceAtLeast(1))

            Box(
                modifier = Modifier
                    .offset(x = cellWidth * x.toFloat(), y = cellHeight * y.toFloat())
                    .size(width = cellWidth * width.toFloat(), height = cellHeight * height.toFloat())
                    .padding(3.dp)
                    .zIndex(widget.zIndex.toFloat()),
            ) {
                key(widget.id, widget.pid) {
                    ReactiveDashboardWidget(widget, readings, readingStats, readingFlow, statsFlow,
                        preferences, connectionState, dtcCount)
                }
            }
        }
    }
}

@Composable
private fun ReactiveDashboardWidget(
    widget: DashboardWidgetConfig,
    fallbackReadings: List<VehicleReading>,
    fallbackStats: Map<Int, ReadingStats>,
    readingFlow: StateFlow<List<VehicleReading>>?,
    statsFlow: StateFlow<Map<Int, ReadingStats>>?,
    preferences: DashboardPreferences,
    connectionState: ConnectionState,
    dtcCount: Int?,
) {
    val nativeReading = if (readingFlow == null) fallbackReadings.firstOrNull { it.pid == widget.pid } else {
        val selected = remember(readingFlow, widget.pid) {
            readingFlow.map { values -> values.firstOrNull { it.pid == widget.pid } }.distinctUntilChanged()
        }
        val value by selected.collectAsState(initial = null)
        value
    }
    val nativeStats = if (statsFlow == null) fallbackStats[widget.pid] else {
        val selected = remember(statsFlow, widget.pid) { statsFlow.map { it[widget.pid] }.distinctUntilChanged() }
        val value by selected.collectAsState(initial = null)
        value
    }
    val rpm = if (widget.shiftLight?.enabled != true) null else if (widget.pid == StandardPids.ENGINE_RPM) nativeReading
        else if (readingFlow == null) fallbackReadings.firstOrNull { it.pid == StandardPids.ENGINE_RPM }
        else {
            val selected = remember(readingFlow) {
                readingFlow.map { values -> values.firstOrNull { it.pid == StandardPids.ENGINE_RPM } }.distinctUntilChanged()
            }
            val value by selected.collectAsState(initial = null)
            value
        }
    val now = liveReadingTimeMillis(listOfNotNull(nativeReading, rpm), connectionState, preferences)
    val displayReading = DisplayReadingAdapter.reading(nativeReading, widget.unit)
    val displayStats = DisplayReadingAdapter.stats(nativeStats, nativeReading?.unit.orEmpty(), widget.unit)
    val shiftRpm = displayableReading(rpm, readingFreshness(rpm, connectionState, now, preferences))?.value
    DrivingDashboardWidget(
        config = widget,
        reading = displayReading,
        stats = displayStats,
        freshness = readingFreshness(nativeReading, connectionState, now, preferences),
        reduceMotion = preferences.reduceMotion || preferences.drivingMode,
        dtcCount = dtcCount,
        showPeakHold = preferences.showPeakHold,
        showMinMax = preferences.showMinMax,
        shiftRpm = shiftRpm,
    )
}

@Composable
private fun DashboardHeader(
    config: DashboardConfig,
    landscape: Boolean,
    deviceLayout: ResolvedDeviceLayout,
    drivingMode: Boolean,
    onEdit: () -> Unit,
    onEnterFocus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (landscape) 2.dp else 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                config.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (landscape) "แนวนอน" else "แนวตั้ง",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onEnterFocus) { Text("เต็มจอ") }
            if (!drivingMode) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "แก้ไขหน้าปัด")
                }
            }
        }
    }
}

@Composable
private fun ImmersiveControls(
    projectionMode: Boolean,
    mirrored: Boolean,
    touchLocked: Boolean,
    onToggleMirror: () -> Unit,
    onToggleTouchLock: () -> Unit,
    onResetStats: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.82f),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (projectionMode) {
                TextButton(onClick = onToggleMirror) {
                    Text(if (mirrored) "ภาพปกติ" else "กลับภาพ", color = Color.White)
                }
            }
            TextButton(onClick = onToggleTouchLock) {
                Text(if (touchLocked) "ปลดล็อก" else "ล็อก", color = Color.White)
            }
            TextButton(onClick = onResetStats) { Text("รีเซ็ต Min/Max", color = Color.White) }
            TextButton(onClick = onExit) { Text("ออก", color = Color.White) }
        }
    }
}

@Composable
private fun ConnectionBadge(state: ConnectionState, modifier: Modifier = Modifier) {
    val color = when (state) {
        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
        ConnectionState.ERROR -> MaterialTheme.colorScheme.error
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFF855300) else Color(0xFFFFC107)
    }
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
        Text(
            state.shortLabel(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun PageIndicator(pageIndex: Int, pageCount: Int, modifier: Modifier = Modifier) {
    if (pageCount <= 1) return
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small) {
        Text(
            "${pageIndex + 1} / $pageCount",
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun AlertBanner(alert: DashboardAlert, compact: Boolean) {
    val color = if (alert.severity == AlertSeverity.CRITICAL) Color(0xFFD50000) else Color(0xFFFFA000)
    Surface(color = color, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${alert.severity.name}: ${alert.title} ${"%.1f".format(alert.value)} ${alert.unit.label()}",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 9.dp),
            color = com.nowtuneup.app.presentation.theme.contentColorFor(color),
            fontWeight = FontWeight.Bold,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun ConnectionState.shortLabel(): String = when (this) {
    ConnectionState.DISCONNECTED -> "ยังไม่เชื่อมต่อ"
    ConnectionState.DEVICE_DETECTED -> "พบอุปกรณ์"
    ConnectionState.REQUESTING_PERMISSION -> "รออนุญาต"
    ConnectionState.CONNECTING -> "กำลังเชื่อมต่อ"
    ConnectionState.INITIALIZING -> "กำลังเตรียมระบบ"
    ConnectionState.CONNECTED -> "LIVE"
    ConnectionState.ERROR -> "ERROR"
}
