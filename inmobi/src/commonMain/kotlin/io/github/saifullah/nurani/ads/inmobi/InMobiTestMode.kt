package io.github.saifullah.nurani.ads.inmobi

import io.github.saifullah.nurani.ads.core.TestModeNote

/** InMobi only has a switch in its dashboard, so the ad keeps its own placement in test mode. */
fun noteInMobiTestMode() =
    TestModeNote.show("InMobi", "Turn on test mode for the placement in the InMobi dashboard.")
