package com.nowtuneup.app.feature.live

import org.junit.Assert.*
import org.junit.Test

class HistoricalAnalysisTest {
    private fun sample(i: Int, quality: SampleQuality = SampleQuality.VALID) =
        TelemetrySample("recording", i * 1_000_000_000L, i * 1000L, 13, "Speed",
            if (quality == SampleQuality.VALID) i.toDouble() else null, "km/h", quality)

    @Test fun pagesCoverEverySampleBeyondOldPreviewLimit() {
        val count = 20_005
        val pages = (0..10).map { index ->
            historicalPage(index, "USB", count) { visit -> repeat(count) { visit(sample(it)) } }
        }
        assertEquals(11, pages.first().pageCount)
        assertEquals(count, pages.sumOf { it.samples.size })
        assertEquals((0 until count).map { it.toDouble() }, pages.flatMap { p -> p.samples.map { it.value } })
        assertEquals(5, pages.last().samples.size)
        assertEquals((count-1) * 1_000_000_000L, pages.last().sessionLastNanos)
    }

    @Test fun incompleteAndOutOfRangePagesAreRejected() {
        assertTrue(runCatching { historicalPage(0, "USB", 2) { it(sample(0)) } }.isFailure)
        assertTrue(runCatching { historicalPage(1, "USB", 1) { it(sample(0)) } }.isFailure)
    }

    @Test fun zoomAndPanPreserveActualTimeBounds() {
        val data = listOf(sample(0), sample(100))
        assertEquals(HistoricalViewport(0, 100_000_000_000), historicalViewport(data, 1, 1f))
        assertEquals(HistoricalViewport(75_000_000_000, 100_000_000_000), historicalViewport(data, 4, 1f))
        assertEquals(HistoricalViewport(0, 25_000_000_000), historicalViewport(data, 4, 0f))
    }

    @Test fun replayAndCursorNeverInventValues() {
        val data = listOf(sample(0), sample(2, SampleQuality.DISCONNECTED), sample(10))
        assertNull(historicalValueAt(data, 2_000_000_000))
        assertNull(historicalValueAt(data, 6_000_000_000))
        assertEquals(10.0, historicalValueAt(data, 10_000_000_000)?.value)
        assertEquals(0.4, replayCursor(0.0, 1_000_000_000, 10_000_000_000, 4), 0.00001)
        assertEquals(1.0, replayCursor(0.9, 1_000_000_000, 1_000_000_000, 4), 0.00001)
    }
}
