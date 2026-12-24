package io.github.saifullah.nurani.ads.multi

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig

actual object PlatformAdLifecycleHelper {
    private var autoShow: MultiNativeAppOpenHandle? = null

    actual fun startAutoShow(activity: PlatformActivity?, waterfall: WaterfallConfig, onLog: (String) -> Unit) {
        stopAutoShow()
        autoShow = MultiNativeAppOpen.register(
            waterfallConfig = waterfall,
            adLoadCallback = autoShowLoadCallback(onLog),
            adContentCallback = autoShowContentCallback(onLog),
        )
    }

    actual fun stopAutoShow() {
        autoShow?.dispose()
        autoShow = null
    }
}
