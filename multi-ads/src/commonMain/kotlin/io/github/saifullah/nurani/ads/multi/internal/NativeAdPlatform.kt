package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig

/** One network's native ad. [destroy] frees the SDK ad, also when it arrives later. */
internal interface NativeAdHandle {
    fun load(listener: BannerAdListener)
    fun destroy()
}

/** The native ad object for [network], or `null` when its id is not one the SDK accepts. */
internal expect fun createNativeAd(
    context: PlatformContext,
    network: AdNetworkConfig,
    config: MultiNativeAdConfig,
): NativeAdHandle?

/** Shows a loaded [handle]. The same views come back when the ad scrolls off screen and returns. */
@Composable
internal expect fun RenderNativeAd(
    handle: NativeAdHandle,
    style: NativeAdStyle,
    modifier: Modifier,
)
