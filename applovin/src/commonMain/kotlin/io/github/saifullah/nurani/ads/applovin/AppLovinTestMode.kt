package io.github.saifullah.nurani.ads.applovin

import io.github.saifullah.nurani.ads.core.TestModeNote

internal var hasTestDevices = false

/** AppLovin serves test ads per device, for your own ad units, so the ad keeps its id in test mode. */
fun noteAppLovinTestMode() {
    if (!hasTestDevices) {
        TestModeNote.show("AppLovin", "Pass this device's advertising id as testDeviceIds to AppLovinAds.init.")
    }
}
