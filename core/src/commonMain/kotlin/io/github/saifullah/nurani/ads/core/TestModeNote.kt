package io.github.saifullah.nurani.ads.core

/**
 * For the network modules. Some networks have no test ads that work in every app, so there
 * [AdConfig.isTestModeEnabled] can't switch them on. This says so once per network, because clicking
 * your own live ads can get an ad account closed.
 */
object TestModeNote {
    private val shown = mutableSetOf<String>()

    fun show(network: String, howTo: String) {
        if (shown.add(network)) AdLog(network).e("test mode alone gives no test ads here. $howTo")
    }
}
