package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdLog
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig

/**
 * Drives one waterfall native slot. Like the banner it holds the loaded ad and reuses it across
 * recomposition; a timed reload swaps in a fresh one once it has loaded. Main thread only.
 */
internal class NativeController(
    private val scheduler: TaskScheduler = MainTaskScheduler(),
    private val isReady: (AdNetworkConfig) -> Boolean = { isNetworkReady(it.network) },
    private val create: (AdNetworkConfig, MultiNativeAdConfig) -> NativeAdHandle?,
) {
    var config: MultiNativeAdConfig = multiNativeAdConfig()
    var adListener: MultiAdListener? = null

    private val log get() = AdLog(config.tag ?: "MultiNativeAd", config.adLogger)

    /** The ad to draw now; Compose observes this so a new load or reload recomposes the renderer. */
    var loadedHandle by mutableStateOf<NativeAdHandle?>(null)
        private set

    private val loader = object : NetworkLoader<NativeAdHandle> {
        override fun isReady(network: AdNetworkConfig): Boolean = this@NativeController.isReady(network)

        override fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): NativeAdHandle? {
            if (!isReady(network)) {
                log.d("skipped ${network.network}, its SDK is not initialized")
                return null
            }
            val handle = create(network, config)
            if (handle == null) {
                log.e("skipped ${network.network} (invalid id \"${network.adUnitId}\")")
                return null
            }
            // An ad that a reload has already replaced no longer speaks for this slot.
            fun report(event: String, notify: (MultiAdListener) -> Unit) = scheduler.post {
                if (slot.current?.handle === handle) {
                    log.d("${network.network} $event")
                    adListener?.let(notify)
                }
            }
            log.d("requesting ${network.network}")
            try {
                handle.load(
                    BannerAdListener(
                        onAdLoaded = onLoaded,
                        onAdFailedToLoad = onFailed,
                        onAdDisplayed = { report("impression") { it.onAdDisplayed(network) } },
                        onAdClicked = { report("click") { it.onAdClicked(network) } },
                        onAdDismissed = { report("dismissed") { it.onAdDismissed(network) } },
                    ),
                )
            } catch (error: Throwable) {
                // The run treats this network as failed and never sees the handle; free it here.
                runCatching { handle.destroy() }
                throw error
            }
            return handle
        }

        override fun destroy(handle: NativeAdHandle) = handle.destroy()
    }

    val slot: AdSlot<NativeAdHandle> = AdSlot(loader, scheduler, defaultExpiryMillis = 0, events = object : SlotEvents<NativeAdHandle> {
        override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {
            log.d("${network.network} failed: ${error?.message}")
            adListener?.onAdFailedToLoad(network, error)
        }

        override fun onLoaded(ad: LoadedAd<NativeAdHandle>, replaced: LoadedAd<NativeAdHandle>?) {
            log.d("showing ${ad.network.network}")
            loadedHandle = ad.handle
            adListener?.onAdLoaded(ad.network)
        }

        override fun onFailed(error: AdError?) {
            log.e("no network had an ad: ${error?.message}")
        }
    })

    init {
        // Wait until the composable is on screen before requesting.
        slot.setStarted(false)
    }

    var waterfallConfig: WaterfallConfig?
        get() = slot.config
        set(value) {
            slot.config = value
        }

    fun load() = slot.load()

    fun setStarted(value: Boolean) = slot.setStarted(value)

    fun destroy() {
        slot.destroy()
        loadedHandle = null
    }
}
