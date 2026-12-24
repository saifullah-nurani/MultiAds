package io.github.saifullah.nurani.ads.pangle

import PAGAdSDK.PAGLInterstitialAd
import PAGAdSDK.PAGLInterstitialAdDelegateProtocol
import PAGAdSDK.PAGInterstitialRequest
import PAGAdSDK.PAGAdProtocolProtocol
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class PangleInterstitialAd(
    adUnitId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?
) : FullScreenAdState(uIViewController, Scheduler(), adConfig, TAG) {

    private val adUnitId: String = adUnitId
    private var mInterstitialAd: PAGLInterstitialAd? = null
    private var adDelegate: NSObject? = null
    // Kept until it closes: the SDK holds neither the ad nor its delegate.
    private var shown: Any? = null

    override val isAdAvailable: Boolean get() = mInterstitialAd != null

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
        val finalAdUnitId = pangleAdUnit(adUnitId, PangleTestIds.INTERSTITIAL, adConfig.isTestModeEnabled)
        PAGLInterstitialAd.loadAdWithSlotID(finalAdUnitId, PAGInterstitialRequest()) { interstitialAd, error ->
            if (error != null || interstitialAd == null) {
                adStateManager.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                adLoadListener?.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                if (!adStateManager.shouldPreserveOnFailure) {
                    mInterstitialAd = null
                }
            } else {
                mInterstitialAd = interstitialAd
                val delegate = object : NSObject(), PAGLInterstitialAdDelegateProtocol {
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
                mInterstitialAd?.setDelegate(delegate)
                adStateManager.onAdLoaded()
                adLoadListener?.onAdLoaded()
            }
        }
    }

    override fun clean() {
        mInterstitialAd = null
        adDelegate = null
    }

    override fun showAd(owner: UIViewController) {
        val ad = mInterstitialAd ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        shown = ad to adDelegate
        clean()
        ad.presentFromRootViewController(owner)
    }

    override fun tryShowAd(): Boolean {
        val root = topViewController()
        if (root != null && isAdAvailable) {
            showAd(root)
            return true
        }
        return false
    }

    companion object {

        fun with(adUnitId: String): PangleInterstitialAd {
            return PangleInterstitialAd(adUnitId, null, null)
        }

        fun with(adUnitId: String, adConfig: AdConfig): PangleInterstitialAd {
            return PangleInterstitialAd(adUnitId, null, adConfig)
        }

        const val TAG: String = "PangleInterstitialAd"
    }
}
