package io.github.saifullah.nurani.ads.core

import io.github.saifullah.nurani.ads.core.utils.elapsedMillis
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Auto show options that are the same on Android and iOS. */
abstract class AppOpenAutoShowBuilder internal constructor() {
    /** Coming back sooner than this shows no ad. */
    var minTimeAway: Duration = Duration.ZERO

    /** Least time since the last full-screen ad of this library closed. */
    var minTimeBetweenAds: Duration = 2.seconds

    /** Gets one line each time auto show decides against showing an ad. */
    var adLogger: AdLogger? = null
}

/**
 * Decides when an app open ad shows: once each time the app comes to the foreground, on the first
 * screen that matches a rule. The platform side reports the lifecycle and the matching screens.
 * Main thread only.
 */
internal class AppOpenAutoShow(
    val ad: AppOpenAd,
    private val options: AppOpenAutoShowBuilder,
    private val ads: FullScreenTracker = FullScreenAds.tracker,
    private val now: () -> Long = ::elapsedMillis,
) {
    private val log = AdLog("AppOpenAutoShow", options.adLogger)
    private var cameBackAt = 0L
    private var leftAt: Long? = null
    private var leftFromAd = false
    private var shownBefore = 0
    private var blockedBy: String? = null
    private var loadOnForeground = false

    /** The app came to the foreground and no screen has matched yet. */
    var isWaiting = false
        private set

    /** Loads the first ad. A process started for a push or a job waits until the app is opened. */
    fun loadFirstAd(isAppOpen: Boolean) {
        if (isAppOpen) ad.loadAd() else loadOnForeground = true
    }

    fun onForeground() {
        val time = now()
        val left = leftAt
        cameBackAt = time
        shownBefore = ads.shownCount
        blockedBy = when {
            leftFromAd || ads.isShowing -> AD_OPEN
            left != null && time - left < options.minTimeAway.inWholeMilliseconds ->
                "the app was away for less than ${options.minTimeAway}"
            else -> null
        }
        isWaiting = true
        ad.onStart()
        if (loadOnForeground) {
            loadOnForeground = false
            ad.loadAd()
        }
    }

    fun onBackground() {
        isWaiting = false
        leftAt = now()
        leftFromAd = ads.isShowing
        ad.onStop()
    }

    /** An ad covers the app, also one from outside this library: no app open ad this time. */
    fun onAdScreen() {
        blockedBy = AD_OPEN
    }

    /** A screen matches a rule: [show] the ad, or load one for the next time. */
    fun onMatch(show: () -> Unit) {
        if (!isWaiting) return
        isWaiting = false
        if (!ad.isAdAvailable) {
            log.d("no app open ad is ready yet")
            ad.loadAd()
            return
        }
        val reason = blockedBy ?: when {
            now() - cameBackAt > SHOW_WINDOW_MILLIS -> "the app is already in use"
            ads.shownCount != shownBefore || ads.isBusy(options.minTimeBetweenAds) -> "another ad just closed"
            else -> null
        }
        if (reason == null) show() else log.d("no app open ad this time: $reason")
    }

    /** Stops the ad's timers but leaves the ad usable, for when another ad takes over. */
    fun detach() {
        isWaiting = false
        ad.onStop()
    }

    fun dispose() {
        detach()
        ad.onDestroy()
    }

    private companion object {
        // Later than this the user is in the middle of something.
        const val SHOW_WINDOW_MILLIS = 10_000L
        const val AD_OPEN = "an ad was open"
    }
}
