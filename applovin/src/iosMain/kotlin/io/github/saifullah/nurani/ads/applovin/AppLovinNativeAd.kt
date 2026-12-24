@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.applovin

import AppLovinSDK.MAAd
import AppLovinSDK.MAAdRevenueDelegateProtocol
import AppLovinSDK.MAError
import AppLovinSDK.MANativeAdDelegateProtocol
import AppLovinSDK.MANativeAdLoader
import AppLovinSDK.MANativeAdView
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.darwin.NSObject

/** An AppLovin MAX native ad (a "manual" native ad unit), shown in a [MANativeAdView]. */
class AppLovinNativeAd(adUnitId: String) : IosNativeAd() {
    private val loader = MANativeAdLoader(adUnitIdentifier = adUnitId)

    // The SDK keeps its delegates weakly, so this class has to hold them.
    private var events: Events? = null
    private var ad: MAAd? = null

    private inner class Events(val listener: BannerAdListener) :
        NSObject(), MANativeAdDelegateProtocol, MAAdRevenueDelegateProtocol {
        override fun didLoadNativeAd(nativeAdView: MANativeAdView?, forAd: MAAd) =
            deliver(late = { loader.destroyAd(forAd) }) {
                ad = forAd
                listener.onAdLoaded()
            }

        override fun didFailToLoadNativeAdForAdUnitIdentifier(adUnitIdentifier: String, withError: MAError) =
            deliver { listener.onAdFailedToLoad(AdError(withError.code.toInt(), withError.message, withError)) }

        override fun didClickNativeAd(ad: MAAd) = deliver { listener.onAdClicked() }

        // MAX has no impression callback; it reports revenue once per impression.
        override fun didPayRevenueForAd(ad: MAAd) = deliver { listener.onAdDisplayed() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        this.events = events
        loader.nativeAdDelegate = events
        loader.revenueDelegate = events
        loader.loadAd()
    }

    override fun bind(style: NativeAdStyle): NativeAdCard? {
        val ad = ad ?: return null
        val native = ad.nativeAd ?: return null
        val root = MANativeAdView(frame = CGRectZero.readValue())
        val card = NativeAdCard(root, style)
        card.fill(native.title, native.body, native.callToAction, native.advertiser, native.starRating?.doubleValue)
        if (native.icon == null && native.iconView == null) card.showIcon(null)
        card.openMedia(native.mediaView != null)
        root.titleLabel = card.headline
        root.bodyLabel = card.body
        root.advertiserLabel = card.advertiser
        root.callToActionButton = card.button
        root.iconImageView = card.icon
        root.optionsContentView = UIView(frame = CGRectZero.readValue()).also { card.addChoices(it) }
        root.mediaContentView = card.media
        return card.takeIf { loader.renderNativeAdView(root, withAd = ad) }
    }

    override fun release() {
        ad?.let { loader.destroyAd(it) }
        ad = null
        events = null
    }
}
