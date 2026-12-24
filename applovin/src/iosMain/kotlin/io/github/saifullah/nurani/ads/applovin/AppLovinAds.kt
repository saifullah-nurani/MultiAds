@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.applovin

import AppLovinSDK.ALMediationProviderMAX
import AppLovinSDK.ALSdk
import AppLovinSDK.ALSdkInitializationConfiguration
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdInitResult
import io.github.saifullah.nurani.ads.core.compose.PlatformContext

actual object AppLovinAds {
    actual fun init(context: PlatformContext, androidSdkKey: String, iosSdkKey: String, testDeviceIds: List<String>, onComplete: ((AdInitResult) -> Unit)?) {
        if (iosSdkKey.isBlank()) {
            // The SDK throws an Objective-C exception here, which would take the app down.
            onComplete?.invoke(AdInitResult(false, AdError(-1, "AppLovin SDK key is blank")))
            return
        }
        hasTestDevices = testDeviceIds.isNotEmpty()
        val configuration = ALSdkInitializationConfiguration.configurationWithSdkKey(iosSdkKey) { builder ->
            builder?.mediationProvider = ALMediationProviderMAX
            builder?.testDeviceAdvertisingIdentifiers = testDeviceIds
        }
        ALSdk.shared().initializeWithConfiguration(configuration) {
            onComplete?.invoke(AdInitResult(true))
        }
    }

    actual fun isInitialized(): Boolean = ALSdk.shared().isInitialized()
}
