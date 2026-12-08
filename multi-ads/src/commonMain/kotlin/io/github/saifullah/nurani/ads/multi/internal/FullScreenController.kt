package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdState
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.core.utils.DefaultAdLogger
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdContentCallback
import io.github.saifullah.nurani.ads.multi.models.MultiAdLoadCallback
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/** Shared implementation behind every multi full-screen format. Main thread only. */
internal class FullScreenController(
    private val context: PlatformContext,
    private val format: FullScreenFormat,
    private val scheduler: TaskScheduler = MainTaskScheduler(),
) {
    var testModeEnabled = false
    var immersiveModeEnabled = false
    var tag: String? = null
    var adLogger: AdLogger? = null

    var adLoadCallback: AdLoadCallback? = null
    var adContentCallback: AdContentCallback? = null
    var multiAdLoadCallback: MultiAdLoadCallback? = null
    var multiAdContentCallback: MultiAdContentCallback? = null
    var onUserRewarded: (() -> Unit)? = null

    private val logger: AdLogger get() = adLogger ?: defaultLogger
    private val defaultLogger by lazy { DefaultAdLogger(format.label) }

    private val loader = object : NetworkLoader<AdState> {
        override fun isReady(network: AdNetworkConfig): Boolean = isNetworkReady(network.network)

        override fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): AdState? {
            if (!isNetworkReady(network.network)) {
                logger.d("${format.label}: skip ${network.network} (SDK not initialized)")
                return null
            }
            val config = childAdConfig(testModeEnabled, tag ?: network.network.name, adLogger)
            val ad = createNetworkFullScreenAd(context, format, network, config) ?: return null
            ad.setAdLoadCallback(AdLoadCallback(onAdFailedToLoad = onFailed, onAdLoaded = onLoaded))
            logger.d("${format.label}: request ${network.network}")
            try {
                ad.loadAd()
            } catch (error: Throwable) {
                // The run treats this network as failed and never sees the ad; free it here.
                runCatching { destroyNetworkAd(ad) }
                throw error
            }
            return ad
        }

        override fun destroy(handle: AdState) = destroyNetworkAd(handle)
    }

    val slot = AdSlot(loader, scheduler, format.defaultExpiryMillis, object : SlotEvents<AdState> {
        override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {
            logger.d("${format.label}: ${network.network} failed: ${error?.message}")
            multiAdLoadCallback?.onAdFailedToLoad(network, error)
        }

        override fun onLoaded(ad: LoadedAd<AdState>, replaced: LoadedAd<AdState>?) {
            logger.d("${format.label}: ready from ${ad.network.network}")
            multiAdLoadCallback?.onAdLoaded(ad.network)
            adLoadCallback?.onAdLoaded()
        }

        override fun onFailed(error: AdError?) {
            logger.e("${format.label}: waterfall failed: ${error?.message}")
            adLoadCallback?.onAdFailedToLoad(error)
        }

        override fun onExpired(ad: LoadedAd<AdState>) {
            logger.d("${format.label}: ad from ${ad.network.network} expired")
        }
    })

    var waterfallConfig: WaterfallConfig?
        get() = slot.config
        set(value) {
            slot.config = value
        }

    val loadedNetwork: AdNetworkConfig? get() = slot.current?.network

    fun load() = slot.load()
    fun reload() = slot.reload()

    /** Another ad closing less than this long ago also counts as busy (stops app open chaining). */
    var busyWindowMillis: Long = 0

    fun tryShow(): Boolean {
        val activity = findPresenter(context)
        if (activity == null) {
            reportShowFailure(null, AdError(ERROR_NOT_READY, "No activity to show the ad from", null))
            return false
        }
        return show(activity)
    }

    /** Returns true when the show was started; otherwise the content callback got the reason. */
    fun show(activity: PlatformActivity): Boolean {
        if (FullScreenGuard.isBusy(scheduler.nowMillis(), busyWindowMillis)) {
            reportShowFailure(null, AdError(ERROR_BUSY, "Another full-screen ad is showing", null))
            return false
        }
        val loaded = slot.takeForShow()
        if (loaded == null) {
            reportShowFailure(null, AdError(ERROR_NOT_READY, "No ad is ready", null))
            return false
        }
        val network = loaded.network
        val session = ShowSession(network)
        FullScreenGuard.begin()
        loaded.handle.setAdContentCallback(session)
        val started = try {
            showNetworkAd(loaded.handle, activity, immersiveModeEnabled) {
                scheduler.post {
                    onUserRewarded?.invoke()
                }
            }
        } catch (error: Throwable) {
            logger.e("${format.label}: show crashed: ${error.message}")
            false
        }
        if (!started) {
            session.fail(AdError(ERROR_NOT_READY, "${network.network} could not show", null))
            return false
        }
        // Some SDKs stay silent when they cannot present; never block the slot forever.
        session.watchdog = scheduler.schedule(SHOW_WATCHDOG_MS) {
            session.watchdog = null
            if (!session.presented) session.fail(AdError(ERROR_NOT_READY, "${network.network} did not present", null))
        }
        return true
    }

    fun setStarted(value: Boolean) = slot.setStarted(value)

    fun destroy() = slot.destroy()

    private fun reportShowFailure(network: AdNetworkConfig?, error: AdError) {
        logger.e("${format.label}: show failed: ${error.message}")
        adContentCallback?.onAdFailedToShow(error)
        network?.let { multiAdContentCallback?.onAdFailedToShow(it, error) }
    }

    private inner class ShowSession(private val network: AdNetworkConfig) : AdContentCallback {
        var presented = false
        var watchdog: Cancellable? = null
        private var ended = false

        fun fail(error: AdError?) {
            if (ended) return
            end()
            reportShowFailure(network, error ?: AdError(ERROR_NOT_READY, "Show failed", null))
        }

        private fun end() {
            ended = true
            watchdog?.cancel()
            watchdog = null
            FullScreenGuard.end(scheduler.nowMillis())
            slot.onShowEnded()
        }

        override fun onAdShowed() = scheduler.post {
            if (ended) return@post
            presented = true
            adContentCallback?.onAdShowed()
            multiAdContentCallback?.onAdShowed(network)
        }

        override fun onAdDisplayed() = scheduler.post {
            if (ended) return@post
            presented = true
            adContentCallback?.onAdDisplayed()
            multiAdContentCallback?.onAdDisplayed(network)
        }

        override fun onAdClicked() = scheduler.post {
            adContentCallback?.onAdClicked()
            multiAdContentCallback?.onAdClicked(network)
        }

        override fun onAdDismissed() = scheduler.post {
            if (ended) return@post
            end()
            adContentCallback?.onAdDismissed()
            multiAdContentCallback?.onAdDismissed(network)
        }

        override fun onAdFailedToShow(error: AdError?) = scheduler.post { fail(error) }
    }

    companion object {
        const val ERROR_BUSY = -110
        const val ERROR_NOT_READY = -111
        private const val SHOW_WATCHDOG_MS = 10_000L
    }
}
