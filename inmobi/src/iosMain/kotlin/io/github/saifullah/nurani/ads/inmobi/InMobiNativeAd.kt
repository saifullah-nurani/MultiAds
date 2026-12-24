@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.inmobi

import InMobiSDK.IMNative
import InMobiSDK.IMNativeDelegateProtocol
import InMobiSDK.IMNativeViewDataBuilder
import InMobiSDK.IMRequestStatus
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.addFilling
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.darwin.NSObject

/** An InMobi native ad. */
class InMobiNativeAd(placementId: Long) : IosNativeAd() {
    private val ad = IMNative(placementId = placementId)

    // The SDK keeps its delegate weakly, so this class has to hold it.
    private var events: Events? = null

    private inner class Events(val listener: BannerAdListener) : NSObject(), IMNativeDelegateProtocol {
        override fun nativeDidFinishLoading(native: IMNative) = deliver { listener.onAdLoaded() }
        override fun native(native: IMNative, didFailToLoadWithError: IMRequestStatus) = deliver {
            val error = didFailToLoadWithError
            listener.onAdFailedToLoad(AdError(error.code.toInt(), error.localizedDescription, error))
        }

        override fun nativeAdImpressed(native: IMNative) = deliver { listener.onAdDisplayed() }
        override fun native(native: IMNative, didInteractWithParams: Map<Any?, *>?) =
            deliver { listener.onAdClicked() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        this.events = events
        ad.setDelegate(events)
        ad.load()
    }

    override fun bind(style: NativeAdStyle): NativeAdCard {
        val card = NativeAdCard(UIView(frame = CGRectZero.readValue()), style)
        card.fill(ad.adTitle(), ad.adDescription(), ad.adCtaText(), ad.advertiserName(), ad.adRating()?.toDoubleOrNull())
        if (card.media != null) card.showMedia(ad.getMediaView())
        card.addChoices(ad.adChoice())
        val views = IMNativeViewDataBuilder(adParentView = card.root)
            .setTitleView(card.headline)
            .setCTAView(card.button)
            .setAdvertiserView(card.advertiser)
        card.body?.let { views.setDescriptionView(it) }
        card.rating?.let { views.setRatingView(it) }
        // InMobi hands over a finished icon view and tracks that one.
        val icon = ad.adIcon()?.imageview()
        card.showIconView(icon)
        if (icon != null && card.icon != null) views.setIconView(icon)
        ad.registerViewForTracking(views.build())
        return card
    }

    override fun release() {
        ad.setDelegate(null)
        events = null
    }
}
