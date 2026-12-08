package com.nowtuneup.app.data.obd.polling

import com.nowtuneup.app.data.obd.session.AdapterHealthGrade
import com.nowtuneup.app.data.obd.session.AdapterHealthState
import com.nowtuneup.app.data.obd.session.AdaptivePollingMode
import com.nowtuneup.app.data.obd.session.CommandPacing
import org.junit.Assert.*
import org.junit.Test

/** Virtual-time policy benchmark, not physical hardware or wall-clock throughput. */
class PollingPolicyBenchmarkTest {
    private val catalog = listOf(12,13,17,4,5,11,15,16,47,66,51) +
        (1..255).filterNot { it in setOf(12,13,17,4,5,11,15,16,47,66,51) }
    private fun simulate(slots: List<PollingSlot>, latency: Long, candidate: Boolean, failureEvery: Int = 0): Pair<Map<Int,Int>,Long> {
        if (slots.isEmpty()) return emptyMap<Int,Int>() to 0L
        val counts = mutableMapOf<Int,Int>()
        var elapsed = 0L
        var attempt = 0
        val healthy = latency <= 100
        val health = AdapterHealthState(grade = if (healthy) AdapterHealthGrade.GOOD else AdapterHealthGrade.FAIR,
            recommendedMode = if (healthy) AdaptivePollingMode.FAST else AdaptivePollingMode.BALANCED)
        while (elapsed < 60_000L) {
            val slot = slots[attempt % slots.size]
            val failure = failureEvery > 0 && (attempt+1) % failureEvery == 0
            val response = if (failure) latency+250 else latency
            val duration = if (candidate) response + CommandPacing.remainingDelayMillis(response,500,health,false,!failure)
                else maxOf(80L,response)
            if (elapsed+duration > 60_000L) break
            elapsed += duration
            attempt++
            if (!failure) counts[slot.pid] = (counts[slot.pid] ?: 0) + 1
        }
        return counts to attempt.toLong()
    }
    @Test fun virtualTimeMatrixMaintainsFairnessAndDoesNotReduceTotalThroughput() {
        for (n in listOf(0,1,3,5,10,20,30,50)) {
            val supported = catalog.take(n).toSet()
            val old = Legacy1194Scheduler(supported).snapshot()
            val current = PidPollingScheduler(supported)
            val new = current.snapshot()
            assertEquals(supported.sorted(),new.map { it.pid })
            if (n > 0) repeat(3) { assertEquals(supported.sorted(),List(n){current.next()?.pid}) }
            for (latency in listOf(10L,25L,50L,100L,250L)) for (failureEvery in listOf(0,17)) {
                val before = simulate(old,latency,false,failureEvery)
                val after = simulate(new,latency,true,failureEvery)
                assertTrue(after.second >= before.second)
                if (n > 0 && failureEvery == 0) {
                    val counts = supported.map { after.first[it] ?: 0 }
                    assertTrue(counts.maxOrNull()!! - counts.minOrNull()!! <= 1)
                }
                println("n=$n latency=$latency failEvery=$failureEvery oldAttempts=${before.second} newAttempts=${after.second} oldCounts=${before.first} newCounts=${after.first}")
            }
        }
    }
    @Test fun fastPidMaySlowDownEvenWhenTotalThroughputImproves() {
        val pids = catalog.take(11).toSet()
        val before = simulate(Legacy1194Scheduler(pids).snapshot(),50,false)
        val after = simulate(PidPollingScheduler(pids).snapshot(),50,true)
        assertTrue(after.second > before.second)
        assertTrue(after.first.getValue(12) < before.first.getValue(12))
        assertTrue(after.first.getValue(66) > before.first.getValue(66))
    }
}
