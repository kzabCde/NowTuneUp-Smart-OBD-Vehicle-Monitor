package com.nowtuneup.app.feature.live

import org.junit.Assert.*
import org.junit.Test

class RecordingOverviewTest {
    private fun sample(pid: Int, t: Long, v: Double?, quality: SampleQuality = SampleQuality.VALID) =
        TelemetrySample("test", t, t / 1_000_000, pid, "PID $pid", v, if (pid == 12) "rpm" else "km/h", quality)

    @Test fun separateSignalsSpanWholeSessionAndRetainMeasuredExtrema() {
        val samples = (1..5000).flatMap { i ->
            listOf(sample(12, i * 100_000_000L, if (i == 2201) 9000.0 else 1200.0),
                sample(13, i * 100_000_000L + 1, if (i == 2100) 2.0 else 70.0))
        }
        val overview = recordingOverview("OBD", samples.size) { visit -> samples.forEach(visit) }
        assertEquals(samples.size, overview.totalSamples)
        assertEquals(2, overview.signals.size)
        assertEquals(samples.first().sourceTimeNanos, overview.firstNanos)
        assertEquals(samples.last().sourceTimeNanos, overview.lastNanos)
        val rpm = overview.signals.first { it.pid == 12 }
        val speed = overview.signals.first { it.pid == 13 }
        assertEquals(5000, rpm.validCount)
        assertEquals(9000.0, rpm.maximum!!, 0.0)
        assertTrue(rpm.points.any { it.value == 9000.0 })
        assertTrue(speed.points.any { it.value == 2.0 })
        assertTrue(rpm.points.size <= 1024)
        assertEquals("rpm", rpm.unit)
        assertEquals("km/h", speed.unit)
    }

    @Test fun invalidAndDisconnectedEventsNeverJoinSegmentsOrBecomeZero() {
        val samples = listOf(sample(12, 1L, 10.0), sample(12, 2L, null, SampleQuality.DISCONNECTED),
            sample(12, 3L, 20.0), sample(12, 2_000_000_003L, 30.0),
            sample(13, 4L, null, SampleQuality.INVALID))
        val result = recordingOverview("OBD", samples.size) { visit -> samples.forEach(visit) }
        val rpm = result.signals.first { it.pid == 12 }
        assertEquals(4, rpm.totalCount)
        assertEquals(3, rpm.validCount)
        assertEquals(3, rpm.points.map { it.segment }.distinct().size)
        assertEquals(10.0, rpm.minimum!!, 0.0)
        assertTrue(result.signals.first { it.pid == 13 }.points.isEmpty())
    }

    @Test fun millisecondWindowRetainsAllActualSubMillisecondTimestamps() {
        val first = 5_000_000_000L
        val samples = listOf(sample(12, first, 10.0), sample(12, first + 200_000, 11.0),
            sample(12, first + 999_999, 12.0), sample(12, first + 1_000_001, 13.0),
            sample(13, first + 2_000_000, 20.0))
        val window = recordingTimeWindow(first, samples.last().sourceTimeNanos, 0, 1)
        val result = recordingWindow("OBD", samples.size, window) { visit -> samples.forEach(visit) }
        assertEquals(3, result.totalSamples)
        assertEquals(listOf(first, first + 200_000, first + 999_999),
            result.signals.first { it.pid == 12 }.points.map { it.timeNanos })
        assertEquals(0, result.signals.first { it.pid == 13 }.validCount)
        assertEquals(1_000_000L, result.spanNanos)
    }

    @Test fun smallWindowHasEverySampleAndFinalFractionalMillisIsReachable() {
        val first = 10_000_000_000L
        val samples = (0..500).map { sample(12, first + it * 10_000L, it.toDouble()) }
        val view = recordingTimeWindow(first, samples.last().sourceTimeNanos, 0, 10)
        val data = recordingWindow("OBD", samples.size, view) { visit -> samples.forEach(visit) }
        assertEquals(samples.size, data.signals.single().points.size)
        val end = recordingTimeWindow(first, first + 2_500_000L, 2, 1)
        assertEquals(first + 2_500_000L, end.last)
    }

    @Test fun mismatchedSampleCountRejected() {
        assertTrue(runCatching { recordingOverview("OBD", 2) { it(sample(12, 1L, 1.0)) } }.isFailure)
    }
}
