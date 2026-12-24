package io.github.saifullah.nurani.ads.inmobi.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.interop.UIKitView
import io.github.saifullah.nurani.ads.inmobi.InMobiBannerUIView
import io.github.saifullah.nurani.ads.core.AdFailedRetryRule
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.bannerSlot
import io.github.saifullah.nurani.ads.core.rememberBannerHeightController
import io.github.saifullah.nurani.ads.core.rememberBannerLifecycleBinding
import kotlinx.cinterop.ExperimentalForeignApi

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun InMobiBannerAd(
    properties: InMobiAdProperties,
    testModeEnabled: Boolean,
    expandWhenReady: Boolean,
    animateExpansion: Boolean,
    adSize: BannerAd<AdSize>,
    adFailedAdRetryRule: AdFailedRetryRule,
    adLogger: AdLogger?,
    adListener: BannerAdListener?
) {
    val heightController = rememberBannerHeightController(
        initialHeight = adSize.getSize().height,
        expandWhenReady = expandWhenReady,
        animateExpansion = animateExpansion
    )
    val placementId by rememberSaveable(properties.iosPlacementId) {
        mutableStateOf(properties.iosPlacementId)
    }
    val initialLoadRequested = remember { booleanArrayOf(false) }
    val lifecycleBinding = rememberBannerLifecycleBinding<InMobiBannerUIView>(
        onStart = { it.resume() },
        onStop = { it.pause() }
    )
    UIKitView(
        modifier = heightController.bannerSlot(),
        factory = {
            InMobiBannerUIView().apply {
                logger = adLogger
                this.isTestModeEnabled = testModeEnabled
                this.retryRule = adFailedAdRetryRule
                this.keepAdSlot = expandWhenReady
                setRequestTag(properties.tag)
                setPlacementId(placementId)
            }.also(lifecycleBinding::attach)
        },

        update = { view ->
            view.setBannerAd(adSize)
            view.adListener = BannerAdListener(
                onAdShowed = { adListener?.onAdShowed() },
                onAdDismissed = { adListener?.onAdDismissed() },
                onAdLoaded = {
                    adListener?.onAdLoaded()
                    heightController.onAdLoaded(view.adSize.width, view.adSize.height)
                },
                onAdClicked = { adListener?.onAdClicked() },
                onAdFailedToLoad = {
                    // Without keepAdSlot the view has just hidden itself.
                    if (!expandWhenReady) heightController.onAdHidden()
                    adListener?.onAdFailedToLoad(it)
                },
                onAdFailedToShow = { adListener?.onAdFailedToLoad(it) },
                onAdDisplayed = {
                    adListener?.onAdDisplayed()
                    heightController.onAdDisplayed()
                }
            )
            if (!initialLoadRequested[0]) {
                initialLoadRequested[0] = true
                view.loadAd()
            }
        },

        onRelease = {
            lifecycleBinding.detach(it)
            it.destroy()
        }
    )
}
