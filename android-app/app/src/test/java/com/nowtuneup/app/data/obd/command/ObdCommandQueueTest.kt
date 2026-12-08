package com.nowtuneup.app.data.obd.command

import com.nowtuneup.app.data.transport.ObdTransport
import com.nowtuneup.app.domain.model.ConnectionState
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObdCommandQueueTest {
    @Test fun timeoutInvokesTransportRecoveryBeforeReturningFailure() = runTest {
        val transport = TestTransport(readDelay = 200)
        val result = ObdCommandQueue(transport).execute(ObdRequest("010C", 20, 0))
        assertTrue(result.isFailure)
        assertEquals(listOf("write:010C", "recover"), transport.events)
    }

    @Test fun concurrentCallersSerializeAndSuccessfulCommandsHaveNoExtraDelay() = runTest {
        val transport = TestTransport(readDelay = 25)
        val queue = ObdCommandQueue(transport)
        val first = async { queue.execute(ObdRequest("010C", 100, 0)) }
        val second = async { queue.execute(ObdRequest("010D", 100, 0)) }
        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isSuccess)
        assertEquals(listOf("write:010C", "prompt", "write:010D", "prompt"), transport.events)
        assertEquals(50L, testScheduler.currentTime)
    }

    @Test fun cancellationRequiresRecoveryBeforeNextTransmissionAndNeverRetriesCancelledRequest() = runTest {
        val transport = TestTransport(readDelay = 100)
        val queue = ObdCommandQueue(transport)
        val job = launch { queue.execute(ObdRequest("010C", 500, 3)) }
        runCurrent()
        job.cancelAndJoin()
        assertTrue(queue.execute(ObdRequest("010D", 500, 0)).isSuccess)
        assertEquals(listOf("write:010C", "recover", "write:010D", "prompt"), transport.events)
    }

    @Test fun incompletePromptIsRejectedAndRetriesAreBounded() = runTest {
        val transport = TestTransport(readDelay = 1, response = "41 0C 01")
        val result = ObdCommandQueue(transport).execute(ObdRequest("010C", 100, 1))
        assertTrue(result.isFailure)
        assertEquals(2, transport.events.count { it == "write:010C" })
        assertEquals(2, transport.events.count { it == "recover" })
    }

    @Test fun failedRecoveryDoesNotTransmitAnotherCommand() = runTest {
        val transport = TestTransport(readDelay = 200, failRecovery = true)
        val queue = ObdCommandQueue(transport)
        assertTrue(queue.execute(ObdRequest("010C", 20, 3)).isFailure)
        assertTrue(queue.execute(ObdRequest("010D", 20, 0)).isFailure)
        assertEquals(listOf("write:010C", "recover", "recover"), transport.events)
    }

    private class TestTransport(
        val readDelay: Long,
        val response: String = "41 0C 00 00\r>",
        val failRecovery: Boolean = false,
    ) : ObdTransport {
        override val connectionState = MutableStateFlow(ConnectionState.CONNECTED)
        val events = mutableListOf<String>()
        override suspend fun connect(): Result<Unit> = Result.success(Unit)
        override suspend fun disconnect() { connectionState.value = ConnectionState.DISCONNECTED }
        override suspend fun write(command: String): Result<Unit> {
            events += "write:" + command.trim()
            return Result.success(Unit)
        }
        override suspend fun readUntilPrompt(timeoutMillis: Long): Result<String> {
            delay(readDelay)
            events += "prompt"
            return Result.success(response)
        }
        override suspend fun recoverAfterTimeout() {
            events += "recover"
            check(!failRecovery) { "Recovery failed" }
        }
    }
}
