package io.github.saifullah.nurani.ads.vungle

import io.github.saifullah.nurani.ads.core.TestModeNote

/** Vungle only has a switch in its dashboard, so the ad keeps its own placement in test mode. */
fun noteVungleTestMode() =
    TestModeNote.show("Vungle", "Turn on test mode for the app or your device in the Vungle dashboard.")
