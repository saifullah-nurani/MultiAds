@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.vungle

import VungleAdsSDK.MediaView
import VungleAdsSDK.NativeAdOptionsPositionBottomLeft
import VungleAdsSDK.NativeAdOptionsPositionBottomRight
import VungleAdsSDK.NativeAdOptionsPositionTopLeft
import VungleAdsSDK.NativeAdOptionsPositionTopRight
import VungleAdsSDK.VungleNative
import VungleAdsSDK.VungleNativeDelegateProtocol
import io.github.saifullah.nurani.ads.core.AdBadgePosition
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSError
import platform.UIKit.UIView
import platform.darwin.NSObject

/** A Vungle (Liftoff) native ad. */
class VungleNativeAd(placementId: String) : IosNativeAd() {
    private val ad = VungleNative(placementId = placementId)

    // The SDK keeps its delegate weakly, so this class has to hold it.
    private var events: Events? = null

    private inner class Events(val listener: BannerAdListener) : NSObject(), VungleNativeDelegateProtocol {
        override fun nativeAdDidLoad(native: VungleNative) = deliver { listener.onAdLoaded() }
        override fun nativeAdDidFailToLoad(native: VungleNative, withError: NSError) = deliver {
            listener.onAdFailedToLoad(AdError(withError.code.toInt(), withError.localizedDescription, withError))
        }

        override fun nativeAdDidTrackImpression(native: VungleNative) = deliver { listener.onAdDisplayed() }
        override fun nativeAdDidClick(native: VungleNative) = deliver { listener.onAdClicked() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        this.events = events
        ad.setDelegate(events)
        ad.load(null)
    }

    override fun bind(style: NativeAdStyle): NativeAdCard {
        val card = NativeAdCard(UIView(frame = CGRectZero.readValue()), style)
        card.fill(ad.title(), ad.bodyText(), ad.callToAction(), ad.sponsoredText(), ad.adStarRating())
        card.showIcon(ad.iconImage())
        val media = MediaView(frame = CGRectZero.readValue())
        card.showMedia(media)
        // Vungle draws its ad-choices icon in a corner of the root. Keep that end of the row free.
        card.addChoices(UIView(frame = CGRectZero.readValue()))
        ad.setAdOptionsPosition(optionsCorner(style.badgePosition, card.isRtl))
        ad.registerViewForInteractionWithView(
            view = card.root,
            mediaView = media,
            iconImageView = card.icon,
            viewController = topViewController(),
            clickableViews = card.clickable + media,
        )
        return card
    }

    private fun optionsCorner(badge: AdBadgePosition, isRtl: Boolean): Long {
        val isRight = badge.isStart != isRtl
        return when {
            badge.isTop -> if (isRight) NativeAdOptionsPositionTopRight else NativeAdOptionsPositionTopLeft
            isRight -> NativeAdOptionsPositionBottomRight
            else -> NativeAdOptionsPositionBottomLeft
        }
    }

    override fun unbind() = ad.unregisterView()

    override fun release() {
        ad.setDelegate(null)
        events = null
    }
}
