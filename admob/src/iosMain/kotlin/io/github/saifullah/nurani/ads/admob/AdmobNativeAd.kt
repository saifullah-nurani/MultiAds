@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package io.github.saifullah.nurani.ads.admob

import GoogleMobileAds.GADAdChoicesView
import GoogleMobileAds.GADAdLoader
import GoogleMobileAds.GADAdLoaderAdTypeNative
import GoogleMobileAds.GADMediaView
import GoogleMobileAds.GADNativeAd
import GoogleMobileAds.GADNativeAdDelegateProtocol
import GoogleMobileAds.GADNativeAdLoaderDelegateProtocol
import GoogleMobileAds.GADNativeAdView
import GoogleMobileAds.GADRequest
import io.github.saifullah.nurani.ads.admob.utils.adErrorFrom
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.topViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSError
import platform.UIKit.UIAccessibilityTraitButton
import platform.UIKit.UIEvent
import platform.UIKit.accessibilityTraits
import platform.darwin.NSObject

/** An AdMob native ad, shown in a [GADNativeAdView]. */
class AdmobNativeAd(private val adUnitId: String) : IosNativeAd() {
    // The SDK keeps its delegates weakly, so this class has to hold them.
    private var events: Events? = null
    private var loader: GADAdLoader? = null
    private var ad: GADNativeAd? = null

    private inner class Events(val listener: BannerAdListener) :
        NSObject(), GADNativeAdLoaderDelegateProtocol, GADNativeAdDelegateProtocol {
        override fun adLoader(adLoader: GADAdLoader, didReceiveNativeAd: GADNativeAd) = deliver {
            ad = didReceiveNativeAd
            didReceiveNativeAd.delegate = this
            listener.onAdLoaded()
        }

        override fun adLoader(adLoader: GADAdLoader, didFailToReceiveAdWithError: NSError) =
            deliver { listener.onAdFailedToLoad(didFailToReceiveAdWithError.adErrorFrom()) }

        override fun nativeAdDidRecordImpression(nativeAd: GADNativeAd) = deliver { listener.onAdDisplayed() }
        override fun nativeAdDidRecordClick(nativeAd: GADNativeAd) = deliver { listener.onAdClicked() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        val loader = GADAdLoader(
            adUnitID = adUnitId,
            rootViewController = topViewController(),
            adTypes = listOf(GADAdLoaderAdTypeNative),
            options = null,
        )
        loader.delegate = events
        this.events = events
        this.loader = loader
        loader.loadRequest(GADRequest())
    }

    override fun bind(style: NativeAdStyle): NativeAdCard? {
        val ad = ad ?: return null
        val root = ContentOnlyAdView()
        val card = NativeAdCard(root, style)
        root.card = WeakReference(card)
        card.fill(ad.headline, ad.body, ad.callToAction, ad.advertiser, ad.starRating?.doubleValue)
        card.showIcon(ad.icon?.image)
        // A UIButton would swallow the taps the SDK waits for. VoiceOver should still call it a button.
        card.button.userInteractionEnabled = false
        card.button.accessibilityTraits = UIAccessibilityTraitButton
        root.headlineView = card.headline
        root.bodyView = card.body
        root.callToActionView = card.button
        root.iconView = card.icon
        root.advertiserView = card.advertiser
        root.adChoicesView = GADAdChoicesView(frame = CGRectZero.readValue()).also { card.addChoices(it) }
        root.starRatingView = card.rating
        if (card.media != null) {
            val media = GADMediaView(frame = CGRectZero.readValue())
            media.mediaContent = ad.mediaContent
            card.showMedia(media)
            root.mediaView = media
        }
        // Last, so the SDK tracks finished views.
        root.nativeAd = ad
        return card
    }

    override fun release() {
        ad = null
        loader = null
        events = null
    }

    companion object {
        const val TEST_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/3986624511"
    }
}

/**
 * Google's view also opens the ad for taps on the empty space between its texts, though Google's
 * rules forbid that. This one only feels touches on the ad's content.
 */
private class ContentOnlyAdView : GADNativeAdView(frame = CGRectZero.readValue()) {
    var card: WeakReference<NativeAdCard>? = null

    override fun pointInside(point: CValue<CGPoint>, withEvent: UIEvent?): Boolean =
        card?.get()?.hasContentAt(point) == true
}
