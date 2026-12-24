package io.github.saifullah.nurani.ads.multi.models

import androidx.compose.runtime.Immutable
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.NativeAdStyle

/** Settings for a waterfall native ad, separate from the [WaterfallConfig] that picks the network. */
@Immutable
data class MultiNativeAdConfig internal constructor(
    val style: NativeAdStyle,
    val testModeEnabled: Boolean,
    val adLogger: AdLogger?,
    val tag: String?,
)

@DslMarker
annotation class MultiNativeAdDsl

@MultiNativeAdDsl
class MultiNativeAdConfigBuilder internal constructor() {
    var style: NativeAdStyle = NativeAdStyle()

    /** AdMob and Meta serve test ads. Other networks turn test ads on in their own dashboard. */
    var testModeEnabled: Boolean = false
    var adLogger: AdLogger? = null
    var tag: String? = null

    internal fun build(): MultiNativeAdConfig = MultiNativeAdConfig(
        style = style,
        testModeEnabled = testModeEnabled,
        adLogger = adLogger,
        tag = tag,
    )
}

fun multiNativeAdConfig(block: MultiNativeAdConfigBuilder.() -> Unit = {}): MultiNativeAdConfig =
    MultiNativeAdConfigBuilder().apply(block).build()
