package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.admob.AdmobAppOpenAd
import io.github.saifullah.nurani.ads.admob.AdmobInterstitialAd
import io.github.saifullah.nurani.ads.admob.AdmobRewardedAd
import io.github.saifullah.nurani.ads.admob.AdmobRewardedInterstitialAd
import io.github.saifullah.nurani.ads.applovin.AppLovinAppOpenAd
import io.github.saifullah.nurani.ads.applovin.AppLovinInterstitialAd
import io.github.saifullah.nurani.ads.applovin.AppLovinRewardedAd
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdState
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.core.utils.ContextUtils
import io.github.saifullah.nurani.ads.inmobi.InMobiInterstitialAd
import io.github.saifullah.nurani.ads.inmobi.InMobiRewardedAd
import io.github.saifullah.nurani.ads.ironsource.IronSourceInterstitialAd
import io.github.saifullah.nurani.ads.ironsource.IronSourceRewardedAd
import io.github.saifullah.nurani.ads.man.MetaInterstitialAd
import io.github.saifullah.nurani.ads.man.MetaRewardedAd
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.pangle.PangleAppOpenAd
import io.github.saifullah.nurani.ads.pangle.PangleInterstitialAd
import io.github.saifullah.nurani.ads.pangle.PangleRewardedAd
import io.github.saifullah.nurani.ads.vungle.VungleInterstitialAd
import io.github.saifullah.nurani.ads.vungle.VungleRewardedAd

internal actual fun createNetworkFullScreenAd(
    context: PlatformContext,
    format: FullScreenFormat,
    network: AdNetworkConfig,
    adConfig: AdConfig,
): AdState? {
    val id = network.adUnitId
    return when (format) {
        FullScreenFormat.INTERSTITIAL -> when (network.network) {
            AdNetwork.ADMOB -> AdmobInterstitialAd(context, id, adConfig, null, null)
            AdNetwork.APPLOVIN -> AppLovinInterstitialAd(context, id, adConfig, null)
            AdNetwork.META -> MetaInterstitialAd(context, id, adConfig, null)
            AdNetwork.VUNGLE -> VungleInterstitialAd(context, id, adConfig, null)
            AdNetwork.INMOBI -> id.toLongOrNull()?.let { InMobiInterstitialAd(context, it, adConfig, null) }
            AdNetwork.PANGLE -> PangleInterstitialAd(context, id, adConfig, null)
            AdNetwork.IRONSOURCE -> IronSourceInterstitialAd(context, id, adConfig, null)
        }
        FullScreenFormat.REWARDED -> when (network.network) {
            AdNetwork.ADMOB -> AdmobRewardedAd(context, id, adConfig, null, null)
            AdNetwork.APPLOVIN -> AppLovinRewardedAd(context, id, adConfig, null)
            AdNetwork.META -> MetaRewardedAd(context, id, adConfig, null)
            AdNetwork.VUNGLE -> VungleRewardedAd(context, id, adConfig, null)
            AdNetwork.INMOBI -> id.toLongOrNull()?.let { InMobiRewardedAd(context, it, adConfig, null) }
            AdNetwork.PANGLE -> PangleRewardedAd(context, id, adConfig, null)
            AdNetwork.IRONSOURCE -> IronSourceRewardedAd(context, id, adConfig, null)
        }
        FullScreenFormat.REWARDED_INTERSTITIAL -> when (network.network) {
            AdNetwork.ADMOB -> AdmobRewardedInterstitialAd(context, id, adConfig, null, null)
            else -> null
        }
        FullScreenFormat.APP_OPEN -> when (network.network) {
            AdNetwork.ADMOB -> AdmobAppOpenAd(context, id, adConfig, null, null)
            AdNetwork.APPLOVIN -> AppLovinAppOpenAd(context, id, adConfig, null)
            AdNetwork.PANGLE -> PangleAppOpenAd(context, id, adConfig, null)
            else -> null
        }
    }
}

internal actual fun findPresenter(context: PlatformContext): PlatformActivity? =
    ContextUtils.findActivity(context)
