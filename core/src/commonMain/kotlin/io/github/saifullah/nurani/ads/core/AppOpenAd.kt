package io.github.saifullah.nurani.ads.core

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import io.github.saifullah.nurani.ads.core.utils.isInFront
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** How long a loaded app open ad stays usable. Google allows 4 hours; this leaves 5 minutes spare. */
const val APP_OPEN_AD_LIFETIME_MILLIS: Long = 235 * 60_000L

/**
 * Interface representing an App Open Ad.
 * Extends [AdState] and provides methods for displaying the ad.
 */
interface AppOpenAd : AdState {
    fun onStart()

    fun onStop()

    fun onDestroy()

    /**
     * Shows the App Open Ad using the given platform activity.
     */
    fun showAd(activity: PlatformActivity)

    /**
     * Attempts to show the ad if it is loaded.
     * Returns true if the ad was shown successfully, false otherwise.
     */
    fun tryShowAd(): Boolean
}

/**
 * For the loading screen of a cold start: waits up to [timeoutMillis] for the ad, shows it and
 * returns once it is closed. Returns at once when the ad fails to load, so the app never hangs.
 *
 * Call it from the main thread, before the user sees any content. True if an ad was shown.
 */
suspend fun AppOpenAd.showWhenReady(activity: PlatformActivity, timeoutMillis: Long = 5_000L): Boolean =
    showWhenReady(FullScreenAds.tracker, timeoutMillis, activity::isInFront) { showAd(activity) }

internal suspend fun AppOpenAd.showWhenReady(
    ads: FullScreenTracker,
    timeoutMillis: Long,
    isInFront: () -> Boolean,
    show: () -> Unit,
): Boolean {
    val shown = ads.shownCount
    loadAd()
    withTimeoutOrNull(timeoutMillis) {
        while (!isAdAvailable && isAdLoading) delay(POLL_MILLIS)
    }
    if (isAdAvailable && !ads.isShowing) {
        val ended = ads.endedCount
        show()
        // Some SDKs open their screen a moment later, and a broken ad may never answer.
        withTimeoutOrNull(OPEN_TIMEOUT_MILLIS) {
            while (!ads.isShowing && ads.endedCount == ended) delay(POLL_MILLIS)
        }
    }
    // The SDK reports the close. Should it ever miss that, the loading screen is back in front.
    var inFrontMillis = 0L
    while (ads.isShowing && inFrontMillis < LOST_AD_MILLIS) {
        delay(POLL_MILLIS)
        inFrontMillis = if (isInFront()) inFrontMillis + POLL_MILLIS else 0L
    }
    return ads.shownCount > shown
}

private const val POLL_MILLIS = 50L
private const val LOST_AD_MILLIS = 2_000L
private const val OPEN_TIMEOUT_MILLIS = 3_000L
