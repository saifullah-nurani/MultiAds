package io.github.saifullah.nurani.ads.applovin

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxAdListener
import com.applovin.mediation.MaxError
import com.applovin.mediation.ads.MaxAppOpenAd as MaxGmsAppOpenAd
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AppOpenAd
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class AppLovinAppOpenAd(
    val context: Context,
    val adUnitId: String,
    adConfig: AdConfig?,
    handler: Handler?
) : FullScreenAdState(context, Scheduler(handler), adConfig ?: AdConfig.appOpenDefault, TAG), AppOpenAd {
    private var mAppOpenAd: MaxGmsAppOpenAd? = null

    private val appOpenAdListener = object : MaxAdListener {
        override fun onAdLoaded(ad: MaxAd) {
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }

        override fun onAdLoadFailed(adUnitId: String, error: MaxError) {
            val adError = AppLovinUtils.adErrorFrom(error)
            adStateManager.onAdFailedToLoad(adError)
            adLoadListener?.onAdFailedToLoad(adError)
            if (!adStateManager.shouldPreserveOnFailure) {
                mAppOpenAd = null
            }
        }

        override fun onAdDisplayed(ad: MaxAd) {
            adStateManager.onAdShowed()
            adScreenContentCallback?.onAdShowed()
            adStateManager.onAdDisplayed()
            adScreenContentCallback?.onAdDisplayed()
        }

        override fun onAdClicked(ad: MaxAd) {
            adStateManager.onAdClicked()
            adScreenContentCallback?.onAdClicked()
        }

        override fun onAdHidden(ad: MaxAd) {
            clean()
            adStateManager.onAdDismissed()
            adScreenContentCallback?.onAdDismissed()
        }

        override fun onAdDisplayFailed(ad: MaxAd, error: MaxError) {
            val adError = AppLovinUtils.adErrorFrom(error)
            clean()
            adStateManager.onAdFailedToShow(adError)
            adScreenContentCallback?.onAdFailedToShow(adError)
        }
    }

    override val isAdAvailable: Boolean get() = !adStateManager.isInUse && mAppOpenAd?.isReady == true

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        checkNotNull(adUnitId) { "adUnitId must be set." }
        require(adUnitId.isNotEmpty()) { "adUnitId must not be empty." }
        if (adConfig.isTestModeEnabled) noteAppLovinTestMode()
        mAppOpenAd?.destroy()

        val ad = MaxGmsAppOpenAd(adUnitId, context)
        mAppOpenAd = ad
        ad.setListener(appOpenAdListener)
        ad.loadAd()
    }

    override fun clean() {
        mAppOpenAd?.destroy()
        mAppOpenAd = null
    }

    override fun showAd(owner: Activity) {
        if (isAdAvailable) {
            adStateManager.onAdShowing()
            mAppOpenAd!!.showAd()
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
        return try {
            showAdOrThrow()
            true
        } catch (e: IllegalStateException) {
            log.e("not shown: ${e.message}")
            false
        }
    }

    override fun addLifecycleOwner(owner: LifecycleOwner) {
        adStateManager.addLifecycleOwner(owner)
    }

    companion object {
        @JvmStatic
        fun with(context: Context, adUnitId: String): AppLovinAppOpenAd {
            return AppLovinAppOpenAd(context, adUnitId, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes adUnitIdRes: Int): AppLovinAppOpenAd {
            return with(context, context.getString(adUnitIdRes))
        }

        const val TAG: String = "AppLovinAppOpenAd"
    }
}
