package io.github.saifullah.nurani.ads.pangle

import PAGAdSDK.PAGLAppOpenAd
import PAGAdSDK.PAGLAppOpenAdDelegateProtocol
import PAGAdSDK.PAGAppOpenRequest
import PAGAdSDK.PAGAdProtocolProtocol
import io.github.saifullah.nurani.ads.core.APP_OPEN_AD_LIFETIME_MILLIS
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AppOpenAd
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class PangleAppOpenAd(
    adUnitId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?
) : FullScreenAdState(uIViewController, Scheduler(), adConfig ?: AdConfig.appOpenDefault, TAG), AppOpenAd {

    private val adUnitId: String = adUnitId
    private var mAppOpenAd: PAGLAppOpenAd? = null
    private var adDelegate: NSObject? = null
    // Kept until it closes: the SDK holds neither the ad nor its delegate.
    private var shown: Any? = null

    override val isAdAvailable: Boolean
        get() = mAppOpenAd != null && !adStateManager.isAdOlderThan(APP_OPEN_AD_LIFETIME_MILLIS)

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        if (!PangleAds.isInitialized()) {
            val adError = AdError(
                code = 0,
                message = "Pangle SDK is not initialized yet."
            )
            adStateManager.onAdFailedToLoad(adError)
            adLoadListener?.onAdFailedToLoad(adError)
            return
        }
        val finalAdUnitId = pangleAdUnit(adUnitId, PangleTestIds.APP_OPEN, adConfig.isTestModeEnabled)
        PAGLAppOpenAd.loadAdWithSlotID(finalAdUnitId, PAGAppOpenRequest()) { appOpenAd, error ->
            if (error != null || appOpenAd == null) {
                adStateManager.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                adLoadListener?.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                if (!adStateManager.shouldPreserveOnFailure) {
                    mAppOpenAd = null
                }
            } else {
                mAppOpenAd = appOpenAd
                val delegate = object : NSObject(), PAGLAppOpenAdDelegateProtocol {
                    override fun adDidShow(ad: PAGAdProtocolProtocol) {
                        adStateManager.onAdDisplayed()
                        adScreenContentCallback?.onAdShowed()
                        adScreenContentCallback?.onAdDisplayed()
                    }
                    override fun adDidClick(ad: PAGAdProtocolProtocol) {
                        adStateManager.onAdClicked()
                        adScreenContentCallback?.onAdClicked()
                    }
                    override fun adDidDismiss(ad: PAGAdProtocolProtocol) {
                        shown = null
                        adStateManager.onAdDismissed()
                        adScreenContentCallback?.onAdDismissed()
                    }
                    override fun adDidShowFail(ad: PAGAdProtocolProtocol, error: NSError) {
                        shown = null
                        val adError = AdError(error.code.toInt(), error.localizedDescription)
                        adStateManager.onAdFailedToShow(adError)
                        adScreenContentCallback?.onAdFailedToShow(adError)
                    }
                }
                adDelegate = delegate
                mAppOpenAd?.setDelegate(delegate)
                adStateManager.onAdLoaded()
                adLoadListener?.onAdLoaded()
            }
        }
    }

    override fun clean() {
        mAppOpenAd = null
        adDelegate = null
    }

    override fun showAd(owner: UIViewController) {
        val ad = mAppOpenAd?.takeIf { isAdAvailable } ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        shown = ad to adDelegate
        clean()
        ad.presentFromRootViewController(owner)
    }

    override fun tryShowAd(): Boolean {
        if (!isAdAvailable) return false
        showAd(topViewController() ?: return false)
        return true
    }

    companion object {

        fun with(adUnitId: String): PangleAppOpenAd {
            return PangleAppOpenAd(adUnitId, null, null)
        }

        fun with(adUnitId: String, adConfig: AdConfig): PangleAppOpenAd {
            return PangleAppOpenAd(adUnitId, null, adConfig)
        }

        const val TAG: String = "PangleAppOpenAd"
    }
}
