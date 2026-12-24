package io.github.saifullah.nurani.ads.core

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AdLogTest {

    private class Lines : AdLogger {
        val all = mutableListOf<String>()
        override fun d(message: String?) { all += "d $message" }
        override fun e(message: String?) { all += "e $message" }
    }

    private val own = Lines()
    private val system = Lines()

    private fun writeBoth(logger: AdLogger?) = AdLog("Banner", logger, system).run {
        d("loading")
        e("failed")
    }

    @AfterTest
    fun reset() {
        AdLog.level = AdLogLevel.ERROR
    }

    @Test
    fun onlyErrorsReachTheSystemLogByDefault() {
        writeBoth(logger = null)
        assertEquals(listOf("e Banner: failed"), system.all)
    }

    @Test
    fun theLevelDecidesWhatReachesTheSystemLog() {
        AdLog.level = AdLogLevel.DEBUG
        writeBoth(logger = null)
        assertEquals(listOf("d Banner: loading", "e Banner: failed"), system.all)

        system.all.clear()
        AdLog.level = AdLogLevel.NONE
        writeBoth(logger = null)
        assertEquals(emptyList(), system.all)
    }

    @Test
    fun anOwnLoggerGetsEverythingAndTheSystemLogNothing() {
        AdLog.level = AdLogLevel.NONE
        writeBoth(own)
        assertEquals(listOf("d Banner: loading", "e Banner: failed"), own.all)
        assertEquals(emptyList(), system.all)
    }

    @Test
    fun aRetryIsNoErrorButGivingUpIs() {
        lateinit var ads: AdStateManager
        ads = AdStateManager(
            reloadPolicies = emptySet(),
            failedAdRetryRule = linearRetry { maxAttempts = 1; delayInMillis = 5_000 },
            refreshStrategy = AdRefreshStrategy.disable(),
            logger = own,
            scheduler = Scheduler(),
            tag = "Interstitial",
        ) { }
        val noFill = AdError(3, "No fill")
        ads.loadAd()
        ads.onAdFailedToLoad(noFill)
        assertEquals(
            listOf("d Interstitial: loading", "d Interstitial: failed to load: No fill (code 3). Next try in 5 s"),
            own.all,
        )
    }

    @Test
    fun aLoggerSetLaterIsUsedFromThenOn() {
        val ads = AdStateManager(emptySet(), AdFailedRetryRule.none(), AdRefreshStrategy.disable(), AdLogger.NONE, Scheduler(), "Banner") { }
        ads.loadAd()
        ads.logger = own
        ads.onAdFailedToLoad(AdError(3, "No fill"))
        assertEquals(listOf("e Banner: failed to load: No fill (code 3)"), own.all)
    }
}
