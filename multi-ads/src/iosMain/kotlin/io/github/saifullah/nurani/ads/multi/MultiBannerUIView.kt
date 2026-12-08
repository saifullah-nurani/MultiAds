package io.github.saifullah.nurani.ads.multi

import io.github.saifullah.nurani.ads.admob.AdmobBannerUIView
import io.github.saifullah.nurani.ads.applovin.AppLovinBannerUIView
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.noRetry
import io.github.saifullah.nurani.ads.inmobi.InMobiBannerUIView
import io.github.saifullah.nurani.ads.ironsource.IronSourceBannerUIView
import io.github.saifullah.nurani.ads.man.MetaBannerUIView
import io.github.saifullah.nurani.ads.multi.internal.BannerCore
import io.github.saifullah.nurani.ads.multi.internal.BannerPlatform
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.pangle.PangleBannerUIView
import io.github.saifullah.nurani.ads.vungle.VungleBannerUIView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIColor
import platform.UIKit.UIView

/**
 * A banner filled from a waterfall of networks. See [WaterfallConfig] for concurrency, timeouts,
 * retry and timed reload. Removing the view from its window only pauses it; call [destroy] to
 * release it.
 */
@OptIn(ExperimentalForeignApi::class)
class MultiBannerUIView : UIView(frame = CGRectZero.readValue()) {

    init {
        backgroundColor = UIColor.clearColor
        opaque = false
    }

    private var bannerAdSize: BannerAd<AdSize>? = null
    private var testMode = false
    private var requestTag: String? = null
    private var destroyed = false

    private val core = BannerCore(object : BannerPlatform<UIView> {
        // Each network banner sits in its own hidden holder. Network views unhide themselves
        // when they load, so hiding the banner itself would not keep a banner that has not won
        // the waterfall (yet) off screen.
        override fun create(network: AdNetworkConfig, listener: BannerAdListener): UIView? =
            createNetworkBanner(network, listener)?.also { view ->
                val holder = BannerHolderView()
                holder.hidden = true
                holder.addSubview(view)
                addSubview(holder)
                holder.setFrame(bounds)
                view.setFrame(holder.bounds)
            }

        override fun load(view: UIView) = loadNetworkBanner(view)

        override fun reveal(view: UIView) {
            view.superview?.hidden = false
        }

        override fun destroy(view: UIView) {
            val holder = view.superview
            view.removeFromSuperview()
            if (holder is BannerHolderView) holder.removeFromSuperview()
            destroyNetworkBanner(view)
        }

        override fun pause(view: UIView) = pauseNetworkBanner(view)
        override fun resume(view: UIView) = resumeNetworkBanner(view)
    })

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

    fun loadAd() {
        if (!destroyed) core.load()
    }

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

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        core.setAttached(window != null)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        subviews.forEach { (it as? UIView)?.setFrame(bounds) }
    }

    private fun createNetworkBanner(config: AdNetworkConfig, listener: BannerAdListener): UIView? {
        val size = bannerAdSize
        val tag = requestTag ?: config.network.name
        val logger = core.adLogger
        return when (config.network) {
            AdNetwork.ADMOB -> AdmobBannerUIView().apply {
                setAdUnitId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
            AdNetwork.APPLOVIN -> AppLovinBannerUIView().apply {
                setAdUnitId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
            AdNetwork.META -> MetaBannerUIView().apply {
                setPlacementId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
            AdNetwork.VUNGLE -> VungleBannerUIView().apply {
                setPlacementId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
            AdNetwork.INMOBI -> {
                val placement = config.adUnitId.toLongOrNull() ?: return null
                InMobiBannerUIView().apply {
                    setPlacementId(placement)
                    size?.let(::setBannerAd)
                    isTestModeEnabled = testMode
                    setRequestTag(tag)
                    adListener = listener
                    retryRule = noRetry()
                    this.logger = logger
                }
            }
            AdNetwork.PANGLE -> PangleBannerUIView().apply {
                setAdUnitId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
            AdNetwork.IRONSOURCE -> IronSourceBannerUIView().apply {
                setPlacementId(config.adUnitId)
                size?.let(::setBannerAd)
                isTestModeEnabled = testMode
                setRequestTag(tag)
                adListener = listener
                retryRule = noRetry()
                this.logger = logger
            }
        }
    }

    private fun loadNetworkBanner(view: UIView) {
        when (view) {
            is AdmobBannerUIView -> view.loadAd()
            is AppLovinBannerUIView -> view.loadAd()
            is MetaBannerUIView -> view.loadAd()
            is VungleBannerUIView -> view.loadAd()
            is InMobiBannerUIView -> view.loadAd()
            is PangleBannerUIView -> view.loadAd()
            is IronSourceBannerUIView -> view.loadAd()
        }
    }

    private fun destroyNetworkBanner(view: UIView) {
        when (view) {
            is AdmobBannerUIView -> view.destroy()
            is AppLovinBannerUIView -> view.destroy()
            is MetaBannerUIView -> view.destroy()
            is VungleBannerUIView -> view.destroy()
            is InMobiBannerUIView -> view.destroy()
            is PangleBannerUIView -> view.destroy()
            is IronSourceBannerUIView -> view.destroy()
        }
    }

    private fun pauseNetworkBanner(view: UIView) {
        when (view) {
            is AdmobBannerUIView -> view.pause()
            is AppLovinBannerUIView -> view.pause()
            is MetaBannerUIView -> view.pause()
            is VungleBannerUIView -> view.pause()
            is InMobiBannerUIView -> view.pause()
            is PangleBannerUIView -> view.pause()
            is IronSourceBannerUIView -> view.pause()
        }
    }

    private fun resumeNetworkBanner(view: UIView) {
        when (view) {
            is AdmobBannerUIView -> view.resume()
            is AppLovinBannerUIView -> view.resume()
            is MetaBannerUIView -> view.resume()
            is VungleBannerUIView -> view.resume()
            is InMobiBannerUIView -> view.resume()
            is PangleBannerUIView -> view.resume()
            is IronSourceBannerUIView -> view.resume()
        }
    }
}

/** Hidden until its banner wins; keeps the banner sized to the container. */
@OptIn(ExperimentalForeignApi::class)
private class BannerHolderView : UIView(frame = CGRectZero.readValue()) {
    init {
        backgroundColor = UIColor.clearColor
        opaque = false
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        subviews.forEach { (it as? UIView)?.setFrame(bounds) }
    }
}
