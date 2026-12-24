package io.github.saifullah.nurani.ads.man

import FBAudienceNetwork.FBInterstitialAd
import FBAudienceNetwork.FBInterstitialAdDelegateProtocol
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class MetaInterstitialAd(
    placementId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?
) : MetaFullScreenAdState(uIViewController, Scheduler(), adConfig, TAG) {

    private val placementId: String = placementId
    private var mInterstitialAd: FBInterstitialAd? = null
    private var adDelegate: NSObject? = null
    private var isShowingAd = false

    override val isAdAvailable: Boolean get() = !isShowingAd && mInterstitialAd?.isAdValid() == true

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        val finalPlacementId = metaPlacement(placementId, META_TEST_IMAGE, adConfig?.isTestModeEnabled == true)
        mInterstitialAd = FBInterstitialAd(placementID = finalPlacementId)
        val delegate = object : NSObject(), FBInterstitialAdDelegateProtocol {
            override fun interstitialAdDidLoad(interstitialAd: FBInterstitialAd) {
                adStateManager.onAdLoaded()
                adLoadListener?.onAdLoaded()
            }

            override fun interstitialAd(interstitialAd: FBInterstitialAd, didFailWithError: NSError) {
                val error = AdError(0, didFailWithError.toString())
                if (isShowingAd) {
                    clean()
                    adStateManager.onAdFailedToShow(error)
                    adScreenContentCallback?.onAdFailedToShow(error)
                    return
                }
                adStateManager.onAdFailedToLoad(error)
                adLoadListener?.onAdFailedToLoad(error)
                if (!adStateManager.shouldPreserveOnFailure) {
                    mInterstitialAd = null
                }
            }

            override fun interstitialAdDidClick(interstitialAd: FBInterstitialAd) {
                adStateManager.onAdClicked()
                adScreenContentCallback?.onAdClicked()
            }

            override fun interstitialAdDidClose(interstitialAd: FBInterstitialAd) {
                clean()
                adStateManager.onAdDismissed()
                adScreenContentCallback?.onAdDismissed()
            }

            override fun interstitialAdWillLogImpression(interstitialAd: FBInterstitialAd) {
                adStateManager.onAdDisplayed()
                adScreenContentCallback?.onAdShowed()
                adScreenContentCallback?.onAdDisplayed()
            }
        }
        adDelegate = delegate
        mInterstitialAd?.delegate = delegate
        mInterstitialAd?.loadAd()
    }

    override fun clean() {
        isShowingAd = false
        mInterstitialAd = null
        adDelegate = null
    }

    override fun showAd(owner: UIViewController) {
        if (isAdAvailable) {
            isShowingAd = true
            adStateManager.onAdShowing()
            // isShowingAd is false again when Meta reported the problem itself.
            if (mInterstitialAd?.showAdFromRootViewController(owner) != true && isShowingAd) {
                val error = AdError(-1, "Meta did not show the ad")
                clean()
                adStateManager.onAdFailedToShow(error)
                adScreenContentCallback?.onAdFailedToShow(error)
            }
        }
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

        fun with(placementId: String): MetaInterstitialAd {
            return MetaInterstitialAd(placementId, null, null)
        }

        fun with(placementId: String, adConfig: AdConfig): MetaInterstitialAd {
            return MetaInterstitialAd(placementId, null, adConfig)
        }

        const val TAG: String = "MetaInterstitialAd"
    }
}
