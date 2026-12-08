package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.feature.live.TelemetryBuffer
import com.nowtuneup.app.feature.live.SampleQuality
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceDeliveryTest {
    private fun reading(pid: Int, time: Long, value: Double?) =
        VehicleReading(pid, "PID $pid", value, "", updatedAt = time, sourceTimeNanos = time * 1_000_000L)

    @Test fun sourceStatsRetainPeakWithoutUiCollector() {
        val stats = SourceReadingStats()
        listOf(20.0, 99.0, 25.0).forEachIndexed { i, value -> stats.record(reading(12, i + 1L, value)) }
        stats.record(reading(12, 4, Double.NaN))
        assertEquals(99.0, stats.values.value.getValue(12).maximum!!, 0.0)
        assertEquals(20.0, stats.values.value.getValue(12).minimum!!, 0.0)
        stats.reset()
        assertTrue(stats.values.value.isEmpty())
    }

    @Test fun sourceBufferKeepsEveryObservationAndDisconnectsAllPreviouslyTrackedPids() {
        val buffer = TelemetryBuffer()
        repeat(100) { i ->
            val t = i + 1L
            buffer.accept(listOf(reading(if (i % 2 == 0) 12 else 13, t, i.toDouble())), true, t * 1_000_000L, t, "run")
        }
        assertEquals(100, buffer.size)
        val markers = buffer.accept(emptyList(), false, 101_000_000, 101, "run")
        assertEquals(setOf(12, 13), markers.map { it.pid }.toSet())
        assertTrue(markers.all { it.quality == SampleQuality.DISCONNECTED && it.value == null })
    }

    @Test fun boundedSuspendingEventDeliveryDoesNotConflateRapidObservations() = runTest {
        val events = MutableSharedFlow<Int>(extraBufferCapacity = 64)
        val received = mutableListOf<Int>()
        backgroundScope.launch { events.collect { received += it; kotlinx.coroutines.delay(1) } }
        runCurrent()
        repeat(200) { events.emit(it) }
        kotlinx.coroutines.delay(200)
        assertEquals((0 until 200).toList(), received)
    }
}
