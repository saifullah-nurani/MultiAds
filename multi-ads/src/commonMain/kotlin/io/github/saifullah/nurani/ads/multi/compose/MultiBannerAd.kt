package io.github.saifullah.nurani.ads.multi.compose

import androidx.compose.runtime.Composable
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.MultiBannerAdConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/**
 * A waterfall banner. The banner is kept for the screen (navigation entry / activity), so
 * recomposition, scrolling it off and back on, or returning to the screen shows the same banner
 * without a new request. Give a stable [key] when the same call site shows different banners
 * (otherwise the composition position is the key).
 */
@Composable
expect fun MultiBannerAd(
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean = false,
    expandWhenReady: Boolean = false,
    animateExpansion: Boolean = true,
    adSize: BannerAd<AdSize> = BannerAd.Fixed(AdSize.BANNER),
    adLogger: AdLogger? = null,
    adListener: MultiAdListener? = null,
    tag: String? = null,
    key: Any? = null
)

@Composable
expect fun MultiBannerAd(
    waterfallConfig: WaterfallConfig,
    config: MultiBannerAdConfig,
    adListener: MultiAdListener? = null,
    key: Any? = null
)
