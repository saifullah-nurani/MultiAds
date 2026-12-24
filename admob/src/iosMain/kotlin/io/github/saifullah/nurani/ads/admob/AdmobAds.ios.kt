package io.github.saifullah.nurani.ads.admob

import io.github.saifullah.nurani.ads.core.AdInitResult
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import GoogleMobileAds.GADMobileAds
import kotlinx.cinterop.ExperimentalForeignApi
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual object AdmobAds {
    actual fun init(context: PlatformContext) = init(context, null)

    @OptIn(ExperimentalForeignApi::class)
    actual fun init(context: PlatformContext, onComplete: ((AdInitResult) -> Unit)?) {
        GADMobileAds.sharedInstance().startWithCompletionHandler { _ ->
            dispatch_async(dispatch_get_main_queue()) { onComplete?.invoke(AdInitResult(success = true)) }
        }
    }

    // Requests never block here, so nothing has to wait.
    actual fun isStarting(): Boolean = false
}
