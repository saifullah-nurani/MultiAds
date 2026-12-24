package io.github.saifullah.nurani.ads.multi.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import io.github.saifullah.nurani.ads.core.compose.LocalPlatformContext
import io.github.saifullah.nurani.ads.multi.internal.NativeController
import io.github.saifullah.nurani.ads.multi.internal.RenderNativeAd
import io.github.saifullah.nurani.ads.multi.internal.createNativeAd
import io.github.saifullah.nurani.ads.multi.internal.nativeAdWidth
import io.github.saifullah.nurani.ads.multi.internal.rememberRetainedBanner
import io.github.saifullah.nurani.ads.multi.internal.rememberRetainedBanners
import io.github.saifullah.nurani.ads.multi.internal.resolved
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig

// Native controllers share the screen's retained pool with banners; a distinct key type keeps the
// two from ever handing one the other's object.
private data class NativeStoreKey(val key: Any)

/**
 * A native ad filled from a waterfall of networks and drawn with one of the built-in templates.
 *
 * The loaded ad is kept for the screen, so recomposition or scrolling it off and back on reuses it
 * without a new request. Nothing is drawn until an ad loads. Give a stable [key] when the same call
 * site shows different native ads (otherwise the composition position is the key).
 */
@Composable
fun MultiNativeAd(
    waterfallConfig: WaterfallConfig,
    config: MultiNativeAdConfig = multiNativeAdConfig(),
    modifier: Modifier = Modifier,
    adListener: MultiAdListener? = null,
    key: Any? = null,
) {
    val context = LocalPlatformContext.current
    val pool = rememberRetainedBanners()
    val storeKey = NativeStoreKey(key ?: currentCompositeKeyHash)
    val controller = rememberRetainedBanner(
        banners = pool,
        key = storeKey,
        host = context,
        create = { NativeController { network, settings -> createNativeAd(context, network, settings) } },
        destroy = { it.destroy() },
    )

    fun applyConfig() {
        controller.waterfallConfig = waterfallConfig
        controller.config = config
        controller.adListener = adListener
    }

    // Settings and callbacks follow recomposition; a request never does.
    SideEffect { applyConfig() }

    DisposableEffect(controller) {
        applyConfig()
        // Once per node: no-op when an ad is shown, loading or waiting to retry.
        controller.load()
        onDispose { }
    }

    LifecycleStartEffect(controller) {
        controller.setStarted(true)
        onStopOrDispose { controller.setStarted(false) }
    }

    val handle = controller.loadedHandle
    if (handle != null) {
        val systemDark = isSystemInDarkTheme()
        val style = remember(config.style, systemDark) { config.style.resolved(systemDark) }
        RenderNativeAd(handle, style, modifier.nativeAdWidth())
    }
}

/**
 * [MultiNativeAd] with a chosen [template] and the common settings inline, for when you do not need
 * a full [MultiNativeAdConfig].
 */
@Composable
fun MultiNativeAd(
    waterfallConfig: WaterfallConfig,
    template: NativeAdTemplate,
    modifier: Modifier = Modifier,
    testModeEnabled: Boolean = false,
    adLogger: AdLogger? = null,
    tag: String? = null,
    adListener: MultiAdListener? = null,
    key: Any? = null,
) {
    MultiNativeAd(
        waterfallConfig = waterfallConfig,
        config = multiNativeAdConfig {
            this.style = NativeAdStyle(template = template)
            this.testModeEnabled = testModeEnabled
            this.adLogger = adLogger
            this.tag = tag
        },
        modifier = modifier,
        adListener = adListener,
        key = key,
    )
}
