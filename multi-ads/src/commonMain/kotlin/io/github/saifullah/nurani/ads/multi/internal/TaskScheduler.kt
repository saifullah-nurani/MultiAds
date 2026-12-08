package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.Scheduler
import kotlin.time.TimeSource

internal fun interface Cancellable {
    fun cancel()
}

/**
 * Runs every engine task on the main thread. SDK callbacks are also routed through [post], so the
 * engine's state is only ever touched from one thread and never re-entered from inside an SDK call.
 */
internal interface TaskScheduler {
    fun schedule(delayMillis: Long, task: () -> Unit): Cancellable
    fun post(task: () -> Unit) {
        schedule(0, task)
    }

    fun nowMillis(): Long
}

// One clock for every scheduler, so times from different ads can be compared.
private val processStart = TimeSource.Monotonic.markNow()

internal class MainTaskScheduler : TaskScheduler {
    private val scheduler = Scheduler()

    override fun schedule(delayMillis: Long, task: () -> Unit): Cancellable {
        // A fresh wrapper per call: core Scheduler keys tasks by identity.
        val wrapper: () -> Unit = { task() }
        scheduler.schedule(delayMillis.coerceAtLeast(0), wrapper)
        return Cancellable { scheduler.cancel(wrapper) }
    }

    // SDK callbacks can arrive on any thread; hand them to the main thread without touching
    // shared scheduler state off the main thread.
    override fun post(task: () -> Unit) = postToMainThread(task)

    override fun nowMillis(): Long = processStart.elapsedNow().inWholeMilliseconds
}

/** Queues [task] on the main thread (always asynchronously, keeping order). */
internal expect fun postToMainThread(task: () -> Unit)
