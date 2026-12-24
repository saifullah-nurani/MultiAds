package io.github.saifullah.nurani.ads.pangle

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.bytedance.sdk.openadsdk.api.model.PAGErrorModel
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAd
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAdInteractionCallback
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenAdLoadListener
import com.bytedance.sdk.openadsdk.api.open.PAGAppOpenRequest
import io.github.saifullah.nurani.ads.core.APP_OPEN_AD_LIFETIME_MILLIS
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AppOpenAd
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class PangleAppOpenAd(
    val context: Context,
    val adUnitId: String,
    adConfig: AdConfig?,
    handler: Handler?
) : FullScreenAdState(context, Scheduler(handler), adConfig ?: AdConfig.appOpenDefault, TAG), AppOpenAd {
    private var mAppOpenAd: PAGAppOpenAd? = null

    private val appOpenAdLoadListener = object : PAGAppOpenAdLoadListener {
        override fun onError(code: Int, message: String) {
            val adError = PangleUtils.adErrorFrom(code, message)
            adStateManager.onAdFailedToLoad(adError)
            adLoadListener?.onAdFailedToLoad(adError)
            if (!adStateManager.shouldPreserveOnFailure) {
                mAppOpenAd = null
            }
        }

        override fun onAdLoaded(appOpenAd: PAGAppOpenAd) {
            mAppOpenAd = appOpenAd
            appOpenAd.setAdInteractionCallback(object : PAGAppOpenAdInteractionCallback() {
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
        val request = PAGAppOpenRequest()
        PAGAppOpenAd.loadAd(finalAdUnitId, request, appOpenAdLoadListener)
    }

    override fun clean() {
        mAppOpenAd = null
    }

    override fun showAd(owner: Activity) {
        val ad = mAppOpenAd?.takeIf { isAdAvailable } ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        mAppOpenAd = null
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
        fun with(context: Context, adUnitId: String): PangleAppOpenAd {
            return PangleAppOpenAd(context, adUnitId, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes adUnitIdRes: Int): PangleAppOpenAd {
            return with(context, context.getString(adUnitIdRes))
        }

        const val TAG: String = "PangleAppOpenAd"
    }
}
