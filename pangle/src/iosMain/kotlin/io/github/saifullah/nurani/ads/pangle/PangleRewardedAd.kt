package io.github.saifullah.nurani.ads.pangle

import PAGAdSDK.PAGRewardedAd
import PAGAdSDK.PAGRewardedAdDelegateProtocol
import PAGAdSDK.PAGRewardedRequest
import PAGAdSDK.PAGRewardModel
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
class PangleRewardedAd(
    adUnitId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?
) : RewardedAdState(uIViewController, Scheduler(), adConfig, TAG) {

    private val adUnitId: String = adUnitId
    private var mRewardedAd: PAGRewardedAd? = null
    private var adDelegate: NSObject? = null
    // Kept until it closes: the SDK holds neither the ad nor its delegate.
    private var shown: Any? = null

    override val isAdAvailable: Boolean get() = mRewardedAd != null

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
        val finalAdUnitId = pangleAdUnit(adUnitId, PangleTestIds.REWARDED, adConfig.isTestModeEnabled)
        PAGRewardedAd.loadAdWithSlotID(finalAdUnitId, PAGRewardedRequest()) { rewardedAd, error ->
            if (error != null || rewardedAd == null) {
                adStateManager.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                adLoadListener?.onAdFailedToLoad(AdError(0, error?.localizedDescription ?: "Unknown error"))
                if (!adStateManager.shouldPreserveOnFailure) {
                    mRewardedAd = null
                }
            } else {
                mRewardedAd = rewardedAd
                val delegate = object : NSObject(), PAGRewardedAdDelegateProtocol {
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
                    override fun rewardedAd(rewardedAd: PAGRewardedAd, userDidEarnReward: PAGRewardModel) {
                        userRewardedCallback?.invoke()
                    }
                    override fun rewardedAd(rewardedAd: PAGRewardedAd, userEarnRewardFailWithError: NSError) {}
                }
                adDelegate = delegate
                mRewardedAd?.setDelegate(delegate)
                adStateManager.onAdLoaded()
                adLoadListener?.onAdLoaded()
            }
        }
    }

    override fun clean() {
        mRewardedAd = null
        adDelegate = null
    }

    override fun showAd(owner: UIViewController) {
        showAd(owner, onUserRewarded = {})
    }

    override fun showAd(onUserRewarded: () -> Unit) {
        val root = topViewController()
        if (root != null && isAdAvailable) {
            showAd(root, onUserRewarded)
        }
    }

    override fun showAd(owner: UIViewController, onUserRewarded: () -> Unit) {
        val ad = mRewardedAd ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        shown = ad to adDelegate
        clean()
        userRewardedCallback = onUserRewarded
        ad.presentFromRootViewController(owner)
    }

    override fun tryShowAd(): Boolean {
        val root = topViewController()
        if (root != null && isAdAvailable) {
            showAd(root, {})
            return true
        }
        return false
    }

    companion object {

        fun with(adUnitId: String): PangleRewardedAd {
            return PangleRewardedAd(adUnitId, null, null)
        }

        fun with(adUnitId: String, adConfig: AdConfig): PangleRewardedAd {
            return PangleRewardedAd(adUnitId, null, adConfig)
        }

        const val TAG: String = "PangleRewardedAd"
    }
}
