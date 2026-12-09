package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.feature.live.HistoricalSessionsPanel
import com.nowtuneup.app.feature.timeslip.PerformanceHistoryScreen
import com.nowtuneup.app.presentation.dashboard.MainViewModel
import dagger.hilt.android.EntryPointAccessors

/** Saved history never requests live PID polling. Preserve existing Performance history as default. */
@Composable
fun HistoryWorkspace(viewModel: MainViewModel, onStartPerformance: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) {
        EntryPointAccessors.fromApplication(context.applicationContext, NtuToolsEntryPoint::class.java).liveSessionRepository()
    }
    val preferences by viewModel.dashboardPreferences.collectAsState()
    var driving by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !driving, onClick = { driving = false }, label = { Text("Performance") },
                modifier = Modifier.testTag("history-performance-tab"))
            FilterChip(selected = driving, onClick = { driving = true }, label = { Text("Driving Sessions") },
                modifier = Modifier.testTag("history-driving-tab"))
        }
        Box(Modifier.weight(1f)) {
            if (driving) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item { HistoricalSessionsPanel(repository, preferences.drivingMode) }
            } else PerformanceHistoryScreen(viewModel, onStartPerformance)
        }
    }
}
