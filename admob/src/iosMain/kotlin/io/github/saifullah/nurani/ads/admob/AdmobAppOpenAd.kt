package io.github.saifullah.nurani.ads.admob

import GoogleMobileAds.GADAppOpenAd
import GoogleMobileAds.GADRequest
import io.github.saifullah.nurani.ads.admob.utils.adErrorFrom
import io.github.saifullah.nurani.ads.core.APP_OPEN_AD_LIFETIME_MILLIS
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AppOpenAd
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.topViewController
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSError
import platform.UIKit.UIViewController

@OptIn(ExperimentalForeignApi::class)
class AdmobAppOpenAd(
    adUnitId: String,
    uIViewController: UIViewController?,
    adConfig: AdConfig?,
    adRequest: GADRequest?,
) : FullScreenAdState(uIViewController, Scheduler(), adConfig ?: AdConfig.appOpenDefault, TAG), AppOpenAd {

    private var mAppOpenAd: GADAppOpenAd? = null
    // Kept until it closes: the SDK holds neither the ad nor its delegate.
    private var shownAd: GADAppOpenAd? = null
    private var adDelegate: GoogleMobileAds.GADFullScreenContentDelegateProtocol? = null
    private val adUnitId: String = if (this.adConfig.isTestModeEnabled) TEST_AD_UNIT_ID else adUnitId
    private val adRequest: GADRequest = adRequest ?: GADRequest()

    override val isAdAvailable: Boolean
        get() = mAppOpenAd != null && !adStateManager.isAdOlderThan(APP_OPEN_AD_LIFETIME_MILLIS)

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        GADAppOpenAd.loadWithAdUnitID(
            adUnitId,
            adRequest
        ) { ad: GADAppOpenAd?, error: NSError? ->
            if (error != null) {
                adStateManager.onAdFailedToLoad(error.adErrorFrom())
                adLoadListener?.onAdFailedToLoad(error.adErrorFrom())
                if (!adStateManager.shouldPreserveOnFailure) {
                    mAppOpenAd = null
                }
                return@loadWithAdUnitID
            }

            mAppOpenAd = ad
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }
    }

    override fun clean() {
        mAppOpenAd = null
    }

    private fun release() {
        shownAd = null
        adDelegate = null
    }

    private fun showAdNow(controller: UIViewController?): Boolean {
        val ad = mAppOpenAd?.takeIf { isAdAvailable } ?: return false
        val viewController = controller ?: topViewController()
        if (viewController == null) {
            log.e("not shown: no view controller to show it from")
            return false
        }
        // An ad can be shown once, so a double tap finds nothing to show.
        mAppOpenAd = null
        shownAd = ad
        val delegate = fullScreenContentCallback(adStateManager, adScreenContentCallback, ::release)
        adDelegate = delegate
        ad.fullScreenContentDelegate = delegate
        ad.presentFromRootViewController(viewController)
        return true
    }

    override fun showAd(owner: UIViewController) {
        showAdNow(owner)
    }

    override fun tryShowAd(): Boolean = showAdNow(null)

    fun showAd(owner: UIViewController?) {
        showAdNow(owner)
    }

    companion object {
        fun with(adUnitId: String): AdmobAppOpenAd {
            return AdmobAppOpenAd(adUnitId, null, null, null)
        }

        fun with(adUnitId: String, adConfig: AdConfig): AdmobAppOpenAd {
            return AdmobAppOpenAd(adUnitId, null, adConfig, null)
        }

        const val TAG: String = "AdmobAppOpenAd"
        const val TEST_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/5575463023"
    }
}
