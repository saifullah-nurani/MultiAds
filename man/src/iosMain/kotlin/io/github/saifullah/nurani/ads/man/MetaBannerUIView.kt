package io.github.saifullah.nurani.ads.man

import FBAudienceNetwork.FBAdView
import FBAudienceNetwork.FBAdViewDelegateProtocol
import FBAudienceNetwork.kFBAdSizeHeight250Rectangle
import FBAudienceNetwork.kFBAdSizeHeight50Banner
import FBAudienceNetwork.kFBAdSizeHeight90Banner
import io.github.saifullah.nurani.ads.core.AdFailedRetryRule
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdRefreshStrategy
import io.github.saifullah.nurani.ads.core.AdReloadPolicy
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.AdStateManager
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.AdError
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSError
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIApplication
import platform.UIKit.UIResponder
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class MetaBannerUIView : UIView(frame = CGRectZero.readValue()) {

    init {
        backgroundColor = UIColor.clearColor
        opaque = false
    }

    var logger: AdLogger? = null
        set(value) {
            field = value
            adStateManager?.logger = value
        }
    var reloadPolicies: Set<AdReloadPolicy> = emptySet()
    var retryRule: AdFailedRetryRule = AdFailedRetryRule.exponentialDefault()
    var keepAdSlot = true
    var isTestModeEnabled = false
    var adListener: BannerAdListener? = null
    private var currentAdSize: AdSize = AdSize.BANNER
    val adSize get() = currentAdSize

    private var placementId: String? = null
    private var bannerView: FBAdView? = null
    private var bannerAd: BannerAd<AdSize>? = null
    private var adStateManager: AdStateManager? = null
    private var adDelegate: NSObject? = null
    private val bannerTag = "MetaBannerUIView"
    private var requestTag: String? = null

    fun setPlacementId(id: String) {
        placementId = id
    }

    fun setBannerAd(ad: BannerAd<AdSize>) {
        currentAdSize = ad.getSize()
        bannerAd = ad
    }

    fun setRequestTag(tag: String?) {
        requestTag = tag
    }

    fun loadAd() {
        if (adStateManager == null) {
            adStateManager = AdStateManager(
                reloadPolicies,
                retryRule,
                AdRefreshStrategy.disable(),
                logger,
                Scheduler(),
                requestTag ?: bannerTag
            ) {
                loadAdInternally()
            }
        }
        adStateManager!!.loadAd()
    }


    private fun loadAdInternally() {
        destroyBanner(resetStateManager = false)
        if (bannerView == null) {
            val finalPlacementId = metaPlacement(placementId, META_TEST_IMAGE, isTestModeEnabled)
            bannerView = FBAdView(
                placementID = finalPlacementId,
                adSize = when {
                    currentAdSize.height >= 250 -> kFBAdSizeHeight250Rectangle
                    currentAdSize.height >= 90 -> kFBAdSizeHeight90Banner
                    else -> kFBAdSizeHeight50Banner
                }.readValue(),
                rootViewController = findViewController() ?: UIApplication.sharedApplication.keyWindow?.rootViewController
            )
            bannerView!!.translatesAutoresizingMaskIntoConstraints = false
            val delegate = object : NSObject(), FBAdViewDelegateProtocol {
                override fun adViewDidLoad(adView: FBAdView) {
                    adStateManager?.onAdLoaded()
                    adListener?.onAdLoaded()
                    fadeIn()
                }

                override fun adView(adView: FBAdView, didFailWithError: NSError) {
                    val error = AdError(0, didFailWithError.toString())
                    adStateManager?.onAdFailedToLoad(error)
                    if (adStateManager?.isRetryingAdFailedLoad != true) {
                        adListener?.onAdFailedToLoad(error)
                    }
                    if (!keepAdSlot) hidden = true
                }

                override fun adViewDidClick(adView: FBAdView) {
                    adStateManager?.onAdClicked()
                    adListener?.onAdClicked()
                }

                override fun adViewWillLogImpression(adView: FBAdView) {
                    adStateManager?.onAdDisplayed()
                    adListener?.onAdDisplayed()
                }
            }
            adDelegate = delegate
            bannerView!!.delegate = delegate
            
            addSubview(bannerView!!)
            val constraints = mutableListOf(
                bannerView!!.bottomAnchor.constraintEqualToAnchor(bottomAnchor),
                bannerView!!.centerXAnchor.constraintEqualToAnchor(centerXAnchor)
            )
            if (currentAdSize.width > 0) {
                constraints.add(bannerView!!.widthAnchor.constraintEqualToConstant(currentAdSize.width.toDouble()))
            } else {
                constraints.add(bannerView!!.widthAnchor.constraintEqualToAnchor(widthAnchor))
            }
            if (currentAdSize.height > 0) {
                constraints.add(bannerView!!.heightAnchor.constraintEqualToConstant(currentAdSize.height.toDouble()))
            } else {
                constraints.add(bannerView!!.heightAnchor.constraintEqualToConstant(50.0))
            }
            NSLayoutConstraint.activateConstraints(constraints)
        }
        bannerView!!.loadAd()
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
    }

    private fun fadeIn() {
        if (!keepAdSlot) alpha = 0.0
        hidden = false
        if (!keepAdSlot) {
            UIView.animateWithDuration(
                duration = 0.25,
                animations = { this.alpha = 1.0 }
            )
        }
    }

    fun resume() {
        adStateManager?.onStart()
    }

    fun pause() {
        adStateManager?.onStop()
    }

    fun destroy() {
        destroyBanner(resetStateManager = true)
    }

    private fun destroyBanner(resetStateManager: Boolean) {
        bannerView?.removeFromSuperview()
        bannerView = null
        adDelegate = null
        if (resetStateManager) {
            adStateManager?.onDestroy()
            adStateManager = null
        }
    }

    private fun findViewController(): UIViewController? {
        var responder: UIResponder? = this
        while (responder != null) {
            if (responder is UIViewController) return responder
            responder = responder.nextResponder
        }
        return UIApplication.sharedApplication.keyWindow?.rootViewController
    }
}
