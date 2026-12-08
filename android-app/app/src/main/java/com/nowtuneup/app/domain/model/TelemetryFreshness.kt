package com.nowtuneup.app.domain.model

/** Runtime-only observation metadata. Derived data carries each real dependency's clock. */
data class TelemetryFreshnessSource(
    val updatedAt: Long,
    val sourceTimeNanos: Long?,
    val expectedIntervalMillis: Long?,
)

data class FreshnessWindow(val delayedAfterMillis: Long, val staleAfterMillis: Long)

object TelemetryFreshness {
    const val MAX_LEARNED_INTERVAL_MILLIS = 5_000L
    private const val MAX_ADAPTIVE_LIVE_MILLIS = 7_500L
    private const val MAX_ADAPTIVE_STALE_MILLIS = 15_000L

    fun window(preferences: DashboardPreferences, expectedIntervalMillis: Long?): FreshnessWindow {
        val baselineLive = preferences.delayedAfterMillis.coerceIn(500L, 10_000L)
        val baselineStale = preferences.staleAfterMillis.coerceIn(baselineLive + 500L, 30_000L)
        val interval = expectedIntervalMillis?.coerceIn(1L, MAX_LEARNED_INTERVAL_MILLIS) ?: 0L
        val live = maxOf(baselineLive, ((interval * 3 + 1) / 2).coerceAtMost(MAX_ADAPTIVE_LIVE_MILLIS))
        val stale = maxOf(baselineStale, live + 500L, (interval * 3).coerceAtMost(MAX_ADAPTIVE_STALE_MILLIS))
        return FreshnessWindow(live, stale)
    }

    private fun sources(reading: VehicleReading): List<TelemetryFreshnessSource> =
        reading.freshnessSources.ifEmpty {
            listOf(TelemetryFreshnessSource(reading.updatedAt, reading.sourceTimeNanos, reading.expectedIntervalMillis))
        }

    private fun age(source: TelemetryFreshnessSource, nowMillis: Long, nowNanos: Long?): Long {
        val timestamp = source.sourceTimeNanos
        if (timestamp != null && nowNanos != null) {
            if (timestamp <= 0 || timestamp > nowNanos) return Long.MAX_VALUE
            return (nowNanos - timestamp) / 1_000_000L
        }
        // Wall time is retained for legacy/synthetic preview observations without a monotonic clock.
        if (source.updatedAt <= 0 || source.updatedAt > nowMillis + 50L) return Long.MAX_VALUE
        return (nowMillis - source.updatedAt).coerceAtLeast(0L)
    }

    fun classify(
        reading: VehicleReading?,
        connection: ConnectionState,
        nowMillis: Long,
        preferences: DashboardPreferences,
        nowNanos: Long? = null,
    ): DataFreshness {
        when (connection) {
            ConnectionState.CONNECTED -> Unit
            ConnectionState.CONNECTING, ConnectionState.INITIALIZING, ConnectionState.DEVICE_DETECTED -> return DataFreshness.RECONNECTING
            else -> return DataFreshness.NO_DATA
        }
        if (reading == null) return DataFreshness.NO_DATA
        if (!reading.supported) return DataFreshness.UNSUPPORTED
        if (reading.value?.isFinite() != true) return DataFreshness.NO_DATA
        var delayed = false
        for (source in sources(reading)) {
            val age = age(source, nowMillis, nowNanos)
            val limit = window(preferences, source.expectedIntervalMillis)
            if (age > limit.staleAfterMillis) return DataFreshness.STALE
            if (age > limit.delayedAfterMillis) delayed = true
        }
        return if (delayed) DataFreshness.DELAYED else DataFreshness.LIVE
    }

    /** Time until the next classification boundary, including silent readings. */
    fun nextExpirationDelay(
        readings: List<VehicleReading>,
        connection: ConnectionState,
        nowMillis: Long,
        preferences: DashboardPreferences,
        nowNanos: Long? = null,
    ): Long? {
        if (connection != ConnectionState.CONNECTED) return null
        var next: Long? = null
        for (reading in readings) {
            if (!reading.supported || reading.value?.isFinite() != true) continue
            for (source in sources(reading)) {
                val age = age(source, nowMillis, nowNanos)
                val limit = window(preferences, source.expectedIntervalMillis)
                val remaining = when {
                    age <= limit.delayedAfterMillis -> limit.delayedAfterMillis - age + 1
                    age <= limit.staleAfterMillis -> limit.staleAfterMillis - age + 1
                    else -> continue
                }
                next = next?.let { minOf(it, remaining) } ?: remaining
            }
        }
        return next
    }
}
