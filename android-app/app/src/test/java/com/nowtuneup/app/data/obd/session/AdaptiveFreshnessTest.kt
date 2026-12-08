package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveFreshnessTest {
    private val preferences = DashboardPreferences()
    private val connected = ConnectionState.CONNECTED
    private val reading = VehicleReading(0x05, "Coolant", 0.0, "C", updatedAt = 10_000L, sourceTimeNanos = 10_000_000_000L)
    private fun state(value: VehicleReading?, age: Long, connection: ConnectionState = connected) =
        TelemetryFreshness.classify(value, connection, 10_000L + age, preferences, (10_000L + age) * 1_000_000L)

    @Test fun slowHealthyPidLearnsOnlyAfterThreeSuccessfulIntervals() {
        val tracker = PidIntervalTracker()
        for (time in listOf(1000L, 3000L, 5000L)) assertNull(tracker.record(5, time * 1_000_000L))
        assertEquals(2000L, tracker.record(5, 7000L * 1_000_000L))
        assertNull(tracker.record(12, 7100L * 1_000_000L))
        assertEquals(DataFreshness.LIVE, state(reading.copy(expectedIntervalMillis = 2000), 3000))
        assertEquals(DataFreshness.DELAYED, state(reading.copy(expectedIntervalMillis = 2000), 3001))
        assertEquals(DataFreshness.STALE, state(reading.copy(expectedIntervalMillis = 2000), 6001))
    }

    @Test fun boundsAndFailureResetDoNotExtendSilence() {
        val tracker = PidIntervalTracker()
        repeat(4) { tracker.record(5, (1000L + it * 2000L) * 1_000_000L) }
        tracker.reset()
        assertNull(tracker.record(5, 9000L * 1_000_000L))
        assertNull(tracker.record(5, 20_000L * 1_000_000L))
        assertEquals(FreshnessWindow(7500, 15000), TelemetryFreshness.window(preferences, Long.MAX_VALUE))
        assertEquals(DataFreshness.STALE, state(reading.copy(expectedIntervalMillis = 5000), 15001))
    }

    @Test fun zeroMissingUnsupportedDisconnectedAndNonFiniteAreDistinct() {
        assertEquals(DataFreshness.LIVE, state(reading, 100))
        assertEquals(DataFreshness.NO_DATA, state(reading.copy(value = null), 100))
        assertEquals(DataFreshness.NO_DATA, state(reading.copy(value = Double.NaN), 100))
        assertEquals(DataFreshness.NO_DATA, state(reading.copy(value = Double.POSITIVE_INFINITY), 100))
        assertEquals(DataFreshness.UNSUPPORTED, state(reading.copy(supported = false), 100))
        assertEquals(DataFreshness.NO_DATA, state(reading, 100, ConnectionState.DISCONNECTED))
        assertEquals(DataFreshness.RECONNECTING, state(reading, 100, ConnectionState.CONNECTING))
    }

    @Test fun derivedValueInheritsWorstDependencyAndUsesMonotonicTime() {
        val derived = reading.copy(freshnessSources = listOf(
            TelemetryFreshnessSource(10000, 10_000_000_000L, 2000),
            TelemetryFreshnessSource(9000, 9_000_000_000L, null),
        ))
        assertEquals(DataFreshness.LIVE, state(derived, 200))
        assertEquals(DataFreshness.DELAYED, state(derived, 201))
        assertEquals(DataFreshness.STALE, state(derived, 2001))
        assertEquals(DataFreshness.DELAYED, TelemetryFreshness.classify(derived, connected, 1L, preferences, 10_201_000_000L))
    }

    @Test fun silentExpirationDeadlineDoesNotRequireAnotherObservation() {
        val slow = reading.copy(expectedIntervalMillis = 2000)
        assertEquals(3001L, TelemetryFreshness.nextExpirationDelay(listOf(slow), connected, 10000, preferences, 10_000_000_000L))
        assertEquals(3000L, TelemetryFreshness.nextExpirationDelay(listOf(slow), connected, 13001, preferences, 13_001_000_000L))
        assertNull(TelemetryFreshness.nextExpirationDelay(listOf(slow), connected, 16001, preferences, 16_001_000_000L))
    }

    @Test fun medianResistsOneLongSuccessfulInterval() {
        val tracker = PidIntervalTracker()
        listOf(1000L, 2000L, 3000L, 4000L, 5000L).forEach { tracker.record(5, it * 1_000_000L) }
        assertEquals(1000L, tracker.record(5, 9000L * 1_000_000L))
    }
}
