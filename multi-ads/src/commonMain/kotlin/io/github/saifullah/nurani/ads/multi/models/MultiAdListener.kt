package io.github.saifullah.nurani.ads.multi.models

import androidx.compose.runtime.Stable
import io.github.saifullah.nurani.ads.core.AdError

@Stable
interface MultiAdListener {
    fun onAdLoaded(network: AdNetworkConfig) {}
    fun onAdFailedToLoad(network: AdNetworkConfig, error: AdError?) {}
    fun onAdFailedToShow(network: AdNetworkConfig, error: AdError?) {}
    fun onAdShowed(network: AdNetworkConfig) {}
    fun onAdDisplayed(network: AdNetworkConfig) {}
    fun onAdDismissed(network: AdNetworkConfig) {}
    fun onAdClicked(network: AdNetworkConfig) {}
}
