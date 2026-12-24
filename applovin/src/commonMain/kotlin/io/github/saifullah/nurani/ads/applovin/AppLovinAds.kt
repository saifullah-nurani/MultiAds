package io.github.saifullah.nurani.ads.applovin

import io.github.saifullah.nurani.ads.core.AdInitResult
import io.github.saifullah.nurani.ads.core.compose.PlatformContext

expect object AppLovinAds {
    /**
     * [testDeviceIds] are the advertising ids of your test phones (GAID or IDFA). They get test ads for
     * your own ad units; AppLovin has no public test ids.
     */
    fun init(
        context: PlatformContext,
        androidSdkKey: String,
        iosSdkKey: String,
        testDeviceIds: List<String> = emptyList(),
        onComplete: ((AdInitResult) -> Unit)? = null
    )
    fun isInitialized(): Boolean
}
