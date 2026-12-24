package io.github.saifullah.nurani.ads.pangle

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAd
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdInteractionCallback
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdLoadListener
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialRequest
import com.bytedance.sdk.openadsdk.api.model.PAGErrorModel
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class PangleInterstitialAd(
    val context: Context,
    val adUnitId: String,
    adConfig: AdConfig?,
    handler: Handler?
) : FullScreenAdState(context, Scheduler(handler), adConfig, TAG) {
    private var mInterstitialAd: PAGInterstitialAd? = null

    private val interstitialAdLoadListener = object : PAGInterstitialAdLoadListener {
        override fun onError(code: Int, message: String) {
            val adError = PangleUtils.adErrorFrom(code, message)
            adStateManager.onAdFailedToLoad(adError)
            adLoadListener?.onAdFailedToLoad(adError)
            if (!adStateManager.shouldPreserveOnFailure) {
                mInterstitialAd = null
            }
        }

        override fun onAdLoaded(interstitialAd: PAGInterstitialAd) {
            mInterstitialAd = interstitialAd
            interstitialAd.setAdInteractionCallback(object : PAGInterstitialAdInteractionCallback() {
                override fun onAdShowed() {
                    adStateManager.onAdShowed()
                    adScreenContentCallback?.onAdShowed()
                    adStateManager.onAdDisplayed()
                    adScreenContentCallback?.onAdDisplayed()
                }

                override fun onAdClicked() {
                    adStateManager.onAdClicked()
                    adScreenContentCallback?.onAdClicked()
                }

                override fun onAdDismissed() {
                    adStateManager.onAdDismissed()
                    adScreenContentCallback?.onAdDismissed()
                }

                override fun onAdShowFailed(error: PAGErrorModel) {
                    val adError = PangleUtils.adErrorFrom(error.errorCode, error.errorMessage)
                    adStateManager.onAdFailedToShow(adError)
                    adScreenContentCallback?.onAdFailedToShow(adError)
                }
            })
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }
    }

    override val isAdAvailable: Boolean get() = mInterstitialAd != null

    override fun loadAd() {
        if (mInterstitialAd != null) return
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
        val request = PAGInterstitialRequest()
        PAGInterstitialAd.loadAd(finalAdUnitId, request, interstitialAdLoadListener)
    }

    override fun clean() {
        mInterstitialAd = null
    }

    override fun showAd(owner: Activity) {
        val ad = mInterstitialAd ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        mInterstitialAd = null
        ad.show(owner)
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
        fun with(context: Context, adUnitId: String): PangleInterstitialAd {
            return PangleInterstitialAd(context, adUnitId, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes adUnitIdRes: Int): PangleInterstitialAd {
            return with(context, context.getString(adUnitIdRes))
        }

        const val TAG: String = "PangleInterstitialAd"
    }
}
