package com.nowtuneup.app.ui.dashboard.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.domain.model.*

@Composable
fun DashboardWidgetView(
    config: DashboardWidgetConfig,
    reading: VehicleReading?,
    reduceMotion: Boolean,
    dtcCount: Int?,
    stats: ReadingStats? = null,
    freshness: DataFreshness? = null,
    shiftRpm: Double? = null,
) {
    val binding = bindTelemetryGauge(config, reading, stats, freshness)
    val valueText = formatGaugeNumber(binding.value, config.decimals)
    val spokenValue = if (binding.value == null) "Unavailable" else valueText
    val alertText = if (binding.severity != AlertSeverity.NORMAL) ", ${binding.severity.name.lowercase()}" else ""
    val summary = "${binding.label}, $spokenValue ${binding.unit.label()}, ${binding.freshness.name.lowercase()}$alertText"
    val modifier = Modifier.fillMaxSize().alpha(config.opacity.coerceIn(0.20f, 1f))
        .semantics { contentDescription = summary }
    val presentation = config.type.primaryGaugePresentation()
    if (presentation != null) {
        PrimaryGauge(config, binding, presentation, reduceMotion || freshness != null, shiftRpm, valueText, modifier)
        return
    }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        when (config.type) {
            DashboardWidgetType.LINE_CHART -> RealtimeLineChart(
                config, displayableReading(reading, binding.freshness), MaterialTheme.colorScheme.primary,
            )
            DashboardWidgetType.DTC_CARD -> DtcWidget(dtcCount)
            else -> Unit
        }
    }
}

@Composable
private fun DtcWidget(dtcCount: Int?) {
    Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.SpaceBetween) {
        Text("DTC status",style=MaterialTheme.typography.labelLarge)
        Text(when(dtcCount) { null -> "Not scanned"; 0 -> "No codes in last scan"; else -> "$dtcCount code(s) in last scan" },style=MaterialTheme.typography.titleMedium)
        Text("Last read-only scan · not live",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RealtimeLineChart(
    config: DashboardWidgetConfig,
    reading: VehicleReading?,
    color: Color,
) {
    val samples = remember(config.id) { mutableStateListOf<Pair<Long, Double>>() }
    val value = reading?.takeIf { it.supported }?.value

    LaunchedEffect(reading?.sourceTimeNanos, reading?.updatedAt, value) {
        val time = reading?.sourceTimeNanos ?: reading?.updatedAt?.times(1_000_000L)
        if (value == null || !value.isFinite() || time == null) samples.clear()
        else if (time > (samples.lastOrNull()?.first ?: Long.MIN_VALUE)) {
            samples.add(time to value)
            while (samples.size > 72) samples.removeAt(0)
        }
    }

    val configuredMin = config.scaleMinimum
    val configuredMax = config.scaleMaximum
    val sampleMin = samples.minOfOrNull { it.second } ?: 0.0
    val sampleMax = samples.maxOfOrNull { it.second } ?: 1.0
    val minimum = configuredMin ?: sampleMin
    val maximum = configuredMax ?: sampleMax.coerceAtLeast(minimum + 1.0)

    Box(Modifier.fillMaxSize().padding(12.dp)) {
        Canvas(Modifier.fillMaxSize().padding(top = 28.dp, bottom = 24.dp)) {
            if (samples.size < 2 || maximum <= minimum) return@Canvas
            val start = samples.first().first
            val span = (samples.last().first - start).coerceAtLeast(1L)
            val path = Path()
            samples.forEachIndexed { index, (time, sample) ->
                val fraction = ((sample - minimum) / (maximum - minimum)).toFloat().coerceIn(0f, 1f)
                val point = Offset(((time - start).toDouble() / span * size.width).toFloat(), size.height - (fraction * size.height))
                if (index == 0 || time - samples[index - 1].first > 1_500_000_000L) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawLine(
                color = Color(config.colors.border).copy(alpha = 0.45f),
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        if (config.showLabel) {
            Text(
                config.title,
                modifier = Modifier.align(Alignment.TopStart),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = value?.let { "%.${config.decimals}f".format(it) } ?: "--",
            modifier = Modifier.align(Alignment.TopEnd),
            color = color,
            fontWeight = FontWeight.Black,
        )
        if (config.showUnit) {
            Text(
                config.unit.label(),
                modifier = Modifier.align(Alignment.BottomEnd),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
fun DisplayUnit.label(): String = when (this) {
    DisplayUnit.KMH -> "km/h"
    DisplayUnit.MPH -> "mph"
    DisplayUnit.CELSIUS -> "°C"
    DisplayUnit.FAHRENHEIT -> "°F"
    DisplayUnit.VOLT -> "V"
    DisplayUnit.PERCENT -> "%"
    DisplayUnit.KPA -> "kPa"
    DisplayUnit.BAR -> "bar"
    DisplayUnit.PSI -> "psi"
    DisplayUnit.LITER -> "L"
    DisplayUnit.GALLON -> "gal"
    DisplayUnit.RPM -> "rpm"
    DisplayUnit.NONE -> ""
}
