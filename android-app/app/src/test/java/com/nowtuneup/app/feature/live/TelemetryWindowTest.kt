package com.nowtuneup.app.feature.live

import org.junit.Assert.*
import org.junit.Test

class TelemetryWindowTest {
    private fun sample(seconds: Long, pid: Int = 13, quality: SampleQuality = SampleQuality.VALID) =
        TelemetrySample("live", seconds * 1_000_000_000L, seconds * 1000L, pid, "Speed",
            if (quality == SampleQuality.VALID) 42.0 else null, "km/h", quality)

    @Test fun windowUsesLatestSourceTimestampAndRetainsGaps() {
        val samples = listOf(sample(1), sample(40), sample(70, 12), sample(100, quality = SampleQuality.DISCONNECTED))
        assertEquals(samples.drop(2), telemetryWindow(samples, 30))
        assertEquals(samples.drop(1), telemetryWindow(samples, 60))
        assertEquals(samples, telemetryWindow(samples, 300))
        assertEquals(SampleQuality.DISCONNECTED, telemetryWindow(samples, 30).last().quality)
    }

    @Test fun allAndEmptyWindowsNeverCreateSamples() {
        val samples = listOf(sample(5))
        assertEquals(samples, telemetryWindow(samples, 0))
        assertEquals(emptyList<TelemetrySample>(), telemetryWindow(emptyList(), 60))
    }
}
