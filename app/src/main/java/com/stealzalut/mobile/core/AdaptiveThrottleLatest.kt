package com.stealzalut.mobile.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong

/**
 * Adaptive "latest" throttler replacing fixed-delay debounce for real-time preview pipelines.
 *
 * Solves the continuous touch problem of fixed `.debounce(200L)`:
 * 1. At most ONE computation job in-flight at any time.
 * 2. Only the latest request is retained while a job is running; intermediate requests are dropped.
 * 3. Adaptive throttle interval dynamically scaled to 2.0x - 3.0x of the last measured computation latency (bounded).
 * 4. Trailing execution: the final request after a continuous gesture is guaranteed to be processed.
 * 5. Monotonically increasing request sequence IDs to ignore superseded / stale results.
 */
class AdaptiveThrottleLatest<T : Any>(
    private val scope: CoroutineScope,
    val minIntervalMs: Long = 80L,
    val maxIntervalMs: Long = 600L,
    initialIntervalMs: Long = 150L,
    val intervalMultiplier: Double = 2.5,
    private val execute: suspend (request: T, requestId: Long) -> Long? // returns executionTimeMs
) {
    private val mutex = Mutex()
    private val nextRequestId = AtomicLong(0L)

    @Volatile
    var latestCompletedRequestId: Long = 0L
        private set

    @Volatile
    var currentIntervalMs: Long = initialIntervalMs
        private set

    private var inFlight = false
    private var pendingRequest: T? = null
    private var pendingRequestId: Long = 0L
    private var lastExecutionStartTime = 0L
    private var loopJob: Job? = null
    private var wakeupSignal: CompletableDeferred<Unit>? = null

    /**
     * Submits a new request. If an execution is in-flight, replaces any older pending request
     * so that only the latest parameters will be processed next.
     */
    fun submit(request: T): Long {
        val reqId = nextRequestId.incrementAndGet()
        scope.launch {
            mutex.withLock {
                if (reqId >= pendingRequestId) {
                    pendingRequest = request
                    pendingRequestId = reqId
                }
                if (!inFlight) {
                    startProcessingLoopLocked()
                }
            }
        }
        return reqId
    }

    private fun startProcessingLoopLocked() {
        inFlight = true
        loopJob = scope.launch {
            try {
                while (true) {
                    val wakeup: CompletableDeferred<Unit>?
                    val timeToWait: Long

                    mutex.withLock {
                        if (pendingRequest == null) {
                            inFlight = false
                            return@launch
                        }
                        val elapsedSinceStart = System.currentTimeMillis() - lastExecutionStartTime
                        timeToWait = (currentIntervalMs - elapsedSinceStart).coerceAtLeast(0L)
                        wakeup = if (timeToWait > 0L) {
                            CompletableDeferred<Unit>().also { wakeupSignal = it }
                        } else {
                            null
                        }
                    }

                    if (wakeup != null) {
                        withTimeoutOrNull(timeToWait) {
                            wakeup.await()
                        }
                    }

                    val req: T
                    val reqId: Long
                    mutex.withLock {
                        wakeupSignal = null
                        val pReq = pendingRequest
                        val pId = pendingRequestId
                        if (pReq == null) {
                            inFlight = false
                            return@launch
                        }
                        req = pReq
                        reqId = pId
                        pendingRequest = null
                    }

                    lastExecutionStartTime = System.currentTimeMillis()
                    val execTimeMs = try {
                        execute(req, reqId)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }

                    mutex.withLock {
                        if (reqId > latestCompletedRequestId) {
                            latestCompletedRequestId = reqId
                        }
                        if (execTimeMs != null && execTimeMs > 0L) {
                            currentIntervalMs = (execTimeMs * intervalMultiplier).roundToLong()
                                .coerceIn(minIntervalMs, maxIntervalMs)
                        }
                        if (pendingRequest == null) {
                            inFlight = false
                            return@launch
                        }
                    }
                }
            } finally {
                // Ensure loop termination leaves state consistent on cancellation
                wakeupSignal = null
            }
        }
    }

    /**
     * Immediately triggers processing of any pending request (e.g. upon gesture release),
     * waking any active throttle delay early.
     */
    fun flush() {
        scope.launch {
            mutex.withLock {
                wakeupSignal?.complete(Unit)
                if (!inFlight && pendingRequest != null) {
                    startProcessingLoopLocked()
                }
            }
        }
    }
}
