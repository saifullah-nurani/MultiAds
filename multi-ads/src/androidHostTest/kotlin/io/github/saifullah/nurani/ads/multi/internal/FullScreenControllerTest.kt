package io.github.saifullah.nurani.ads.multi.internal

import android.app.Activity
import android.content.ContextWrapper
import androidx.lifecycle.LifecycleOwner
import io.github.saifullah.nurani.ads.admob.FullScreenAdState
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdContentCallback
import io.github.saifullah.nurani.ads.core.FullScreenAds
import io.github.saifullah.nurani.ads.core.Scheduler
import io.github.saifullah.nurani.ads.multi.models.AdNetwork.ADMOB
import io.github.saifullah.nurani.ads.multi.models.AutoReload
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FullScreenControllerTest {
    private val scheduler = FakeScheduler()
    private val context = ContextWrapper(null)
    private val screen = Activity()
    private val ads = mutableListOf<FakeAd>()
    private var dismissed = 0
    private var failed = 0

    private fun controller() = FullScreenController(context, FullScreenFormat.INTERSTITIAL, scheduler) { _, config ->
        FakeAd(context, config).also { ads += it }
    }.also {
        it.waterfallConfig = WaterfallConfig(listOf(net(ADMOB, 1)), autoReload = AutoReload(afterShow = true))
        it.adContentCallback = AdContentCallback(
            onAdFailedToShow = { failed++ },
            onAdDismissed = { dismissed++ },
        )
    }

    /** A controller whose ad is loaded and asked to show. */
    private fun showing(): FullScreenController {
        val controller = controller()
        controller.load()
        ads.last().loaded()
        scheduler.runPending()
        assertTrue(controller.show(screen))
        return controller
    }

    @AfterTest
    fun closeEverything() {
        ads.forEach { it.closed() }
        scheduler.advanceBy(60_000)
        assertFalse(FullScreenAds.isShowing)
    }

    @Test
    fun theCloseIsReportedOnceAndTheNextAdLoads() {
        showing()
        ads[0].opened()
        ads[0].closed()
        ads[0].closed()
        scheduler.runPending()
        assertEquals(1, dismissed)
        assertTrue(ads[0].destroyed)
        assertEquals(2, ads.size)
    }

    @Test
    fun anAdThatNeverOpensIsGivenUp() {
        showing()
        scheduler.advanceBy(10_000)
        assertEquals(1, failed)
        assertEquals(2, ads.size)
        ads[1].loaded()
        scheduler.runPending()
        assertFalse(FullScreenAds.isShowing)
    }

    @Test
    fun aLostCloseDoesNotStopTheNextLoad() {
        val controller = showing()
        ads[0].opened()
        scheduler.advanceBy(60_000)
        controller.load()
        assertEquals(1, ads.size)
        ads[0].closedSilently()
        controller.load()
        assertEquals(1, dismissed)
        assertEquals(2, ads.size)
        ads[0].closed()
        scheduler.runPending()
        assertEquals(1, dismissed)
    }

    @Test
    fun onlyOneAdShowsAtATime() {
        showing()
        val second = controller()
        second.load()
        ads[1].loaded()
        scheduler.runPending()
        assertFalse(second.show(screen))
        ads[0].opened()
        scheduler.runPending()
        assertFalse(second.show(screen))
        assertEquals(2, failed)
        ads[0].closed()
        scheduler.runPending()
        assertTrue(second.show(screen))
    }

    private class FakeAd(context: ContextWrapper, config: AdConfig) :
        FullScreenAdState(context, Scheduler(), config, "Fake") {
        var destroyed = false
        override var isAdAvailable = false

        override fun loadAd() = reloadAd()
        override fun onAdLoad() {}
        override fun addLifecycleOwner(owner: LifecycleOwner) {}
        override fun tryShowAd() = false

        override fun showAd(owner: Activity) {
            isAdAvailable = false
        }

        override fun clean() {
            isAdAvailable = false
            destroyed = true
        }

        fun loaded() {
            isAdAvailable = true
            adStateManager.onAdLoaded()
            adLoadListener?.onAdLoaded()
        }

        fun opened() {
            adStateManager.onAdShowed()
            adScreenContentCallback?.onAdShowed()
        }

        fun closed() {
            adStateManager.onAdDismissed()
            adScreenContentCallback?.onAdDismissed()
        }

        /** The ad is gone, but the app never hears about it. */
        fun closedSilently() = adStateManager.onAdDismissed()
    }
}
