package io.github.saifullah.nurani.ads.pangle

import io.github.saifullah.nurani.ads.core.TestModeNote

/** Pangle's public demo ids. The ads only load when the SDK was started with [APP]. */
object PangleTestIds {
    const val APP: String = "8025677"
    const val BANNER: String = "980099802"
    const val BANNER_300X250: String = "980088196"
    const val INTERSTITIAL: String = "980088188"
    const val REWARDED: String = "980088192"
    const val NATIVE: String = "980088216"
    const val APP_OPEN: String = "890000078"
}

internal var startedWithTestApp = false

/** The [demo] id in test mode, if Pangle runs with its demo app. With your own app that id would fail. */
fun pangleAdUnit(id: String?, demo: String, testMode: Boolean): String {
    if (testMode && startedWithTestApp) return demo
    if (testMode) TestModeNote.show("Pangle", "Start it with PangleTestIds.APP, or add your device in the Pangle dashboard.")
    return requireNotNull(id?.takeIf { it.isNotEmpty() }) { "adUnitId must be set." }
}
