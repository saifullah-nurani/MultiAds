package io.github.saifullah.nurani.ads.man

import android.app.Activity
import android.content.Context
import android.os.Handler
import androidx.annotation.StringRes
import androidx.lifecycle.LifecycleOwner
import com.facebook.ads.Ad
import com.facebook.ads.AdError
import com.facebook.ads.RewardedVideoAd
import com.facebook.ads.RewardedVideoAdExtendedListener
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdError as CoreAdError
import io.github.saifullah.nurani.ads.core.OnUserRewardedListener
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.utils.ContextUtils.Companion.findActivity

class MetaRewardedAd(
    val context: Context,
    val placementId: String,
    adConfig: AdConfig?,
    handler: Handler?
) : MetaRewardedAdState(context, Scheduler(handler), adConfig, TAG) {
    private var mRewarded: RewardedVideoAd? = null
    private var isShowingAd = false

    private val rewardedAdListener = object : RewardedVideoAdExtendedListener {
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
                mRewarded = null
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

        // Rewarded ads have no event of their own for "shown".
        override fun onLoggingImpression(ad: Ad?) {
            adStateManager.onAdShowed()
            adScreenContentCallback?.onAdShowed()
            adStateManager.onAdDisplayed()
            adScreenContentCallback?.onAdDisplayed()
        }

        override fun onRewardedVideoCompleted() {
            userRewardedCallback?.invoke()
        }

        override fun onRewardedVideoClosed() = onClosed()

        // Called instead of onRewardedVideoClosed when Android removed the ad screen, for example
        // in a singleTask app that was reopened from its icon. There is no reward then.
        override fun onRewardedVideoActivityDestroyed() {
            if (isShowingAd) onClosed()
        }

        private fun onClosed() {
            clean()
            adStateManager.onAdDismissed()
            adScreenContentCallback?.onAdDismissed()
        }
    }

    override val isAdAvailable: Boolean
        get() = !isShowingAd && mRewarded?.run { isAdLoaded && !isAdInvalidated } == true

    override fun loadAd() {
        if (isAdAvailable) return
        reloadAd()
    }

    override fun onAdLoad() {
        val finalPlacementId = metaPlacement(placementId, META_TEST_VIDEO, adConfig.isTestModeEnabled)

        mRewarded?.destroy()

        val ad = RewardedVideoAd(context, finalPlacementId)
        mRewarded = ad
        val config = ad.buildLoadAdConfig()
            .withAdListener(rewardedAdListener)
            .build()
        ad.loadAd(config)
    }

    override fun clean() {
        isShowingAd = false
        mRewarded?.destroy()
        mRewarded = null
    }

    override fun showAd(owner: Activity) {
        showAd(owner = owner, onUserRewarded = {})
    }

    fun showAd(activity: Activity, listener: OnUserRewardedListener) {
        showAd(activity) { listener.onUserRewarded() }
    }

    @Throws(IllegalStateException::class)
    fun showAdOrThrow(listener: OnUserRewardedListener) {
        val activity = findActivity(context)
        checkNotNull(activity) { "The context is not an Activity" }

        check(isAdAvailable) { "No ad is loaded" }
        showAd(activity, listener)
    }

    override fun showAd(onUserRewarded: () -> Unit) {
        tryShowAd(onUserRewarded)
    }

    override fun showAd(owner: PlatformActivity, onUserRewarded: () -> Unit) {
        if (isAdAvailable) {
            setOnUserRewarded(onUserRewarded)
            isShowingAd = true
            adStateManager.onAdShowing()
            // isShowingAd is false again when Meta reported the problem itself.
            if (!mRewarded!!.show() && isShowingAd) {
                val error = CoreAdError(-1, "Meta did not show the ad")
                clean()
                adStateManager.onAdFailedToShow(error)
                adScreenContentCallback?.onAdFailedToShow(error)
            }
        }
    }

    override fun tryShowAd(): Boolean {
        return tryShowAd {}
    }

    fun tryShowAd(listener: OnUserRewardedListener): Boolean {
        try {
            showAdOrThrow(listener)
            return true
        } catch (e: IllegalStateException) {
            log.e("not shown: ${e.message}")
            return false
        }
    }

    fun tryShowAd(onUserRewarded: () -> Unit): Boolean {
        try {
            val activity = findActivity(context)
            checkNotNull(activity) { "The context is not an Activity" }
            check(isAdAvailable) { "No ad is loaded" }
            showAd(activity, onUserRewarded)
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
        fun with(context: Context, placementId: String): MetaRewardedAd {
            return MetaRewardedAd(context, placementId, null, null)
        }

        @JvmStatic
        fun with(context: Context, @StringRes placementIdRes: Int): MetaRewardedAd {
            return with(context, context.getString(placementIdRes))
        }


        const val TAG: String = "MetaRewardedAd"
    }
}
