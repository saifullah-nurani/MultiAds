package io.github.saifullah.nurani.ads.core

import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** A network's native ad together with the card that shows it. Main thread only. */
abstract class IosNativeAd {
    private var shownStyle: NativeAdStyle? = null
    private var card: NativeAdCard? = null
    private var isDestroyed = false

    /** Starts the request. [listener] is called on the main thread, and never after [destroy]. */
    abstract fun load(listener: BannerAdListener)

    /** Returns a new card, filled with the loaded ad and registered with the SDK. */
    protected abstract fun bind(style: NativeAdStyle): NativeAdCard?

    /** Takes the SDK off the current card, before a new one replaces it or the ad goes away. */
    protected open fun unbind() {}

    protected abstract fun release()

    /** The ad's card. Colours are repainted in place; only another layout binds the ad again. */
    fun cardFor(style: NativeAdStyle): NativeAdCard? {
        if (isDestroyed || shownStyle == style) return card
        if (shownStyle?.hasSameLayout(style) != true) {
            if (card != null) unbind()
            card = bind(style)
        }
        card?.paint(style)
        shownStyle = style
        return card
    }

    /** Moves an SDK callback to the main thread. After [destroy] only [late] runs, to free the ad. */
    protected fun deliver(late: () -> Unit = {}, block: () -> Unit) {
        dispatch_async(dispatch_get_main_queue()) { if (isDestroyed) late() else block() }
    }

    fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        if (card != null) unbind()
        card?.root?.removeFromSuperview()
        card = null
        release()
    }
}
