@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.pangle

import PAGAdSDK.PAGAdProtocolProtocol
import PAGAdSDK.PAGLNativeAd
import PAGAdSDK.PAGLNativeAdDelegateProtocol
import PAGAdSDK.PAGLNativeAdRelatedView
import PAGAdSDK.PAGNativeRequest
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdCard
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode
import platform.darwin.NSObject

/** A Pangle native ad. */
class PangleNativeAd(private val slotId: String) : IosNativeAd() {
    // The SDK keeps its delegate weakly, so this class has to hold it.
    private var events: Events? = null
    private var ad: PAGLNativeAd? = null

    // Owns the media, logo and dislike views while they are on the card.
    private var views: PAGLNativeAdRelatedView? = null

    private inner class Events(val listener: BannerAdListener) : NSObject(), PAGLNativeAdDelegateProtocol {
        override fun adDidShow(ad: PAGAdProtocolProtocol) = deliver { listener.onAdDisplayed() }
        override fun adDidClick(ad: PAGAdProtocolProtocol) = deliver { listener.onAdClicked() }
        override fun adDidDismiss(ad: PAGAdProtocolProtocol) = deliver { listener.onAdDismissed() }
    }

    override fun load(listener: BannerAdListener) {
        val events = Events(listener)
        this.events = events
        PAGLNativeAd.loadAdWithSlotID(slotId, request = PAGNativeRequest()) { loaded, error ->
            deliver {
                if (loaded == null) {
                    listener.onAdFailedToLoad(error?.let { AdError(it.code.toInt(), it.localizedDescription, it) })
                } else {
                    loaded.delegate = events
                    ad = loaded
                    listener.onAdLoaded()
                }
            }
        }
    }

    override fun bind(style: NativeAdStyle): NativeAdCard? {
        val ad = ad ?: return null
        val views = PAGLNativeAdRelatedView().also { it.refreshWithNativeAd(ad) }
        this.views = views
        val card = NativeAdCard(UIView(frame = CGRectZero.readValue()), style)
        card.fill(ad.data.AdTitle, ad.data.AdDescription, ad.data.buttonText)
        card.loadIcon(ad.data.icon.imageURL)
        card.showMedia(views.mediaView)
        // Pangle asks for all three to be on the ad.
        listOf(views.logoADImageView, views.adChoicesView, views.dislikeButton).forEach {
            it.contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
            card.addChoices(it)
        }
        ad.rootViewController = topViewController()
        ad.registerContainer(card.root, withClickableViews = card.clickable)
        return card
    }

    override fun unbind() {
        ad?.unregisterView()
        views = null
    }

    override fun release() {
        ad = null
        events = null
    }
}
