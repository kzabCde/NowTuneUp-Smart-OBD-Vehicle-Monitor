package com.nowtuneup.app.presentation

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.feature.live.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class TelemetryPersistenceTest {
    @Test fun recordingReopensWithSourceTimestampsAndDeletesItsOwnFile(): Unit = runBlocking {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "telemetry-test-${UUID.randomUUID()}"
        val folder = File(base.cacheDir, prefix).apply { mkdirs() }
        val isolated = object : ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int) = base.getSharedPreferences("$prefix-$name", mode)
            override fun getFilesDir(): File = folder
        }
        val repository = LiveSessionRepository(isolated)
        withTimeout(15_000) { repository.recording.first { !it.preparing } }
        repository.ingest(listOf(VehicleReading(0x0D, "Speed", 99.0, "km/h", sourceTimeNanos = SystemClock.elapsedRealtimeNanos())))
        assertTrue(repository.history.value.isEmpty())
        repository.start(source = "MOCK — instrumentation fixture")
        assertTrue(repository.recording.value.active)
        val sourceTime = SystemClock.elapsedRealtimeNanos()
        val reading = VehicleReading(0x0D, "Speed", 42.0, "km/h", sourceTimeNanos = sourceTime)
        repository.ingest(listOf(reading)); repository.ingest(listOf(reading))
        assertTrue(repository.history.value.isEmpty())
        repository.stop()
        repository.ingest(listOf(VehicleReading(0x0D, "Speed", 100.0, "km/h", sourceTimeNanos = SystemClock.elapsedRealtimeNanos())))
        val summary = withTimeout(15_000) { repository.history.first { it.isNotEmpty() }.single() }
        withTimeout(15_000) { repository.recording.first { !it.active && !it.saving } }
        val reopened = LiveSessionRepository(isolated)
        withTimeout(15_000) { reopened.recording.first { !it.preparing } }
        val raw = reopened.loadRecording(summary.recordingId!!)!!
        assertEquals(1, raw.samples.size)
        assertEquals(sourceTime, raw.samples.single().sourceTimeNanos)
        assertEquals("km/h", raw.samples.single().unit)
        assertTrue(raw.dataSource.contains("MOCK"))
        val page = reopened.loadHistoricalPage(summary.recordingId, 0)!!
        assertEquals(raw.samples, page.samples)
        assertEquals(1, page.totalSamples)
        val overview = reopened.loadRecordingOverview(summary.recordingId)!!
        assertEquals(1, overview.totalSamples)
        assertEquals(42.0, overview.signals.single().points.single().value, 0.0)
        val detail = reopened.loadRecordingWindow(summary.recordingId, RecordingTimeWindow(sourceTime, sourceTime + 1_000_000L))!!
        assertEquals(sourceTime, detail.signals.single().points.single().timeNanos)
        assertEquals(1, detail.totalSamples)
        reopened.delete(summary)
        withTimeout(15_000) { reopened.history.first { it.isEmpty() } }
        assertNull(reopened.loadRecording(summary.recordingId))
        folder.deleteRecursively()
        base.getSharedPreferences("$prefix-ntu_live_sessions", Context.MODE_PRIVATE).edit().clear().commit()
        Unit
    }
}
