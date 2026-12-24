package io.github.saifullah.nurani.ads.man

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.facebook.ads.Ad
import com.facebook.ads.AdError
import com.facebook.ads.InterstitialAd
import com.facebook.ads.InterstitialAdExtendedListener
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdError as CoreAdError
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class MetaInterstitialAd(
    val context: Context,
    val placementId: String,
    adConfig: AdConfig?,
    handler: Handler?
) : MetaFullScreenAdState(context, Scheduler(handler), adConfig, TAG) {
    private var mInterstitialAd: InterstitialAd? = null
    private var isShowingAd = false

    private val interstitialAdListener = object : InterstitialAdExtendedListener {
        override fun onInterstitialDisplayed(ad: Ad?) {
            adStateManager.onAdShowed()
            adScreenContentCallback?.onAdShowed()
        }

        override fun onInterstitialDismissed(ad: Ad?) = onClosed()

        // Called instead of onInterstitialDismissed when Android removed the ad screen, for example
        // in a singleTask app that was reopened from its icon.
        override fun onInterstitialActivityDestroyed() {
            if (isShowingAd) onClosed()
        }

        private fun onClosed() {
            clean()
            adStateManager.onAdDismissed()
            adScreenContentCallback?.onAdDismissed()
        }

        override fun onRewardedAdCompleted() {}
        override fun onRewardedAdServerSucceeded() {}
        override fun onRewardedAdServerFailed() {}

        override fun onError(ad: Ad?, adError: AdError?) {
            val error =
                if (adError != null) MetaUtils.adErrorFrom(adError) else CoreAdError(
                    -1,
                    "Unknown error"
                )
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

        override fun onAdLoaded(ad: Ad?) {
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }

        override fun onAdClicked(ad: Ad?) {
            adStateManager.onAdClicked()
            adScreenContentCallback?.onAdClicked()
        }

        override fun onLoggingImpression(ad: Ad?) {
            adStateManager.onAdDisplayed()
            adScreenContentCallback?.onAdDisplayed()
        }
    }

    override val isAdAvailable: Boolean
        get() = !isShowingAd && mInterstitialAd?.run { isAdLoaded && !isAdInvalidated } == true

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        val finalPlacementId = metaPlacement(placementId, META_TEST_IMAGE, adConfig.isTestModeEnabled)

        mInterstitialAd?.destroy()

        val ad = InterstitialAd(context, finalPlacementId)
        mInterstitialAd = ad
        val config = ad.buildLoadAdConfig()
            .withAdListener(interstitialAdListener)
            .build()
        ad.loadAd(config)
    }

    override fun clean() {
        isShowingAd = false
        mInterstitialAd?.destroy()
        mInterstitialAd = null
    }

    override fun showAd(owner: Activity) {
        if (isAdAvailable) {
            isShowingAd = true
            adStateManager.onAdShowing()
            // isShowingAd is false again when Meta reported the problem itself.
            if (!mInterstitialAd!!.show() && isShowingAd) {
                val error = CoreAdError(-1, "Meta did not show the ad")
                clean()
                adStateManager.onAdFailedToShow(error)
                adScreenContentCallback?.onAdFailedToShow(error)
            }
        }
    }

    @Throws(IllegalStateException::class)
    fun showAdOrThrow() {
        val activity = findActivity(context)
        checkNotNull(activity) { "The context is not an Activity" }

        check(isAdAvailable) { "No ad is loaded" }
        showAd(activity)
    }

    override fun tryShowAd(): Boolean {
        try {
            showAdOrThrow()
            return true
        } catch (e: IllegalStateException) {
            log.e("not shown: ${e.message}")
            return false
        }
    }

    override fun addLifecycleOwner(owner: LifecycleOwner) {
        adStateManager.addLifecycleOwner(owner)
    }

    companion object {
        @JvmStatic
        fun with(context: Context, placementId: String): MetaInterstitialAd {
            return MetaInterstitialAd(context, placementId, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes placementIdRes: Int): MetaInterstitialAd {
            return with(context, context.getString(placementIdRes))
        }


        const val TAG: String = "MetaInterstitialAd"
    }
}
