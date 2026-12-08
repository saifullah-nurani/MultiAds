package io.github.saifullah.nurani.ads.multi.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.compose.LocalPlatformContext
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.multi.MultiFullScreenAd
import io.github.saifullah.nurani.ads.multi.MultiInterstitialAd
import io.github.saifullah.nurani.ads.multi.MultiRewardedAd
import io.github.saifullah.nurani.ads.multi.MultiRewardedInterstitialAd
import io.github.saifullah.nurani.ads.multi.models.MultiAdContentCallback
import io.github.saifullah.nurani.ads.multi.models.MultiAdLoadCallback
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/**
 * Keeps one ad object for the lifetime of this composition. Recomposition never creates a new ad
 * or starts a new request; a changed [waterfallConfig] or callback is applied in place (a new
 * config takes effect from the next load).
 */
@Composable
private fun <T : MultiFullScreenAd> rememberMultiFullScreenAd(
    factory: (PlatformContext) -> T,
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean,
    tag: String?,
    adLogger: AdLogger?,
    initialLoad: Boolean,
    immersiveModeEnabled: Boolean,
    adLoadCallback: AdLoadCallback?,
    adContentCallback: AdContentCallback?,
    multiAdLoadCallback: MultiAdLoadCallback?,
    multiAdContentCallback: MultiAdContentCallback?,
    extra: (T) -> Unit = {},
): T {
    val context = LocalPlatformContext.current
    val ad = remember { factory(context) }

    fun apply() {
        ad.waterfallConfig = waterfallConfig
        ad.testModeEnabled = testModeEnabled
        ad.tag = tag
        ad.adLogger = adLogger
        ad.isImmersiveModeEnabled = immersiveModeEnabled
        ad.setAdLoadCallback(adLoadCallback)
        ad.setAdContentCallback(adContentCallback)
        ad.setMultiAdLoadCallback(multiAdLoadCallback)
        ad.setMultiAdContentCallback(multiAdContentCallback)
        extra(ad)
    }

    SideEffect { apply() }

    LifecycleStartEffect(ad) {
        ad.onStart()
        onStopOrDispose { ad.onStop() }
    }

    DisposableEffect(ad) {
        apply()
        if (initialLoad) ad.loadAd()
        onDispose { ad.destroy() }
    }

    return ad
}

@Composable
fun rememberMultiInterstitialAd(
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean = false,
    tag: String? = null,
    adLogger: AdLogger? = null,
    initialLoad: Boolean = true,
    immersiveModeEnabled: Boolean = true,
    adLoadCallback: AdLoadCallback? = null,
    adContentCallback: AdContentCallback? = null,
    multiAdLoadCallback: MultiAdLoadCallback? = null,
    multiAdContentCallback: MultiAdContentCallback? = null
): MultiInterstitialAd = rememberMultiFullScreenAd(
    ::MultiInterstitialAd, waterfallConfig, testModeEnabled, tag, adLogger, initialLoad,
    immersiveModeEnabled, adLoadCallback, adContentCallback, multiAdLoadCallback, multiAdContentCallback
)

@Composable
fun rememberMultiRewardedAd(
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean = false,
    tag: String? = null,
    adLogger: AdLogger? = null,
    initialLoad: Boolean = true,
    immersiveModeEnabled: Boolean = true,
    adLoadCallback: AdLoadCallback? = null,
    adContentCallback: AdContentCallback? = null,
    multiAdLoadCallback: MultiAdLoadCallback? = null,
    multiAdContentCallback: MultiAdContentCallback? = null,
    onUserRewarded: (() -> Unit)? = null
): MultiRewardedAd = rememberMultiFullScreenAd(
    ::MultiRewardedAd, waterfallConfig, testModeEnabled, tag, adLogger, initialLoad,
    immersiveModeEnabled, adLoadCallback, adContentCallback, multiAdLoadCallback, multiAdContentCallback
) { it.setOnUserRewarded(onUserRewarded) }

@Composable
fun rememberMultiRewardedInterstitialAd(
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean = false,
    tag: String? = null,
    adLogger: AdLogger? = null,
    initialLoad: Boolean = true,
    immersiveModeEnabled: Boolean = true,
    adLoadCallback: AdLoadCallback? = null,
    adContentCallback: AdContentCallback? = null,
    multiAdLoadCallback: MultiAdLoadCallback? = null,
    multiAdContentCallback: MultiAdContentCallback? = null,
    onUserRewarded: (() -> Unit)? = null
): MultiRewardedInterstitialAd = rememberMultiFullScreenAd(
    ::MultiRewardedInterstitialAd, waterfallConfig, testModeEnabled, tag, adLogger, initialLoad,
    immersiveModeEnabled, adLoadCallback, adContentCallback, multiAdLoadCallback, multiAdContentCallback
) { it.setOnUserRewarded(onUserRewarded) }
