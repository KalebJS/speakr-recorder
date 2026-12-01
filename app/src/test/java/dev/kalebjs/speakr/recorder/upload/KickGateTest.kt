package dev.kalebjs.speakr.recorder.upload

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class KickGateTest {

    @Test
    fun `one kick runs the action once`() = runTest {
        var runs = 0
        val gate = KickGate(this) { runs++ }

        gate.kick()
        advanceUntilIdle()

        assertEquals(1, runs)
    }

    @Test
    fun `each kick after completion runs again`() = runTest {
        var runs = 0
        val gate = KickGate(this) { runs++ }

        gate.kick()
        advanceUntilIdle()
        gate.kick()
        advanceUntilIdle()

        assertEquals(2, runs)
    }

    @Test
    fun `a kick during a run is replayed exactly once`() = runTest {
        var runs = 0
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val gate = KickGate(this) {
            runs++
            if (runs == 1) {
                started.complete(Unit)
                release.await()
            }
        }

        gate.kick()
        started.await()
        gate.kick() // mid-run
        gate.kick() // mid-run, conflated with the previous one
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, runs)
    }

    @Test
    fun `a failed run releases the gate for the next kick`() = runTest {
        var runs = 0
        val handler = CoroutineExceptionHandler { _, _ -> }
        val scope = CoroutineScope(
            StandardTestDispatcher(testScheduler) + SupervisorJob() + handler,
        )
        val gate = KickGate(scope) {
            runs++
            if (runs == 1) throw IllegalStateException("boom")
        }

        gate.kick()
        advanceUntilIdle()
        gate.kick()
        advanceUntilIdle()

        assertEquals(2, runs)
        scope.cancel()
    }
}
