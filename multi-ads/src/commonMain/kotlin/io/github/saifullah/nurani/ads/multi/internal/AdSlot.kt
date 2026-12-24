package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

internal class LoadedAd<H : Any>(val network: AdNetworkConfig, val handle: H, val loadedAtMillis: Long)

internal interface SlotEvents<H : Any> {
    fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {}

    /** A new ad is ready. [replaced] was the previous ad (timed reload); it is already destroyed. */
    fun onLoaded(ad: LoadedAd<H>, replaced: LoadedAd<H>?) {}

    /** The waterfall gave up (after its retry cycles). */
    fun onFailed(error: AdError?) {}

    /** The held ad expired and was dropped. */
    fun onExpired(ad: LoadedAd<H>) {}

    /** A network SDK refreshed the held ad by itself (banners). */
    fun onRefreshed(ad: LoadedAd<H>, loaded: Boolean, error: AdError?) {}
}

/**
 * Owns at most one loaded ad and decides when to load: the app's request, retry cycles after a
 * failed waterfall, expiry, timed reload and reload after show. All methods run on the main thread.
 */
internal class AdSlot<H : Any>(
    private val loader: NetworkLoader<H>,
    private val scheduler: TaskScheduler,
    /**
     * Format default for [io.github.saifullah.nurani.ads.multi.models.AutoReload.expiryMillis].
     * 0 = this format never expires, whatever the config says.
     */
    private val defaultExpiryMillis: Long,
    private val events: SlotEvents<H>,
) {
    var config: WaterfallConfig? = null

    var isAvailable by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isRetryScheduled by mutableStateOf(false)
        private set
    var retryCount by mutableIntStateOf(0)
        private set

    var current: LoadedAd<H>? = null
        private set
    var isShowing = false
        private set

    private var run: WaterfallRun<H>? = null
    private var runReplacesCurrent = false
    private var retryTask: Cancellable? = null
    private var expiryTask: Cancellable? = null
    private var intervalTask: Cancellable? = null
    private var showingAd: LoadedAd<H>? = null
    private var started = true
    private var deferred: (() -> Unit)? = null
    private var destroyed = false

    /** Loads an ad unless one is held, loading, waiting to retry or showing. */
    fun load() {
        if (destroyed || isShowing) return
        expireIfDue()
        if (current != null || run != null || retryTask != null) return
        retryCount = 0
        startRun(replaceCurrent = false)
    }

    /** Fetches a fresh ad. A held ad stays usable until the new one has loaded. */
    fun reload() {
        if (destroyed || isShowing) return
        retryTask?.cancel()
        retryTask = null
        isRetryScheduled = false
        run?.cancel()
        run = null
        retryCount = 0
        startRun(replaceCurrent = current != null)
    }

    /** Hands the held ad to the caller for showing. */
    fun takeForShow(): LoadedAd<H>? {
        if (destroyed || isShowing) return null
        expireIfDue()
        val ad = current ?: return null
        current = null
        showingAd = ad
        isShowing = true
        expiryTask?.cancel(); expiryTask = null
        intervalTask?.cancel(); intervalTask = null
        // A background reload would replace nothing now; let it finish as a normal load.
        runReplacesCurrent = false
        updateState()
        return ad
    }

    /** The ad taken by [takeForShow] was dismissed or could not be shown. */
    fun onShowEnded() {
        if (!isShowing) return
        isShowing = false
        // Also after destroy(): the slot still owns the ad that was on screen.
        showingAd?.let { destroySafely(it.handle) }
        showingAd = null
        updateState()
        if (destroyed) return
        val reload = config?.autoReload ?: return
        when {
            current != null || run != null -> Unit
            reload.afterShow -> load()
            reload.intervalMillis > 0 -> scheduleInterval(reload.intervalMillis)
        }
    }

    /** Foreground/visible state. New network requests wait while stopped. */
    fun setStarted(value: Boolean) {
        if (started == value) return
        started = value
        if (value && !destroyed) {
            val task = deferred
            deferred = null
            expireIfDue()
            // An expired ad may have started a load already.
            if (run == null) task?.invoke()
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        deferred = null
        retryTask?.cancel(); retryTask = null
        expiryTask?.cancel(); expiryTask = null
        intervalTask?.cancel(); intervalTask = null
        run?.cancel(); run = null
        isRetryScheduled = false
        current?.let { destroySafely(it.handle) }
        current = null
        // An ad still on screen is destroyed by onShowEnded() when it closes.
        updateState()
    }

    private fun startRun(replaceCurrent: Boolean) {
        if (destroyed) return
        val config = config
        if (config == null || config.networks.isEmpty()) {
            events.onFailed(AdError(WaterfallRun.ERROR_NO_FILL, "Waterfall has no networks", null))
            return
        }
        if (!started) {
            deferred = { startRun(replaceCurrent) }
            return
        }
        runReplacesCurrent = replaceCurrent
        lateinit var thisRun: WaterfallRun<H>
        thisRun = WaterfallRun(config.orderedNetworks, config, loader, scheduler, object : WaterfallListener<H> {
            private var won: H? = null

            override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {
                if (run === thisRun) events.onNetworkFailed(network, error)
            }

            override fun onWinner(network: AdNetworkConfig, handle: H) {
                if (run !== thisRun || destroyed) {
                    destroySafely(handle)
                    return
                }
                run = null
                won = handle
                onRunWon(LoadedAd(network, handle, scheduler.nowMillis()))
            }

            override fun onExhausted(lastError: AdError?) {
                if (run !== thisRun || destroyed) return
                run = null
                onRunExhausted(lastError)
            }

            override fun onWinnerEvent(network: AdNetworkConfig, loaded: Boolean, error: AdError?) {
                val ad = current ?: return
                if (!destroyed && ad.handle === won) events.onRefreshed(ad, loaded, error)
            }
        })
        run = thisRun
        updateState()
        thisRun.start()
    }

    private fun onRunWon(ad: LoadedAd<H>) {
        retryCount = 0
        val replaced = if (runReplacesCurrent) current else null
        if (runReplacesCurrent || current == null) {
            replaced?.let { destroySafely(it.handle) }
            current = ad
        } else {
            // The slot already holds an ad (should not happen); keep the held one.
            destroySafely(ad.handle)
            updateState()
            return
        }
        runReplacesCurrent = false
        scheduleExpiry()
        config?.autoReload?.intervalMillis?.takeIf { it > 0 }?.let(::scheduleInterval)
        updateState()
        events.onLoaded(ad, replaced)
    }

    private fun onRunExhausted(error: AdError?) {
        val wasReplacing = runReplacesCurrent
        runReplacesCurrent = false
        val config = config
        if (wasReplacing && current != null) {
            // Timed reload failed: keep showing/holding the previous ad and try again later.
            config?.autoReload?.intervalMillis?.takeIf { it > 0 }?.let(::scheduleInterval)
            updateState()
            return
        }
        val retry = config?.retry
        if (retry != null && retryCount < retry.maxCycles) {
            retryCount += 1
            val delay = retry.delayForRetry(retryCount)
            isRetryScheduled = true
            retryTask = scheduler.schedule(delay) {
                retryTask = null
                isRetryScheduled = false
                if (!destroyed && current == null && run == null && !isShowing) startRun(replaceCurrent = false)
            }
            updateState()
            return
        }
        retryCount = 0
        updateState()
        events.onFailed(error)
        config?.autoReload?.intervalMillis?.takeIf { it > 0 }?.let(::scheduleInterval)
    }

    private val expiryMillis: Long
        get() = if (defaultExpiryMillis <= 0) 0 else config?.autoReload?.expiryMillis ?: defaultExpiryMillis

    private fun scheduleExpiry() {
        expiryTask?.cancel()
        expiryTask = null
        val expiry = expiryMillis
        if (expiry <= 0) return
        expiryTask = scheduler.schedule(expiry) {
            expiryTask = null
            onExpired()
        }
    }

    /** The expiry timer stands still while the device sleeps, so the age is checked too. */
    private fun expireIfDue() {
        val ad = current ?: return
        val expiry = expiryMillis
        if (expiry > 0 && scheduler.nowMillis() - ad.loadedAtMillis >= expiry) onExpired()
    }

    private fun onExpired() {
        if (destroyed || isShowing) return
        val ad = current ?: return
        current = null
        // A pending timed reload stays: with onExpiry off it is what loads the next ad.
        destroySafely(ad.handle)
        updateState()
        events.onExpired(ad)
        if (config?.autoReload?.onExpiry == true) load()
    }

    private fun scheduleInterval(intervalMillis: Long) {
        intervalTask?.cancel()
        intervalTask = scheduler.schedule(intervalMillis) {
            intervalTask = null
            if (destroyed || isShowing || run != null) return@schedule
            if (current != null) {
                retryCount = 0
                startRun(replaceCurrent = true)
            } else if (retryTask == null) {
                retryCount = 0
                startRun(replaceCurrent = false)
            }
        }
    }

    private fun updateState() {
        isAvailable = !destroyed && !isShowing && current != null
        isLoading = !destroyed && run != null
    }

    private fun destroySafely(handle: H) {
        try {
            loader.destroy(handle)
        } catch (_: Throwable) {
        }
    }
}
