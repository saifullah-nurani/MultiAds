package io.github.saifullah.nurani.ads.admob

import GoogleMobileAds.GADRequest
import GoogleMobileAds.GADRewardedInterstitialAd
import io.github.saifullah.nurani.ads.admob.utils.adErrorFrom
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController

@OptIn(ExperimentalForeignApi::class)
class AdmobRewardedInterstitialAd(
    adUnitId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?,
    adRequest: GADRequest?,
) : RewardedAdState(activity = uIViewController, Scheduler(), adConfig, TAG) {
    private var mRewardedInterstitialAd: GADRewardedInterstitialAd? = null
    // Kept until it closes: the SDK holds neither the ad nor its delegate.
    private var shownAd: GADRewardedInterstitialAd? = null
    private var adDelegate: GoogleMobileAds.GADFullScreenContentDelegateProtocol? = null
    private val adUnitId: String =
        if (this.adConfig.isTestModeEnabled) TEST_AD_UNIT_ID else adUnitId
    private val adRequest = adRequest ?: GADRequest()

    override val isAdAvailable: Boolean get() = mRewardedInterstitialAd != null

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        GADRewardedInterstitialAd.loadWithAdUnitID(
            adUnitId,
            adRequest
        ) { ad: GADRewardedInterstitialAd?, error: NSError? ->
            if (error != null) {
                adStateManager.onAdFailedToLoad(error.adErrorFrom())
                adLoadListener?.onAdFailedToLoad(error.adErrorFrom())
                if (!adStateManager.shouldPreserveOnFailure) {
                    mRewardedInterstitialAd = null
                }
                return@loadWithAdUnitID
            }

            mRewardedInterstitialAd = ad
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }
    }

    override fun clean() {
        mRewardedInterstitialAd = null
    }

    private fun release() {
        shownAd = null
        adDelegate = null
    }

    override fun showAd(owner: UIViewController) {
        showAd(owner, onUserRewarded = {})
    }

    fun showAd(owner: UIViewController?) {
        showAd(controller = owner)
    }

    private fun showAd(controller: UIViewController?, onUserRewarded: () -> Unit = {}): Boolean {
        val ad = mRewardedInterstitialAd ?: return false
        val viewController = controller ?: topViewController()
        if (viewController == null) {
            log.e("not shown: no view controller to show it from")
            return false
        }
        // An ad can be shown once, so a double tap finds nothing to show.
        mRewardedInterstitialAd = null
        shownAd = ad
        val delegate = fullScreenContentCallback(adStateManager, adScreenContentCallback, ::release)
        adDelegate = delegate
        ad.fullScreenContentDelegate = delegate
        ad.presentFromRootViewController(viewController) {
            onUserRewarded()
            userRewardedCallback?.invoke()
        }
        return true
    }

    override fun showAd(onUserRewarded: () -> Unit) {
        showAd(null, onUserRewarded)
    }

    override fun showAd(
        owner: UIViewController,
        onUserRewarded: () -> Unit
    ) {
        showAd(controller = owner, onUserRewarded)
    }

    override fun tryShowAd(): Boolean = showAd(controller = null)

    companion object {

        fun with(adUnitId: String): AdmobRewardedInterstitialAd {
            return AdmobRewardedInterstitialAd(adUnitId, null, null, null)
        }

        fun with(adUnitId: String, adConfig: AdConfig): AdmobRewardedInterstitialAd {
            return AdmobRewardedInterstitialAd(adUnitId, null, adConfig, null)
        }

        const val TAG: String = "AdmobRewardedInterstitialAd"
        const val TEST_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/6978759866"
    }
}
