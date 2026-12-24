package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.ADMOB
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.PANGLE
import io.github.saifullah.nurani.ads.multi.models.AutoReload
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallRetry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AdSlotTest {
    private val scheduler = FakeScheduler()
    private val loader = FakeLoader()
    private var loaded = 0
    private var failed = 0
    private var expired = 0

    private fun slot(
        retry: WaterfallRetry = WaterfallRetry(maxCycles = 2, delayMillis = 1_000, multiplier = 2f),
        reload: AutoReload = AutoReload(),
        defaultExpiry: Long = 0,
    ): AdSlot<FakeHandle> = AdSlot(loader, scheduler, defaultExpiry, object : SlotEvents<FakeHandle> {
        override fun onLoaded(ad: LoadedAd<FakeHandle>, replaced: LoadedAd<FakeHandle>?) {
            loaded++
        }

        override fun onFailed(error: AdError?) {
            failed++
        }

        override fun onExpired(ad: LoadedAd<FakeHandle>) {
            expired++
        }
    }).also {
        it.config = WaterfallConfig(
            networks = listOf(net(ADMOB, 1), net(PANGLE, 2)),
            maxConcurrentLoads = 2,
            retry = retry,
            autoReload = reload,
        )
    }

    private fun failAllLive() {
        loader.live().forEach { it.fail() }
        scheduler.runPending()
    }

    @Test
    fun loadIsIdempotentWhileLoading() {
        val s = slot()
        s.load()
        s.load()
        assertEquals(2, loader.created.size)
        assertTrue(s.isLoading)
    }

    @Test
    fun retriesWholeWaterfallAfterDelayThenGivesUp() {
        val s = slot()
        s.load()
        failAllLive()
        assertEquals(0, failed)
        assertTrue(s.isRetryScheduled)
        scheduler.advanceBy(999)
        assertEquals(2, loader.created.size)
        scheduler.advanceBy(1)
        // Cycle 2 starts again from the top priority.
        assertEquals(listOf(ADMOB, PANGLE, ADMOB, PANGLE), loader.requested())
        failAllLive()
        scheduler.advanceBy(2_000) // second retry waits delay * multiplier
        assertEquals(6, loader.created.size)
        failAllLive()
        assertEquals(1, failed)
        assertFalse(s.isRetryScheduled)
        scheduler.advanceBy(600_000)
        assertEquals(6, loader.created.size) // no further automatic loads with interval 0
    }

    @Test
    fun noRetryFailsImmediately() {
        val s = slot(retry = WaterfallRetry.None)
        s.load()
        failAllLive()
        assertEquals(1, failed)
    }

    @Test
    fun showConsumesAdAndReloadsAfterShowWhenEnabled() {
        val s = slot()
        s.load()
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        assertTrue(s.isAvailable)
        val ad = assertNotNull(s.takeForShow())
        assertFalse(s.isAvailable)
        assertNull(s.takeForShow())
        s.onShowEnded()
        assertTrue(ad.handle.destroyed)
        assertEquals(4, loader.created.size) // next ad requested
    }

    @Test
    fun disabledAutoReloadNeverLoadsByItself() {
        val s = slot(reload = AutoReload.Disabled, defaultExpiry = 60_000)
        s.load()
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        s.takeForShow()
        s.onShowEnded()
        scheduler.advanceBy(3_600_000)
        assertEquals(2, loader.created.size)
    }

    @Test
    fun expiryDropsAdAndReloadsWhenEnabled() {
        val s = slot(defaultExpiry = 60_000)
        s.load()
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        scheduler.advanceBy(60_000)
        assertEquals(1, expired)
        assertFalse(s.isAvailable)
        assertEquals(4, loader.created.size)
    }

    @Test
    fun anAdThatExpiredWhileTheDeviceSleptIsReplacedWhenTheAppComesBack() {
        val s = loadedSlot(defaultExpiry = 60_000)
        val old = loader.latest(ADMOB)
        s.setStarted(false)
        scheduler.sleep(3_600_000)
        assertFalse(old.destroyed)
        s.setStarted(true)
        assertTrue(old.destroyed)
        assertEquals(1, expired)
        assertEquals(4, loader.created.size)
    }

    @Test
    fun askingForAnAdReplacesOneThatExpiredWhileTheDeviceSlept() {
        val s = loadedSlot(defaultExpiry = 60_000)
        scheduler.sleep(3_600_000)
        s.load()
        assertEquals(1, expired)
        assertEquals(4, loader.created.size)
    }

    @Test
    fun aWaitingReloadDoesNotRunNextToTheOneForAnExpiredAd() {
        val s = loadedSlot(reload = AutoReload(intervalMillis = 30_000), defaultExpiry = 60_000)
        s.setStarted(false)
        scheduler.advanceBy(30_000) // the timed reload waits for the app
        scheduler.sleep(3_600_000)
        s.setStarted(true)
        assertEquals(4, loader.created.size)
        assertTrue(s.isLoading)
    }

    @Test
    fun formatWithoutExpiryKeepsItsAdEvenWhenTheConfigSetsOne() {
        // Banners and native share a WaterfallConfig with full-screen ads; its expiry is not theirs.
        val s = slot(reload = AutoReload(expiryMillis = 5_000), defaultExpiry = 0)
        s.load()
        val ad = loader.latest(ADMOB)
        ad.succeed()
        scheduler.runPending()
        scheduler.advanceBy(3_600_000)
        assertEquals(0, expired)
        assertSame(ad, s.current?.handle)
        assertFalse(ad.destroyed)
    }

    @Test
    fun intervalLoadsFreshAdAndKeepsOldUntilNewIsReady() {
        val s = slot(reload = AutoReload(intervalMillis = 120_000))
        s.load()
        val first = loader.latest(ADMOB)
        first.succeed()
        scheduler.runPending()
        scheduler.advanceBy(120_000)
        assertEquals(4, loader.created.size)
        assertSame(first, s.current?.handle)
        assertTrue(s.isAvailable)
        val second = loader.latest(ADMOB)
        second.succeed()
        scheduler.runPending()
        assertSame(second, s.current?.handle)
        assertTrue(first.destroyed)
        assertEquals(2, loaded)
    }

    @Test
    fun failedIntervalReloadKeepsCurrentAd() {
        val s = slot(reload = AutoReload(intervalMillis = 120_000))
        s.load()
        val first = loader.latest(ADMOB)
        first.succeed()
        scheduler.runPending()
        scheduler.advanceBy(120_000)
        failAllLive()
        assertSame(first, s.current?.handle)
        assertFalse(first.destroyed)
        assertEquals(0, failed)
    }

    @Test
    fun requestsWaitWhileStopped() {
        val s = slot()
        s.setStarted(false)
        s.load()
        assertEquals(0, loader.created.size)
        s.setStarted(true)
        assertEquals(2, loader.created.size)
    }

    @Test
    fun destroyReleasesEverything() {
        val s = slot()
        s.load()
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        s.destroy()
        assertTrue(loader.created.all { it.destroyed })
        s.load()
        assertEquals(2, loader.created.size)
    }

    private fun loadedSlot(reload: AutoReload = AutoReload(), defaultExpiry: Long = 0): AdSlot<FakeHandle> {
        val s = slot(reload = reload, defaultExpiry = defaultExpiry)
        s.load()
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        assertTrue(s.isAvailable)
        return s
    }

    @Test
    fun destroyWhileShowingStillDestroysTheShownAdWhenItCloses() {
        val s = loadedSlot()
        val shown = assertNotNull(s.takeForShow()).handle
        s.destroy()
        assertFalse(shown.destroyed)
        s.onShowEnded()
        assertTrue(shown.destroyed)
        // Nothing is loaded after a destroyed slot's show ends.
        assertEquals(1, loader.created.count { it.network.network == ADMOB })
    }

    @Test
    fun destroyClearsRetryFlag() {
        val s = slot()
        s.load()
        failAllLive()
        assertTrue(s.isRetryScheduled)
        s.destroy()
        assertFalse(s.isRetryScheduled)
        scheduler.advanceBy(60_000)
        assertEquals(2, loader.created.size)
    }

    @Test
    fun timedReloadContinuesAfterExpiryWhenOnExpiryIsOff() {
        loadedSlot(
            AutoReload(intervalMillis = 10_000, afterShow = false, onExpiry = false, expiryMillis = 5_000),
            defaultExpiry = 60_000,
        )
        val before = loader.created.size
        scheduler.advanceBy(5_000)
        assertEquals(1, expired)
        assertEquals(before, loader.created.size)
        scheduler.advanceBy(5_000)
        assertTrue(loader.created.size > before, "the interval still loads a new ad")
    }

    @Test
    fun intervalZeroNeverReloadsByTime() {
        loadedSlot(AutoReload(intervalMillis = 0, afterShow = false, onExpiry = false))
        val before = loader.created.size
        scheduler.advanceBy(24 * 60 * 60_000L)
        assertEquals(before, loader.created.size)
    }

    @Test
    fun intervalReplacesHeldAdKeepingItUntilTheNewOneLoads() {
        val s = loadedSlot(AutoReload(intervalMillis = 60_000, afterShow = false, onExpiry = false))
        val first = s.current!!.handle
        scheduler.advanceBy(60_000)
        assertTrue(s.isAvailable)
        assertFalse(first.destroyed)
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        assertTrue(first.destroyed)
        assertSame(loader.latest(ADMOB), s.current!!.handle)
    }

    @Test
    fun afterShowOffLeavesSlotEmpty() {
        val s = loadedSlot(AutoReload(afterShow = false))
        val before = loader.created.size
        s.takeForShow()
        s.onShowEnded()
        scheduler.advanceBy(60_000)
        assertEquals(before, loader.created.size)
        assertFalse(s.isAvailable)
    }
}
