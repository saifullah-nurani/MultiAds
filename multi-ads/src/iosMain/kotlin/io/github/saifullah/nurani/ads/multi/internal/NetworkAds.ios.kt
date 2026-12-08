@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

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
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow

internal actual fun createNetworkFullScreenAd(
    context: PlatformContext,
    format: FullScreenFormat,
    network: AdNetworkConfig,
    adConfig: AdConfig,
): AdState? {
    val id = network.adUnitId
    return when (format) {
        FullScreenFormat.INTERSTITIAL -> when (network.network) {
            AdNetwork.ADMOB -> AdmobInterstitialAd(id, null, adConfig, null)
            AdNetwork.APPLOVIN -> AppLovinInterstitialAd(id, null, adConfig)
            AdNetwork.META -> MetaInterstitialAd(id, null, adConfig)
            AdNetwork.VUNGLE -> VungleInterstitialAd(id, null, adConfig)
            AdNetwork.INMOBI -> id.toLongOrNull()?.let { InMobiInterstitialAd(it, null, adConfig) }
            AdNetwork.PANGLE -> PangleInterstitialAd(id, null, adConfig)
            AdNetwork.IRONSOURCE -> IronSourceInterstitialAd(id, null, adConfig)
        }
        FullScreenFormat.REWARDED -> when (network.network) {
            AdNetwork.ADMOB -> AdmobRewardedAd(id, null, adConfig, null)
            AdNetwork.APPLOVIN -> AppLovinRewardedAd(id, null, adConfig)
            AdNetwork.META -> MetaRewardedAd(id, null, adConfig)
            AdNetwork.VUNGLE -> VungleRewardedAd(id, null, adConfig)
            AdNetwork.INMOBI -> id.toLongOrNull()?.let { InMobiRewardedAd(it, null, adConfig) }
            AdNetwork.PANGLE -> PangleRewardedAd(id, null, adConfig)
            AdNetwork.IRONSOURCE -> IronSourceRewardedAd(id, null, adConfig)
        }
        FullScreenFormat.REWARDED_INTERSTITIAL -> when (network.network) {
            AdNetwork.ADMOB -> AdmobRewardedInterstitialAd(id, null, adConfig, null)
            else -> null
        }
        FullScreenFormat.APP_OPEN -> when (network.network) {
            AdNetwork.ADMOB -> AdmobAppOpenAd(id, null, adConfig, null)
            AdNetwork.APPLOVIN -> AppLovinAppOpenAd(id, null, adConfig)
            AdNetwork.PANGLE -> PangleAppOpenAd(id, null, adConfig)
            else -> null
        }
    }
}

internal actual fun findPresenter(context: PlatformContext): PlatformActivity? = topViewController()

internal fun topViewController(): UIViewController? {
    val app = UIApplication.sharedApplication
    val window = app.keyWindow
        ?: app.windows.firstOrNull { (it as? UIWindow)?.isKeyWindow() == true } as? UIWindow
    var controller = window?.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller.presentedViewController
    }
    return controller
}
