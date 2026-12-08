package io.github.saifullah.nurani.ads.multi

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import io.github.saifullah.nurani.ads.admob.AdmobBannerView
import io.github.saifullah.nurani.ads.applovin.AppLovinBannerView
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.noRetry
import io.github.saifullah.nurani.ads.inmobi.InMobiBannerView
import io.github.saifullah.nurani.ads.ironsource.IronSourceBannerView
import io.github.saifullah.nurani.ads.man.MetaBannerView
import io.github.saifullah.nurani.ads.multi.internal.BannerCore
import io.github.saifullah.nurani.ads.multi.internal.BannerPlatform
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.pangle.PangleBannerView
import io.github.saifullah.nurani.ads.vungle.VungleBannerView

/**
 * A banner filled from a waterfall of networks. See [WaterfallConfig] for concurrency, timeouts,
 * retry and timed reload. The view keeps its banner until [destroy]; detaching it from the window
 * only pauses it, so it can be re-attached without a new request.
 */
class MultiBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var bannerAdSize: BannerAd<AdSize>? = null
    private var testMode = false
    private var requestTag: String? = null
    private var destroyed = false

    private val core = BannerCore(object : BannerPlatform<View> {
        // Each network banner sits in its own hidden holder. Network views make themselves
        // visible when they load, so hiding the banner itself would not keep a banner that has
        // not won the waterfall (yet) off screen.
        override fun create(network: AdNetworkConfig, listener: BannerAdListener): View? =
            createNetworkBanner(network, listener)?.also { view ->
                val holder = FrameLayout(context).apply { visibility = View.INVISIBLE }
                holder.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                addView(holder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }

        override fun load(view: View) = loadNetworkBanner(view)

        override fun reveal(view: View) {
            (view.parent as? View)?.visibility = View.VISIBLE
        }

        override fun destroy(view: View) {
            (view.parent as? View)?.let(::removeView)
            destroyNetworkBanner(view)
        }

        override fun pause(view: View) = pauseNetworkBanner(view)
        override fun resume(view: View) = resumeNetworkBanner(view)
    })

    /** The network whose banner is on screen, if any. */
    val loadedNetwork: AdNetworkConfig? get() = core.loadedNetwork

    val isAdAvailable: Boolean get() = core.slot.isAvailable
    val isAdLoading: Boolean get() = core.slot.isLoading

    fun setWaterfallConfig(config: WaterfallConfig) {
        core.waterfallConfig = config
    }

    fun setBannerAd(size: BannerAd<AdSize>) {
        bannerAdSize = size
    }

    fun setAdListener(listener: BannerAdListener?) {
        core.adListener = listener
    }

    fun setMultiAdListener(listener: MultiAdListener?) {
        core.multiAdListener = listener
    }

    fun setTestModeEnabled(enabled: Boolean) {
        testMode = enabled
    }

    fun setAdLogger(logger: AdLogger?) {
        core.adLogger = logger
    }

    fun setRequestTag(tag: String?) {
        requestTag = tag
    }

    /** Loads a banner unless one is shown, loading or waiting to retry. */
    fun loadAd() {
        if (!destroyed) core.load()
    }

    /** Fetches a fresh banner; the current one stays until the new one has loaded. */
    fun reloadAd() {
        if (!destroyed) core.reload()
    }

    fun pause() = core.setResumed(false)

    fun resume() = core.setResumed(true)

    fun destroy() {
        if (destroyed) return
        destroyed = true
        core.destroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        core.setAttached(true)
    }

    override fun onDetachedFromWindow() {
        core.setAttached(false)
        super.onDetachedFromWindow()
    }

    private fun createNetworkBanner(config: AdNetworkConfig, listener: BannerAdListener): View? {
        val size = bannerAdSize
        val tag = requestTag ?: config.network.name
        val logger = core.adLogger
        return try {
            when (config.network) {
                AdNetwork.ADMOB -> AdmobBannerView(context).apply {
                    setAdUnitId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
                AdNetwork.APPLOVIN -> AppLovinBannerView(context).apply {
                    setAdUnitId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
                AdNetwork.META -> MetaBannerView(context).apply {
                    setPlacementId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
                AdNetwork.VUNGLE -> VungleBannerView(context).apply {
                    setPlacementId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
                AdNetwork.INMOBI -> {
                    val placement = config.adUnitId.toLongOrNull() ?: return null
                    InMobiBannerView(context).apply {
                        setPlacementId(placement)
                        size?.let(::setBannerAd)
                        setTestModeEnabled(testMode)
                        retryRule = noRetry()
                        setAdLogger(logger)
                        setRequestTag(tag)
                        adListener = listener
                    }
                }
                AdNetwork.PANGLE -> PangleBannerView(context).apply {
                    setAdUnitId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
                AdNetwork.IRONSOURCE -> IronSourceBannerView(context).apply {
                    setPlacementId(config.adUnitId)
                    size?.let(::setBannerAd)
                    setTestModeEnabled(testMode)
                    retryRule = noRetry()
                    setAdLogger(logger)
                    setRequestTag(tag)
                    adListener = listener
                }
            }
        } catch (error: Exception) {
            logger?.e("MultiBanner: ${config.network} could not be created: ${error.message}")
            null
        }
    }

    private fun loadNetworkBanner(view: View) {
        when (view) {
            is AdmobBannerView -> view.loadAd()
            is AppLovinBannerView -> view.loadAd()
            is MetaBannerView -> view.loadAd()
            is VungleBannerView -> view.loadAd()
            is InMobiBannerView -> view.loadAd()
            is PangleBannerView -> view.loadAd()
            is IronSourceBannerView -> view.loadAd()
        }
    }

    private fun destroyNetworkBanner(view: View) {
        when (view) {
            is AdmobBannerView -> view.destroy()
            is AppLovinBannerView -> view.destroy()
            is MetaBannerView -> view.destroy()
            is VungleBannerView -> view.destroy()
            is InMobiBannerView -> view.destroy()
            is PangleBannerView -> view.destroy()
            is IronSourceBannerView -> view.destroy()
        }
    }

    private fun pauseNetworkBanner(view: View) {
        when (view) {
            is AdmobBannerView -> view.pause()
            is AppLovinBannerView -> view.pause()
            is MetaBannerView -> view.pause()
            is VungleBannerView -> view.pause()
            is InMobiBannerView -> view.pause()
            is PangleBannerView -> view.pause()
            is IronSourceBannerView -> view.pause()
        }
    }

    private fun resumeNetworkBanner(view: View) {
        when (view) {
            is AdmobBannerView -> view.resume()
            is AppLovinBannerView -> view.resume()
            is MetaBannerView -> view.resume()
            is VungleBannerView -> view.resume()
            is InMobiBannerView -> view.resume()
            is PangleBannerView -> view.resume()
            is IronSourceBannerView -> view.resume()
        }
    }
}
