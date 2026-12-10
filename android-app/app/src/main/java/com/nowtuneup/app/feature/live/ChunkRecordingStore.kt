package com.nowtuneup.app.feature.live

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.Writer

internal object RecordingLimits {
    const val MAX_SAMPLES = 250_000
    const val MAX_DURATION_NANOS = 14_400_000_000_000L
    const val CHUNK_SAMPLES = 256
    const val QUEUE_CHUNKS = 8
    const val SESSION_BYTES = 64L * 1024 * 1024
    const val TOTAL_BYTES = 256L * 1024 * 1024
    const val PREVIEW_SAMPLES = 20_000
}

internal data class CaptureHeader(val id: String, val startedAtMillis: Long, val dataSource: String)
internal data class CaptureManifest(val summary: LiveSessionSummary, val dataSource: String)

/** Each completed chunk is immutable. Temporary files never count as committed samples. */
internal class ChunkRecordingStore(
    private val root: File,
    private val sessionLimit: Long = RecordingLimits.SESSION_BYTES,
    private val totalLimit: Long = RecordingLimits.TOTAL_BYTES,
) {
    private val gson = Gson()
    private val sampleType = object : TypeToken<List<TelemetrySample>>() {}.type
    private val idPattern = Regex("[a-f0-9-]{36}")

    private fun directory(id: String): File {
        require(id.matches(idPattern))
        return File(root, "$id.chunks")
    }

    private fun atomicWrite(destination: File, content: String) {
        val temp = File(destination.parentFile, destination.name + ".tmp")
        try {
            temp.outputStream().use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.fd.sync()
            }
            check(temp.renameTo(destination)) { "Unable to commit recording file" }
        } finally { temp.delete() }
    }

    private fun sizeOf(file: File): Long =
        if (file.isDirectory) file.listFiles().orEmpty().sumOf { sizeOf(it) } else file.length()

    fun begin(header: CaptureHeader) {
        check(sizeOf(root) < totalLimit) { "Recording storage full; delete an old recording" }
        val dir = directory(header.id)
        check(dir.mkdir()) { "Unable to create recording directory" }
        atomicWrite(File(dir, "header.json"), gson.toJson(header))
    }

    fun append(id: String, index: Int, samples: List<TelemetrySample>) {
        require(samples.isNotEmpty() && samples.size <= RecordingLimits.CHUNK_SAMPLES)
        require(samples.all { it.recordingId == id })
        val dir = directory(id)
        val destination = File(dir, "%08d.json".format(java.util.Locale.ROOT, index))
        check(!destination.exists()) { "Recording chunk already exists" }
        val payload = gson.toJson(samples, sampleType)
        val bytes = payload.toByteArray(Charsets.UTF_8).size.toLong()
        // Reserve room for the small manifest and temporary metadata; never delete history to make space.
        check(sizeOf(dir) + bytes + 65536 <= sessionLimit) { "Session storage limit reached" }
        check(sizeOf(root) + bytes + 65536 <= totalLimit) { "Recording storage full; delete an old recording" }
        atomicWrite(destination, payload)
    }

    fun finish(id: String, manifest: CaptureManifest) {
        atomicWrite(File(directory(id), "manifest.json"), gson.toJson(manifest))
    }

    fun manifest(id: String): CaptureManifest? = runCatching {
        gson.fromJson(File(directory(id), "manifest.json").readText(), CaptureManifest::class.java)
    }.getOrNull()

    fun headers(): List<CaptureHeader> = root.listFiles().orEmpty().filter { it.isDirectory && it.name.endsWith(".chunks") }
        .mapNotNull { dir ->
            runCatching { gson.fromJson(File(dir, "header.json").readText(), CaptureHeader::class.java) }
                .getOrNull()?.takeIf { it.id.matches(idPattern) && dir.name == it.id + ".chunks" }
        }

    /** Reads in chunk order, rejects damaged/non-contiguous data rather than silently skipping it. */
    fun forEachSample(id: String, visit: (TelemetrySample) -> Unit) {
        val files = directory(id).listFiles().orEmpty()
            .filter { it.name.matches(Regex("[0-9]{8}\\.json")) }.sortedBy { it.name }
        var count = 0
        files.forEachIndexed { index, file ->
            check(file.name == "%08d.json".format(java.util.Locale.ROOT, index)) { "Missing recording chunk" }
            check(file.length() in 1..sessionLimit) { "Invalid recording chunk size" }
            val samples = file.reader().use { gson.fromJson<List<TelemetrySample>>(it, sampleType) }
            check(samples != null && samples.isNotEmpty() && samples.size <= RecordingLimits.CHUNK_SAMPLES)
            samples.forEach { sample ->
                check(sample.recordingId == id && ++count <= RecordingLimits.MAX_SAMPLES) { "Invalid recording sample" }
                visit(sample)
            }
        }
    }

    fun page(id: String, index: Int): HistoricalPage? {
        val manifest = manifest(id) ?: return null
        return historicalPage(index, manifest.dataSource, manifest.summary.readingFrames) { visit ->
            forEachSample(id, visit)
        }
    }

    fun overview(id: String): RecordingOverview? {
        val manifest = manifest(id) ?: return null
        return recordingOverview(manifest.dataSource, manifest.summary.readingFrames) { visit ->
            forEachSample(id, visit)
        }
    }

    fun window(id: String, window: RecordingTimeWindow): RecordingOverview? {
        val manifest = manifest(id) ?: return null
        return recordingWindow(manifest.dataSource, manifest.summary.readingFrames, window) { visit -> forEachSample(id, visit) }
    }

    fun preview(id: String): TelemetryRecording? {
        val manifest = manifest(id) ?: return null
        val samples = ArrayDeque<TelemetrySample>()
        var count = 0
        forEachSample(id) { sample ->
            count++
            if (samples.size == RecordingLimits.PREVIEW_SAMPLES) samples.removeFirst()
            samples.addLast(sample)
        }
        check(count == manifest.summary.readingFrames) { "Recording sample count mismatch" }
        return TelemetryRecording(id, manifest.summary.startedAtMillis, manifest.summary.endedAtMillis,
            samples.toList(), manifest.summary.stopReason ?: "Stopped", manifest.dataSource,
            totalSampleCount = count)
    }

    fun export(id: String, writer: Writer): Boolean {
        val manifest = manifest(id) ?: return false
        writer.appendLine(TELEMETRY_CSV_HEADER)
        var count = 0
        forEachSample(id) { sample -> writer.appendLine(telemetryCsvRow(sample)); count++ }
        check(count == manifest.summary.readingFrames) { "Recording sample count mismatch" }
        return true
    }

    fun delete(id: String) { directory(id).deleteRecursively() }
}
