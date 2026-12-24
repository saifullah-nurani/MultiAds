@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.man

import FBAudienceNetwork.FBAdOptionsView
import FBAudienceNetwork.FBMediaView
import FBAudienceNetwork.FBNativeAd
import FBAudienceNetwork.FBNativeAdBase
import FBAudienceNetwork.FBNativeAdDelegateProtocol
import FBAudienceNetwork.FBNativeBannerAd
import FBAudienceNetwork.FBNativeBannerAdDelegateProtocol
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSError
import platform.UIKit.UIView
import platform.darwin.NSObject

/**
 * A Meta native ad. Meta sells layouts without media as a format of their own, so those templates
 * need a Native Banner placement; the others need a Native one.
 */
class MetaNativeAd(placementId: String, template: NativeAdTemplate) : IosNativeAd() {
    private val ad: FBNativeAdBase =
        if (!template.hasMedia) FBNativeBannerAd(placementID = placementId)
        else FBNativeAd(placementID = placementId)

    // The SDK keeps its delegate weakly, so this class has to hold it.
    private var events: Events? = null

    private inner class Events(val listener: BannerAdListener) :
        NSObject(), FBNativeAdDelegateProtocol, FBNativeBannerAdDelegateProtocol {
        override fun nativeAdDidLoad(nativeAd: FBNativeAd) = loaded()
        override fun nativeAd(nativeAd: FBNativeAd, didFailWithError: NSError) = failed(didFailWithError)
        override fun nativeAdWillLogImpression(nativeAd: FBNativeAd) = shown()
        override fun nativeAdDidClick(nativeAd: FBNativeAd) = clicked()

        override fun nativeBannerAdDidLoad(nativeBannerAd: FBNativeBannerAd) = loaded()
        override fun nativeBannerAd(nativeBannerAd: FBNativeBannerAd, didFailWithError: NSError) = failed(didFailWithError)
        override fun nativeBannerAdWillLogImpression(nativeBannerAd: FBNativeBannerAd) = shown()
        override fun nativeBannerAdDidClick(nativeBannerAd: FBNativeBannerAd) = clicked()

        private fun loaded() = deliver { listener.onAdLoaded() }
        private fun failed(error: NSError) =
            deliver { listener.onAdFailedToLoad(AdError(error.code.toInt(), error.localizedDescription, error)) }

        private fun shown() = deliver { listener.onAdDisplayed() }
        private fun clicked() = deliver { listener.onAdClicked() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        this.events = events
        when (ad) {
            is FBNativeBannerAd -> ad.delegate = events
            is FBNativeAd -> ad.delegate = events
        }
        ad.loadAd()
    }

    override fun bind(style: NativeAdStyle): NativeAdCard? {
        if (!ad.isAdValid()) return null
        val card = NativeAdCard(UIView(frame = CGRectZero.readValue()), style)
        card.fill(ad.headline, ad.bodyText, ad.callToAction, ad.advertiserName)
        val options = FBAdOptionsView(frame = CGRectZero.readValue())
        options.nativeAd = ad
        options.useSingleIcon = true
        card.addChoices(options)
        val controller = topViewController()
        when (ad) {
            is FBNativeBannerAd -> ad.registerViewForInteraction(
                view = card.root,
                iconImageView = card.icon ?: return null,
                viewController = controller,
                clickableViews = card.clickable,
            )

            is FBNativeAd -> {
                val media = FBMediaView(frame = CGRectZero.readValue())
                card.showMedia(media)
                ad.registerViewForInteraction(
                    view = card.root,
                    mediaView = media,
                    iconImageView = card.icon,
                    viewController = controller,
                    clickableViews = card.clickable,
                )
            }
        }
        return card
    }

    override fun unbind() = ad.unregisterView()

    override fun release() {
        events = null
    }
}
