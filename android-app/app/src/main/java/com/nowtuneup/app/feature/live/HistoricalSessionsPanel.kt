package com.nowtuneup.app.feature.live

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun HistoricalSessionsPanel(repository: LiveSessionRepository, inspectionLocked: Boolean) {
    val history by repository.history.collectAsState()
    val recording by repository.recording.collectAsState()
    val error by repository.storageError.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<LiveSessionSummary?>(null) }
    var exportingId by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = recording.active || recording.saving || recording.preparing || exporting
    val selected = history.firstOrNull { it.recordingId != null && it.recordingId == selectedId }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val id = exportingId
        exportingId = null
        if (uri != null && id != null && !inspectionLocked) scope.launch {
            exporting = true
            try {
                message = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                        check(repository.exportRecording(id, it)) { "Recording unavailable" }
                    } ?: error("Cannot open destination")
                    "CSV exported"
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { message = "Export failed: ${e.message}" }
            finally { exporting = false }
        }
    }
    BackHandler(enabled = selected != null && !inspectionLocked) { selectedId = null }
    if (inspectionLocked) {
        Text("จอดรถและปิด Driving Mode ก่อนดูประวัติ")
        return
    }
    pendingDelete?.takeUnless { busy }?.let { summary ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("Delete recording?") },
            text = { Text("ลบเฉพาะ Session นี้และข้อมูลที่บันทึกไว้") },
            confirmButton = { TextButton(onClick = {
                repository.delete(summary); pendingDelete = null
                if (selectedId == summary.recordingId) selectedId = null
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Keep") } })
    }
    Column(Modifier.fillMaxWidth().testTag("historical-sessions"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Recording history", style = MaterialTheme.typography.titleMedium)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        message?.let { Text(it) }
        if (busy) Text("กำลังบันทึกหรือจัดการไฟล์ • การเปิดประวัติจะพร้อมเมื่อเสร็จ")
        if (selected != null) {
            TextButton(onClick = { selectedId = null }) { Text("กลับไป Driving Sessions") }
            SessionSummary(selected)
            if (!busy) HistoricalSessionDetail(repository, selected.recordingId!!, pageIndex) { pageIndex = it }
        } else {
            if (history.isEmpty()) Text("No saved recordings")
            history.forEach { summary ->
                HorizontalDivider()
                SessionSummary(summary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val id = summary.recordingId
                    if (id != null) {
                        TextButton(enabled = !busy, onClick = { selectedId = id; pageIndex = 0 }) { Text("Open") }
                        TextButton(enabled = !busy, onClick = {
                            exportingId = id; export.launch("NowTuneUp-$id.csv")
                        }) { Text("Export CSV") }
                    } else Text("Legacy summary · no raw samples")
                    TextButton(enabled = !busy, onClick = { pendingDelete = summary }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun SessionSummary(summary: LiveSessionSummary) {
    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(summary.startedAtMillis)),
        style = MaterialTheme.typography.titleMedium)
    Text("${summary.durationMillis / 1000}s · ${summary.readingFrames} samples · ${summary.metrics.size} signals")
    summary.stopReason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    summary.metrics.filter { it.pid == 0x0D || it.pid == 0x0C }.forEach { metric ->
        Text("Max ${metric.name}: ${fmt(metric.maximum)} ${metric.unit}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HistoricalSessionDetail(repository: LiveSessionRepository, id: String, pageIndex: Int, onPage: (Int) -> Unit) {
    var page by remember(id, pageIndex) { mutableStateOf<HistoricalPage?>(null) }
    var loading by remember(id, pageIndex) { mutableStateOf(true) }
    LaunchedEffect(id, pageIndex) {
        page = repository.loadHistoricalPage(id, pageIndex)
        loading = false
    }
    if (loading) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val data = page ?: run { Text("Recording file unavailable or damaged"); return }
    Text(if (data.dataSource.contains("MOCK")) "SIMULATED SOURCE — not vehicle measurements" else "Source: ${data.dataSource} · recorded observations")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton(enabled = data.pageIndex > 0, onClick = { onPage(data.pageIndex - 1) }) { Text("Previous") }
        Text("${data.pageIndex + 1} / ${data.pageCount}", Modifier.padding(8.dp))
        OutlinedButton(enabled = data.pageIndex + 1 < data.pageCount, onClick = { onPage(data.pageIndex + 1) }) { Text("Next") }
    }
    Text("Page ${data.pageIndex + 1}: ${data.samples.size} of ${data.totalSamples} samples · full CSV from session list",
        style = MaterialTheme.typography.bodySmall)
    key(id, pageIndex) { HistoricalPlotControls(data) }
}

@Composable
private fun HistoricalPlotControls(page: HistoricalPage) {
    var zoom by rememberSaveable { mutableIntStateOf(1) }
    var pan by rememberSaveable { mutableFloatStateOf(0f) }
    var cursor by remember { mutableDoubleStateOf(0.0) }
    var playing by remember { mutableStateOf(false) }
    var speed by rememberSaveable { mutableIntStateOf(1) }
    val choices = remember(page) { page.samples.distinctBy { it.pid } }
    var selected by remember { mutableStateOf(choices.sortedBy { if (it.pid == 0x0D || it.pid == 0x0C) 0 else 1 }.take(2).map { it.pid }.toSet()) }
    val view = remember(page, zoom, pan) { historicalViewport(page.samples, zoom, pan) }
    val time = view.first + (view.span * cursor).toLong()
    LaunchedEffect(playing, speed, view) {
        var prior = android.os.SystemClock.elapsedRealtimeNanos()
        while (playing && cursor < 1.0) {
            delay(100)
            val now = android.os.SystemClock.elapsedRealtimeNanos()
            cursor = replayCursor(cursor, now - prior, view.span, speed)
            prior = now
        }
        playing = false
    }
    Text("Zoom · ${zoom}×", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1, 2, 4, 8, 16, 32, 64).forEach { factor ->
            FilterChip(selected = zoom == factor, onClick = { playing = false; zoom = factor; cursor = 0.0 },
                label = { Text("${factor}×") })
        }
    }
    Text("Pan within page")
    Slider(value = pan, enabled = zoom > 1, onValueChange = { playing = false; pan = it; cursor = 0.0 },
        modifier = Modifier.testTag("history-pan"))
    Text("Session time ${fmt((view.first - page.sessionFirstNanos)/1e9)}–${fmt((view.last - page.sessionFirstNanos)/1e9)} s")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { signal ->
            FilterChip(selected = signal.pid in selected, onClick = {
                selected = if (signal.pid in selected) selected - signal.pid else (selected + signal.pid).toList().takeLast(4).toSet()
            }, label = { Text("${signal.name} · ${signal.unit}") })
        }
    }
    choices.filter { it.pid in selected }.forEach { signal ->
        val series = remember(page, signal.pid, view) {
            page.samples.filter { it.pid == signal.pid && it.sourceTimeNanos in view.first..view.last }.sortedBy { it.sourceTimeNanos }
        }
        val valid = remember(series) { series.filter { it.quality == SampleQuality.VALID }.mapNotNull { it.value?.takeIf(Double::isFinite) } }
        val nearest = historicalValueAt(series, time)
        Text("${signal.name}: ${nearest?.value?.let(::fmt) ?: "— unavailable"} ${signal.unit}")
        if (valid.isEmpty()) Text("No measured values in this window")
        else Text("Window min ${fmt(valid.min())} · max ${fmt(valid.max())} · avg ${fmt(valid.average())}",
            style = MaterialTheme.typography.bodySmall)
        nearest?.let { Text("Measured at ${fmt((it.sourceTimeNanos - page.sessionFirstNanos)/1e9)} s") }
        SignalPlot(series, view.first, view.span, time, signal.unit)
    }
    Text("Cursor ${fmt((time - page.sessionFirstNanos)/1e9)} s")
    Slider(value = cursor.toFloat(), onValueChange = { playing = false; cursor = it.toDouble() },
        modifier = Modifier.testTag("history-cursor"))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (playing) playing = false else { if (cursor >= 1.0) cursor = 0.0; playing = true } }) {
            Text(if (playing) "Pause replay" else "Replay window")
        }
        listOf(1, 2, 4).forEach { rate ->
            FilterChip(selected = speed == rate, onClick = { speed = rate }, label = { Text("${rate}×") })
        }
    }
    Text("Replay uses recorded timestamps only. Invalid samples and gaps remain unavailable.", style = MaterialTheme.typography.bodySmall)
}

private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)
