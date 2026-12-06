package com.nowtuneup.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.DataFreshness
import com.nowtuneup.app.domain.model.VehicleReading
import kotlinx.coroutines.delay

@Composable
internal fun liveReadingTimeMillis(
    readings: List<VehicleReading>,
    connectionState: ConnectionState,
    preferences: DashboardPreferences,
): Long {
    var expirationCount by remember { mutableIntStateOf(0) }
    val liveWindow = preferences.delayedAfterMillis
    val staleWindow = preferences.staleAfterMillis
    val now = remember(readings, connectionState, expirationCount, liveWindow, staleWindow) {
        System.currentTimeMillis()
    }
    val nextExpiration = if (connectionState == ConnectionState.CONNECTED) {
        readings.asSequence()
            .filter { it.supported && it.value?.isFinite() == true }
            .flatMap { sequenceOf(it.updatedAt + liveWindow + 1, it.updatedAt + staleWindow + 1) }
            .filter { it > now }
            .minOrNull()
    } else null
    // Incoming readings update the clock immediately. The timer only expires silent readings.
    LaunchedEffect(nextExpiration) {
        if (nextExpiration != null) {
            var remainingMillis = nextExpiration - System.currentTimeMillis()
            while (remainingMillis > 0L) {
                delay(remainingMillis)
                remainingMillis = nextExpiration - System.currentTimeMillis()
            }
            expirationCount++
        }
    }
    return now
}

internal fun readingFreshness(
    reading: VehicleReading?,
    connectionState: ConnectionState,
    now: Long,
    preferences: DashboardPreferences,
): DataFreshness {
    when (connectionState) {
        ConnectionState.CONNECTED -> Unit
        ConnectionState.CONNECTING, ConnectionState.INITIALIZING, ConnectionState.DEVICE_DETECTED -> return DataFreshness.RECONNECTING
        else -> return DataFreshness.NO_DATA
    }
    if (reading == null) return DataFreshness.NO_DATA
    if (!reading.supported) return DataFreshness.UNSUPPORTED
    if (reading.value?.isFinite() != true) return DataFreshness.NO_DATA
    val age = (now - reading.updatedAt).coerceAtLeast(0L)
    return when {
        age <= preferences.delayedAfterMillis -> DataFreshness.LIVE
        age <= preferences.staleAfterMillis -> DataFreshness.DELAYED
        else -> DataFreshness.STALE
    }
}
