package com.nowtuneup.app.feature.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs

/** Each signal has its own labelled axis; values with different units never share an amplitude scale. */
@Composable
fun TelemetryPanel(repository: LiveSessionRepository, live: List<TelemetrySample>, connected: Boolean, source: String,
    inspectionLocked: Boolean = false) {
    val recording by repository.recording.collectAsState()
    val storageError by repository.storageError.collectAsState()
    var historyTab by rememberSaveable { mutableStateOf(false) }
    var windowSeconds by rememberSaveable { mutableStateOf(60) }
    var paused by remember { mutableStateOf<List<TelemetrySample>?>(null) }
    var selected by remember { mutableStateOf(setOf(0x0D, 0x0C)) }
    var cursor by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(inspectionLocked) {
        if (inspectionLocked) { historyTab = false; paused = null; cursor = 1f }
    }
    val showHistory = historyTab && !inspectionLocked
    val liveWindow = remember(live, windowSeconds) { telemetryWindow(live, windowSeconds) }
    val samples = if (showHistory) emptyList() else if (inspectionLocked) liveWindow else paused ?: liveWindow
    val available = remember(samples) { samples.distinctBy { it.pid } }
    val firstTime = samples.minOfOrNull { it.sourceTimeNanos } ?: 0L
    val endTime = samples.maxOfOrNull { it.sourceTimeNanos } ?: firstTime
    val span = (endTime - firstTime).coerceAtLeast(1L)
    val inspectTime = firstTime + (span * if (inspectionLocked || (!showHistory && paused == null)) 1f else cursor).toLong()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showHistory, onClick = { historyTab = false; cursor = 1f }, label = { Text("Live") }, modifier = Modifier.testTag("telemetry-live-tab"))
            FilterChip(selected = showHistory, enabled = !inspectionLocked, onClick = { historyTab = true; cursor = 1f }, label = { Text("Recordings") }, modifier = Modifier.testTag("telemetry-recordings-tab"))
        }
        if (inspectionLocked) Text("โหมดขับรถ: บันทึกได้ แต่การตรวจสอบย้อนหลังถูกปิด", style = MaterialTheme.typography.bodySmall)
        val displayedSource = source
        Text(if (displayedSource.contains("MOCK")) "SIMULATED SOURCE — not vehicle measurements" else "Source: $displayedSource · observed OBD responses", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !recording.saving && !recording.preparing && (connected || recording.active), onClick = {
                if (recording.active) repository.stop() else repository.start(source = source)
            }) { Text(if (recording.saving) "Saving…" else if (recording.preparing) "Preparing…" else if (recording.active) "Stop & save" else "Record") }
            if (!showHistory) OutlinedButton(enabled = !inspectionLocked, onClick = { paused = if (paused == null) liveWindow.toList() else null; cursor = 1f }) { Text(if (paused == null) "Pause inspection" else "Resume live") }
        }
        Text(if (recording.active) "Recording ${recording.readingFrames} queued source samples · limit 250,000 / 4 h" else if (recording.saving) "Saving committed samples…" else "Local recordings · newest 20 retained · storage cap 256 MiB", style = MaterialTheme.typography.bodySmall)
        storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!showHistory) {
            Text("ช่วงเวลาที่มีข้อมูลในหน่วยความจำ (สูงสุด 1,200 ตัวอย่างรวมทุก PID)", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 300, 0).forEach { seconds ->
                    FilterChip(selected = windowSeconds == seconds, enabled = !inspectionLocked, onClick = { windowSeconds = seconds; paused = null; cursor = 1f },
                        label = { Text(if (seconds == 0) "All" else if (seconds == 300) "5m" else "${seconds}s") })
                }
            }
        }
        if (!showHistory) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            available.forEach { signal -> FilterChip(selected = signal.pid in selected, enabled = !inspectionLocked, onClick = {
                selected = if (signal.pid in selected) selected - signal.pid else (selected + signal.pid).takeLastSet(4)
            }, label = { Text("${signal.name} · ${signal.unit}") }) }
        }
        if (samples.isEmpty()) Text("No source samples yet. Connect a supported adapter; unavailable values are never zero.")
        if (!showHistory && !connected && samples.isNotEmpty()) Text("Disconnected · retained observations, not live values")
        available.filter { it.pid in selected }.forEach { signal ->
            val series = remember(samples, signal.pid) { samples.filter { it.pid == signal.pid } }
            val valid = series.filter { it.quality == SampleQuality.VALID && it.value != null }
            val nearest = series.minByOrNull { abs(it.sourceTimeNanos - inspectTime) }
                ?.takeIf { abs(it.sourceTimeNanos - inspectTime) <= 1_500_000_000L && it.quality == SampleQuality.VALID }
            val seconds = (valid.lastOrNull()?.sourceTimeNanos ?: 0L) - (valid.firstOrNull()?.sourceTimeNanos ?: 0L)
            val hz = if (valid.size > 1 && seconds > 0) (valid.size - 1) * 1e9 / seconds else null
            Text("${signal.name}: ${nearest?.value?.let { String.format(Locale.US, "%.2f", it) } ?: "— unavailable"} ${signal.unit}")
            Text("Min ${valid.minOfOrNull { it.value!! }} · Max ${valid.maxOfOrNull { it.value!! }} · ${hz?.let { String.format(Locale.US, "%.1f Hz observed", it) } ?: "Frequency unavailable"}", style = MaterialTheme.typography.bodySmall)
            nearest?.let { Text(String.format(Locale.US, "Measured at %.3f s", (it.sourceTimeNanos-firstTime)/1e9), style = MaterialTheme.typography.bodySmall) }
            SignalPlot(series, firstTime, span, inspectTime, signal.unit)
        }
        if (samples.isNotEmpty()) {
            Slider(value = if (inspectionLocked || (!showHistory && paused == null)) 1f else cursor, enabled = !inspectionLocked,
                onValueChange = { cursor = it; if (paused == null && !showHistory) paused = liveWindow.toList() },
                modifier = Modifier.semantics { contentDescription = "Inspect measured telemetry sample time" })
            Text(String.format(Locale.US, "Cursor %.3f s · time axis 0–%.3f s · gaps >1.5 s break the curve", (inspectTime-firstTime)/1e9, span/1e9), style = MaterialTheme.typography.bodySmall)
        }
        }
        if (showHistory) HistoricalSessionsPanel(repository, inspectionLocked)

    }
}

private fun <T> Set<T>.takeLastSet(count: Int) = toList().takeLast(count).toSet()

@Composable
internal fun SignalPlot(samples: List<TelemetrySample>, first: Long, span: Long, cursor: Long, unit: String) {
    val values = samples.filter { it.quality == SampleQuality.VALID }.mapNotNull { it.value?.takeIf(Double::isFinite) }
    val minimum = values.minOrNull() ?: 0.0
    val maximum = (values.maxOrNull() ?: 1.0).coerceAtLeast(minimum + 0.1)
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Text(String.format(Locale.US, "Y: %.1f–%.1f %s", minimum, maximum, unit), style = MaterialTheme.typography.labelSmall)
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Measured $unit versus source elapsed time; invalid samples and missing intervals break the curve" }) {
        val path = Path()
        var previous: TelemetrySample? = null
        samples.forEach { sample ->
            val value = sample.value
            if (value == null || !value.isFinite() || sample.quality != SampleQuality.VALID) previous = null
            else {
                val x = ((sample.sourceTimeNanos - first).toDouble() / span * size.width).toFloat()
                val y = (size.height * (1 - (value - minimum) / (maximum - minimum))).toFloat()
                if (previous == null || sample.sourceTimeNanos - previous!!.sourceTimeNanos > 1_500_000_000L) path.moveTo(x,y) else path.lineTo(x,y)
                drawCircle(color, 1.5.dp.toPx(), Offset(x,y))
                previous = sample
            }
        }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
        val x = ((cursor - first).toDouble()/span*size.width).toFloat()
        drawLine(grid, Offset(x,0f), Offset(x,size.height), 1.dp.toPx())
    }
}
