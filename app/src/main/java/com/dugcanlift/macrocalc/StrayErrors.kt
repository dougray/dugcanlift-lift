package com.dugcanlift.macrocalc

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

/**
 * For a scope that outlives screens (a run's heart rate, a run's Finish): a throw nothing else
 * caught is handed to [log] instead of crashing the app. A cancellation is no error and is never
 * logged. Only what escapes reaches it -- a coroutine that handles its own failures (Finish's
 * failure words) still handles them first.
 */
internal fun strayErrorHandler(log: (Throwable) -> Unit): CoroutineExceptionHandler =
    CoroutineExceptionHandler { _, e -> if (e !is CancellationException) log(e) }

/**
 * [parent]'s context with its own supervisor (a child of [parent]'s job, so cancelling [parent]
 * still cancels it) and a [strayErrorHandler]: one coroutine failing neither cancels its siblings
 * nor reaches [parent].
 */
internal fun guardedScope(parent: CoroutineScope, log: (Throwable) -> Unit): CoroutineScope =
    CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]) + strayErrorHandler(log))

/** Runs [block], handing any throw but a cancellation to [log]: for a callback someone else calls. */
internal inline fun guarded(log: (Throwable) -> Unit, block: () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log(e)
    }
}
