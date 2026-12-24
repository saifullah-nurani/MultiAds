package io.github.saifullah.nurani.ads.admob

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd as GmsAppOpenAd
import io.github.saifullah.nurani.ads.core.APP_OPEN_AD_LIFETIME_MILLIS
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AppOpenAd
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class AdmobAppOpenAd(
    val context: Context,
    adUnitId: String,
    adConfig: AdConfig?,
    adRequest: AdRequest?,
    handler: Handler?
) : FullScreenAdState(context, Scheduler(handler), adConfig ?: AdConfig.appOpenDefault, TAG), AppOpenAd {
    private var mAppOpenAd: GmsAppOpenAd? = null
    private var startingAd: GmsAppOpenAd? = null
    private val adUnitId: String = if (this.adConfig.isTestModeEnabled) TEST_AD_UNIT_ID else adUnitId
    private val adRequest: AdRequest = adRequest ?: AdRequest.Builder().build()

    private val appOpenAdLoadCallback = object : GmsAppOpenAd.AppOpenAdLoadCallback() {
        override fun onAdLoaded(appOpenAd: GmsAppOpenAd) {
            mAppOpenAd = appOpenAd
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }

        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
            val adError = AdmobUtils.adErrorFrom(loadAdError)
            adStateManager.onAdFailedToLoad(adError)
            adLoadListener?.onAdFailedToLoad(adError)
            if (!adStateManager.shouldPreserveOnFailure) {
                mAppOpenAd = null
            }
        }
    }

    override val isAdAvailable: Boolean
        get() = mAppOpenAd != null && !adStateManager.isAdOlderThan(APP_OPEN_AD_LIFETIME_MILLIS)

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() = AdmobAds.whenReady {
        if (isAdLoading) GmsAppOpenAd.load(context, adUnitId, adRequest, appOpenAdLoadCallback)
    }

    override fun clean() {
        mAppOpenAd = null
        startingAd = null
    }

    override fun showAd(owner: Activity) {
        val ad = mAppOpenAd?.takeIf { isAdAvailable } ?: return
        // An ad can be shown once, so a double tap finds nothing to show.
        mAppOpenAd = null
        ad.fullScreenContentCallback = FullScreenContentCallback(adStateManager, adScreenContentCallback)
        ad.setImmersiveMode(isImmersiveModeEnabled)
        startingAd = ad
        whenInFront(owner) {
            if (startingAd !== ad) return@whenInFront // destroyed in the meantime
            startingAd = null
            ad.show(owner)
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
        fun with(context: Context, adUnitId: String): AdmobAppOpenAd {
            return AdmobAppOpenAd(context, adUnitId, null, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes adUnitId: Int): AdmobAppOpenAd {
            return with(context, context.getString(adUnitId))
        }

        const val TAG: String = "AdmobAppOpenAd"
        const val TEST_AD_UNIT_ID: String = "ca-app-pub-3940256099942544/9257395921"
    }
}
