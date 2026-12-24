package io.github.saifullah.nurani.ads.multi

import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.AdLoadCallback
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

/** Turns app open auto show on and off. A real app registers once when it starts. */
expect object PlatformAdLifecycleHelper {
    fun startAutoShow(activity: PlatformActivity?, waterfall: WaterfallConfig, onLog: (String) -> Unit)
    fun stopAutoShow()
}

internal fun autoShowLoadCallback(onLog: (String) -> Unit) = AdLoadCallback(
    onAdLoaded = { onLog("Ready. Leave the app and come back.") },
    onAdFailedToLoad = { onLog("Failed to load: ${it?.message}") },
)

internal fun autoShowContentCallback(onLog: (String) -> Unit) = AdContentCallback(
    onAdShowed = { onLog("Showed") },
    onAdDismissed = { onLog("Closed") },
    onAdFailedToShow = { onLog("Failed to show: ${it?.message}") },
)
