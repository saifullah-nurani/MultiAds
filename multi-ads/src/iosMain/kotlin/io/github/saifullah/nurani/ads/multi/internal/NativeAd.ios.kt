@file:OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)

package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.github.saifullah.nurani.ads.admob.AdmobNativeAd
import io.github.saifullah.nurani.ads.applovin.AppLovinNativeAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.IosNativeAd
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.inmobi.InMobiNativeAd
import io.github.saifullah.nurani.ads.man.META_TEST_IMAGE
import io.github.saifullah.nurani.ads.man.MetaNativeAd
import io.github.saifullah.nurani.ads.man.metaPlacement
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig
import io.github.saifullah.nurani.ads.pangle.PangleNativeAd
import io.github.saifullah.nurani.ads.pangle.PangleTestIds
import io.github.saifullah.nurani.ads.pangle.pangleAdUnit
import io.github.saifullah.nurani.ads.vungle.VungleNativeAd
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth

private class IosNativeHandle(val ad: IosNativeAd) : NativeAdHandle {
    override fun load(listener: BannerAdListener) = ad.load(listener)
    override fun destroy() = ad.destroy()
}

internal actual fun createNativeAd(
    context: PlatformContext,
    network: AdNetworkConfig,
    config: MultiNativeAdConfig,
): NativeAdHandle? {
    val id = network.adUnitId
    val ad = when (network.network) {
        AdNetwork.ADMOB -> AdmobNativeAd(if (config.testModeEnabled) AdmobNativeAd.TEST_AD_UNIT_ID else id)
        AdNetwork.META -> MetaNativeAd(metaPlacement(id, META_TEST_IMAGE, config.testModeEnabled), config.style.template)
        AdNetwork.APPLOVIN -> AppLovinNativeAd(id)
        AdNetwork.PANGLE -> PangleNativeAd(pangleAdUnit(id, PangleTestIds.NATIVE, config.testModeEnabled))
        AdNetwork.INMOBI -> InMobiNativeAd(id.toLongOrNull() ?: return null)
        AdNetwork.VUNGLE -> VungleNativeAd(id)
    }
    return IosNativeHandle(ad)
}

@Composable
internal actual fun RenderNativeAd(handle: NativeAdHandle, style: NativeAdStyle, modifier: Modifier) {
    val ad = (handle as? IosNativeHandle)?.ad ?: return
    val card = remember(ad, style) { ad.cardFor(style) } ?: return
    UIKitView(
        factory = { UIView(frame = CGRectZero.readValue()) },
        modifier = modifier
            // Compose draws around the ad, so the card's round corners have to be cut here too.
            .clip(RoundedCornerShape(style.cornerRadiusDp.dp))
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = card.heightFor(width.toDp().value.toDouble()).dp.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(width, height.coerceIn(constraints.minHeight, constraints.maxHeight)),
                )
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        // The ad's view outlives this node, so scrolling back can put it in a new container.
        update = { container -> if (card.root.superview != container) container.show(card.root) },
        onRelease = { container -> container.show(null) },
        properties = UIKitInteropProperties(
            // Lets VoiceOver read the ad; Compose leaves UIKit content out by default.
            isNativeAccessibilityEnabled = true,
            // Only an overlay lets the app show through a see-through card.
            placedAsOverlay = style.backgroundColor.alpha < 1f,
        ),
    )
}

private fun UIView.show(child: UIView?) {
    subviews.forEach { (it as UIView).removeFromSuperview() }
    if (child == null) return
    child.setFrame(bounds)
    child.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    addSubview(child)
}
