package io.github.saifullah.nurani.ads.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What happens to a request while the network's ad covers the app. */
class AdStateManagerTest {
    private var isReady = false
    private var requests = 0

    private fun manager(
        vararg reloadPolicies: AdReloadPolicy,
        canLoadBehindAd: Boolean = false,
        refresh: AdRefreshStrategy = disableRefresh(),
    ) = AdStateManager(
        reloadPolicies = reloadPolicies.toSet(),
        failedAdRetryRule = noRetry(),
        refreshStrategy = refresh,
        tag = "Test",
        isFullScreenAdReady = { isReady },
        canLoadBehindAd = canLoadBehindAd,
    ) { requests++ }

    private fun AdStateManager.loaded() {
        isReady = true
        onAdLoaded()
    }

    /** A refresh that came due while the app was away runs as soon as it is back. */
    private fun AdStateManager.refreshNow() {
        onStop()
        onStart()
    }

    private fun AdStateManager.show() {
        onAdShowing()
        isReady = false
        onAdShowed()
    }

    @Test
    fun theAdIsInUseFromTheShowCallUntilItCloses() {
        val ad = manager()
        ad.loadAd()
        ad.loaded()
        assertFalse(ad.isInUse)
        ad.onAdShowing()
        assertTrue(ad.isInUse)
        ad.onAdShowed()
        assertTrue(ad.isInUse)
        ad.onAdDismissed()
        assertFalse(ad.isInUse)
    }

    @Test
    fun aRequestWaitsUntilTheOpenAdHasClosed() {
        val ad = manager()
        ad.loadAd()
        ad.loaded()
        ad.show()
        ad.loadAd()
        assertEquals(1, requests)
        ad.onAdDismissed()
        assertEquals(2, requests)
    }

    @Test
    fun aRequestRightAfterTheShowCallWaitsToo() {
        val ad = manager()
        ad.loadAd()
        ad.loaded()
        ad.onAdShowing()
        isReady = false
        ad.loadAd()
        assertEquals(1, requests)
        ad.onAdFailedToShow(null)
        assertEquals(2, requests)
    }

    @Test
    fun aClickDoesNotReplaceTheOpenAd() {
        val ad = manager(AdReloadPolicy.OnClicked, AdReloadPolicy.OnDismissed)
        ad.loadAd()
        ad.loaded()
        ad.show()
        ad.onAdClicked()
        assertEquals(1, requests)
        ad.onAdDismissed()
        assertEquals(2, requests)
    }

    @Test
    fun nothingLoadsAfterTheCloseUnlessSomebodyAsked() {
        val ad = manager()
        ad.loadAd()
        ad.loaded()
        ad.show()
        ad.onAdDismissed()
        assertEquals(1, requests)
        ad.loadAd()
        assertEquals(2, requests)
    }

    @Test
    fun aWaitingRequestIsDroppedWhenTheAdIsDestroyed() {
        val ad = manager()
        ad.loadAd()
        ad.loaded()
        ad.show()
        ad.loadAd()
        ad.onDestroy()
        ad.onAdDismissed()
        assertEquals(1, requests)
    }

    @Test
    fun aNetworkThatCanLoadsTheNextAdBehindTheOpenOne() {
        val ad = manager(AdReloadPolicy.OnDismissed, canLoadBehindAd = true)
        ad.loadAd()
        ad.loaded()
        ad.show()
        ad.loadAd()
        assertEquals(2, requests)
        ad.loaded()
        ad.onAdDismissed()
        assertEquals(2, requests)
    }

    @Test
    fun aRefreshLeavesTheReadyAdAlone() {
        val ad = manager(refresh = periodicRefresh())
        ad.loadAd()
        ad.loaded()
        ad.refreshNow()
        assertEquals(1, requests)
        assertFalse(ad.isAdLoading)
        ad.onDestroy()
    }

    @Test
    fun aLaterRefreshReplacesTheAdOnceItHasExpired() {
        val ad = manager(refresh = periodicRefresh())
        ad.loadAd()
        ad.loaded()
        ad.refreshNow()
        assertTrue(ad.isAdLoadScheduled)
        isReady = false
        ad.refreshNow()
        assertEquals(2, requests)
        ad.onDestroy()
    }

    @Test
    fun aRefreshStillRunsWhenTheSdkKeepsTheReadyAd() {
        val ad = manager(canLoadBehindAd = true, refresh = periodicRefresh())
        ad.loadAd()
        ad.loaded()
        ad.refreshNow()
        assertEquals(2, requests)
        ad.onDestroy()
    }

    @Test
    fun askingForAReloadStillReplacesTheReadyAd() {
        val ad = manager(refresh = periodicRefresh())
        ad.loadAd()
        ad.loaded()
        ad.loadAd()
        assertEquals(2, requests)
        ad.onDestroy()
    }
}
