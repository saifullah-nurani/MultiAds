package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/** Creates and loads one network's ad. Implementations are platform and format specific. */
internal interface NetworkLoader<H : Any> {
    /**
     * Creates the network ad and starts loading it. Returns `null` when the network cannot be
     * used right now (SDK not initialized, format not supported, bad unit id). Callbacks may be
     * called on any thread and more than once (a banner reports every refresh).
     */
    fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): H?

    /**
     * False while the network's SDK is still initializing. The run then waits for it (up to the
     * network timeout) instead of failing it at once, so an app that starts loading ads during
     * SDK start-up does not lose that network until the next retry cycle.
     */
    fun isReady(network: AdNetworkConfig): Boolean = true

    fun destroy(handle: H)
}

internal interface WaterfallListener<H : Any> {
    fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {}

    /** The run picked [handle]; its ownership moves to the listener. */
    fun onWinner(network: AdNetworkConfig, handle: H)

    /** Every network failed. */
    fun onExhausted(lastError: AdError?)

    /** A later load result from the winning handle (banner refresh inside the network SDK). */
    fun onWinnerEvent(network: AdNetworkConfig, loaded: Boolean, error: AdError?) {}
}

/**
 * One pass over the waterfall.
 *
 * - Up to [WaterfallConfig.maxConcurrentLoads] networks load at once (`0` = all), in priority order.
 * - A failure or timeout frees the slot for the next pending network.
 * - A loaded network wins as soon as no higher-priority network is still loading. If one is, the
 *   run waits up to [WaterfallConfig.priorityGraceMillis] for it, then takes the best loaded ad.
 * - Once something has loaded, no further (lower priority) networks are started.
 * - A network whose SDK is still initializing waits outside the concurrency limit and joins, in
 *   priority order, once it is ready; it fails only if it is not ready within the network timeout.
 */
internal class WaterfallRun<H : Any>(
    networks: List<AdNetworkConfig>,
    private val config: WaterfallConfig,
    private val loader: NetworkLoader<H>,
    private val scheduler: TaskScheduler,
    private val listener: WaterfallListener<H>,
) {
    private enum class State { WAITING_SDK, PENDING, LOADING, LOADED, FAILED }

    private inner class Entry(val network: AdNetworkConfig, val order: Int) {
        var state = State.PENDING
        var handle: H? = null
        var timeout: Cancellable? = null
        var readyPoll: Cancellable? = null
        var readyDeadline = 0L
    }

    private val entries = networks.mapIndexed { index, network -> Entry(network, index) }
    private var started = false
    private var finished = false
    private var winner: Entry? = null
    private var grace: Cancellable? = null
    private var lastError: AdError? = null

    val isFinished: Boolean get() = finished

    fun start() {
        if (started) return
        started = true
        entries.forEach { entry ->
            if (!isReadySafely(entry)) {
                entry.state = State.WAITING_SDK
                entry.readyDeadline = scheduler.nowMillis() + readyWaitMillis()
                pollReady(entry)
            }
        }
        fill()
        evaluate()
    }

    private fun isReadySafely(entry: Entry): Boolean = try {
        loader.isReady(entry.network)
    } catch (_: Throwable) {
        true // Let load() decide; it reports its own failure.
    }

    private fun readyWaitMillis(): Long =
        if (config.networkTimeoutMillis > 0) config.networkTimeoutMillis else DEFAULT_READY_WAIT_MILLIS

    private fun pollReady(entry: Entry) {
        entry.readyPoll = scheduler.schedule(READY_POLL_MILLIS) {
            entry.readyPoll = null
            if (finished || entry.state != State.WAITING_SDK) return@schedule
            when {
                isReadySafely(entry) -> {
                    entry.state = State.PENDING
                    fill()
                    evaluate()
                }
                scheduler.nowMillis() >= entry.readyDeadline -> {
                    entry.state = State.FAILED
                    val error = AdError(ERROR_UNAVAILABLE, "${entry.network.network} SDK is not initialized", null)
                    lastError = error
                    listener.onNetworkFailed(entry.network, error)
                    fill()
                    evaluate()
                }
                else -> pollReady(entry)
            }
        }
    }

    /** Stops the run and destroys every handle it still owns (never the winner's). */
    fun cancel() {
        finished = true
        cleanup(keep = winner)
    }

    private fun fill() {
        while (!finished && entries.none { it.state == State.LOADED } &&
            entries.count { it.state == State.LOADING } < config.concurrencyLimit
        ) {
            val next = entries.firstOrNull { it.state == State.PENDING } ?: return
            launch(next)
        }
    }

    private fun launch(entry: Entry) {
        entry.state = State.LOADING
        var startError: AdError? = null
        val handle = try {
            loader.load(
                entry.network,
                onLoaded = { scheduler.post { onLoaded(entry) } },
                onFailed = { error -> scheduler.post { onFailed(entry, error) } }
            )
        } catch (error: Throwable) {
            startError = AdError(ERROR_INTERNAL, error.message ?: "Network failed to start", null)
            null
        }
        if (handle == null) {
            // Not usable now; fill() moves on to the next network in the same loop.
            entry.state = State.FAILED
            val error = startError ?: AdError(ERROR_UNAVAILABLE, "${entry.network.network} is not available", null)
            lastError = error
            listener.onNetworkFailed(entry.network, error)
            return
        }
        entry.handle = handle
        if (config.networkTimeoutMillis > 0) {
            entry.timeout = scheduler.schedule(config.networkTimeoutMillis) {
                entry.timeout = null
                if (!finished && entry.state == State.LOADING) {
                    onFailed(entry, AdError(ERROR_TIMEOUT, "${entry.network.network} timed out", null))
                }
            }
        }
    }

    private fun onLoaded(entry: Entry) {
        if (finished) {
            if (entry === winner) listener.onWinnerEvent(entry.network, true, null)
            return
        }
        if (entry.state != State.LOADING) return
        entry.timeout?.cancel()
        entry.timeout = null
        entry.state = State.LOADED
        evaluate()
    }

    private fun onFailed(entry: Entry, error: AdError?) {
        if (finished) {
            if (entry === winner) listener.onWinnerEvent(entry.network, false, error)
            return
        }
        if (entry.state != State.LOADING && entry.state != State.LOADED) return
        entry.timeout?.cancel()
        entry.timeout = null
        entry.state = State.FAILED
        entry.handle?.let(::destroySafely)
        entry.handle = null
        lastError = error ?: AdError(ERROR_NO_FILL, "${entry.network.network} failed", null)
        listener.onNetworkFailed(entry.network, error)
        if (finished) return
        fill()
        evaluate()
    }

    private fun evaluate() {
        if (finished) return
        val best = entries.filter { it.state == State.LOADED }.minByOrNull { it.order }
        if (best != null) {
            val higherStillLoading = entries.any {
                (it.state == State.LOADING || it.state == State.WAITING_SDK) && it.order < best.order
            }
            if (!higherStillLoading || config.priorityGraceMillis <= 0) {
                finish(best)
            } else if (grace == null) {
                grace = scheduler.schedule(config.priorityGraceMillis) {
                    grace = null
                    if (!finished) {
                        entries.filter { it.state == State.LOADED }.minByOrNull { it.order }?.let(::finish)
                    }
                }
            }
            return
        }
        if (entries.none { it.state == State.LOADING || it.state == State.PENDING || it.state == State.WAITING_SDK }) {
            finished = true
            cleanup(keep = null)
            listener.onExhausted(lastError ?: AdError(ERROR_NO_FILL, "No networks configured", null))
        }
    }

    private fun finish(entry: Entry) {
        finished = true
        winner = entry
        cleanup(keep = entry)
        listener.onWinner(entry.network, entry.handle!!)
    }

    private fun cleanup(keep: Entry?) {
        grace?.cancel()
        grace = null
        entries.forEach { entry ->
            entry.timeout?.cancel()
            entry.timeout = null
            entry.readyPoll?.cancel()
            entry.readyPoll = null
            if (entry !== keep) {
                entry.handle?.let(::destroySafely)
                entry.handle = null
                if (entry.state == State.LOADING || entry.state == State.PENDING || entry.state == State.WAITING_SDK) {
                    entry.state = State.FAILED
                }
            }
        }
    }

    private fun destroySafely(handle: H) {
        try {
            loader.destroy(handle)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ERROR_INTERNAL = -100
        const val ERROR_UNAVAILABLE = -101
        const val ERROR_TIMEOUT = -102
        const val ERROR_NO_FILL = -103
        private const val READY_POLL_MILLIS = 500L
        private const val DEFAULT_READY_WAIT_MILLIS = 10_000L
    }
}
