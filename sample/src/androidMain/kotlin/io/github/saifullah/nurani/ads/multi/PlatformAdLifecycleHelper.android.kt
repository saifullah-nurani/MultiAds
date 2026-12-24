package io.github.saifullah.nurani.ads.multi

import io.github.saifullah.nurani.ads.core.AppOpenAdLifecycleManager
import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

actual object PlatformAdLifecycleHelper {
    actual fun startAutoShow(activity: PlatformActivity?, waterfall: WaterfallConfig, onLog: (String) -> Unit) {
        val application = activity?.application ?: return
        stopAutoShow()
        MultiNativeAppOpen.register(
            application = application,
            waterfallConfig = waterfall,
            adLoadCallback = autoShowLoadCallback(onLog),
            adContentCallback = autoShowContentCallback(onLog),
        )
    }

    actual fun stopAutoShow() = AppOpenAdLifecycleManager.dispose()
}
