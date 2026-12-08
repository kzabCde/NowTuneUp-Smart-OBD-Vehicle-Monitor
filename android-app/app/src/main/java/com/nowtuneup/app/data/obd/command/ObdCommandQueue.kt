package com.nowtuneup.app.data.obd.command

import com.nowtuneup.app.data.transport.ObdTransport
import com.nowtuneup.app.domain.model.ConnectionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class ObdRequest(val command: String, val timeoutMillis: Long = 2_000, val retryLimit: Int = 1)

/** Serializes complete adapter exchanges. An interrupted exchange must be drained before reuse. */
class ObdCommandQueue(private val transport: ObdTransport) {
    private val mutex = Mutex()
    private var needsRecovery = false

    suspend fun execute(request: ObdRequest): Result<String> = mutex.withLock {
        require(request.timeoutMillis > 0)
        require(request.retryLimit in 0..3)
        val command = request.command.trimEnd('\r') + "\r"
        var failure: Throwable = IllegalStateException("No command attempt completed")
        repeat(request.retryLimit + 1) { attempt ->
            currentCoroutineContext().ensureActive()
            if (needsRecovery) {
                try {
                    transport.recoverAfterTimeout()
                    currentCoroutineContext().ensureActive()
                    needsRecovery = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    return@withLock Result.failure(error)
                }
            }
            try {
                needsRecovery = true
                val response = withTimeoutOrNull(request.timeoutMillis) {
                    transport.write(command).getOrThrow()
                    transport.readUntilPrompt(request.timeoutMillis).getOrThrow()
                } ?: error("ELM327 command timeout")
                currentCoroutineContext().ensureActive()
                check(response.endsWith('>') || response.trimEnd().endsWith('>')) {
                    "Incomplete ELM327 response: missing prompt"
                }
                needsRecovery = false
                return@withLock Result.success(response)
            } catch (error: Throwable) {
                // Parent cancellation must escape even if a transport returns it inside Result.
                currentCoroutineContext().ensureActive()
                if (error is CancellationException && error !is TimeoutCancellationException) throw error
                failure = if (error is TimeoutCancellationException) IllegalStateException("ELM327 command timeout", error) else error
                if (transport.connectionState.value in setOf(ConnectionState.DISCONNECTED, ConnectionState.ERROR)) {
                    return@withLock Result.failure(failure)
                }
                try {
                    transport.recoverAfterTimeout()
                    currentCoroutineContext().ensureActive()
                    needsRecovery = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (recoveryError: Throwable) {
                    return@withLock Result.failure(recoveryError)
                }
            }
            if (attempt == request.retryLimit) return@withLock Result.failure(failure)
        }
        Result.failure(failure)
    }
}
