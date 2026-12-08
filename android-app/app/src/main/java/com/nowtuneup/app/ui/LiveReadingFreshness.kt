package com.nowtuneup.app.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.DataFreshness
import com.nowtuneup.app.domain.model.TelemetryFreshness
import com.nowtuneup.app.domain.model.VehicleReading
import kotlinx.coroutines.delay

internal data class LiveReadingClock(val wallMillis: Long, val elapsedNanos: Long)

@Composable
internal fun liveReadingTimeMillis(
    readings: List<VehicleReading>,
    connectionState: ConnectionState,
    preferences: DashboardPreferences,
): LiveReadingClock {
    var expirationCount by remember { mutableIntStateOf(0) }
    val now = remember(readings, connectionState, expirationCount, preferences.delayedAfterMillis, preferences.staleAfterMillis) {
        LiveReadingClock(System.currentTimeMillis(), SystemClock.elapsedRealtimeNanos())
    }
    val next = TelemetryFreshness.nextExpirationDelay(readings, connectionState, now.wallMillis, preferences, now.elapsedNanos)
    // Key by the observation clock, not relative delay alone: a new sample can have the same window.
    LaunchedEffect(now, next) {
        if (next != null) {
            val spent = ((SystemClock.elapsedRealtimeNanos() - now.elapsedNanos) / 1_000_000L).coerceAtLeast(0L)
            delay((next - spent).coerceAtLeast(0L))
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
): DataFreshness = TelemetryFreshness.classify(reading, connectionState, now, preferences)

internal fun readingFreshness(
    reading: VehicleReading?,
    connectionState: ConnectionState,
    now: LiveReadingClock,
    preferences: DashboardPreferences,
): DataFreshness = TelemetryFreshness.classify(reading, connectionState, now.wallMillis, preferences, now.elapsedNanos)
