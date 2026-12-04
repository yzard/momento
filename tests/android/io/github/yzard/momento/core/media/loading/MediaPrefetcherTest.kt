package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.ui.ViewerPreviewState
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class MediaPrefetcherTest {
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()

    @Test fun pendingPreviewRetriesBeyondSixAttemptsUntilImage() = runTest {
        var requests = 0
        val queue = MediaLoadQueue<String>(backgroundScope) { _, _, _ -> }
        val image = async { queue.load("preview", 0) {
            if (++requests <= 10) throw PendingPreview(1)
            "image"
        } }
        advanceTimeBy(10000)
        runCurrent()
        assertEquals("image", image.await())
        assertEquals(11, requests)
    }

    @Test fun pendingPreviewAtTilePriorityFailsImmediately() = runTest {
        val queue = MediaLoadQueue<Int>(backgroundScope) { _, _, _ -> }
        var requests = 0
        val error = runCatching { queue.load("tile", 5) { requests++; throw PendingPreview(2) } }.exceptionOrNull()
        assertTrue(error is PendingPreview)
        assertEquals(1, requests)
    }

    @Test fun cancelExceptStopsPendingPreviewPolling() = runTest {
        val queue = MediaLoadQueue<Int>(backgroundScope) { _, _, _ -> }
        var requests = 0
        val image = async { queue.load("neighbor", 4) { requests++; throw PendingPreview(1) } }
        advanceTimeBy(1500)
        queue.cancelExcept(emptySet())
        advanceTimeBy(20000)
        assertTrue(image.isCancelled)
        assertEquals(2, requests)
    }

    @Test fun localUnitBypassesPendingWorkAndLeavesLoadSessionClosed() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        var queued = 0
        var calls = 0
        val apiClass = io.github.yzard.momento.core.network.MomentoApi::class.java
        val api = java.lang.reflect.Proxy.newProxyInstance(apiClass.classLoader,arrayOf(apiClass)) { _, method, _ ->
            calls++
            error("Unexpected " + method.name)
        } as io.github.yzard.momento.core.network.MomentoApi
        val queue = MediaLoadQueue<Int>(scope) { _,_,_ -> queued++ }
        try {
            MediaLoadSession.rotateIdentity()
            MediaLoadSession.configure(api,true,400)
            MediaLoadSession.begin()
            assertEquals(42,queue.loadAsset("unit#thumbnail",2,{42}) { error("Network on a hit") })
            MediaLoadSession.end()
            assertEquals(0,queued)
            assertEquals(0,calls)
        } finally { MediaLoadSession.supported = false; scope.cancel() }
    }

    @Test fun missShowsNoThumbnailAndReopenPresentsLocalPreview() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val queue = MediaLoadQueue<String>(scope) { _, _, _ -> }
        var memory: String? = null
        var disk: String? = null
        var requests = 0
        val frames = mutableListOf<String>()
        suspend fun open() {
            val page = ViewerPreviewState(memory)
            assertEquals(memory, page.image)
            page.resolve {
                queue.loadAsset("photo", 0, { yield(); disk }) {
                    requests++
                    "preview".also { disk = it }
                }
            }
            frames += requireNotNull(page.image)
            memory = page.image
        }
        try {
            open()
            assertEquals(listOf("preview"), frames)
            val started = CompletableDeferred<Unit>()
            scope.launch { queue.load("occupied", 0) { started.complete(Unit); awaitCancellation() } }
            started.await()
            repeat(2) { reopen ->
                frames.clear()
                if (reopen == 1) memory = null
                withTimeout(1000) { open() }
                assertEquals(listOf("preview"), frames)
            }
            assertEquals(1, requests)
        } finally { scope.cancel() }
    }

    @Test fun pinnedFocusedPreviewSurvivesNeighborEvictionAndReset() {
        val cache = ViewerPreviewCache<Int>(2) { 1 }
        cache.retainViewerPreview("focused")
        cache.put("focused", 7)
        repeat(3) { cache.put("neighbor$it", it) }
        assertEquals(7, cache.get("focused"))
        cache.retainViewerPreview(null)
        assertNull(cache.get("focused"))
        cache.retainViewerPreview("neighbor2")
        cache.reset()
        assertNull(cache.get("neighbor2"))
    }

    @Test fun concurrentLocalPreviewReadsDecodeOnce() = runBlocking {
        val reads = LocalPreviewReads<Int>(this)
        val gate = CompletableDeferred<Int>()
        var calls = 0
        suspend fun read() = reads.load("preview") { calls++; gate.await() }
        val first = async(start = CoroutineStart.UNDISPATCHED) { read() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { read() }
        first.cancelAndJoin()
        gate.complete(42)
        assertEquals(42, second.await())
        assertEquals(1, calls)
    }

    @Test fun lastLocalReaderCancelsDecodeAndNextOpenCanReadAgain() = runBlocking {
        val reads = LocalPreviewReads<Int>(this)
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val reader = launch {
            reads.load("preview") {
                started.complete(Unit)
                try { awaitCancellation() } finally { stopped.complete(Unit) }
            }
        }
        withTimeout(1000) {
            started.await()
            reader.cancelAndJoin()
            stopped.await()
            assertEquals(42, reads.load("preview") { 42 })
        }
    }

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
