package io.github.saifullah.nurani.ads.multi

import android.app.Application
import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.AndroidAppOpenAutoShowBuilder
import io.github.saifullah.nurani.ads.core.bindToAndroidAppOpenAutoShow
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

object MultiNativeAppOpen {
    /**
     * Registers an app open ad that shows when the app comes back to the foreground. Call it once,
     * from `Application.onCreate` or after the user gave consent.
     * Retry and reload follow [WaterfallConfig.retry] and [WaterfallConfig.autoReload].
     */
    @JvmStatic
    fun register(
        application: Application,
        waterfallConfig: WaterfallConfig,
        initialLoad: Boolean = true,
        immersiveModeEnabled: Boolean = true,
        testModeEnabled: Boolean = false,
        tag: String? = null,
        adLogger: AdLogger? = null,
        adLoadCallback: AdLoadCallback? = null,
        adContentCallback: AdContentCallback? = null,
        configure: AndroidAppOpenAutoShowBuilder.() -> Unit = { anyActivity() }
    ): MultiAppOpenAd {
        val ad = MultiAppOpenAd(application).apply {
            this.waterfallConfig = waterfallConfig
            this.testModeEnabled = testModeEnabled
            this.isImmersiveModeEnabled = immersiveModeEnabled
            this.tag = tag
            this.adLogger = adLogger
            setAdLoadCallback(adLoadCallback)
            setAdContentCallback(adContentCallback)
        }
        return ad.bindToAndroidAppOpenAutoShow(application, initialLoad) {
            this.adLogger = adLogger
            configure()
        }
    }
}
