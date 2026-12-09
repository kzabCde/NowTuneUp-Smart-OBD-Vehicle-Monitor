package com.nowtuneup.app.ui.dashboard.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.domain.model.AlertSeverity
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DisplayUnit
import com.nowtuneup.app.domain.model.PrimaryGaugePresentation
import com.nowtuneup.app.domain.model.ResolvedGaugeAppearance
import com.nowtuneup.app.domain.model.TelemetryGaugeBinding
import com.nowtuneup.app.presentation.theme.LocalGaugeAppearance
import com.nowtuneup.app.util.Contrast
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun PrimaryGauge(
    config: DashboardWidgetConfig,
    binding: TelemetryGaugeBinding,
    presentation: PrimaryGaugePresentation,
    snapNeedle: Boolean,
    shiftRpm: Double?,
    valueText: String,
    modifier: Modifier,
) {
    val sharedAppearance = LocalGaugeAppearance.current
    val appearance = remember(sharedAppearance, config.gaugeColors) { sharedAppearance.forWidget(config) }
    val style = remember(appearance) { GaugeAppearance(appearance) }
    val zones = remember(config, binding.minimum, binding.maximum, style) { gaugeZones(config, binding, style) }
    val measuredProgress = binding.value?.let { binding.fraction(it) }
    val progress = if (measuredProgress != null && presentation == PrimaryGaugePresentation.DIAL && !snapNeedle) {
        animateFloatAsState(measuredProgress, tween(160), label = "dial-preview").value
    } else measuredProgress
    val shift = remember(config.shiftLight, shiftRpm) { shiftIndicator(config, shiftRpm) }
    val shape = RoundedCornerShape(11.dp)

    BoxWithConstraints(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(style.faceHighlight, style.face, style.faceEdge)))
            .border(1.dp, style.bezel, shape),
    ) {
        val compact = maxWidth < 108.dp || maxHeight < 98.dp ||
            presentation == PrimaryGaugePresentation.DIAL && maxHeight < 112.dp
        val padding = when {
            maxHeight < 32.dp -> 2.dp
            maxWidth < 108.dp || maxHeight < 70.dp -> 5.dp
            else -> 9.dp
        }
        val unavailable = binding.value == null
        val digit = when (binding.severity) {
            AlertSeverity.NORMAL -> if (unavailable) style.label else style.digit
            AlertSeverity.WARNING -> readable(style.warning, style.face)
            AlertSeverity.CRITICAL -> readable(style.critical, style.face)
        }
        if (compact) {
            CompactGauge(config, binding, valueText, digit, style, presentation, progress, zones, shift, Modifier.padding(padding))
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (config.showLabel) GaugeTitle(config.title, style.label)
                if (presentation == PrimaryGaugePresentation.DIGITAL && shift != null) {
                    ShiftLightStrip(shift, style, Modifier.widthIn(max = 220.dp).fillMaxWidth(0.68f).height(7.dp))
                }
                when (presentation) {
                    PrimaryGaugePresentation.DIAL -> DialGaugeFace(
                        config, binding, valueText, digit, style, progress, zones, shift, Modifier.weight(1f),
                    )
                    PrimaryGaugePresentation.DIGITAL -> DigitalGaugeFace(
                        config, binding, valueText, digit, style, progress, zones, Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactGauge(
    config: DashboardWidgetConfig,
    binding: TelemetryGaugeBinding,
    text: String,
    digit: Color,
    style: GaugeAppearance,
    presentation: PrimaryGaugePresentation,
    progress: Float?,
    zones: List<GaugeZone>,
    shift: ShiftIndicator?,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val tall = maxHeight >= 53.dp
        val showMiniDial = presentation == PrimaryGaugePresentation.DIAL && maxWidth >= 100.dp && maxHeight >= 28.dp
        val showUnit = config.showUnit && binding.unit != DisplayUnit.NONE && maxWidth >= 65.dp
        val showSegments = presentation == PrimaryGaugePresentation.DIGITAL && maxHeight >= 31.dp
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            shift?.let { ShiftLightStrip(it, style, Modifier.fillMaxWidth(0.78f).height(if (tall) 5.dp else 3.dp)) }
            if (config.showLabel && tall) GaugeTitle(config.title, style.label)
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showMiniDial) {
                    DialFace(binding, style, progress, zones, numbered = false, modifier = Modifier.size(if (tall) 33.dp else 24.dp))
                }
                if (config.showLabel && !tall) {
                    Text(
                        config.title, Modifier.weight(1f), color = style.label,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                GaugeValue(
                    text, digit, style, config, binding, Modifier.weight(1f).fillMaxSize(),
                    preferredSize = if (tall) 32 else 22,
                    alignment = if (config.showLabel && !tall) Alignment.CenterEnd else Alignment.Center,
                )
                if (showUnit) {
                    GaugeUnit(binding.unit.label(), style.label)
                }
            }
            if (showSegments) {
                TelemetryStrip(
                    style, progress, zones, config.digitalRing?.segmentCount,
                    Modifier.fillMaxWidth().height(4.dp),
                )
            }
        }
    }
}

@Composable
private fun DigitalGaugeFace(
    config: DashboardWidgetConfig,
    binding: TelemetryGaugeBinding,
    text: String,
    digit: Color,
    style: GaugeAppearance,
    progress: Float?,
    zones: List<GaugeZone>,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stripHeight = (maxHeight * 0.12f).coerceIn(6.dp, 16.dp)
        val showScale = maxHeight >= 76.dp && config.digitalRing?.showScaleLabels != false
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GaugeValue(text, digit, style, config, binding, Modifier.fillMaxWidth().weight(1f))
            GaugeStatusOrUnit(config, binding, style.label)
            TelemetryStrip(
                style, progress, zones, config.digitalRing?.segmentCount,
                Modifier.fillMaxWidth().height(stripHeight),
            )
            if (showScale) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    GaugeUnit(scaleText(binding.minimum, binding.unit), style.tick)
                    GaugeUnit(scaleText(binding.maximum, binding.unit), style.tick)
                }
            }
        }
    }
}

@Composable
private fun DialGaugeFace(
    config: DashboardWidgetConfig,
    binding: TelemetryGaugeBinding,
    text: String,
    digit: Color,
    style: GaugeAppearance,
    progress: Float?,
    zones: List<GaugeZone>,
    shift: ShiftIndicator?,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val minimumLampDial = 138.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val lampsInDial = minOf(maxWidth, maxHeight) >= minimumLampDial
        val headerHeight = if (shift != null && !lampsInDial) 10.dp else 0.dp
        val diameter = minOf(maxWidth, (maxHeight - headerHeight).coerceAtLeast(0.dp))
        if (shift != null && !lampsInDial) {
            ShiftLightStrip(shift, style, Modifier.align(Alignment.TopCenter).fillMaxWidth(0.68f).height(6.dp))
        }
        Box(Modifier.fillMaxSize().padding(top = headerHeight), contentAlignment = Alignment.Center) {
            Box(Modifier.size(diameter)) {
                DialFace(binding, style, progress, zones, numbered = diameter >= 84.dp, modifier = Modifier.fillMaxSize())
                if (shift != null && lampsInDial) {
                    ShiftLightStrip(shift, style,
                        Modifier.align(Alignment.TopCenter).offset(y = diameter * 0.55f).fillMaxWidth(0.35f).height(6.dp))
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = diameter * 0.06f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val readoutHeight = if (diameter >= 115.dp) diameter * 0.23f else diameter * 0.29f
                    GaugeValue(
                        text, digit, style, config, binding,
                        Modifier.fillMaxWidth(0.63f).height(readoutHeight),
                    )
                    if (diameter >= 105.dp) {
                        GaugeStatusOrUnit(config, binding, style.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun GaugeTitle(title: String, color: Color) {
    Text(
        title, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun GaugeUnit(unit: String, color: Color) {
    Text(unit, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun GaugeStatusOrUnit(config: DashboardWidgetConfig, binding: TelemetryGaugeBinding, color: Color) {
    val label = when {
        binding.value == null -> "Unavailable"
        config.showUnit && binding.unit != DisplayUnit.NONE -> binding.unit.label()
        else -> ""
    }
    GaugeUnit(label, color)
}

@Composable
private fun GaugeValue(
    text: String,
    color: Color,
    style: GaugeAppearance,
    config: DashboardWidgetConfig,
    binding: TelemetryGaugeBinding,
    modifier: Modifier,
    preferredSize: Int = 48,
    alignment: Alignment = Alignment.Center,
) {
    BoxWithConstraints(modifier, contentAlignment = alignment) {
        val threshold = config.threshold
        val canAlert = threshold.warningLow != null || threshold.warningHigh != null ||
            threshold.criticalLow != null || threshold.criticalHigh != null
        val markerSize = if (canAlert) minOf(16.dp, maxHeight * 0.55f, maxWidth * 0.24f) else 0.dp
        val markerSpacing = minOf(3.dp, markerSize * 0.24f)
        val widthPx = with(LocalDensity.current) { constraints.maxWidth - markerSize.roundToPx() - markerSpacing.roundToPx() }
        val heightPx = constraints.maxHeight
        val exceedsRange = binding.value?.let { it < binding.minimum || it > binding.maximum } == true
        Row(horizontalArrangement = Arrangement.spacedBy(markerSpacing), verticalAlignment = Alignment.CenterVertically) {
            if (binding.severity != AlertSeverity.NORMAL) {
                val warning = binding.severity == AlertSeverity.WARNING
                Icon(
                    imageVector = if (warning) Icons.Filled.Warning else Icons.Filled.Error,
                    contentDescription = null, // The gauge description already announces the severity.
                    modifier = Modifier.size(markerSize)
                        .testTag(if (warning) "gauge-warning-indicator" else "gauge-critical-indicator"),
                    tint = color,
                )
            } else if (canAlert) {
                Spacer(Modifier.size(markerSize))
            }
            GaugeNumberReadout(
                text = text,
                color = color,
                font = style.numberFont,
                weight = style.numberWeight,
                preferredSizeSp = preferredSize * style.numberScale,
                widthPx = widthPx,
                heightPx = heightPx,
                minimum = binding.minimum,
                maximum = binding.maximum,
                decimals = config.decimals,
                outOfRange = exceedsRange,
            )
        }
    }
}

@Composable
private fun DialFace(
    binding: TelemetryGaugeBinding,
    style: GaugeAppearance,
    progress: Float?,
    zones: List<GaugeZone>,
    numbered: Boolean,
    modifier: Modifier,
) {
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val scaleLabels = remember(binding.minimum, binding.maximum, binding.unit) {
        List(MAJOR_DIVISIONS + 1) { i ->
            scaleText(binding.minimum * (MAJOR_DIVISIONS - i) / MAJOR_DIVISIONS + binding.maximum * i / MAJOR_DIVISIONS, binding.unit)
        }
    }
    Canvas(modifier) {
        val radius = size.minDimension * 0.465f
        if (radius <= 0f) return@Canvas
        val hub = center
        val metal = Brush.linearGradient(
            listOf(style.bezel, style.faceEdge, style.bezel),
            start = hub - Offset(radius, radius),
            end = hub + Offset(radius, radius),
        )
        drawCircle(Brush.radialGradient(listOf(style.faceHighlight, style.faceEdge), hub, radius), radius, hub)
        drawCircle(metal, radius, hub, style = Stroke(radius * 0.05f))
        drawCircle(style.tick.copy(alpha = 0.32f), radius * 0.92f, hub, style = Stroke(radius * 0.012f))

        fun point(fraction: Float, length: Float): Offset {
            val angle = Math.toRadians((DIAL_START + DIAL_SWEEP * fraction).toDouble())
            return hub + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * length
        }

        val trackRadius = radius * 0.88f
        val trackStart = hub - Offset(trackRadius, trackRadius)
        val trackSize = Size(trackRadius * 2f, trackRadius * 2f)
        val trackStroke = Stroke(radius * 0.085f)
        drawArc(style.bezel, DIAL_START, DIAL_SWEEP, false, trackStart, trackSize, style = trackStroke)
        zones.forEach { zone ->
            drawArc(zone.color.copy(alpha = 0.47f), DIAL_START + DIAL_SWEEP * zone.start,
                DIAL_SWEEP * (zone.end - zone.start), false, trackStart, trackSize, style = trackStroke)
        }
        if (progress != null && progress > 0f) {
            drawArc(style.accent, DIAL_START, DIAL_SWEEP * progress, false, trackStart, trackSize,
                style = Stroke(radius * 0.036f))
        }

        val stepCount = if (numbered) MAJOR_DIVISIONS * 4 else MAJOR_DIVISIONS
        val majorInterval = stepCount / MAJOR_DIVISIONS
        paint.color = style.tick.toArgb()
        paint.textSize = minOf(12.sp.toPx(), radius * 0.23f)
        for (index in 0..stepCount) {
            val fraction = index.toFloat() / stepCount
            val major = index % majorInterval == 0
            drawLine(
                style.tick.copy(alpha = if (major) 0.97f else 0.74f),
                point(fraction, radius * if (major) 0.70f else 0.78f),
                point(fraction, radius * 0.83f), radius * if (major) 0.025f else 0.013f,
            )
            if (major && numbered) {
                val label = scaleLabels[index / majorInterval]
                val anchor = point(fraction, radius * 0.62f)
                val baseline = anchor.y - (paint.ascent() + paint.descent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(label, anchor.x, baseline, paint)
            }
        }
        progress?.let { value ->
            val tip = point(value, radius * 0.76f)
            val bearing = (tip - hub) / (radius * 0.76f)
            val shoulder = Offset(-bearing.y, bearing.x) * (radius * 0.055f)
            val needle = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(hub.x + shoulder.x, hub.y + shoulder.y)
                lineTo(hub.x - bearing.x * radius * 0.13f, hub.y - bearing.y * radius * 0.13f)
                lineTo(hub.x - shoulder.x, hub.y - shoulder.y)
                close()
            }
            drawLine(style.glow, hub, tip, radius * 0.09f)
            drawPath(needle, style.needle)
            drawLine(style.needleHighlight, hub, tip, radius * 0.012f)
            drawCircle(style.bezel, radius * 0.09f, hub)
            drawCircle(style.needleHighlight, radius * 0.05f, hub)
        }
    }
}

@Composable
private fun TelemetryStrip(
    style: GaugeAppearance,
    progress: Float?,
    zones: List<GaugeZone>,
    configuredSegmentCount: Int?,
    modifier: Modifier,
) {
    Canvas(modifier) {
        val maxSegments = (size.width / 4.dp.toPx()).roundToInt().coerceAtLeast(3)
        val segmentCount = (configuredSegmentCount ?: (size.width / 8.dp.toPx()).roundToInt().coerceIn(6, 32))
            .coerceIn(3, maxSegments)
        val step = size.width / segmentCount
        val segmentWidth = step * 0.85f
        val corner = CornerRadius(minOf(size.height, segmentWidth) * 0.17f)
        val trackOutline = minOf(1.dp.toPx(), size.height * 0.25f, segmentWidth * 0.25f)
        repeat(segmentCount) { index ->
            val center = (index + 0.5f) / segmentCount
            val zone = zones.lastOrNull { center >= it.start && center <= it.end }
            val colors = style.segmentColors(zone?.color)
            val left = Offset(index * step, 0f)
            if (colors.outlinedTrack) {
                drawRoundRect(
                    colors.track, left + Offset(trackOutline / 2f, trackOutline / 2f),
                    Size(segmentWidth - trackOutline, size.height - trackOutline), corner,
                    style = Stroke(trackOutline),
                )
            } else {
                drawRoundRect(colors.track, left, Size(segmentWidth, size.height), corner)
            }
            val fill = ((progress ?: 0f) * segmentCount - index).coerceIn(0f, 1f)
            if (fill > 0f) drawRoundRect(colors.fill, left, Size(segmentWidth * fill, size.height), corner)
        }
    }
}

@Composable
private fun ShiftLightStrip(shift: ShiftIndicator, style: GaugeAppearance, modifier: Modifier) {
    Canvas(
        modifier.testTag("integrated-shift-light").semantics {
            contentDescription = "Shift Light"
            stateDescription = when {
                shift.stage == null -> "RPM unavailable"
                shift.redline -> "Configured redline reached"
                else -> "Shift stage ${shift.stage} of ${shift.count}"
            }
        }
    ) {
        val pitch = size.width / shift.count
        val width = pitch * 0.82f
        val height = size.height * 0.82f
        val corner = CornerRadius(minOf(width, height) * 0.25f)
        val on = if (shift.redline) style.critical else style.warning
        val off = lerp(style.bezel, style.label, 0.12f)
        val lampStyle = if (shift.stage == null) Stroke(height * 0.18f) else Fill
        repeat(shift.count) { index ->
            val active = index < (shift.stage ?: 0)
            val color = if (active) lerp(off, on, 0.35f + shift.intensity * 0.65f) else off
            drawRoundRect(color, Offset(index * pitch + (pitch - width) / 2f, (size.height - height) / 2f),
                Size(width, height), corner, style = lampStyle)
        }
    }
}

private data class ShiftIndicator(val stage: Int?, val count: Int, val intensity: Float, val redline: Boolean)

private fun shiftIndicator(config: DashboardWidgetConfig, rpm: Double?): ShiftIndicator? {
    val settings = config.shiftLight?.takeIf { it.enabled && it.valid() } ?: return null
    val stage = settings.stage(rpm)
    val redline = stage != null && rpm != null && settings.redlineRpm?.let { rpm >= it } == true
    return ShiftIndicator(stage, settings.thresholdsRpm.size, settings.intensity, redline)
}

private data class GaugeZone(val start: Float, val end: Float, val color: Color)

private data class SegmentColors(val fill: Color, val track: Color, val outlinedTrack: Boolean)

private fun gaugeZones(config: DashboardWidgetConfig, binding: TelemetryGaugeBinding, style: GaugeAppearance): List<GaugeZone> {
    val threshold = config.threshold
    val shift = config.shiftLight?.takeIf {
        config.pid == StandardPids.ENGINE_RPM && config.unit == DisplayUnit.RPM && it.enabled && it.valid()
    }
    return buildList {
        fun band(from: Double?, to: Double?, color: Color) {
            if (from == null || to == null) return
            val start = binding.fraction(from) ?: return
            val end = binding.fraction(to) ?: return
            if (end > start) add(GaugeZone(start, end, color))
        }
        band(binding.minimum, threshold.warningLow, style.warning)
        band(threshold.warningHigh, binding.maximum, style.warning)
        band(shift?.thresholdsRpm?.firstOrNull(), binding.maximum, style.warning)
        band(binding.minimum, threshold.criticalLow, style.critical)
        band(threshold.criticalHigh, binding.maximum, style.critical)
        band(shift?.redlineRpm, binding.maximum, style.critical)
    }
}

private class GaugeAppearance(appearance: ResolvedGaugeAppearance) {
    private val colors = appearance.colors
    val face = Color(colors.background)
    val tick = readable(Color(colors.scale), face)
    val faceEdge = lerp(face, Color.Black, 0.19f)
    val faceHighlight = lerp(face, tick, 0.07f)
    val bezel = Color(colors.bezel)
    val label = readable(Color(colors.label), face)
    val digit = readable(Color(colors.numericValue), face)
    private val activeSegment = contrastingGraphicColor(Color(colors.activeSegment), face)
    private val inactiveSegment = Color(colors.inactiveSegment)
    val accent = Color(colors.accent).takeIf { hasGraphicContrast(it, face) } ?: activeSegment
    val warning = Color(colors.warning)
    val critical = Color(colors.critical)
    private val normalSegments = resolveSegmentColors(activeSegment, inactiveSegment)
    private val warningSegments = resolveSegmentColors(warning, lerp(inactiveSegment, warning, 0.32f))
    private val criticalSegments = resolveSegmentColors(critical, lerp(inactiveSegment, critical, 0.32f))
    val needle = Color(colors.needle)
    val needleHighlight = lerp(needle, label, 0.45f)
    val glow = needle.copy(alpha = 0.32f)
    val numberFont = appearance.numberFont
    val numberScale = appearance.numberScalePercent / 100f
    val numberWeight = appearance.numberWeight

    fun segmentColors(zoneColor: Color?): SegmentColors = when (zoneColor) {
        critical -> criticalSegments
        warning -> warningSegments
        else -> normalSegments
    }

    private fun resolveSegmentColors(preferred: Color, track: Color): SegmentColors {
        val fill = contrastingGraphicColor(preferred, face)
        if (hasGraphicContrast(fill, track)) return SegmentColors(fill, track, outlinedTrack = false)
        // A custom palette can use the same color for both states. An outline keeps the fill legible.
        val outline = track.takeIf { hasGraphicContrast(it, face) } ?: fill
        return SegmentColors(fill, outline, outlinedTrack = true)
    }
}

private fun contrastingGraphicColor(preferred: Color, face: Color): Color =
    preferred.takeIf { hasGraphicContrast(it, face) } ?: readable(preferred, face)

private fun hasGraphicContrast(first: Color, second: Color): Boolean =
    Contrast.ratio(first.toArgb().toLong(), second.toArgb().toLong()) >= 3.0

private fun readable(preferred: Color, face: Color): Color = Color(
    Contrast.readableColor(preferred.toArgb().toLong(), face.toArgb().toLong(),
        if (face.luminance() > 0.45f) 0xFF172028 else 0xFFF1F6FF),
)

private fun TelemetryGaugeBinding.fraction(value: Double): Float? =
    ((value - minimum) / (maximum - minimum)).takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)?.toFloat()

private fun scaleText(value: Double, unit: DisplayUnit): String {
    val factor = if (unit == DisplayUnit.RPM && abs(value) >= 1_000) 1_000.0 else 1.0
    val scaled = value / factor
    if (abs(scaled) >= 100_000.0) return String.format(Locale.getDefault(), "%.1e", value)
    val scale = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        isGroupingUsed = false
        maximumFractionDigits = if (abs(scaled) >= 100.0) 0 else 2
    }.format(scaled)
    return if (factor == 1.0) scale else scale + "k"
}

private const val DIAL_START = 157.5f
private const val DIAL_SWEEP = 225f
private const val MAJOR_DIVISIONS = 4
