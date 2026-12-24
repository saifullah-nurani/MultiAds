package io.github.saifullah.nurani.ads.core

import io.github.saifullah.nurani.ads.core.utils.elapsedMillis
import kotlin.concurrent.Volatile
import kotlin.time.Duration

/** The full-screen ads of this library, whichever network or format they come from. */
object FullScreenAds {
    internal val tracker = FullScreenTracker()

    /** True while one of them covers the app. */
    val isShowing: Boolean get() = tracker.isShowing

    /** True while one of them covers the app, and for [pause] after it closed. */
    fun isBusy(pause: Duration): Boolean = tracker.isBusy(pause)
}

/** An ad still "open" after this long was closed without the SDK telling us. */
internal const val LONGEST_AD_MILLIS = 10 * 60_000L

/** Fed by every full-screen [AdStateManager]; SDKs may call it from any thread. */
internal class FullScreenTracker(private val now: () -> Long = ::elapsedMillis) {
    // Only the ad on screen can end itself, so a late callback of an older ad changes nothing.
    @Volatile
    private var onScreen: Any? = null

    @Volatile
    private var shownAt = 0L

    @Volatile
    private var closedAt: Long? = null

    /** Ads shown since the process started. */
    @Volatile
    var shownCount = 0
        private set

    /** Ads that closed or could not be shown since the process started. */
    @Volatile
    var endedCount = 0
        private set

    val isShowing: Boolean get() = onScreen != null && now() - shownAt < LONGEST_AD_MILLIS

    fun isBusy(pause: Duration): Boolean {
        if (isShowing) return true
        val closed = closedAt ?: return false
        return now() - closed < pause.inWholeMilliseconds
    }

    fun shown(ad: Any) {
        if (onScreen === ad && isShowing) return
        shownAt = now()
        onScreen = ad
        shownCount++
    }

    fun ended(ad: Any) {
        endedCount++
        if (onScreen !== ad) return
        closedAt = now()
        onScreen = null
    }
}
