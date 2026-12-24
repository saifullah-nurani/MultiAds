package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.ADMOB
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.INMOBI
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.AutoReload
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NativeControllerTest {
    private class FakeNative : NativeAdHandle {
        lateinit var listener: BannerAdListener
        var destroyed = false
        var failsToStart = false
        override fun load(listener: BannerAdListener) {
            check(!failsToStart) { "SDK crashed" }
            this.listener = listener
        }

        override fun destroy() {
            destroyed = true
        }
    }

    private val scheduler = FakeScheduler()
    private val ads = mutableListOf<Pair<AdNetwork, FakeNative>>()
    private val events = mutableListOf<String>()

    private fun controller(
        vararg networks: AdNetwork,
        reload: AutoReload = AutoReload.Disabled,
        create: (AdNetwork) -> FakeNative? = { FakeNative() },
    ) = NativeController(scheduler, isReady = { true }) { network, _ ->
        create(network.network)?.also { ads += network.network to it }
    }.apply {
        config = multiNativeAdConfig { adLogger = AdLogger.NONE }
        waterfallConfig = WaterfallConfig(
            networks = networks.mapIndexed { index, network -> net(network, index + 1) },
            maxConcurrentLoads = 1,
            autoReload = reload,
        )
        adListener = object : MultiAdListener {
            override fun onAdLoaded(network: AdNetworkConfig) { events += "loaded ${network.network}" }
            override fun onAdDisplayed(network: AdNetworkConfig) { events += "impression ${network.network}" }
            override fun onAdClicked(network: AdNetworkConfig) { events += "click ${network.network}" }
        }
        setStarted(true)
        load()
    }

    private fun FakeNative.succeed() {
        listener.onAdLoaded()
        scheduler.runPending()
    }

    @Test
    fun reportsLoadImpressionAndClickOfTheShownAd() {
        val c = controller(ADMOB)
        val ad = ads.single().second
        ad.succeed()
        ad.listener.onAdDisplayed()
        ad.listener.onAdClicked()
        scheduler.runPending()
        assertSame(ad, c.loadedHandle)
        assertEquals(listOf("loaded ADMOB", "impression ADMOB", "click ADMOB"), events)
    }

    @Test
    fun replacedAdIsFreedAndNoLongerReports() {
        val c = controller(ADMOB, reload = AutoReload(intervalMillis = 60_000, afterShow = false, onExpiry = false))
        val first = ads.single().second
        first.succeed()
        scheduler.advanceBy(60_000)
        val second = ads.last().second
        assertSame(first, c.loadedHandle, "the old ad stays until the new one is ready")
        second.succeed()
        assertSame(second, c.loadedHandle)
        assertTrue(first.destroyed)
        events.clear()
        first.listener.onAdClicked()
        scheduler.runPending()
        assertEquals(emptyList(), events)
    }

    @Test
    fun adWhoseLoadThrowsIsFreedAndTheNextNetworkIsTried() {
        controller(INMOBI, ADMOB) { network -> FakeNative().apply { failsToStart = network == INMOBI } }
        scheduler.runPending()
        assertEquals(listOf(INMOBI, ADMOB), ads.map { it.first })
        assertTrue(ads.first().second.destroyed)
        assertFalse(ads.last().second.destroyed)
    }

    @Test
    fun invalidIdSkipsToTheNextNetwork() {
        controller(INMOBI, ADMOB) { network -> if (network == INMOBI) null else FakeNative() }
        scheduler.runPending()
        assertEquals(listOf(ADMOB), ads.map { it.first })
    }

    @Test
    fun destroyFreesTheShownAdAndClearsTheScreen() {
        val c = controller(ADMOB)
        val ad = ads.single().second
        ad.succeed()
        c.destroy()
        assertTrue(ad.destroyed)
        assertEquals(null, c.loadedHandle)
    }
}
