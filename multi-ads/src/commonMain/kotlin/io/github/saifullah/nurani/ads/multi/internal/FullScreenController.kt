package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.AdLog
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdState
import io.github.saifullah.nurani.ads.core.FullScreenAds
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdContentCallback
import io.github.saifullah.nurani.ads.multi.models.MultiAdLoadCallback
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import kotlin.time.Duration

/** Shared implementation behind every multi full-screen format. Main thread only. */
internal class FullScreenController(
    private val context: PlatformContext,
    private val format: FullScreenFormat,
    private val scheduler: TaskScheduler = MainTaskScheduler(),
    private val createAd: (AdNetworkConfig, AdConfig) -> AdState? = { network, config ->
        createNetworkFullScreenAd(context, format, network, config)
    },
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

    private val name get() = tag ?: format.label
    private val log get() = AdLog(name, adLogger)

    private val loader = object : NetworkLoader<AdState> {
        override fun isReady(network: AdNetworkConfig): Boolean = isNetworkReady(network.network)

        override fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): AdState? {
            if (!isNetworkReady(network.network)) {
                log.d("skipped ${network.network}, its SDK is not initialized")
                return null
            }
            val config = childAdConfig(testModeEnabled, network.network.name, networkLogger(name, adLogger))
            val ad = createAd(network, config) ?: return null
            ad.setAdLoadCallback(AdLoadCallback(onAdFailedToLoad = onFailed, onAdLoaded = onLoaded))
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
            log.d("${network.network} failed: ${error?.message}")
            multiAdLoadCallback?.onAdFailedToLoad(network, error)
        }

        override fun onLoaded(ad: LoadedAd<AdState>, replaced: LoadedAd<AdState>?) {
            log.d("ready from ${ad.network.network}")
            multiAdLoadCallback?.onAdLoaded(ad.network)
            adLoadCallback?.onAdLoaded()
        }

        override fun onFailed(error: AdError?) {
            log.e("no network had an ad: ${error?.message}")
            adLoadCallback?.onAdFailedToLoad(error)
        }

        override fun onExpired(ad: LoadedAd<AdState>) {
            log.d("ad from ${ad.network.network} expired")
        }
    })

    var waterfallConfig: WaterfallConfig?
        get() = slot.config
        set(value) {
            slot.config = value
        }

    val loadedNetwork: AdNetworkConfig? get() = slot.current?.network

    private var session: ShowSession? = null

    fun load() {
        endLostShow()
        slot.load()
    }

    fun reload() {
        endLostShow()
        slot.reload()
    }

    /** SDKs can lose the close. Once no ad covers the app anymore, the next load or show goes on. */
    private fun endLostShow() {
        session?.takeIf { it.presented && !FullScreenAds.isShowing }?.close()
    }

    /** Another ad closing less than this long ago also counts as busy (stops app open chaining). */
    var pauseAfterAd: Duration = Duration.ZERO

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
        endLostShow()
        if (FullScreenGuard.isBusy(pauseAfterAd)) {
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
        this.session = session
        FullScreenGuard.begin()
        loaded.handle.setAdContentCallback(session)
        val started = try {
            showNetworkAd(loaded.handle, activity, immersiveModeEnabled) {
                scheduler.post {
                    onUserRewarded?.invoke()
                }
            }
        } catch (error: Throwable) {
            log.e("show crashed: ${error.message}")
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
        log.e("show failed: ${error.message}")
        adContentCallback?.onAdFailedToShow(error)
        network?.let { multiAdContentCallback?.onAdFailedToShow(it, error) }
    }

    private inner class ShowSession(private val network: AdNetworkConfig) : AdContentCallback {
        var presented = false
            private set
        var watchdog: Cancellable? = null
        private var ended = false

        fun fail(error: AdError?) {
            if (ended) return
            end()
            reportShowFailure(network, error ?: AdError(ERROR_NOT_READY, "Show failed", null))
        }

        fun close() {
            if (ended) return
            end()
            adContentCallback?.onAdDismissed()
            multiAdContentCallback?.onAdDismissed(network)
        }

        private fun end() {
            ended = true
            session = null
            watchdog?.cancel()
            watchdog = null
            if (!presented) FullScreenGuard.end()
            slot.onShowEnded()
        }

        private fun onPresented() {
            presented = true
            FullScreenGuard.end()
        }

        override fun onAdShowed() = scheduler.post {
            if (ended) return@post
            onPresented()
            adContentCallback?.onAdShowed()
            multiAdContentCallback?.onAdShowed(network)
        }

        override fun onAdDisplayed() = scheduler.post {
            if (ended) return@post
            onPresented()
            adContentCallback?.onAdDisplayed()
            multiAdContentCallback?.onAdDisplayed(network)
        }

        override fun onAdClicked() = scheduler.post {
            adContentCallback?.onAdClicked()
            multiAdContentCallback?.onAdClicked(network)
        }

        override fun onAdDismissed() = scheduler.post(::close)

        override fun onAdFailedToShow(error: AdError?) = scheduler.post { fail(error) }
    }

    companion object {
        const val ERROR_BUSY = -110
        const val ERROR_NOT_READY = -111
        private const val SHOW_WATCHDOG_MS = 10_000L
    }
}
