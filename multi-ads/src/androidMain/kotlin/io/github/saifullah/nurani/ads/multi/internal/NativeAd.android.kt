package io.github.saifullah.nurani.ads.multi.internal

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import io.github.saifullah.nurani.ads.man.META_TEST_IMAGE
import io.github.saifullah.nurani.ads.man.metaPlacement
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig
import io.github.saifullah.nurani.ads.pangle.PangleTestIds
import io.github.saifullah.nurani.ads.pangle.pangleAdUnit

private const val ADMOB_TEST_NATIVE = "ca-app-pub-3940256099942544/2247696110"

internal actual fun createNativeAd(
    context: PlatformContext,
    network: AdNetworkConfig,
    config: MultiNativeAdConfig,
): NativeAdHandle? {
    val id = network.adUnitId
    if (config.testModeEnabled) noteTestMode(network.network)
    return when (network.network) {
        AdNetwork.ADMOB -> AdmobNativeAd(context, if (config.testModeEnabled) ADMOB_TEST_NATIVE else id)
        AdNetwork.META -> MetaNativeAd(context, metaPlacement(id, META_TEST_IMAGE, config.testModeEnabled), config.style.template)
        AdNetwork.APPLOVIN -> AppLovinNativeAd(context, id)
        AdNetwork.PANGLE -> PangleNativeAd(context, pangleAdUnit(id, PangleTestIds.NATIVE, config.testModeEnabled))
        AdNetwork.INMOBI -> id.toLongOrNull()?.let { InMobiNativeAd(context, it) }
        AdNetwork.VUNGLE -> VungleNativeAd(context, id)
    }
}

@Composable
internal actual fun RenderNativeAd(handle: NativeAdHandle, style: NativeAdStyle, modifier: Modifier) {
    val ad = handle as? AndroidNativeAd ?: return
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = modifier,
        // The ad's view outlives this node, so scrolling back can put it in a new container.
        onRelease = { it.removeAllViews() },
        update = { container ->
            val view = ad.viewFor(style)
            if (view == null || view.parent !== container) {
                container.removeAllViews()
                if (view != null) container.addView(view.detached(), FrameLayout.LayoutParams(MATCH, WRAP))
            }
        },
    )
}

/** A network's ad together with the card that shows it. Main thread only. */
internal abstract class AndroidNativeAd(protected val context: Context) : NativeAdHandle {
    private var shownStyle: NativeAdStyle? = null
    private var card: NativeAdCard? = null
    private var view: View? = null
    private var isDestroyed = false

    /** Fills [card] with the loaded ad, registers it with the SDK and returns the view to show. */
    protected abstract fun bind(card: NativeAdCard, style: NativeAdStyle): View?

    /** Takes the SDK off the current card, before a new one replaces it or the ad goes away. */
    protected open fun unbind() {}

    protected abstract fun release()

    /** The ad's view. Colours are repainted in place; only another layout binds the ad again. */
    fun viewFor(style: NativeAdStyle): View? {
        if (isDestroyed || shownStyle == style) return view
        if (shownStyle?.hasSameLayout(style) != true) {
            if (card != null) unbind()
            val next = NativeAdCard(context, style)
            view = bind(next, style)
            card = next
        }
        card?.paint(style)
        shownStyle = style
        return view
    }

    /** Moves an SDK callback to the main thread. After [destroy] only [late] runs, to free the ad. */
    protected fun deliver(late: () -> Unit = {}, block: () -> Unit) =
        postToMainThread { if (isDestroyed) late() else block() }

    final override fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        if (card != null) unbind()
        release()
        card = null
        view = null
    }
}
