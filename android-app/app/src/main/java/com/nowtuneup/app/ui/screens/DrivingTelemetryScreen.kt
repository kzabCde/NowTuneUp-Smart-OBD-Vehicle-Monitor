package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.feature.live.TelemetryPanel
import com.nowtuneup.app.presentation.dashboard.MainViewModel
import com.nowtuneup.app.ui.components.NtuScreenHeader
import dagger.hilt.android.EntryPointAccessors

/** Presentation only: the application-scoped repository owns capture across routes. */
@Composable
fun DrivingTelemetryScreen(viewModel: MainViewModel, onOpenConnection: () -> Unit) {
    val connection by viewModel.connection.collectAsState()
    val connectionUi by viewModel.connectionUiState.collectAsState()
    val preferences by viewModel.dashboardPreferences.collectAsState()
    val context = LocalContext.current
    val repository = remember(context.applicationContext) {
        EntryPointAccessors.fromApplication(context.applicationContext, NtuToolsEntryPoint::class.java)
            .liveSessionRepository()
    }
    val samples by repository.samples.collectAsState()
    val connected = connection == ConnectionState.CONNECTED && connectionUi.initialization.ecuConnected
    LazyColumn(Modifier.fillMaxSize().testTag("driving-telemetry-workspace"),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            NtuScreenHeader("Driving Telemetry", "กราฟและการบันทึกจากข้อมูลจริง • ตรวจสอบรายละเอียดเมื่อจอดรถ")
        }
        if (!connected) item {
            OutlinedButton(onClick = onOpenConnection, modifier = Modifier.fillMaxWidth()) {
                Text("ตั้งค่าการเชื่อมต่อ")
            }
        }
        item {
            TelemetryPanel(repository, samples, connected, connectionUi.transportType.name,
                inspectionLocked = preferences.drivingMode)
        }
    }
}
