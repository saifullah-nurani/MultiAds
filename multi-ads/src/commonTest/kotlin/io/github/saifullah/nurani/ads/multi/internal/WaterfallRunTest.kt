package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.ADMOB
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.INMOBI
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.META
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.PANGLE
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.VUNGLE
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class WaterfallRunTest {
    private val scheduler = FakeScheduler()
    private val loader = FakeLoader()
    private var winner: FakeHandle? = null
    private var exhausted = 0
    private val failures = mutableListOf<AdNetworkConfig>()

    private val five = listOf(net(ADMOB, 1), net(PANGLE, 2), net(VUNGLE, 3), net(META, 4), net(INMOBI, 5))

    private fun run(
        networks: List<AdNetworkConfig> = five,
        concurrency: Int = 3,
        timeout: Long = 10_000,
        grace: Long = 1_500,
    ): WaterfallRun<FakeHandle> {
        val config = WaterfallConfig(networks, concurrency, timeout, grace)
        return WaterfallRun(networks, config, loader, scheduler, object : WaterfallListener<FakeHandle> {
            override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) {
                failures += network
            }

            override fun onWinner(network: AdNetworkConfig, handle: FakeHandle) {
                winner = handle
            }

            override fun onExhausted(lastError: AdError?) {
                exhausted++
            }
        }).also { it.start() }
    }

    @Test
    fun startsTopNetworksUpToConcurrency() {
        run(concurrency = 3)
        assertEquals(listOf(ADMOB, PANGLE, VUNGLE), loader.requested())
    }

    @Test
    fun failureStartsNextPendingNetwork() {
        run(concurrency = 3)
        loader.latest(PANGLE).fail()
        scheduler.runPending()
        assertEquals(listOf(ADMOB, PANGLE, VUNGLE, META), loader.requested())
        assertTrue(loader.latest(PANGLE).destroyed)
    }

    @Test
    fun timeoutCountsAsFailure() {
        run(concurrency = 1, timeout = 8_000)
        scheduler.advanceBy(7_999)
        assertEquals(listOf(ADMOB), loader.requested())
        scheduler.advanceBy(1)
        assertEquals(listOf(ADMOB, PANGLE), loader.requested())
        assertEquals(listOf(net(ADMOB, 1)), failures)
    }

    @Test
    fun highestPriorityLoadWinsAtOnce() {
        run()
        val admob = loader.latest(ADMOB)
        admob.succeed()
        scheduler.runPending()
        assertSame(admob, winner)
        assertTrue(loader.latest(PANGLE).destroyed)
        assertTrue(loader.latest(VUNGLE).destroyed)
        assertFalse(admob.destroyed)
    }

    @Test
    fun lowerPriorityWaitsForGraceThenWins() {
        run(grace = 1_500)
        loader.latest(VUNGLE).succeed()
        scheduler.runPending()
        assertNull(winner)
        scheduler.advanceBy(1_499)
        assertNull(winner)
        scheduler.advanceBy(1)
        assertSame(loader.latest(VUNGLE), winner)
    }

    @Test
    fun lowerPriorityWinsOnceHigherOnesFail() {
        run()
        loader.latest(VUNGLE).succeed()
        scheduler.runPending()
        loader.latest(ADMOB).fail()
        loader.latest(PANGLE).fail()
        scheduler.runPending()
        assertSame(loader.latest(VUNGLE), winner)
        // Nothing lower than the loaded network was started.
        assertEquals(listOf(ADMOB, PANGLE, VUNGLE), loader.requested())
    }

    @Test
    fun higherPriorityLoadingDuringGraceWins() {
        run()
        loader.latest(VUNGLE).succeed()
        scheduler.runPending()
        loader.latest(PANGLE).succeed()
        scheduler.runPending()
        // ADMOB still loading; PANGLE is now the best candidate.
        scheduler.advanceBy(1_500)
        assertSame(loader.latest(PANGLE), winner)
        assertTrue(loader.latest(VUNGLE).destroyed)
        assertTrue(loader.latest(ADMOB).destroyed)
    }

    @Test
    fun unavailableNetworksAreSkipped() {
        loader.unavailable += setOf(ADMOB, PANGLE)
        run(concurrency = 2)
        assertEquals(listOf(VUNGLE, META), loader.requested())
        assertEquals(2, failures.size)
    }

    @Test
    fun allFailingReportsExhaustedOnce() {
        run(concurrency = 2)
        repeat(5) {
            loader.live().forEach { it.fail() }
            scheduler.runPending()
        }
        assertEquals(5, loader.created.size)
        assertEquals(1, exhausted)
        assertNull(winner)
    }

    @Test
    fun allUnavailableReportsExhausted() {
        loader.unavailable += setOf(ADMOB, PANGLE, VUNGLE, META, INMOBI)
        run()
        assertEquals(1, exhausted)
    }

    @Test
    fun lateCallbacksAfterFinishAreIgnored() {
        run()
        val pangle = loader.latest(PANGLE)
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        pangle.succeed()
        pangle.fail()
        scheduler.runPending()
        assertSame(loader.latest(ADMOB), winner)
        assertEquals(0, exhausted)
    }

    @Test
    fun cancelDestroysEverything() {
        val r = run()
        r.cancel()
        assertTrue(loader.created.all { it.destroyed })
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        assertNull(winner)
    }

    @Test
    fun eachConcurrencyStartsThatManyNetworks() {
        val order = listOf(ADMOB, PANGLE, VUNGLE, META, INMOBI)
        for (n in 1..5) {
            val local = FakeLoader()
            val config = WaterfallConfig(five, n, 10_000, 1_500)
            WaterfallRun(five, config, local, FakeScheduler(), NoopListener).start()
            assertEquals(order.take(n), local.requested(), "concurrency=$n")
        }
    }

    @Test
    fun concurrencyAboveNetworkCountStartsAll() {
        run(concurrency = 10)
        assertEquals(listOf(ADMOB, PANGLE, VUNGLE, META, INMOBI), loader.requested())
    }

    @Test
    fun zeroConcurrencyStartsEveryNetworkAtOnce() {
        run(concurrency = WaterfallConfig.ALL_NETWORKS)
        assertEquals(listOf(ADMOB, PANGLE, VUNGLE, META, INMOBI), loader.requested())
        assertEquals(5, loader.live().size)
    }

    @Test
    fun zeroConcurrencyStillPrefersHighestPriority() {
        run(concurrency = 0, grace = 1_500)
        loader.latest(INMOBI).succeed()
        scheduler.runPending()
        assertNull(winner)
        loader.latest(ADMOB).succeed()
        scheduler.runPending()
        assertSame(loader.latest(ADMOB), winner)
        assertEquals(4, loader.created.count { it.destroyed })
        assertFalse(loader.latest(ADMOB).destroyed)
    }

    @Test
    fun zeroConcurrencyExhaustsOnceWhenAllFail() {
        run(concurrency = 0)
        loader.live().forEach { it.fail() }
        scheduler.runPending()
        assertEquals(5, loader.created.size)
        assertEquals(1, exhausted)
    }

    @Test
    fun oneAtATimeIsASequentialWaterfall() {
        run(concurrency = 1)
        assertEquals(listOf(ADMOB), loader.requested())
        loader.latest(ADMOB).fail()
        scheduler.runPending()
        assertEquals(listOf(ADMOB, PANGLE), loader.requested())
        loader.latest(PANGLE).succeed()
        scheduler.runPending()
        assertSame(loader.latest(PANGLE), winner)
        assertEquals(2, loader.created.size)
    }

    private object NoopListener : WaterfallListener<FakeHandle> {
        override fun onNetworkFailed(network: AdNetworkConfig, error: AdError?) = Unit
        override fun onWinner(network: AdNetworkConfig, handle: FakeHandle) = Unit
        override fun onExhausted(lastError: AdError?) = Unit
    }

    @Test
    fun initializingNetworkWaitsAndJoinsWhenReady() {
        loader.initializing += PANGLE
        run(networks = listOf(net(PANGLE, 1), net(VUNGLE, 2)), concurrency = 1)
        // PANGLE waits outside the concurrency limit, so VUNGLE starts meanwhile.
        assertEquals(listOf(VUNGLE), loader.requested())
        assertTrue(failures.isEmpty())
        loader.initializing -= PANGLE
        scheduler.advanceBy(500)
        loader.latest(VUNGLE).fail()
        scheduler.runPending()
        assertEquals(listOf(VUNGLE, PANGLE), loader.requested())
        loader.latest(PANGLE).succeed()
        scheduler.runPending()
        assertSame(loader.latest(PANGLE), winner)
    }

    @Test
    fun initializingNetworkFailsAfterTimeout() {
        loader.initializing += PANGLE
        run(networks = listOf(net(PANGLE, 1)), timeout = 2_000)
        assertEquals(0, exhausted)
        scheduler.advanceBy(1_500)
        assertEquals(0, exhausted)
        scheduler.advanceBy(1_000)
        assertEquals(listOf(PANGLE), failures.map { it.network })
        assertEquals(1, exhausted)
        assertTrue(loader.created.isEmpty())
    }

    @Test
    fun initializingHigherPriorityGetsGraceBeforeLowerWins() {
        loader.initializing += ADMOB
        run(networks = listOf(net(ADMOB, 1), net(PANGLE, 2)), grace = 1_500)
        loader.latest(PANGLE).succeed()
        scheduler.runPending()
        assertNull(winner)
        scheduler.advanceBy(1_500)
        assertSame(loader.latest(PANGLE), winner)
    }

    @Test
    fun cancelStopsWaitingForSdk() {
        loader.initializing += PANGLE
        val r = run(networks = listOf(net(PANGLE, 1)))
        r.cancel()
        loader.initializing.clear()
        scheduler.advanceBy(20_000)
        assertTrue(loader.created.isEmpty())
        assertEquals(0, exhausted)
    }
}
