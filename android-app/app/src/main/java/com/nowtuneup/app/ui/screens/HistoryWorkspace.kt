package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.feature.timeslip.PerformanceHistoryScreen
import com.nowtuneup.app.presentation.dashboard.MainViewModel

/** Performance history stays independent; driving history links to its single canonical workspace. */
@Composable
fun HistoryWorkspace(viewModel: MainViewModel, onStartPerformance: () -> Unit, onOpenTelemetry: () -> Unit = {}) {
    var driving by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !driving, onClick = { driving = false }, label = { Text("Performance") },
                modifier = Modifier.testTag("history-performance-tab"))
            FilterChip(selected = driving, onClick = { driving = true }, label = { Text("Driving Sessions") },
                modifier = Modifier.testTag("history-driving-tab"))
        }
        Box(Modifier.weight(1f)) {
            if (driving) Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Driving Sessions", style = MaterialTheme.typography.titleLarge)
                Text("บันทึกและดูกราฟย้อนหลังจากหน้า Driving Telemetry เพียงที่เดียว")
                Button(onClick = onOpenTelemetry, modifier = Modifier.fillMaxWidth().testTag("history-open-recordings")) {
                    Text("เปิด Driving Telemetry")
                }
            } else PerformanceHistoryScreen(viewModel, onStartPerformance)
        }
    }
}
