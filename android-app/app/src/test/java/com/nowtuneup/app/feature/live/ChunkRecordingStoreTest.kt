package com.nowtuneup.app.feature.live

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.StringWriter

class ChunkRecordingStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val id = "12345678-1234-1234-1234-123456789abc"
    private fun sample(n: Int) = TelemetrySample(id, n * 1000000000L, n * 1000L, 13, "Speed",
        n.toDouble(), "km/h", SampleQuality.VALID)
    private fun manifest(count: Int) = CaptureManifest(
        LiveSessionSummary(0, 1000, 1000, count, emptyList(), id, "Stopped"), "USB")

    @Test fun committedChunksRoundTripInOrderAndExportEverySample() {
        val root = folder.newFolder()
        val store = ChunkRecordingStore(root)
        store.begin(CaptureHeader(id, 0, "USB"))
        store.append(id, 0, listOf(sample(1), sample(2)))
        store.append(id, 1, listOf(sample(3).copy(value = null, quality = SampleQuality.DISCONNECTED)))
        store.finish(id, manifest(3))
        val reopened = ChunkRecordingStore(root)
        assertEquals(3, reopened.preview(id)?.totalSampleCount)
        assertEquals(listOf(1.0, 2.0, null), reopened.preview(id)?.samples?.map { it.value })
        val csv = StringWriter()
        assertTrue(reopened.export(id, csv))
        assertEquals(4, csv.toString().trim().lines().size)
        assertTrue(csv.toString().contains("DISCONNECTED"))
    }

    @Test fun incompleteSessionHasRecoverableHeaderAndOnlyCommittedChunks() {
        val root = folder.newFolder()
        val store = ChunkRecordingStore(root)
        val header = CaptureHeader(id, 0, "MOCK")
        store.begin(header)
        store.append(id, 0, listOf(sample(1)))
        java.io.File(root, "$id.chunks/00000001.json.tmp").writeText("incomplete")
        val reopened = ChunkRecordingStore(root)
        assertEquals(listOf(header), reopened.headers())
        assertNull(reopened.manifest(id))
        val recovered = mutableListOf<TelemetrySample>()
        reopened.forEachSample(id) { recovered.add(it) }
        assertEquals(listOf(sample(1)), recovered)
    }

    @Test fun storageQuotaRejectsChunkWithoutDestroyingCommittedData() {
        val root = folder.newFolder()
        val store = ChunkRecordingStore(root, sessionLimit = 66000, totalLimit = 66000)
        store.begin(CaptureHeader(id, 0, "USB"))
        assertTrue(runCatching { store.append(id, 0, List(256) { sample(it) }) }.isFailure)
        assertEquals(listOf(CaptureHeader(id, 0, "USB")), store.headers())
        assertNull(store.manifest(id))
        store.delete(id)
        assertTrue(store.headers().isEmpty())
    }

    @Test fun actualChunkFilesCrossOldLimitAndRetainFullCsvAndLastPage() {
        val store = ChunkRecordingStore(folder.newFolder())
        val count = 20_001
        store.begin(CaptureHeader(id, 0, "USB"))
        (0 until count).chunked(RecordingLimits.CHUNK_SAMPLES).forEachIndexed { index, values ->
            store.append(id, index, values.map(::sample))
        }
        store.finish(id, manifest(count))
        assertEquals(count, store.page(id, 0)?.totalSamples)
        assertEquals(0.0, store.page(id, 0)?.samples?.first()?.value)
        assertEquals(listOf(20_000.0), store.page(id, 10)?.samples?.map { it.value })
        assertEquals(20_000, store.preview(id)?.samples?.size)
        val csv = StringWriter()
        assertTrue(store.export(id, csv))
        assertEquals(count + 1, csv.toString().trim().lines().size)
    }

    @Test fun missingCommittedChunkFailsClosed() {
        val root = folder.newFolder()
        val store = ChunkRecordingStore(root)
        store.begin(CaptureHeader(id, 0, "USB"))
        store.append(id, 0, listOf(sample(1)))
        store.append(id, 1, listOf(sample(2)))
        store.finish(id, manifest(2))
        assertTrue(java.io.File(root, "$id.chunks/00000000.json").delete())
        assertTrue(runCatching { store.page(id, 0) }.isFailure)
        assertTrue(runCatching { store.export(id, StringWriter()) }.isFailure)
    }

    @Test fun captureFilterCanAcceptMoreThanOldLimitWithoutRetainingRawSamples() {
        val filter = TelemetryBuffer(retainSamples = false)
        repeat(21_000) { index ->
            val time = (index + 1L) * 10_000_000
            val reading = com.nowtuneup.app.domain.model.VehicleReading(13, "Speed", 40.0, "km/h",
                updatedAt = time / 1_000_000, sourceTimeNanos = time)
            assertEquals(1, filter.accept(listOf(reading), true, time, time / 1_000_000, id).size)
        }
        assertEquals(0, filter.size)
    }
}
