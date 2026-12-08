package com.nowtuneup.app.ui.connection

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.data.obd.session.PollingStatistics
import com.nowtuneup.app.ui.components.NtuPanel
import java.util.Locale

@Composable
fun PollingStatisticsPanel(stats: PollingStatistics, connected: Boolean, simulated: Boolean = false) {
    var expanded by remember { mutableStateOf(false) }
    val live = connected && stats.connected
    fun format(value: Double?, unit: String) = if (live && value != null) String.format(Locale.US, "%.2f %s", value, unit) else "—"
    val facts = listOf(
        "PID ที่อ่านอยู่" to if (live) stats.activePidCount.toString() else "—",
        "คำสั่งที่ส่ง / วินาที" to format(stats.commandsPerSecond, "cmd/s"),
        "ค่าที่อ่านสำเร็จ / วินาที" to format(stats.responsesPerSecond, "obs/s"),
        "เวลาเฉลี่ยต่อรอบ" to format(stats.averageRoundMillis, "ms"),
        "Latency เฉลี่ย" to format(stats.averageLatencyMillis, "ms"),
        "Latency P95" to format(stats.p95LatencyMillis, "ms"),
        "อัตราสำเร็จ (session)" to format(stats.successRate?.times(100), "%"),
        "ส่งสำเร็จระดับ transport" to stats.transmitted.toString(),
        "ค่าที่ถอดรหัสสำเร็จ" to stats.successful.toString(),
        "Timeout" to stats.timeouts.toString(),
        "Error (ไม่รวม timeout)" to stats.errors.toString(),
        "Retry / Cancelled" to "${stats.retries} / ${stats.cancelled}",
    )
    NtuPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Polling statistics", style = MaterialTheme.typography.titleMedium)
            Text(when {
                simulated -> "แหล่งข้อมูลจำลอง · ไม่ใช่ผลวัดรถจริง"
                !live -> "ไม่ได้เชื่อมต่อ · ตัวนับจาก session ล่าสุด"
                stats.activePidCount == 0 -> "ไม่มี PID ที่ร้องขอ · เปิดข้อมูลสดเพื่อวัด"
                stats.performance -> "Speed Priority · Time Slip"
                else -> "Equal Round-Robin · หน้าต่างวัด 10 วินาที"
            }, style = MaterialTheme.typography.bodySmall)
            facts.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                            Text(value, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
            if (live && stats.pids.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "ซ่อน Sampling rate ต่อ PID" else "ดู Sampling rate ต่อ PID") }
                if (expanded) stats.pids.forEach { pid ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("01%02X".format(pid.pid))
                        Text(format(pid.samplingHz, "Hz"))
                        Text(pid.lastUpdateAgeMillis?.let { "$it ms" } ?: "—")
                    }
                }
            }
            Text("เฉพาะคำสั่ง Polling Mode 01; ไม่รวม AT / Diagnostics. Hz ของแต่ละ PID ไม่เท่ากับ command throughput. เวลาอัปเดตล่าสุดเป็นอายุข้อมูลที่อ่านสำเร็จ ไม่ใช่การรับรองความสด", style = MaterialTheme.typography.bodySmall)
        }
    }
}
