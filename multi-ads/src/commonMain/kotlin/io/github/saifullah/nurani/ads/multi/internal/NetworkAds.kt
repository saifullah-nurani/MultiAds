package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.applovin.AppLovinAds
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdLifecycleObserver
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdState
import io.github.saifullah.nurani.ads.core.adConfig
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.core.disableRefresh
import io.github.saifullah.nurani.ads.core.noRetry
import io.github.saifullah.nurani.ads.inmobi.InMobiAds
import io.github.saifullah.nurani.ads.ironsource.IronSourceAds
import io.github.saifullah.nurani.ads.man.MetaAudienceNetworkAds
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.pangle.PangleAds
import io.github.saifullah.nurani.ads.vungle.VungleAds
import io.github.saifullah.nurani.ads.admob.FullScreenAdState as AdmobFullScreen
import io.github.saifullah.nurani.ads.admob.RewardedAdState as AdmobRewarded
import io.github.saifullah.nurani.ads.applovin.FullScreenAdState as AppLovinFullScreen
import io.github.saifullah.nurani.ads.applovin.RewardedAdState as AppLovinRewarded
import io.github.saifullah.nurani.ads.inmobi.FullScreenAdState as InMobiFullScreen
import io.github.saifullah.nurani.ads.inmobi.RewardedAdState as InMobiRewarded
import io.github.saifullah.nurani.ads.ironsource.FullScreenAdState as IronSourceFullScreen
import io.github.saifullah.nurani.ads.ironsource.RewardedAdState as IronSourceRewarded
import io.github.saifullah.nurani.ads.man.MetaFullScreenAdState as MetaFullScreen
import io.github.saifullah.nurani.ads.man.MetaRewardedAdState as MetaRewarded
import io.github.saifullah.nurani.ads.pangle.FullScreenAdState as PangleFullScreen
import io.github.saifullah.nurani.ads.pangle.RewardedAdState as PangleRewarded
import io.github.saifullah.nurani.ads.vungle.FullScreenAdState as VungleFullScreen
import io.github.saifullah.nurani.ads.vungle.RewardedAdState as VungleRewarded

private const val MINUTE = 60_000L

internal enum class FullScreenFormat(val defaultExpiryMillis: Long, val label: String) {
    // AdMob documents 1 hour for these and 4 hours for app open; keep a safety margin.
    INTERSTITIAL(55 * MINUTE, "MultiInterstitialAd"),
    REWARDED(55 * MINUTE, "MultiRewardedAd"),
    REWARDED_INTERSTITIAL(55 * MINUTE, "MultiRewardedInterstitialAd"),
    APP_OPEN(235 * MINUTE, "MultiAppOpenAd"),
}

/** Creates the network's ad object for [format], or `null` when that network has no such format. */
internal expect fun createNetworkFullScreenAd(
    context: PlatformContext,
    format: FullScreenFormat,
    network: AdNetworkConfig,
    adConfig: AdConfig,
): AdState?

/** The screen a full-screen ad can be presented from, when one can be found. */
internal expect fun findPresenter(context: PlatformContext): PlatformActivity?

internal fun isNetworkReady(network: AdNetwork): Boolean = when (network) {
    AdNetwork.ADMOB -> true
    AdNetwork.APPLOVIN -> AppLovinAds.isInitialized()
    AdNetwork.META -> MetaAudienceNetworkAds.isInitialized()
    AdNetwork.VUNGLE -> VungleAds.isInitialized()
    AdNetwork.INMOBI -> InMobiAds.isInitialized()
    AdNetwork.PANGLE -> PangleAds.isInitialized()
    AdNetwork.IRONSOURCE -> IronSourceAds.isInitialized()
}

/**
 * Config for a network ad running inside a waterfall: it must not retry, refresh or reload by
 * itself, because the waterfall decides all of that.
 */
internal fun childAdConfig(testMode: Boolean, tag: String?, logger: AdLogger?): AdConfig = adConfig {
    isTestModeEnabled = testMode
    this.tag = tag
    adLogger = logger
    adReloadPolicies = emptySet()
    adFailedRetryRule = noRetry()
    adRefreshStrategy = disableRefresh()
}

/** Shows a network full-screen ad. Returns false when the object is not a known ad type. */
internal fun showNetworkAd(
    ad: AdState,
    activity: PlatformActivity,
    immersive: Boolean,
    onReward: (() -> Unit)?,
): Boolean {
    val reward = onReward ?: {}
    when (ad) {
        is AdmobRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is AdmobFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is AppLovinRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is AppLovinFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is InMobiRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is InMobiFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is IronSourceRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is IronSourceFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is MetaRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is MetaFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is PangleRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is PangleFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        is VungleRewarded -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity, reward) }
        is VungleFullScreen -> { ad.isImmersiveModeEnabled = immersive; ad.showAd(activity) }
        else -> return false
    }
    return true
}

internal fun destroyNetworkAd(ad: AdState) {
    (ad as? AdLifecycleObserver)?.onDestroy()
}

/** Only one full-screen ad from this library may be on screen at a time. */
internal object FullScreenGuard {
    var isShowing: Boolean = false
        private set
    private var lastEndedAt: Long = Long.MIN_VALUE / 2

    fun begin() {
        isShowing = true
    }

    fun end(nowMillis: Long) {
        isShowing = false
        lastEndedAt = nowMillis
    }

    /** True while an ad shows or for [windowMillis] after one closed (app open must not chain). */
    fun isBusy(nowMillis: Long, windowMillis: Long): Boolean =
        isShowing || nowMillis - lastEndedAt < windowMillis
}
