package com.nowtuneup.app.feature.live

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun HistoricalSessionsPanel(repository: LiveSessionRepository, inspectionLocked: Boolean) {
    val history by repository.history.collectAsState()
    val recording by repository.recording.collectAsState()
    val error by repository.storageError.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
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
            if (!busy) HistoricalSessionDetail(repository, selected.recordingId!!)
        } else {
            if (history.isEmpty()) Text("No saved recordings")
            history.forEach { summary ->
                HorizontalDivider()
                SessionSummary(summary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val id = summary.recordingId
                    if (id != null) {
                        TextButton(enabled = !busy, onClick = { selectedId = id }) { Text("Open") }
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
private fun HistoricalSessionDetail(repository: LiveSessionRepository, id: String) {
    var overview by remember(id) { mutableStateOf<RecordingOverview?>(null) }
    var loading by remember(id) { mutableStateOf(true) }
    LaunchedEffect(id) {
        overview = repository.loadRecordingOverview(id)
        loading = false
    }
    if (loading) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val data = overview ?: run { Text("Recording file unavailable or damaged"); return }
    Text(if (data.dataSource.contains("MOCK")) "SIMULATED SOURCE — not vehicle measurements" else "Source: ${data.dataSource} · recorded observations")
    Text("${data.totalSamples} samples · ${data.signals.size} signals · ${fmt(data.spanNanos / 1e9)} s",
        style = MaterialTheme.typography.bodySmall)
    Text("หนึ่งกราฟต่อเซ็นเซอร์ • แกนเวลาเดียวกันเริ่มจากตัวอย่างแรก • CSV เก็บค่าต้นฉบับทั้งหมด",
        style = MaterialTheme.typography.bodySmall)
    data.signals.forEach { signal ->
        key(signal.pid) { RecordedSignalCard(signal, data.firstNanos, data.spanNanos) }
    }
}

@Composable
private fun RecordedSignalCard(signal: RecordedSignal, first: Long, span: Long) {
    Card(Modifier.fillMaxWidth().testTag("recorded-signal-${signal.pid}")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${signal.name} · ${signal.unit}", style = MaterialTheme.typography.titleMedium)
            if (signal.validCount == 0) {
                Text("ไม่มีค่าที่วัดได้ใน Session นี้")
            } else {
                Text("Min ${fmt(checkNotNull(signal.minimum))} · Max ${fmt(checkNotNull(signal.maximum))} · Avg ${fmt(checkNotNull(signal.average))}",
                    style = MaterialTheme.typography.bodySmall)
                Text("${signal.validCount} valid / ${signal.totalCount} observations",
                    style = MaterialTheme.typography.labelSmall)
                val minimum = checkNotNull(signal.minimum)
                val maximum = checkNotNull(signal.maximum)
                val amplitude = (maximum - minimum).coerceAtLeast(0.1)
                val ink = MaterialTheme.colorScheme.primary
                val grid = MaterialTheme.colorScheme.outlineVariant
                Text("${fmt(maximum)} ${signal.unit}", style = MaterialTheme.typography.labelSmall)
                Canvas(Modifier.fillMaxWidth().height(140.dp).semantics {
                    contentDescription = "${signal.name}, recorded ${signal.unit} versus elapsed time"
                }) {
                    for (i in 0..4) {
                        val y = size.height * i / 4f
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                    val path = Path()
                    var previous: RecordedPoint? = null
                    signal.points.forEach { point ->
                        val x = (((point.timeNanos - first).toDouble() / span.coerceAtLeast(1L)) * size.width).toFloat()
                        val y = if (maximum == minimum) size.height / 2f
                            else (size.height * (1 - (point.value - minimum) / amplitude)).toFloat()
                        if (previous?.segment != point.segment) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(ink, 1.5.dp.toPx(), Offset(x, y))
                        previous = point
                    }
                    drawPath(path, ink, style = Stroke(1.6.dp.toPx()))
                }
                Text("${fmt(minimum)} ${signal.unit}", style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0 s", style = MaterialTheme.typography.labelSmall)
                    Text("${fmt(span / 1e9)} s", style = MaterialTheme.typography.labelSmall)
                }
                if (signal.points.size < signal.validCount) Text("แสดงจุดจริงแบบย่อโดยรักษาค่าต่ำสุด/สูงสุด • ไม่แก้ไขข้อมูล CSV",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)
