package io.github.saifullah.nurani.ads.admob

import io.github.saifullah.nurani.ads.core.AdInitResult
import io.github.saifullah.nurani.ads.core.compose.PlatformContext

expect object AdmobAds {
    /** Starts the SDK in the background and returns at once. Ads requested meanwhile wait for it. */
    fun init(context: PlatformContext)

    /** [onComplete] runs on the main thread once the SDK is up. Put your own calls to it there. */
    fun init(context: PlatformContext, onComplete: ((AdInitResult) -> Unit)?)

    /** True from [init] until the SDK can take requests. */
    fun isStarting(): Boolean
}
