package io.github.saifullah.nurani.ads.multi

import androidx.compose.runtime.Stable
import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdState
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.multi.internal.FullScreenController
import io.github.saifullah.nurani.ads.multi.internal.FullScreenFormat
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdContentCallback
import io.github.saifullah.nurani.ads.multi.models.MultiAdLoadCallback
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import kotlin.time.Duration.Companion.seconds

/**
 * A full-screen ad filled from a waterfall of networks.
 *
 * - [loadAd] does nothing while an ad is ready, loading or waiting to retry; [reloadAd] forces a
 *   fresh ad (the ready one stays usable until the new one has loaded).
 * - Retry, expiry and timed reload follow [WaterfallConfig.retry] and [WaterfallConfig.autoReload].
 * - `AdLoadCallback.onAdFailedToLoad` fires only when the whole waterfall has given up.
 * - Call [onStart]/[onStop] with the screen's lifecycle; requests wait while stopped.
 */
@Stable
abstract class MultiFullScreenAd internal constructor(
    context: PlatformContext,
    format: FullScreenFormat,
) : AdState {
    internal val controller = FullScreenController(context, format)

    var waterfallConfig: WaterfallConfig?
        get() = controller.waterfallConfig
        set(value) {
            controller.waterfallConfig = value
        }

    var testModeEnabled: Boolean
        get() = controller.testModeEnabled
        set(value) {
            controller.testModeEnabled = value
        }

    var isImmersiveModeEnabled: Boolean
        get() = controller.immersiveModeEnabled
        set(value) {
            controller.immersiveModeEnabled = value
        }

    var tag: String?
        get() = controller.tag
        set(value) {
            controller.tag = value
        }

    var adLogger: AdLogger?
        get() = controller.adLogger
        set(value) {
            controller.adLogger = value
        }

    /** The network whose ad is ready now, if any. */
    val loadedNetwork: AdNetworkConfig? get() = controller.loadedNetwork

    override val isAdAvailable: Boolean get() = controller.slot.isAvailable
    override val isAdLoading: Boolean get() = controller.slot.isLoading
    override val isRetryingAdFailedLoad: Boolean get() = controller.slot.isRetryScheduled
    override val isAdRefreshing: Boolean get() = controller.slot.isLoading && controller.slot.isAvailable
    override val isAdReloading: Boolean get() = false
    override val attemptCount: Int get() = controller.slot.retryCount

    override fun loadAd() = controller.load()

    override fun reloadAd() = controller.reload()

    override fun setAdLoadCallback(callback: AdLoadCallback?) {
        controller.adLoadCallback = callback
    }

    override fun setAdContentCallback(callback: AdContentCallback?) {
        controller.adContentCallback = callback
    }

    fun setMultiAdLoadCallback(callback: MultiAdLoadCallback?) {
        controller.multiAdLoadCallback = callback
    }

    fun setMultiAdContentCallback(callback: MultiAdContentCallback?) {
        controller.multiAdContentCallback = callback
    }

    /** Shows the ready ad. If none is ready, `onAdFailedToShow` is called. */
    open fun showAd(activity: PlatformActivity) {
        controller.show(activity)
    }

    /** Shows the ready ad from the current screen. Returns false when nothing could be shown. */
    open fun tryShowAd(): Boolean = controller.tryShow()

    open fun onStart() = controller.setStarted(true)

    open fun onStop() = controller.setStarted(false)

    fun destroy() = controller.destroy()
}

class MultiInterstitialAd(context: PlatformContext) :
    MultiFullScreenAd(context, FullScreenFormat.INTERSTITIAL)

/** Rewarded ad. The reward callback runs on the main thread. */
class MultiRewardedAd(context: PlatformContext) :
    MultiFullScreenAd(context, FullScreenFormat.REWARDED) {

    /** Called for every earned reward, in addition to the per-show callback. */
    fun setOnUserRewarded(callback: (() -> Unit)?) {
        persistentReward = callback
    }

    private var persistentReward: (() -> Unit)? = null

    override fun showAd(activity: PlatformActivity) = showAd(activity) {}

    fun showAd(activity: PlatformActivity, onUserRewarded: () -> Unit) {
        controller.onUserRewarded = rewardHandler(onUserRewarded)
        controller.show(activity)
    }

    override fun tryShowAd(): Boolean = tryShowAd {}

    fun tryShowAd(onUserRewarded: () -> Unit): Boolean {
        controller.onUserRewarded = rewardHandler(onUserRewarded)
        return controller.tryShow()
    }

    private fun rewardHandler(onUserRewarded: () -> Unit): () -> Unit = {
        onUserRewarded()
        persistentReward?.invoke()
    }
}

/** Rewarded interstitial (AdMob only; other networks in the waterfall are skipped). */
class MultiRewardedInterstitialAd(context: PlatformContext) :
    MultiFullScreenAd(context, FullScreenFormat.REWARDED_INTERSTITIAL) {

    private var persistentReward: (() -> Unit)? = null

    fun setOnUserRewarded(callback: (() -> Unit)?) {
        persistentReward = callback
    }

    override fun showAd(activity: PlatformActivity) = showAd(activity) {}

    fun showAd(activity: PlatformActivity, onUserRewarded: () -> Unit) {
        controller.onUserRewarded = rewardHandler(onUserRewarded)
        controller.show(activity)
    }

    // Without this, the base tryShowAd() would reuse the previous show's reward callback.
    override fun tryShowAd(): Boolean = tryShowAd {}

    fun tryShowAd(onUserRewarded: () -> Unit): Boolean {
        controller.onUserRewarded = rewardHandler(onUserRewarded)
        return controller.tryShow()
    }

    private fun rewardHandler(onUserRewarded: () -> Unit): () -> Unit = {
        onUserRewarded()
        persistentReward?.invoke()
    }
}

/** App open ad (AdMob, AppLovin and Pangle; other networks in the waterfall are skipped). */
class MultiAppOpenAd(context: PlatformContext) :
    MultiFullScreenAd(context, FullScreenFormat.APP_OPEN),
    io.github.saifullah.nurani.ads.core.AppOpenAd {

    init {
        // Returning from another full-screen ad must not pop an app open ad on top of it.
        controller.pauseAfterAd = 2.seconds
    }

    override fun showAd(activity: PlatformActivity) = super.showAd(activity)
    override fun tryShowAd(): Boolean = super.tryShowAd()
    override fun onStart() = super.onStart()
    override fun onStop() = super.onStop()
    override fun onDestroy() = destroy()
}
