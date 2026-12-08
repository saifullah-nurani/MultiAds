package io.github.saifullah.nurani.ads.multi.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.rememberBannerHeightController
import io.github.saifullah.nurani.ads.multi.MultiBannerUIView
import io.github.saifullah.nurani.ads.multi.internal.rememberRetainedBanner
import io.github.saifullah.nurani.ads.multi.internal.rememberRetainedBanners
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.MultiBannerAdConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.multiBannerAdConfig
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth

@Composable
actual fun MultiBannerAd(
    waterfallConfig: WaterfallConfig,
    testModeEnabled: Boolean,
    expandWhenReady: Boolean,
    animateExpansion: Boolean,
    adSize: BannerAd<AdSize>,
    adLogger: AdLogger?,
    adListener: MultiAdListener?,
    tag: String?,
    key: Any?
) {
    MultiBannerAd(
        waterfallConfig = waterfallConfig,
        config = multiBannerAdConfig {
            this.testModeEnabled = testModeEnabled
            this.expandWhenReady = expandWhenReady
            this.animateExpansion = animateExpansion
            this.adSize = adSize
            this.adLogger = adLogger
            this.tag = tag
        },
        adListener = adListener,
        key = key
    )
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun MultiBannerAd(
    waterfallConfig: WaterfallConfig,
    config: MultiBannerAdConfig,
    adListener: MultiAdListener?,
    key: Any?
) {
    val banners = rememberRetainedBanners()
    val positionKey = currentCompositeKeyHash
    val storeKey = key ?: positionKey
    val view = rememberRetainedBanner(banners, storeKey, host = null, create = { MultiBannerUIView() }, destroy = { it.destroy() })

    val heightDp = config.adSize.getSize().height
    val heightController = rememberBannerHeightController(
        initialHeight = heightDp,
        expandWhenReady = config.expandWhenReady,
        animateExpansion = config.animateExpansion
    )

    val bannerListener = remember(config, heightController) {
        BannerAdListener(
            onAdShowed = { config.adListener?.onAdShowed() },
            onAdDismissed = { config.adListener?.onAdDismissed() },
            onAdLoaded = {
                heightController.onAdLoaded(heightDp)
                config.adListener?.onAdLoaded()
            },
            onAdClicked = { config.adListener?.onAdClicked() },
            onAdFailedToLoad = { config.adListener?.onAdFailedToLoad(it) },
            onAdFailedToShow = { config.adListener?.onAdFailedToShow(it) },
            onAdDisplayed = {
                heightController.onAdDisplayed()
                config.adListener?.onAdDisplayed()
            }
        )
    }

    fun applyConfig() {
        view.setWaterfallConfig(waterfallConfig)
        view.setTestModeEnabled(config.testModeEnabled)
        view.setAdLogger(config.adLogger)
        view.setRequestTag(config.tag)
        view.setBannerAd(config.adSize)
        view.setAdListener(bannerListener)
        view.setMultiAdListener(adListener)
    }

    // Settings and listeners follow recomposition; a request never does.
    SideEffect { applyConfig() }

    DisposableEffect(view) {
        applyConfig()
        // A retained banner may already be loaded; its load callback will not fire again.
        if (view.isAdAvailable) heightController.onAdLoaded(heightDp)
        // Once per node: no-op when a banner is shown, loading or waiting to retry.
        view.loadAd()
        onDispose { }
    }

    LifecycleStartEffect(view) {
        view.resume()
        onStopOrDispose { view.pause() }
    }

    val modifier = if (heightDp > 0) {
        Modifier.fillMaxWidth().height(heightController.animatedHeight())
    } else {
        Modifier.fillMaxWidth()
    }

    UIKitView(
        modifier = modifier,
        factory = {
            // A container per node: the retained banner moves between containers, and a late
            // release of an old node can only detach the banner from its own container.
            UIView(frame = CGRectZero.readValue()).also { it.adopt(view) }
        },
        update = { container -> if (view.superview != container) container.adopt(view) },
        onRelease = { container ->
            if (view.superview == container) view.removeFromSuperview()
        }
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun UIView.adopt(view: MultiBannerUIView) {
    view.removeFromSuperview()
    view.setFrame(bounds)
    view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    addSubview(view)
}
