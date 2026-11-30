package io.github.yzard.momento.core.media.loading

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class MediaPrefetcherTest {
    @Test fun previewAllowanceAndConcurrentWorkAreBounded() {
        val allowance = PreviewAllowance()
        assertFalse(allowance.reserve(-1, 1024))
        assertTrue(allowance.hasRemaining(1024))
        assertTrue(allowance.reserve(256, 1024))
        assertFalse(allowance.hasRemaining(1024))
        assertFalse(allowance.reserve(1, 1024))
        allowance.reset()
        assertFalse(allowance.reserve(8L * 1024 * 1024 + 1, Long.MAX_VALUE))
        assertFalse(canDispatch(5, emptyList(), true))
        assertFalse(canDispatch(5, listOf(0, 4), false))
        assertFalse(canDispatch(3, listOf(2, 2, 2, 3), false))
        assertTrue(canDispatch(0, listOf(1, 2, 2, 2, 3), true))
    }

    @Test fun navigatingCancelsOnlyReadsOutsideTheNewPlan() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val queue = MediaLoadQueue<Int>(scope) { _, _, _ -> }
            val started = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Int>()
            val old = async { queue.load("old", 2) {
                started.complete(Unit)
                try { awaitCancellation() } finally { stopped.complete(Unit) }
            } }
            val next = async { queue.load("next", 3) { release.await() } }
            withTimeout(3000) {
                started.await()
                queue.cancelExcept(setOf("next"))
                stopped.await()
                old.join()
                assertTrue(old.isCancelled)
                release.complete(42)
                assertEquals(42, next.await())
            }
        } finally { scope.cancel() }
    }
}
