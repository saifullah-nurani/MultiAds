package io.github.saifullah.nurani.ads.core

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AppOpenAutoShowTest {
    private var time = 1_000_000L
    private val ads = FullScreenTracker { time }
    private val ad = FakeAppOpenAd()
    private val options = object : AppOpenAutoShowBuilder() {}.apply { adLogger = AdLogger.NONE }
    private val auto = AppOpenAutoShow(ad, options, ads) { time }
    private var shows = 0

    private fun wait(seconds: Int) {
        time += seconds * 1_000L
    }

    private fun screen() = auto.onMatch { shows++ }

    /** Leaves the app and comes back after [seconds]. */
    private fun awayFor(seconds: Int) {
        auto.onBackground()
        wait(seconds)
        auto.onForeground()
    }

    @Test
    fun showsOnceEachTimeTheAppComesBack() {
        ad.ready = true
        awayFor(60)
        screen()
        screen()
        assertEquals(1, shows)
        awayFor(60)
        screen()
        assertEquals(2, shows)
    }

    @Test
    fun changingScreensShowsNothing() {
        ad.ready = true
        screen()
        assertEquals(0, shows)
        assertEquals(0, ad.loads)
    }

    @Test
    fun anAdThatIsNotReadyLoadsForTheNextTimeAndNeverPopsUpLate() {
        auto.onForeground()
        screen()
        assertEquals(1, ad.loads)
        ad.ready = true
        wait(2)
        screen()
        assertEquals(0, shows)
        awayFor(60)
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun aScreenThatMatchesLateStillShowsButNotOnceTheAppIsInUse() {
        ad.ready = true
        awayFor(60)
        wait(9)
        screen()
        assertEquals(1, shows)
        awayFor(60)
        wait(11)
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun shortAbsenceShowsNothing() {
        options.minTimeAway = 30.seconds
        ad.ready = true
        awayFor(29)
        screen()
        assertEquals(0, shows)
        awayFor(30)
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun aColdStartHasNoAbsenceToMeasure() {
        options.minTimeAway = 30.seconds
        ad.ready = true
        auto.onForeground()
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun comingBackToAnOpenAdShowsNoSecondOne() {
        val interstitial = Any()
        ad.ready = true
        ads.shown(interstitial)
        awayFor(60)
        ads.ended(interstitial)
        wait(5)
        screen()
        assertEquals(0, shows)
        awayFor(60)
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun anAdOfAnotherLibraryCountsToo() {
        ad.ready = true
        awayFor(60)
        auto.onAdScreen()
        screen()
        assertEquals(0, shows)
    }

    @Test
    fun noAdRightAfterAnotherOneShownDuringTheSameVisit() {
        val interstitial = Any()
        ad.ready = true
        awayFor(60)
        ads.shown(interstitial)
        wait(3)
        ads.ended(interstitial)
        wait(3)
        screen()
        assertEquals(0, shows)
    }

    @Test
    fun keepsTheTimeBetweenAds() {
        options.minTimeBetweenAds = 5.minutes
        val first = Any()
        ad.ready = true
        ads.shown(first)
        ads.ended(first)
        awayFor(299)
        screen()
        assertEquals(0, shows)
        awayFor(60)
        screen()
        assertEquals(1, shows)
    }

    @Test
    fun theAdFollowsTheApp() {
        auto.onForeground()
        assertTrue(ad.started)
        auto.onBackground()
        assertFalse(ad.started)
        auto.onForeground()
        auto.dispose()
        assertFalse(ad.started)
        assertTrue(ad.destroyed)
        screen()
        assertEquals(0, ad.loads)
    }

    @Test
    fun aProcessStartedInTheBackgroundLoadsWhenTheAppIsOpened() {
        auto.loadFirstAd(isAppOpen = false)
        assertEquals(0, ad.loads)
        auto.onForeground()
        assertEquals(1, ad.loads)
        auto.onBackground()
        auto.onForeground()
        assertEquals(1, ad.loads)
    }

    @Test
    fun anOpenAppLoadsAtOnce() {
        auto.loadFirstAd(isAppOpen = true)
        assertEquals(1, ad.loads)
        auto.onForeground()
        assertEquals(1, ad.loads)
    }
}

internal class FakeAppOpenAd : AppOpenAd {
    var ready = false
    var loading = false
    var loads = 0
    var started = true
    var destroyed = false

    override val isAdAvailable get() = ready
    override val isAdLoading get() = loading
    override val isAdRefreshing = false
    override val isRetryingAdFailedLoad = false
    override val isAdReloading = false
    override val attemptCount = 0

    override fun loadAd() {
        loads++
    }

    override fun reloadAd() = loadAd()
    override fun setAdLoadCallback(callback: AdLoadCallback?) {}
    override fun setAdContentCallback(callback: AdContentCallback?) {}

    override fun onStart() {
        started = true
    }

    override fun onStop() {
        started = false
    }

    override fun onDestroy() {
        destroyed = true
    }

    override fun showAd(activity: PlatformActivity) {}
    override fun tryShowAd() = false
}
