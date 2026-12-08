package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.utils.DefaultAdLogger
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/** What a platform banner container must do for [BannerCore]. */
internal interface BannerPlatform<V : Any> {
    /** Creates the network banner, configured and added hidden to the container; not loaded yet. */
    fun create(network: AdNetworkConfig, listener: BannerAdListener): V?
    fun load(view: V)
    fun reveal(view: V)

    /** Removes the view from the container and destroys it. */
    fun destroy(view: V)
    fun pause(view: V)
    fun resume(view: V)
}

/**
 * Banner logic shared by Android and iOS: one waterfall slot whose ad is a view. The displayed
 * banner is kept when a network's own refresh fails or a timed reload fails.
 */
internal class BannerCore<V : Any>(
    private val platform: BannerPlatform<V>,
    private val scheduler: TaskScheduler = MainTaskScheduler(),
) {
    var adListener: BannerAdListener? = null
    var multiAdListener: MultiAdListener? = null
    var adLogger: AdLogger? = null
    private val logger: AdLogger get() = adLogger ?: defaultLogger
    private val defaultLogger by lazy { DefaultAdLogger("MultiBanner") }

    private var attached = false
    private var resumed = true
    private val active get() = attached && resumed
    private val loadingViews = mutableSetOf<V>()

    private val loader = object : NetworkLoader<V> {
        override fun isReady(network: AdNetworkConfig): Boolean = isNetworkReady(network.network)

        override fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): V? {
            if (!isNetworkReady(network.network)) {
                logger.d("MultiBanner: skip ${network.network} (SDK not initialized)")
                return null
            }
            lateinit var view: V
            val isCurrent = { slot.current?.handle === view }
            val listener = BannerAdListener(
                onAdLoaded = onLoaded,
                onAdFailedToLoad = onFailed,
                onAdDisplayed = {
                    scheduler.post {
                        if (isCurrent()) {
                            adListener?.onAdDisplayed()
                            multiAdListener?.onAdDisplayed(network)
                        }
                    }
                },
                onAdShowed = {
                    scheduler.post {
                        if (isCurrent()) {
                            adListener?.onAdShowed()
                            multiAdListener?.onAdShowed(network)
                        }
                    }
                },
                onAdClicked = {
                    scheduler.post {
                        if (isCurrent()) {
                            adListener?.onAdClicked()
                            multiAdListener?.onAdClicked(network)
                        }
                    }
                },
                onAdDismissed = {
                    scheduler.post {
                        if (isCurrent()) {
                            adListener?.onAdDismissed()
                            multiAdListener?.onAdDismissed(network)
                        }
                    }
                },
                onAdFailedToShow = { error ->
                    scheduler.post {
                        if (isCurrent()) {
                            adListener?.onAdFailedToShow(error)
                            multiAdListener?.onAdFailedToShow(network, error)
                        }
                    }
                },
            )
            view = platform.create(network, listener) ?: return null
            loadingViews += view
            logger.d("MultiBanner: request ${network.network}")
            try {
                platform.load(view)
            } catch (error: Throwable) {
                // The run treats this network as failed and never sees the view; free it here.
                loadingViews -= view
                runCatching { platform.destroy(view) }
                throw error
            }
            return view
        }

        override fun destroy(handle: V) {
            loadingViews -= handle
            platform.destroy(handle)
        }
    }

    val slot: AdSlot<V> = AdSlot(loader, scheduler, defaultExpiryMillis = 0, events = object : SlotEvents<V> {
        override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {
            logger.d("MultiBanner: ${network.network} failed: ${error?.message}")
            multiAdListener?.onAdFailedToLoad(network, error)
        }

        override fun onLoaded(ad: LoadedAd<V>, replaced: LoadedAd<V>?) {
            loadingViews -= ad.handle
            platform.reveal(ad.handle)
            if (!active) platform.pause(ad.handle)
            logger.d("MultiBanner: showing ${ad.network.network}")
            multiAdListener?.onAdLoaded(ad.network)
            adListener?.onAdLoaded()
        }

        override fun onFailed(error: AdError?) {
            logger.e("MultiBanner: waterfall failed: ${error?.message}")
            adListener?.onAdFailedToLoad(error)
        }

        override fun onRefreshed(ad: LoadedAd<V>, loaded: Boolean, error: AdError?) {
            // A failed in-SDK refresh keeps the previous creative on screen; nothing to undo.
            if (loaded) adListener?.onAdLoaded()
        }
    })

    init {
        // Requests wait until the banner is attached to a window.
        slot.setStarted(false)
    }

    var waterfallConfig: WaterfallConfig?
        get() = slot.config
        set(value) {
            slot.config = value
        }

    val loadedNetwork: AdNetworkConfig? get() = slot.current?.network

    fun load() = slot.load()

    fun reload() = slot.reload()

    fun setAttached(value: Boolean) {
        attached = value
        applyActive()
    }

    fun setResumed(value: Boolean) {
        resumed = value
        applyActive()
    }

    private fun applyActive() {
        val isActive = active
        slot.setStarted(isActive)
        val views = loadingViews + listOfNotNull(slot.current?.handle)
        views.forEach { if (isActive) platform.resume(it) else platform.pause(it) }
    }

    fun destroy() {
        slot.destroy()
        loadingViews.toList().forEach { loader.destroy(it) }
        loadingViews.clear()
    }
}
