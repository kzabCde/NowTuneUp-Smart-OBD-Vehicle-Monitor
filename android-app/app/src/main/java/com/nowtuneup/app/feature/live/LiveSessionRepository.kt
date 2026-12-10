package com.nowtuneup.app.feature.live

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nowtuneup.app.domain.model.VehicleReading
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import java.io.Writer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveMetricSummary(
    val pid: Int,
    val name: String,
    val unit: String,
    val minimum: Double,
    val maximum: Double,
    val average: Double,
    val latest: Double,
    val sampleCount: Int,
)

data class LiveSessionSummary(
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationMillis: Long,
    val readingFrames: Int,
    val metrics: List<LiveMetricSummary>,
    val recordingId: String? = null,
    val stopReason: String? = null,
)

data class LiveRecordingState(
    val active: Boolean = false,
    val startedAtMillis: Long = 0L,
    val readingFrames: Int = 0,
    val trackedMetricCount: Int = 0,
    val saving: Boolean = false,
    val preparing: Boolean = false,
)

private data class MetricAccumulator(
    val pid: Int,
    val name: String,
    val unit: String,
    var minimum: Double,
    var maximum: Double,
    var total: Double,
    var latest: Double,
    var count: Int,
) {
    fun add(value: Double) {
        minimum = minOf(minimum, value)
        maximum = maxOf(maximum, value)
        total += value
        latest = value
        count += 1
    }

    fun summary(): LiveMetricSummary = LiveMetricSummary(
        pid = pid,
        name = name,
        unit = unit,
        minimum = minimum,
        maximum = maximum,
        average = if (count > 0) total / count else latest,
        latest = latest,
        sampleCount = count,
    )
}

/** Producer is bounded and never waits for file I/O. One writer owns the active recording. */
private class ActiveCapture(val header: CaptureHeader, val startedNanos: Long) {
    val queue = Channel<List<TelemetrySample>>(RecordingLimits.QUEUE_CHUNKS)
    val pending = ArrayList<TelemetrySample>(RecordingLimits.CHUNK_SAMPLES)
    val metrics = mutableSetOf<Int>()
    var finalBatch: List<TelemetrySample> = emptyList()
    var accepted = 0
    var stoppedAt = header.startedAtMillis
    var durationMillis = 0L
    var reason = "Stopped by user"
    @Volatile var cancelled = false
    var watchdog: Job? = null
}

@Singleton
class LiveSessionRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val historyType = object : TypeToken<List<LiveSessionSummary>>() {}.type
    private val directory = java.io.File(context.filesDir, "telemetry-v1").apply { mkdirs() }
    private val chunks = ChunkRecordingStore(directory)
    private val ioScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val storageLock = Any()
    private val rawFilter = TelemetryBuffer(retainSamples = false)
    private var capture: ActiveCapture? = null
    private val _storageError = MutableStateFlow<String?>(null)
    val storageError = _storageError.asStateFlow()
    private val _recording = MutableStateFlow(LiveRecordingState(preparing = true))
    val recording: StateFlow<LiveRecordingState> = _recording.asStateFlow()
    private val _history = MutableStateFlow(readHistory())
    val history: StateFlow<List<LiveSessionSummary>> = _history.asStateFlow()

    init {
        ioScope.launch {
            synchronized(storageLock) {
                runCatching { recoverInterrupted() }
                    .onFailure { _storageError.value = "Recording recovery incomplete: ${it.message}" }
            }
            synchronized(this@LiveSessionRepository) { _recording.value = LiveRecordingState() }
        }
    }

    @Synchronized
    fun start(nowMillis: Long = System.currentTimeMillis(), source: String = "OBD") {
        if (capture != null || _recording.value.preparing) return
        val session = ActiveCapture(CaptureHeader(java.util.UUID.randomUUID().toString(), nowMillis, source),
            android.os.SystemClock.elapsedRealtimeNanos())
        capture = session
        rawFilter.clear()
        _storageError.value = null
        _recording.value = LiveRecordingState(active = true, startedAtMillis = nowMillis)
        ioScope.launch { writeCapture(session) }
        session.watchdog = ioScope.launch {
            while (true) {
                delay(2000L)
                synchronized(this@LiveSessionRepository) {
                    if (capture !== session || !_recording.value.active) return@launch
                    if (android.os.SystemClock.elapsedRealtimeNanos() - session.startedNanos >= RecordingLimits.MAX_DURATION_NANOS) {
                        finishCapture(session, "Recording duration limit reached (4 hours)")
                    } else if (!flush(session)) {
                        finishCapture(session, "Recording writer backlog; stopped to preserve polling", flushPending = false)
                    }
                }
            }
        }
    }

    @Synchronized
    fun ingest(readings: List<VehicleReading>, connected: Boolean = true) {
        // Idle telemetry belongs to the live dashboard, not the recording store.
        val session = capture ?: return
        if (!_recording.value.active) return
        val nowNanos = android.os.SystemClock.elapsedRealtimeNanos()
        val nowMillis = System.currentTimeMillis()
        if (nowNanos - session.startedNanos >= RecordingLimits.MAX_DURATION_NANOS) {
            finishCapture(session, "Recording duration limit reached (4 hours)")
            return
        }
        val eligible = if (connected) readings.filter { (it.sourceTimeNanos ?: 0L) >= session.startedNanos } else readings
        val updates = rawFilter.accept(eligible, connected, nowNanos, nowMillis, session.header.id)
        for (sample in updates) {
            if (session.accepted >= RecordingLimits.MAX_SAMPLES) break
            session.pending.add(sample)
            session.accepted++
            if (sample.quality == SampleQuality.VALID) session.metrics.add(sample.pid)
            if (session.pending.size == RecordingLimits.CHUNK_SAMPLES && !flush(session)) {
                finishCapture(session, "Recording writer backlog; stopped to preserve polling", flushPending = false)
                return
            }
        }
        if (updates.isNotEmpty()) _recording.value = _recording.value.copy(
            readingFrames = session.accepted, trackedMetricCount = session.metrics.size)
        if (session.accepted >= RecordingLimits.MAX_SAMPLES) finishCapture(session, "Recording sample limit reached (250,000)")
    }

    private fun flush(session: ActiveCapture): Boolean {
        if (session.pending.isEmpty()) return true
        if (!session.queue.trySend(session.pending.toList()).isSuccess) return false
        session.pending.clear()
        return true
    }

    private fun finishCapture(session: ActiveCapture, reason: String, flushPending: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()) {
        if (capture !== session || !_recording.value.active) return
        val flushed = flushPending && flush(session)
        // A full queue must not drop the final bounded batch during normal stop.
        // Publication of finalBatch precedes close; only the IO consumer reads it after drain.
        if (!flushed && !session.cancelled) session.finalBatch = session.pending.toList()
        session.reason = reason
        session.pending.clear()
        session.stoppedAt = nowMillis
        session.durationMillis = ((android.os.SystemClock.elapsedRealtimeNanos() - session.startedNanos) / 1_000_000).coerceAtLeast(0L)
        session.watchdog?.cancel()
        _recording.value = _recording.value.copy(active = false, saving = true)
        session.queue.close()
    }

    @Synchronized
    fun stop(nowMillis: Long = System.currentTimeMillis(), reason: String = "Stopped by user") {
        capture?.let { finishCapture(it, reason, nowMillis = nowMillis) }
    }

    @Synchronized
    fun cancel() {
        capture?.takeIf { _recording.value.active }?.let {
            it.cancelled = true
            finishCapture(it, "Cancelled", flushPending = false)
        }
    }

    private suspend fun writeCapture(session: ActiveCapture) {
        val id = session.header.id
        var index = 0
        var failure: String? = null
        try {
            synchronized(storageLock) { chunks.begin(session.header) }
            for (batch in session.queue) {
                if (session.cancelled) break
                synchronized(storageLock) { chunks.append(id, index, batch) }
                index++
            }
            if (!session.cancelled && session.finalBatch.isNotEmpty()) {
                synchronized(storageLock) { chunks.append(id, index, session.finalBatch) }
                index++
            }
        } catch (error: Exception) {
            failure = error.message ?: "Recording write failed"
            synchronized(this) { finishCapture(session, failure, flushPending = false) }
            session.queue.cancel()
        }
        try {
            synchronized(storageLock) {
                if (session.cancelled) chunks.delete(id)
                else if (index > 0) {
                    val reason = failure?.let { "Partial recording: $it" } ?: session.reason
                    val manifest = summarize(session.header, session.stoppedAt, session.durationMillis, reason)
                    chunks.finish(id, manifest)
                    saveSummary(manifest.summary)
                    if (failure != null || reason.contains("not saved") || reason.contains("backlog")) {
                        _storageError.value = reason
                    }
                } else {
                    chunks.delete(id)
                    if (failure != null) _storageError.value = failure
                    else if (!session.cancelled) _storageError.value = if (session.accepted > 0) "No recording samples were committed: ${session.reason}" else "No measured samples were recorded; no session saved"
                }
            }
        } catch (error: Exception) {
            _storageError.value = "Recording finalization failed; committed chunks retained: ${error.message}"
        } finally {
            synchronized(this) {
                if (capture === session) {
                    session.watchdog?.cancel()
                    capture = null
                    _recording.value = LiveRecordingState()
                }
            }
        }
    }

    /** Statistics describe committed samples only; no full raw session is loaded into RAM. */
    private fun summarize(header: CaptureHeader, ended: Long?, duration: Long?, reason: String): CaptureManifest {
        val accumulators = linkedMapOf<Int, MetricAccumulator>()
        var count = 0
        var firstNanos: Long? = null
        var lastNanos = 0L
        var lastWall = header.startedAtMillis
        chunks.forEachSample(header.id) { sample ->
            count++
            firstNanos = minOf(firstNanos ?: sample.sourceTimeNanos, sample.sourceTimeNanos)
            lastNanos = maxOf(lastNanos, sample.sourceTimeNanos)
            lastWall = maxOf(lastWall, sample.sourceTimestampMillis)
            val value = sample.value?.takeIf { it.isFinite() && sample.quality == SampleQuality.VALID }
            if (value != null) {
                val existing = accumulators[sample.pid]
                if (existing == null) accumulators[sample.pid] = MetricAccumulator(sample.pid, sample.name,
                    sample.unit, value, value, value, value, 1)
                else existing.add(value)
            }
        }
        return CaptureManifest(LiveSessionSummary(header.startedAtMillis, ended ?: lastWall,
            duration ?: ((lastNanos - (firstNanos ?: lastNanos)) / 1_000_000).coerceAtLeast(0L),
            count, accumulators.values.map { it.summary() }.sortedBy { it.name }, header.id, reason), header.dataSource)
    }

    private fun recoverInterrupted() {
        val indexed = _history.value.mapNotNull { it.recordingId }.toSet()
        for (header in chunks.headers().sortedBy { it.startedAtMillis }) {
            if (header.id in indexed) continue
            runCatching {
                val manifest = chunks.manifest(header.id) ?: summarize(header, null, null, "Recovered after interrupted recording")
                if (manifest.summary.readingFrames > 0) {
                    chunks.finish(header.id, manifest)
                    saveSummary(manifest.summary)
                } else chunks.delete(header.id)
            }.onFailure { _storageError.value = "Unable to recover recording ${header.id}: ${it.message}" }
        }
    }

    private fun saveSummary(summary: LiveSessionSummary) {
        val previous = _history.value
        val updated = (listOf(summary) + previous.filterNot { it.recordingId == summary.recordingId })
            .sortedByDescending { it.startedAtMillis }.take(MAX_HISTORY)
        check(preferences.edit().putString(KEY_HISTORY, gson.toJson(updated, historyType)).commit())
        _history.value = updated
        val retained = updated.mapNotNull { it.recordingId }.toSet()
        (previous.mapNotNull { it.recordingId } + listOfNotNull(summary.recordingId))
            .filterNot { it in retained }.distinct().forEach(::deleteFiles)
    }

    fun clearHistory() {
        ioScope.launch { synchronized(storageLock) {
            val previous = _history.value
            if (preferences.edit().remove(KEY_HISTORY).commit()) {
                _history.value = emptyList()
                previous.mapNotNull { it.recordingId }.forEach(::deleteFiles)
            } else _storageError.value = "Unable to clear history"
        } }
    }

    private fun readLegacy(id: String): TelemetryRecording? {
        val file = java.io.File(directory, "$id.json")
        if (!file.exists() || file.length() > 12_000_000) return null
        val raw = gson.fromJson(file.readText(), TelemetryRecording::class.java) ?: return null
        return raw.copy(totalSampleCount = raw.samples.size)
    }

    suspend fun loadRecording(id: String): TelemetryRecording? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (!id.matches(Regex("[a-f0-9-]{36}"))) return@withContext null
        synchronized(storageLock) { runCatching { chunks.preview(id) ?: readLegacy(id) }.getOrNull() }
    }

    internal suspend fun loadHistoricalPage(id: String, index: Int): HistoricalPage? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!id.matches(Regex("[a-f0-9-]{36}"))) return@withContext null
            synchronized(storageLock) {
                runCatching {
                    chunks.page(id, index) ?: readLegacy(id)?.let { raw ->
                        historicalPage(index, raw.dataSource, raw.samples.size) { visit -> raw.samples.forEach(visit) }
                    }
                }.getOrNull()
            }
        }

    /** Graphs are available only for a finalized, indexed session; never for an active capture. */
    internal suspend fun loadRecordingOverview(id: String): RecordingOverview? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!id.matches(Regex("[a-f0-9-]{36}"))) return@withContext null
            synchronized(storageLock) {
                if (_history.value.none { it.recordingId == id }) return@synchronized null
                runCatching {
                    chunks.overview(id) ?: readLegacy(id)?.let { raw ->
                        recordingOverview(raw.dataSource, raw.samples.size) { visit -> raw.samples.forEach(visit) }
                    }
                }.getOrNull()
            }
        }

    internal suspend fun loadRecordingWindow(id: String, window: RecordingTimeWindow): RecordingOverview? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!id.matches(Regex("[a-f0-9-]{36}"))) return@withContext null
            synchronized(storageLock) {
                if (_history.value.none { it.recordingId == id } || _recording.value.active) return@synchronized null
                runCatching {
                    chunks.window(id, window) ?: readLegacy(id)?.let { raw ->
                        recordingWindow(raw.dataSource, raw.samples.size, window) { visit -> raw.samples.forEach(visit) }
                    }
                }.getOrNull()
            }
        }

    suspend fun exportRecording(id: String, writer: Writer): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (!id.matches(Regex("[a-f0-9-]{36}"))) return@withContext false
        synchronized(storageLock) {
            if (chunks.export(id, writer)) true else {
                val raw = readLegacy(id) ?: return@synchronized false
                writer.appendLine(TELEMETRY_CSV_HEADER)
                raw.samples.forEach { writer.appendLine(telemetryCsvRow(it)) }
                true
            }
        }
    }

    private fun deleteFiles(id: String) {
        if (!id.matches(Regex("[a-f0-9-]{36}"))) return
        chunks.delete(id)
        java.io.File(directory, "$id.json").delete()
    }

    fun delete(summary: LiveSessionSummary) {
        ioScope.launch { synchronized(storageLock) {
            val updated = _history.value.filterNot { if (summary.recordingId != null) it.recordingId == summary.recordingId else it.recordingId == null && it.startedAtMillis == summary.startedAtMillis }
            if (preferences.edit().putString(KEY_HISTORY, gson.toJson(updated, historyType)).commit()) {
                _history.value = updated
                summary.recordingId?.let(::deleteFiles)
            } else _storageError.value = "Unable to delete recording"
        } }
    }

    private fun readHistory(): List<LiveSessionSummary> = runCatching {
        val json = preferences.getString(KEY_HISTORY, null) ?: return emptyList()
        gson.fromJson<List<LiveSessionSummary>>(json, historyType).orEmpty()
            .sortedByDescending { it.startedAtMillis }.take(MAX_HISTORY)
    }.getOrDefault(emptyList())

    companion object {
        private const val PREFERENCES_NAME = "ntu_live_sessions"
        private const val KEY_HISTORY = "history_v1"
        private const val MAX_HISTORY = 20
    }
}
