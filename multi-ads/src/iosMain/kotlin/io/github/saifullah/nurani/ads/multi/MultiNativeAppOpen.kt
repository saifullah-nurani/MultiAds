package io.github.saifullah.nurani.ads.multi

import io.github.saifullah.nurani.ads.core.AdLogger

import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.IosAppOpenAutoShowBuilder
import io.github.saifullah.nurani.ads.core.IosAppOpenAutoShowHandle
import io.github.saifullah.nurani.ads.core.bindToIosAppOpenAutoShow
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

class MultiNativeAppOpenHandle internal constructor(
    val ad: MultiAppOpenAd,
    private val lifecycleHandle: IosAppOpenAutoShowHandle
) {
    fun notifyViewWillAppear(viewController: platform.UIKit.UIViewController) {
        lifecycleHandle.notifyViewWillAppear(viewController)
    }

    fun notifyViewDidAppear(viewController: platform.UIKit.UIViewController) {
        lifecycleHandle.notifyViewDidAppear(viewController)
    }

    fun dispose() {
        lifecycleHandle.dispose()
    }
}

object MultiNativeAppOpen {
    /**
     * Registers an app open ad that shows when the app comes back to the foreground. Call it once
     * and keep the handle, for example in the app delegate.
     * Retry and reload follow [WaterfallConfig.retry] and [WaterfallConfig.autoReload].
     */
    fun register(
        waterfallConfig: WaterfallConfig,
        initialLoad: Boolean = true,
        immersiveModeEnabled: Boolean = true,
        testModeEnabled: Boolean = false,
        tag: String? = null,
        adLogger: AdLogger? = null,
        adLoadCallback: AdLoadCallback? = null,
        adContentCallback: AdContentCallback? = null,
        configure: IosAppOpenAutoShowBuilder.() -> Unit = { appDidBecomeActive() }
    ): MultiNativeAppOpenHandle {
        val ad = MultiAppOpenAd(object : PlatformContext() {}).apply {
            this.waterfallConfig = waterfallConfig
            this.testModeEnabled = testModeEnabled
            this.isImmersiveModeEnabled = immersiveModeEnabled
            this.tag = tag
            this.adLogger = adLogger
            setAdLoadCallback(adLoadCallback)
            setAdContentCallback(adContentCallback)
        }
        val handle = ad.bindToIosAppOpenAutoShow(initialLoad) {
            this.adLogger = adLogger
            configure()
        }
        return MultiNativeAppOpenHandle(ad, handle)
    }
}
