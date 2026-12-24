package io.github.saifullah.nurani.ads.man

import FBAudienceNetwork.FBRewardedVideoAd
import FBAudienceNetwork.FBRewardedVideoAdDelegateProtocol
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class MetaRewardedAd(
    placementId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?
) : MetaRewardedAdState(uIViewController, Scheduler(), adConfig, TAG) {

    private val placementId: String = placementId
    private var mRewardedAd: FBRewardedVideoAd? = null
    private var adDelegate: NSObject? = null
    private var isShowingAd = false

    override val isAdAvailable: Boolean get() = !isShowingAd && mRewardedAd?.isAdValid() == true

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        val finalPlacementId = metaPlacement(placementId, META_TEST_VIDEO, adConfig?.isTestModeEnabled == true)
        mRewardedAd = FBRewardedVideoAd(placementID = finalPlacementId)
        val delegate = object : NSObject(), FBRewardedVideoAdDelegateProtocol {
            override fun rewardedVideoAdDidLoad(rewardedVideoAd: FBRewardedVideoAd) {
                adStateManager.onAdLoaded()
                adLoadListener?.onAdLoaded()
            }

            override fun rewardedVideoAd(rewardedVideoAd: FBRewardedVideoAd, didFailWithError: NSError) {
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
                    mRewardedAd = null
                }
            }

            override fun rewardedVideoAdDidClick(rewardedVideoAd: FBRewardedVideoAd) {
                adStateManager.onAdClicked()
                adScreenContentCallback?.onAdClicked()
            }

            override fun rewardedVideoAdDidClose(rewardedVideoAd: FBRewardedVideoAd) {
                clean()
                adStateManager.onAdDismissed()
                adScreenContentCallback?.onAdDismissed()
            }

            override fun rewardedVideoAdWillLogImpression(rewardedVideoAd: FBRewardedVideoAd) {
                adStateManager.onAdDisplayed()
                adScreenContentCallback?.onAdShowed()
                adScreenContentCallback?.onAdDisplayed()
            }
            
            override fun rewardedVideoAdVideoComplete(rewardedVideoAd: FBRewardedVideoAd) {
                userRewardedCallback?.invoke()
            }
        }
        adDelegate = delegate
        mRewardedAd?.delegate = delegate
        mRewardedAd?.loadAd()
    }

    override fun clean() {
        isShowingAd = false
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
        if (isAdAvailable) {
            userRewardedCallback = onUserRewarded
            isShowingAd = true
            adStateManager.onAdShowing()
            // isShowingAd is false again when Meta reported the problem itself.
            if (mRewardedAd?.showAdFromRootViewController(owner) != true && isShowingAd) {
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
            showAd(root, {})
            return true
        }
        return false
    }

    companion object {

        fun with(placementId: String): MetaRewardedAd {
            return MetaRewardedAd(placementId, null, null)
        }

        fun with(placementId: String, adConfig: AdConfig): MetaRewardedAd {
            return MetaRewardedAd(placementId, null, adConfig)
        }

        const val TAG: String = "MetaRewardedAd"
    }
}
