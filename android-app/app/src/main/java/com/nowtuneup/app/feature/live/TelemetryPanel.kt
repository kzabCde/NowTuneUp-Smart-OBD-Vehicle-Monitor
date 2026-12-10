package com.nowtuneup.app.feature.live

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** One recording entry point; no chart or rolling source buffer exists outside a saved session. */
@Composable
fun TelemetryPanel(repository: LiveSessionRepository, connected: Boolean, source: String,
    inspectionLocked: Boolean = false, onOpenDashboard: () -> Unit = {}) {
    val recording by repository.recording.collectAsState()
    val storageError by repository.storageError.collectAsState()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth().testTag("recording-controls")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (recording.active) "กำลังบันทึก" else if (recording.saving) "กำลังบันทึกลงไฟล์"
                    else "บันทึกการขับขี่", style = MaterialTheme.typography.titleLarge)
                Text(if (source.contains("MOCK")) "SIMULATED SOURCE — not vehicle measurements" else "Source: $source",
                    style = MaterialTheme.typography.bodySmall)
                if (recording.active) {
                    Text("${recording.readingFrames} source samples · ${recording.trackedMetricCount} signals",
                        modifier = Modifier.testTag("recording-sample-count"))
                    Text("กลับไปใช้เกจได้ การบันทึกยังทำงานต่อ", style = MaterialTheme.typography.bodySmall)
                } else if (recording.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Text("กดเริ่มบันทึก แล้วกดหยุดเพื่อสร้าง Session และกราฟย้อนหลัง",
                    style = MaterialTheme.typography.bodySmall)
                if (recording.active && !connected) Text("การเชื่อมต่อขาดหาย • บันทึกช่องว่าง ไม่มีการเติมค่าเป็นศูนย์",
                    color = MaterialTheme.colorScheme.error)
                Button(modifier = Modifier.fillMaxWidth().testTag("recording-start-stop"),
                    enabled = !recording.saving && !recording.preparing && (connected || recording.active),
                    onClick = { if (recording.active) repository.stop() else repository.start(source = source) }) {
                    Text(if (recording.saving) "กำลังบันทึก…" else if (recording.preparing) "กำลังเตรียม…"
                        else if (recording.active) "หยุดและบันทึก" else "เริ่มบันทึก")
                }
                if (recording.active) OutlinedButton(onClick = onOpenDashboard, modifier = Modifier.fillMaxWidth()
                    .testTag("recording-return-dashboard")) { Text("กลับไปหน้าเกจ") }
                Text("สูงสุด 250,000 ตัวอย่าง / 4 ชั่วโมง / 64 MiB ต่อ Session",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (inspectionLocked) Text("จอดรถและปิด Driving Mode ก่อนดูกราฟย้อนหลัง", style = MaterialTheme.typography.bodySmall)
        HistoricalSessionsPanel(repository, inspectionLocked)
    }
}
